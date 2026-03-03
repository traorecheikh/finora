package com.finora.app.features.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.*
import javax.inject.Inject

data class AnalyticsUiState(
    val dayOfWeekSpending: List<DaySpending> = emptyList(),
    val topMerchants: List<MerchantSpending> = emptyList(),
    val totalPeriodSpending: Long = 0L
)

data class DaySpending(
    val dayName: String,
    val amount: Long,
    val ratio: Float
)

data class MerchantSpending(
    val merchantName: String,
    val amount: Long,
    val transactionCount: Int
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    val uiState: StateFlow<AnalyticsUiState> = transactionRepository.getAllTransactions()
        .map { transactions ->
            val now = System.currentTimeMillis()
            val thirtyDaysAgo = now - (30L * 24 * 3600 * 1000)
            val recentExpenses = transactions.filter { 
                it.type == TransactionType.EXPENSE && it.occurredAt >= thirtyDaysAgo 
            }
            
            val total = recentExpenses.sumOf { it.amountPositive }
            val zoneId = ZoneId.systemDefault()
            
            // Group by Day of Week
            val dayGroups = recentExpenses.groupBy { 
                Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).dayOfWeek 
            }
            
            val dayOfWeekSpending = java.time.DayOfWeek.entries.map { day ->
                val amount = dayGroups[day]?.sumOf { it.amountPositive } ?: 0L
                DaySpending(
                    dayName = day.getDisplayName(TextStyle.SHORT, Locale.FRENCH).replaceFirstChar { it.uppercase() },
                    amount = amount,
                    ratio = if (total > 0) amount.toFloat() / total.toFloat() else 0f
                )
            }
            
            // Group by Merchant
            val topMerchants = recentExpenses
                .filter { it.merchant != null }
                .groupBy { it.merchant!! }
                .map { (name, txs) ->
                    MerchantSpending(name, txs.sumOf { it.amountPositive }, txs.size)
                }
                .sortedByDescending { it.amount }
                .take(10)

            FinanceDebugLogger.logCalc(
                "analytics.compute",
                linkedMapOf(
                    "txCount" to transactions.size,
                    "recentExpenseCount" to recentExpenses.size,
                    "totalPeriodSpending" to total,
                    "topMerchantCount" to topMerchants.size,
                    "topMerchant1" to topMerchants.getOrNull(0)?.merchantName,
                    "topMerchant1Amount" to (topMerchants.getOrNull(0)?.amount ?: 0L),
                    "topMerchant2" to topMerchants.getOrNull(1)?.merchantName,
                    "topMerchant2Amount" to (topMerchants.getOrNull(1)?.amount ?: 0L),
                    "topMerchant3" to topMerchants.getOrNull(2)?.merchantName,
                    "topMerchant3Amount" to (topMerchants.getOrNull(2)?.amount ?: 0L),
                    "mondaySpend" to (dayOfWeekSpending.getOrNull(0)?.amount ?: 0L),
                    "fridaySpend" to (dayOfWeekSpending.getOrNull(4)?.amount ?: 0L),
                    "sundaySpend" to (dayOfWeekSpending.getOrNull(6)?.amount ?: 0L)
                )
            )
                
            AnalyticsUiState(
                dayOfWeekSpending = dayOfWeekSpending,
                topMerchants = topMerchants,
                totalPeriodSpending = total
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AnalyticsUiState()
        )
}
