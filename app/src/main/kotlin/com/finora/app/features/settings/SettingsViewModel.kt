package com.finora.app.features.settings

import android.content.Context
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import com.github.doyaaaaaken.kotlincsv.dsl.csvWriter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault())

    private val transactions: StateFlow<List<Transaction>> = transactionRepository.getAllTransactions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val isDarkMode: StateFlow<Boolean> = preferenceManager.isDarkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun toggleDarkMode() {
        viewModelScope.launch {
            preferenceManager.setDarkMode(!isDarkMode.value)
        }
    }

    fun exportCsvFile(context: Context): android.net.Uri? {
        val header = listOf("Date", "Montant", "Type", "Marchand", "Note", "Source")
        val rows = transactions.value.map { t ->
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
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
