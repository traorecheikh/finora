package com.finora.app.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HomeUiState(
    val balance: Double = 0.0,
    val savingsRate: Double = 0.0,
    val runwayDays: Int = 0,
    val netWorthTrend: List<Double> = emptyList()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = transactionRepository.getAllTransactions()
        .map { transactions ->
            // Simple calculation for now
            val income = transactions.filter { it.type.name == "INCOME" }.sumOf { it.amountPositive }
            val expense = transactions.filter { it.type.name == "EXPENSE" }.sumOf { it.amountPositive }
            HomeUiState(
                balance = income - expense,
                savingsRate = if (income > 0) (income - expense) / income else 0.0,
                runwayDays = 90 // Placeholder
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = HomeUiState()
        )
}
