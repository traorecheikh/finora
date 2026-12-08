package com.finora.app.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

@Composable
fun DataHealthScreen(
    onNavigateBack: () -> Unit,
    viewModel: DataHealthViewModel = hiltViewModel()
) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FinoraTopBar(title = "État des données", onBack = onNavigateBack)
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        HealthRow("Transactions", "${s.totalTransactions}", isGood = true)
                        HealthRow("Sans catégorie", "${s.uncategorizedCount} (${s.uncategorizedPercent} %)", isGood = s.uncategorizedPercent < 10)
                        HealthRow("Dernière sauvegarde", s.lastBackupLabel, isGood = s.backupCount > 0)
                        HealthRow("Heures manquantes", "${s.midnightTimestampCount}", isGood = s.midnightTimestampCount == 0)
                    }
                }
            }

            if (s.midnightTimestampCount > 0 || s.isRepairingTimestamps) {
                item {
                    Button(
                        onClick = { viewModel.repairMidnightTimestamps() },
                        enabled = !s.isRepairingTimestamps,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        if (s.isRepairingTimestamps) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Réparer les heures")
                    }
                }
            }

            s.lastRepairSummary?.let { summary ->
                item {
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String, isGood: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (isGood) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.error
        )
    }
}
