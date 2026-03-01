package com.finora.app.features.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.delay
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import kotlinx.coroutines.flow.map
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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

@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val repository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val templateRepository: TransactionTemplateRepository,
    private val waveSuggestionRepository: WaveSuggestionRepository,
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

    val transactions: StateFlow<List<Transaction>> = combine(
        repository.getAllTransactions(),
        _searchQuery,
        _selectedCategoryId,
        _dateRange,
        categoryRepository.getAllCategories()
    ) { all, query, selectedCatId, range, allCategories ->
        var filtered = all
        
        if (query.isNotBlank()) {
            val categoriesMap = allCategories.associateBy { it.id }
            filtered = filtered.filter { t ->
                val categoryName = categoriesMap[t.categoryId]?.name.orEmpty()
                (t.merchant?.contains(query, ignoreCase = true) == true) ||
                (t.note?.contains(query, ignoreCase = true) == true) ||
                (categoryName.contains(query, ignoreCase = true)) ||
                (t.amountPositive.formatFcfa().contains(query, ignoreCase = true)) ||
                (query.replace(Regex("[^0-9]"), "").let { n -> n.isNotEmpty() && t.amountPositive.toString().contains(n) })
            }
        }

        if (selectedCatId != null) {
            filtered = filtered.filter { it.categoryId == selectedCatId }
        }

        if (range != null) {
            filtered = filtered.filter { it.occurredAt in range.first..range.second }
        }

        filtered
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

    private val _hasLoadedTransactions = MutableStateFlow(false)
    val hasLoadedTransactions: StateFlow<Boolean> = _hasLoadedTransactions.asStateFlow()

    private val _categorySuggestion = MutableStateFlow<CategorySuggestion?>(null)
    val categorySuggestion: StateFlow<CategorySuggestion?> = _categorySuggestion.asStateFlow()
    private var merchantSuggestionJob: Job? = null

    private val autoCatConfidenceThreshold: StateFlow<Float> = preferenceManager.autoCatConfidenceThreshold
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.6f)

    private val _waveSuggestionDraft = MutableStateFlow<WaveSuggestion?>(null)
    val waveSuggestionDraft: StateFlow<WaveSuggestion?> = _waveSuggestionDraft.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getAllTransactions().first()
            _hasLoadedTransactions.value = true
        }
    }

    fun loadWaveSuggestion(id: Long) {
        viewModelScope.launch {
            val suggestion = waveSuggestionRepository.getById(id)
            if (suggestion != null) {
                val fee = suggestion.fee ?: com.finora.app.features.wave.WaveParser.extractFee(suggestion.rawText) ?: 0L
                _waveSuggestionDraft.value = suggestion.copy(amount = suggestion.amount, fee = fee)
                _categorySuggestion.value = suggestCategoryForMerchantUseCase(suggestion.counterparty, autoCatConfidenceThreshold.value)
            }
        }
    }

    fun clearWaveSuggestionDraft() {
        _waveSuggestionDraft.value = null
    }

    fun setSearchQuery(q: String) { _searchQuery.value = q }

    fun selectCategory(id: Long?) { _selectedCategoryId.value = id }

    fun setDateRange(range: Pair<Long, Long>?) { _dateRange.value = range }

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

            val allTxsForBalance = repository.getTransactionsSince(0L)
            val currentBalance = allTxsForBalance.sumOf { tx ->
                if (tx.type == TransactionType.INCOME) tx.amountPositive else -tx.amountPositive
            }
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

            repository.insertTransaction(newTransaction)
            if (waveSuggestionId != null) {
                waveSuggestionRepository.accept(waveSuggestionId)
            }
            maybeLearnCategory(
                transaction = newTransaction,
                wasDefaultFallback = categoryId == null
            )
            if (waveSuggestionId != null) {
                val merchantKey = newTransaction.normalizedMerchant?.trim()?.lowercase().orEmpty()
                if (merchantKey.isNotBlank()) {
                    merchantCategoryLearningRepository.recordSelection(
                        normalizedMerchant = merchantKey,
                        categoryId = newTransaction.categoryId
                    )
                }
            }
        }
    }

    fun forceSaveTransaction(transaction: Transaction, waveSuggestionId: Long? = null) {
        viewModelScope.launch {
            repository.insertTransaction(transaction)
            if (waveSuggestionId != null) {
                waveSuggestionRepository.accept(waveSuggestionId)
            }
            maybeLearnCategory(transaction = transaction, wasDefaultFallback = false)
        }
    }

    fun forceSaveAfterRisk(transaction: Transaction, waveSuggestionId: Long? = null) {
        viewModelScope.launch {
            repository.insertTransaction(transaction)
            if (waveSuggestionId != null) {
                waveSuggestionRepository.accept(waveSuggestionId)
            }
            transaction.normalizedMerchant?.let { merchant ->
                preferenceManager.addCoPilotRiskOverrideMerchant(merchant)
            }
            maybeLearnCategory(transaction = transaction, wasDefaultFallback = false)
            _event.emit(
                TransactionEvent.Message(
                    "Compris. Je réduirai les alertes pour ce type de dépense."
                )
            )
        }
    }

    fun updateTransaction(transaction: Transaction) {
        viewModelScope.launch {
            val normalizedMerchant = sanitizeMerchantUseCase(transaction.merchant)
            val updated = transaction.copy(
                merchant = normalizedMerchant.displayName,
                normalizedMerchant = normalizedMerchant.normalizedKey
            )
            repository.updateTransaction(updated)

            val merchantKey = updated.normalizedMerchant?.trim()?.lowercase().orEmpty()
            if (merchantKey.isNotBlank()) {
                val defaultCategoryId = resolveDefaultCategoryIdUseCase()
                if (updated.categoryId != defaultCategoryId) {
                    merchantCategoryLearningRepository.recordSelection(
                        normalizedMerchant = merchantKey,
                        categoryId = updated.categoryId
                    )
                }
            }
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.deleteTransaction(transaction)
        }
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
            val knownTransactions = repository.getAllTransactions().first().toMutableList()
            var inserted = 0
            var skipped = 0
            lines.forEach { line ->
                val parsed = parseBulkLine(line)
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
                    wasDefaultFallback = resolvedCategoryId == defaultCategoryId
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
        wasDefaultFallback: Boolean
    ) {
        if (wasDefaultFallback) return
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
