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
        val savingsRate   = computeSavingsRate(recentTransactions)
        val budgetHealth  = computeBudgetHealth(budgetStatuses)
        val runwayHealth  = computeRunwayHealth(runwayDays)
        val balanceHealth = computeBalanceHealth(currentBalance)

        val rawScore = (savingsRate * 0.35 + budgetHealth * 0.25 +
                        runwayHealth * 0.25 + balanceHealth * 0.15)
                        .coerceIn(0.0, 1.0)
        val finalScore = if (currentBalance <= 0)
            minOf((rawScore * 100).roundToInt(), 10)
        else
            (rawScore * 100).roundToInt()

        val components = listOf(
            HealthScoreComponent("savings_rate",  savingsRate,  0.35, "Taux d'épargne"),
            HealthScoreComponent("budget_health", budgetHealth, 0.25, "Respect budgets"),
            HealthScoreComponent("runway",        runwayHealth, 0.25, "Runway"),
            HealthScoreComponent("balance",       balanceHealth, 0.15, "Solde courant"),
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

    private fun computeBudgetHealth(budgetStatuses: List<BudgetStatus>): Double {
        if (budgetStatuses.isEmpty()) return 0.7
        val healthyCount = budgetStatuses.count { !it.isOverBudget }
        return healthyCount.toDouble() / budgetStatuses.size
    }

    private fun computeRunwayHealth(runwayDays: Double): Double = when {
        runwayDays <= 0 -> 0.0
        runwayDays < 30 -> runwayDays / 30 * 0.3
        runwayDays < 90 -> 0.3 + (runwayDays - 30) / 60 * 0.5
        else            -> 1.0
    }

    private fun computeBalanceHealth(currentBalance: Long): Double = when {
        currentBalance <= 0L -> 0.0
        else                 -> 1.0.coerceAtMost(currentBalance.toDouble() / 500_000.0)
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
