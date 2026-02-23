package com.finora.app.features.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val preferenceManager: PreferenceManager,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase
) : ViewModel() {

    fun completeOnboarding(initialBalance: Long, recurringRules: List<RecurringRule>, name: String) {
        viewModelScope.launch {
            preferenceManager.setLastUnlockEpochMs(System.currentTimeMillis())
            preferenceManager.setUserName(name)
            preferenceManager.setOnboardingCompleted(true)
            if (initialBalance > 0L) {
                val defaultCategoryId = resolveDefaultCategoryIdUseCase("Solde Initial")
                transactionRepository.insertTransaction(
                    Transaction(
                        occurredAt = System.currentTimeMillis(),
                        amountPositive = initialBalance,
                        type = TransactionType.INCOME,
                        categoryId = defaultCategoryId,
                        source = "initial",
                        note = "Solde initial"
                    )
                )
            }
            recurringRules.forEach { rule ->
                // Resolve category based on label (e.g. "Salaire" -> Category "Salaire")
                val categoryId = resolveDefaultCategoryIdUseCase(rule.label)
                recurringRuleRepository.insertRecurringRule(rule.copy(categoryId = categoryId))
            }
        }
    }
}
