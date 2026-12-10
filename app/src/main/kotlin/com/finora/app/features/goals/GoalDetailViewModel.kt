package com.finora.app.features.goals

import kotlinx.coroutines.flow.receiveAsFlow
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
    /** Reached goal: the amount still kept aside for it (0 once the money was used). */
    val contributedAmount: Long = 0L,
    val hasValidTarget: Boolean = true,
    val isLoading: Boolean = true,
    val isBusy: Boolean = false
)

@HiltViewModel
class GoalDetailViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    private val transactionRepository: TransactionRepository,
    private val preferenceManager: com.finora.app.data.local.datastore.PreferenceManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    /** Raised after each successful save; the screen plays the success haptic then. */
    val saveSignal = com.finora.app.core.ui.SaveSignal()


    private val goalId: Long = savedStateHandle.toRoute<Screen.GoalDetail>().goalId

    // Enough history for the current pay cycle (see GoalPace).
    private val monthStartMs: Long = GoalPace.observeFromMs(LocalDate.now(ZoneId.systemDefault()))

    private val busy = MutableStateFlow(false)

    val uiState: StateFlow<GoalDetailUiState> = combine(
        goalRepository.getAllGoals(),
        transactionRepository.observeBalance(),
        transactionRepository.observeTransactionsSince(monthStartMs),
        busy,
        preferenceManager.paydayDay
    ) { goals, totalBalance, monthTransactions, isBusy, payday ->
        val goal = goals.find { it.id == goalId } ?: return@combine GoalDetailUiState(isLoading = false)

        // Same allocation as the goals list and home: no double counting.
        val progress = GoalAllocation.allocate(goals, totalBalance)[goalId]
        val allocatedToThisGoal = progress?.allocated ?: 0L
        val hasValidTarget = goal.targetAmount > 0L
        val isCompleted = progress?.isCompleted ?: false
        val fraction = progress?.fraction ?: 0f

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val monthlySurplus = GoalPace.monthlySurplus(monthTransactions, payday, today, zoneId)
        val remaining2 = (goal.targetAmount - allocatedToThisGoal).coerceAtLeast(0L)
        val projectedLabel = when {
            !hasValidTarget -> "Montant cible manquant"
            isCompleted -> "Atteint"
            monthlySurplus <= 0 -> "Non estimable"
            else -> {
                val completionDate = GoalPace.reachDate(remaining2, today, monthlySurplus)!!
                completionDate.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.FRENCH))
            }
        }
        val deadlineDate = goal.deadline?.let { GoalDeadline.fromMillis(it, zoneId) }
        val deadlinePassed = deadlineDate != null && deadlineDate.isBefore(today)
        // Same math as when the date was chosen; a passed deadline has no monthly pace left.
        val requiredMonthly = if (!isCompleted && hasValidTarget && deadlineDate != null && !deadlinePassed) {
            GoalDeadline.monthlyEffort(remaining2, today, deadlineDate)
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
            !hasValidTarget -> ""
            deadlinePassed -> "L'échéance est passée. Choisissez une nouvelle date avec « Modifier l'objectif »."
            monthlySurplus <= 0 -> "Ce mois-ci, les dépenses dépassent les revenus : l'objectif peut attendre un peu."
            requiredMonthly > monthlySurplus -> "Mettez $gap de plus de côté chaque mois pour tenir l'échéance."
            // "Dans les temps" needs a deadline; without one, say what the current pace gives.
            goal.deadline == null && monthlySurplus > 0 ->
                "Au rythme actuel, avec ${monthlySurplus.formatFcfa()} qui restent chaque mois, vous y serez en $projectedLabel."
            else -> "Vous êtes dans les temps. Continuez comme ça."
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
            contributedAmount = if (goal.isCompleted) goal.currentAmount.coerceAtLeast(0L) else 0L,
            hasValidTarget = hasValidTarget,
            isLoading = false,
            isBusy = isBusy
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GoalDetailUiState())

    /** One-off receipts for the snackbar ("Objectif modifié"). */
    private val _messages = kotlinx.coroutines.channels.Channel<String>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val messages: kotlinx.coroutines.flow.Flow<String> = _messages.receiveAsFlow()

    /** "J'ai utilisé cet argent": the reached goal stays reached and frees its amount. */
    fun release() = mutate({ g -> "« ${g.name} » : argent libéré pour vos autres objectifs" }) { goal ->
        if (!goal.isCompleted || goal.currentAmount <= 0L) null else GoalAllocation.release(goal)
    }

    /**
     * Changes name, target and deadline ([deadline] is a start-of-day millis, null for none).
     * Completion follows the new target: at or below what is set aside, the goal is reached;
     * above it, the goal is active again and the monthly effort comes back.
     */
    fun updateGoal(name: String, targetAmount: Long, deadline: Long?) {
        if (name.isBlank() || targetAmount <= 0L) {
            _messages.trySend("Entrez un nom et un montant")
            return
        }
        mutate({ "Objectif modifié" }) { goal -> GoalAllocation.edit(goal, name, targetAmount, deadline) }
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

    private fun mutate(receipt: ((Goal) -> String)? = null, transform: (Goal) -> Goal?) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                val goal = goalRepository.getGoalById(goalId) ?: return@launch
                transform(goal)?.let { updated ->
                    goalRepository.updateGoal(updated)
                    saveSignal.saved()
                    // Crossing the target is a moment: say it, instead of the usual receipt.
                    val reached = goal.currentAmount < goal.targetAmount && updated.targetAmount > 0L &&
                        updated.currentAmount >= updated.targetAmount
                    val text = if (reached) "Objectif « ${updated.name} » atteint. Bravo !" else receipt?.invoke(goal)
                    text?.let { t -> _messages.trySend(t.replace(Regex("""«\s*"""), "«\u202F").replace(Regex("""\s*»"""), "\u202F»").replace(" !", "\u202F!")) }
                }
            } finally {
                busy.value = false
            }
        }
    }
}
