package com.finora.app.features.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.GoalKind
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.SimulationRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ChronoUnit
import com.finora.app.core.compat.AtomicBoolean

data class GoalUiState(
    val goals: List<GoalWithEta> = emptyList(),
    val monthlySurplus: Long = 0L,
    /** Positive balance not attributed to any goal. */
    val unallocatedBalance: Long = 0L,
    val isLoading: Boolean = true
)

sealed interface GoalEvent {
    data class Deleted(val goal: Goal) : GoalEvent
    data class Message(val text: String) : GoalEvent
}

data class GoalWithEta(
    val goal: Goal,
    val estimatedMonths: Double? = null,
    val statusLabel: String = "",
    val isDelayed: Boolean = false,
    val timeProgress: Float? = null,
    /** 0f..1f, never NaN (0f when target <= 0). Use this instead of current/target. */
    val progressFraction: Float = 0f,
    /** False when target <= 0: show "Montant cible manquant" instead of a ratio. */
    val hasValidTarget: Boolean = true
)

class GoalsViewModel(
    private val goalRepository: GoalRepository,
    private val transactionRepository: TransactionRepository,
    private val preferenceManager: com.finora.app.data.local.datastore.PreferenceManager,
    private val simulationRepository: SimulationRepository
) : ViewModel() {
    /** Raised after each successful save; the screen plays the success haptic then. */
    val saveSignal = com.finora.app.core.ui.SaveSignal()


    // Enough history for the current pay cycle (see GoalPace).
    private val monthStartMs: Long = GoalPace.observeFromMs(LocalDate.now(ZoneId.systemDefault()))

    val uiState: StateFlow<GoalUiState> = combine(
        goalRepository.getAllGoals(),
        transactionRepository.observeBalance(),
        transactionRepository.observeTransactionsSince(monthStartMs),
        simulationRepository.latestResult,
        preferenceManager.paydayDay
    ) { goals, currentBalance, monthTransactions, simulation, payday ->
        val today = LocalDate.now()
        val zoneId = ZoneId.systemDefault()

        // Same pace as a goal's own page, so the list and the page never disagree.
        val monthlySurplus = GoalPace.monthlySurplus(monthTransactions, payday, today, zoneId)

        // Shared rule: the balance is split across goals, never counted twice.
        val progressById = GoalAllocation.allocate(goals, currentBalance)
        val currentMonth = YearMonth.now(zoneId)

        val goalsWithEta = GoalAllocation.order(goals).map { goal ->
            val progress = progressById[goal.id]
            val effectiveGoal = goal.copy(
                currentAmount = progress?.allocated ?: 0L,
                isCompleted = progress?.isCompleted ?: false,
                streakCount = GoalAllocation.effectiveStreak(goal, currentMonth)
            )

            val fraction = progress?.fraction ?: 0f
            val validTarget = progress?.hasValidTarget ?: (goal.targetAmount > 0L)
            if (effectiveGoal.isCompleted && effectiveGoal.kind == GoalKind.DEBT) {
                GoalWithEta(effectiveGoal, 0.0, "Dette remboursée", false, progressFraction = fraction, hasValidTarget = validTarget)
            } else if (effectiveGoal.isCompleted) {
                GoalWithEta(effectiveGoal, 0.0, "Objectif atteint", false, progressFraction = fraction, hasValidTarget = validTarget)
            } else {
                val goalSim = simulation?.goalResults?.find { it.goalId == goal.id }
                // Same estimate as the goal's own page ("Fin estimée").
                val reachDate = GoalPace.reachDate((goal.targetAmount - effectiveGoal.currentAmount).coerceAtLeast(0L), today, monthlySurplus)
                val dateLabel = reachDate?.let { "Atteint vers ${it.format(com.finora.app.core.time.DateTimeFormatter.ofPattern("MMMM yyyy", com.finora.app.core.compat.Locale.FRENCH))}" }
                    ?: "Pas d'estimation : ce mois-ci, les dépenses dépassent les revenus"

                val deadlineDate = goal.deadline?.let { dlMs ->
                    Instant.ofEpochMilli(dlMs).atZone(zoneId).toLocalDate()
                }

                val deadlineStatus = deadlineDate?.let { dl ->
                    if (dl.isBefore(today)) {
                        "Échéance dépassée le ${dl.format(GOAL_DATE)}"
                    } else {
                        // "Échéance : 12 mars 2027", or a count when it is close: easier to feel.
                        val days = com.finora.app.core.time.ChronoUnit.DAYS.between(today, dl)
                        when {
                            days == 0L -> "Échéance : aujourd'hui"
                            days == 1L -> "Échéance : demain"
                            days in 2..30 -> "Échéance : dans $days jours"
                            else -> "Échéance : ${dl.format(GOAL_DATE)}"
                        }
                    }
                } ?: ""

                // Same figure and same verdict as the goal's own page.
                val remainingForGoal = (goal.targetAmount - effectiveGoal.currentAmount).coerceAtLeast(0L)
                val onTrack = deadlineDate != null && GoalPace.isOnTrack(remainingForGoal, today, deadlineDate, monthlySurplus)
                val actionableLine = deadlineDate?.takeIf { !it.isBefore(today) }?.let { dl ->
                    val effort = GoalDeadline.monthlyEffort(goal.targetAmount - effectiveGoal.currentAmount, today, dl)
                    when {
                        effort <= 0L -> null
                        onTrack -> "Dans les temps · ${effort.formatFcfa()} par mois"
                        else -> "${effort.formatFcfa()} à mettre de côté par mois"
                    }
                } ?: ""

                val isDelayed = deadlineDate != null && !onTrack

                val estimatedMonths = reachDate?.let { rd ->
                    val m = ChronoUnit.MONTHS.between(today, rd)
                    if (m > 0) m.toDouble() else null
                }

                val timeProgress = goal.deadline?.let { dlMs ->
                    val deadline = Instant.ofEpochMilli(dlMs).atZone(zoneId).toLocalDate()
                    val created = if (goal.createdAt > 0L) Instant.ofEpochMilli(goal.createdAt).atZone(zoneId).toLocalDate() else today.minusMonths(1)
                    val total = ChronoUnit.DAYS.between(created, deadline).toDouble().coerceAtLeast(1.0)
                    val elapsed = ChronoUnit.DAYS.between(created, today).toDouble().coerceAtLeast(0.0)
                    (elapsed / total).toFloat().coerceIn(0f, 1f)
                }

                GoalWithEta(
                    goal = effectiveGoal,
                    estimatedMonths = estimatedMonths,
                    statusLabel = listOf(dateLabel, deadlineStatus, actionableLine).filter { it.isNotBlank() }.joinToString("\n"),
                    isDelayed = isDelayed,
                    timeProgress = timeProgress,
                    progressFraction = fraction,
                    hasValidTarget = validTarget
                )
            }
        }
        GoalUiState(
            goals = goalsWithEta,
            monthlySurplus = monthlySurplus,
            unallocatedBalance = (currentBalance.coerceAtLeast(0L) - progressById.values.sumOf { it.reserved }).coerceAtLeast(0L),
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GoalUiState()
    )

    private val _events = MutableSharedFlow<GoalEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<GoalEvent> = _events.asSharedFlow()

    private val _lastDeleted = MutableStateFlow<Goal?>(null)
    /** Last deleted goal, restorable with [undoDelete]. */
    val lastDeleted: StateFlow<Goal?> = _lastDeleted.asStateFlow()

    private val inFlight = MutableStateFlow<Set<Long>>(emptySet())
    /** Goal ids with a change running; disable their buttons. */
    val busyGoalIds: StateFlow<Set<Long>> = inFlight.asStateFlow()

    /**
     * Earmarks [amount] of the balance for the goal (capped at its target) and
     * updates the monthly streak. No transaction is created: the money stays in
     * the balance, it is only reserved for this goal.
     */
    fun addGoal(
        name: String, 
        targetAmount: Long, 
        deadlineMs: Long? = null, 
        kind: GoalKind = GoalKind.WEALTH_PATHWAY
    ) {
        if (!adding.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                goalRepository.insertGoal(
                    Goal(
                        name = name,
                        targetAmount = targetAmount,
                        deadline = deadlineMs,
                        kind = kind
                    )
                )
                saveSignal.saved()
            } finally {
                adding.set(false)
            }
        }
    }

    /** Set while an insert runs, so a double tap cannot create the goal twice. */
    private val adding = AtomicBoolean(false)

    /** Deletes the goal; emits [GoalEvent.Deleted] so the UI can offer "Annuler". */
    fun deleteGoal(goal: Goal) {
        viewModelScope.launch {
            // Delete the stored row (not the UI copy with allocated amounts).
            val stored = goalRepository.getGoalById(goal.id) ?: goal
            goalRepository.deleteGoal(stored)
            _lastDeleted.value = stored
            _events.emit(GoalEvent.Deleted(stored))
        }
    }

    /** Restores the deleted goal with the same id, contributions and streak. */
    fun undoDelete(goal: Goal? = _lastDeleted.value) {
        val toRestore = goal ?: return
        _lastDeleted.value = null
        viewModelScope.launch { goalRepository.insertGoal(toRestore) }
    }

    fun reorderGoals(newOrder: List<GoalWithEta>) {
        viewModelScope.launch {
            newOrder.forEachIndexed { index, goalWithEta ->
                goalRepository.updateGoalPriority(goalWithEta.goal.id, index)
            }
        }
    }
}

/** "12 mars 2027": dates in words, never "12/03/2027". */
private val GOAL_DATE = com.finora.app.core.time.DateTimeFormatter.ofPattern("d MMMM yyyy", com.finora.app.core.compat.Locale.FRENCH)
