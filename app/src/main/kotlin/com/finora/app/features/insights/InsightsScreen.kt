package com.finora.app.features.insights

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraMarkdownParser
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(
    viewModel: com.finora.app.features.assistant.AssistantViewModel = hiltViewModel(),
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToRecurringRules: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToForecast: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val insights = state.insights
    
    val currentBalance = state.currentNetWorth
    val priorBalance = if (state.netWorthTrend.size >= 30) state.netWorthTrend.first() else currentBalance
    val netWorthChangePercent = if (priorBalance != 0L) ((currentBalance - priorBalance).toDouble() / kotlin.math.abs(priorBalance).toDouble()) * 100.0 else 0.0

    // Animation State
    val chartAnim = remember { Animatable(0f) }
    LaunchedEffect(state.netWorthTrend) {
        if (state.netWorthTrend.isNotEmpty()) {
            chartAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1500, delayMillis = 100)
            )
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.event.collectLatest { event ->
            when (event.destination) {
                com.finora.app.features.assistant.InsightDestination.TRANSACTIONS -> onNavigateToTransactions()
                com.finora.app.features.assistant.InsightDestination.BUDGETS -> onNavigateToBudgets()
                com.finora.app.features.assistant.InsightDestination.RECURRING_RULES -> onNavigateToRecurringRules()
                com.finora.app.features.assistant.InsightDestination.GOALS -> onNavigateToGoals()
                com.finora.app.features.assistant.InsightDestination.FORECAST -> onNavigateToForecast()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "Intelligence Financière", 
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    ) 
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text("VALEUR NETTE (PROJECTION 30J)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        state.projectedNetWorth30d.formatFcfa(),
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = if (state.projectedNetWorth30d >= state.currentNetWorth) FinoraGreen else FinoraRed
                    )
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    NetWorthSparkline(
                        points = state.netWorthTrend,
                        animationProgress = chartAnim.value,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TrendCard(
                    title = "Patrimoine",
                    value = "${if (netWorthChangePercent >= 0) "+" else ""}${"%.1f".format(netWorthChangePercent)}%",
                    subtitle = "vs mois dernier",
                    color = if (netWorthChangePercent >= 0) FinoraGreen else FinoraRed,
                    modifier = Modifier.weight(1f)
                )
                TrendCard(
                    title = "Épargne",
                    value = "${"%.1f".format(state.savingsRate30d * 100)}%",
                    subtitle = "Moy. historique: ${"%.1f".format(state.avgSavingsRate * 100)}%",
                    color = if (state.savingsRate30d >= state.avgSavingsRate) FinoraGreen else FinoraOrange,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                "Signaux & Recommandations",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            if (insights.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Aucun signal prioritaire pour le moment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                insights.forEach { insight ->
                    RecommendationCard(
                        insight = insight,
                        actionLabel = viewModel.actionLabelFor(insight),
                        onApply = { viewModel.onApplyInsight(insight) },
                        onDismiss = { viewModel.onDismissInsight(insight) }
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}

@Composable
fun NetWorthSparkline(
    points: List<Long>,
    animationProgress: Float,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return
    val areaBrush = Brush.verticalGradient(colors = listOf(FinoraGreen.copy(alpha = 0.2f), Color.Transparent))
    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val path = Path()
        val areaPath = Path()
        val max = points.maxOrNull() ?: 0L
        val min = points.minOrNull() ?: 0L
        val range = (max - min).toDouble().coerceAtLeast(1.0)
        val pointsToDraw = (points.size * animationProgress).toInt().coerceAtLeast(1)
        val visiblePoints = points.take(pointsToDraw)
        visiblePoints.forEachIndexed { index, value ->
            val x = (index.toFloat() / (points.size - 1).coerceAtLeast(1)) * width
            val y = height - ((((value - min).toDouble() / range).toFloat()) * height)
            if (index == 0) {
                path.moveTo(x, y)
                areaPath.moveTo(x, height)
                areaPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                areaPath.lineTo(x, y)
            }
            if (index == visiblePoints.size - 1) {
                areaPath.lineTo(x, height)
                areaPath.close()
            }
        }
        drawPath(path = areaPath, brush = areaBrush)
        drawPath(path = path, color = FinoraGreen, style = Stroke(width = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

@Composable
fun TrendCard(title: String, value: String, subtitle: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(modifier = Modifier.size(32.dp).clip(CircleShape).background(color.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun RecommendationCard(insight: Insight, actionLabel: String, onApply: () -> Unit, onDismiss: () -> Unit) {
    val urgencyColor = when (insight.urgency.lowercase()) {
        "critique" -> MaterialTheme.colorScheme.error
        "élevée" -> FinoraOrange
        else -> FinoraBlue
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = insight.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Badge(containerColor = urgencyColor.copy(alpha = 0.15f), contentColor = urgencyColor) {
                    Text(text = insight.urgency.uppercase(), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = FinoraMarkdownParser.parse(insight.action), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 22.sp)
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Ignorer", fontSize = 12.sp)
                }
                Button(
                    onClick = onApply, 
                    modifier = Modifier.weight(1.5f), 
                    shape = RoundedCornerShape(12.dp), 
                    colors = ButtonDefaults.buttonColors(containerColor = urgencyColor)
                ) {
                    Text(actionLabel.uppercase(), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold))
                }
            }
        }
    }
}
