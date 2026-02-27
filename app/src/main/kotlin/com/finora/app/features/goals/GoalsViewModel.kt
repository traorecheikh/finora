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
    val isDelayed: Boolean = false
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

        val goalsWithEta = goals.map { goal ->
            val effectiveGoal = goal.copy(
                currentAmount = currentBalance,
                isCompleted = currentBalance >= goal.targetAmount
            )

            if (effectiveGoal.isCompleted) {
                GoalWithEta(effectiveGoal, 0.0, "Fortune validée ! ✨", false)
            } else {
                val goalSim = simulation?.goalResults?.find { it.goalId == goal.id }
                val dateLabel = goalSim?.estimatedDateLabel ?: "Calcul en cours..."
                val reachDate = parseSimulatedDate(goalSim?.estimatedDateLabel)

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
                    } else if (gs.confidenceScore > 0.7f && deadlineDate != null && !deadlineDate.isBefore(today)) {
                        "Trajectoire optimale maintenue."
                    } else null
                } ?: ""

                val isDelayed = when {
                    goal.deadline != null -> {
                        val dl = deadlineDate!!
                        dl.isBefore(today) ||
                            (reachDate != null && reachDate.isAfter(dl)) ||
                            ((goalSim?.confidenceScore ?: 0f) < 0.7f)
                    }
                    else -> (goalSim?.confidenceScore ?: 0f) < 0.5f
                }

                GoalWithEta(
                    goal = effectiveGoal,
                    statusLabel = listOf(dateLabel, deadlineStatus, actionableLine).filter { it.isNotBlank() }.joinToString("\n"),
                    isDelayed = isDelayed
                )
            }
        }
        GoalUiState(goals = goalsWithEta, monthlySurplus = monthlySurplus)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GoalUiState()
    )

    private fun parseSimulatedDate(label: String?): LocalDate? {
        if (label.isNullOrBlank()) return null
        val months = mapOf(
            "janvier" to 1, "février" to 2, "mars" to 3, "avril" to 4,
            "mai" to 5, "juin" to 6, "juillet" to 7, "août" to 8,
            "septembre" to 9, "octobre" to 10, "novembre" to 11, "décembre" to 12
        )
        val parts = label.lowercase().trim().split(" ")
        if (parts.size < 2) return null
        val month = months[parts[0]] ?: return null
        val year = parts[1].toIntOrNull() ?: return null
        return LocalDate.of(year, month, 1)
    }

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
}
