package com.finora.app.features.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: com.finora.app.data.local.datastore.PreferenceManager
) : ViewModel() {

    val categories: StateFlow<List<Category>> = categoryRepository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val zoneId: ZoneId get() = ZoneId.systemDefault()

    /** Expenses since the start of the previous period only (not the whole table). */
    private val recentExpenses = preferenceManager.paydayDay.flatMapLatest { payday ->
        val today = LocalDate.now(zoneId)
        val from = BudgetPeriods.earliestNeededStart(emptyList(), payday, today)
        transactionRepository.observeExpensesSince(from.atStartOfDay(zoneId).toInstant().toEpochMilli())
    }

    val budgetStatuses: StateFlow<List<BudgetStatus>> = combine(
        budgetRepository.getAllBudgets(),
        recentExpenses,
        preferenceManager.paydayDay
    ) { budgets, expenses, payday ->
        BudgetPeriods.statuses(budgets, expenses, payday, LocalDate.now(zoneId), zoneId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Net flow (income - expense) of the current payday cycle. */
    val monthlyNetFlow: StateFlow<Long> = preferenceManager.paydayDay.flatMapLatest { payday ->
        val window = BudgetPeriods.window(BudgetPeriod.MONTHLY, payday, LocalDate.now(zoneId))
        transactionRepository.observeTransactionsSince(window.startMs(zoneId))
    }.map { transactions ->
        transactions.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _lastDeleted = MutableStateFlow<Budget?>(null)
    /** Last deleted budget, restorable with [undoDelete]. */
    val lastDeleted: StateFlow<Budget?> = _lastDeleted.asStateFlow()

    private val _deletedEvents = MutableSharedFlow<Budget>(extraBufferCapacity = 4)
    /** Emits each deleted budget: show "Budget supprimé" + "Annuler" -> [undoDelete]. */
    val deletedEvents: SharedFlow<Budget> = _deletedEvents.asSharedFlow()

    /** Set while an insert runs, so a double tap cannot create the budget twice. */
    private val adding = AtomicBoolean(false)

    fun addBudget(period: BudgetPeriod, scope: BudgetScope, categoryId: Long?, limitAmount: Long, rolloverPolicy: RolloverPolicy) {
        if (scope == BudgetScope.CATEGORY && categoryId == null) return
        if (!adding.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                budgetRepository.insertBudget(
                    Budget(period = period, scope = scope, categoryId = if (scope == BudgetScope.CATEGORY) categoryId else null, limitAmount = limitAmount, rolloverPolicy = rolloverPolicy)
                )
            } finally {
                adding.set(false)
            }
        }
    }

    fun deleteBudget(budget: Budget) {
        viewModelScope.launch {
            budgetRepository.deleteBudget(budget)
            _lastDeleted.value = budget
            _deletedEvents.emit(budget)
        }
    }

    /** Restores the deleted budget with the same id and createdAt. */
    fun undoDelete(budget: Budget? = _lastDeleted.value) {
        val toRestore = budget ?: return
        _lastDeleted.value = null
        viewModelScope.launch { budgetRepository.insertBudget(toRestore) }
    }

    fun updateBudget(budget: Budget) {
        if (budget.scope == BudgetScope.CATEGORY && budget.categoryId == null) return
        viewModelScope.launch { budgetRepository.insertBudget(budget) }
    }
}
