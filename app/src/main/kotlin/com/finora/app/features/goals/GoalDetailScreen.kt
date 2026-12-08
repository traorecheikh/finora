package com.finora.app.features.goals

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.GoalKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private const val ADD = "Ajouter"
private const val WITHDRAW = "Retirer"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalDetailScreen(
    onNavigateBack: () -> Unit,
    viewModel: GoalDetailViewModel = hiltViewModel()
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            com.finora.app.core.ui.FinoraTopBar(title = ui.goalName, onBack = onNavigateBack)
        }
    ) { padding ->
        when {
            ui.isLoading -> com.finora.app.core.ui.FinoraLoading(Modifier.padding(padding))
            ui.goalId == 0L -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Objectif introuvable", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ui.hasValidTarget) {
                            Text(
                                "${ui.currentAmount.formatFcfaFr()} / ${ui.targetAmount.formatFcfaFr()}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            LinearProgressIndicator(
                                progress = { ui.progressFraction },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 8.dp),
                                color = if (ui.goalKind == GoalKind.DEBT) MaterialTheme.colorScheme.negative else MaterialTheme.colorScheme.primary
                            )
                            Text("${(ui.progressFraction * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("Cible manquante", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { dialog = ADD },
                        enabled = !ui.isBusy && !ui.isCompleted,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(ADD) }
                    OutlinedButton(
                        onClick = { dialog = WITHDRAW },
                        enabled = !ui.isBusy && ui.contributedAmount > 0L,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(WITHDRAW) }
                }

                DetailRow("Fin estimée", ui.projectedCompletionLabel)
                if (ui.requiredMonthlyEffort > 0L) DetailRow("Par mois", ui.requiredMonthlyEffort.formatFcfaFr())
                ui.deadline?.let { ms ->
                    val date = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
                    val overdue = date.isBefore(LocalDate.now())
                    DetailRow("Échéance", if (overdue) "${date.formatFr()} · dépassée" else date.formatFr(), if (overdue) MaterialTheme.colorScheme.negative else null)
                }
                if (ui.streakLabel.isNotBlank()) Text(ui.streakLabel, style = MaterialTheme.typography.bodyMedium)
                if (ui.nextAction.isNotBlank()) {
                    Text(ui.nextAction, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    dialog?.let { kind ->
        AmountDialog(
            title = kind,
            onDismiss = { dialog = null },
            onConfirm = { amount ->
                if (kind == ADD) viewModel.contribute(amount) else viewModel.withdraw(amount)
                dialog = null
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color? = null) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Bold, color = valueColor ?: MaterialTheme.colorScheme.onSurface)
    }
}
