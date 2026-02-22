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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class BudgetViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository
) : ViewModel() {

    val categories: StateFlow<List<Category>> = categoryRepository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val budgetStatuses: StateFlow<List<BudgetStatus>> = combine(
        budgetRepository.getAllBudgets(),
        transactionRepository.getAllTransactions()
    ) { budgets, transactions ->
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        budgets.map { budget ->
            val periodStart = when (budget.period) {
                BudgetPeriod.WEEKLY -> today.minusDays(today.dayOfWeek.value.toLong() - 1)
                BudgetPeriod.MONTHLY -> today.withDayOfMonth(1)
            }.atStartOfDay(zoneId).toInstant().toEpochMilli()

            val spent = transactions
                .filter { it.type == TransactionType.EXPENSE }
                .filter { it.occurredAt >= periodStart }
                .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                .sumOf { it.amountPositive }

            BudgetStatus(budget, spent)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addBudget(period: BudgetPeriod, scope: BudgetScope, categoryId: Long?, limitAmount: Double, rolloverPolicy: RolloverPolicy) {
        viewModelScope.launch {
            budgetRepository.insertBudget(
                Budget(period = period, scope = scope, categoryId = if (scope == BudgetScope.CATEGORY) categoryId else null, limitAmount = limitAmount, rolloverPolicy = rolloverPolicy)
            )
        }
    }

    fun deleteBudget(budget: Budget) {
        viewModelScope.launch { budgetRepository.deleteBudget(budget) }
    }
}
