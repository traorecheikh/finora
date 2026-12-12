package com.finora.app.data.repository

import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.model.firstOnOrAfter
import com.finora.app.domain.model.nextLocalDate
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

/** Keeps a debt's repayment plan and payments in step with the debt. Call inside a DB transaction. */
internal object DebtRuleSync {
    /** Payment type for a debt: money a debtor gives back is income, my own repayment an expense. */
    fun paymentType(direction: DebtDirection) =
        if (direction == DebtDirection.THEY_OWE) TransactionType.INCOME else TransactionType.EXPENSE

    /**
     * Settled → its plan stops. Reopened (a payment lowered or deleted, the amount raised) → its
     * plan starts again from the next date after today: the missed dates are not booked at once.
     */
    suspend fun onSettledChange(before: Debt, after: Debt, rules: RecurringRuleDao, today: LocalDate = LocalDate.now()) {
        val ruleId = after.recurringRuleId ?: return
        if (after.isCompleted && !before.isCompleted) rules.deactivateRule(ruleId)
        if (!after.isCompleted && before.isCompleted) {
            val rule = rules.getRuleById(ruleId) ?: return
            if (!rule.isActive) rules.insertRule(resumed(rule, today))
        }
    }

    /** [rule] active again, its next date the first one after [today] on its own rhythm. */
    fun resumed(rule: RecurringRule, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): RecurringRule {
        val anchor = rule.effectiveAnchorDay(zone)
        val start = rule.nextLocalDate(zone) ?: today.plusDays(1)
        val next = rule.cadence.firstOnOrAfter(start, today.plusDays(1), anchor)
        return rule.copy(isActive = true, nextDate = next.atStartOfDay(zone).toInstant().toEpochMilli(), anchorDay = anchor)
    }

    /**
     * "Qui doit" changed: the payments already recorded and the plan change sides too, so the
     * balance shows money coming in instead of going out (or the reverse).
     */
    suspend fun onDirectionChange(before: Debt, after: Debt, transactions: TransactionDao, rules: RecurringRuleDao) {
        if (before.direction == after.direction) return
        val type = paymentType(after.direction)
        val payments = transactions.getByMetadataPattern(TransactionRepositoryImpl.debtMetadataPattern(after.id)) +
            (after.recurringRuleId?.let { transactions.getByRecurringRule(it) } ?: emptyList())
        payments.distinctBy { it.id }.filter { it.type != type }.forEach { transactions.updateTransaction(it.copy(type = type)) }
        after.recurringRuleId?.let { id ->
            rules.getRuleById(id)?.takeIf { it.type != type }?.let { rules.insertRule(it.copy(type = type)) }
        }
    }
}
