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
import java.io.File
import java.time.Instant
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
    val defaultCategoryId: Long = 1L
)

@HiltViewModel
class DataHealthViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault())

    val uiState: StateFlow<DataHealthUiState> = combine(
        transactionRepository.getAllTransactions(),
        categoryRepository.getAllCategories(),
        combine(
            preferenceManager.lastBackupEpochMs,
            preferenceManager.analyticsRefreshLastRunEpochMs,
            preferenceManager.reminderLastRunEpochMs
        ) { a, b, c -> Triple(a, b, c) }
    ) { transactions, categories, prefs ->
        val defaultCatId = categories.find { it.name.equals("Sans catégorie", ignoreCase = true) }?.id ?: 1L
        val uncategorized = transactions.filter { it.categoryId == defaultCatId }
        val percent = if (transactions.isNotEmpty()) (uncategorized.size * 100 / transactions.size) else 0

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
            defaultCategoryId = defaultCatId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DataHealthUiState())
}
