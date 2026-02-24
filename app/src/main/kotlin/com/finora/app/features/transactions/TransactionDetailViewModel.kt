package com.finora.app.features.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TransactionDetailUiState(
    val transaction: Transaction? = null,
    val category: Category? = null,
    val isLoading: Boolean = true
)

@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    private val repository: TransactionRepository,
    private val categoryRepository: CategoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionDetailUiState())
    val uiState: StateFlow<TransactionDetailUiState> = _uiState.asStateFlow()

    fun loadTransaction(id: Long) {
        viewModelScope.launch {
            repository.getAllTransactions()
                .map { list -> list.find { it.id == id } }
                .collect { tx ->
                    if (tx != null) {
                        val categories = categoryRepository.getAllCategories().first()
                        val category = categories.find { it.id == tx.categoryId }
                        _uiState.value = TransactionDetailUiState(tx, category, false)
                    } else {
                        _uiState.value = TransactionDetailUiState(isLoading = false)
                    }
                }
        }
    }

    fun deleteTransaction() {
        val tx = _uiState.value.transaction ?: return
        viewModelScope.launch {
            repository.deleteTransaction(tx)
        }
    }
}
