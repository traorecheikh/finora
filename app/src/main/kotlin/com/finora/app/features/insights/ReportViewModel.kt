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

    val uiState: StateFlow<ReportUiState> = combine(
        transactionRepository.getAllTransactions(),
        goalRepository.getAllGoals(),
        categoryRepository.getAllCategories(),
        preferenceManager.userName
    ) { transactions, goals, categories, name ->
        val zoneId = ZoneId.systemDefault()
        val now = LocalDate.now(zoneId)
        val year = now.year
        
        val yearTxs = transactions.filter {
            Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).year == year
        }
        
        // Even if empty, we want to show current year progress
        val incomeYear = yearTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expenseYear = yearTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        
        val txsBeforeYear = transactions.filter {
            Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).year < year
        }
        var startWorth = txsBeforeYear.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        
        // If user joined this year, fallback to signed value of first transaction.
        if (startWorth == 0L && yearTxs.isNotEmpty()) {
            val firstTx = yearTxs.minBy { it.occurredAt }
            startWorth = if (firstTx.type == TransactionType.INCOME) firstTx.amountPositive else -firstTx.amountPositive
        }

        val endWorth = startWorth + (incomeYear - expenseYear)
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
            goals.any { it.isCompleted } -> FinancialPersonality.STRATEGIST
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
            goalsAchievedCount = goals.count { it.isCompleted },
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
