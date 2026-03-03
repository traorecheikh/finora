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

    fun completeOnboarding(initialBalance: Long, lastSalaryBalance: Long, recurringRules: List<RecurringRule>, name: String, payday: Int) {
        viewModelScope.launch {
            preferenceManager.setLastUnlockEpochMs(System.currentTimeMillis())
            preferenceManager.setUserName(name)
            preferenceManager.setPaydayDay(payday)
            preferenceManager.setOnboardingCompleted(true)

            val zoneId = java.time.ZoneId.systemDefault()
            val now = java.time.LocalDate.now(zoneId)
            val paydayDate = if (now.dayOfMonth >= payday) now.withDayOfMonth(payday) else now.minusMonths(1).withDayOfMonth(payday)
            val paydayMs = paydayDate.atStartOfDay(zoneId).toInstant().toEpochMilli()

            if (lastSalaryBalance > 0L) {
                // If last salary is provided, we simulate the 'start' of the month
                val incomeId = resolveDefaultCategoryIdUseCase("Revenu")
                transactionRepository.insertTransaction(
                    Transaction(
                        occurredAt = paydayMs,
                        amountPositive = lastSalaryBalance,
                        type = TransactionType.INCOME,
                        categoryId = incomeId,
                        source = "initial",
                        note = "Reliquat dernier salaire"
                    )
                )

                // If initial balance is lower, it means we spent money since payday
                if (lastSalaryBalance > initialBalance) {
                    val expenseId = resolveDefaultCategoryIdUseCase("Dépense")
                    transactionRepository.insertTransaction(
                        Transaction(
                            occurredAt = System.currentTimeMillis() - 1000, // Just before now
                            amountPositive = lastSalaryBalance - initialBalance,
                            type = TransactionType.EXPENSE,
                            categoryId = expenseId,
                            source = "initial",
                            note = "Dépenses accumulées ce mois (Auto)"
                        )
                    )
                }
            } else if (initialBalance > 0L) {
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
