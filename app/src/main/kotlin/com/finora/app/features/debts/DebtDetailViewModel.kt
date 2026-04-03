package com.finora.app.features.debts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.debt.ComputeDebtMetricsUseCase
import com.finora.app.domain.usecase.debt.DebtMetrics
import com.finora.app.ui.navigation.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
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
    val payments: List<Transaction> = emptyList()
)

@HiltViewModel
class DebtDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val debtRepository: DebtRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val computeDebtMetrics: ComputeDebtMetricsUseCase
) : ViewModel() {

    private val debtId: Long = savedStateHandle.toRoute<Screen.DebtDetail>().debtId

    private val debtFlow = debtRepository.getAllDebts().map { list -> list.firstOrNull { it.id == debtId } }

    fun recordManualPayment(debt: Debt, amount: Long) {
        viewModelScope.launch {
            val newRemaining = (debt.remainingAmount - amount).coerceAtLeast(0L)
            val isCompleted = newRemaining == 0L
            debtRepository.updateProgress(debt.id, newRemaining, isCompleted)
            if (isCompleted) {
                debt.recurringRuleId?.let { rId ->
                    val rule = uiState.value.recurringRule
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

    fun deleteDebtWithRule(debt: Debt) {
        viewModelScope.launch {
            debt.recurringRuleId?.let { rId ->
                val rule = uiState.value.recurringRule
                rule?.let { recurringRuleRepository.deleteRecurringRule(it) }
            }
            debtRepository.deleteDebt(debt)
        }
    }

    val uiState: StateFlow<DebtDetailUiState> = combine(
        debtFlow,
        recurringRuleRepository.getAllRecurringRules(),
        transactionRepository.getAllTransactions()
    ) { debt, rules, transactions ->
        if (debt == null) return@combine DebtDetailUiState()
        val rule = debt.recurringRuleId?.let { rId -> rules.firstOrNull { it.id == rId } }
        val metrics = computeDebtMetrics(debt, rule)
        val payments = debt.recurringRuleId?.let { rId ->
            transactions.filter { it.recurringRuleId == rId }.sortedByDescending { it.occurredAt }
        } ?: emptyList()
        DebtDetailUiState(
            debt = debt,
            metrics = metrics,
            recurringRule = rule,
            payments = payments
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DebtDetailUiState())
}
