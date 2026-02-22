package com.finora.app.features.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository
) : ViewModel() {

    val goals: StateFlow<List<Goal>> = goalRepository.getAllGoals()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun addGoal(name: String, targetAmount: Double, deadlineMs: Long? = null) {
        viewModelScope.launch {
            goalRepository.insertGoal(Goal(name = name, targetAmount = targetAmount, deadline = deadlineMs))
        }
    }

    fun contributeToGoal(goal: Goal, amount: Double) {
        viewModelScope.launch {
            val categories = categoryRepository.getAllCategories().first()
            val savingsCategory = categories.firstOrNull { it.name.contains("épargne", ignoreCase = true) }
                ?: categories.firstOrNull()

            transactionRepository.insertTransaction(
                Transaction(
                    occurredAt = System.currentTimeMillis(),
                    amountPositive = amount,
                    type = TransactionType.EXPENSE,
                    categoryId = savingsCategory?.id ?: 1L,
                    note = "Contribution: ${goal.name}"
                )
            )
            goalRepository.updateGoal(goal.copy(currentAmount = goal.currentAmount + amount))
        }
    }

    fun deleteGoal(goal: Goal) {
        viewModelScope.launch {
            goalRepository.deleteGoal(goal)
        }
    }
}
