package com.finora.app.features.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.debt.ComputeDebtMetricsUseCase
import com.finora.app.domain.usecase.debt.DebtMetrics
import com.finora.app.domain.usecase.debt.ReimbursementPlan
import com.finora.app.domain.usecase.debt.SuggestDebtReimbursementUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class DebtsViewModel @Inject constructor(
    private val debtRepository: DebtRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val suggestReimbursement: SuggestDebtReimbursementUseCase,
    private val computeDebtMetrics: ComputeDebtMetricsUseCase,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    val debts: StateFlow<List<Debt>> = debtRepository.getAllDebts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allRules: StateFlow<List<RecurringRule>> = recurringRuleRepository.getAllRecurringRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories: StateFlow<List<Category>> = categoryRepository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val metrics: StateFlow<Map<Long, DebtMetrics>> = combine(debts, allRules) { debtList, rules ->
        val rulesById = rules.associateBy { it.id }
        debtList.associate { debt ->
            val rule = debt.recurringRuleId?.let { rulesById[it] }
            debt.id to computeDebtMetrics(debt, rule)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val monthlySurplus: StateFlow<Long> = transactionRepository.getAllTransactions().map { transactions ->
        val zoneId = ZoneId.systemDefault()
        val monthStartMs = LocalDate.now(zoneId).withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val income = transactions.filter { it.type == TransactionType.INCOME && it.occurredAt >= monthStartMs }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= monthStartMs }.sumOf { it.amountPositive }
        income - expense
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    fun getSuggestedPlans(amount: Long, deadlineDate: Long?, dailySafeSpend: Long, startDate: LocalDate? = null): List<ReimbursementPlan> =
        suggestReimbursement(amount, deadlineDate, dailySafeSpend, startDate)

    fun addDebt(
        label: String,
        counterparty: String,
        direction: DebtDirection,
        amount: Long,
        deadlineDate: Long?,
        notes: String?,
        selectedPlan: ReimbursementPlan?,
        startDate: LocalDate?,
        categoryId: Long?
    ) {
        viewModelScope.launch {
            val zoneId = ZoneId.systemDefault()
            val now = System.currentTimeMillis()

            var ruleId: Long? = null
            if (selectedPlan != null && direction == DebtDirection.I_OWE) {
                val resolvedStart = startDate ?: LocalDate.now(zoneId)
                val nextDateMs = resolvedStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
                ruleId = recurringRuleRepository.insertRecurringRuleAndGetId(
                    RecurringRule(
                        label = "Remboursement: $label",
                        type = TransactionType.EXPENSE,
                        amountPositive = selectedPlan.amountPerPeriod,
                        cadence = selectedPlan.cadence,
                        nextDate = nextDateMs,
                        categoryId = categoryId,
                        isActive = true
                    )
                )
            }

            val debtId = debtRepository.insertDebt(
                Debt(
                    label = label,
                    counterparty = counterparty,
                    direction = direction,
                    originalAmount = amount,
                    remainingAmount = amount,
                    createdAt = now,
                    deadlineDate = deadlineDate,
                    notes = notes?.takeIf { it.isNotBlank() },
                    isCompleted = false,
                    recurringRuleId = ruleId,
                    categoryId = categoryId
                )
            )

            if (ruleId != null) {
                val existingRule = allRules.value.firstOrNull { it.id == ruleId }
                existingRule?.let {
                    recurringRuleRepository.insertRecurringRule(it.copy(debtId = debtId))
                }
            }
        }
    }

    fun markCompleted(debt: Debt) {
        viewModelScope.launch {
            debtRepository.updateProgress(debt.id, 0L, true)
            debt.recurringRuleId?.let { rId ->
                val rule = allRules.value.firstOrNull { it.id == rId }
                rule?.let { recurringRuleRepository.insertRecurringRule(it.copy(isActive = false)) }
            }
        }
    }

    fun deleteDebt(debt: Debt) {
        viewModelScope.launch {
            debt.recurringRuleId?.let { ruleId ->
                val rule = allRules.value.firstOrNull { it.id == ruleId }
                rule?.let { recurringRuleRepository.deleteRecurringRule(it) }
            }
            debtRepository.deleteDebt(debt)
        }
    }

    fun recordManualPayment(debt: Debt, amount: Long) {
        viewModelScope.launch {
            val newRemaining = (debt.remainingAmount - amount).coerceAtLeast(0L)
            val isCompleted = newRemaining == 0L
            debtRepository.updateProgress(debt.id, newRemaining, isCompleted)
            if (isCompleted) {
                debt.recurringRuleId?.let { rId ->
                    val rule = allRules.value.firstOrNull { it.id == rId }
                    rule?.let { recurringRuleRepository.insertRecurringRule(it.copy(isActive = false)) }
                }
            }
            transactionRepository.insertTransaction(
                Transaction(
                    occurredAt = System.currentTimeMillis(),
                    amountPositive = amount,
                    type = TransactionType.EXPENSE,
                    categoryId = debt.categoryId ?: 0L,
                    merchant = debt.label,
                    note = "Remboursement: ${debt.label}",
                    source = "manual"
                )
            )
        }
    }
}
