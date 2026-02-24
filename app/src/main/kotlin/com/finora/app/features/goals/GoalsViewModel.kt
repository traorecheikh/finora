package com.finora.app.features.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Goal
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GoalUiState(
    val goals: List<GoalWithEta> = emptyList(),
    val monthlySurplus: Long = 0L
)

data class GoalWithEta(
    val goal: Goal,
    val estimatedMonths: Double? = null
)

@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val computeForecastUseCase: ComputeForecastUseCase
) : ViewModel() {

    val uiState: StateFlow<GoalUiState> = combine(
        goalRepository.getAllGoals(),
        transactionRepository.getAllTransactions(),
        recurringRuleRepository.getAllRecurringRules()
    ) { goals, transactions, rules ->
        // 1. Calculate realistic monthly surplus using the forecast engine
        val currentBalance = transactions.sumOf { 
            if (it.type == com.finora.app.domain.model.TransactionType.INCOME) it.amountPositive else -it.amountPositive 
        }
        val forecast = computeForecastUseCase(currentBalance, transactions, rules, horizonDays = 30)
        val endBalance = forecast.points.lastOrNull()?.projectedBalance ?: currentBalance
        val surplus = (endBalance - currentBalance).coerceAtLeast(0L)

        // 2. Project ETAs sequentially
        var cumulativeNeeded = 0L
        val goalsWithEta = goals.map { goal ->
            val effectiveGoal = if (goal.kind == com.finora.app.domain.model.GoalKind.WEALTH_PATHWAY) {
                goal.copy(
                    currentAmount = currentBalance,
                    isCompleted = currentBalance >= goal.targetAmount
                )
            } else {
                goal
            }

            if (effectiveGoal.isCompleted) {
                GoalWithEta(effectiveGoal, 0.0)
            } else {
                val remaining = (effectiveGoal.targetAmount - effectiveGoal.currentAmount).coerceAtLeast(0L)
                cumulativeNeeded += remaining
                val months = if (surplus > 0) cumulativeNeeded.toDouble() / surplus.toDouble() else null
                GoalWithEta(effectiveGoal, months)
            }
        }

        GoalUiState(goals = goalsWithEta, monthlySurplus = surplus)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GoalUiState()
    )

    fun addGoal(
        name: String, 
        targetAmount: Long, 
        deadlineMs: Long? = null, 
        kind: com.finora.app.domain.model.GoalKind = com.finora.app.domain.model.GoalKind.SAVINGS
    ) {
        viewModelScope.launch {
            goalRepository.insertGoal(
                com.finora.app.domain.model.Goal(
                    name = name, 
                    targetAmount = targetAmount, 
                    deadline = deadlineMs, 
                    kind = kind
                )
            )
        }
    }

    fun contributeToGoal(goal: Goal, amount: Long) {
        viewModelScope.launch {
            val updatedAmount = (goal.currentAmount + amount).coerceAtMost(goal.targetAmount)
            goalRepository.updateGoal(
                goal.copy(
                    currentAmount = updatedAmount,
                    isCompleted = updatedAmount >= goal.targetAmount
                )
            )
        }
    }

    fun deleteGoal(goal: Goal) {
        viewModelScope.launch {
            goalRepository.deleteGoal(goal)
        }
    }
}
