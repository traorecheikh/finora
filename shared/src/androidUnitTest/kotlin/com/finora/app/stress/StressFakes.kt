package com.finora.app.stress

import androidx.paging.PagingData
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.MerchantCategoryObservation
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

/** In-memory fake mirroring Room semantics: REPLACE on insert, findSimilarTransaction = first row (rowid order) matching. */
class FakeTxRepo : TransactionRepository {
    val rows = mutableListOf<Transaction>()
    var nextId = 1L
    var insertBatchCalls = 0
    var failOnBatchInsert: Throwable? = null
    // index by (type, amount) for O(1)-ish similarity lookups at scale
    private val idx = HashMap<Pair<TransactionType, Long>, MutableList<Transaction>>()

    private fun add(t: Transaction) {
        val withId = if (t.id == 0L) t.copy(id = nextId++) else t
        rows.add(withId)
        idx.getOrPut(withId.type to withId.amountPositive) { mutableListOf() }.add(withId)
    }

    override fun getAllTransactions(): Flow<List<Transaction>> = flowOf(rows.toList())
    override fun getPagedTransactions(query: String, selectedCategoryId: Long?, range: Pair<Long, Long>?): Flow<PagingData<Transaction>> = flowOf(PagingData.empty())
    override suspend fun getTransactionById(id: Long) = rows.firstOrNull { it.id == id }
    override suspend fun insertTransaction(transaction: Transaction) = add(transaction)
    override suspend fun insertTransactions(transactions: List<Transaction>) {
        insertBatchCalls++
        failOnBatchInsert?.let { throw it }
        transactions.forEach { add(it) }
    }
    override suspend fun updateTransaction(transaction: Transaction) {}
    override suspend fun deleteTransaction(transaction: Transaction) { rows.remove(transaction) }
    override suspend fun reassignTransactions(sourceCategoryId: Long, targetCategoryId: Long) {}
    override suspend fun findSimilarTransaction(startMs: Long, endMs: Long, amount: Long, type: TransactionType): Transaction? =
        idx[type to amount]?.firstOrNull { it.occurredAt in startMs..endMs }
    override suspend fun getCategoryObservationsForMerchant(normalizedMerchant: String): List<MerchantCategoryObservation> =
        rows.filter { it.normalizedMerchant == normalizedMerchant.trim().lowercase() }
            .groupBy { it.categoryId }
            .map { (c, l) -> MerchantCategoryObservation(c, l.size, l.maxOf { it.occurredAt }) }
            .sortedWith(compareByDescending<MerchantCategoryObservation> { it.observations }.thenByDescending { it.lastOccurredAt })
    override suspend fun getTransactionsSince(fromEpochMs: Long) = rows.filter { it.occurredAt >= fromEpochMs }
    override suspend fun getCurrentBalance(): Long = rows.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
    override suspend fun deleteAll() { rows.clear(); idx.clear() }
}

class FakeCategoryRepo(initial: List<Category> = listOf(Category(id = 1, name = "Sans catégorie"))) : CategoryRepository {
    val flow = MutableStateFlow(initial)
    override fun getAllCategories(): Flow<List<Category>> = flow
    override suspend fun getCategoryById(id: Long) = flow.value.firstOrNull { it.id == id }
    override suspend fun insertCategory(category: Category): Long {
        val id = (flow.value.maxOfOrNull { it.id } ?: 0L) + 1
        flow.value = flow.value + category.copy(id = id); return id
    }
    override suspend fun deleteCategory(category: Category) {}
    override suspend fun deleteAll() { flow.value = emptyList() }
}

class FakeRuleRepo(initial: List<RecurringRule>) : RecurringRuleRepository {
    val flow = MutableStateFlow(initial)
    override fun getAllRecurringRules(): Flow<List<RecurringRule>> = flow
    override suspend fun insertRecurringRule(rule: RecurringRule) {
        flow.value = flow.value.filterNot { it.id == rule.id } + rule
    }
    override suspend fun insertRecurringRuleAndGetId(rule: RecurringRule): Long { insertRecurringRule(rule); return rule.id }
    override suspend fun deleteRecurringRule(rule: RecurringRule) {}
    override suspend fun reassignRules(sourceCategoryId: Long, targetCategoryId: Long) {}
    override suspend fun deleteAll() {}
}

class FakeLearningRepo(
    val candidates: Map<String, List<MerchantCategoryLearning>> = emptyMap(),
    val recent: List<Pair<String, Int>> = emptyList()
) : MerchantCategoryLearningRepository {
    override suspend fun getCandidatesForMerchant(normalizedMerchant: String) = candidates[normalizedMerchant].orEmpty()
    override suspend fun getRecentMerchantUsage(limit: Int) = recent.take(limit)
    override suspend fun recordSelection(normalizedMerchant: String, categoryId: Long, usedAt: Long) {}
}

class FakeDebtRepo(initial: List<com.finora.app.domain.model.Debt> = emptyList()) : com.finora.app.domain.repository.DebtRepository {
    val flow = MutableStateFlow(initial)
    override fun getAllDebts(): Flow<List<com.finora.app.domain.model.Debt>> = flow
    override fun getActiveDebts(): Flow<List<com.finora.app.domain.model.Debt>> = MutableStateFlow(flow.value.filterNot { it.isCompleted })
    override suspend fun getDebtById(id: Long) = flow.value.firstOrNull { it.id == id }
    override suspend fun insertDebt(debt: com.finora.app.domain.model.Debt): Long { flow.value = flow.value.filterNot { it.id == debt.id } + debt; return debt.id }
    override suspend fun deleteDebt(debt: com.finora.app.domain.model.Debt) { flow.value = flow.value.filterNot { it.id == debt.id } }
    override suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean) {
        flow.value = flow.value.map { if (it.id == id) it.copy(remainingAmount = remaining, isCompleted = completed) else it }
    }
    override suspend fun deleteAll() { flow.value = emptyList() }
}

/** Replaces the DataStore-backed PreferenceManager: records the import summary, optionally failing. */
class FakeImportSummaryStore {
    var calls = 0
    var throwOnSummary: Throwable? = null
    val record: suspend (com.finora.app.domain.usecase.imports.ImportJsonSummary) -> Unit = {
        calls++
        throwOnSummary?.let { throw it }
    }
}

object T {
    val zone: ZoneId get() = ZoneId.systemDefault()
    fun ms(d: LocalDate, hour: Int = 12): Long = d.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    fun today(): LocalDate = LocalDate.now(zone)
    fun tx(
        date: LocalDate, amount: Long, type: TransactionType = TransactionType.EXPENSE,
        merchant: String? = null, cat: Long = 2, hour: Int = 12, source: String = "manual"
    ) = Transaction(
        occurredAt = ms(date, hour), amountPositive = amount, type = type, categoryId = cat,
        merchant = merchant, normalizedMerchant = merchant?.lowercase(), source = source
    )
    inline fun <R> timed(label: String, block: () -> R): Pair<R, Long> {
        val t0 = System.nanoTime(); val r = block(); val ms = (System.nanoTime() - t0) / 1_000_000
        println("TIMING $label = ${ms}ms"); return r to ms
    }
    fun usedMb(): Long { val rt = Runtime.getRuntime(); return (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024) }
}
