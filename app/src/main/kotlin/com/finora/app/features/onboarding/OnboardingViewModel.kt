package com.finora.app.features.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val preferenceManager: PreferenceManager,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository
) : ViewModel() {

    fun completeOnboarding(initialBalance: Double, recurringRules: List<RecurringRule>) {
        viewModelScope.launch {
            preferenceManager.setOnboardingCompleted(true)
            if (initialBalance > 0) {
                transactionRepository.insertTransaction(
                    Transaction(
                        occurredAt = System.currentTimeMillis(),
                        amountPositive = initialBalance,
                        type = TransactionType.INCOME,
                        categoryId = 1L,
                        source = "initial",
                        note = "Solde initial"
                    )
                )
            }
            recurringRules.forEach { rule ->
                recurringRuleRepository.insertRecurringRule(rule)
            }
        }
    }
}
