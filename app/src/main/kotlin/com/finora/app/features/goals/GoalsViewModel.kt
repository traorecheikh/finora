package com.finora.app.features.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Goal
import com.finora.app.domain.repository.GoalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val goalRepository: GoalRepository
) : ViewModel() {

    val goals: StateFlow<List<Goal>> = goalRepository.getAllGoals()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun addGoal(name: String, targetAmount: Long, deadlineMs: Long? = null) {
        viewModelScope.launch {
            goalRepository.insertGoal(Goal(name = name, targetAmount = targetAmount, deadline = deadlineMs))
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
