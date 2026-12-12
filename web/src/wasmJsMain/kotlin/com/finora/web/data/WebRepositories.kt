package com.finora.web.data

import com.finora.app.core.platform.UniqueConstraintException
import com.finora.app.core.paging.PagedData
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.HealthScoreHistory
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.model.firstOnOrAfter
import com.finora.app.domain.model.nextLocalDate
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRemoval
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.DebtPaymentResult
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.HealthScoreHistoryRepository
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.MerchantCategoryObservation
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.TransactionRepository.Companion.METADATA_DEBT_ID
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.repository.WaveSuggestionRepository.Companion.STATUS_ACCEPTED
import com.finora.app.domain.repository.WaveSuggestionRepository.Companion.STATUS_IGNORED
import com.finora.app.domain.repository.WaveSuggestionRepository.Companion.STATUS_PENDING
import com.finora.app.domain.usecase.debt.DebtAmounts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private fun <T> WebDatabase.observe(select: (Tables) -> T): Flow<T> = tables.map(select).distinctUntilChanged()

private val newestFirst = compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id }

private fun signed(t: Transaction) = if (t.type == TransactionType.INCOME) t.amountPositive else -t.amountPositive

// ------------------------------------------------------------------ debt bookkeeping (as DebtRuleSync)

private fun paymentType(direction: DebtDirection) =
    if (direction == DebtDirection.THEY_OWE) TransactionType.INCOME else TransactionType.EXPENSE

private fun Tables.debtOf(tx: Transaction): Debt? {
    tx.metadata?.get(METADATA_DEBT_ID)?.toLongOrNull()?.let { id -> debts.firstOrNull { it.id == id }?.let { return it } }
    val ruleId = tx.recurringRuleId ?: return null
    return debts.firstOrNull { it.recurringRuleId == ruleId }
}

private fun resumed(rule: RecurringRule, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): RecurringRule {
    val anchor = rule.effectiveAnchorDay(zone)
    val start = rule.nextLocalDate(zone) ?: today.plusDays(1)
    val next = rule.cadence.firstOnOrAfter(start, today.plusDays(1), anchor)
    return rule.copy(isActive = true, nextDate = next.atStartOfDay(zone).toInstant().toEpochMilli(), anchorDay = anchor)
}

/** Settled → its plan stops; reopened → its plan starts again after today. */
private fun Tables.onSettledChange(before: Debt, after: Debt): Tables {
    val ruleId = after.recurringRuleId ?: return this
    val rule = rules.firstOrNull { it.id == ruleId } ?: return this
    return when {
        after.isCompleted && !before.isCompleted -> copy(rules = rules.upsert(rule.copy(isActive = false)) { it.id })
        !after.isCompleted && before.isCompleted && !rule.isActive ->
            copy(rules = rules.upsert(resumed(rule, LocalDate.now())) { it.id })
        else -> this
    }
}

private fun Tables.onDirectionChange(before: Debt, after: Debt): Tables {
    if (before.direction == after.direction) return this
    val type = paymentType(after.direction)
    val linked = { t: Transaction ->
        t.metadata?.get(METADATA_DEBT_ID) == after.id.toString() ||
            (after.recurringRuleId != null && t.recurringRuleId == after.recurringRuleId)
    }
    return copy(
        transactions = transactions.map { if (linked(it) && it.type != type) it.copy(type = type) else it },
        rules = rules.map { if (it.id == after.recurringRuleId && it.type != type) it.copy(type = type) else it },
    )
}

/** [paidDelta] more paid on the debt (negative: money put back). */
private fun Tables.shiftDebt(debtId: Long, paidDelta: Long): Tables {
    if (paidDelta == 0L) return this
    val debt = debts.firstOrNull { it.id == debtId } ?: return this
    val remaining = DebtAmounts.applyPaid(debt.originalAmount, debt.remainingAmount, paidDelta)
    val completed = remaining == 0L
    if (remaining == debt.remainingAmount && completed == debt.isCompleted) return this
    val after = debt.copy(remainingAmount = remaining, isCompleted = completed)
    return copy(debts = debts.upsert(after) { it.id }).onSettledChange(debt, after)
}

/** Moves debts after [old] became [new] (either may be null). */
private fun Tables.applyDebtChange(old: Transaction?, new: Transaction?): Tables {
    val oldDebt = old?.let { debtOf(it)?.id }
    val newDebt = new?.let { debtOf(it)?.id }
    return if (oldDebt != null && oldDebt == newDebt) {
        shiftDebt(oldDebt, new.amountPositive - old.amountPositive)
    } else {
        var t = this
        if (old != null && oldDebt != null) t = t.shiftDebt(oldDebt, -old.amountPositive)
        if (new != null && newDebt != null) t = t.shiftDebt(newDebt, new.amountPositive)
        t
    }
}

// ------------------------------------------------------------------ transactions

/** Room REPLACE: a row with the same id or the same (recurringRuleId, occurredAt) is replaced. */
private fun Tables.replaceTransaction(row: Transaction): Tables = copy(
    transactions = transactions.filterNot {
        it.id == row.id || (row.recurringRuleId != null && it.recurringRuleId == row.recurringRuleId && it.occurredAt == row.occurredAt)
    } + row
)

class WebTransactionRepository(private val db: WebDatabase) : TransactionRepository {
    private fun withId(t: Transaction) = if (t.id == 0L) t.copy(id = db.newId()) else t

    override fun getAllTransactions(): Flow<List<Transaction>> = db.observe { it.transactions.sortedWith(newestFirst) }

    override fun getPagedTransactions(query: String, selectedCategoryId: Long?, range: Pair<Long, Long>?): Flow<PagedData<Transaction>> {
        val q = query.trim().lowercase()
        val digits = query.replace(Regex("[^0-9]"), "")
        return db.observe { t ->
            val matchingCategories = if (q.isEmpty()) emptySet() else
                t.categories.filter { it.name.lowercase().contains(q) }.map { it.id }.toSet()
            t.transactions.filter { tx ->
                (q.isEmpty() || tx.merchant.orEmpty().lowercase().contains(q) || tx.note.orEmpty().lowercase().contains(q) ||
                    (digits.isNotEmpty() && tx.amountPositive.toString().contains(digits)) || tx.categoryId in matchingCategories) &&
                    (selectedCategoryId == null || tx.categoryId == selectedCategoryId) &&
                    (range == null || (tx.occurredAt >= range.first && tx.occurredAt < range.second))
            }.sortedWith(newestFirst)
        }.map { PagedData(it) }
    }

    override suspend fun getTransactionById(id: Long) = db.current.transactions.firstOrNull { it.id == id }

    override suspend fun insertTransaction(transaction: Transaction) { insertTransactionAndGetId(transaction) }

    override suspend fun insertTransactionAndGetId(transaction: Transaction): Long {
        val row = withId(transaction)
        db.edit { t ->
            val existing = t.transactions.firstOrNull { it.id == row.id }
            t.replaceTransaction(row).applyDebtChange(existing, row)
        }
        return row.id
    }

    override suspend fun insertTransactions(transactions: List<Transaction>) {
        val rows = transactions.map(::withId)
        db.edit { t -> rows.fold(t) { acc, row -> acc.replaceTransaction(row) } }
    }

    override suspend fun updateTransaction(transaction: Transaction) {
        db.edit { t ->
            val old = t.transactions.firstOrNull { it.id == transaction.id } ?: return@edit t
            val clash = transaction.recurringRuleId != null && t.transactions.any {
                it.id != transaction.id && it.recurringRuleId == transaction.recurringRuleId && it.occurredAt == transaction.occurredAt
            }
            if (clash) throw UniqueConstraintException("transactions.recurringRuleId, transactions.occurredAt")
            t.copy(transactions = t.transactions.upsert(transaction) { it.id }).applyDebtChange(old, transaction)
        }
    }

    override suspend fun deleteTransaction(transaction: Transaction) = deleteTransactionById(transaction.id)

    override suspend fun deleteTransactionById(id: Long) {
        db.edit { t ->
            val old = t.transactions.firstOrNull { it.id == id } ?: return@edit t
            t.copy(transactions = t.transactions.filterNot { it.id == id }).applyDebtChange(old, null)
        }
    }

    override suspend fun reassignTransactions(sourceCategoryId: Long, targetCategoryId: Long) = db.edit { t ->
        t.copy(transactions = t.transactions.map { if (it.categoryId == sourceCategoryId) it.copy(categoryId = targetCategoryId) else it })
    }

    override suspend fun findSimilarTransaction(startMs: Long, endMs: Long, amount: Long, type: TransactionType) =
        db.current.transactions.firstOrNull { it.occurredAt in startMs..endMs && it.amountPositive == amount && it.type == type }

    override suspend fun getCategoryObservationsForMerchant(normalizedMerchant: String): List<MerchantCategoryObservation> {
        val key = normalizedMerchant.trim().lowercase()
        return db.current.transactions.filter { it.normalizedMerchant == key }
            .groupBy { it.categoryId }
            .map { (cat, rows) -> MerchantCategoryObservation(cat, rows.size, rows.maxOf { it.occurredAt }) }
            .sortedWith(compareByDescending<MerchantCategoryObservation> { it.observations }.thenByDescending { it.lastOccurredAt })
    }

    override suspend fun getTransactionsSince(fromEpochMs: Long) =
        db.current.transactions.filter { it.occurredAt >= fromEpochMs }.sortedWith(newestFirst)

    override suspend fun getCurrentBalance(): Long = db.current.transactions.sumOf(::signed)

    override suspend fun deleteAll() = db.edit { it.copy(transactions = emptyList()) }

    override fun observeNetBetween(startMs: Long, endMs: Long): Flow<Long> =
        db.observe { t -> t.transactions.filter { it.occurredAt >= startMs && it.occurredAt < endMs }.sumOf(::signed) }

    override fun observeCount(): Flow<Int> = db.observe { it.transactions.size }

    override fun observeTransactionById(id: Long): Flow<Transaction?> = db.observe { t -> t.transactions.firstOrNull { it.id == id } }

    override fun observeBalance(): Flow<Long> = db.observe { t -> t.transactions.sumOf(::signed) }

    override fun observeTransactionsBetween(fromEpochMs: Long, toEpochMsExclusive: Long) = db.observe { t ->
        t.transactions.filter { it.occurredAt >= fromEpochMs && it.occurredAt < toEpochMsExclusive }.sortedWith(newestFirst)
    }

    override fun observeTransactionsSince(fromEpochMs: Long) = db.observe { t ->
        t.transactions.filter { it.occurredAt >= fromEpochMs }.sortedWith(newestFirst)
    }

    override fun observeExpensesSince(fromEpochMs: Long) = db.observe { t ->
        t.transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= fromEpochMs }.sortedWith(newestFirst)
    }

    override fun observeDebtPayments(debtId: Long, recurringRuleId: Long?) = db.observe { t ->
        t.transactions.filter {
            (recurringRuleId != null && it.recurringRuleId == recurringRuleId) || it.metadata?.get(METADATA_DEBT_ID) == debtId.toString()
        }.sortedWith(newestFirst)
    }
}

// ------------------------------------------------------------------ categories

class WebCategoryRepository(private val db: WebDatabase) : CategoryRepository {
    override fun getAllCategories(): Flow<List<Category>> = db.observe { t -> t.categories.sortedBy { it.name } }

    override suspend fun getCategoryById(id: Long) = db.current.categories.firstOrNull { it.id == id }

    /** Room IGNORE: an existing id is left untouched. */
    override suspend fun insertCategory(category: Category): Long {
        if (category.id != 0L && db.current.categories.any { it.id == category.id }) return -1L
        val row = if (category.id == 0L) category.copy(id = db.newId()) else category
        db.edit { it.copy(categories = it.categories + row) }
        return row.id
    }

    override suspend fun updateCategory(category: Category) =
        db.edit { t -> t.copy(categories = t.categories.map { if (it.id == category.id) category else it }) }

    override suspend fun deleteCategory(category: Category) =
        db.edit { t -> t.copy(categories = t.categories.filterNot { it.id == category.id }) }

    override suspend fun deleteAll() = db.edit { it.copy(categories = emptyList()) }

    override suspend fun removeCategory(categoryId: Long, targetCategoryId: Long, isMerge: Boolean): CategoryRemoval? {
        if (categoryId == targetCategoryId) return null
        return db.update { t ->
            val category = t.categories.firstOrNull { it.id == categoryId } ?: return@update t to null
            if (t.categories.none { it.id == targetCategoryId }) return@update t to null
            val txIds = t.transactions.filter { it.categoryId == categoryId }.map { it.id }
            val ruleIds = t.rules.filter { it.categoryId == categoryId }.map { it.id }
            val debtIds = t.debts.filter { it.categoryId == categoryId }.map { it.id }
            val sourceBudgets = t.budgets.filter { it.categoryId == categoryId && it.scope == BudgetScope.CATEGORY }
            val targetPeriods = t.budgets.filter { it.categoryId == targetCategoryId }.map { it.period }.toSet()
            val (toMove, toDelete) = if (isMerge) sourceBudgets.partition { it.period !in targetPeriods }
            else emptyList<Budget>() to sourceBudgets
            val moveIds = toMove.map { it.id }.toSet()
            val deleteIds = toDelete.map { it.id }.toSet()

            val sourceLearning = t.learning.filter { it.categoryId == categoryId }
            var targetBefore = emptyList<MerchantCategoryLearning>()
            var learning = t.learning
            if (isMerge && sourceLearning.isNotEmpty()) {
                val merchants = sourceLearning.map { it.normalizedMerchant }.toSet()
                targetBefore = learning.filter { it.categoryId == targetCategoryId && it.normalizedMerchant in merchants }
                val byMerchant = targetBefore.associateBy { it.normalizedMerchant }
                val merged = sourceLearning.map { src ->
                    val existing = byMerchant[src.normalizedMerchant]
                    MerchantCategoryLearning(
                        normalizedMerchant = src.normalizedMerchant,
                        categoryId = targetCategoryId,
                        usageCount = src.usageCount + (existing?.usageCount ?: 0),
                        lastUsedAt = maxOf(src.lastUsedAt, existing?.lastUsedAt ?: 0L),
                    )
                }
                learning = learning.filterNot { it.categoryId == targetCategoryId && it.normalizedMerchant in merchants } + merged
            }
            learning = learning.filterNot { it.categoryId == categoryId }

            val next = t.copy(
                transactions = t.transactions.map { if (it.categoryId == categoryId) it.copy(categoryId = targetCategoryId) else it },
                rules = t.rules.map { if (it.categoryId == categoryId) it.copy(categoryId = targetCategoryId) else it },
                debts = t.debts.map { if (it.categoryId == categoryId) it.copy(categoryId = targetCategoryId) else it },
                budgets = t.budgets.filterNot { it.id in deleteIds }
                    .map { if (it.id in moveIds) it.copy(categoryId = targetCategoryId) else it },
                learning = learning,
                categories = t.categories.filterNot { it.id == categoryId },
            )
            next to CategoryRemoval(
                category = category, targetCategoryId = targetCategoryId, isMerge = isMerge,
                transactionIds = txIds, ruleIds = ruleIds, debtIds = debtIds,
                movedBudgetIds = toMove.map { it.id }, deletedBudgets = toDelete,
                sourceLearning = sourceLearning, targetLearningBefore = targetBefore,
            )
        }
    }

    override suspend fun restoreCategory(removal: CategoryRemoval) = db.edit { t ->
        val id = removal.category.id
        val tx = removal.transactionIds.toSet()
        val rules = removal.ruleIds.toSet()
        val debts = removal.debtIds.toSet()
        val moved = removal.movedBudgetIds.toSet()
        var learning = t.learning
        if (removal.sourceLearning.isNotEmpty()) {
            if (removal.isMerge) {
                val merchants = removal.sourceLearning.map { it.normalizedMerchant }.toSet()
                learning = learning.filterNot { it.categoryId == removal.targetCategoryId && it.normalizedMerchant in merchants } +
                    removal.targetLearningBefore
            }
            learning = learning + removal.sourceLearning
        }
        t.copy(
            categories = if (t.categories.any { it.id == id }) t.categories else t.categories + removal.category,
            transactions = t.transactions.map { if (it.id in tx) it.copy(categoryId = id) else it },
            rules = t.rules.map { if (it.id in rules) it.copy(categoryId = id) else it },
            debts = t.debts.map { if (it.id in debts) it.copy(categoryId = id) else it },
            budgets = t.budgets.map { if (it.id in moved) it.copy(categoryId = id) else it } + removal.deletedBudgets,
            learning = learning,
        )
    }
}

// ------------------------------------------------------------------ budgets, goals, rules, history

class WebBudgetRepository(private val db: WebDatabase) : BudgetRepository {
    override fun getAllBudgets(): Flow<List<Budget>> = db.observe { it.budgets }
    override suspend fun insertBudget(budget: Budget) {
        val row = if (budget.id == 0L) budget.copy(id = db.newId()) else budget
        db.edit { it.copy(budgets = it.budgets.upsert(row) { b -> b.id }) }
    }
    override suspend fun deleteBudget(budget: Budget) = db.edit { t -> t.copy(budgets = t.budgets.filterNot { it.id == budget.id }) }
    override suspend fun deleteAll() = db.edit { it.copy(budgets = emptyList()) }
}

class WebGoalRepository(private val db: WebDatabase) : GoalRepository {
    override fun getAllGoals(): Flow<List<Goal>> =
        db.observe { t -> t.goals.sortedWith(compareBy<Goal>({ it.priority }, { it.id })) }
    override suspend fun insertGoal(goal: Goal) {
        val row = if (goal.id == 0L) goal.copy(id = db.newId()) else goal
        db.edit { it.copy(goals = it.goals.upsert(row) { g -> g.id }) }
    }
    override suspend fun updateGoal(goal: Goal) = db.edit { t -> t.copy(goals = t.goals.map { if (it.id == goal.id) goal else it }) }
    override suspend fun updateGoalPriority(id: Long, priority: Int) =
        db.edit { t -> t.copy(goals = t.goals.map { if (it.id == id) it.copy(priority = priority) else it }) }
    override suspend fun deleteGoal(goal: Goal) = db.edit { t -> t.copy(goals = t.goals.filterNot { it.id == goal.id }) }
    override suspend fun deleteAll() = db.edit { it.copy(goals = emptyList()) }
    override suspend fun getGoalById(id: Long) = db.current.goals.firstOrNull { it.id == id }
}

class WebRecurringRuleRepository(private val db: WebDatabase) : RecurringRuleRepository {
    override fun getAllRecurringRules(): Flow<List<RecurringRule>> = db.observe { it.rules }
    override suspend fun insertRecurringRule(rule: RecurringRule) { insertRecurringRuleAndGetId(rule) }
    override suspend fun insertRecurringRuleAndGetId(rule: RecurringRule): Long {
        val row = if (rule.id == 0L) rule.copy(id = db.newId()) else rule
        db.edit { it.copy(rules = it.rules.upsert(row) { r -> r.id }) }
        return row.id
    }
    override suspend fun deleteRecurringRule(rule: RecurringRule) = db.edit { t -> t.copy(rules = t.rules.filterNot { it.id == rule.id }) }
    override suspend fun reassignRules(sourceCategoryId: Long, targetCategoryId: Long) = db.edit { t ->
        t.copy(rules = t.rules.map { if (it.categoryId == sourceCategoryId) it.copy(categoryId = targetCategoryId) else it })
    }
    override suspend fun deleteAll() = db.edit { it.copy(rules = emptyList()) }
}

class WebHealthScoreHistoryRepository(private val db: WebDatabase) : HealthScoreHistoryRepository {
    override fun getAllHistory(): Flow<List<HealthScoreHistory>> = db.observe { t -> t.health.sortedByDescending { it.recordedAt } }
    override suspend fun insert(entry: HealthScoreHistory) {
        val row = if (entry.id == 0L) entry.copy(id = db.newId()) else entry
        db.edit { it.copy(health = it.health.upsert(row) { h -> h.id }) }
    }
    override suspend fun pruneOldHistory(thresholdMs: Long) = db.edit { t -> t.copy(health = t.health.filter { it.recordedAt >= thresholdMs }) }
}

class WebMerchantCategoryLearningRepository(private val db: WebDatabase) : MerchantCategoryLearningRepository {
    override suspend fun getCandidatesForMerchant(normalizedMerchant: String): List<MerchantCategoryLearning> {
        val key = normalizedMerchant.trim().lowercase()
        return db.current.learning.filter { it.normalizedMerchant == key }
            .sortedWith(compareByDescending<MerchantCategoryLearning> { it.usageCount }.thenByDescending { it.lastUsedAt })
    }

    override suspend fun getRecentMerchantUsage(limit: Int): List<Pair<String, Int>> =
        db.current.learning.groupBy { it.normalizedMerchant }
            .entries.sortedByDescending { (_, rows) -> rows.maxOf { it.lastUsedAt } }
            .take(limit.coerceAtLeast(1))
            .map { (merchant, rows) -> merchant to rows.sumOf { it.usageCount } }

    override suspend fun recordSelection(normalizedMerchant: String, categoryId: Long, usedAt: Long) {
        val key = normalizedMerchant.trim().lowercase()
        if (key.isBlank()) return
        db.edit { t ->
            val existing = t.learning.firstOrNull { it.normalizedMerchant == key && it.categoryId == categoryId }
            val row = existing?.copy(usageCount = existing.usageCount + 1, lastUsedAt = usedAt)
                ?: MerchantCategoryLearning(key, categoryId, 1, usedAt)
            t.copy(learning = t.learning.filterNot { it.normalizedMerchant == key && it.categoryId == categoryId } + row)
        }
    }
}

// ------------------------------------------------------------------ debts

class WebDebtRepository(private val db: WebDatabase) : DebtRepository {
    private val newestFirst = compareByDescending<Debt> { it.createdAt }

    override fun getAllDebts(): Flow<List<Debt>> = db.observe { t -> t.debts.sortedWith(newestFirst) }
    override fun getActiveDebts(): Flow<List<Debt>> = db.observe { t -> t.debts.filter { !it.isCompleted }.sortedWith(newestFirst) }
    override suspend fun getDebtById(id: Long) = db.current.debts.firstOrNull { it.id == id }
    override suspend fun insertDebt(debt: Debt): Long {
        val row = if (debt.id == 0L) debt.copy(id = db.newId()) else debt
        db.edit { it.copy(debts = it.debts.upsert(row) { d -> d.id }) }
        return row.id
    }
    override suspend fun deleteDebt(debt: Debt) = db.edit { t -> t.copy(debts = t.debts.filterNot { it.id == debt.id }) }
    override suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean) = db.edit { t ->
        t.copy(debts = t.debts.map { if (it.id == id) it.copy(remainingAmount = remaining, isCompleted = completed) else it })
    }
    override suspend fun deleteAll() = db.edit { it.copy(debts = emptyList()) }

    override suspend fun recordPayment(debtId: Long, requestedAmount: Long, categoryId: Long, occurredAt: Long): DebtPaymentResult? {
        if (requestedAmount <= 0L) return null
        val txId = db.newId()
        return db.update { t ->
            val debt = t.debts.firstOrNull { it.id == debtId } ?: return@update t to null
            if (debt.isCompleted || debt.remainingAmount <= 0L) return@update t to null
            val applied = requestedAmount.coerceAtMost(debt.remainingAmount)
            val remaining = debt.remainingAmount - applied
            val completed = remaining == 0L
            val theyOweMe = debt.direction == DebtDirection.THEY_OWE
            val tx = Transaction(
                id = txId,
                occurredAt = occurredAt,
                amountPositive = applied,
                type = if (theyOweMe) TransactionType.INCOME else TransactionType.EXPENSE,
                categoryId = categoryId,
                merchant = debt.counterparty.ifBlank { debt.label },
                note = if (theyOweMe) "Remboursement reçu · ${debt.label}" else "Remboursement · ${debt.label}",
                source = "manual",
                metadata = mapOf(METADATA_DEBT_ID to debt.id.toString()),
            )
            val next = t.copy(
                debts = t.debts.upsert(debt.copy(remainingAmount = remaining, isCompleted = completed)) { it.id },
                rules = if (completed) t.rules.map { if (it.id == debt.recurringRuleId) it.copy(isActive = false) else it } else t.rules,
                transactions = t.transactions + tx,
            )
            next to DebtPaymentResult(applied, remaining, completed, applied < requestedAmount, txId)
        }
    }

    override suspend fun updateDebt(id: Long, change: (Debt) -> Debt): Debt? = db.update { t ->
        val current = t.debts.firstOrNull { it.id == id } ?: return@update t to null
        val updated = change(current).copy(id = id)
        t.copy(debts = t.debts.upsert(updated) { it.id })
            .onDirectionChange(current, updated)
            .onSettledChange(current, updated) to updated
    }

    override suspend fun deleteDebtKeepingPayments(debtId: Long) = db.edit { t ->
        val debt = t.debts.firstOrNull { it.id == debtId } ?: return@edit t
        val ruleId = debt.recurringRuleId
        t.copy(
            transactions = t.transactions.map { tx ->
                var row = tx
                if (row.metadata?.get(METADATA_DEBT_ID) == debt.id.toString()) {
                    row = row.copy(metadata = row.metadata?.minus(METADATA_DEBT_ID)?.takeIf { it.isNotEmpty() })
                }
                if (ruleId != null && row.recurringRuleId == ruleId) row = row.copy(recurringRuleId = null)
                row
            },
            rules = if (ruleId != null) t.rules.filterNot { it.id == ruleId } else t.rules,
            debts = t.debts.filterNot { it.id == debtId },
        )
    }
}

// ------------------------------------------------------------------ Wave (no SMS on the web, kept for imports)

class WebWaveSuggestionRepository(private val db: WebDatabase) : WaveSuggestionRepository {
    private fun setStatus(id: Long, from: String?, to: String): Boolean = db.update { t ->
        val row = t.wave.firstOrNull { it.id == id && (from == null || it.status == from) } ?: return@update t to false
        t.copy(wave = t.wave.upsert(row.copy(status = to)) { it.id }) to true
    }

    override suspend fun insert(suggestion: WaveSuggestion): Long {
        val row = if (suggestion.id == 0L) suggestion.copy(id = db.newId()) else suggestion
        db.edit { it.copy(wave = it.wave.upsert(row) { w -> w.id }) }
        return row.id
    }
    override fun getPending() = db.observe { t -> t.wave.filter { it.status == STATUS_PENDING }.sortedByDescending { it.detectedAt } }
    override fun getPendingCount() = db.observe { t -> t.wave.count { it.status == STATUS_PENDING } }
    override fun getAcceptedCount() = db.observe { t -> t.wave.count { it.status == STATUS_ACCEPTED } }
    override suspend fun getById(id: Long) = db.current.wave.firstOrNull { it.id == id }
    override suspend fun accept(id: Long) { setStatus(id, STATUS_PENDING, STATUS_ACCEPTED) }
    override suspend fun ignore(id: Long) { setStatus(id, STATUS_PENDING, STATUS_IGNORED) }
    override suspend fun existsRecentDuplicate(rawText: String, minDetectedAt: Long) =
        db.current.wave.any { it.rawText == rawText && it.detectedAt >= minDetectedAt }
    override suspend fun ignoreAllPending(): Int = db.update { t ->
        val n = t.wave.count { it.status == STATUS_PENDING }
        t.copy(wave = t.wave.map { if (it.status == STATUS_PENDING) it.copy(status = STATUS_IGNORED) else it }) to n
    }
    override suspend fun acceptAndBook(id: Long, transaction: Transaction): Long? {
        val row = if (transaction.id == 0L) transaction.copy(id = db.newId()) else transaction
        return db.update { t ->
            val s = t.wave.firstOrNull { it.id == id && it.status == STATUS_PENDING } ?: return@update t to null
            t.copy(wave = t.wave.upsert(s.copy(status = STATUS_ACCEPTED)) { it.id }).replaceTransaction(row) to row.id
        }
    }
    override suspend fun ignoreIfPending(id: Long) = setStatus(id, STATUS_PENDING, STATUS_IGNORED)
    override suspend fun getPendingIds() = db.current.wave.filter { it.status == STATUS_PENDING }.map { it.id }
    override suspend fun revertToPending(id: Long, bookedTransactionId: Long?): Boolean = db.update { t ->
        val s = t.wave.firstOrNull { it.id == id } ?: return@update t to false
        if (s.status == STATUS_PENDING) return@update t to false
        t.copy(
            wave = t.wave.upsert(s.copy(status = STATUS_PENDING)) { it.id },
            transactions = if (bookedTransactionId != null) t.transactions.filterNot { it.id == bookedTransactionId } else t.transactions,
        ) to true
    }
}
