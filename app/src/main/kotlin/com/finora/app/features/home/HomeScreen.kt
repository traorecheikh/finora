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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.Canvas
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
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
    onNavigateToAssistant: (String?) -> Unit = {},
    onNavigateToDebts: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    var balanceVisible by remember { mutableStateOf(state.isBalanceVisible) }
    val scrollState = rememberLazyListState()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val headerAlpha by animateFloatAsState(if (scrollState.firstVisibleItemIndex > 0) 0f else 1f, label = "Alpha")
    LaunchedEffect(state.isBalanceVisible) { balanceVisible = state.isBalanceVisible }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        val weeklyReviewData = state.weeklyReviewData
        if (state.showWeeklyReview && weeklyReviewData != null) {
            WeeklyReviewSheet(
                data = weeklyReviewData,
                onDismiss = { viewModel.dismissWeeklyReview() },
                onAdjustBudgets = { onNavigateToSettings() }
            )
        }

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

                val prediction = state.salaryPrediction
                if (prediction != null) {
                    item { SalaryPredictionCard(prediction) }
                }

                // 2. Main Balance & Safe to Spend
                item { 
                    BalanceCard(
                        balance = state.balance, 
                        trend = state.netWorthTrend, 
                        savingsRate = state.savingsRate,
                        isVisible = balanceVisible,
                        onToggleVisibility = { 
                            if (state.hapticFeedbackEnabled) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            val next = !balanceVisible
                            balanceVisible = next
                            viewModel.setBalanceVisibility(next)
                        }
                    ) 
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        SafeToSpendCard(
                            amount = state.safeToSpendToday,
                            isVisible = balanceVisible,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "AUTONOMIE FINANCIÈRE",
                            value = if (state.isRunwayCapped) "${state.runwayDays}+ jours" else "${state.runwayDays} jours",
                            Icons.AutoMirrored.Rounded.TrendingUp,
                            FinoraOrange,
                            isVisible = balanceVisible,
                            infoText = "Estimation de vos jours de couverture au rythme actuel, en tenant compte des tendances récentes et des engagements récurrents.",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 3. Budget status strip
                if (state.budgetStatuses.isNotEmpty()) {
                    item { BudgetStatusStrip(state.budgetStatuses) }
                }

                // 4. Proactive Assistant Nudge
                val tip = state.coPilotTip
                if (tip != null) {
                    item { IntelligenceTipCard(tip) { onNavigateToAssistant(tip) } }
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

                // 5b. Debts shortcut
                item {
                    SectionHeader("MES ENGAGEMENTS", "Gérer", onNavigateToDebts)
                    DebtSummaryCard(
                        totalIOwe = state.totalIOwe,
                        totalOwedToMe = state.totalOwedToMe,
                        progress = state.overallDebtProgress,
                        nextPaymentDate = state.nextDebtPaymentDate,
                        nextPaymentAmount = state.nextDebtPaymentAmount,
                        isVisible = balanceVisible,
                        onClick = onNavigateToDebts
                    )
                }

                // 6. Intelligent Alerts
                if (state.insights.isNotEmpty()) {
                    item {
                        SectionHeader("ALERTES INTELLIGENTES")
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.insights.take(3).forEach { insight ->
                                InsightCard(insight) { onNavigateToAssistant(insight.action) }
                            }
                        }
                    }
                }

                // 7. Detailed Health Score (RE-ADDED FULL DEPTH)
                val healthScore = state.healthScore
                if (healthScore != null) {
                    item {
                        SectionHeader(
                            title = "SANTÉ FINANCIÈRE",
                            actionLabel = "Rapport",
                            onAction = {
                                onNavigateToAssistant("Analyse mon score de stabilité financière de ${healthScore.value}/100 et donne-moi un rapport détaillé.")
                            }
                        )
                        HealthScoreSection(healthScore, state.healthScoreHistory)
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
private fun InsightCard(insight: com.finora.app.domain.usecase.insight.Insight, onClick: () -> Unit) {
    val (accentColor, bgColor) = when (insight.urgency.lowercase()) {
        "critique" -> FinoraRed to FinoraRed.copy(alpha = 0.06f)
        "élevée" -> FinoraOrange to FinoraOrange.copy(alpha = 0.06f)
        "positive", "aucune" -> FinoraGreen to FinoraGreen.copy(alpha = 0.06f)
        else -> FinoraBlue to FinoraBlue.copy(alpha = 0.06f)
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, accentColor.copy(alpha = 0.15f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(8.dp).clip(CircleShape).background(accentColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(insight.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Text(insight.action, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun DebtSummaryCard(
    totalIOwe: Long,
    totalOwedToMe: Long,
    progress: Float,
    nextPaymentDate: java.time.LocalDate?,
    nextPaymentAmount: Long,
    isVisible: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            com.finora.app.core.ui.FinoraDualRing(
                progress = progress,
                timeProgress = null,
                size = 70.dp,
                strokeWidth = 7.dp,
                progressColor = if (totalIOwe > totalOwedToMe) FinoraRed else FinoraGreen
            )
            
            Spacer(modifier = Modifier.width(20.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("À REMBOURSER", style = MaterialTheme.typography.labelSmall, color = FinoraRed)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isVisible) totalIOwe.formatFcfa() else "••••••", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("À RÉCUPÉRER", style = MaterialTheme.typography.labelSmall, color = FinoraGreen)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isVisible) totalOwedToMe.formatFcfa() else "••••••", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
                
                if (nextPaymentDate != null && totalIOwe > 0) {
                    Spacer(Modifier.height(8.dp))
                    val daysUntil = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), nextPaymentDate)
                    val dateLabel = when {
                        daysUntil < 0 -> "En retard"
                        daysUntil == 0L -> "Aujourd'hui"
                        daysUntil == 1L -> "Demain"
                        else -> "le ${nextPaymentDate.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM"))}"
                    }
                    Text(
                        "Prochain : ${if (isVisible) nextPaymentAmount.formatFcfa() else "•••"} $dateLabel",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
        }
    }
}

@Composable
fun HealthScoreSection(score: HealthScore, history: List<HealthScoreHistory> = emptyList()) {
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

            if (history.size >= 3) {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Historique", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${history.first().score} → ${history.last().score}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = progressColor)
                }
                Spacer(Modifier.height(8.dp))
                Canvas(modifier = Modifier.fillMaxWidth().height(40.dp)) {
                    val scores = history.map { it.score.toDouble() }
                    val max = (scores.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                    val min = scores.minOrNull() ?: 0.0
                    val range = (max - min).coerceAtLeast(1.0)
                    val path = Path()
                    scores.forEachIndexed { i, s ->
                        val x = i.toFloat() / (scores.size - 1) * size.width
                        val y = size.height - (((s - min) / range).toFloat() * size.height)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, progressColor, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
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
                val max = values.maxOrNull()?.toDouble() ?: 1.0
                val min = values.minOrNull()?.toDouble() ?: 0.0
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
            Text(goal.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@Composable fun IntelligenceTipCard(t: String, onClick: () -> Unit) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Card(
        Modifier.fillMaxWidth().clickable {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            onClick()
        },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = FinoraBlue),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("CONSEIL DE L'ASSISTANT", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black), color = Color.White.copy(alpha = 0.6f))
                Text(t, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Color.White)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = 0.4f))
        }
    }
}
@Composable
fun BalanceCard(
    balance: Long,
    trend: List<Long>,
    savingsRate: Double,
    isVisible: Boolean,
    onToggleVisibility: () -> Unit
) {
    var isFlipped by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "cardFlip"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(182.dp)
    ) {
        // Front face
        Card(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                rotationY = rotation
                cameraDistance = 12f * density
                alpha = if (rotation < 90f) 1f else 0f
            },
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(FinoraBlue, Color(0xFF1B6FD9), Color(0xFF47A3FF))
                        )
                    )
            ) {
                Column(Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("SOLDE TOTAL", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp), color = Color.White.copy(alpha = 0.5f))
                        IconButton(
                            onClick = onToggleVisibility,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                if (isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFCFB97C))
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                                color = Color(0xFFB09B5C).copy(alpha = 0.7f)
                            )
                        }
                        Text(
                            "FINORA BANK",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (isVisible) "5339 19** **** 01${(balance % 100).toString().padStart(2, '0')}" else "•••• •••• •••• ••••",
                        style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    Text(
                        if (isVisible) balance.formatFcfa() else "•••••••• FCFA",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Finora Mastercard", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.45f))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFFFF5F00).copy(alpha = 0.9f)))
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFFEB001B).copy(alpha = 0.9f)))
                        }
                    }
                }
            }
        }
        // Back face
        Card(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                rotationY = rotation - 180f
                cameraDistance = 12f * density
                alpha = if (rotation >= 90f) 1f else 0f
            },
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF124A9A), Color(0xFF0F2F63))))) {
                Column(Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    val trendDelta = if (trend.size >= 2) trend.last() - trend.first() else 0L
                    val trendColor = if (trendDelta >= 0) FinoraGreen else FinoraRed
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("TENDANCE 30J", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp), color = Color.White.copy(alpha = 0.5f))
                        Text(
                            if (isVisible) (if (trendDelta >= 0) "+" else "") + trendDelta.formatFcfa() else "••••••",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = trendColor
                        )
                    }
                    if (trend.size >= 2) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                            val path = Path()
                            val max = trend.max().toDouble()
                            val min = trend.min().toDouble()
                            val range = (max - min).coerceAtLeast(1.0)
                            trend.forEachIndexed { i, v ->
                                val x = i.toFloat() / (trend.size - 1) * size.width
                                val y = size.height - (((v.toDouble() - min) / range).toFloat() * size.height)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, trendColor, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                        }
                    }
                    Text(
                        "Épargne ce mois : ${"%.0f".format(savingsRate * 100)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}


@Composable
fun BudgetStatusStrip(statuses: List<BudgetStatus>) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        statuses.forEach { bs ->
            val progress = (bs.spent.toFloat() / bs.effectiveLimit.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1.5f)
            val displayProgress = progress.coerceAtMost(1f)
            val color = when {
                bs.isOverBudget -> FinoraRed
                progress > 0.8f -> FinoraOrange
                else -> FinoraGreen
            }
            val label = if (bs.budget.scope == BudgetScope.GLOBAL) "Global" else "Catégorie"
            Card(
                modifier = Modifier.width(88.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (bs.isOverBudget) FinoraRed.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                        CircularProgressIndicator(
                            progress = { displayProgress },
                            color = color,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeWidth = 4.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                        Text(
                            "${(displayProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = color
                        )
                    }
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
@Composable
fun SafeToSpendCard(amount: Long, isVisible: Boolean, modifier: Modifier = Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("DISPONIBLE AUJOURD'HUI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (isVisible) amount.formatFcfa() else "••••••",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = if (amount > 0) FinoraGreen else FinoraRed
            )
            Text("jusqu'à minuit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    color: Color,
    isVisible: Boolean,
    infoText: String,
    modifier: Modifier = Modifier
) {
    var showInfo by remember { mutableStateOf(false) }
    Card(
        modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                IconButton(onClick = { showInfo = true }, modifier = Modifier.size(20.dp)) {
                    Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (isVisible) value else "••••••", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("OK") } },
            title = { Text(title) },
            text = { Text(infoText) }
        )
    }
}
@Composable fun TechnicalActionCard(t: String, s: String, i: ImageVector, onClick: () -> Unit) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Card(
        Modifier.fillMaxWidth().clickable {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            onClick()
        },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(CircleShape).background(FinoraBlue.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) { Icon(i, null, tint = FinoraBlue) }; Spacer(Modifier.width(16.dp)); Column { Text(t, fontWeight = FontWeight.ExtraBold); Text(s, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } }
@Composable fun SectionHeader(title: String, actionLabel: String? = null, onAction: () -> Unit = {}) { 
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { 
        Text(title, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant); 
        if (actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel, style = MaterialTheme.typography.labelLarge) } 
    } 
}
@Composable fun TodayStripCard(i: Long, e: Long) { Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text("Aujourd'hui", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { if (i>0) Text("+${i.formatFcfa()}", color = FinoraGreen, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge); if (e>0) Text("-${e.formatFcfa()}", color = FinoraRed, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge) } } }
@Composable fun WavePendingCard(c: Int, onClick: () -> Unit) { Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = FinoraBlue.copy(alpha = 0.1f))) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(36.dp).clip(CircleShape).background(FinoraBlue), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Wallet, null, tint = Color.White, modifier = Modifier.size(18.dp)) }; Spacer(Modifier.width(16.dp)); Text("$c TRANSACTIONS WAVE EN ATTENTE", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = FinoraBlue) } } }

@Composable 
fun SalaryPredictionCard(prediction: com.finora.app.domain.usecase.forecast.SalaryPrediction) { 
    Card(
        Modifier.fillMaxWidth(), 
        shape = RoundedCornerShape(20.dp), 
        colors = CardDefaults.cardColors(containerColor = FinoraGreen.copy(alpha = 0.1f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, FinoraGreen.copy(alpha = 0.2f))
    ) { 
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { 
            Box(Modifier.size(36.dp).clip(CircleShape).background(FinoraGreen), contentAlignment = Alignment.Center) { 
                Icon(Icons.Rounded.Payments, null, tint = Color.White, modifier = Modifier.size(18.dp)) 
            }; 
            Spacer(Modifier.width(16.dp)); 
            Column {
                val dayLabel = if (prediction.daysUntil <= 0L) "aujourd'hui" else "dans ${prediction.daysUntil} jours"
                Text(
                    "Salaire estimé $dayLabel", 
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), 
                    color = FinoraGreen
                )
                Text(
                    prediction.amount.formatFcfa(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                    color = FinoraGreen
                )
            }
        } 
    } 
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyReviewSheet(
    data: WeeklyReviewData,
    onDismiss: () -> Unit,
    onAdjustBudgets: () -> Unit
) {
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Bilan de la Semaine") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(FinoraGreen.copy(alpha = 0.1f)).padding(16.dp)
            ) {
                Text("Revenus", style = MaterialTheme.typography.labelSmall, color = FinoraGreen)
                Text(data.weekIncome.formatFcfa(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = FinoraGreen)
            }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(FinoraRed.copy(alpha = 0.1f)).padding(16.dp)
            ) {
                Text("Dépenses", style = MaterialTheme.typography.labelSmall, color = FinoraRed)
                Text(data.weekExpense.formatFcfa(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = FinoraRed)
            }
        }
        Spacer(Modifier.height(12.dp))
        val rateColor = if (data.savingsRate >= 0.2) FinoraGreen else if (data.savingsRate >= 0) FinoraOrange else FinoraRed
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(rateColor.copy(alpha = 0.08f)).padding(12.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically
        ) {
            Text("Taux d'épargne", style = MaterialTheme.typography.labelMedium)
            Text("${"%.0f".format(data.savingsRate * 100)}%", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = rateColor)
        }
        if (data.topMerchants.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("TOP DÉPENSES", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            data.topMerchants.forEach { (merchant, amount) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
                    Text(merchant, style = MaterialTheme.typography.bodyMedium)
                    Text(amount.formatFcfa(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Tout va bien") }
            FinoraButton(onClick = { onAdjustBudgets(); onDismiss() }, text = "Ajuster", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
    }
}
