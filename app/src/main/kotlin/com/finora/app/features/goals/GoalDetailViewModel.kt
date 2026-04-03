package com.finora.app.features.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.finora.app.domain.model.GoalKind
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.ui.navigation.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class GoalDetailUiState(
    val goalId: Long = 0L,
    val goalName: String = "",
    val goalKind: GoalKind = GoalKind.WEALTH_PATHWAY,
    val targetAmount: Long = 0L,
    val currentAmount: Long = 0L,
    val deadline: Long? = null,
    val isCompleted: Boolean = false,
    val projectedCompletionLabel: String = "",
    val streakLabel: String = "",
    val progressFraction: Float = 0f,
    val requiredMonthlyEffort: Long = 0L,
    val nextAction: String = "",
    val monthlySurplus: Long = 0L,
    val savingsDefinition: String = ""
)

@HiltViewModel
class GoalDetailViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    private val transactionRepository: TransactionRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val goalId: Long = savedStateHandle.toRoute<Screen.GoalDetail>().goalId

    val uiState: StateFlow<GoalDetailUiState> = combine(
        goalRepository.getAllGoals(),
        transactionRepository.getAllTransactions()
    ) { goals, transactions ->
        val goal = goals.find { it.id == goalId } ?: return@combine GoalDetailUiState()

        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val totalBalance = income - expense

        var remaining = totalBalance
        var allocatedToThisGoal = 0L
        for (g in goals.sortedBy { it.priority }) {
            val alloc = remaining.coerceAtLeast(0L).coerceAtMost(g.targetAmount)
            if (g.id == goalId) { allocatedToThisGoal = alloc; break }
            remaining -= alloc
        }

        val isCompleted = allocatedToThisGoal >= goal.targetAmount
        val fraction = (allocatedToThisGoal.toDouble() / goal.targetAmount.toDouble()).coerceIn(0.0, 1.0).toFloat()

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val monthStartMs = today.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val recentIncome = transactions.filter { it.type == TransactionType.INCOME && it.occurredAt >= monthStartMs }.sumOf { it.amountPositive }
        val recentExpense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= monthStartMs }.sumOf { it.amountPositive }
        val monthlySurplus = recentIncome - recentExpense
        val remaining2 = (goal.targetAmount - allocatedToThisGoal).coerceAtLeast(0L)
        val projectedLabel = when {
            isCompleted -> "Objectif atteint !"
            monthlySurplus <= 0 -> "Impossible avec le surplus actuel"
            else -> {
                val months = kotlin.math.ceil(remaining2.toDouble() / monthlySurplus.toDouble()).toLong().coerceAtLeast(1L)
                val completionDate = today.plusMonths(months)
                "Estimé: ${completionDate.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${completionDate.year}"
            }
        }
        val requiredMonthly = if (!isCompleted) {
            val deadlineDate = goal.deadline?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
            if (deadlineDate != null) {
                val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, deadlineDate).coerceAtLeast(1L)
                val monthsLeft = kotlin.math.max(1L, kotlin.math.ceil(daysLeft.toDouble() / 30.44).toLong())
                (remaining2 / monthsLeft).coerceAtLeast(0L)
            } else 0L
        } else 0L

        val streakLabel = when {
            goal.streakCount == 0 -> "Pas encore de streak"
            goal.streakCount == 1 -> "1 mois consécutif"
            else -> "${goal.streakCount} mois consécutifs 🔥"
        }
        val nextAction = when {
            isCompleted -> "Maintenir ce niveau et lancer le prochain objectif."
            monthlySurplus <= 0 -> "Réduire les dépenses fixes ou augmenter les revenus ce mois."
            requiredMonthly > monthlySurplus && goal.kind == GoalKind.DEBT ->
                "Augmenter le remboursement mensuel d'environ ${(requiredMonthly - monthlySurplus)} FCFA."
            requiredMonthly > monthlySurplus -> "Augmenter l'épargne mensuelle d'environ ${(requiredMonthly - monthlySurplus)} FCFA."
            else -> "Conserver la trajectoire actuelle, vous êtes dans les temps."
        }
        val savingsDefinition = if (goal.kind == GoalKind.DEBT) {
            "Ici, l'épargne nette correspond au cash disponible mensuel pouvant servir au remboursement."
        } else {
            "Ici, l'épargne nette = revenus mensuels - dépenses mensuelles."
        }

        GoalDetailUiState(
            goalId = goal.id,
            goalName = goal.name,
            goalKind = goal.kind,
            targetAmount = goal.targetAmount,
            currentAmount = allocatedToThisGoal,
            deadline = goal.deadline,
            isCompleted = isCompleted,
            projectedCompletionLabel = projectedLabel,
            streakLabel = streakLabel,
            progressFraction = fraction,
            requiredMonthlyEffort = requiredMonthly,
            nextAction = nextAction,
            monthlySurplus = monthlySurplus,
            savingsDefinition = savingsDefinition
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GoalDetailUiState())
}
