package com.finora.app.domain.model

import com.finora.app.core.time.LocalDate

enum class Cadence(val key: String, val display: String) {
    DAILY("daily", "Quotidien"),
    WEEKLY("weekly", "Hebdomadaire"),
    BIWEEKLY("biweekly", "Bi-hebdomadaire"),
    BIMONTHLY("bimonthly", "Tous les 2 mois"),
    MONTHLY("monthly", "Mensuel"),
    YEARLY("yearly", "Annuel");

    /**
     * Next occurrence after [date].
     *
     * Month-based cadences keep the rule's [anchorDay] (its original day-of-month) and clamp it to
     * each month's length, so a rule on the 31st falls on Feb 28/29, then Mar 31, Apr 30... instead
     * of drifting to the 28th forever. An anchor of 31 means "last day of the month".
     * When no anchor is known, a date on the last day of its month is treated as month-end
     * (so Feb 29 yearly comes back on Feb 29 in leap years), otherwise its own day is kept.
     */
    fun advance(date: LocalDate, anchorDay: Int = defaultAnchorDay(date)): LocalDate = when (this) {
        DAILY -> date.plusDays(1)
        WEEKLY -> date.plusWeeks(1)
        BIWEEKLY -> date.plusWeeks(2)
        BIMONTHLY -> withAnchor(date.plusMonths(2), anchorDay)
        MONTHLY -> withAnchor(date.plusMonths(1), anchorDay)
        YEARLY -> withAnchor(date.plusYears(1), anchorDay)
    }

    val isMonthBased: Boolean get() = this == BIMONTHLY || this == MONTHLY || this == YEARLY

    companion object {
        /** Anchor implied by a bare date: month-end dates mean "last day of month" (31). */
        fun defaultAnchorDay(date: LocalDate): Int =
            if (date.dayOfMonth == date.lengthOfMonth()) 31 else date.dayOfMonth

        private fun withAnchor(date: LocalDate, anchorDay: Int): LocalDate {
            val day = anchorDay.coerceIn(1, 31).coerceAtMost(date.lengthOfMonth())
            return date.withDayOfMonth(day)
        }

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
