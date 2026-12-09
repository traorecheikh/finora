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
import com.finora.app.domain.model.Goal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.finora.app.core.util.formatFcfa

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
    val savingsDefinition: String = "",
    /** Earmarked by explicit contributions (stored on the goal). */
    val contributedAmount: Long = 0L,
    val hasValidTarget: Boolean = true,
    val isLoading: Boolean = true,
    val isBusy: Boolean = false
)

@HiltViewModel
class GoalDetailViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    private val transactionRepository: TransactionRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val goalId: Long = savedStateHandle.toRoute<Screen.GoalDetail>().goalId

    private val monthStartMs: Long = LocalDate.now(ZoneId.systemDefault()).withDayOfMonth(1)
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val busy = MutableStateFlow(false)

    val uiState: StateFlow<GoalDetailUiState> = combine(
        goalRepository.getAllGoals(),
        transactionRepository.observeBalance(),
        transactionRepository.observeTransactionsSince(monthStartMs),
        busy
    ) { goals, totalBalance, monthTransactions, isBusy ->
        val goal = goals.find { it.id == goalId } ?: return@combine GoalDetailUiState(isLoading = false)

        // Same allocation as the goals list and home: no double counting.
        val progress = GoalAllocation.allocate(goals, totalBalance)[goalId]
        val allocatedToThisGoal = progress?.allocated ?: 0L
        val hasValidTarget = goal.targetAmount > 0L
        val isCompleted = progress?.isCompleted ?: false
        val fraction = progress?.fraction ?: 0f

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val recentIncome = monthTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val recentExpense = monthTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val monthlySurplus = recentIncome - recentExpense
        val remaining2 = (goal.targetAmount - allocatedToThisGoal).coerceAtLeast(0L)
        val projectedLabel = when {
            !hasValidTarget -> "Montant cible manquant"
            isCompleted -> "Atteint"
            monthlySurplus <= 0 -> "Non estimable"
            else -> {
                val months = kotlin.math.ceil(remaining2.toDouble() / monthlySurplus.toDouble()).toLong().coerceAtLeast(1L)
                val completionDate = today.plusMonths(months)
                completionDate.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.FRENCH))
            }
        }
        val requiredMonthly = if (!isCompleted) {
            val deadlineDate = goal.deadline?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
            if (deadlineDate != null) {
                val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, deadlineDate).coerceAtLeast(1L)
                val monthsLeft = kotlin.math.max(1L, kotlin.math.ceil(daysLeft.toDouble() / 30.44).toLong())
                // Rounded up: following the advice must reach the target.
                ((remaining2.coerceAtLeast(0L) + monthsLeft - 1) / monthsLeft)
            } else 0L
        } else 0L

        val streak = GoalAllocation.effectiveStreak(goal, YearMonth.now(zoneId))
        val streakLabel = when {
            streak == 0 -> ""
            streak == 1 -> "1 mois d'affilée"
            else -> "$streak mois d'affilée"
        }
        val gap = (requiredMonthly - monthlySurplus).formatFcfa()
        val nextAction = when {
            isCompleted -> ""
            monthlySurplus <= 0 -> "Dépenses supérieures aux revenus ce mois"
            requiredMonthly > monthlySurplus -> "Mettez $gap de plus par mois"
            else -> "Vous êtes dans les temps"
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
            savingsDefinition = savingsDefinition,
            contributedAmount = goal.currentAmount.coerceAtLeast(0L),
            hasValidTarget = hasValidTarget,
            isLoading = false,
            isBusy = isBusy
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GoalDetailUiState())

    /** Earmarks [amount] for this goal (capped at target) and updates the streak. */
    fun contribute(amount: Long) = mutate { goal ->
        if (amount <= 0L) null else GoalAllocation.contribute(goal, amount, YearMonth.now())
    }

    /** Releases up to [amount] from this goal's earmark. */
    fun withdraw(amount: Long) = mutate { goal ->
        if (amount <= 0L) null else GoalAllocation.withdraw(goal, amount)
    }

    private val _deleted = MutableStateFlow(false)
    /** True once the goal is deleted: the screen closes. */
    val deleted: StateFlow<Boolean> = _deleted

    fun deleteGoal() {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                goalRepository.getGoalById(goalId)?.let { goalRepository.deleteGoal(it) }
                _deleted.value = true
            } finally {
                busy.value = false
            }
        }
    }

    private fun mutate(transform: (Goal) -> Goal?) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                val goal = goalRepository.getGoalById(goalId) ?: return@launch
                transform(goal)?.let { goalRepository.updateGoal(it) }
            } finally {
                busy.value = false
            }
        }
    }
}
