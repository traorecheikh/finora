package com.finora.app.features.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataHealthScreen(
    onNavigateBack: () -> Unit,
    viewModel: DataHealthViewModel = hiltViewModel()
) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Santé des données") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text("Vue d'ensemble", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthRow("Transactions totales", "${s.totalTransactions}", isGood = true)
                        HorizontalDivider()
                        HealthRow(
                            label = "Sans catégorie",
                            value = "${s.uncategorizedCount} (${s.uncategorizedPercent}%)",
                            isGood = s.uncategorizedPercent < 10,
                            badColor = Color(0xFFF57C00)
                        )
                    }
                }
            }

            item { Text("Sauvegardes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthRow("Dernière sauvegarde", s.lastBackupLabel, isGood = s.lastBackupLabel != "Jamais")
                        HorizontalDivider()
                        HealthRow("Fichiers de sauvegarde", "${s.backupCount} (${s.backupsDirSizeKb} Ko)", isGood = s.backupCount > 0)
                    }
                }
            }

            item { Text("Workers en arrière-plan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthRow("Analytics", s.lastAnalyticsRunLabel, isGood = s.lastAnalyticsRunLabel != "—")
                        HorizontalDivider()
                        HealthRow("Rappels", s.lastReminderRunLabel, isGood = s.lastReminderRunLabel != "—")
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String, isGood: Boolean, badColor: Color = Color(0xFFF44336)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (isGood) Color(0xFF4CAF50) else badColor
        )
    }
}
