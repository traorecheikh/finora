package com.finora.app.features.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.features.budgets.BudgetPeriods
import com.finora.app.features.goals.GoalAllocation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** One count per plan, for the one-line status of each row. Null until loaded. */
data class PlansUiState(
    val budgets: Int = 0,
    val budgetsOver: Int = 0,
    /** What is left in the budget that sums things up (the global one, or the only one); null otherwise. */
    val budgetLeft: Long? = null,
    val goalsInProgress: Int = 0,
    /** Reached goals still kept: counted too, so a list with only reached goals never reads "Aucun". */
    val goalsReached: Int = 0,
    val debtsActive: Int = 0,
    val iOwe: Long = 0L,
    val owedToMe: Long = 0L,
    val recurringActive: Int = 0,
    /** "Salaire, le 10 janvier": the next active recurring payment, null when none. */
    val nextRecurring: String? = null,
    val categories: Int = 0,
    val isLoaded: Boolean = false,
)

@HiltViewModel
class PlansViewModel @Inject constructor(
    budgetRepository: BudgetRepository,
    goalRepository: GoalRepository,
    debtRepository: DebtRepository,
    recurringRuleRepository: RecurringRuleRepository,
    categoryRepository: CategoryRepository,
    transactionRepository: TransactionRepository,
    preferenceManager: PreferenceManager,
) : ViewModel() {

    private val zoneId = ZoneId.systemDefault()
    /** Covers the current and previous monthly period (carryover) of every budget. */
    private val expensesStartMs = LocalDate.now(zoneId).minusDays(75).atStartOfDay(zoneId).toInstant().toEpochMilli()

    private val budgetCounts = combine(
        budgetRepository.getAllBudgets(),
        transactionRepository.observeExpensesSince(expensesStartMs),
        preferenceManager.paydayDay,
    ) { budgets, expenses, payday ->
        val statuses = BudgetPeriods.statuses(budgets, expenses, payday, LocalDate.now(zoneId), zoneId)
        val headline = statuses.firstOrNull { it.budget.scope == com.finora.app.domain.model.BudgetScope.GLOBAL }
            ?: statuses.singleOrNull()
        Triple(budgets.size, statuses.count { it.isOverBudget }, headline?.let { it.effectiveLimit - it.spent })
    }

    private val goalCount = combine(goalRepository.getAllGoals(), transactionRepository.observeBalance()) { goals, balance ->
        val all = GoalAllocation.applyTo(goals, balance)
        all.count { !it.isCompleted } to all.count { it.isCompleted }
    }

    val uiState: StateFlow<PlansUiState> = combine(
        budgetCounts,
        goalCount,
        debtRepository.getAllDebts(),
        recurringRuleRepository.getAllRecurringRules(),
        categoryRepository.getAllCategories(),
    ) { (budgets, over, left), (goals, reached), debts, rules, categories ->
        PlansUiState(
            budgets = budgets,
            budgetsOver = over,
            budgetLeft = left,
            goalsInProgress = goals,
            goalsReached = reached,
            debtsActive = debts.count { !it.isCompleted },
            iOwe = debts.filter { !it.isCompleted && it.direction == com.finora.app.domain.model.DebtDirection.I_OWE }.sumOf { it.remainingAmount },
            owedToMe = debts.filter { !it.isCompleted && it.direction == com.finora.app.domain.model.DebtDirection.THEY_OWE }.sumOf { it.remainingAmount },
            recurringActive = rules.count { it.isActive },
            nextRecurring = rules.filter { it.isActive }.minByOrNull { it.nextDate }?.let { r ->
                val day = java.time.Instant.ofEpochMilli(r.nextDate).atZone(zoneId).toLocalDate()
                val today = LocalDate.now(zoneId)
                val whenLabel = when (day) {
                    today -> "aujourd'hui"
                    today.plusDays(1) -> "demain"
                    else -> "le " + java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.FRENCH).format(day)
                }
                "${r.label}, $whenLabel"
            },
            categories = categories.size,
            isLoaded = true,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlansUiState())
}
