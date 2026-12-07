package com.finora.app.features.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.CategoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.finora.app.data.local.datastore.PreferenceManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import javax.inject.Inject

data class ReportUiState(
    val year: Int = 2026,
    val netWorthStart: Long = 0L,
    val netWorthEnd: Long = 0L,
    val netWorthChangePercent: Double = 0.0,
    val totalIncome: Long = 0L,
    val totalExpense: Long = 0L,
    val totalSaved: Long = 0L,
    val bestMonthName: String = "",
    val bestMonthAmount: Long = 0L,
    val topCategoryName: String = "",
    val topCategoryPercent: Float = 0f,
    val topCategoryColor: Int? = null,
    val goalsAchievedCount: Int = 0,
    val totalGoalsCount: Int = 0,
    val savingsRate: Double = 0.0,
    val userName: String = "",
    val personality: FinancialPersonality = FinancialPersonality.STRATEGIST
)

enum class FinancialPersonality(val title: String, val description: String) {
    MONK("Le Moine 🧘", "Une discipline de fer. Ton taux d'épargne est exceptionnel."),
    GOURMET("Le Gourmand 🍕", "Tu sais profiter de la vie. L'alimentation est ton premier plaisir."),
    STRATEGIST("Le Stratège ♟️", "Chaque mouvement est calculé. Tes objectifs sont ta priorité."),
    HEDONIST("L'Hédoniste 🥂", "Le présent avant tout. Tes loisirs reflètent ton goût pour l'instant."),
    WHALE("La Baleine 🐳", "Un flux impressionnant. Tes revenus tirent ton patrimoine vers le haut.")
}

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val goalRepository: GoalRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val zoneId: ZoneId = ZoneId.systemDefault()
    private val reportYear: Int = LocalDate.now(zoneId).year
    /** Half-open year window [Jan 1 00:00, next Jan 1 00:00). */
    private val yearStartMs: Long = LocalDate.of(reportYear, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    private val nextYearStartMs: Long = LocalDate.of(reportYear + 1, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()

    /** Year transactions + net worth strictly before the year (SQL SUM). */
    private val yearData = transactionRepository.observeTransactionsBetween(yearStartMs, nextYearStartMs)
        .map { txs -> txs to transactionRepository.getBalanceBefore(yearStartMs) }

    val uiState: StateFlow<ReportUiState> = combine(
        yearData,
        goalRepository.getAllGoals(),
        categoryRepository.getAllCategories(),
        preferenceManager.userName
    ) { (yearTxs, balanceBeforeYear), goals, categories, name ->
        val now = LocalDate.now(zoneId)
        val year = reportYear
        val transactions = yearTxs

        // Even if empty, we want to show current year progress
        val incomeYear = yearTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expenseYear = yearTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }

        // Net worth on Jan 1 = everything strictly before the year. A user who joined this
        // year starts at 0; the first transaction is counted once, inside the year flows.
        val startWorth = balanceBeforeYear

        val endWorth = startWorth + (incomeYear - expenseYear)
        // Same goal allocation as the goals screens.
        val achievedGoals = com.finora.app.features.goals.GoalAllocation.allocate(goals, endWorth)
            .values.count { it.isCompleted }
        val changePercent = if (startWorth > 0L) ((endWorth - startWorth).toDouble() / startWorth.toDouble()) * 100.0 else 0.0
        
        val monthFlows = yearTxs.groupBy { 
            YearMonth.from(Instant.ofEpochMilli(it.occurredAt).atZone(zoneId))
        }.mapValues { (_, txs) ->
            val inc = txs.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
            val exp = txs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
            inc - exp
        }
        
        val bestMonth = monthFlows.maxByOrNull { it.value }
        val bestMonthName = bestMonth?.key?.month?.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.FRENCH) ?: "Aucun"
        
        // 12-month forward projection based on calendar-month pace (not only active months).
        val monthsElapsed = now.monthValue.coerceAtLeast(1)
        val avgMonthlySaved = (incomeYear - expenseYear).toDouble() / monthsElapsed.toDouble()
        val projection12m = endWorth + (avgMonthlySaved * 12.0).toLong()

        val catSpending = yearTxs.filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.categoryId }
            .mapValues { it.value.sumOf { it.amountPositive } }
        
        val topCatId = catSpending.maxByOrNull { it.value }?.key
        val topCat = categories.find { it.id == topCatId }
        val topCatName = topCat?.name ?: "Autres"
        val topCatPercent = if (expenseYear > 0) (catSpending[topCatId] ?: 0L).toFloat() / expenseYear.toFloat() else 0f
        
        val savingsRate = if (incomeYear > 0) (incomeYear - expenseYear).toDouble() / incomeYear.toDouble() else 0.0
        
        val personality = when {
            savingsRate > 0.4 -> FinancialPersonality.MONK
            topCatName == "Alimentation" || topCatName == "Restaurant" -> FinancialPersonality.GOURMET
            achievedGoals > 0 -> FinancialPersonality.STRATEGIST
            topCatName == "Loisirs" || topCatName == "Voyage" -> FinancialPersonality.HEDONIST
            incomeYear > 5_000_000L -> FinancialPersonality.WHALE
            else -> FinancialPersonality.STRATEGIST
        }

        FinanceDebugLogger.logCalc(
            "report.compute",
            linkedMapOf(
                "year" to year,
                "txCount" to transactions.size,
                "yearTxCount" to yearTxs.size,
                "goalsCount" to goals.size,
                "categoriesCount" to categories.size,
                "startWorth" to startWorth,
                "endWorth" to endWorth,
                "incomeYear" to incomeYear,
                "expenseYear" to expenseYear,
                "netYear" to (incomeYear - expenseYear),
                "changePct" to "%.2f".format(java.util.Locale.US, changePercent),
                "monthsElapsed" to monthsElapsed,
                "avgMonthlySaved" to "%.2f".format(java.util.Locale.US, avgMonthlySaved),
                "projection12m" to projection12m,
                "bestMonth" to bestMonthName,
                "bestMonthAmount" to (bestMonth?.value ?: 0L),
                "topCategory" to topCatName,
                "topCategoryPct" to "%.2f".format(java.util.Locale.US, topCatPercent * 100f),
                "savingsRatePct" to "%.2f".format(java.util.Locale.US, savingsRate * 100.0),
                "personality" to personality.name
            )
        )

        ReportUiState(
            year = year,
            netWorthStart = startWorth,
            netWorthEnd = endWorth,
            netWorthChangePercent = changePercent,
            totalIncome = incomeYear,
            totalExpense = expenseYear,
            totalSaved = projection12m, // Re-purposing totalSaved for UI projection if needed or keep separate
            bestMonthName = bestMonthName.replaceFirstChar { it.uppercase() },
            bestMonthAmount = bestMonth?.value ?: 0L,
            topCategoryName = topCatName,
            topCategoryPercent = topCatPercent,
            topCategoryColor = topCat?.color,
            goalsAchievedCount = achievedGoals,
            totalGoalsCount = goals.size,
            savingsRate = savingsRate,
            userName = name ?: "Investisseur",
            personality = personality
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReportUiState()
    )
}
