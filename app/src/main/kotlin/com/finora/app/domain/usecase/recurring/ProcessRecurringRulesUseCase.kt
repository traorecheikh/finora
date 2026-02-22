package com.finora.app.domain.usecase.recurring

import android.database.sqlite.SQLiteConstraintException
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.withContext

class ProcessRecurringRulesUseCase @Inject constructor(
    private val recurringRuleRepository: RecurringRuleRepository,
    private val transactionRepository: TransactionRepository
) {
    suspend operator fun invoke() = withContext(Dispatchers.IO) {
        val rules = recurringRuleRepository.getAllRecurringRules().first()
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)

        rules.filter { it.isActive }.forEach { rule ->
            val categoryId = rule.categoryId ?: 1L

            var nextDateInstant = Instant.ofEpochMilli(rule.nextDate)
            var nextDate = nextDateInstant.atZone(zoneId).toLocalDate()
            var updatedRule = rule

            while (!nextDate.isAfter(today)) {
                try {
                    transactionRepository.insertTransaction(
                        Transaction(
                            occurredAt = nextDateInstant.toEpochMilli(),
                            amountPositive = rule.amountPositive,
                            type = rule.type,
                            categoryId = categoryId,
                            recurringRuleId = rule.id,
                            source = "recurring",
                            note = "Auto: ${rule.label}"
                        )
                    )
                } catch (_: SQLiteConstraintException) { }

                nextDate = rule.cadence.advance(nextDate)
                nextDateInstant = nextDate.atStartOfDay(zoneId).toInstant()
                updatedRule = updatedRule.copy(nextDate = nextDateInstant.toEpochMilli())
                recurringRuleRepository.insertRecurringRule(updatedRule)
            }
        }
    }
}

private fun Cadence.advance(date: LocalDate): LocalDate = when (this) {
    Cadence.DAILY -> date.plusDays(1)
    Cadence.WEEKLY -> date.plusWeeks(1)
    Cadence.BIWEEKLY -> date.plusWeeks(2)
    Cadence.MONTHLY -> date.plusMonths(1)
    Cadence.YEARLY -> date.plusYears(1)
}
