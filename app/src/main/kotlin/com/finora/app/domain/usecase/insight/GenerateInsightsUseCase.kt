package com.finora.app.domain.usecase.insight

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.TransactionRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
            // Logic to generate insights
            emptyList()
        }
    }
}
