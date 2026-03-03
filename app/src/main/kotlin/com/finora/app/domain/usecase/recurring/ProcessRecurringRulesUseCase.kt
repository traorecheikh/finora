package com.finora.app.domain.usecase.recurring
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.withContext

class ProcessRecurringRulesUseCase @Inject constructor(
    private val recurringRuleRepository: RecurringRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase
) {
    suspend operator fun invoke() = withContext(Dispatchers.IO) {
        val rules = recurringRuleRepository.getAllRecurringRules().first()
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val fallbackCategoryId = resolveDefaultCategoryIdUseCase()
        FinanceDebugLogger.logCalc(
            "recurring.process.start",
            linkedMapOf(
                "ruleCount" to rules.size,
                "activeRuleCount" to rules.count { it.isActive },
                "today" to today,
                "fallbackCategoryId" to fallbackCategoryId
            ),
            force = true
        )

        rules.filter { it.isActive }.forEach { rule ->
            val categoryId = rule.categoryId ?: fallbackCategoryId

            var nextDateInstant = Instant.ofEpochMilli(rule.nextDate)
            var nextDate = nextDateInstant.atZone(zoneId).toLocalDate()
            val echeanceDate = rule.echeanceDate?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
            var updatedRule = rule
            var guard = 0
            var insertedCount = 0
            var skippedCount = 0
            val originalNextDate = nextDate

            // Catch up ALL missed occurrences until today
            while (!nextDate.isAfter(today) && guard < 100) {
                if (rule.type == com.finora.app.domain.model.TransactionType.INCOME && echeanceDate != null && nextDate.isAfter(echeanceDate)) {
                    break
                }
                val startOfDay = nextDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val endOfDay = nextDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1

                // 1. COLLISION DETECTION: Check if this rule's transaction already exists for this day.
                // Only skip when the found transaction belongs to this same rule (recurringRuleId match),
                // preventing false deduplication against manual transactions with coinciding amount+type.
                val existing = transactionRepository.findSimilarTransaction(
                    startMs = startOfDay,
                    endMs = endOfDay,
                    amount = rule.amountPositive,
                    type = rule.type
                )
                val alreadyCreatedByThisRule = existing?.recurringRuleId == rule.id

                if (!alreadyCreatedByThisRule) {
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
                    insertedCount++
                } else {
                    skippedCount++
                }

                // Move to next occurrence
                nextDate = rule.cadence.advance(nextDate)
                nextDateInstant = nextDate.atStartOfDay(zoneId).toInstant()
                updatedRule = updatedRule.copy(nextDate = nextDateInstant.toEpochMilli())
                guard++
            }
            // Single DB write per rule instead of one per occurrence
            if (updatedRule != rule) {
                recurringRuleRepository.insertRecurringRule(updatedRule)
            }
            FinanceDebugLogger.logCalc(
                "recurring.process.rule",
                linkedMapOf(
                    "id" to rule.id,
                    "label" to rule.label,
                    "type" to rule.type,
                    "amount" to rule.amountPositive,
                    "cadence" to rule.cadence.key,
                    "categoryId" to categoryId,
                    "sourceNextDate" to originalNextDate,
                    "updatedNextDate" to Instant.ofEpochMilli(updatedRule.nextDate).atZone(zoneId).toLocalDate(),
                    "daysShift" to ChronoUnit.DAYS.between(originalNextDate, Instant.ofEpochMilli(updatedRule.nextDate).atZone(zoneId).toLocalDate()),
                    "loopGuard" to guard,
                    "insertedCount" to insertedCount,
                    "skippedCount" to skippedCount
                ),
                force = insertedCount > 0 || skippedCount > 0
            )
        }
    }
}
