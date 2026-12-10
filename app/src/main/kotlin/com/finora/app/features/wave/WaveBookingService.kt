package com.finora.app.features.wave

import android.app.NotificationManager
import android.content.Context
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single money rule for Wave suggestions, shared by the notification actions,
 * the inbox and the "Modifier" form:
 *  - EXPENSE: booked amount = amount + fee (real money that left the wallet)
 *  - INCOME : booked amount = amount - fee (real money that arrived), never below 0
 */
object WaveAmounts {
    fun resolveFee(suggestion: WaveSuggestion): Long =
        (suggestion.fee ?: WaveParser.extractFee(suggestion.rawText) ?: 0L).coerceAtLeast(0L)

    fun bookedAmount(type: TransactionType, amount: Long, fee: Long): Long = when (type) {
        TransactionType.EXPENSE -> amount + fee.coerceAtLeast(0L)
        TransactionType.INCOME -> (amount - fee.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun bookedAmount(suggestion: WaveSuggestion): Long =
        bookedAmount(suggestion.type, suggestion.amount, resolveFee(suggestion))

    fun note(suggestion: WaveSuggestion, fee: Long = resolveFee(suggestion)): String = buildString {
        append("Wave · ${suggestion.counterparty}")
        if (fee > 0) append(" (frais : ${com.finora.app.core.ui.formatFcfaFrOf(fee)})")
    }

    fun feeMetadata(fee: Long): Map<String, String>? =
        fee.takeIf { it > 0 }?.let { mapOf(TransactionRepository.METADATA_FEE to it.toString()) }
}

/** Outcome of an accept/ignore attempt. */
sealed interface WaveHandleResult {
    /** Booked; [transactionId] is the created row (null for ignore). Keep it for undo. */
    data class Done(val suggestionId: Long, val transactionId: Long?) : WaveHandleResult
    /** Suggestion was not pending anymore (already handled elsewhere). Nothing booked. */
    data object AlreadyHandled : WaveHandleResult
}

@Singleton
class WaveBookingService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val waveSuggestionRepository: WaveSuggestionRepository,
    private val suggestCategoryForMerchantUseCase: SuggestCategoryForMerchantUseCase,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val sanitizeMerchantUseCase: SanitizeMerchantUseCase,
    private val preferenceManager: PreferenceManager
) {

    suspend fun buildTransaction(suggestion: WaveSuggestion): Transaction {
        val fee = WaveAmounts.resolveFee(suggestion)
        val normalized = sanitizeMerchantUseCase(suggestion.counterparty)
        return Transaction(
            occurredAt = suggestion.detectedAt,
            amountPositive = WaveAmounts.bookedAmount(suggestion.type, suggestion.amount, fee),
            type = suggestion.type,
            categoryId = resolveCategory(suggestion),
            merchant = normalized.displayName,
            normalizedMerchant = normalized.normalizedKey,
            note = WaveAmounts.note(suggestion, fee),
            source = "wave",
            metadata = WaveAmounts.feeMetadata(fee)
        )
    }

    /** Books the suggestion exactly once (pending -> accepted guard). */
    suspend fun accept(suggestionId: Long): WaveHandleResult {
        val suggestion = waveSuggestionRepository.getById(suggestionId)
        if (suggestion == null || suggestion.status != WaveSuggestionRepository.STATUS_PENDING) {
            cancelNotification(suggestionId)
            return WaveHandleResult.AlreadyHandled
        }
        val transaction = buildTransaction(suggestion)
        val txId = waveSuggestionRepository.acceptAndBook(suggestionId, transaction)
        cancelNotification(suggestionId)
        return if (txId == null) WaveHandleResult.AlreadyHandled else WaveHandleResult.Done(suggestionId, txId)
    }

    /** Books a user-edited transaction for the suggestion exactly once. */
    suspend fun acceptEdited(suggestionId: Long, transaction: Transaction): WaveHandleResult {
        val txId = waveSuggestionRepository.acceptAndBook(suggestionId, transaction)
        cancelNotification(suggestionId)
        return if (txId == null) WaveHandleResult.AlreadyHandled else WaveHandleResult.Done(suggestionId, txId)
    }

    suspend fun ignore(suggestionId: Long): WaveHandleResult {
        val changed = waveSuggestionRepository.ignoreIfPending(suggestionId)
        cancelNotification(suggestionId)
        return if (changed) WaveHandleResult.Done(suggestionId, null) else WaveHandleResult.AlreadyHandled
    }

    suspend fun ignoreAll(): Int {
        val ids = waveSuggestionRepository.getPendingIds()
        val count = waveSuggestionRepository.ignoreAllPending()
        ids.forEach { cancelNotification(it) }
        return count
    }

    /** Undo accept/ignore: suggestion back to pending, booked transaction removed. */
    suspend fun undo(result: WaveHandleResult.Done): Boolean =
        waveSuggestionRepository.revertToPending(result.suggestionId, result.transactionId)

    fun cancelNotification(suggestionId: Long) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(WaveListenerService.NOTIF_TAG, suggestionId.toInt())
    }

    private suspend fun resolveCategory(suggestion: WaveSuggestion): Long {
        val threshold = preferenceManager.autoCatConfidenceThreshold.first()
        val categorySuggestion = suggestCategoryForMerchantUseCase(suggestion.counterparty, threshold)
        if (categorySuggestion != null && categorySuggestion.action == SuggestionAction.AUTO_PREFILL) {
            return categorySuggestion.categoryId
        }
        val fallbackTargetName = when {
            suggestion.rawText.contains("vous avez envoyé", ignoreCase = true) -> "Transfert"
            suggestion.rawText.contains("vous avez reçu", ignoreCase = true) -> "Transfert"
            else -> suggestion.counterparty
        }
        return resolveDefaultCategoryIdUseCase(fallbackTargetName)
    }
}
