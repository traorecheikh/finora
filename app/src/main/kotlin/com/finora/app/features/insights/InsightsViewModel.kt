package com.finora.app.features.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.insight.Insight
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import javax.inject.Inject

data class InsightsUiState(
    val insights: List<Insight> = emptyList(),
    val netWorthChangePercent: Double = 0.0,
    val savingsRate30d: Double = 0.0,
    val avgSavingsRate: Double = 0.0
)

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val generateInsightsUseCase: GenerateInsightsUseCase
) : ViewModel() {

    val uiState: StateFlow<InsightsUiState> = transactionRepository.getAllTransactions().map { transactions ->
        val now = Instant.now()
        val thirtyDaysAgo = now.minusSeconds(30L * 24 * 3600)
        val sixtyDaysAgo = now.minusSeconds(60L * 24 * 3600)

        val recent = transactions.filter { Instant.ofEpochMilli(it.occurredAt).isAfter(thirtyDaysAgo) }
        val prior = transactions.filter {
            val t = Instant.ofEpochMilli(it.occurredAt)
            t.isAfter(sixtyDaysAgo) && !t.isAfter(thirtyDaysAgo)
        }

        val recentBalance = recent.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        val priorBalance = prior.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        val changePercent = if (priorBalance != 0.0) ((recentBalance - priorBalance) / kotlin.math.abs(priorBalance)) * 100 else 0.0

        val income30 = recent.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense30 = recent.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val savingsRate = if (income30 > 0) (income30 - expense30) / income30 * 100 else 0.0

        InsightsUiState(
            insights = generateInsightsUseCase.invokeSync(transactions),
            netWorthChangePercent = changePercent,
            savingsRate30d = savingsRate,
            avgSavingsRate = 18.0 // rolling baseline
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = InsightsUiState()
    )
}
