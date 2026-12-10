package com.finora.app.domain.usecase.category

import com.finora.app.domain.model.Category
import com.finora.app.domain.repository.CategoryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

class ResolveDefaultCategoryIdUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository
) {
    suspend operator fun invoke(targetName: String? = null): Long {
        val categories = categoryRepository.getAllCategories().first()

        if (targetName != null) {
            val cleanTarget = targetName.trim()
            
            // 1. Exact match (case-insensitive)
            val exact = categories.firstOrNull { it.name.trim().equals(cleanTarget, ignoreCase = true) }
            if (exact != null) return exact.id

            // 2. Keyword matching
            val lowerTarget = cleanTarget.lowercase()
            val keywordMap = mapOf(
                "salaire" to "Salaire",
                "paie" to "Salaire",
                "income" to "Salaire",
                "loyer" to "Logement",
                "rent" to "Logement",
                "courses" to "Courses",
                "shopping" to "Achats",
                "resto" to "Restaurant",
                "restaurant" to "Restaurant",
                "alimentation" to "Courses",
                "internet" to "Factures",
                "facture" to "Factures",
                "edf" to "Eau et électricité",
                "sde" to "Eau et électricité",
                "senelec" to "Eau et électricité",
                "eau" to "Eau et électricité",
                "transport" to "Transport",
                "brt" to "Transport",
                "bus" to "Transport",
                "taxi" to "Transport",
                "uber" to "Transport",
                "yango" to "Transport",
                "sunu" to "Transport",
                "transfert" to "Autre",
                "envoyé" to "Autre",
                "envoye" to "Autre",
                "envoi" to "Autre"
            )

            for ((keyword, categoryName) in keywordMap) {
                if (lowerTarget.contains(keyword)) {
                    val match = categories.firstOrNull { it.name.equals(categoryName, ignoreCase = true) }
                    if (match != null) return match.id
                }
            }

            if (targetName.equals("Solde Initial", ignoreCase = true)) {
                val newId = categoryRepository.insertCategory(
                    Category(name = "Solde initial", icon = "icons/investment.png", color = null)
                )
                if (newId > 0) return newId
            }
        }

        val preferred = categories.firstOrNull { it.name.equals("Sans catégorie", ignoreCase = true) }
            ?: categories.firstOrNull { it.name.equals("Autre", ignoreCase = true) }
            ?: categories.firstOrNull()

        if (preferred != null) return preferred.id

        val insertedId = categoryRepository.insertCategory(
            Category(name = "Sans catégorie", icon = null, color = null)
        )
        if (insertedId > 0) return insertedId

        return categoryRepository.getAllCategories().first().firstOrNull()?.id
            ?: error("Aucune catégorie disponible après création de la catégorie par défaut")
    }
}
