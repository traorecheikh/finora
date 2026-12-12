package com.finora.app.domain.usecase.health

import com.finora.app.core.compat.format

import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.*
import com.finora.app.domain.usecase.shared.buildExpenseWindowProfile
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import kotlin.math.roundToInt

class ComputeHealthScoreUseCase() {

    operator fun invoke(
        recentTransactions: List<Transaction>,
        budgetStatuses: List<BudgetStatus>,
        runwayDays: Double,
        currentBalance: Long,
        liquidityRatio: Double? = null,
        previousScore: Int?,
    ): HealthScore {
        val zoneId = ZoneId.systemDefault()
        val latestObservedDate = recentTransactions
            .maxOfOrNull { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
            ?: LocalDate.now(zoneId)
        val monthlyExpenses = buildExpenseWindowProfile(
            transactions = recentTransactions,
            now = latestObservedDate,
            zoneId = zoneId,
            windowDays = 30,
            includeToday = true
        ).adjustedTotal
            .coerceAtLeast(30_000L) // Lower floor: keeps score fair for frugal users while avoiding divide-by-zero

        val savingsRate   = computeSavingsRate(recentTransactions)
        val budgetHealth  = computeWeightedBudgetHealth(budgetStatuses)
        val runwayHealth  = computeRunwayHealth(runwayDays)
        val computedLiquidityRatio = liquidityRatio ?: computeLiquidityRatio(currentBalance, monthlyExpenses)
        val liquidityHealth = computeLiquidityHealth(computedLiquidityRatio)

        val weighted = savingsRate * 0.32 + budgetHealth * 0.24 + runwayHealth * 0.30 + liquidityHealth * 0.14
        val rawScore = if (weighted.isFinite()) weighted.coerceIn(0.0, 1.0) else 0.0

        val finalScore = if (currentBalance < 0) {
            // Negate as Double: -Long.MIN_VALUE overflows back to a negative Long.
            val debtDepth = -currentBalance.toDouble() / monthlyExpenses.toDouble()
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
            HealthScoreComponent("savings_rate",  savingsRate,  0.32, "Taux d'épargne"),
            HealthScoreComponent("budget_health", budgetHealth, 0.24, "Discipline budgétaire"),
            HealthScoreComponent("runway",        runwayHealth, 0.30, "Autonomie financière"),
            HealthScoreComponent("liquidity",     liquidityHealth, 0.14, "Liquidité (mois de dépenses)"),
        )

        val delta = previousScore?.let { finalScore - it } ?: 0
        val trend = when {
            delta > 2  -> ScoreTrend.IMPROVING
            delta < -2 -> ScoreTrend.DECLINING
            else       -> ScoreTrend.STABLE
        }

        FinanceDebugLogger.logCalc(
            "health.compute",
            linkedMapOf(
                "recentTxCount" to recentTransactions.size,
                "budgetStatusCount" to budgetStatuses.size,
                "runwayDays" to "%.2f".format(com.finora.app.core.compat.Locale.US, runwayDays),
                "currentBalance" to currentBalance,
                "monthlyExpenses" to monthlyExpenses,
                "savingsRate" to "%.4f".format(com.finora.app.core.compat.Locale.US, savingsRate),
                "budgetHealth" to "%.4f".format(com.finora.app.core.compat.Locale.US, budgetHealth),
                "runwayHealth" to "%.4f".format(com.finora.app.core.compat.Locale.US, runwayHealth),
                "liquidityRatio" to "%.4f".format(com.finora.app.core.compat.Locale.US, computedLiquidityRatio),
                "liquidityHealth" to "%.4f".format(com.finora.app.core.compat.Locale.US, liquidityHealth),
                "rawScore" to "%.4f".format(com.finora.app.core.compat.Locale.US, rawScore),
                "finalScore" to finalScore,
                "previousScore" to previousScore,
                "delta" to delta,
                "trend" to trend
            )
        )

        return HealthScore(
            value        = finalScore,
            components   = components,
            delta        = delta,
            deltaReasons = buildDeltaReasons(components, previousScore),
            trend        = trend,
        )
    }

    private fun computeSavingsRate(transactions: List<Transaction>): Double {
        val income  = transactions.filter { it.type == TransactionType.INCOME && it.source != "initial" }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE && it.source != "initial" }.sumOf { it.amountPositive }
        if (income <= 0L) return 0.0
        return ((income.toDouble() - expense.toDouble()) / income.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun computeWeightedBudgetHealth(budgetStatuses: List<BudgetStatus>): Double {
        if (budgetStatuses.isEmpty()) return 0.4
        val overBudgetCount = budgetStatuses.count { it.isOverBudget }
        val equalWeightScore = (budgetStatuses.size - overBudgetCount).toDouble() / budgetStatuses.size.toDouble()
        val maxOvershootRatio = budgetStatuses
            .filter { it.isOverBudget }
            .maxOfOrNull { it.spent.toDouble() / it.effectiveLimit.toDouble().coerceAtLeast(1.0) } ?: 1.0
        if (!equalWeightScore.isFinite()) return 0.0
        return if (maxOvershootRatio > 1.5) equalWeightScore * 0.8 else equalWeightScore
    }

    /** NaN (no data / 0 divided by 0) earns nothing; +Infinity (no spending at all) is full runway. */
    private fun computeRunwayHealth(runwayDays: Double): Double = when {
        runwayDays.isNaN() -> 0.0
        runwayDays <= 0 -> 0.0
        runwayDays < 30 -> runwayDays / 30 * 0.2
        runwayDays < 180 -> 0.2 + (runwayDays - 30) / 150 * 0.8 // Scaling up to 6 months
        else            -> 1.0
    }

    private fun computeLiquidityRatio(currentBalance: Long, monthlyExpenses: Long): Double {
        if (currentBalance <= 0L || monthlyExpenses <= 0L) return 0.0
        return currentBalance.toDouble() / monthlyExpenses.toDouble()
    }

    private fun computeLiquidityHealth(liquidityRatio: Double): Double {
        if (liquidityRatio.isNaN() || liquidityRatio <= 0.0) return 0.0
        // 3x monthly expenses = full points for liquidity
        return (liquidityRatio / 3.0).coerceIn(0.0, 1.0)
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
