package com.finora.app.core.ai

import android.content.Context
import android.util.Log
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class CoreIdentityEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository
) {
    /**
     * Savings Momentum (The Pulse):
     * Reflects how your current daily behavior compares to your income safety.
     */
    suspend fun getSavingsMomentum(): Float = withContext(Dispatchers.Default) {
        val transactions = transactionRepository.getAllTransactions().first()
        val allRules = recurringRuleRepository.getAllRecurringRules().first().filter { it.isActive }
        val incomeRules = allRules.filter { it.type == TransactionType.INCOME }
        
        val totalMonthlyIncome = incomeRules.sumOf { it.amountPositive }.toDouble().coerceAtLeast(1.0)
        val dailySafeSpend = (totalMonthlyIncome * 0.4) / 30.0 // 40% is the target 'Safe' threshold

        val recentExpenses = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= System.currentTimeMillis() - (7L * 24 * 3600 * 1000) }
        val recentDailyAvg = recentExpenses.sumOf { it.amountPositive }.toDouble() / 7.0

        // 1.0 = Perfect Momentum (Spending less than safe limit), 0.0 = Bad Momentum
        val result = (dailySafeSpend / recentDailyAvg.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
        Log.i("FinoraDeepDebug", "MOMENTUM: safe=$dailySafeSpend, recent=$recentDailyAvg, result=$result")
        result
    }

    /**
     * Neural Simulation (RL Proxy) - Long Horizon (365 days):
     * Accurate prediction including smart burn rate and large-amount formatting.
     */
    suspend fun simulateOptimalPath(currentBalance: Long, goalTarget: Long): SimulationResult = withContext(Dispatchers.Default) {
        val transactions = transactionRepository.getAllTransactions().first()
        val allRules = recurringRuleRepository.getAllRecurringRules().first().filter { it.isActive }
        val incomeRules = allRules.filter { it.type == TransactionType.INCOME }
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE }
        
        val totalMonthlyIncome = incomeRules.sumOf { it.amountPositive }.toDouble().coerceAtLeast(1.0)

        // --- ELITE BURN RATE (Corrected for CEOs) ---
        val historyStart = transactions.minOfOrNull { it.occurredAt } ?: System.currentTimeMillis()
        val daysInApp = ((System.currentTimeMillis() - historyStart) / (24 * 3600 * 1000L)).coerceAtLeast(1)
        val totalSpent = expenses.sumOf { it.amountPositive }
        
        val actualDailyAvg = totalSpent.toDouble() / daysInApp.toDouble()
        // Bayesian Prior: Lowered to 35% for high-potential users
        val priorDailyAvg = (totalMonthlyIncome * 0.35) / 30.0
        
        val weight = (daysInApp.toDouble() / 10.0).coerceIn(0.1, 1.0)
        val smartDailySpend = (actualDailyAvg * weight) + (priorDailyAvg * (1.0 - weight))
        // --------------------------------------------

        val now = LocalDate.now()
        val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
        
        var successDaysCount = 0
        val reachDayProjections = mutableListOf<Int>()

        for (sim in 1..1000) {
            var simulatedBalance = currentBalance.toDouble()
            var reached = false
            for (day in 1..365) {
                val simDate = now.plusDays(day.toLong())
                incomeRules.forEach { if (simDate.dayOfMonth == Instant.ofEpochMilli(it.nextDate).atZone(ZoneId.systemDefault()).dayOfMonth) simulatedBalance += it.amountPositive }
                val noise = (Math.random() - 0.5) * 0.3
                simulatedBalance -= (smartDailySpend * (1.0 + noise)).coerceAtLeast(0.0)
                if (simulatedBalance >= goalTarget) {
                    reachDayProjections.add(day); reached = true; break
                }
                if (simulatedBalance <= 0) break
            }
            if (reached) successDaysCount++
        }

        val confidence = successDaysCount / 1000f
        val avgDaysToReach = if (reachDayProjections.isNotEmpty()) reachDayProjections.average().toInt() else 0
        val estimatedDate = if (avgDaysToReach > 0) now.plusDays(avgDaysToReach.toLong()) else null

        // Format goal display (Milliard support)
        val goalFormatted = when {
            goalTarget >= 1_000_000_000 -> "${"%.1f".format(goalTarget / 1_000_000_000.0)} Mrd"
            goalTarget >= 1_000_000 -> "${(goalTarget / 1_000_000)}M"
            else -> goalTarget.formatFcfa()
        }

        val dateLabel = estimatedDate?.let { 
            "Atteint vers ${it.format(monthFormatter)} ($goalFormatted)"
        } ?: "Objectif $goalFormatted distant (> 1 an)"

        SimulationResult(
            confidenceScore = confidence,
            recommendation = if (confidence > 0.8) "Trajectoire d'élite confirmée." else "Ton rythme actuel demande un ajustement.",
            estimatedDateLabel = dateLabel,
            horizonDays = 365
        )
    }
}

data class SimulationResult(
    val confidenceScore: Float,
    val recommendation: String,
    val estimatedDateLabel: String,
    val horizonDays: Int
)
