package com.finora.app.domain.model

import java.time.LocalDate

enum class Cadence(val key: String, val display: String) {
    DAILY("daily", "Quotidien"),
    WEEKLY("weekly", "Hebdomadaire"),
    BIWEEKLY("biweekly", "Bi-hebdomadaire"),
    BIMONTHLY("bimonthly", "Tous les 2 mois"),
    MONTHLY("monthly", "Mensuel"),
    YEARLY("yearly", "Annuel");

    fun advance(date: LocalDate): LocalDate = when (this) {
        DAILY -> date.plusDays(1)
        WEEKLY -> date.plusWeeks(1)
        BIWEEKLY -> date.plusWeeks(2)
        BIMONTHLY -> date.plusMonths(2)
        MONTHLY -> date.plusMonths(1)
        YEARLY -> date.plusYears(1)
    }

    companion object {
        fun from(key: String): Cadence {
            val normalized = key.trim().lowercase()
            return entries.firstOrNull { it.key == normalized }
                ?: throw IllegalArgumentException("Unknown cadence key: $key")
        }
    }
}

enum class BudgetPeriod(val key: String, val display: String) {
    WEEKLY("weekly", "Hebdomadaire"),
    MONTHLY("monthly", "Mensuel");

    companion object {
        fun from(key: String): BudgetPeriod {
            val normalized = key.trim().lowercase()
            return entries.firstOrNull { it.key == normalized }
                ?: throw IllegalArgumentException("Unknown budget period key: $key")
        }
    }
}

enum class BudgetScope(val key: String, val display: String) {
    GLOBAL("global", "Global"),
    CATEGORY("category", "Par catégorie");

    companion object {
        fun from(key: String): BudgetScope {
            val normalized = key.trim().lowercase()
            return entries.firstOrNull { it.key == normalized }
                ?: throw IllegalArgumentException("Unknown budget scope key: $key")
        }
    }
}

enum class RolloverPolicy(val key: String, val display: String) {
    NONE("none", "Aucun"),
    CARRYOVER("carryover", "Report");

    companion object {
        fun from(key: String): RolloverPolicy {
            val normalized = key.trim().lowercase()
            return entries.firstOrNull { it.key == normalized }
                ?: throw IllegalArgumentException("Unknown rollover policy key: $key")
        }
    }
}

enum class AnomalySensitivity(
    val key: String,
    val display: String,
    val thresholdMultiplier: Double
) {
    RELAXED("relaxed", "Faible", 1.20),
    BALANCED("balanced", "Normale", 1.0),
    STRICT("strict", "Élevée", 0.80);

    companion object {
        fun from(key: String): AnomalySensitivity {
            val normalized = key.trim().lowercase()
            return entries.firstOrNull { it.key == normalized } ?: BALANCED
        }
    }
}
