package com.finora.app.features.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    private val transactionRepository: TransactionRepository,
    private val paymentSupport: DebtPaymentSupport
) : ViewModel() {
    /** Raised after each successful save; the screen plays the success haptic then. */
    val saveSignal = com.finora.app.core.ui.SaveSignal()


    /** null until the first database answer, so the screen never flashes its empty state. */
    private val loadedDebts: StateFlow<List<Debt>?> = debtRepository.getAllDebts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val debts: StateFlow<List<Debt>> = loadedDebts
        .map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isLoading: StateFlow<Boolean> = loadedDebts
        .map { it == null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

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

    private val monthStartMs: Long = LocalDate.now(ZoneId.systemDefault()).withDayOfMonth(1)
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val monthlySurplus: StateFlow<Long> = transactionRepository.observeTransactionsSince(monthStartMs).map { transactions ->
        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        income - expense
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _busyDebtIds = MutableStateFlow<Set<Long>>(emptySet())
    /** Debts with a payment being booked; disable their pay buttons. */
    val busyDebtIds: StateFlow<Set<Long>> = _busyDebtIds.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    /** True while addDebt runs; disable the save button. */
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _events = MutableSharedFlow<DebtPaymentEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<DebtPaymentEvent> = _events.asSharedFlow()

    fun checkPayment(debt: Debt, amount: Long): DebtPaymentCheck = paymentSupport.check(debt, amount)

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
        categoryId: Long?,
        /** Repaid before it was noted here; the debt starts at amount - alreadyPaid. */
        alreadyPaid: Long = 0L,
        interestRatePercent: Double? = null,
        /** Day of the month of a month-based plan (31 = last day); the start date's day when null. */
        anchorDay: Int? = null
    ) {
        if (!_isSaving.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
          try {
            val zoneId = ZoneId.systemDefault()
            val now = System.currentTimeMillis()

            var ruleId: Long? = null
            if (selectedPlan != null && direction == DebtDirection.I_OWE) {
                val resolvedStart = startDate ?: LocalDate.now(zoneId)
                val nextDateMs = resolvedStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
                ruleId = recurringRuleRepository.insertRecurringRuleAndGetId(
                    RecurringRule(
                        label = "Remboursement · $label",
                        type = TransactionType.EXPENSE,
                        amountPositive = selectedPlan.amountPerPeriod,
                        cadence = selectedPlan.cadence,
                        nextDate = nextDateMs,
                        categoryId = categoryId,
                        isActive = true,
                        anchorDay = anchorDay ?: resolvedStart.dayOfMonth
                    )
                )
            }

            val remaining = com.finora.app.domain.usecase.debt.DebtAmounts.remainingForNew(amount, alreadyPaid)
            val debtId = debtRepository.insertDebt(
                Debt(
                    label = label,
                    counterparty = counterparty,
                    direction = direction,
                    originalAmount = amount,
                    remainingAmount = remaining,
                    createdAt = now,
                    deadlineDate = deadlineDate,
                    notes = notes?.takeIf { it.isNotBlank() },
                    isCompleted = remaining == 0L,
                    recurringRuleId = ruleId,
                    categoryId = categoryId,
                    interestRatePercent = interestRatePercent?.takeIf { it > 0.0 }
                )
            )

            if (ruleId != null && selectedPlan != null) {
                // Link the rule to its debt (the rule list flow may not contain it yet).
                val resolvedStart = startDate ?: LocalDate.now(zoneId)
                recurringRuleRepository.insertRecurringRule(
                    RecurringRule(
                        id = ruleId,
                        label = "Remboursement · $label",
                        type = TransactionType.EXPENSE,
                        amountPositive = selectedPlan.amountPerPeriod,
                        cadence = selectedPlan.cadence,
                        nextDate = resolvedStart.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                        categoryId = categoryId,
                        isActive = true,
                        debtId = debtId,
                        anchorDay = anchorDay ?: resolvedStart.dayOfMonth
                    )
                )
            }
            saveSignal.saved()
          } finally {
            _isSaving.value = false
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

    /** Deletes the debt and its rule; booked payments stay in the history, unlinked. */
    fun deleteDebt(debt: Debt) {
        viewModelScope.launch {
            debtRepository.deleteDebtKeepingPayments(debt.id)
        }
    }

    /** One payment at a time per debt; capped at the remaining amount; income when they owe me. */
    fun recordManualPayment(debt: Debt, amount: Long, occurredAt: Long = System.currentTimeMillis()) {
        var acquired = false
        _busyDebtIds.update { current ->
            acquired = debt.id !in current
            if (acquired) current + debt.id else current
        }
        if (!acquired) return
        viewModelScope.launch {
            try {
                _events.emit(paymentSupport.record(debt, amount, occurredAt))
            } finally {
                _busyDebtIds.update { it - debt.id }
            }
        }
    }
}
