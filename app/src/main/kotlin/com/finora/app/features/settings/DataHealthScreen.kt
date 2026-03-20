package com.finora.app.features.settings

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataHealthScreen(
    onNavigateBack: () -> Unit,
    viewModel: DataHealthViewModel = hiltViewModel()
) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Diagnostic Système", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                SectionHeader("VUE D'ENSEMBLE", Icons.Rounded.Analytics)
                OutlinedCard {
                    HealthRow("Transactions totales", "${s.totalTransactions}", isGood = true)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    HealthRow(
                        label = "Sans catégorie",
                        value = "${s.uncategorizedCount} (${s.uncategorizedPercent}%)",
                        isGood = s.uncategorizedPercent < 10,
                        badColor = FinoraRed
                    )
                }
            }

            item {
                SectionHeader("SAUVEGARDES", Icons.Rounded.CloudSync)
                OutlinedCard {
                    HealthRow("Dernière sauvegarde", s.lastBackupLabel, isGood = s.lastBackupLabel != "Jamais")
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    HealthRow("Fichiers de sauvegarde", "${s.backupCount} (${s.backupsDirSizeKb} Ko)", isGood = s.backupCount > 0)
                }
            }

            item {
                SectionHeader("WORKERS EN ARRIÈRE-PLAN", Icons.Rounded.Memory)
                OutlinedCard {
                    HealthRow("Analytics", s.lastAnalyticsRunLabel, isGood = s.lastAnalyticsRunLabel != "—")
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    HealthRow("Rappels", s.lastReminderRunLabel, isGood = s.lastReminderRunLabel != "—")
                }
            }

            item {
                SectionHeader("HORODATAGE TRANSACTIONS", Icons.Rounded.Schedule)
                OutlinedCard {
                    HealthRow("À minuit (00:00)", "${s.midnightTimestampCount}", isGood = s.midnightTimestampCount == 0)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    HealthRow("Inférés", "${s.inferredTimestampCount}", isGood = true)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    HealthRow("Non résolus", "${s.unresolvedTimestampCount}", isGood = s.unresolvedTimestampCount == 0)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.repairMidnightTimestamps() },
                        enabled = !s.isRepairingTimestamps && s.midnightTimestampCount > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        if (s.isRepairingTimestamps) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (s.isRepairingTimestamps) "Réparation..." else "Réparer les heures perdues")
                    }
                    s.lastRepairSummary?.let { summary ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = FinoraBlue)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black), color = FinoraBlue)
    }
}

@Composable
private fun OutlinedCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            content()
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String, isGood: Boolean, badColor: Color = FinoraRed) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (isGood) FinoraGreen else badColor
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .scale(if (isGood) 1f else scale)
                    .clip(CircleShape)
                    .background(if (isGood) FinoraGreen else badColor)
            )
        }
    }
}
