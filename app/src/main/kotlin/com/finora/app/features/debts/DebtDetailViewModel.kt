package com.finora.app.features.debts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.debt.ComputeDebtMetricsUseCase
import com.finora.app.domain.usecase.debt.DebtMetrics
import com.finora.app.ui.navigation.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DebtDetailUiState(
    val debt: Debt? = null,
    val metrics: DebtMetrics? = null,
    val recurringRule: RecurringRule? = null,
    /** Rule occurrences + manual payments, newest first. */
    val payments: List<Transaction> = emptyList(),
    /** What is still due; cap for the payment field. */
    val remainingAmount: Long = 0L,
    val isRecordingPayment: Boolean = false,
    val isLoading: Boolean = true
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class DebtDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val debtRepository: DebtRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val computeDebtMetrics: ComputeDebtMetricsUseCase,
    private val paymentSupport: DebtPaymentSupport
) : ViewModel() {

    private val debtId: Long = savedStateHandle.toRoute<Screen.DebtDetail>().debtId

    private val debtFlow = debtRepository.getAllDebts().map { list -> list.firstOrNull { it.id == debtId } }

    private val recording = MutableStateFlow(false)

    private val _events = MutableSharedFlow<DebtPaymentEvent>(extraBufferCapacity = 4)
    /** Payment outcomes; show [DebtPaymentSupport.messageFor] or the message text. */
    val events: SharedFlow<DebtPaymentEvent> = _events.asSharedFlow()

    private val _deleted = MutableStateFlow(false)
    /** True once the debt was deleted: navigate back. */
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    /** Check before submitting (e.g. warn "Dépasse le reste dû"). */
    fun checkPayment(amount: Long): DebtPaymentCheck {
        val debt = uiState.value.debt ?: return DebtPaymentCheck.Invalid
        return paymentSupport.check(debt, amount)
    }

    /**
     * Books one payment. Ignored while another one is running (double tap). The amount
     * is capped at the remaining amount; money they repay me is booked as income.
     */
    fun recordManualPayment(debt: Debt, amount: Long) {
        if (!recording.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                when (val event = paymentSupport.record(debt, amount)) {
                    is DebtPaymentEvent.Recorded -> _events.emit(event)
                    is DebtPaymentEvent.Message -> _events.emit(event)
                }
            } finally {
                recording.value = false
            }
        }
    }

    /** Marks the debt as settled without booking any payment; stops its repayment rule. */
    fun markCompleted(debt: Debt) {
        viewModelScope.launch {
            debtRepository.updateProgress(debt.id, 0L, true)
            uiState.value.recurringRule?.takeIf { it.id == debt.recurringRuleId }?.let {
                recurringRuleRepository.insertRecurringRule(it.copy(isActive = false))
            }
        }
    }

    /**
     * Deletes the debt and its repayment rule. Booked payments are kept in the
     * history (they are real money moves) but unlinked from the debt.
     */
    fun deleteDebtWithRule(debt: Debt) {
        viewModelScope.launch {
            debtRepository.deleteDebtKeepingPayments(debt.id)
            _deleted.value = true
        }
    }

    private val paymentsFlow = debtFlow.flatMapLatest { debt ->
        if (debt == null) flowOf(emptyList())
        else transactionRepository.observeDebtPayments(debt.id, debt.recurringRuleId)
    }

    val uiState: StateFlow<DebtDetailUiState> = combine(
        debtFlow,
        recurringRuleRepository.getAllRecurringRules(),
        paymentsFlow,
        recording
    ) { debt, rules, payments, isRecording ->
        if (debt == null) return@combine DebtDetailUiState(isLoading = false)
        val rule = debt.recurringRuleId?.let { rId -> rules.firstOrNull { it.id == rId } }
        val metrics = computeDebtMetrics(debt, rule)
        DebtDetailUiState(
            debt = debt,
            metrics = metrics,
            recurringRule = rule,
            payments = payments,
            remainingAmount = debt.remainingAmount,
            isRecordingPayment = isRecording,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DebtDetailUiState())
}
