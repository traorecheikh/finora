package com.finora.app.domain.usecase.insight

import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

data class Insight(
    val id: String,
    val kind: String,
    val title: String,
    val action: String,
    val expectedImpact: Double,
    val confidence: Double,
    val urgency: String
)

class GenerateInsightsUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository
) {
    operator fun invoke(): Flow<List<Insight>> {
        return transactionRepository.getAllTransactions().map { transactions ->
            invokeSync(transactions)
        }
    }

    fun invokeSync(transactions: List<Transaction>): List<Insight> {
        val insights = mutableListOf<Insight>()
        val now = Instant.now()
        val thirtyDaysAgo = now.minusSeconds(30L * 24 * 3600)

        val recent = transactions.filter {
            Instant.ofEpochMilli(it.occurredAt).isAfter(thirtyDaysAgo)
        }

        val income30 = recent.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense30 = recent.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val balance = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive } -
                transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }

        // Rule 1: Negative balance
        if (balance < 0) {
            insights += Insight(
                id = "negative_balance",
                kind = "alert",
                title = "Solde négatif détecté",
                action = "Votre solde est négatif. Réduisez vos dépenses ou ajoutez un revenu.",
                expectedImpact = kotlin.math.abs(balance),
                confidence = 1.0,
                urgency = "critique"
            )
        }

        // Rule 2: Expenses exceed income over 30 days
        if (income30 > 0 && expense30 > income30) {
            insights += Insight(
                id = "expenses_exceed_income",
                kind = "warning",
                title = "Dépenses supérieures aux revenus",
                action = "Ce mois-ci, vos dépenses (${expense30.formatFcfa()}) dépassent vos revenus (${income30.formatFcfa()}).",
                expectedImpact = expense30 - income30,
                confidence = 0.95,
                urgency = "élevée"
            )
        }

        // Rule 3: Low savings rate
        if (income30 > 0) {
            val savingsRate = (income30 - expense30) / income30
            if (savingsRate in 0.0..0.10) {
                insights += Insight(
                    id = "low_savings_rate",
                    kind = "tip",
                    title = "Taux d'épargne faible",
                    action = "Votre taux d'épargne est de ${"%.1f".format(savingsRate * 100)}%. Visez au moins 20%.",
                    expectedImpact = income30 * 0.20 - (income30 - expense30).coerceAtLeast(0.0),
                    confidence = 0.9,
                    urgency = "modérée"
                )
            }
        }

        // Rule 4: No income in the last 30 days
        if (income30 == 0.0 && transactions.isNotEmpty()) {
            insights += Insight(
                id = "no_recent_income",
                kind = "alert",
                title = "Aucun revenu récent",
                action = "Aucun revenu enregistré au cours des 30 derniers jours. Vérifiez vos sources de revenus.",
                expectedImpact = 0.0,
                confidence = 0.85,
                urgency = "élevée"
            )
        }

        // Rule 5: Large single expense (> 30% of monthly income)
        if (income30 > 0) {
            val largeExpense = recent
                .filter { it.type == TransactionType.EXPENSE }
                .maxByOrNull { it.amountPositive }
            if (largeExpense != null && largeExpense.amountPositive > income30 * 0.30) {
                insights += Insight(
                    id = "large_single_expense",
                    kind = "info",
                    title = "Dépense importante détectée",
                    action = "Une dépense de ${largeExpense.amountPositive.formatFcfa()} représente plus de 30% de vos revenus mensuels.",
                    expectedImpact = largeExpense.amountPositive,
                    confidence = 0.8,
                    urgency = "faible"
                )
            }
        }

        // Rule 6: Positive — good savings rate
        if (income30 > 0 && expense30 < income30 * 0.70) {
            insights += Insight(
                id = "good_savings",
                kind = "positive",
                title = "Bonne maîtrise des dépenses",
                action = "Vous épargnez ${"%.1f".format(((income30 - expense30) / income30) * 100)}% de vos revenus ce mois. Continuez ainsi !",
                expectedImpact = income30 - expense30,
                confidence = 0.9,
                urgency = "aucune"
            )
        }

        return insights.sortedWith(
            compareByDescending<Insight> {
                when (it.urgency.lowercase()) {
                    "critique" -> 4
                    "élevée" -> 3
                    "modérée" -> 2
                    "faible" -> 1
                    else -> 0
                }
            }.thenByDescending { it.expectedImpact }
        )
    }
}
