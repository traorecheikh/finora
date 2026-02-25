package com.finora.app.features.home

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.*
import com.finora.app.ui.theme.*

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    onNavigateToForecast: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToAddTransaction: () -> Unit = {},
    onNavigateToWaveInbox: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToAssistant: (String?) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val scrollState = rememberLazyListState()
    val headerAlpha by animateFloatAsState(if (scrollState.firstVisibleItemIndex > 0) 0f else 1f, label = "Alpha")

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(top = 80.dp, bottom = 120.dp)
            ) {
                // 1. Technical Greeting & Wave
                item {
                    Column(modifier = Modifier.graphicsLayer { alpha = headerAlpha }) {
                        Text("TABLEAU DE BORD", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp), color = FinoraBlue.copy(alpha = 0.6f))
                        Text("Bonjour ${state.userName ?: ""}", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold))
                    }
                }

                if (state.pendingWaveCount > 0) {
                    item { WavePendingCard(state.pendingWaveCount, onNavigateToWaveInbox) }
                }

                // 2. Main Balance & Safe to Spend
                item { BalanceCard(state.balance) }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        SafeToSpendCard(state.safeToSpend, modifier = Modifier.weight(1f))
                        MetricCard(
                            "AUTONOMIE",
                            if (state.isRunwayCapped) "${state.runwayDays}+ Jours" else "${state.runwayDays} Jours",
                            Icons.AutoMirrored.Rounded.TrendingUp,
                            FinoraOrange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 3. Proactive Assistant Nudge
                state.coPilotTip?.let { tip ->
                    item { IntelligenceTipCard(tip) }
                }

                // 4. Net Worth Trend (RE-ADDED)
                item {
                    SectionHeader("PATRIMOINE NET", "Détails", onNavigateToForecast)
                    SparklineCard(state.netWorthTrend)
                }

                // 5. Asset Goals (FIXED PROGRESS)
                item {
                    SectionHeader("OBJECTIFS", "Gérer", onNavigateToGoals)
                    if (state.goals.isEmpty()) {
                        EmptyGoalsCard(onNavigateToGoals)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            state.goals.forEach { goal -> GoalMiniCard(goal) }
                        }
                    }
                }

                // 6. Detailed Health Score (RE-ADDED FULL DEPTH)
                state.healthScore?.let { score ->
                    item {
                        SectionHeader(
                            title = "SANTÉ FINANCIÈRE",
                            actionLabel = "Rapport",
                            onAction = {
                                onNavigateToAssistant("Analyse mon score de stabilité financière de ${score.value}/100 et donne-moi un rapport détaillé.")
                            }
                        )
                        HealthScoreSection(score)
                    }
                }

                item {
                    TechnicalActionCard("NOUVELLE OPÉRATION", "Saisie manuelle ou Wave", Icons.Rounded.Add, onNavigateToAddTransaction)
                }
                
                item { Spacer(Modifier.height(40.dp)) }
            }
        }
    }
}

@Composable
fun HealthScoreSection(score: HealthScore) {
    val progressColor = when {
        score.value >= 75 -> FinoraGreen
        score.value >= 50 -> FinoraOrange
        else -> FinoraRed
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(70.dp)) {
                    CircularProgressIndicator(progress = { score.value / 100f }, color = progressColor, strokeWidth = 6.dp, modifier = Modifier.fillMaxSize())
                    Text("${score.value}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = progressColor)
                }
                Spacer(Modifier.width(20.dp))
                Column {
                    Text("Score de Stabilité", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = when (score.trend) {
                            ScoreTrend.IMPROVING -> "En hausse continue"
                            ScoreTrend.DECLINING -> "Attention, en baisse"
                            ScoreTrend.STABLE -> "Stable sur 30 jours"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                score.components.forEach { comp ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(comp.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val compColor = if (comp.score >= 0.7) FinoraGreen else if (comp.score >= 0.4) FinoraOrange else FinoraRed
                            LinearProgressIndicator(progress = { comp.score.toFloat() }, modifier = Modifier.width(60.dp).height(4.dp).clip(CircleShape), color = compColor, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                            Text("${(comp.score * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SparklineCard(values: List<Long>) {
    if (values.size < 2) return
    val trend = values.last() - values.first()
    val color = if (trend >= 0) FinoraGreen else FinoraRed

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("Patrimoine actuel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                values.last().formatFcfa(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (values.last() >= 0) FinoraGreen else FinoraRed
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("Évolution 30 jours", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text = (if (trend>=0) "+" else "") + trend.formatFcfa(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = color)
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxWidth().height(50.dp)) {
                val path = Path()
                val max = values.max().toDouble()
                val min = values.min().toDouble()
                val range = (max - min).coerceAtLeast(1.0)
                values.forEachIndexed { i, v ->
                    val x = i.toFloat() / (values.size - 1) * size.width
                    val y = size.height - (((v - min) / range).toFloat() * size.height)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
    }
}

@Composable
fun GoalMiniCard(goal: Goal) {
    val progress = if (goal.targetAmount > 0) (goal.currentAmount.toDouble() / goal.targetAmount.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
    Card(
        modifier = Modifier.width(160.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(goal.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = FinoraBlue, trackColor = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = FinoraBlue, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun EmptyGoalsCard(onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Aucun objectif actif", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onClick) { Text("Créer mon premier objectif") }
        }
    }
}

@Composable fun IntelligenceTipCard(t: String) { Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = FinoraBlue), elevation = CardDefaults.cardElevation(8.dp)) { Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(22.dp)) }; Spacer(Modifier.width(16.dp)); Text(t, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Color.White) } } }
@Composable fun BalanceCard(b: Long) { Card(Modifier.fillMaxWidth().height(150.dp), shape = RoundedCornerShape(32.dp), colors = CardDefaults.cardColors(containerColor = Color.Transparent)) { Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF334155))))) { Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.Center) { Text("Solde Total", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.6f)); Text(b.formatFcfa(), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black), color = Color.White) } } } }
@Composable fun SafeToSpendCard(a: Long, modifier: Modifier = Modifier) { Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)) { Column(Modifier.padding(16.dp)) { Text("MARGE DE MANOEUVRE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(a.formatFcfa(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (a > 0) FinoraGreen else FinoraRed) } } }
@Composable fun MetricCard(t: String, v: String, i: ImageVector, c: Color, modifier: Modifier = Modifier) { Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)) { Column(Modifier.padding(16.dp)) { Icon(i, null, tint = c, modifier = Modifier.size(20.dp)); Spacer(Modifier.height(8.dp)); Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) } } }
@Composable fun TechnicalActionCard(t: String, s: String, i: ImageVector, onClick: () -> Unit) { Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(CircleShape).background(FinoraBlue.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) { Icon(i, null, tint = FinoraBlue) }; Spacer(Modifier.width(16.dp)); Column { Text(t, fontWeight = FontWeight.ExtraBold); Text(s, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } }
@Composable fun SectionHeader(title: String, actionLabel: String? = null, onAction: () -> Unit = {}) { 
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { 
        Text(title, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant); 
        if (actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel, style = MaterialTheme.typography.labelLarge) } 
    } 
}
@Composable fun TodayStripCard(i: Long, e: Long) { Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text("Aujourd'hui", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { if (i>0) Text("+${i.formatFcfa()}", color = FinoraGreen, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge); if (e>0) Text("-${e.formatFcfa()}", color = FinoraRed, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge) } } }
@Composable fun WavePendingCard(c: Int, onClick: () -> Unit) { Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = FinoraBlue.copy(alpha = 0.1f))) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(36.dp).clip(CircleShape).background(FinoraBlue), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Wallet, null, tint = Color.White, modifier = Modifier.size(18.dp)) }; Spacer(Modifier.width(16.dp)); Text("$c TRANSACTIONS WAVE EN ATTENTE", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = FinoraBlue) } } }
