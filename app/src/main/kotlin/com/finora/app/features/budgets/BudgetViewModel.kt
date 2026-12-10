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
    /** Raised after each successful save; the screen plays the success haptic then. */
    val saveSignal = com.finora.app.core.ui.SaveSignal()

    /**
     * What was spent last calendar month, for the whole budget or one category: shown as a
     * reference when choosing a limit, so the number is grounded in real spending.
     */
    /** Expenses of the last 30 days by category, to rank and annotate the category choice. */
    suspend fun spentByCategoryLast30Days(): Map<Long, Long> {
        val from = java.time.LocalDate.now().minusDays(30).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        return transactionRepository.getTransactionsSince(from)
            .filter { it.type == com.finora.app.domain.model.TransactionType.EXPENSE && it.categoryId != null }
            .groupBy { it.categoryId!! }
            .mapValues { (_, txs) -> txs.sumOf { it.amountPositive } }
    }

    suspend fun spentLastMonth(categoryId: Long?): Long {
        val zone = java.time.ZoneId.systemDefault()
        val first = java.time.YearMonth.now().minusMonths(1).atDay(1)
        val from = first.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = first.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return transactionRepository.getTransactionsSince(from)
            .filter { it.occurredAt < to && it.type == com.finora.app.domain.model.TransactionType.EXPENSE }
            .filter { categoryId == null || it.categoryId == categoryId }
            .sumOf { it.amountPositive }
    }


    val categories: StateFlow<List<Category>> = categoryRepository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val zoneId: ZoneId get() = ZoneId.systemDefault()

    /** Expenses since the start of the previous period only (not the whole table). */
    private val recentExpenses = preferenceManager.paydayDay.flatMapLatest { payday ->
        val today = LocalDate.now(zoneId)
        val from = BudgetPeriods.earliestNeededStart(emptyList(), payday, today)
        transactionRepository.observeExpensesSince(from.atStartOfDay(zoneId).toInstant().toEpochMilli())
    }

    /** null until the first database answer, so the screen never flashes its empty state. */
    private val loadedStatuses: StateFlow<List<BudgetStatus>?> = combine(
        budgetRepository.getAllBudgets(),
        recentExpenses,
        preferenceManager.paydayDay
    ) { budgets, expenses, payday ->
        BudgetPeriods.statuses(budgets, expenses, payday, LocalDate.now(zoneId), zoneId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val budgetStatuses: StateFlow<List<BudgetStatus>> = loadedStatuses
        .map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isLoading: StateFlow<Boolean> = loadedStatuses
        .map { it == null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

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
                saveSignal.saved()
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
        viewModelScope.launch { budgetRepository.insertBudget(budget); saveSignal.saved() }
    }
}
