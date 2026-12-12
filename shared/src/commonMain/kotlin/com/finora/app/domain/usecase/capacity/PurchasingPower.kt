package com.finora.app.domain.usecase.capacity

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ChronoUnit
import kotlin.math.ceil
import kotlin.math.pow

/**
 * "What can I really afford?" in one place. Every amount is per month, in FCFA.
 *
 *  free (reste à vivre) = income − fixed charges − loan repayments − usual day-to-day spending
 *  debt ratio           = loan repayments / income, kept at or under [MAX_DEBT_RATIO] (30 %)
 *  room for a new loan  = 30 % of income − current repayments
 */
object PurchasingPower {
    const val MAX_DEBT_RATIO = 0.30
    /** Below this share of income left each month, the budget is called tight. */
    const val TIGHT_FREE_RATIO = 0.10
    /** Day-to-day spending is averaged over this many days. */
    const val VARIABLE_WINDOW_DAYS = 90L

    enum class Verdict(val label: String) {
        HEALTHY("Sain"),
        TIGHT("Serré"),
        RISKY("Risqué"),
    }

    data class Budget(
        val income: Long,
        val fixedCharges: Long,
        val loanRepayments: Long,
        val dailySpending: Long,
    ) {
        val free: Long get() = income - fixedCharges - loanRepayments - dailySpending
        /** Repayments / income; 0 when there is no income and no loan, 1 when only loans. */
        val debtRatio: Double get() = when {
            income > 0L -> loanRepayments.toDouble() / income.toDouble()
            loanRepayments > 0L -> 1.0
            else -> 0.0
        }
        /** Largest extra monthly repayment that keeps the ratio at 30 %. */
        val roomForNewLoan: Long get() = (income * 3 / 10 - loanRepayments).coerceAtLeast(0L)

        val verdict: Verdict get() = when {
            free < 0L || debtRatio > MAX_DEBT_RATIO -> Verdict.RISKY
            free < (income * TIGHT_FREE_RATIO).toLong() -> Verdict.TIGHT
            else -> Verdict.HEALTHY
        }

        /** The one sentence that explains the verdict. */
        val reason: String get() = when {
            free < 0L -> "Vous dépensez plus que vous ne gagnez."
            debtRatio > MAX_DEBT_RATIO -> "Vos crédits dépassent 30 % de votre revenu."
            verdict == Verdict.TIGHT -> "Il vous reste moins de 10 % de votre revenu."
            else -> "Vos crédits restent sous 30 % de votre revenu."
        }
    }

    /** A what-if: new income, charges added or removed, a new loan. Zero means unchanged. */
    data class Scenario(
        val income: Long? = null,
        val extraCharges: Long = 0L,
        val removedCharges: Long = 0L,
        val newLoanRepayment: Long = 0L,
    )

    fun apply(base: Budget, s: Scenario): Budget = base.copy(
        income = s.income ?: base.income,
        fixedCharges = (base.fixedCharges + s.extraCharges - s.removedCharges).coerceAtLeast(0L),
        loanRepayments = base.loanRepayments + s.newLoanRepayment,
    )

    /**
     * Monthly repayment of [principal] over [months] at [annualRatePercent] (fixed rate, constant
     * repayments). Rounded up to the franc so the loan is always fully repaid.
     */
    fun monthlyRepayment(principal: Long, months: Int, annualRatePercent: Double = 0.0): Long {
        if (principal <= 0L || months <= 0) return 0L
        val r = annualRatePercent / 100.0 / 12.0
        if (r <= 0.0) return (principal + months - 1) / months
        val payment = principal * r / (1.0 - (1.0 + r).pow(-months))
        return ceil(payment - 1e-6).toLong()
    }

    /** Largest loan whose repayment over [months] fits in [monthlyRepayment]. */
    fun maxPrincipal(monthlyRepayment: Long, months: Int, annualRatePercent: Double = 0.0): Long {
        if (monthlyRepayment <= 0L || months <= 0) return 0L
        val r = annualRatePercent / 100.0 / 12.0
        if (r <= 0.0) return monthlyRepayment * months
        return (monthlyRepayment * (1.0 - (1.0 + r).pow(-months)) / r).toLong()
    }

    /** Monthly cost of a recurring rule (a weekly 25 000 is about 108 625 a month). */
    fun monthlyAmount(rule: RecurringRule): Long = when (rule.cadence) {
        Cadence.DAILY -> rule.amountPositive * 30
        Cadence.WEEKLY -> (rule.amountPositive * 4.345).toLong()
        Cadence.BIWEEKLY -> (rule.amountPositive * 2.1725).toLong()
        Cadence.BIMONTHLY -> rule.amountPositive / 2
        Cadence.MONTHLY -> rule.amountPositive
        Cadence.YEARLY -> rule.amountPositive / 12
    }

    /**
     * Builds today's budget from the user's data.
     *  - income: recurring incomes (salary rule), else the detected salary, else the average of
     *    incomes over the last 90 days;
     *  - fixed charges: active recurring expenses not tied to a loan;
     *  - loan repayments: recurring rules of debts I owe; a debt without a rule but with a deadline
     *    counts as what is left divided by the months to go;
     *  - day-to-day: expenses of the last 90 days that are not recurring occurrences, per month.
     *    Debt payments (tagged with a debt id) are left out: the loan line already counts them.
     * Rules past their end date (echeanceDate before today) no longer count.
     */
    fun from(
        rules: List<RecurringRule>,
        debts: List<Debt>,
        recentTransactions: List<Transaction>,
        detectedSalary: Long?,
        today: LocalDate,
        zoneId: ZoneId,
    ): Budget {
        val active = rules.filter { it.isActive && !it.endedBefore(today, zoneId) }
        val owedDebts = debts.filter { !it.isCompleted && it.direction == DebtDirection.I_OWE && it.remainingAmount > 0L }
        val loanRuleIds = owedDebts.mapNotNull { it.recurringRuleId }.toSet()

        val windowStart = today.minusDays(VARIABLE_WINDOW_DAYS).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val windowEnd = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val window = recentTransactions.filter {
            it.occurredAt in windowStart until windowEnd && it.source != "initial" && !it.isDebtPayment()
        }
        val months = VARIABLE_WINDOW_DAYS / 30.44

        val ruleIncome = active.filter { it.type == TransactionType.INCOME }.sumOf { monthlyAmount(it) }
        val observedIncome = (window.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive } / months).toLong()
        val income = when {
            ruleIncome > 0L -> ruleIncome
            detectedSalary != null && detectedSalary > 0L -> detectedSalary
            else -> observedIncome
        }

        val fixed = active
            .filter { it.type == TransactionType.EXPENSE && it.id !in loanRuleIds }
            .sumOf { monthlyAmount(it) }

        val loans = owedDebts.sumOf { debt ->
            val rule = debt.recurringRuleId?.let { id -> active.firstOrNull { it.id == id } }
            when {
                rule != null -> monthlyAmount(rule)
                debt.deadlineDate != null -> {
                    val deadline = Instant.ofEpochMilli(debt.deadlineDate).atZone(zoneId).toLocalDate()
                    val monthsLeft = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), deadline.withDayOfMonth(1)).coerceAtLeast(1L)
                    (debt.remainingAmount + monthsLeft - 1) / monthsLeft
                }
                else -> 0L
            }
        }

        val daily = (window
            .filter { it.type == TransactionType.EXPENSE && it.recurringRuleId == null }
            .sumOf { it.amountPositive } / months).toLong()

        return Budget(income = income, fixedCharges = fixed, loanRepayments = loans, dailySpending = daily)
    }

    private fun Transaction.isDebtPayment(): Boolean =
        metadata?.containsKey(TransactionRepository.METADATA_DEBT_ID) == true

    private fun RecurringRule.endedBefore(today: LocalDate, zoneId: ZoneId): Boolean =
        echeanceDate?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().isBefore(today) } == true
}
