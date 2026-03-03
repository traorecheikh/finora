package com.finora.app.features.wave

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class WaveActionReceiver : BroadcastReceiver() {

    @Inject lateinit var waveSuggestionRepository: WaveSuggestionRepository
    @Inject lateinit var transactionRepository: TransactionRepository
    @Inject lateinit var suggestCategoryForMerchantUseCase: SuggestCategoryForMerchantUseCase
    @Inject lateinit var resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase
    @Inject lateinit var sanitizeMerchantUseCase: SanitizeMerchantUseCase
    @Inject lateinit var preferenceManager: com.finora.app.data.local.datastore.PreferenceManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val suggestionId = intent.getLongExtra(EXTRA_SUGGESTION_ID, -1L)
        if (suggestionId == -1L) return

        dismissNotification(context, suggestionId)

        val pendingResult = goAsync()

        scope.launch {
            try {
                when (intent.action) {
                    ACTION_ADD -> handleAdd(suggestionId)
                    ACTION_EDIT -> handleEdit(context, suggestionId)
                    ACTION_IGNORE -> handleIgnore(suggestionId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleAdd(suggestionId: Long) {
        val suggestion = waveSuggestionRepository.getById(suggestionId) ?: return

        val categoryId = resolveCategory(suggestion)
        val normalized = sanitizeMerchantUseCase(suggestion.counterparty)
        val totalAmount = resolveTotalAmount(suggestion)

        transactionRepository.insertTransaction(
            Transaction(
                occurredAt = suggestion.detectedAt,
                amountPositive = totalAmount,
                type = suggestion.type,
                categoryId = categoryId,
                merchant = normalized.displayName,
                normalizedMerchant = normalized.normalizedKey,
                note = buildNote(suggestion),
                source = "wave"
            )
        )
        // Persist learning only when user categorizes in UI (handled in TransactionsViewModel)
        waveSuggestionRepository.accept(suggestionId)
    }

    private suspend fun handleEdit(context: Context, suggestionId: Long) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            putExtra(EXTRA_SUGGESTION_ID, suggestionId)
            putExtra(EXTRA_OPEN_EDIT, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (launchIntent != null) {
            context.startActivity(launchIntent)
        }
    }

    private suspend fun handleIgnore(suggestionId: Long) {
        waveSuggestionRepository.ignore(suggestionId)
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

    private fun buildNote(suggestion: WaveSuggestion): String {
        val resolvedFee = resolveFee(suggestion)
        return buildString {
            append("Wave: ${suggestion.counterparty}")
            resolvedFee?.let { if (it > 0) append(" (frais: ${it}F)") }
        }
    }

    private fun resolveTotalAmount(suggestion: WaveSuggestion): Long {
        return suggestion.amount + (resolveFee(suggestion) ?: 0L)
    }

    private fun resolveFee(suggestion: WaveSuggestion): Long? {
        return suggestion.fee ?: WaveParser.extractFee(suggestion.rawText)
    }

    private fun dismissNotification(context: Context, suggestionId: Long) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(WaveListenerService.NOTIF_TAG, suggestionId.toInt())
    }

    companion object {
        const val ACTION_ADD = "com.finora.app.WAVE_ADD"
        const val ACTION_EDIT = "com.finora.app.WAVE_EDIT"
        const val ACTION_IGNORE = "com.finora.app.WAVE_IGNORE"
        const val EXTRA_SUGGESTION_ID = "wave_suggestion_id"
        const val EXTRA_OPEN_EDIT = "wave_open_edit"
    }
}
