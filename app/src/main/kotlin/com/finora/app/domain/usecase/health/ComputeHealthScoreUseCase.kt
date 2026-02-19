package com.finora.app.domain.usecase.health

import com.finora.app.domain.model.HealthScore
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.TransactionRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ComputeHealthScoreUseCase @Inject constructor(
    private val repository: TransactionRepository
) {
    operator fun invoke(): Flow<HealthScore> {
        return repository.getAllTransactions().map { transactions ->
            // Logic to compute health score
            HealthScore(value = 75.0, delta = 5.0)
        }
    }
}

class ComputeHealthScoreUseCase @Inject constructor() {

    operator fun invoke(
        recentTransactions: List<Transaction>,
        budgetStatuses: List<BudgetStatus>,
        runwayDays: Double,
        currentBalance: Double,
        previousScore: Int?,
    ): HealthScore {

        // ── Components ──────────────────────────────────────────────────────
        val savingsRate   = computeSavingsRate(recentTransactions)
        val budgetHealth  = computeBudgetHealth(budgetStatuses)
        val runwayHealth  = computeRunwayHealth(runwayDays)
        val balanceHealth = computeBalanceHealth(currentBalance)

        // TODO: Implement the weighting algorithm for the final health score.
        //
        // You need to assign weights to each component and compute a 0-100 score.
        // Consider the lifestyle-stability objective from the PRD:
        // - Should savings rate be weighted highest (wealth growth)?
        // - Should runway dominate when it drops below 30 days (stability)?
        // - Should budget health penalize overruns linearly or quadratically?
        // - Should a negative balance instantly floor the score to 0-10?
        //
        // Suggested signature:
        //   val rawScore = (savingsRate * weightA + budgetHealth * weightB +
        //                   runwayHealth * weightC + balanceHealth * weightD)
        //   .coerceIn(0.0, 1.0)
        //   val finalScore = (rawScore * 100).roundToInt()
        //
        // Target: ~5-8 lines deciding the weights and any special-case floors.
        val finalScore = 50   // placeholder — implement above

        val components = listOf(
            HealthScoreComponent("savings_rate",   savingsRate,   0.35, "Taux d'épargne"),
            HealthScoreComponent("budget_health",  budgetHealth,  0.25, "Respect budgets"),
            HealthScoreComponent("runway",         runwayHealth,  0.25, "Runway"),
            HealthScoreComponent("balance",        balanceHealth, 0.15, "Solde courant"),
        )

        val delta = previousScore?.let { finalScore - it } ?: 0
        val trend = when {
            delta > 2  -> ScoreTrend.IMPROVING
            delta < -2 -> ScoreTrend.DECLINING
            else       -> ScoreTrend.STABLE
        }
        val deltaReasons = buildDeltaReasons(components, previousScore)

        return HealthScore(
            value        = finalScore,
            components   = components,
            delta        = delta,
            deltaReasons = deltaReasons,
            trend        = trend,
        )
    }

    private fun computeSavingsRate(transactions: List<Transaction>): Double {
        val income  = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        if (income <= 0) return 0.0
        val rate = ((income - expense) / income).coerceIn(0.0, 1.0)
        return rate
    }

    private fun computeBudgetHealth(budgetStatuses: List<BudgetStatus>): Double {
        if (budgetStatuses.isEmpty()) return 0.7
        val healthyCount = budgetStatuses.count { !it.isOverBudget }
        return healthyCount.toDouble() / budgetStatuses.size
    }

    private fun computeRunwayHealth(runwayDays: Double): Double = when {
        runwayDays <= 0   -> 0.0
        runwayDays < 30   -> runwayDays / 30 * 0.3
        runwayDays < 90   -> 0.3 + (runwayDays - 30) / 60 * 0.5
        else              -> 1.0
    }

    private fun computeBalanceHealth(currentBalance: Double): Double = when {
        currentBalance <= 0 -> 0.0
        else                -> 1.0.coerceAtMost(currentBalance / 500_000)
    }

    private fun buildDeltaReasons(
        components: List<HealthScoreComponent>,
        previousScore: Int?,
    ): List<String> {
        if (previousScore == null) return emptyList()
        return components.mapNotNull { c ->
            when {
                c.value < 0.4 -> "⚠ ${c.label} faible (${(c.value * 100).toInt()}%)"
                c.value > 0.8 -> "✓ ${c.label} excellent"
                else          -> null
            }
        }
    }
}
