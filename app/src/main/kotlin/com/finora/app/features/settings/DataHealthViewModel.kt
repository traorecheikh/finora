package com.finora.app.features.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class DataHealthUiState(
    val totalTransactions: Int = 0,
    val uncategorizedCount: Int = 0,
    val uncategorizedPercent: Int = 0,
    val backupCount: Int = 0,
    val lastBackupLabel: String = "Jamais",
    val backupsDirSizeKb: Long = 0L,
    val lastAnalyticsRunLabel: String = "—",
    val lastReminderRunLabel: String = "—",
    val defaultCategoryId: Long = 1L,
    val midnightTimestampCount: Int = 0,
    val inferredTimestampCount: Int = 0,
    val unresolvedTimestampCount: Int = 0,
    val isRepairingTimestamps: Boolean = false,
    val lastRepairSummary: String? = null
)

@HiltViewModel
class DataHealthViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault())
    private val isRepairing = MutableStateFlow(false)
    private val repairSummary = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DataHealthUiState> = combine(
        transactionRepository.getAllTransactions(),
        categoryRepository.getAllCategories(),
        combine(
            preferenceManager.lastBackupEpochMs,
            preferenceManager.analyticsRefreshLastRunEpochMs,
            preferenceManager.reminderLastRunEpochMs
        ) { a, b, c -> Triple(a, b, c) },
        isRepairing,
        repairSummary
    ) { transactions, categories, prefs, repairing, summary ->
        val defaultCatId = categories.find { it.name.equals("Sans catégorie", ignoreCase = true) }?.id ?: 1L
        val uncategorized = transactions.filter { it.categoryId == defaultCatId }
        val percent = if (transactions.isNotEmpty()) (uncategorized.size * 100 / transactions.size) else 0
        val zoneId = ZoneId.systemDefault()
        val midnightRows = transactions.filter {
            Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalTime().hour == 0 &&
                Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalTime().minute == 0
        }
        val inferredRows = midnightRows.count { it.metadata?.get("time_inferred") == "true" }
        val unresolvedRows = midnightRows.count { it.metadata?.get("time_inferred") != "true" }

        val backupDir = File(context.filesDir, "backups")
        val backupFiles = backupDir.listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        val backupSizeKb = backupFiles.sumOf { it.length() } / 1024

        DataHealthUiState(
            totalTransactions = transactions.size,
            uncategorizedCount = uncategorized.size,
            uncategorizedPercent = percent,
            backupCount = backupFiles.size,
            lastBackupLabel = prefs.first?.let { fmt.format(Instant.ofEpochMilli(it)) } ?: "Jamais",
            backupsDirSizeKb = backupSizeKb,
            lastAnalyticsRunLabel = prefs.second?.let { fmt.format(Instant.ofEpochMilli(it)) } ?: "—",
            lastReminderRunLabel = prefs.third?.let { fmt.format(Instant.ofEpochMilli(it)) } ?: "—",
            defaultCategoryId = defaultCatId,
            midnightTimestampCount = midnightRows.size,
            inferredTimestampCount = inferredRows,
            unresolvedTimestampCount = unresolvedRows,
            isRepairingTimestamps = repairing,
            lastRepairSummary = summary
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DataHealthUiState())

    fun repairMidnightTimestamps() {
        if (isRepairing.value) return
        viewModelScope.launch {
            isRepairing.value = true
            repairSummary.value = null
            try {
                val zoneId = ZoneId.systemDefault()
                val all = transactionRepository.getAllTransactions().first()
                val midnightRows = all.filter {
                    val time = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalTime()
                    time.hour == 0 && time.minute == 0
                }
                val nonMidnight = all.filterNot { tx ->
                    val time = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalTime()
                    time.hour == 0 && time.minute == 0
                }

                var repaired = 0
                var unresolved = 0
                for (tx in midnightRows) {
                    val date = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
                    val merchantKey = tx.normalizedMerchant?.trim()?.lowercase()
                    val candidateTimes = nonMidnight
                        .asSequence()
                        .filter { it.type == tx.type }
                        .filter { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() == date }
                        .filter {
                            merchantKey == null ||
                                (it.normalizedMerchant?.trim()?.lowercase() == merchantKey)
                        }
                        .map {
                            Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalTime()
                        }
                        .toList()

                    if (candidateTimes.isEmpty()) {
                        unresolved++
                        continue
                    }
                    val sorted = candidateTimes.sortedBy { it.toSecondOfDay() }
                    val inferred = sorted[sorted.size / 2]
                    val updated = tx.copy(
                        occurredAt = date.atTime(inferred).atZone(zoneId).toInstant().toEpochMilli(),
                        metadata = (tx.metadata ?: emptyMap()) + mapOf(
                            "time_inferred" to "true",
                            "time_inference_confidence" to if (merchantKey != null) "high" else "medium"
                        )
                    )
                    transactionRepository.updateTransaction(updated)
                    repaired++
                }
                repairSummary.value = "$repaired horodatages réparés, $unresolved non résolus"
            } finally {
                isRepairing.value = false
            }
        }
    }
}
