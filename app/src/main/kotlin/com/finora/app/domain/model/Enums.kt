package com.finora.app.domain.model

enum class Cadence(val key: String, val display: String) {
    DAILY("daily", "Quotidien"),
    WEEKLY("weekly", "Hebdomadaire"),
    BIWEEKLY("biweekly", "Bi-hebdomadaire"),
    MONTHLY("monthly", "Mensuel"),
    YEARLY("yearly", "Annuel");

    companion object {
        fun from(key: String) = entries.firstOrNull { it.key == key } ?: MONTHLY
    }
}

enum class BudgetPeriod(val key: String, val display: String) {
    WEEKLY("weekly", "Hebdomadaire"),
    MONTHLY("monthly", "Mensuel");

    companion object {
        fun from(key: String) = entries.firstOrNull { it.key == key } ?: MONTHLY
    }
}

enum class BudgetScope(val key: String, val display: String) {
    GLOBAL("global", "Global"),
    CATEGORY("category", "Par catégorie");

    companion object {
        fun from(key: String) = entries.firstOrNull { it.key == key } ?: GLOBAL
    }
}

enum class RolloverPolicy(val key: String, val display: String) {
    NONE("none", "Aucun"),
    CARRYOVER("carryover", "Report");

    companion object {
        fun from(key: String) = entries.firstOrNull { it.key == key } ?: NONE
    }
}
