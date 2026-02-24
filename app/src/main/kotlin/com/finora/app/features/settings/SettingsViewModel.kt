package com.finora.app.features.settings

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.JsonImportSummarySnapshot
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.AnomalySensitivity
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import com.finora.app.features.wave.WaveParser
import com.github.doyaaaaaken.kotlincsv.dsl.csvWriter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager,
    private val waveSuggestionRepository: WaveSuggestionRepository,
    private val suggestCategoryForMerchantUseCase: SuggestCategoryForMerchantUseCase,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val sanitizeMerchantUseCase: SanitizeMerchantUseCase
) : ViewModel() {

    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault())

    private val transactions: StateFlow<List<Transaction>> = transactionRepository.getAllTransactions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val transactionCount: StateFlow<Int> = transactions
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val isDarkMode: StateFlow<Boolean> = preferenceManager.isDarkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val notificationsEnabled: StateFlow<Boolean> = preferenceManager.notificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val appLanguage: StateFlow<String> = preferenceManager.appLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "fr")

    val appLockEnabled: StateFlow<Boolean> = preferenceManager.appLockEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val appLockTimeoutMinutes: StateFlow<Int> = preferenceManager.appLockTimeoutMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5)

    val anomalySensitivity: StateFlow<AnomalySensitivity> = preferenceManager.anomalySensitivity
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AnomalySensitivity.BALANCED)

    val discretionaryCategoryIds: StateFlow<Set<Long>?> = preferenceManager.discretionaryCategoryIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val categories: StateFlow<List<Category>> = categoryRepository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val insightAnomalyRulesEnabled: StateFlow<Boolean> = preferenceManager.insightAnomalyRulesEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val insightLifestyleInflationEnabled: StateFlow<Boolean> = preferenceManager.insightLifestyleInflationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val insightGhostSubscriptionEnabled: StateFlow<Boolean> = preferenceManager.insightGhostSubscriptionEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val recurringLastFailureMessage: StateFlow<String?> = preferenceManager.recurringLastFailureMessage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val recurringLastFailureEpochMs: StateFlow<Long?> = preferenceManager.recurringLastFailureEpochMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lastJsonImportSummary: StateFlow<JsonImportSummarySnapshot?> = preferenceManager.lastJsonImportSummary
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val userName: StateFlow<String?> = preferenceManager.userName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val analyticsRefreshLastRunEpochMs: StateFlow<Long?> = preferenceManager.analyticsRefreshLastRunEpochMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val reminderLastRunEpochMs: StateFlow<Long?> = preferenceManager.reminderLastRunEpochMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val wavePendingCount: StateFlow<Int> = waveSuggestionRepository.getPendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val waveAcceptedCount: StateFlow<Int> = waveSuggestionRepository.getAcceptedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun toggleDarkMode() {
        viewModelScope.launch {
            preferenceManager.setDarkMode(!isDarkMode.value)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setDarkMode(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setNotificationsEnabled(enabled) }
    }

    fun setAppLanguage(languageCode: String) {
        viewModelScope.launch { preferenceManager.setAppLanguage(languageCode) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setAppLockEnabled(enabled) }
    }

    fun setAppLockTimeoutMinutes(minutes: Int) {
        viewModelScope.launch { preferenceManager.setAppLockTimeoutMinutes(minutes) }
    }

    fun setAnomalySensitivity(value: AnomalySensitivity) {
        viewModelScope.launch { preferenceManager.setAnomalySensitivity(value) }
    }

    fun setDiscretionaryCategoryProfile(ids: Set<Long>?) {
        viewModelScope.launch { preferenceManager.setDiscretionaryCategoryIds(ids) }
    }

    fun setInsightAnomalyRulesEnabled(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setInsightAnomalyRulesEnabled(enabled) }
    }

    fun setInsightLifestyleInflationEnabled(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setInsightLifestyleInflationEnabled(enabled) }
    }

    fun setInsightGhostSubscriptionEnabled(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setInsightGhostSubscriptionEnabled(enabled) }
    }

    suspend fun ignoreAllPendingWaveSuggestions(): Int {
        return waveSuggestionRepository.ignoreAllPending()
    }

    suspend fun acceptAllPendingWaveSuggestions(): Int {
        val pending = waveSuggestionRepository.getPending().first()
        pending.forEach { suggestion ->
            val categoryId = resolveWaveCategory(suggestion)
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
                    note = buildWaveNote(suggestion),
                    source = "wave"
                )
            )
            waveSuggestionRepository.accept(suggestion.id)
        }
        return pending.size
    }

    private suspend fun resolveWaveCategory(suggestion: WaveSuggestion): Long {
        val categorySuggestion = suggestCategoryForMerchantUseCase(suggestion.counterparty)
        if (categorySuggestion != null && categorySuggestion.action == SuggestionAction.AUTO_PREFILL) {
            return categorySuggestion.categoryId
        }
        return resolveDefaultCategoryIdUseCase()
    }

    private fun buildWaveNote(suggestion: WaveSuggestion): String {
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

    private val json = kotlinx.serialization.json.Json { 
        prettyPrint = true
        encodeDefaults = true 
    }

    fun exportJsonFile(context: Context): Result<ShareableResult> = runCatching {
        val currentTransactions = transactions.value
        require(currentTransactions.isNotEmpty()) { "Aucune transaction à exporter." }

        val dtos = currentTransactions.map { t ->
            com.finora.app.domain.usecase.imports.TransactionDto(
                date = formatter.format(Instant.ofEpochMilli(t.occurredAt)),
                amount = t.amountPositive,
                type = if (t.type == TransactionType.INCOME) "REVENU" else "DEPENSE",
                merchant = t.merchant,
                note = t.note
            )
        }
        
        val jsonContent = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(com.finora.app.domain.usecase.imports.TransactionDto.serializer()),
            dtos
        )
        
        val exportDir = File(context.cacheDir, "exports").also { it.mkdirs() }
        val file = File(exportDir, "finora_export_${System.currentTimeMillis()}.json")
        file.writeText(jsonContent)
        
        ShareableResult(
            uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file),
            rowCount = currentTransactions.size,
            mimeType = "application/json"
        )
    }

    fun exportCsvFile(context: Context): Result<ShareableResult> = runCatching {
        val currentTransactions = transactions.value
        require(currentTransactions.isNotEmpty()) { "Aucune transaction à exporter." }

        val header = listOf("Date", "Montant", "Type", "Marchand", "Note", "Source")
        val rows = currentTransactions.map { t ->
            listOf(
                formatter.format(Instant.ofEpochMilli(t.occurredAt)),
                t.amountPositive,
                if (t.type == TransactionType.INCOME) "REVENU" else "DEPENSE",
                t.merchant ?: "",
                t.note ?: "",
                t.source
            )
        }
        val csvContent = csvWriter().writeAllAsString(listOf(header) + rows)
        val exportDir = File(context.cacheDir, "exports").also { it.mkdirs() }
        val file = File(exportDir, "finora_export_${System.currentTimeMillis()}.csv")
        file.writeText(csvContent)
        
        ShareableResult(
            uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file),
            rowCount = currentTransactions.size,
            mimeType = "text/csv"
        )
    }
}

data class ShareableResult(
    val uri: Uri,
    val rowCount: Int,
    val mimeType: String
)
