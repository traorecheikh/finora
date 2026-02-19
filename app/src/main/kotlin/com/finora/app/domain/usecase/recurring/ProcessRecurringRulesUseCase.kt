package com.finora.app.domain.usecase.recurring

import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.first

class ProcessRecurringRulesUseCase @Inject constructor(
    private val recurringRuleRepository: RecurringRuleRepository,
    private val transactionRepository: TransactionRepository
) {
    suspend fun invoke() = withContext(Dispatchers.IO) {
        // Collect once to get current rules
        val rules = recurringRuleRepository.getAllRecurringRules().first()
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)

        rules.filter { it.isActive }.forEach { rule ->
            var nextDateInstant = Instant.ofEpochMilli(rule.nextDate)
            var nextDate = nextDateInstant.atZone(zoneId).toLocalDate()

            var updatedRule = rule

            // Process any past due occurrences up to today
            while (!nextDate.isAfter(today)) {
                // Create transaction
                val transaction = Transaction(
                    occurredAt = nextDateInstant.toEpochMilli(),
                    amountPositive = rule.amountPositive,
                    type = rule.type,
                    categoryId = 0, // Default category as RecurringRule doesn't have one yet
                    recurringRuleId = rule.id,
                    source = "recurring",
                    note = "Auto-generated from rule: ${rule.label}"
                )
                transactionRepository.insertTransaction(transaction)

                // Advance date
                nextDate = advanceDate(nextDate, rule.cadence)
                nextDateInstant = nextDate.atStartOfDay(zoneId).toInstant()

                updatedRule = updatedRule.copy(nextDate = nextDateInstant.toEpochMilli())
                // Update rule immediately to minimize risk of duplicate transactions on crash
                recurringRuleRepository.insertRecurringRule(updatedRule)
            }
        }
    }

    private fun advanceDate(date: LocalDate, cadence: String): LocalDate {
        return when (cadence.lowercase()) {
            "weekly", "hebdomadaire" -> date.plusWeeks(1)
            "monthly", "mensuel" -> date.plusMonths(1)
            "yearly", "annuel" -> date.plusYears(1)
            "daily", "quotidien" -> date.plusDays(1)
            "biweekly", "bi-hebdomadaire" -> date.plusWeeks(2)
            else -> date.plusMonths(1)
        }
    }
}
