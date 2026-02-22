package com.finora.app.features.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.transaction.DetectDuplicatesUseCase
import kotlinx.coroutines.flow.map
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class TransactionEvent {
    data class DuplicateDetected(val pending: Transaction, val existing: Transaction) : TransactionEvent()
    data class Message(val text: String) : TransactionEvent()
}

@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val repository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val detectDuplicatesUseCase: DetectDuplicatesUseCase
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val transactions: StateFlow<List<Transaction>> = combine(
        repository.getAllTransactions(),
        _searchQuery
    ) { all, query ->
        if (query.isBlank()) all
        else all.filter { t ->
            (t.merchant?.contains(query, ignoreCase = true) == true) ||
            (t.note?.contains(query, ignoreCase = true) == true) ||
            t.amountPositive.toString().contains(query)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val categories: StateFlow<Map<Long, Category>> = categoryRepository.getAllCategories()
        .map { list -> list.associateBy { it.id } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    private val _event = MutableSharedFlow<TransactionEvent>()
    val event: SharedFlow<TransactionEvent> = _event

    fun setSearchQuery(q: String) { _searchQuery.value = q }

    fun addTransaction(
        amount: Double,
        type: TransactionType,
        categoryId: Long = 1L,
        merchant: String? = null,
        note: String? = null,
        occurredAt: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            val newTransaction = Transaction(
                occurredAt = occurredAt,
                amountPositive = amount,
                type = type,
                categoryId = categoryId,
                merchant = merchant?.ifBlank { null },
                note = note?.ifBlank { null }
            )
            val duplicates = transactions.value.filter { existing ->
                detectDuplicatesUseCase.invoke(newTransaction, listOf(existing))
            }
            if (duplicates.isNotEmpty()) {
                _event.emit(TransactionEvent.DuplicateDetected(pending = newTransaction, existing = duplicates.first()))
                return@launch
            }
            repository.insertTransaction(newTransaction)
        }
    }

    fun forceSaveTransaction(transaction: Transaction) {
        viewModelScope.launch { repository.insertTransaction(transaction) }
    }

    fun updateTransaction(transaction: Transaction) {
        viewModelScope.launch { repository.updateTransaction(transaction) }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.deleteTransaction(transaction)
        }
    }
}
