package com.finora.app.features.forecast

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.ActionableSuggestion
import com.finora.app.domain.model.ConfidenceLevel
import com.finora.app.domain.model.ForecastPoint
import com.finora.app.features.insights.ChartEmpty
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)
private val longDate = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)

@Composable
fun ForecastScreen(
    viewModel: ForecastViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()

    val chartAnim = remember { Animatable(0f) }
    LaunchedEffect(state.result) {
        if (state.result != null) chartAnim.animateTo(1f, tween(durationMillis = 900))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FinoraTopBar(title = "Prévisions", onBack = onNavigateBack, modifier = Modifier.statusBarsPadding()) }
    ) { paddingValues ->
        val result = state.result
        if (result == null) {
            FinoraLoading(Modifier.padding(paddingValues).padding(20.dp))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            val heading = "Solde prévu"
            ForecastCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(heading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    if (result.points.isNotEmpty()) {
                        val score = result.points.sumOf {
                            when (it.confidence) {
                                ConfidenceLevel.HIGH -> 1.0
                                ConfidenceLevel.MEDIUM -> 0.6
                                ConfidenceLevel.LOW -> 0.2
                            }
                        } / result.points.size
                        Text(
                            "Fiabilité ${(score * 100).roundToInt()} %",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                ForecastChart(
                    points = result.points,
                    summaryLabel = heading,
                    animationProgress = chartAnim.value,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp)
                )
            }

            ForecastCard {
                SummaryRow("Solde actuel", state.currentBalance.formatFcfa(), state.currentBalance < 0L)
                result.lowestPoint?.let { low ->
                    Spacer(Modifier.height(8.dp))
                    SummaryRow(
                        "Plus bas",
                        "${low.projectedBalance.formatFcfa()} · ${low.date.format(shortDate)}",
                        low.projectedBalance < 0L
                    )
                }
            }

            if (result.isNegativeProjected) {
                CrisisCard(
                    date = result.lowestPointDate?.format(longDate).orEmpty(),
                    deficit = kotlin.math.abs(result.lowestPoint?.projectedBalance ?: 0L),
                    monthlyIncome = state.monthlyIncome30d
                )
                if (result.suggestions.isNotEmpty()) {
                    SectionHeading("À faire")
                    result.suggestions.forEach { SuggestionItem(it) }
                }
            }

            val weekly = result.points.filterIndexed { index, _ -> index % 7 == 0 }
            if (weekly.isNotEmpty()) {
                SectionHeading("Par semaine")
                weekly.forEach { WeeklyRow(it) }
            }
        }
    }
}

@Composable
private fun ForecastCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun SummaryRow(label: String, value: String, negative: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            fontWeight = FontWeight.SemiBold,
            color = if (negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Projected balance line. Answers "how will my balance evolve?".
 * Shows min/max axis labels, first/last dates, a zero line when the balance dips below 0,
 * and exposes a text summary to TalkBack.
 */
@Composable
fun ForecastChart(
    points: List<ForecastPoint>,
    summaryLabel: String,
    animationProgress: Float,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) {
        ChartEmpty(modifier)
        return
    }

    var scrubIndex by remember { mutableStateOf<Int?>(null) }

    val rawMax = points.maxOf { it.projectedBalance }
    val rawMin = points.minOf { it.projectedBalance }
    // Keep 0 visible so the reader can judge the distance to an empty account.
    val maxBalance = maxOf(rawMax, 0L)
    val minBalance = minOf(rawMin, 0L)
    val range = (maxBalance - minBalance).toDouble().coerceAtLeast(1.0)

    val lineColor = MaterialTheme.colorScheme.primary
    val areaBrush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.2f), Color.Transparent))
    val zeroColor = MaterialTheme.colorScheme.error
    val axisStyle = MaterialTheme.typography.labelSmall
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant

    val first = points.first()
    val last = points.last()
    val summary = "$summaryLabel : ${first.projectedBalance.formatFcfa()} → ${last.projectedBalance.formatFcfa()} " +
        "(${rawMin.formatFcfa()} – ${rawMax.formatFcfa()})"

    Column(modifier.semantics(mergeDescendants = true) { contentDescription = summary }) {
        Box(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 160.dp)) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(points) {
                        fun indexAt(x: Float) =
                            ((x / size.width.toFloat()) * (points.size - 1)).roundToInt().coerceIn(0, points.size - 1)
                        detectHorizontalDragGestures(
                            onDragStart = { scrubIndex = indexAt(it.x) },
                            onHorizontalDrag = { change, _ ->
                                scrubIndex = indexAt(change.position.x)
                                change.consume()
                            },
                            onDragEnd = { scrubIndex = null },
                            onDragCancel = { scrubIndex = null }
                        )
                    }
            ) {
                val width = size.width
                val height = size.height
                fun yOf(v: Long) = height - (((v - minBalance).toDouble() / range).toFloat() * height)
                fun xOf(i: Int) = (i.toFloat() / (points.size - 1)) * width

                val path = Path()
                val areaPath = Path()
                val visible = points.take((points.size * animationProgress).toInt().coerceAtLeast(1))
                visible.forEachIndexed { index, point ->
                    val x = xOf(index)
                    val y = yOf(point.projectedBalance)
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

                if (minBalance < 0L) {
                    val zeroY = yOf(0L)
                    drawLine(
                        color = zeroColor.copy(alpha = 0.5f),
                        start = Offset(0f, zeroY),
                        end = Offset(width, zeroY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                    )
                }

                scrubIndex?.let { idx ->
                    val x = xOf(idx)
                    val y = yOf(points[idx].projectedBalance)
                    drawLine(lineColor.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, height), strokeWidth = 1.dp.toPx())
                    drawCircle(lineColor, radius = 5.dp.toPx(), center = Offset(x, y))
                }
            }

            Text(maxBalance.formatFcfa(), style = axisStyle, color = axisColor, modifier = Modifier.align(Alignment.TopStart))
            Text(minBalance.formatFcfa(), style = axisStyle, color = axisColor, modifier = Modifier.align(Alignment.BottomStart))

            scrubIndex?.let { idx ->
                val point = points.getOrNull(idx) ?: return@let
                Text(
                    "${point.date.format(shortDate)} · ${point.projectedBalance.formatFcfa()}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(first.date.format(shortDate), style = axisStyle, color = axisColor)
            Text(last.date.format(shortDate), style = axisStyle, color = axisColor)
        }
    }
}

@Composable
private fun SuggestionItem(suggestion: ActionableSuggestion) {
    ForecastCard {
        Text(suggestion.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            "Reporter ${suggestion.ruleLabel} (${suggestion.amount.formatFcfa()})",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Décaler de ${suggestion.impactDays} jours",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CrisisCard(date: String, deficit: Long, monthlyIncome: Long) {
    val cutPercent = when {
        deficit <= 0L || monthlyIncome <= 0L -> 0
        else -> ((deficit.toDouble() / monthlyIncome) * 100).roundToInt().coerceIn(3, 40)
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    "Solde négatif le $date",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    if (cutPercent > 0) "Réduisez vos dépenses de $cutPercent %" else "Ajoutez un revenu",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun WeeklyRow(point: ForecastPoint) {
    val (confColor, confLabel) = when (point.confidence) {
        ConfidenceLevel.HIGH -> MaterialTheme.colorScheme.positive to "Fiable"
        ConfidenceLevel.MEDIUM -> MaterialTheme.colorScheme.warning to "Probable"
        ConfidenceLevel.LOW -> MaterialTheme.colorScheme.negative to "Incertain"
    }
    ForecastCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(point.date.format(shortDate), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(confColor, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(confLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                point.projectedBalance.formatFcfa(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (point.projectedBalance < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
