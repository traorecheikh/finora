package com.finora.app.features.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** A recurring rule typed during onboarding (serializable for SavedStateHandle). */
@Serializable
data class OnboardingRuleDraft(
    val label: String,
    val type: String,
    val amountPositive: Long,
    val cadence: String,
    val nextDate: Long,
    val anchorDay: Int? = null
) {
    fun toRule(): RecurringRule = RecurringRule(
        label = label,
        type = TransactionType.valueOf(type),
        amountPositive = amountPositive,
        cadence = Cadence.from(cadence),
        nextDate = nextDate,
        anchorDay = anchorDay
    )

    companion object {
        fun from(rule: RecurringRule) = OnboardingRuleDraft(
            label = rule.label,
            type = rule.type.name,
            amountPositive = rule.amountPositive,
            cadence = rule.cadence.key,
            nextDate = rule.nextDate,
            anchorDay = rule.anchorDay
        )
    }
}

/** Everything typed in onboarding; survives rotation and process death. */
@Serializable
data class OnboardingDraft(
    val step: Int = 1,
    val userName: String = "",
    /** Raw text of the fields, as typed. */
    val balanceText: String = "",
    val lastSalaryBalanceText: String = "",
    /** Monthly net salary as typed; optional. Becomes a recurring "Salaire" income on payday. */
    val salaryText: String = "",
    val payday: Int = 1,
    /** Payday as typed (validated on "Continuer"). */
    val paydayText: String = "",
    val rules: List<OnboardingRuleDraft> = emptyList()
) {
    val pendingRules: List<RecurringRule> get() = rules.map { it.toRule() }
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val committer: OnboardingCommitter
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    private val _draft = MutableStateFlow(
        savedStateHandle.get<String>(KEY_DRAFT)
            ?.let { raw -> runCatching { json.decodeFromString<OnboardingDraft>(raw) }.getOrNull() }
            ?: OnboardingDraft()
    )

    /** Current draft (restored after rotation / process death). */
    val draft: StateFlow<OnboardingDraft> = _draft.asStateFlow()

    /** Saving / Done / Failed. Navigate to home only on Done. */
    val commitState: StateFlow<OnboardingCommitState> = committer.state

    private fun update(transform: (OnboardingDraft) -> OnboardingDraft) {
        val next = _draft.updateAndGet(transform)
        savedStateHandle[KEY_DRAFT] = json.encodeToString(next)
    }

    fun setStep(step: Int) = update { it.copy(step = step) }
    fun setUserName(name: String) = update { it.copy(userName = name) }
    fun setBalanceText(text: String) = update { it.copy(balanceText = text) }
    fun setSalaryText(text: String) = update { it.copy(salaryText = text) }
    fun setLastSalaryBalanceText(text: String) = update { it.copy(lastSalaryBalanceText = text) }
    fun setPayday(day: Int) = update { it.copy(payday = day.coerceIn(1, 31)) }
    fun setPaydayText(text: String) = update { d ->
        val clean = text.filter(Char::isDigit).take(2)
        d.copy(paydayText = clean, payday = clean.toIntOrNull()?.takeIf { it in 1..31 } ?: d.payday)
    }
    fun addRule(rule: RecurringRule) = update { it.copy(rules = it.rules + OnboardingRuleDraft.from(rule)) }
    fun removeRuleAt(index: Int) = update { d -> d.copy(rules = d.rules.filterIndexed { i, _ -> i != index }) }

    /** Saves the draft held in this ViewModel. */
    fun completeOnboarding() {
        val d = draft.value
        committer.commit(
            OnboardingInput(
                initialBalance = d.balanceText.toMoneyAmountOrNull() ?: 0L,
                lastSalaryBalance = d.lastSalaryBalanceText.toMoneyAmountOrNull() ?: 0L,
                recurringRules = d.pendingRules,
                name = d.userName,
                payday = d.payday,
                salary = d.salaryText.toMoneyAmountOrNull() ?: 0L,
            )
        )
    }

    /**
     * Legacy entry point kept for the current screen. Saving runs on an app-wide scope:
     * data first, "onboarding completed" last; leaving the screen does not cancel it.
     */
    fun completeOnboarding(initialBalance: Long, lastSalaryBalance: Long, recurringRules: List<RecurringRule>, name: String, payday: Int) {
        committer.commit(
            OnboardingInput(
                initialBalance = initialBalance,
                lastSalaryBalance = lastSalaryBalance,
                recurringRules = recurringRules,
                name = name,
                payday = payday
            )
        )
    }

    private companion object {
        const val KEY_DRAFT = "onboarding_draft"
    }
}
