package com.finora.app.domain.usecase.recurring

import com.finora.app.core.platform.ioDispatcher

import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.model.firstOnOrAfter
import com.finora.app.domain.model.nextLocalDate
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import com.finora.app.domain.model.TransactionType
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

/**
 * Books every due occurrence of the active recurring rules, up to and including today.
 *
 * - Never books a date after today, nor after the rule's end date (echeance), for both types.
 * - Rules with a zero/negative amount book nothing.
 * - A rule linked to a debt reduces the debt's remaining amount with each booked payment (the last
 *   payment is capped to what is left) and stops, deactivated, once the debt is paid off.
 * - Catch-up is unbounded in count but limited to [MAX_BACKFILL_DAYS]: older occurrences come from
 *   a corrupt date or a clock jump and are skipped rather than flooding the ledger.
 * - The rule is re-read before writing, and only its nextDate/isActive (and a missing anchorDay)
 *   are changed, so an edit made while the worker runs is not overwritten.
 */
class ProcessRecurringRulesUseCase(
    private val recurringRuleRepository: RecurringRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val debtRepository: DebtRepository
) {
    suspend operator fun invoke() = withContext(ioDispatcher) {
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val rules = fileUncategorisedRules(repairIncomeEndDates(recurringRuleRepository.getAllRecurringRules().first(), zoneId, today))
        val fallbackCategoryId = resolveDefaultCategoryIdUseCase()
        val backfillFloor = today.minusDays(MAX_BACKFILL_DAYS)

        val dueRules = rules.filter { rule ->
            rule.isActive && rule.amountPositive > 0 &&
                rule.nextLocalDate(zoneId)?.let { !it.isAfter(today) } == true
        }
        FinanceDebugLogger.logCalc(
            "recurring.process.start",
            linkedMapOf(
                "ruleCount" to rules.size,
                "dueRuleCount" to dueRules.size,
                "today" to today
            ),
            force = true
        )
        if (dueRules.isEmpty()) return@withContext

        // One read of already-booked recurring occurrences instead of one query per day per rule.
        val earliestDue = dueRules.mapNotNull { it.nextLocalDate(zoneId) }.minOrNull()!!.coerceAtLeast(backfillFloor)
        val bookedDaysByRule: Map<Long, Set<LocalDate>> = transactionRepository
            .getTransactionsSince(earliestDue.atStartOfDay(zoneId).toInstant().toEpochMilli())
            .filter { it.recurringRuleId != null }
            .groupBy({ it.recurringRuleId!! }, { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() })
            .mapValues { it.value.toSet() }
        var allDebts: List<Debt>? = null

        dueRules.forEach { snapshot ->
            // No category on the rule: guess from its name ("Salaire" → Salaire, "Loyer" → Logement)
            // before falling back to "Sans catégorie".
            val ruleFallback = if (snapshot.categoryId == null) resolveDefaultCategoryIdUseCase(snapshot.label) else fallbackCategoryId
            processRule(snapshot, zoneId, today, backfillFloor, ruleFallback, bookedDaysByRule[snapshot.id].orEmpty()) {
                snapshot.debtId?.let { debtRepository.getDebtById(it) }
                    ?: (allDebts ?: debtRepository.getAllDebts().first().also { allDebts = it })
                        .firstOrNull { it.recurringRuleId == snapshot.id }
            }
        }
    }

    /**
     * Older versions saved an income's "Prochain versement" as its end date, so a salary stopped
     * after one payment and the forecast dropped it. No income takes an end date from the sheet,
     * so on any income that is not tied to a debt the end date is cleared, and a pay date still
     * ahead becomes the next occurrence (and the anchor day). Runs until no rule needs it.
     */
    private suspend fun repairIncomeEndDates(rules: List<RecurringRule>, zoneId: ZoneId, today: LocalDate): List<RecurringRule> {
        val suspects = rules.filter { it.type == TransactionType.INCOME && it.echeanceDate != null && it.debtId == null }
        if (suspects.isEmpty()) return rules
        val debtLinked = debtRepository.getAllDebts().first().mapNotNull { it.recurringRuleId }.toSet()
        val repaired = suspects.filter { it.id !in debtLinked }.associate { rule ->
            val payDate = Instant.ofEpochMilli(rule.echeanceDate!!).atZone(zoneId).toLocalDate()
            val next = rule.nextLocalDate(zoneId)
            val fixed = if (payDate.isAfter(today) && (next == null || payDate.isBefore(next))) {
                rule.copy(echeanceDate = null, nextDate = payDate.atStartOfDay(zoneId).toInstant().toEpochMilli(), anchorDay = payDate.dayOfMonth)
            } else rule.copy(echeanceDate = null)
            recurringRuleRepository.insertRecurringRule(fixed)
            rule.id to fixed
        }
        return rules.map { repaired[it.id] ?: it }
    }

    /**
     * Rules saved without a category (older versions) get one from their name when it says
     * something ("Loyer" → Logement), so the list shows the right tile; debt rules and names that
     * match nothing keep none. A rule is looked at again only while it has no category.
     */
    private suspend fun fileUncategorisedRules(rules: List<RecurringRule>): List<RecurringRule> {
        val bare = rules.filter { it.categoryId == null && it.debtId == null }
        if (bare.isEmpty()) return rules
        val fallback = resolveDefaultCategoryIdUseCase()
        val filed = bare.mapNotNull { rule ->
            val id = resolveDefaultCategoryIdUseCase(rule.label).takeIf { it != fallback } ?: return@mapNotNull null
            rule.copy(categoryId = id).also { recurringRuleRepository.insertRecurringRule(it) }
        }.associateBy { it.id }
        return rules.map { filed[it.id] ?: it }
    }

    private suspend fun processRule(
        snapshot: RecurringRule,
        zoneId: ZoneId,
        today: LocalDate,
        backfillFloor: LocalDate,
        fallbackCategoryId: Long,
        alreadyBooked: Set<LocalDate>,
        findDebt: suspend () -> Debt?
    ) {
        val anchor = snapshot.effectiveAnchorDay(zoneId)
        val start = snapshot.nextLocalDate(zoneId) ?: return
        val echeance = snapshot.echeanceDate?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
        val debt = findDebt()
        var debtRemaining = debt?.remainingAmount
        var deactivate = debt != null && (debt.isCompleted || debt.remainingAmount <= 0L)

        // Skip occurrences older than the backfill window (corrupt date / clock jump).
        var date = if (start.isBefore(backfillFloor)) snapshot.cadence.firstOnOrAfter(start, backfillFloor, anchor) else start
        val skippedTooOld = start.isBefore(backfillFloor)

        val toInsert = mutableListOf<Transaction>()
        var bookedDebtPayment = 0L
        while (!deactivate && !date.isAfter(today)) {
            if (echeance != null && date.isAfter(echeance)) break
            if (date !in alreadyBooked) {
                val amount = debtRemaining?.let { minOf(snapshot.amountPositive, it) } ?: snapshot.amountPositive
                if (amount > 0) {
                    toInsert += Transaction(
                        occurredAt = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                        amountPositive = amount,
                        type = snapshot.type,
                        categoryId = snapshot.categoryId ?: debt?.categoryId ?: fallbackCategoryId,
                        recurringRuleId = snapshot.id,
                        source = "recurring",
                        // The rule's name is the title ("Salaire", not "Auto: Salaire"); the note
                        // says where it came from.
                        merchant = snapshot.label,
                        note = "Paiement récurrent"
                    )
                    if (debtRemaining != null) {
                        debtRemaining -= amount
                        bookedDebtPayment += amount
                    }
                }
            }
            if (debtRemaining != null && debtRemaining <= 0L) deactivate = true
            date = snapshot.cadence.advance(date, anchor)
        }

        // Concurrency guard: if the rule was edited/deleted since we read it, leave it for the next run.
        val fresh = currentRule(snapshot.id) ?: return
        if (fresh != snapshot) {
            FinanceDebugLogger.logCalc("recurring.process.skipEdited", linkedMapOf("id" to snapshot.id), force = true)
            return
        }

        if (toInsert.isNotEmpty()) transactionRepository.insertTransactions(toInsert)
        if (debt != null && debtRemaining != null && (bookedDebtPayment > 0 || deactivate)) {
            val remaining = debtRemaining.coerceAtLeast(0L)
            debtRepository.updateProgress(debt.id, remaining, remaining == 0L)
        }

        val newNextDate = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        // Re-read once more and only touch the scheduling fields.
        val latest = currentRule(snapshot.id) ?: return
        if (latest.nextDate != snapshot.nextDate) return
        val updated = latest.copy(
            nextDate = newNextDate,
            // Persist the anchor so the next run keeps the 31st after a Feb 28 occurrence.
            anchorDay = latest.anchorDay ?: anchor,
            isActive = latest.isActive && !deactivate
        )
        if (updated != latest) recurringRuleRepository.insertRecurringRule(updated)

        FinanceDebugLogger.logCalc(
            "recurring.process.rule",
            linkedMapOf(
                "id" to snapshot.id,
                "cadence" to snapshot.cadence.key,
                "sourceNextDate" to start,
                "updatedNextDate" to date,
                "insertedCount" to toInsert.size,
                "skippedTooOld" to skippedTooOld,
                "debtId" to debt?.id,
                "debtRemaining" to debtRemaining,
                "deactivated" to deactivate
            ),
            force = toInsert.isNotEmpty() || deactivate
        )
    }

    private suspend fun currentRule(id: Long): RecurringRule? =
        recurringRuleRepository.getAllRecurringRules().first().firstOrNull { it.id == id }

    companion object {
        /** Occurrences older than this are not backfilled (about 3 years). */
        const val MAX_BACKFILL_DAYS = 3L * 366L
    }
}
