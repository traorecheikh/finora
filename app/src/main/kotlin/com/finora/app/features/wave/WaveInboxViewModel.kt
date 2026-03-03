package com.finora.app.features.wave

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WaveInboxViewModel @Inject constructor(
    private val waveSuggestionRepository: WaveSuggestionRepository,
    private val transactionRepository: TransactionRepository,
    private val suggestCategoryForMerchantUseCase: SuggestCategoryForMerchantUseCase,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val sanitizeMerchantUseCase: SanitizeMerchantUseCase,
    private val merchantCategoryLearningRepository: MerchantCategoryLearningRepository,
    private val preferenceManager: com.finora.app.data.local.datastore.PreferenceManager
) : ViewModel() {

    val pendingSuggestions: StateFlow<List<WaveSuggestion>> = waveSuggestionRepository.getPending()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun accept(suggestionId: Long) {
        viewModelScope.launch {
            val suggestion = waveSuggestionRepository.getById(suggestionId) ?: return@launch
            
            val threshold = preferenceManager.autoCatConfidenceThreshold.first()
            val categorySuggestion = suggestCategoryForMerchantUseCase(suggestion.counterparty, threshold)
            val categoryId = if (categorySuggestion != null && categorySuggestion.action == SuggestionAction.AUTO_PREFILL) {
                categorySuggestion.categoryId
            } else {
                resolveDefaultCategoryIdUseCase()
            }
            
            val normalized = sanitizeMerchantUseCase(suggestion.counterparty)
            val fee = suggestion.fee ?: WaveParser.extractFee(suggestion.rawText) ?: 0L
            val totalAmount = suggestion.amount + fee

            // Record user intent for ML category learning (same weight as a manual edit)
            val normalizedKey = normalized.normalizedKey
            val learnCategoryId = categoryId
            if (!normalizedKey.isNullOrBlank() && learnCategoryId != null) {
                repeat(3) {
                    merchantCategoryLearningRepository.recordSelection(
                        normalizedMerchant = normalizedKey,
                        categoryId = learnCategoryId,
                        usedAt = suggestion.detectedAt
                    )
                }
            }

            transactionRepository.insertTransaction(
                Transaction(
                    occurredAt = suggestion.detectedAt,
                    amountPositive = totalAmount,
                    type = suggestion.type,
                    categoryId = categoryId,
                    merchant = normalized.displayName,
                    normalizedMerchant = normalized.normalizedKey,
                    note = buildNote(suggestion, fee),
                    source = "wave",
                    metadata = if (fee > 0) mapOf("fee_amount" to fee.toString()) else null
                )
            )
            waveSuggestionRepository.accept(suggestionId)
        }
    }

    fun ignore(suggestionId: Long) {
        viewModelScope.launch {
            waveSuggestionRepository.ignore(suggestionId)
        }
    }

    fun ignoreAll() {
        viewModelScope.launch {
            waveSuggestionRepository.ignoreAllPending()
        }
    }

    fun acceptAll() {
        viewModelScope.launch {
            pendingSuggestions.value.forEach { suggestion ->
                accept(suggestion.id)
            }
        }
    }

    fun simulateWaveSuggestion() {
        viewModelScope.launch {
            waveSuggestionRepository.insert(
                WaveSuggestion(
                    amount = 5000,
                    type = com.finora.app.domain.model.TransactionType.EXPENSE,
                    counterparty = "Burger King Almadies",
                    fee = 100,
                    rawText = "Paiement de 5000F à Burger King Almadies réussi. Nouveau solde: 15400F.",
                    detectedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun buildNote(suggestion: WaveSuggestion, fee: Long): String {
        return buildString {
            append("Wave: ${suggestion.counterparty}")
            if (fee > 0) append(" (frais: ${fee}F)")
        }
    }
}
