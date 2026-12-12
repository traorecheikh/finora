package com.finora.app.features.onboarding

import com.finora.app.core.compat.currentTimeMillis

import com.finora.app.core.platform.DbTransactionRunner
import com.finora.app.core.platform.ioDispatcher
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import com.finora.app.core.time.ZoneId

sealed interface OnboardingCommitState {
    data object Idle : OnboardingCommitState
    data object Saving : OnboardingCommitState
    /** Everything saved and onboarding marked complete: navigate to home. */
    data object Done : OnboardingCommitState
    data class Failed(val message: String) : OnboardingCommitState
}

data class OnboardingInput(
    val initialBalance: Long,
    val lastSalaryBalance: Long,
    val recurringRules: List<RecurringRule>,
    val name: String,
    val payday: Int,
    /** Monthly salary; above 0 it becomes a recurring "Salaire" income on [payday]. */
    val salary: Long = 0L,
)

/** Opening transactions so that the resulting balance always equals the current balance. */
internal data class OpeningEntry(val type: TransactionType, val amount: Long, val atStartOfCycle: Boolean, val note: String, val categoryHint: String)

internal object OnboardingMath {

    fun openingEntries(initialBalance: Long, lastSalaryBalance: Long): List<OpeningEntry> {
        if (lastSalaryBalance > 0L) {
            val entries = mutableListOf(
                OpeningEntry(TransactionType.INCOME, lastSalaryBalance, true, "Reliquat dernier salaire", "Revenu")
            )
            val diff = initialBalance - lastSalaryBalance
            when {
                diff < 0L -> entries += OpeningEntry(TransactionType.EXPENSE, -diff, false, "Dépenses accumulées ce mois (Auto)", "Dépense")
                // Current balance above the salary left: keep the extra money (other income).
                diff > 0L -> entries += OpeningEntry(TransactionType.INCOME, diff, false, "Autres entrées ce mois (Auto)", "Solde initial")
            }
            return entries
        }
        return if (initialBalance > 0L) {
            listOf(OpeningEntry(TransactionType.INCOME, initialBalance, false, "Solde initial", "Solde initial"))
        } else emptyList()
    }

    /** Start of the current payday cycle (payday clamped to the month length). */
    fun cycleStart(today: LocalDate, payday: Int): LocalDate {
        fun paydayIn(month: YearMonth) = month.atDay(payday.coerceIn(1, 31).coerceAtMost(month.lengthOfMonth()))
        val thisMonth = paydayIn(YearMonth.from(today))
        return if (today.isBefore(thisMonth)) paydayIn(YearMonth.from(today).minusMonths(1)) else thisMonth
    }

    /**
     * First occurrence strictly after today: whatever was due up to today is already
     * reflected in the balance the user typed, so it must not be charged again.
     */
    fun firstDueAfterToday(rule: RecurringRule, today: LocalDate, zoneId: ZoneId): Long {
        var date = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
        val anchor = rule.effectiveAnchorDay(zoneId)
        var guard = 0
        while (!date.isAfter(today) && guard < 5000) {
            date = rule.cadence.advance(date, anchor)
            guard++
        }
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }
}

/**
 * Saves onboarding on an app-wide scope, so leaving the screen (navigation, rotation)
 * cannot cancel it half way. Data first (one DB transaction), "completed" flag last.
 */
class OnboardingCommitter(
    private val preferenceManager: PreferenceManager,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val database: DbTransactionRunner
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    @kotlin.concurrent.Volatile private var dataCommitted = false

    private data class RuleKey(val label: String, val type: Any, val amount: Long, val cadence: Any)

    private val _state = MutableStateFlow<OnboardingCommitState>(OnboardingCommitState.Idle)
    val state: StateFlow<OnboardingCommitState> = _state.asStateFlow()

    fun commit(input: OnboardingInput) {
        if (_state.value == OnboardingCommitState.Saving || _state.value == OnboardingCommitState.Done) return
        _state.value = OnboardingCommitState.Saving
        scope.launch {
            _state.value = try {
                persist(input)
                OnboardingCommitState.Done
            } catch (e: Exception) {
                com.finora.app.core.platform.Log.e("OnboardingCommitter", "onboarding save failed", e)
                OnboardingCommitState.Failed("Enregistrement impossible. Réessayez.")
            }
        }
    }

    private suspend fun persist(input: OnboardingInput) {
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val nowMs = currentTimeMillis()
        val cycleStartMs = OnboardingMath.cycleStart(today, input.payday).atStartOfDay(zoneId).toInstant().toEpochMilli()

        // Resolve categories before the DB transaction (may create "Solde Initial").
        val opening = OnboardingMath.openingEntries(input.initialBalance, input.lastSalaryBalance).map { entry ->
            Transaction(
                occurredAt = if (entry.atStartOfCycle) cycleStartMs else nowMs - 1000,
                amountPositive = entry.amount,
                type = entry.type,
                categoryId = resolveDefaultCategoryIdUseCase(entry.categoryHint),
                source = "initial",
                note = entry.note
            )
        }
        val salaryRule = input.salary.takeIf { it > 0L }?.let { amount ->
            val day = input.payday.coerceIn(1, 31)
            val month = YearMonth.from(today)
            RecurringRule(
                label = "Salaire",
                type = TransactionType.INCOME,
                amountPositive = amount,
                cadence = com.finora.app.domain.model.Cadence.MONTHLY,
                // This month's payday; moved past today below when it has already passed.
                nextDate = month.atDay(day.coerceAtMost(month.lengthOfMonth())).atStartOfDay(zoneId).toInstant().toEpochMilli(),
                anchorDay = day,
                isActive = true,
            )
        }
        val rules = (input.recurringRules + listOfNotNull(salaryRule)).map { rule ->
            rule.copy(
                categoryId = rule.categoryId ?: resolveDefaultCategoryIdUseCase(rule.label),
                nextDate = OnboardingMath.firstDueAfterToday(rule, today, zoneId),
                // Anchor on the day the user picked, before nextDate is moved past today.
                anchorDay = rule.effectiveAnchorDay(zoneId)
            )
        }

        if (!dataCommitted) {
            // A retry after a failed preference write, or a second pass after process death,
            // must not book the opening balance and rules twice: replace earlier onboarding
            // opening rows and skip rules that already exist.
            val previousOpening = transactionRepository.getTransactionsSince(0L).filter { it.source == "initial" }
            val existingRuleKeys = recurringRuleRepository.getAllRecurringRules().first()
                .map { RuleKey(it.label, it.type, it.amountPositive, it.cadence) }
                .toSet()
            val newRules = rules.filter { RuleKey(it.label, it.type, it.amountPositive, it.cadence) !in existingRuleKeys }
            database.inTransaction {
                previousOpening.forEach { transactionRepository.deleteTransaction(it) }
                opening.forEach { transactionRepository.insertTransaction(it) }
                newRules.forEach { recurringRuleRepository.insertRecurringRule(it) }
            }
            dataCommitted = true
        }

        preferenceManager.setLastUnlockEpochMs(nowMs)
        preferenceManager.setUserName(input.name)
        preferenceManager.setPaydayDay(input.payday)
        // Last: only now may the app leave onboarding.
        preferenceManager.setOnboardingCompleted(true)
    }
}
