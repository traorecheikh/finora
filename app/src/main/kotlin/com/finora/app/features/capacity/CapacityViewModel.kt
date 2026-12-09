package com.finora.app.features.capacity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.capacity.PurchasingPower
import com.finora.app.domain.usecase.forecast.PredictSalaryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** What-if inputs, as typed (digits only). Empty = unchanged. */
data class ScenarioInput(
    val income: String = "",
    val extraCharges: String = "",
    val removedCharges: String = "",
    val loanAmount: String = "",
    val loanMonths: String = "",
    val loanRate: String = "",
) {
    val isEmpty: Boolean get() = listOf(income, extraCharges, removedCharges, loanAmount).all { it.isBlank() }
    val months: Int get() = loanMonths.toIntOrNull()?.coerceIn(1, 360) ?: DEFAULT_MONTHS
    /** "9", "9,5" or "9.5" (% per year). */
    val rate: Double get() = loanRate.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0

    companion object {
        const val DEFAULT_MONTHS = 48
    }
}

data class CapacityUiState(
    val budget: PurchasingPower.Budget? = null,
    /** Total still to repay (debts I owe) and still to receive (money I lent). */
    val iOwe: Long = 0L,
    val owedToMe: Long = 0L,
    val input: ScenarioInput = ScenarioInput(),
    val loanRepayment: Long = 0L,
    /** Null while the simulator is empty. */
    val after: PurchasingPower.Budget? = null,
    val isLoaded: Boolean = false,
) {
    /** Largest loan whose repayment fits the 30 % limit, over the simulator's duration and rate. */
    val maxLoan: Long get() = budget?.let { PurchasingPower.maxPrincipal(it.roomForNewLoan, input.months, input.rate) } ?: 0L
}

@HiltViewModel
class CapacityViewModel @Inject constructor(
    transactionRepository: TransactionRepository,
    recurringRuleRepository: RecurringRuleRepository,
    debtRepository: DebtRepository,
    private val predictSalaryUseCase: PredictSalaryUseCase,
) : ViewModel() {
    private val zoneId = ZoneId.systemDefault()
    private val input = MutableStateFlow(ScenarioInput())

    private val base = combine(
        transactionRepository.observeTransactionsSince(TransactionRepository.historyStartMs(zoneId)),
        recurringRuleRepository.getAllRecurringRules(),
        debtRepository.getAllDebts(),
    ) { history, rules, debts ->
        val budget = PurchasingPower.from(
            rules = rules,
            debts = debts,
            recentTransactions = history,
            detectedSalary = predictSalaryUseCase(history)?.amount,
            today = LocalDate.now(zoneId),
            zoneId = zoneId,
        )
        val open = debts.filter { !it.isCompleted }
        Triple(
            budget,
            open.filter { it.direction == DebtDirection.I_OWE }.sumOf { it.remainingAmount },
            open.filter { it.direction == DebtDirection.THEY_OWE }.sumOf { it.remainingAmount },
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<CapacityUiState> = combine(base, input) { (budget, iOwe, owedToMe), i ->
        val repayment = PurchasingPower.monthlyRepayment(i.loanAmount.toLongOrNull() ?: 0L, i.months, i.rate)
        val after = if (i.isEmpty) null else PurchasingPower.apply(
            budget,
            PurchasingPower.Scenario(
                income = i.income.toLongOrNull(),
                extraCharges = i.extraCharges.toLongOrNull() ?: 0L,
                removedCharges = i.removedCharges.toLongOrNull() ?: 0L,
                newLoanRepayment = repayment,
            ),
        )
        CapacityUiState(budget, iOwe, owedToMe, i, repayment, after, isLoaded = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CapacityUiState())

    fun edit(transform: (ScenarioInput) -> ScenarioInput) = input.update(transform)

    fun reset() {
        input.value = ScenarioInput()
    }
}
