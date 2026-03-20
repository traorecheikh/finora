package com.finora.app.features.goals

import androidx.compose.foundation.layout.*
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
import androidx.compose.material3.ExperimentalMaterial3Api
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.GoalKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalDetailScreen(
    onNavigateBack: () -> Unit,
    viewModel: GoalDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.goalId == 0L) return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.goalName) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val kindLabel = when (uiState.goalKind) {
                GoalKind.SAVINGS -> "Patrimoine"
                GoalKind.WEALTH_PATHWAY -> "Patrimoine"
                GoalKind.DEBT -> "Dette"
            }
            AssistChip(onClick = {}, label = { Text("Objectif $kindLabel") })

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val progressLabel = if (uiState.goalKind == GoalKind.DEBT) "Remboursé" else "Épargné"
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(progressLabel, style = MaterialTheme.typography.labelMedium)
                        Text(
                            "${uiState.currentAmount.formatFcfa()} / ${uiState.targetAmount.formatFcfa()}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    LinearProgressIndicator(
                        progress = { uiState.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = if (uiState.goalKind == GoalKind.DEBT) Color(0xFFF44336)
                        else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${(uiState.progressFraction * 100).toInt()}% complété",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Projection", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(uiState.projectedCompletionLabel, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Rythme récent", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(uiState.streakLabel, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Épargne nette mensuelle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${uiState.monthlySurplus.formatFcfa()} / mois", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        uiState.savingsDefinition,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Effort mensuel requis", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        if (uiState.requiredMonthlyEffort > 0) "${uiState.requiredMonthlyEffort.formatFcfa()} / mois" else "Non requis",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Prochaine action", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(uiState.nextAction, style = MaterialTheme.typography.bodyMedium)
                }
            }

            uiState.deadline?.let { dlMs ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Échéance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        val dlDate = Instant.ofEpochMilli(dlMs)
                            .atZone(ZoneId.systemDefault()).toLocalDate()
                        val daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), dlDate)
                        Text(
                            if (daysLeft >= 0) "Dans $daysLeft jours ($dlDate)"
                            else "Dépassée le $dlDate",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (daysLeft < 0) Color(0xFFF44336) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
