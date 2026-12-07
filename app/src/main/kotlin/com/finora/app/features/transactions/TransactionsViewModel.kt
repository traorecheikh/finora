package com.finora.app.features.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionTemplate
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.TransactionTemplateRepository
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.CategorySuggestion
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.transaction.DetectDuplicatesUseCase
import com.finora.app.domain.usecase.transaction.DuplicateMatch
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import com.finora.app.core.util.toMoneyAmountOrNull
import kotlinx.coroutines.flow.map
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

sealed class TransactionEvent {
    data class DuplicateDetected(
        val pending: Transaction,
        val match: DuplicateMatch,
        val waveSuggestionId: Long? = null,
        val fee: Long? = null
    ) : TransactionEvent()
    data class BalanceRiskDetected(
        val pending: Transaction,
        val projectedBalance: Long,
        val waveSuggestionId: Long? = null,
        val fee: Long? = null
    ) : TransactionEvent()
    data class Message(val text: String) : TransactionEvent()
}

/** Prefill for the "Modifier" form of a Wave suggestion. Book [totalAmount]. */
data class WaveDraftPrefill(
    val suggestionId: Long,
    /** amount + fee for expenses (amount - fee for income): what really moved. */
    val totalAmount: Long,
    val baseAmount: Long,
    val fee: Long
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel @Inject constructor(
    private val repository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val templateRepository: TransactionTemplateRepository,
    private val waveSuggestionRepository: WaveSuggestionRepository,
    private val waveBookingService: com.finora.app.features.wave.WaveBookingService,
    private val merchantCategoryLearningRepository: MerchantCategoryLearningRepository,
    private val preferenceManager: PreferenceManager,
    private val detectDuplicatesUseCase: DetectDuplicatesUseCase,
    private val sanitizeMerchantUseCase: SanitizeMerchantUseCase,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val suggestCategoryForMerchantUseCase: SuggestCategoryForMerchantUseCase
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategoryId = MutableStateFlow<Long?>(null)
    val selectedCategoryId: StateFlow<Long?> = _selectedCategoryId.asStateFlow()

    private val _dateRange = MutableStateFlow<Pair<Long, Long>?>(null)
    val dateRange: StateFlow<Pair<Long, Long>?> = _dateRange.asStateFlow()

    private data class TransactionFilter(
        val query: String,
        val selectedCategoryId: Long?,
        val range: Pair<Long, Long>?
    )

    private val filters: StateFlow<TransactionFilter> = combine(
        _searchQuery,
        _selectedCategoryId,
        _dateRange
    ) { query, selectedCategoryId, range ->
        TransactionFilter(
            query = query,
            selectedCategoryId = selectedCategoryId,
            range = range
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TransactionFilter("", null, null))

    private val _pagingError = MutableStateFlow<String?>(null)
    /** Non-null when the list failed to load; show it with a "Réessayer" button. */
    val pagingError: StateFlow<String?> = _pagingError.asStateFlow()

    val transactions: kotlinx.coroutines.flow.Flow<PagingData<Transaction>> = filters
        .flatMapLatest { filter ->
            repository.getPagedTransactions(
                query = filter.query,
                selectedCategoryId = filter.selectedCategoryId,
                range = filter.range
            )
        }
        .catch { error ->
            _pagingError.value = PAGING_ERROR_MESSAGE
            android.util.Log.w("TransactionsViewModel", "paging failed", error)
            emit(PagingData.empty())
        }
        .cachedIn(viewModelScope)

    /**
     * Call from the UI with `lazyItems.loadState` (e.g. in a LaunchedEffect) so load
     * errors raised inside the PagingSource surface in [pagingError].
     */
    fun onPagingLoadStateChanged(loadState: androidx.paging.CombinedLoadStates) {
        val failed = listOf(loadState.refresh, loadState.append, loadState.prepend)
            .any { it is androidx.paging.LoadState.Error }
        _pagingError.value = if (failed) PAGING_ERROR_MESSAGE else null
    }

    fun clearPagingError() {
        _pagingError.value = null
    }

    val categories: StateFlow<Map<Long, Category>> = categoryRepository.getAllCategories()
        .map { list -> list.associateBy { it.id } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    val templates: StateFlow<List<TransactionTemplate>> = templateRepository.getAllTemplates()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val coPilotRiskOverrides: StateFlow<Set<String>> = preferenceManager.coPilotRiskOverrideMerchants
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    private val _event = MutableSharedFlow<TransactionEvent>()
    val event: SharedFlow<TransactionEvent> = _event

    private val _categorySuggestion = MutableStateFlow<CategorySuggestion?>(null)
    val categorySuggestion: StateFlow<CategorySuggestion?> = _categorySuggestion.asStateFlow()
    private var merchantSuggestionJob: Job? = null

    private val autoCatConfidenceThreshold: StateFlow<Float> = preferenceManager.autoCatConfidenceThreshold
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.6f)

    private val _waveSuggestionDraft = MutableStateFlow<WaveSuggestion?>(null)
    /**
     * Draft for the "Modifier" form. NOTE: [WaveSuggestion.amount] here already includes
     * the fee (same rule as "Ajouter"); [WaveSuggestion.fee] is kept for metadata only.
     * Do not add the fee again. Prefer [waveDraftPrefill].
     */
    val waveSuggestionDraft: StateFlow<WaveSuggestion?> = _waveSuggestionDraft.asStateFlow()

    private val _waveDraftPrefill = MutableStateFlow<WaveDraftPrefill?>(null)
    val waveDraftPrefill: StateFlow<WaveDraftPrefill?> = _waveDraftPrefill.asStateFlow()

    fun loadWaveSuggestion(id: Long) {
        viewModelScope.launch {
            val suggestion = waveSuggestionRepository.getById(id)
            if (suggestion == null || suggestion.status != WaveSuggestionRepository.STATUS_PENDING) {
                waveBookingService.cancelNotification(id)
                _event.emit(TransactionEvent.Message("Suggestion déjà traitée"))
                return@launch
            }
            val fee = com.finora.app.features.wave.WaveAmounts.resolveFee(suggestion)
            val total = com.finora.app.features.wave.WaveAmounts.bookedAmount(suggestion.type, suggestion.amount, fee)
            _waveDraftPrefill.value = WaveDraftPrefill(
                suggestionId = suggestion.id,
                totalAmount = total,
                baseAmount = suggestion.amount,
                fee = fee
            )
            _waveSuggestionDraft.value = suggestion.copy(amount = total, fee = fee)
            _categorySuggestion.value = suggestCategoryForMerchantUseCase(suggestion.counterparty, autoCatConfidenceThreshold.value)
        }
    }

    fun clearWaveSuggestionDraft() {
        _waveSuggestionDraft.value = null
        _waveDraftPrefill.value = null
    }

    fun setSearchQuery(q: String) { _searchQuery.value = q }

    fun selectCategory(id: Long?) { _selectedCategoryId.value = id }

    fun setDateRange(range: Pair<Long, Long>?) { _dateRange.value = range }

    suspend fun getTransactionById(id: Long): Transaction? = repository.getTransactionById(id)

    fun addTransaction(
        amount: Long,
        type: TransactionType,
        categoryId: Long? = null,
        merchant: String? = null,
        note: String? = null,
        occurredAt: Long = System.currentTimeMillis(),
        waveSuggestionId: Long? = null,
        fee: Long? = null
    ) {
        viewModelScope.launch {
            var resolvedCategoryId = categoryId
            
            // If no category provided manually, try to use the suggestion if it exists
            if (resolvedCategoryId == null) {
                val currentSuggestion = _categorySuggestion.value
                if (currentSuggestion != null && currentSuggestion.action == SuggestionAction.AUTO_PREFILL) {
                    resolvedCategoryId = currentSuggestion.categoryId
                }
            }
            
            // Fallback to default if still null
            if (resolvedCategoryId == null) {
                resolvedCategoryId = resolveDefaultCategoryIdUseCase()
            }

            val normalizedMerchant = sanitizeMerchantUseCase(merchant)
            val newTransaction = Transaction(
                occurredAt = occurredAt,
                amountPositive = amount,
                type = type,
                categoryId = resolvedCategoryId,
                merchant = normalizedMerchant.displayName,
                normalizedMerchant = normalizedMerchant.normalizedKey,
                note = note?.ifBlank { null },
                source = if (waveSuggestionId != null) "wave" else "manual",
                metadata = fee?.takeIf { it > 0 }?.let { mapOf("fee_amount" to it.toString()) }
            )
            val duplicateWindowMs = System.currentTimeMillis() - 72 * 3600 * 1000L
            val recentTxs = repository.getTransactionsSince(duplicateWindowMs)
            val duplicate = detectDuplicatesUseCase(newTransaction, recentTxs)
            if (duplicate != null) {
                _event.emit(
                    TransactionEvent.DuplicateDetected(
                        pending = newTransaction,
                        match = duplicate,
                        waveSuggestionId = waveSuggestionId,
                        fee = fee
                    )
                )
                return@launch
            }

            val currentBalance = repository.getCurrentBalance()
            val projectedBalance = currentBalance + if (newTransaction.type == TransactionType.INCOME) {
                newTransaction.amountPositive
            } else {
                -newTransaction.amountPositive
            }
            val merchantKey = newTransaction.normalizedMerchant?.trim()?.lowercase()
            val merchantWhitelisted = merchantKey != null && merchantKey in coPilotRiskOverrides.value
            if (
                newTransaction.type == TransactionType.EXPENSE &&
                projectedBalance < 0L &&
                !merchantWhitelisted
            ) {
                _event.emit(
                    TransactionEvent.BalanceRiskDetected(
                        pending = newTransaction,
                        projectedBalance = projectedBalance,
                        waveSuggestionId = waveSuggestionId,
                        fee = fee
                    )
                )
                return@launch
            }

            if (!persistNewTransaction(newTransaction, waveSuggestionId)) return@launch
            maybeLearnCategory(
                transaction = newTransaction,
                allowLearning = categoryId != null
            )
        }
    }

    /**
     * Inserts the transaction. For a Wave suggestion the insert is tied to an atomic
     * "pending -> accepted" transition, so a suggestion already booked from the
     * notification (or by a double tap) is never booked twice.
     */
    private suspend fun persistNewTransaction(transaction: Transaction, waveSuggestionId: Long?): Boolean {
        if (waveSuggestionId == null) {
            repository.insertTransaction(transaction)
            return true
        }
        return when (waveBookingService.acceptEdited(waveSuggestionId, transaction)) {
            is com.finora.app.features.wave.WaveHandleResult.Done -> {
                clearWaveSuggestionDraft()
                true
            }
            com.finora.app.features.wave.WaveHandleResult.AlreadyHandled -> {
                clearWaveSuggestionDraft()
                _event.emit(TransactionEvent.Message("Suggestion déjà traitée"))
                false
            }
        }
    }

    fun forceSaveTransaction(transaction: Transaction, waveSuggestionId: Long? = null) {
        viewModelScope.launch {
            if (!persistNewTransaction(transaction, waveSuggestionId)) return@launch
            maybeLearnCategory(transaction = transaction, allowLearning = true)
        }
    }

    fun forceSaveAfterRisk(transaction: Transaction, waveSuggestionId: Long? = null) {
        viewModelScope.launch {
            if (!persistNewTransaction(transaction, waveSuggestionId)) return@launch
            transaction.normalizedMerchant?.let { merchant ->
                preferenceManager.addCoPilotRiskOverrideMerchant(merchant)
            }
            maybeLearnCategory(transaction = transaction, allowLearning = true)
            _event.emit(
                TransactionEvent.Message(
                    "Compris. Je réduirai les alertes pour ce type de dépense."
                )
            )
        }
    }

    fun updateTransaction(transaction: Transaction) {
        viewModelScope.launch {
            val previous = repository.getTransactionById(transaction.id)
            val normalizedMerchant = sanitizeMerchantUseCase(transaction.merchant)
            val updated = transaction.copy(
                merchant = normalizedMerchant.displayName,
                normalizedMerchant = normalizedMerchant.normalizedKey
            )
            // A recurring rule has at most one occurrence per timestamp (unique index).
            val ruleId = updated.recurringRuleId
            if (ruleId != null && repository.existsRecurringOccurrence(ruleId, updated.occurredAt, updated.id)) {
                _event.emit(TransactionEvent.Message(RECURRING_DATE_CONFLICT_MESSAGE))
                return@launch
            }
            try {
                repository.updateTransaction(updated)
            } catch (e: android.database.sqlite.SQLiteConstraintException) {
                _event.emit(TransactionEvent.Message(RECURRING_DATE_CONFLICT_MESSAGE))
                return@launch
            }

            val merchantKey = updated.normalizedMerchant?.trim()?.lowercase().orEmpty()
            if (merchantKey.isNotBlank()) {
                val defaultCategoryId = resolveDefaultCategoryIdUseCase()
                val categorySignalChanged = previous == null ||
                    previous.categoryId != updated.categoryId ||
                    previous.normalizedMerchant != updated.normalizedMerchant
                if (updated.categoryId != defaultCategoryId && categorySignalChanged) {
                    merchantCategoryLearningRepository.recordSelection(
                        normalizedMerchant = merchantKey,
                        categoryId = updated.categoryId
                    )
                }
            }
        }
    }

    private val _lastDeleted = MutableStateFlow<Transaction?>(null)
    /** Last deleted transaction, restorable with [undoDelete]. */
    val lastDeleted: StateFlow<Transaction?> = _lastDeleted.asStateFlow()

    private val _deletedEvents = MutableSharedFlow<Transaction>(extraBufferCapacity = 4)
    /** Emits each deleted transaction: show "Transaction supprimée" + "Annuler" -> [undoDelete]. */
    val deletedEvents: SharedFlow<Transaction> = _deletedEvents

    /** Deletes and emits on [deletedEvents]; [undoDelete] restores it with the same id. */
    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.deleteTransaction(transaction)
            _lastDeleted.value = transaction
            _deletedEvents.emit(transaction)
        }
    }

    fun undoDelete(transaction: Transaction? = _lastDeleted.value) {
        val toRestore = transaction ?: return
        _lastDeleted.value = null
        viewModelScope.launch {
            repository.insertTransaction(toRestore) // same id, same recurring slot
        }
    }

    fun clearUndo() {
        _lastDeleted.value = null
    }

    fun saveTemplate(
        name: String,
        amount: Long,
        type: TransactionType,
        categoryId: Long?,
        merchant: String?,
        note: String?
    ) {
        if (name.isBlank() || amount <= 0L) return
        viewModelScope.launch {
            val normalizedMerchant = sanitizeMerchantUseCase(merchant)
            templateRepository.insertTemplate(
                TransactionTemplate(
                    name = name.trim(),
                    amountPositive = amount,
                    type = type,
                    categoryId = categoryId,
                    merchant = normalizedMerchant.displayName,
                    note = note?.ifBlank { null },
                    updatedAt = System.currentTimeMillis()
                )
            )
            _event.emit(TransactionEvent.Message("Modèle \"$name\" enregistré"))
        }
    }

    fun applyTemplate(template: TransactionTemplate) {
        addTransaction(
            amount = template.amountPositive,
            type = template.type,
            categoryId = template.categoryId,
            merchant = template.merchant,
            note = template.note
        )
        viewModelScope.launch {
            templateRepository.bumpTemplateUsage(template.id)
        }
    }

    fun addBulkTransactionsFromRaw(raw: String) {
        viewModelScope.launch {
            val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) {
                _event.emit(TransactionEvent.Message("Aucune ligne valide"))
                return@launch
            }
            val parsedRows = lines.map { parseBulkLine(it) }
            val earliest = parsedRows.mapNotNull { it?.occurredAt }.minOrNull() ?: System.currentTimeMillis()
            // Duplicate detection only needs rows near the imported dates, not the whole table.
            val knownTransactions = repository.getTransactionsSince(earliest - 72 * 3600 * 1000L).toMutableList()
            var inserted = 0
            var skipped = 0
            parsedRows.forEach { parsed ->
                if (parsed == null) {
                    skipped++
                    return@forEach
                }
                val normalizedMerchant = sanitizeMerchantUseCase(parsed.merchant)
                val learnedCategoryId = parsed.categoryId
                    ?: suggestCategoryForMerchantUseCase(parsed.merchant.orEmpty(), autoCatConfidenceThreshold.value)
                        ?.takeIf { it.action == SuggestionAction.AUTO_PREFILL }
                        ?.categoryId
                val defaultCategoryId = resolveDefaultCategoryIdUseCase()
                val resolvedCategoryId = learnedCategoryId ?: defaultCategoryId
                val transaction = Transaction(
                    occurredAt = parsed.occurredAt,
                    amountPositive = parsed.amount,
                    type = parsed.type,
                    categoryId = resolvedCategoryId,
                    merchant = normalizedMerchant.displayName,
                    normalizedMerchant = normalizedMerchant.normalizedKey,
                    note = parsed.note
                )
                val duplicate = detectDuplicatesUseCase(transaction, knownTransactions)
                if (duplicate != null) {
                    skipped++
                    return@forEach
                }
                repository.insertTransaction(transaction)
                maybeLearnCategory(
                    transaction = transaction,
                    allowLearning = parsed.categoryId != null
                )
                knownTransactions += transaction
                inserted++
            }
            _event.emit(
                TransactionEvent.Message(
                    if (skipped > 0) "Import groupé: $inserted ajoutées, $skipped doublons ou erreurs ignorés"
                    else "Import groupé: $inserted ajoutées avec succès"
                )
            )
        }
    }

    fun onMerchantDraftChanged(rawMerchant: String) {
        merchantSuggestionJob?.cancel()
        merchantSuggestionJob = viewModelScope.launch {
            delay(300L)
            _categorySuggestion.value = suggestCategoryForMerchantUseCase(rawMerchant, autoCatConfidenceThreshold.value)
        }
    }

    fun clearCategorySuggestion() {
        _categorySuggestion.value = null
    }

    companion object {
        const val RECURRING_DATE_CONFLICT_MESSAGE = "Une occurrence existe déjà à cette date"
        const val PAGING_ERROR_MESSAGE = "Chargement impossible. Réessayez."
    }

    private data class BulkRow(
        val amount: Long,
        val type: TransactionType,
        val merchant: String?,
        val note: String?,
        val occurredAt: Long,
        val categoryId: Long? = null
    )

    private fun parseBulkLine(line: String): BulkRow? {
        // Format: amount;type;merchant;note;yyyy-MM-dd
        val parts = line.split(";", limit = 5).map { it.trim() }
        val amount = parts.getOrNull(0)?.toMoneyAmountOrNull() ?: return null
        val typeRaw = parts.getOrNull(1).orEmpty().lowercase()
        val type = when {
            typeRaw.startsWith("in") || typeRaw == "revenu" || typeRaw == "revenus" || typeRaw == "entrée" || typeRaw == "entree" -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }
        val merchant = parts.getOrNull(2)?.ifBlank { null }
        val note = parts.getOrNull(3)?.ifBlank { null }
        val occurredAt = parts.getOrNull(4)?.takeIf { it.isNotBlank() }?.let { rawDate ->
            runCatching {
                LocalDate.parse(rawDate).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.getOrNull()
        } ?: System.currentTimeMillis()
        return BulkRow(
            amount = amount,
            type = type,
            merchant = merchant,
            note = note,
            occurredAt = occurredAt
        )
    }

    private suspend fun maybeLearnCategory(
        transaction: Transaction,
        allowLearning: Boolean
    ) {
        if (!allowLearning) return
        val merchant = transaction.normalizedMerchant?.trim()?.lowercase().orEmpty()
        if (merchant.isBlank()) return
        val defaultCategoryId = resolveDefaultCategoryIdUseCase()
        if (transaction.categoryId == defaultCategoryId) return
        merchantCategoryLearningRepository.recordSelection(
            normalizedMerchant = merchant,
            categoryId = transaction.categoryId
        )
    }
}
