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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class BudgetViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: com.finora.app.data.local.datastore.PreferenceManager
) : ViewModel() {

    val categories: StateFlow<List<Category>> = categoryRepository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val budgetStatuses: StateFlow<List<BudgetStatus>> = combine(
        budgetRepository.getAllBudgets(),
        transactionRepository.getAllTransactions(),
        preferenceManager.paydayDay
    ) { budgets, transactions, payday ->
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        
        budgets.map { budget ->
            val periodStart = when (budget.period) {
                BudgetPeriod.WEEKLY -> today.minusDays(today.dayOfWeek.value.toLong() - 1)
                BudgetPeriod.MONTHLY -> {
                    val currentMonthPayday = if (payday <= today.lengthOfMonth()) {
                        today.withDayOfMonth(payday)
                    } else {
                        today.withDayOfMonth(today.lengthOfMonth())
                    }
                    
                    if (today.isBefore(currentMonthPayday)) {
                        currentMonthPayday.minusMonths(1)
                    } else {
                        currentMonthPayday
                    }
                }
            }.atStartOfDay(zoneId).toInstant().toEpochMilli()

            val currentSpent = transactions
                .filter { it.type == TransactionType.EXPENSE }
                .filter { it.occurredAt >= periodStart }
                .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                .sumOf { it.amountPositive }

            var rolloverBalance = 0L
            if (budget.rolloverPolicy == RolloverPolicy.CARRYOVER) {
                val historicalSpent = transactions
                    .filter { it.type == TransactionType.EXPENSE }
                    .filter { it.occurredAt in budget.createdAt until periodStart }
                    .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                    .sumOf { it.amountPositive }
                
                val creationDate = Instant.ofEpochMilli(budget.createdAt).atZone(zoneId).toLocalDate()
                
                val periodsPassed = when (budget.period) {
                    BudgetPeriod.WEEKLY -> java.time.temporal.ChronoUnit.WEEKS.between(creationDate, today)
                    BudgetPeriod.MONTHLY -> java.time.temporal.ChronoUnit.MONTHS.between(creationDate, today)
                }.coerceAtLeast(0L)
                
                val totalHistoricalLimit = periodsPassed * budget.limitAmount
                rolloverBalance = (totalHistoricalLimit - historicalSpent)
            }

            val effectiveLimit = budget.limitAmount + rolloverBalance
            
            BudgetStatus(
                budget = budget,
                spent = currentSpent,
                effectiveLimit = effectiveLimit
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monthlyNetFlow: StateFlow<Long> = combine(
        transactionRepository.getAllTransactions(),
        preferenceManager.paydayDay
    ) { transactions, payday ->
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val cycleStart = run {
            val currentMonthPayday = if (payday <= today.lengthOfMonth()) {
                today.withDayOfMonth(payday)
            } else {
                today.withDayOfMonth(today.lengthOfMonth())
            }
            if (today.isBefore(currentMonthPayday)) currentMonthPayday.minusMonths(1) else currentMonthPayday
        }.atStartOfDay(zoneId).toInstant().toEpochMilli()

        val income = transactions
            .filter { it.occurredAt >= cycleStart }
            .filter { it.type == TransactionType.INCOME }
            .sumOf { it.amountPositive }
        val expense = transactions
            .filter { it.occurredAt >= cycleStart }
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountPositive }
        income - expense
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    fun addBudget(period: BudgetPeriod, scope: BudgetScope, categoryId: Long?, limitAmount: Long, rolloverPolicy: RolloverPolicy) {
        viewModelScope.launch {
            budgetRepository.insertBudget(
                Budget(period = period, scope = scope, categoryId = if (scope == BudgetScope.CATEGORY) categoryId else null, limitAmount = limitAmount, rolloverPolicy = rolloverPolicy)
            )
        }
    }

    fun deleteBudget(budget: Budget) {
        viewModelScope.launch { budgetRepository.deleteBudget(budget) }
    }

    fun updateBudget(budget: Budget) {
        viewModelScope.launch { budgetRepository.insertBudget(budget) }
    }
}
