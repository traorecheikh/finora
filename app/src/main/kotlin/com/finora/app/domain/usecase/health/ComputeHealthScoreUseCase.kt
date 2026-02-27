package com.finora.app.domain.usecase.health

import com.finora.app.domain.model.*
import javax.inject.Inject
import kotlin.math.roundToInt

class ComputeHealthScoreUseCase @Inject constructor() {

    operator fun invoke(
        recentTransactions: List<Transaction>,
        budgetStatuses: List<BudgetStatus>,
        runwayDays: Double,
        currentBalance: Long,
        previousScore: Int?,
    ): HealthScore {
        val monthlyExpenses = recentTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountPositive }
            .coerceAtLeast(100_000L) // Default floor to avoid division by zero/insignificant values

        val savingsRate   = computeSavingsRate(recentTransactions)
        val budgetHealth  = computeWeightedBudgetHealth(budgetStatuses)
        val runwayHealth  = computeRunwayHealth(runwayDays)
        val balanceHealth = computeDynamicBalanceHealth(currentBalance, monthlyExpenses)

        val rawScore = (savingsRate * 0.30 + budgetHealth * 0.25 +
                        runwayHealth * 0.30 + balanceHealth * 0.15)
                        .coerceIn(0.0, 1.0)
        
        val finalScore = if (currentBalance < 0) {
            val debtDepth = (-currentBalance).toDouble() / monthlyExpenses.toDouble()
            val multiplier = when {
                debtDepth < 0.5 -> 0.70
                debtDepth < 2.0 -> 0.50
                else -> 0.30
            }
            (rawScore * multiplier * 100).roundToInt().coerceIn(0, 100)
        } else {
            (rawScore * 100).roundToInt()
        }

        val components = listOf(
            HealthScoreComponent("savings_rate",  savingsRate,  0.30, "Taux d'épargne"),
            HealthScoreComponent("budget_health", budgetHealth, 0.25, "Discipline budgétaire"),
            HealthScoreComponent("runway",        runwayHealth, 0.30, "Autonomie (Runway)"),
            HealthScoreComponent("balance",       balanceHealth, 0.15, "Sécurité (Épargne)"),
        )

        val delta = previousScore?.let { finalScore - it } ?: 0
        val trend = when {
            delta > 2  -> ScoreTrend.IMPROVING
            delta < -2 -> ScoreTrend.DECLINING
            else       -> ScoreTrend.STABLE
        }

        return HealthScore(
            value        = finalScore,
            components   = components,
            delta        = delta,
            deltaReasons = buildDeltaReasons(components, previousScore),
            trend        = trend,
        )
    }

    private fun computeSavingsRate(transactions: List<Transaction>): Double {
        val income  = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        if (income <= 0L) return 0.0
        return ((income - expense).toDouble() / income.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun computeWeightedBudgetHealth(budgetStatuses: List<BudgetStatus>): Double {
        if (budgetStatuses.isEmpty()) return 0.4
        val overBudgetCount = budgetStatuses.count { it.isOverBudget }
        val equalWeightScore = (budgetStatuses.size - overBudgetCount).toDouble() / budgetStatuses.size.toDouble()
        val maxOvershootRatio = budgetStatuses
            .filter { it.isOverBudget }
            .maxOfOrNull { it.spent.toDouble() / it.effectiveLimit.toDouble().coerceAtLeast(1.0) } ?: 1.0
        return if (maxOvershootRatio > 1.5) equalWeightScore * 0.8 else equalWeightScore
    }

    private fun computeRunwayHealth(runwayDays: Double): Double = when {
        runwayDays <= 0 -> 0.0
        runwayDays < 30 -> runwayDays / 30 * 0.2
        runwayDays < 180 -> 0.2 + (runwayDays - 30) / 150 * 0.8 // Scaling up to 6 months
        else            -> 1.0
    }

    private fun computeDynamicBalanceHealth(currentBalance: Long, monthlyExpenses: Long): Double {
        if (currentBalance <= 0) return 0.0
        val safetyBufferMonths = currentBalance.toDouble() / monthlyExpenses.toDouble()
        // 3 months of expenses = 100% score for this component
        return (safetyBufferMonths / 3.0).coerceIn(0.0, 1.0)
    }

    private fun buildDeltaReasons(
        components: List<HealthScoreComponent>,
        previousScore: Int?,
    ): List<String> {
        if (previousScore == null) return emptyList()
        return components.mapNotNull { c ->
            when {
                c.score < 0.4 -> "⚠ ${c.description} faible (${(c.score * 100).toInt()}%)"
                c.score > 0.8 -> "✓ ${c.description} excellent"
                else          -> null
            }
        }
    }
}
