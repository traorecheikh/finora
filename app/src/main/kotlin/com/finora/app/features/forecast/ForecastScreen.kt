package com.finora.app.features.forecast

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.ConfidenceLevel
import com.finora.app.domain.model.ForecastPoint
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastScreen(
    viewModel: ForecastViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val formatter = DateTimeFormatter.ofPattern("dd MMM", java.util.Locale.FRENCH)
    
    // Animation State
    val chartAnim = remember { Animatable(0f) }
    LaunchedEffect(state.result) {
        if (state.result != null) {
            chartAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1500, delayMillis = 300)
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Projection 90 Jours", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { paddingValues ->
        val result = state.result
        if (result == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = FinoraBlue)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // 1. Technical Chart Card (Dematerialized)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Tendance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            
                            val weightedScore = result.points.sumOf { 
                                when (it.confidence) {
                                    ConfidenceLevel.HIGH -> 1.0
                                    ConfidenceLevel.MEDIUM -> 0.6
                                    ConfidenceLevel.LOW -> 0.2
                                }
                            } / result.points.size.toDouble()
                            
                            val confidenceDisplay = "${(weightedScore * 100).roundToInt()}%"
                            val confColor = when {
                                weightedScore > 0.7 -> FinoraGreen
                                weightedScore > 0.4 -> FinoraOrange
                                else -> FinoraRed
                            }
                            
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(6.dp).background(confColor, CircleShape))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Confiance $confidenceDisplay", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(FinoraBlue.copy(alpha = 0.1f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("EN DIRECT", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = FinoraBlue))
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    ForecastChart(
                        points = result.points,
                        animationProgress = chartAnim.value,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }

            // 2. Summary & Alerts
            SummaryCard(
                currentBalance = state.currentBalance,
                isNegativeProjected = result.isNegativeProjected,
                lowestBalance = result.lowestPoint?.projectedBalance,
                lowestDate = result.lowestPointDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(java.util.Locale.FRENCH)),
                divergenceDetected = result.divergenceDetected,
                divergencePercent = result.divergencePercent
            )

            // Confidence Explainer
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "La confiance augmente avec votre historique de transactions et la précision de vos règles récurrentes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (result.isNegativeProjected) {
                CrisisCard(
                    date = result.lowestPointDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(java.util.Locale.FRENCH)) ?: "",
                    deficit = kotlin.math.abs(result.lowestPoint?.projectedBalance ?: 0L),
                    monthlyIncome = state.monthlyIncome30d
                )

                if (result.suggestions.isNotEmpty()) {
                    Text(
                        "Actions recommandées",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        result.suggestions.forEach { suggestion ->
                            ActionableSuggestionItem(suggestion)
                        }
                    }
                }
            }

            // 3. Weekly Milestones
            Text(
                "Points de Contrôle",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            val weeklyPoints = result.points.filterIndexed { index, _ -> index % 7 == 0 }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 32.dp)) {
                weeklyPoints.forEach { point ->
                    WeeklyMilestoneItem(point = point, formatter = formatter)
                }
            }
        }
    }
}

@Composable
fun ForecastChart(
    points: List<ForecastPoint>,
    animationProgress: Float,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return

    var scrubIndex by remember { mutableStateOf<Int?>(null) }

    val maxBalance = points.maxOf { it.projectedBalance }.coerceAtLeast(100_000L)
    val rawMin = points.minOf { it.projectedBalance }
    val minBalance = if (rawMin <= 0L) rawMin else (rawMin * 0.90).toLong()
    val range = (maxBalance - minBalance).toDouble().coerceAtLeast(1.0)

    val lineColor = FinoraBlue
    val areaBrush = Brush.verticalGradient(
        colors = listOf(FinoraBlue.copy(alpha = 0.2f), Color.Transparent)
    )
    val dateFormatter = DateTimeFormatter.ofPattern("dd MMM", java.util.Locale.FRENCH)

    Box(modifier = modifier) {
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(points) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            scrubIndex = ((offset.x / size.width.toFloat()) * (points.size - 1)).roundToInt().coerceIn(0, points.size - 1)
                        },
                        onHorizontalDrag = { change, _ ->
                            scrubIndex = ((change.position.x / size.width.toFloat()) * (points.size - 1)).roundToInt().coerceIn(0, points.size - 1)
                            change.consume()
                        },
                        onDragEnd = { scrubIndex = null },
                        onDragCancel = { scrubIndex = null }
                    )
                }
        ) {
            val width = size.width
            val height = size.height

            val path = Path()
            val areaPath = Path()

            val pointsToDraw = (points.size * animationProgress).toInt().coerceAtLeast(1)
            val visiblePoints = points.take(pointsToDraw)

            visiblePoints.forEachIndexed { index, point ->
                val x = (index.toFloat() / (points.size - 1)) * width
                val y = height - ((((point.projectedBalance - minBalance).toDouble() / range).toFloat()) * height)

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
            drawPath(path = path, color = lineColor, style = Stroke(width = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))

            if (minBalance < 0L) {
                val zeroY = height - ((((0L - minBalance).toDouble() / range).toFloat()) * height)
                drawLine(
                    color = Color.Red.copy(alpha = 0.3f),
                    start = androidx.compose.ui.geometry.Offset(0f, zeroY),
                    end = androidx.compose.ui.geometry.Offset(width, zeroY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                )
            }

            val idx = scrubIndex
            if (idx != null && animationProgress >= (idx.toFloat() / points.size.coerceAtLeast(1))) {
                val scrubX = (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * width
                val point = points[idx]
                val scrubY = height - ((((point.projectedBalance - minBalance).toDouble() / range).toFloat()) * height)
                drawLine(
                    color = FinoraBlue.copy(alpha = 0.5f),
                    start = androidx.compose.ui.geometry.Offset(scrubX, 0f),
                    end = androidx.compose.ui.geometry.Offset(scrubX, height),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
                drawCircle(color = FinoraBlue, radius = 5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(scrubX, scrubY))
                drawCircle(color = Color.White, radius = 3.dp.toPx(), center = androidx.compose.ui.geometry.Offset(scrubX, scrubY))
            }
        }

        scrubIndex?.let { idx ->
            val point = points.getOrNull(idx) ?: return@let
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    "${point.date.format(dateFormatter)} · ${point.projectedBalance.formatFcfa()}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        }
    }
}

@Composable
fun ActionableSuggestionItem(suggestion: com.finora.app.domain.model.ActionableSuggestion) {
    val formatter = DateTimeFormatter.ofPattern("dd MMMM", java.util.Locale.FRENCH)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = FinoraBlue.copy(alpha = 0.05f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, FinoraBlue.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(FinoraBlue.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Search, null, tint = FinoraBlue, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    suggestion.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = FinoraBlue,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Reporter ${suggestion.ruleLabel} (${suggestion.amount.formatFcfa()})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Décaler du ${suggestion.targetDate.format(formatter)} de ${suggestion.impactDays} jours évite le pic négatif.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun CrisisCard(date: String, deficit: Long, monthlyIncome: Long) {
    val rawPercent = if (monthlyIncome > 0L) {
        (deficit.toDouble() / monthlyIncome.toDouble()) * 100.0
    } else {
        0.0
    }
    val cutPercent = when {
        deficit <= 0L -> 0
        monthlyIncome <= 0L -> 10
        rawPercent < 3.0 -> 3
        else -> rawPercent.roundToInt().coerceIn(3, 40)
    }
    val recommendation = if (monthlyIncome > 0L) {
        "Insolvabilité prévue le $date. Réduisez vos dépenses variables d'environ $cutPercent%."
    } else {
        "Insolvabilité prévue le $date. Sans revenu récent, réduisez vos dépenses et ajoutez une entrée de revenu."
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text("ALERTE LIQUIDITÉ", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.error)
                Text(recommendation, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun SummaryCard(
    currentBalance: Long,
    isNegativeProjected: Boolean,
    lowestBalance: Long?,
    lowestDate: String?,
    divergenceDetected: Boolean,
    divergencePercent: Double
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Résumé de la projection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Solde actuel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    currentBalance.formatFcfa(),
                    fontWeight = FontWeight.SemiBold,
                    color = if (currentBalance >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            if (lowestBalance != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Solde le plus bas projeté", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        lowestBalance.formatFcfa(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (lowestBalance >= 0L) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Date du plus bas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(lowestDate ?: "-", fontWeight = FontWeight.SemiBold)
                }
            }
            if (divergenceDetected) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Divergence détectée", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${"%.1f".format(divergencePercent)}%",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Le modèle est automatiquement recalibré en mode conservateur.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WeeklyMilestoneItem(point: ForecastPoint, formatter: DateTimeFormatter) {
    val balanceColor = when {
        point.projectedBalance < 0L -> MaterialTheme.colorScheme.error
        point.projectedBalance < 50_000 -> Color(0xFFF57F17) // Orange
        else -> MaterialTheme.colorScheme.primary
    }
    
    val confidenceColor = when (point.confidence) {
        ConfidenceLevel.HIGH -> Color(0xFF2E7D32) // Green
        ConfidenceLevel.MEDIUM -> Color(0xFFF57F17) // Orange
        ConfidenceLevel.LOW -> MaterialTheme.colorScheme.error
    }
    
    val confidenceLabel = when (point.confidence) {
        ConfidenceLevel.HIGH -> "Haute"
        ConfidenceLevel.MEDIUM -> "Moyenne"
        ConfidenceLevel.LOW -> "Faible"
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = point.date.format(formatter),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(confidenceColor, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Confiance $confidenceLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = point.projectedBalance.formatFcfa(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = balanceColor
            )
        }
    }
}
