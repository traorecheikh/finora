package com.finora.app.features.forecast

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.ConfidenceLevel
import com.finora.app.domain.model.ForecastPoint
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Paint
import android.graphics.Typeface
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastScreen(
    viewModel: ForecastViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val formatter = DateTimeFormatter.ofPattern("dd MMM")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Analyse de Liquidité", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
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
            // 1. Technical Chart Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Projection 90 Jours", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val highConfidenceRatio = result.points.count { it.confidence == ConfidenceLevel.HIGH }.toFloat() / result.points.size
                            val confidenceDisplay = "${"%.0f".format(highConfidenceRatio * 100)}%"
                            val confColor = if (highConfidenceRatio > 0.6f) FinoraGreen else FinoraOrange
                            Text("Indice de Confiance: $confidenceDisplay", style = MaterialTheme.typography.bodySmall, color = confColor)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("LIVE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    ForecastChart(
                        points = result.points,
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
                lowestDate = result.lowestPointDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                divergenceDetected = result.divergenceDetected,
                divergencePercent = result.divergencePercent
            )

            if (result.isNegativeProjected) {
                CrisisCard(
                    date = result.lowestPointDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) ?: "",
                    deficit = kotlin.math.abs(result.lowestPoint?.projectedBalance ?: 0.0),
                    monthlyIncome = state.currentBalance
                )
            }

            // 3. Weekly Milestones
            Text(
                "Points de Contrôle Hebdomadaires",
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
fun ForecastChart(points: List<ForecastPoint>, modifier: Modifier = Modifier) {
    if (points.isEmpty()) return
    
    val maxBalance = points.maxOf { it.projectedBalance }.coerceAtLeast(100000.0)
    val minBalance = points.minOf { it.projectedBalance }.coerceAtMost(0.0)
    val range = maxBalance - minBalance
    
    val lineColor = FinoraBlue
    val areaColor = FinoraBlue.copy(alpha = 0.05f)

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        
        val path = Path()
        val bandPath = Path()
        
        points.forEachIndexed { index, point ->
            val bandWidth = when (point.confidence) {
                ConfidenceLevel.HIGH -> 0.05f
                ConfidenceLevel.MEDIUM -> 0.12f
                ConfidenceLevel.LOW -> 0.20f
            }
            val x = (index.toFloat() / (points.size - 1)) * width
            val yCenter = height - (((point.projectedBalance - minBalance) / range).toFloat() * height)
            val yUpper = (yCenter - bandWidth * height).coerceAtLeast(0f)
            val yLower = (yCenter + bandWidth * height).coerceAtMost(height)

            if (index == 0) {
                path.moveTo(x, yCenter)
                bandPath.moveTo(x, yUpper)
            } else {
                path.lineTo(x, yCenter)
                bandPath.lineTo(x, yUpper)
            }
            
            if (index == points.size - 1) {
                (points.size - 1 downTo 0).forEach { i2 ->
                    val bw = when (points[i2].confidence) {
                        ConfidenceLevel.HIGH -> 0.05f
                        ConfidenceLevel.MEDIUM -> 0.12f
                        ConfidenceLevel.LOW -> 0.20f
                    }
                    val x2 = (i2.toFloat() / (points.size - 1)) * width
                    val yC2 = height - (((points[i2].projectedBalance - minBalance) / range).toFloat() * height)
                    bandPath.lineTo(x2, (yC2 + bw * height).coerceAtMost(height))
                }
                bandPath.close()
            }
        }
        
        drawPath(bandPath, color = lineColor.copy(alpha = 0.08f))
        drawPath(path, color = lineColor, style = Stroke(width = 3.dp.toPx()))
        
        // Draw Zero Line if applicable
        if (minBalance < 0) {
            val zeroY = height - (((0 - minBalance) / range).toFloat() * height)
            drawLine(
                color = Color.Red.copy(alpha = 0.3f),
                start = androidx.compose.ui.geometry.Offset(0f, zeroY),
                end = androidx.compose.ui.geometry.Offset(width, zeroY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            )
        }
    }
}

@Composable
fun CrisisCard(date: String, deficit: Double, monthlyIncome: Double) {
    val cutPercent = if (monthlyIncome > 0) ((deficit / monthlyIncome) * 100).toInt().coerceIn(5, 50) else 15
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text("ALERTE LIQUIDITÉ", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.error)
                Text("Insolvabilité prévue le $date. Réduisez vos dépenses variables de ${cutPercent}% immédiatement.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun SummaryCard(
    currentBalance: Double,
    isNegativeProjected: Boolean,
    lowestBalance: Double?,
    lowestDate: String?,
    divergenceDetected: Boolean,
    divergencePercent: Double
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Résumé de la projection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Solde actuel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    currentBalance.formatFcfa(),
                    fontWeight = FontWeight.SemiBold,
                    color = if (currentBalance >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            if (lowestBalance != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Solde le plus bas projeté", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        lowestBalance.formatFcfa(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (lowestBalance >= 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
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
                OutlinedButton(
                    onClick = { /* TODO: recalibrate */ },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Recalibrer le modèle", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun WeeklyMilestoneItem(point: ForecastPoint, formatter: DateTimeFormatter) {
    val balanceColor = when {
        point.projectedBalance < 0 -> MaterialTheme.colorScheme.error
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
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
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
