package com.finora.app.features.forecast

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.ForecastResult
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.forecast.PredictSalaryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ForecastUiState(
    val currentBalance: Long = 0L,
    val monthlyIncome30d: Long = 0L,
    val result: ForecastResult? = null
)

@HiltViewModel
class ForecastViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val preferenceManager: com.finora.app.data.local.datastore.PreferenceManager,
    private val computeForecastUseCase: ComputeForecastUseCase,
    private val predictSalaryUseCase: PredictSalaryUseCase
) : ViewModel() {

    val uiState: StateFlow<ForecastUiState> = combine(
        transactionRepository.getAllTransactions(),
        recurringRuleRepository.getAllRecurringRules(),
        preferenceManager.forecastConservatism
    ) { transactions, recurringRules, conservatism ->
        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val balance = income - expense
        val thirtyDaysAgoMs = System.currentTimeMillis() - (30L * 24 * 3600 * 1000)
        val monthlyIncome30d = transactions
            .filter { it.type == TransactionType.INCOME && it.occurredAt >= thirtyDaysAgoMs }
            .sumOf { it.amountPositive }

        val predictedSalary = predictSalaryUseCase(transactions)
        val result = computeForecastUseCase(
            currentBalance = balance,
            recentTransactions = transactions,
            recurringRules = recurringRules,
            conservatism = conservatism,
            predictedSalary = predictedSalary
        )
        FinanceDebugLogger.logCalc(
            "forecast.screen",
            linkedMapOf(
                "txCount" to transactions.size,
                "ruleCount" to recurringRules.size,
                "currentBalance" to balance,
                "monthlyIncome30d" to monthlyIncome30d,
                "conservatism" to "%.2f".format(java.util.Locale.US, conservatism),
                "salaryPredAmount" to (predictedSalary?.amount ?: 0L),
                "salaryPredDate" to predictedSalary?.nextDate,
                "isNegativeProjected" to result.isNegativeProjected,
                "lowestPoint" to result.lowestPoint?.projectedBalance,
                "lowestDate" to result.lowestPointDate,
                "divergencePct" to "%.2f".format(java.util.Locale.US, result.divergencePercent)
            )
        )
        FinanceDebugLogger.logForecastPoints(
            scope = "forecast.screen",
            points = result.points,
            lowestPointDate = result.lowestPointDate,
            isNegative = result.isNegativeProjected,
            divergencePercent = result.divergencePercent
        )
        ForecastUiState(
            currentBalance = balance,
            monthlyIncome30d = monthlyIncome30d,
            result = result
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ForecastUiState()
    )
}
