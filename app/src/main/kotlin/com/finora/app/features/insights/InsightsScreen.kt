package com.finora.app.features.insights

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraMarkdownParser
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.features.assistant.AssistantViewModel
import com.finora.app.features.assistant.InsightDestination
import kotlinx.coroutines.flow.collectLatest
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

@Composable
fun InsightsScreen(
    viewModel: AssistantViewModel = hiltViewModel(),
    onNavigateBack: (() -> Unit)? = null,
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToRecurringRules: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToForecast: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val trend = state.netWorthTrend
    val current = state.currentNetWorth
    val prior = trend.firstOrNull() ?: current
    val changePercent = if (prior != 0L) (current - prior).toDouble() / kotlin.math.abs(prior) * 100.0 else 0.0

    val chartAnim = remember { Animatable(0f) }
    LaunchedEffect(trend) { if (trend.isNotEmpty()) chartAnim.animateTo(1f, tween(900)) }
    LaunchedEffect(viewModel) {
        viewModel.event.collectLatest { event ->
            when (event.destination) {
                InsightDestination.TRANSACTIONS -> onNavigateToTransactions()
                InsightDestination.BUDGETS -> onNavigateToBudgets()
                InsightDestination.RECURRING_RULES -> onNavigateToRecurringRules()
                InsightDestination.GOALS -> onNavigateToGoals()
                InsightDestination.FORECAST -> onNavigateToForecast()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FinoraTopBar(title = "Analyses", onBack = onNavigateBack, modifier = Modifier.statusBarsPadding()) }
    ) { paddingValues ->
        if (state.isLoading) {
            FinoraLoading(Modifier.padding(paddingValues).padding(20.dp))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            val netWorthLabel = "Patrimoine"
            InsightCard {
                Text(netWorthLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(current.formatFcfa(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (trend.size >= 2) {
                        Text(
                            "${if (changePercent >= 0) "+" else ""}${"%.1f".format(changePercent)} %",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (changePercent >= 0) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                NetWorthSparkline(
                    points = trend,
                    animationProgress = chartAnim.value,
                    summaryLabel = netWorthLabel,
                    showAxis = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TrendCard(
                    title = "Dans 30 jours",
                    value = state.projectedNetWorth30d.formatFcfa(),
                    color = if (state.projectedNetWorth30d >= current) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative,
                    modifier = Modifier.weight(1f)
                )
                TrendCard(
                    title = "Épargne",
                    value = "${"%.0f".format(state.savingsRate30d * 100)} %",
                    color = if (state.savingsRate30d >= state.avgSavingsRate) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.warning,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                "Conseils",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.semantics { heading() }
            )
            if (state.insights.isEmpty()) {
                Text("Aucun conseil", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                state.insights.forEach { insight ->
                    RecommendationCard(
                        insight = insight,
                        actionLabel = viewModel.actionLabelFor(insight),
                        onApply = { viewModel.onApplyInsight(insight) },
                        onDismiss = { viewModel.onDismissInsight(insight) }
                    )
                }
            }
        }
    }
}

@Composable
private fun InsightCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

/** Shown instead of a chart when there are fewer than 2 points. */
@Composable
fun ChartEmpty(modifier: Modifier = Modifier) {
    Box(modifier.heightIn(min = 80.dp), contentAlignment = Alignment.Center) {
        Text(
            "Données insuffisantes",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Net-worth line. Empty state below 2 points; optional min/max axis labels;
 * text summary for TalkBack built from [summaryLabel].
 */
@Composable
fun NetWorthSparkline(
    points: List<Long>,
    animationProgress: Float,
    modifier: Modifier = Modifier,
    summaryLabel: String? = null,
    showAxis: Boolean = false
) {
    if (points.size < 2) {
        ChartEmpty(modifier)
        return
    }
    val max = points.max()
    val min = points.min()
    val range = (max - min).toDouble().coerceAtLeast(1.0)
    val areaBrush = Brush.verticalGradient(listOf(MaterialTheme.colorScheme.positive.copy(alpha = 0.2f), Color.Transparent))
    val summary = "${summaryLabel.orEmpty()} : ${points.first().formatFcfa()} → ${points.last().formatFcfa()}"
    val axisStyle = MaterialTheme.typography.labelSmall
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant

    val lineColor = MaterialTheme.colorScheme.positive
    Box(modifier.semantics { contentDescription = summary }) {
        Canvas(Modifier.matchParentSize()) {
            val width = size.width
            val height = size.height
            val path = Path()
            val areaPath = Path()
            val visible = points.take((points.size * animationProgress).toInt().coerceAtLeast(1))
            visible.forEachIndexed { index, value ->
                val x = (index.toFloat() / (points.size - 1)) * width
                val y = height - (((value - min).toDouble() / range).toFloat() * height)
                if (index == 0) {
                    path.moveTo(x, y); areaPath.moveTo(x, height); areaPath.lineTo(x, y)
                } else {
                    path.lineTo(x, y); areaPath.lineTo(x, y)
                }
                if (index == visible.lastIndex) {
                    areaPath.lineTo(x, height); areaPath.close()
                }
            }
            drawPath(areaPath, brush = areaBrush)
            drawPath(path, color = lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        if (showAxis) {
            Text(max.formatFcfa(), style = axisStyle, color = axisColor, modifier = Modifier.align(Alignment.TopEnd))
            Text(min.formatFcfa(), style = axisStyle, color = axisColor, modifier = Modifier.align(Alignment.BottomEnd))
        }
    }
}

@Composable
fun TrendCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(Modifier.padding(16.dp).semantics(mergeDescendants = true) {}) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = color)
        }
    }
}

@Composable
fun RecommendationCard(insight: Insight, actionLabel: String, onApply: () -> Unit, onDismiss: () -> Unit) {
    val urgencyColor = when (insight.urgency.lowercase()) {
        "critique" -> MaterialTheme.colorScheme.error
        "élevée" -> MaterialTheme.colorScheme.warning
        else -> MaterialTheme.colorScheme.primary
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = insight.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Badge(containerColor = urgencyColor.copy(alpha = 0.15f), contentColor = urgencyColor) {
                    Text(
                        insight.urgency.replaceFirstChar { it.uppercase() },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                FinoraMarkdownParser.parse(insight.action),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 22.sp
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Ignorer") }
                Button(
                    onClick = onApply,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = urgencyColor)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
