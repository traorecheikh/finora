package com.finora.app.core.ai

import com.finora.app.core.compat.Locale
import com.finora.app.core.compat.format
import kotlin.random.Random

import com.finora.app.core.compat.currentTimeMillis
import com.finora.app.core.compat.format

import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.DateTimeFormatter
import kotlin.math.abs

class CoreIdentityEngine(
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository
) {
    /**
     * Simulation Path (up to 5 years) - MASSIVELY PARALLEL (100,000 Runs)
     * Evaluates multiple concurrent goals as milestones on a shared wealth trajectory.
     */
    suspend fun simulateOptimalPath(currentBalance: Long, goals: List<com.finora.app.domain.model.Goal>): SimulationResult = withContext(Dispatchers.Default) {
        if (goals.isEmpty()) return@withContext SimulationResult("Aucun objectif à simuler.", emptyList(), 365)

        val transactions = transactionRepository.getTransactionsSince(TransactionRepository.historyStartMs())
        val allRules = recurringRuleRepository.getAllRecurringRules().first().filter { it.isActive }
        val incomeRules = allRules.filter { it.type == TransactionType.INCOME }
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE && it.source != "initial" }

        // Bug #39 fix: supplement recurring income rules with actual transaction income for users who track income manually
        val ruleMonthlyIncome = incomeRules.sumOf { it.amountPositive }.toDouble()
        val txIncomeMonthly = run {
            val thirtyDaysAgoMs = currentTimeMillis() - 30L * 24 * 3600 * 1000L
            transactions.filter { it.type == TransactionType.INCOME && it.occurredAt >= thirtyDaysAgoMs }.sumOf { it.amountPositive }.toDouble()
        }
        val totalMonthlyIncome = maxOf(ruleMonthlyIncome, txIncomeMonthly).coerceAtLeast(1.0)

        // Pre-calculate Smart Burn Rate (Bug #40 fix: expenses excludes source="initial")
        val historyStart = expenses.minOfOrNull { it.occurredAt } ?: currentTimeMillis()
        val daysInApp = ((currentTimeMillis() - historyStart) / (24 * 3600 * 1000L)).coerceAtLeast(1)
        val actualDailyAvg = expenses.sumOf { it.amountPositive }.toDouble() / daysInApp.toDouble()
        val priorDailyAvg = (totalMonthlyIncome * 0.3) / 30.0
        val weight = (daysInApp.toDouble() / 15.0).coerceIn(0.1, 1.0)
        val smartDailySpend = (actualDailyAvg * weight) + (priorDailyAvg * (1.0 - weight))

        val now = LocalDate.now()
        val maxDeadlineDays = goals.mapNotNull { g -> 
            g.deadline?.let { dl -> com.finora.app.core.time.ChronoUnit.DAYS.between(now, Instant.ofEpochMilli(dl).atZone(ZoneId.systemDefault()).toLocalDate()) }
        }.maxOrNull()?.toInt()?.coerceIn(365, 3650) ?: 365

        val totalSimulations = 100_000
        val batchSize = 10_000
        val numBatches = totalSimulations / batchSize

        // 1. Parallelize runs across batches
        val batchResults = (1..numBatches).map {
            async {
                runBatch(batchSize, currentBalance, goals, incomeRules, smartDailySpend, now, maxDeadlineDays)
            }
        }.awaitAll()

        // 2. Aggregate results for each goal
        val goalResults = goals.map { goal ->
            val totalSuccess = batchResults.sumOf { it.successes[goal.id] ?: 0 }
            val allReachDays = batchResults.flatMap { it.reachDays[goal.id] ?: emptyList() }
            
            val confidence = totalSuccess.toFloat() / totalSimulations.toFloat()
            val avgDaysToReach = if (allReachDays.isNotEmpty()) allReachDays.average().toInt() else 0
            val estimatedDate = if (avgDaysToReach > 0) now.plusDays(avgDaysToReach.toLong()) else null

            val goalFormatted = formatGoalAmount(goal.targetAmount)
            val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
            val dateLabel = estimatedDate?.let {
                "Atteint vers ${it.format(monthFormatter)} ($goalFormatted)"
            } ?: "Pathway $goalFormatted hors horizon ${maxDeadlineDays / 365} ans — augmentez votre épargne mensuelle."

            // Trajectory Correction logic
            var delta = 0L
            goal.deadline?.let { dl ->
                val deadlineDate = Instant.ofEpochMilli(dl).atZone(ZoneId.systemDefault()).toLocalDate()
                if (confidence < 0.7f && !deadlineDate.isBefore(now)) {
                    val daysLeft = com.finora.app.core.time.ChronoUnit.DAYS.between(now, deadlineDate).coerceAtLeast(1)
                    val monthsLeft = (daysLeft / 30.0).coerceAtLeast(1.0)
                    val deficit = (goal.targetAmount - currentBalance).coerceAtLeast(0L)
                    
                    // Simple trajectory correction: how much more is needed monthly beyond current saving rate
                    val currentMonthlySavings = (totalMonthlyIncome - (smartDailySpend * 30.0)).coerceAtLeast(0.0)
                    val requiredMonthlySavings = deficit / monthsLeft
                    delta = (requiredMonthlySavings - currentMonthlySavings).toLong().coerceAtLeast(0L)
                }
            }

            GoalSimulationResult(
                goalId = goal.id,
                confidenceScore = confidence,
                estimatedDateLabel = dateLabel,
                monthlySavingsDelta = delta,
                estimatedDate = estimatedDate
            )
        }

        SimulationResult(
            overallRecommendation = if (goalResults.all { it.confidenceScore > 0.8 }) "Vos objectifs sont dans les temps." else "Certains objectifs prendront du retard : voyez le détail ci-dessous.",
            goalResults = goalResults,
            horizonDays = maxDeadlineDays
        )
    }

    private fun runBatch(
        size: Int, 
        startBalance: Long, 
        goals: List<com.finora.app.domain.model.Goal>, 
        incomeRules: List<com.finora.app.domain.model.RecurringRule>, 
        dailySpend: Double,
        now: LocalDate,
        horizonDays: Int
    ): BatchOutput {
        val successCounts = mutableMapOf<Long, Int>()
        val reachDaysMap = mutableMapOf<Long, MutableList<Int>>()
        val random = Random.Default

        // Pre-compute income per simulation day
        val zoneId = ZoneId.systemDefault()
        val incomeByDay = LongArray(horizonDays + 2)
        incomeRules.forEach { rule ->
            var ruleDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
            val anchor = rule.effectiveAnchorDay(zoneId)
            var safety = 0
            while (safety++ < 1000) {
                val dayOffset = (ruleDate.toEpochDay() - now.toEpochDay()).toInt()
                if (dayOffset > horizonDays) break
                if (dayOffset in 1..horizonDays) incomeByDay[dayOffset] += rule.amountPositive
                ruleDate = rule.cadence.advance(ruleDate, anchor)
            }
        }

        val sortedGoals = goals.sortedBy { it.targetAmount }
        repeat(size) {
            var simBal = startBalance.toDouble()
            val reachedGoals = mutableSetOf<Long>()
            
            for (day in 1..horizonDays) {
                simBal += incomeByDay[day].toDouble()
                val noise = when {
                    random.nextFloat() < 0.05f -> random.nextFloat() * 2.0f  // bug4: rare emergency spike
                    random.nextBoolean() -> random.nextFloat() * 0.5f
                    else -> -random.nextFloat() * 0.1f
                }
                simBal -= (dailySpend * (1.0 + noise)).coerceAtLeast(0.0)

                if (simBal <= 0) break

                sortedGoals.forEach { goal ->
                    if (!reachedGoals.contains(goal.id) && simBal >= goal.targetAmount) {
                        successCounts[goal.id] = (successCounts[goal.id] ?: 0) + 1
                        val days = reachDaysMap.getOrPut(goal.id) { mutableListOf() }
                        days.add(day)
                        reachedGoals.add(goal.id)
                        simBal -= goal.targetAmount
                    }
                }
                
                if (reachedGoals.size == goals.size) break
            }
        }
        return BatchOutput(successCounts, reachDaysMap)
    }

    private fun formatGoalAmount(target: Long): String = when {
        target >= 1_000_000_000 -> "${"%.1f".format(com.finora.app.core.compat.Locale.FRENCH, target / 1_000_000_000.0).removeSuffix(",0")} Mrd"
        target >= 1_000_000 -> "${(target / 1_000_000)}M"
        else -> target.formatFcfa()
    }

    private data class BatchOutput(
        val successes: Map<Long, Int>,
        val reachDays: Map<Long, List<Int>>
    )

    suspend fun getSavingsMomentum(): Float = withContext(Dispatchers.Default) {
        val transactions = transactionRepository.getTransactionsSince(TransactionRepository.historyStartMs())
        val allRules = recurringRuleRepository.getAllRecurringRules().first().filter { it.isActive }
        val incomeRules = allRules.filter { it.type == TransactionType.INCOME }
        
        val totalMonthlyIncome = incomeRules.sumOf { it.amountPositive }.toDouble().coerceAtLeast(1.0)
        val dailySafeSpend = (totalMonthlyIncome * 0.4) / 30.0

        val recentExpenses = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= currentTimeMillis() - (60L * 24 * 3600 * 1000) }
        val recentDailyAvg = recentExpenses.sumOf { it.amountPositive }.toDouble() / 60.0

        (dailySafeSpend / recentDailyAvg.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    }
}

data class GoalSimulationResult(
    val goalId: Long,
    val confidenceScore: Float,
    val estimatedDateLabel: String,
    val monthlySavingsDelta: Long = 0L,
    val estimatedDate: LocalDate? = null
)

data class SimulationResult(
    val overallRecommendation: String,
    val goalResults: List<GoalSimulationResult>,
    val horizonDays: Int
)
