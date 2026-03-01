package com.finora.app.features.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.GoalKind
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.SimulationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.finora.app.core.util.formatFcfa
import javax.inject.Inject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class GoalUiState(
    val goals: List<GoalWithEta> = emptyList(),
    val monthlySurplus: Long = 0L
)

data class GoalWithEta(
    val goal: Goal,
    val estimatedMonths: Double? = null,
    val statusLabel: String = "",
    val isDelayed: Boolean = false,
    val timeProgress: Float? = null
)

@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    private val transactionRepository: TransactionRepository,
    private val simulationRepository: SimulationRepository
) : ViewModel() {

    val uiState: StateFlow<GoalUiState> = combine(
        goalRepository.getAllGoals(),
        transactionRepository.getAllTransactions(),
        simulationRepository.latestResult
    ) { goals, transactions, simulation ->
        val currentBalance = transactions.sumOf {
            if (it.type == com.finora.app.domain.model.TransactionType.INCOME) it.amountPositive else -it.amountPositive
        }
        val today = LocalDate.now()
        val zoneId = ZoneId.systemDefault()

        val monthStartMs = today.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val incomeMonth = transactions.filter { it.type == com.finora.app.domain.model.TransactionType.INCOME && it.occurredAt >= monthStartMs }.sumOf { it.amountPositive }
        val expenseMonth = transactions.filter { it.type == com.finora.app.domain.model.TransactionType.EXPENSE && it.occurredAt >= monthStartMs }.sumOf { it.amountPositive }
        val monthlySurplus = incomeMonth - expenseMonth

        var remainingBalance = currentBalance
        val completionMap = goals.sortedBy { it.targetAmount }.associate { goal ->
            val isCompleted = remainingBalance >= goal.targetAmount
            if (isCompleted) remainingBalance -= goal.targetAmount
            goal.id to Pair(isCompleted, if (isCompleted) goal.targetAmount else remainingBalance.coerceAtLeast(0L))
        }

        val goalsWithEta = goals.map { goal ->
            val (isCompleted, allocatedAmount) = completionMap[goal.id] ?: Pair(false, 0L)
            val effectiveGoal = goal.copy(
                currentAmount = allocatedAmount,
                isCompleted = isCompleted
            )

            if (effectiveGoal.isCompleted && effectiveGoal.kind == GoalKind.DEBT) {
                GoalWithEta(effectiveGoal, 0.0, "Dette remboursée ! 🎉", false)
            } else if (effectiveGoal.isCompleted) {
                GoalWithEta(effectiveGoal, 0.0, "Fortune validée ! ✨", false)
            } else {
                val goalSim = simulation?.goalResults?.find { it.goalId == goal.id }
                val dateLabel = goalSim?.estimatedDateLabel ?: "Calcul en cours..."
                val reachDate = goalSim?.estimatedDate

                val deadlineDate = goal.deadline?.let { dlMs ->
                    Instant.ofEpochMilli(dlMs).atZone(zoneId).toLocalDate()
                }

                val deadlineStatus = deadlineDate?.let { dl ->
                    if (dl.isBefore(today)) {
                        "⚠ Échéance dépassée le ${dl.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}"
                    } else {
                        "Échéance: ${dl.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}"
                    }
                } ?: ""

                val actionableLine = goalSim?.let { gs ->
                    if (gs.monthlySavingsDelta > 0L) {
                        "⚠ Augmentez votre épargne de ${gs.monthlySavingsDelta.formatFcfa()}/mois pour tenir l'échéance."
                    } else if (gs.confidenceScore > 0.7f && deadlineDate != null && !deadlineDate.isBefore(today) && reachDate != null && !reachDate.isAfter(deadlineDate)) {
                        "Trajectoire optimale maintenue."
                    } else null
                } ?: ""

                val isDelayed = goal.deadline != null && run {
                    val dl = deadlineDate!!
                    dl.isBefore(today) ||
                        (reachDate != null && reachDate.isAfter(dl)) ||
                        ((goalSim?.confidenceScore ?: 0f) < 0.7f)
                }

                val estimatedMonths = reachDate?.let { rd ->
                    val m = ChronoUnit.MONTHS.between(today, rd)
                    if (m > 0) m.toDouble() else null
                }

                val timeProgress = goal.deadline?.let { dlMs ->
                    val deadline = Instant.ofEpochMilli(dlMs).atZone(zoneId).toLocalDate()
                    // We don't have a 'createdAt' field, so we assume a 12-month standard window for time progress visualization if it's far
                    // or calculate relative to 'today' if it's soon. 
                    // Better: If deadline is set, timeProgress = (now - start) / (deadline - start)
                    // Since we lack 'start', let's use a heuristic: 
                    // if deadline is in 6 months, and we are 1 month in, it's 1/6.
                    // For now, let's just use: (Remaining Time / Total Estimated Time) inverted
                    val totalDays = ChronoUnit.DAYS.between(today.minusMonths(1), deadline).toDouble().coerceAtLeast(1.0)
                    val remainingDays = ChronoUnit.DAYS.between(today, deadline).toDouble().coerceAtLeast(0.0)
                    (1.0 - (remainingDays / totalDays)).toFloat().coerceIn(0f, 1f)
                }

                GoalWithEta(
                    goal = effectiveGoal,
                    estimatedMonths = estimatedMonths,
                    statusLabel = listOf(dateLabel, deadlineStatus, actionableLine).filter { it.isNotBlank() }.joinToString("\n"),
                    isDelayed = isDelayed,
                    timeProgress = timeProgress
                )
            }
        }
        GoalUiState(goals = goalsWithEta, monthlySurplus = monthlySurplus)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GoalUiState()
    )

    fun addGoal(
        name: String, 
        targetAmount: Long, 
        deadlineMs: Long? = null, 
        kind: GoalKind = GoalKind.WEALTH_PATHWAY
    ) {
        viewModelScope.launch {
            goalRepository.insertGoal(
                Goal(
                    name = name, 
                    targetAmount = targetAmount, 
                    deadline = deadlineMs, 
                    kind = kind
                )
            )
        }
    }

    fun deleteGoal(goal: Goal) {
        viewModelScope.launch {
            goalRepository.deleteGoal(goal)
        }
    }

    fun reorderGoals(newOrder: List<GoalWithEta>) {
        viewModelScope.launch {
            newOrder.forEachIndexed { index, goalWithEta ->
                goalRepository.updateGoalPriority(goalWithEta.goal.id, index)
            }
        }
    }
}
