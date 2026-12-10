package com.finora.app.features.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class TransactionDetailUiState(
    val transaction: Transaction? = null,
    val category: Category? = null,
    val isLoading: Boolean = true
)

@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    private val repository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val recurringRuleRepository: RecurringRuleRepository
) : ViewModel() {

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    private val _uiState = MutableStateFlow(TransactionDetailUiState())
    val uiState: StateFlow<TransactionDetailUiState> = _uiState.asStateFlow()

    private var loadJob: kotlinx.coroutines.Job? = null

    fun loadTransaction(id: Long) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            // Observe this row only, not the whole table.
            repository.observeTransactionById(id)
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

    private val _lastDeleted = MutableStateFlow<Transaction?>(null)
    /** Deleted transaction kept for [undoDelete]. */
    val lastDeleted: StateFlow<Transaction?> = _lastDeleted.asStateFlow()

    /** Deletes; the row is kept in [lastDeleted] so [undoDelete] can restore it (same id). */
    fun deleteTransaction() {
        val tx = _uiState.value.transaction ?: return
        viewModelScope.launch {
            repository.deleteTransaction(tx)
            _lastDeleted.value = tx
        }
    }

    fun undoDelete(transaction: Transaction? = _lastDeleted.value) {
        val toRestore = transaction ?: return
        _lastDeleted.value = null
        viewModelScope.launch { repository.insertTransaction(toRestore) }
    }

    /** Copies the operation; [onDone] runs only once the copy is written. */
    fun duplicateTransaction(onDone: (String) -> Unit = {}) {
        val tx = _uiState.value.transaction ?: return
        viewModelScope.launch {
            // A copy is a plain manual entry: not an occurrence of a rule, not a debt payment.
            runCatching { repository.insertTransaction(
                tx.copy(
                    id = 0,
                    occurredAt = System.currentTimeMillis(),
                    source = "manual",
                    recurringRuleId = null,
                    metadata = tx.metadata?.minus(TransactionRepository.METADATA_DEBT_ID)?.takeIf { it.isNotEmpty() }
                )
            ) }
                .onSuccess { onDone("Opération dupliquée") }
                .onFailure { _events.send("La copie n'a pas pu être enregistrée. Réessayez.") }
        }
    }

    /** Set once the rule exists: a second tap must not create a twin rule. */
    private var repeated = false

    fun convertToRecurring() {
        val tx = _uiState.value.transaction ?: return
        if (repeated) {
            viewModelScope.launch { _events.send("Cette opération est déjà répétée chaque mois") }
            return
        }
        repeated = true
        viewModelScope.launch {
            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val first = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
            // Step from the original date so a 31st stays on the 31st (clamped per month).
            var months = 0L
            var next = first
            while (!next.isAfter(today)) {
                months++
                next = first.plusMonths(months)
            }
            recurringRuleRepository.insertRecurringRule(
                RecurringRule(
                    label = tx.merchant?.ifBlank { null } ?: _uiState.value.category?.name ?: "Récurrent",
                    type = tx.type,
                    amountPositive = tx.amountPositive,
                    cadence = Cadence.MONTHLY,
                    nextDate = next.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                    categoryId = tx.categoryId,
                    isActive = true,
                    anchorDay = first.dayOfMonth
                )
            )
            // Say exactly when it will come back.
            _events.send("Paiement récurrent créé · le ${first.dayOfMonth} de chaque mois")
        }
    }
}
