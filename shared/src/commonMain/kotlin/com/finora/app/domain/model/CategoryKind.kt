package com.finora.app.domain.model

/*
 * Categories carry no type in the database, so the built-in ones are sorted by their icon key:
 * an income never offers "Restaurant", an expense never offers "Salaire". A category the user
 * created (unknown icon) fits both.
 */

/** Built-in income categories, in the order the picker shows them: the salary first. */
private val INCOME_ORDER = listOf("salary", "freelance", "bonus", "business", "investment", "refund", "gift", "other")

/** Everyday expenses first, so the first chips are the ones most entries need. */
private val EXPENSE_ORDER = listOf(
    "food", "groceries", "transport", "restaurant", "bills", "utilities", "rent", "health",
    "subscriptions", "shopping", "family", "clothing", "education", "tech", "beauty", "fitness",
    "entertainment", "travel", "gift", "charity", "maintenance", "insurance", "pets",
    "investment", "business", "refund", "other",
)

/** Built-in categories that only make sense as income. */
private val INCOME_ONLY = setOf("salary", "freelance", "bonus")

/** Built-in categories that make sense both ways (a gift given or received, a refund...). */
private val BOTH = setOf("business", "investment", "refund", "gift", "other")

private val Category.iconKey: String?
    get() = icon?.substringAfterLast('/')?.substringBeforeLast('.')

private val Category.isBuiltIn: Boolean get() = id in 1L..31L

/** True when this category can be picked for an entry of [type]. */
fun Category.fits(type: TransactionType): Boolean {
    if (!isBuiltIn) return true
    val key = iconKey ?: return true // "Sans catégorie"
    return when (type) {
        TransactionType.INCOME -> key in INCOME_ONLY || key in BOTH
        else -> key !in INCOME_ONLY
    }
}

/**
 * The categories for [type], most likely first (salary for income, food and transport for an
 * expense). The user's own categories come right after the everyday ones' list ends, by name.
 */
fun List<Category>.forType(type: TransactionType): List<Category> {
    val order = if (type == TransactionType.INCOME) INCOME_ORDER else EXPENSE_ORDER
    // "Solde initial" is the onboarding's opening entry, never a choice.
    return filter { it.fits(type) && it.id != 1L && !it.name.equals("Solde initial", ignoreCase = true) }
        .sortedWith(compareBy<Category> { c -> order.indexOf(c.iconKey).let { if (it < 0) order.size else it } }.thenBy { it.name })
}
