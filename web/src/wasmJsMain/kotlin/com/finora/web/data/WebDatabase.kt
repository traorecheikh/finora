package com.finora.web.data

import com.finora.app.core.platform.DbTransactionRunner
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.HealthScoreHistory
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.WaveSuggestion
import kotlinx.browser.localStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Every table of the web app, saved whole to localStorage after each change. */
@Serializable
data class Tables(
    val transactions: List<Transaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val rules: List<RecurringRule> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val learning: List<MerchantCategoryLearning> = emptyList(),
    val wave: List<WaveSuggestion> = emptyList(),
    val health: List<HealthScoreHistory> = emptyList(),
    val nextId: Long = 1000,
)

/**
 * The browser's database: one state holding all tables. Kotlin/Wasm runs on a single thread and
 * no repository suspends inside [update], so each update is atomic like a Room transaction.
 */
class WebDatabase : DbTransactionRunner {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val _tables = MutableStateFlow(load())
    val tables: StateFlow<Tables> = _tables.asStateFlow()

    val current: Tables get() = _tables.value

    /** Applies [change], saves, and returns its result. */
    fun <R> update(change: (Tables) -> Pair<Tables, R>): R {
        val (next, result) = change(_tables.value)
        if (next !== _tables.value) {
            _tables.value = next
            save(next)
        }
        return result
    }

    fun edit(change: (Tables) -> Tables) = update { change(it) to Unit }

    /** A fresh row id, never reused. */
    fun newId(): Long = update { t -> t.copy(nextId = t.nextId + 1) to t.nextId }

    override suspend fun <R> inTransaction(block: suspend () -> R): R = block()

    fun exportJson(): String = json.encodeToString(Tables.serializer(), current)

    fun importJson(text: String) {
        val tables = json.decodeFromString(Tables.serializer(), text)
        val maxId = listOf(
            tables.transactions.maxOfOrNull { it.id }, tables.categories.maxOfOrNull { it.id },
            tables.budgets.maxOfOrNull { it.id }, tables.goals.maxOfOrNull { it.id },
            tables.rules.maxOfOrNull { it.id }, tables.debts.maxOfOrNull { it.id },
            tables.wave.maxOfOrNull { it.id }, tables.health.maxOfOrNull { it.id },
        ).maxOf { it ?: 0L }
        edit { tables.copy(nextId = maxOf(tables.nextId, maxId + 1)) }
    }

    fun wipe() = edit { Tables(categories = DEFAULT_CATEGORIES) }

    private fun load(): Tables {
        val saved = runCatching { localStorage.getItem(KEY) }.getOrNull()
        if (saved != null) {
            runCatching { return json.decodeFromString(Tables.serializer(), saved) }
                .onFailure { println("Finora: stored data unreadable, starting fresh: ${it.message}") }
        }
        return Tables(categories = DEFAULT_CATEGORIES)
    }

    private fun save(tables: Tables) {
        runCatching { localStorage.setItem(KEY, json.encodeToString(Tables.serializer(), tables)) }
            .onFailure { println("Finora: could not save data: ${it.message}") }
    }

    companion object {
        private const val KEY = "finora.db.v1"

        /** Same ids, names and icons as the Android database seed. */
        val DEFAULT_CATEGORIES: List<Category> = listOf(
            Triple(1L, "Sans catégorie", null),
            Triple(2L, "Alimentation", "icons/food.png"),
            Triple(3L, "Transport", "icons/transport.png"),
            Triple(4L, "Logement", "icons/rent.png"),
            Triple(5L, "Loisirs", "icons/entertainment.png"),
            Triple(6L, "Santé", "icons/health.png"),
            Triple(7L, "Salaire", "icons/salary.png"),
            Triple(8L, "Restaurant", "icons/restaurant.png"),
            Triple(9L, "Achats", "icons/shopping.png"),
            Triple(10L, "Courses", "icons/groceries.png"),
            Triple(11L, "Abonnements", "icons/subscriptions.png"),
            Triple(12L, "Factures", "icons/bills.png"),
            Triple(13L, "Eau et électricité", "icons/utilities.png"),
            Triple(14L, "Investissement", "icons/investment.png"),
            Triple(15L, "Freelance", "icons/freelance.png"),
            Triple(16L, "Bonus", "icons/bonus.png"),
            Triple(17L, "Éducation", "icons/education.png"),
            Triple(18L, "Sport", "icons/fitness.png"),
            Triple(19L, "Vêtements", "icons/clothing.png"),
            Triple(20L, "Beauté", "icons/beauty.png"),
            Triple(21L, "Technologie", "icons/tech.png"),
            Triple(22L, "Voyage", "icons/travel.png"),
            Triple(23L, "Assurance", "icons/insurance.png"),
            Triple(24L, "Entretien", "icons/maintenance.png"),
            Triple(25L, "Famille", "icons/family.png"),
            Triple(26L, "Dons", "icons/charity.png"),
            Triple(27L, "Animaux", "icons/pets.png"),
            Triple(28L, "Cadeaux", "icons/gift.png"),
            Triple(29L, "Remboursement", "icons/refund.png"),
            Triple(30L, "Activité pro", "icons/business.png"),
            Triple(31L, "Autre", "icons/other.png"),
        ).map { (id, name, icon) -> Category(id = id, name = name, icon = icon) }
    }
}

/** Replaces the row with the same id, or appends it (Room's REPLACE). */
internal fun <T> List<T>.upsert(row: T, id: (T) -> Long): List<T> {
    val i = indexOfFirst { id(it) == id(row) }
    return if (i < 0) this + row else toMutableList().also { it[i] = row }
}
