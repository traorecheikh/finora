package com.finora.app.features.settings

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.JsonImportSummarySnapshot
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.AnomalySensitivity
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.GoalKind
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.usecase.backup.RestoreException
import com.finora.app.domain.usecase.backup.RestoreSnapshotUseCase
import com.finora.app.domain.usecase.backup.RestoreSummary
import com.finora.app.domain.usecase.backup.SnapshotStore
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import com.finora.app.features.wave.WaveParser
import com.github.doyaaaaaken.kotlincsv.dsl.csvWriter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: com.finora.app.domain.repository.BudgetRepository,
    private val recurringRuleRepository: com.finora.app.domain.repository.RecurringRuleRepository,
    private val goalRepository: com.finora.app.domain.repository.GoalRepository,
    private val preferenceManager: PreferenceManager,
    private val waveSuggestionRepository: WaveSuggestionRepository,
    private val createSnapshotUseCase: com.finora.app.domain.usecase.backup.CreateSnapshotUseCase,
    private val restoreSnapshotUseCase: RestoreSnapshotUseCase,
    private val snapshotStore: SnapshotStore,
    private val deviceSecurity: com.finora.app.core.security.DeviceSecurity,
    private val waveBookingService: com.finora.app.features.wave.WaveBookingService,
    private val suggestCategoryForMerchantUseCase: SuggestCategoryForMerchantUseCase,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val sanitizeMerchantUseCase: SanitizeMerchantUseCase,
    private val importJsonUseCase: com.finora.app.domain.usecase.imports.ImportJsonUseCase
) : ViewModel() {

    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault())

    val transactionCount: StateFlow<Int> = transactionRepository.observeCount()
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

    val paydayDay: StateFlow<Int> = preferenceManager.paydayDay
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    val forecastHorizonDays: StateFlow<Int> = preferenceManager.forecastHorizonDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 90)

    val forecastConservatism: StateFlow<Float> = preferenceManager.forecastConservatism
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1.0f)

    val hapticFeedbackEnabled: StateFlow<Boolean> = preferenceManager.hapticFeedbackEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val autoCatConfidenceThreshold: StateFlow<Float> = preferenceManager.autoCatConfidenceThreshold
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.6f)

    val lastBackupEpochMs: StateFlow<Long?> = preferenceManager.lastBackupEpochMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val autoSnapshotEnabled: StateFlow<Boolean> = preferenceManager.autoSnapshotEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val recurringLastFailureMessage: StateFlow<String?> = preferenceManager.recurringLastFailureMessage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val recurringLastFailureEpochMs: StateFlow<Long?> = preferenceManager.recurringLastFailureEpochMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lastJsonImportSummary: StateFlow<JsonImportSummarySnapshot?> = preferenceManager.lastJsonImportSummary
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val userName: StateFlow<String?> = preferenceManager.userName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** First name for the greeting on Accueil; blank clears it. */
    fun setUserName(name: String) {
        viewModelScope.launch { preferenceManager.setUserName(name.trim().replace(Regex("\\s+"), " ")) }
    }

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

    val themeMode: StateFlow<String> = preferenceManager.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.finora.app.data.local.datastore.THEME_SYSTEM)

    fun setThemeMode(mode: String) {
        viewModelScope.launch { preferenceManager.setThemeMode(mode) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setNotificationsEnabled(enabled) }
    }

    fun setAppLanguage(languageCode: String) {
        viewModelScope.launch { preferenceManager.setAppLanguage(languageCode) }
    }

    /** False when the device has no PIN/pattern/password: the app lock cannot work (the app then stays open). */
    fun isDeviceLockAvailable(): Boolean = deviceSecurity.isDeviceSecure()

    val aiConsentAccepted: StateFlow<Boolean> = preferenceManager.aiConsentAccepted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** Withdraw (or give) consent to send financial context to the AI assistant. */
    fun setAiConsentAccepted(accepted: Boolean) {
        viewModelScope.launch { preferenceManager.setAiConsentAccepted(accepted) }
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

    private val _paydayMessages = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** One short French line when changing the payday also moved the salary ("Salaire déplacé au 30"). */
    val paydayMessages: kotlinx.coroutines.flow.SharedFlow<String> = _paydayMessages

    /**
     * Saves the payday and moves the monthly incomes anchored on the old payday (the salary) to
     * the new day, so the salary keeps landing at the start of the budget cycle.
     */
    fun setPaydayDay(day: Int) {
        viewModelScope.launch {
            val oldDay = preferenceManager.paydayDay.first()
            preferenceManager.setPaydayDay(day)
            if (oldDay == day) return@launch
            val zoneId = ZoneId.systemDefault()
            val moved = movePaydayRules(
                recurringRuleRepository.getAllRecurringRules().first(), oldDay, day, java.time.LocalDate.now(zoneId), zoneId
            )
            moved.forEach { recurringRuleRepository.insertRecurringRule(it) }
            paydayMovedMessage(moved, day)?.let { _paydayMessages.tryEmit(it) }
        }
    }

    fun setForecastHorizonDays(days: Int) {
        viewModelScope.launch { preferenceManager.setForecastHorizonDays(days) }
    }

    fun setForecastConservatism(value: Float) {
        viewModelScope.launch { preferenceManager.setForecastConservatism(value) }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setHapticFeedbackEnabled(enabled) }
    }

    fun setAutoCatConfidenceThreshold(value: Float) {
        viewModelScope.launch { preferenceManager.setAutoCatConfidenceThreshold(value) }
    }

    fun setAutoSnapshotEnabled(enabled: Boolean) {
        viewModelScope.launch { preferenceManager.setAutoSnapshotEnabled(enabled) }
    }

    private val _backupState = MutableStateFlow<BackupUiState>(BackupUiState.Idle)
    /** Progress and short French result of backup / restore / export operations. */
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    fun consumeBackupState() {
        _backupState.value = BackupUiState.Idle
    }

    init {
        snapshotStore.cleanExportCache()
    }

    fun createBackup(context: Context) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Working
            createSnapshotUseCase()
                .onSuccess { _backupState.value = BackupUiState.Done("Sauvegarde créée.") }
                .onFailure { _backupState.value = BackupUiState.Failed("Sauvegarde échouée. Réessayez.") }
        }
    }

    fun listBackups(context: Context): List<File> = snapshotStore.list()

    fun deleteBackup(file: File) {
        // Only files inside the app's backup folder may be deleted.
        if (file.canonicalFile.parentFile == snapshotStore.backupDir.canonicalFile) {
            file.delete()
        }
    }

    /**
     * Restores [file]: safety snapshot first, then one Room transaction (all-or-nothing).
     * Errors roll back and are surfaced through [backupState].
     */
    fun restoreBackup(file: File) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Working
            _backupState.value = restoreSnapshotUseCase(file).toUiState()
        }
    }

    /** Restores a snapshot the user picked with the system file picker (e.g. after reinstalling). */
    fun restoreBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Working
            // Copied to a cache file, not read into a String: a large backup would not fit in memory.
            val copy = withContext(Dispatchers.IO) {
                runCatching {
                    val target = File(snapshotStore.exportDir, "restore_${System.currentTimeMillis()}.json")
                    val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
                    input.use { src -> target.outputStream().use { src.copyTo(it) } }
                    target
                }.getOrNull()
            }
            _backupState.value = if (copy == null) {
                BackupUiState.Failed(RestoreSnapshotUseCase.MSG_UNREADABLE)
            } else {
                try {
                    restoreSnapshotUseCase(copy).toUiState()
                } finally {
                    withContext(Dispatchers.IO) { copy.delete() }
                }
            }
        }
    }

    private fun Result<RestoreSummary>.toUiState(): BackupUiState = fold(
        onSuccess = { BackupUiState.Done("Données restaurées (${it.restoredRows} éléments).") },
        onFailure = { e ->
            BackupUiState.Failed((e as? RestoreException)?.userMessage ?: RestoreSnapshotUseCase.MSG_FAILED)
        }
    )

    /** Imports a JSON transaction file picked with ACTION_OPEN_DOCUMENT (all-or-nothing). */
    fun importJsonFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Working
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                }.getOrNull()
            }
            _backupState.value = if (content == null) {
                BackupUiState.Failed("Fichier illisible.")
            } else {
                importJsonUseCase(content).fold(
                    onSuccess = { BackupUiState.Done(if (it.importedCount == 1) "1 opération importée." else "${it.importedCount} opérations importées.") },
                    onFailure = { e ->
                        BackupUiState.Failed(
                            if (e is com.finora.app.domain.usecase.imports.ImportTooLargeException) "Ce fichier est trop volumineux."
                            else "Ce fichier n'est pas une sauvegarde Finora."
                        )
                    }
                )
            }
        }
    }

    /** Suggested name for ACTION_CREATE_DOCUMENT when exporting a snapshot. */
    fun suggestedSnapshotFileName(): String =
        "finora_sauvegarde_${DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault()).format(Instant.now())}.json"

    /**
     * Creates a fresh full snapshot and writes it to a location the user chose
     * (Uri from ACTION_CREATE_DOCUMENT, mime type application/json).
     */
    fun exportSnapshotTo(context: Context, destination: Uri) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Working
            val result = createSnapshotUseCase().mapCatching { file ->
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(destination, "wt")
                        ?: error("no output stream")
                    out.use { stream -> file.inputStream().use { it.copyTo(stream) } }
                }
            }
            _backupState.value = result.fold(
                onSuccess = { BackupUiState.Done("Sauvegarde exportée.") },
                onFailure = { BackupUiState.Failed("L'export de la sauvegarde a échoué.") }
            )
        }
    }

    /** Creates a fresh full snapshot and returns a shareable content Uri (ACTION_SEND). */
    suspend fun exportSnapshotForShare(context: Context): Result<ShareableResult> {
        snapshotStore.cleanExportCache()
        return createSnapshotUseCase().mapCatching { file ->
            withContext(Dispatchers.IO) {
                val copy = File(snapshotStore.exportDir, suggestedSnapshotFileName())
                file.copyTo(copy, overwrite = true)
                ShareableResult(
                    uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy),
                    rowCount = 1,
                    mimeType = "application/json"
                )
            }
        }
    }

    suspend fun ignoreAllPendingWaveSuggestions(): Int {
        return waveSuggestionRepository.ignoreAllPending()
    }

    /** Books every pending suggestion exactly once (atomic pending -> accepted per suggestion). */
    suspend fun acceptAllPendingWaveSuggestions(): Int {
        val pending = waveSuggestionRepository.getPending().first()
        return pending.count { suggestion ->
            waveBookingService.accept(suggestion.id) is com.finora.app.features.wave.WaveHandleResult.Done
        }
    }

    private val json = kotlinx.serialization.json.Json { 
        prettyPrint = true
        encodeDefaults = true 
    }

    /** Streams the CSV page by page, so a large history never sits in memory at once. */
    suspend fun exportCsvFile(context: Context): Result<ShareableResult> = withContext(Dispatchers.IO) {
        runCatching {
            snapshotStore.cleanExportCache()
            val file = File(snapshotStore.exportDir, "finora_export_${System.currentTimeMillis()}.csv")
            var rowCount = 0
            val writer = csvWriter()
            file.bufferedWriter().use { out ->
                out.write(writer.writeAllAsString(listOf(listOf("Date", "Montant", "Type", "Marchand", "Note", "Source"))))
                var afterAt = Long.MIN_VALUE
                var afterId = Long.MIN_VALUE
                while (true) {
                    val page = transactionRepository.getChronologicalPage(afterAt, afterId, EXPORT_PAGE_SIZE)
                    if (page.isEmpty()) break
                    out.write(writer.writeAllAsString(page.map { t ->
                        listOf(
                            formatter.format(Instant.ofEpochMilli(t.occurredAt)),
                            t.amountPositive,
                            if (t.type == TransactionType.INCOME) "REVENU" else "DEPENSE",
                            t.merchant ?: "",
                            t.note ?: "",
                            t.source
                        )
                    }))
                    rowCount += page.size
                    afterAt = page.last().occurredAt
                    afterId = page.last().id
                }
            }
            if (rowCount == 0) {
                file.delete()
                throw IllegalStateException("Aucune transaction à exporter.")
            }
            ShareableResult(
                uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file),
                rowCount = rowCount,
                mimeType = "text/csv"
            )
        }
    }

    companion object {
        private const val EXPORT_PAGE_SIZE = 2_000

        /**
         * Active monthly incomes anchored on [oldDay], re-anchored on [newDay] (31 = last day of the
         * month). The next date is the new day in the month of the pending occurrence, or the first
         * such day from [today] on if that is already past: never in the past, and a salary already
         * booked this cycle is not booked a second time when the day moves later.
         */
        internal fun movePaydayRules(
            rules: List<RecurringRule>,
            oldDay: Int,
            newDay: Int,
            today: java.time.LocalDate,
            zoneId: ZoneId,
        ): List<RecurringRule> {
            if (oldDay == newDay) return emptyList()
            val day = newDay.coerceIn(1, 31)
            fun onDay(month: java.time.YearMonth) = month.atDay(day.coerceAtMost(month.lengthOfMonth()))
            val fromToday = onDay(java.time.YearMonth.from(today)).let { if (it.isBefore(today)) onDay(java.time.YearMonth.from(today).plusMonths(1)) else it }
            return rules
                .filter { it.isActive && it.type == TransactionType.INCOME && it.cadence == Cadence.MONTHLY && it.effectiveAnchorDay(zoneId) == oldDay }
                .map { rule ->
                    val pending = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
                    val sameMonth = onDay(java.time.YearMonth.from(pending))
                    val next = if (sameMonth.isAfter(fromToday)) sameMonth else fromToday
                    rule.copy(anchorDay = day, nextDate = next.atStartOfDay(zoneId).toInstant().toEpochMilli())
                }
        }

        internal fun paydayMovedMessage(moved: List<RecurringRule>, newDay: Int): String? = when (moved.size) {
            0 -> null
            1 -> "${moved[0].label.ifBlank { "Salaire" }} déplacé au $newDay"
            else -> "${moved.size} revenus déplacés au $newDay"
        }
    }
}

sealed interface BackupUiState {
    data object Idle : BackupUiState
    data object Working : BackupUiState
    data class Done(val message: String) : BackupUiState
    data class Failed(val message: String) : BackupUiState
}

data class ShareableResult(
    val uri: Uri,
    val rowCount: Int,
    val mimeType: String
)
