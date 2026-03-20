package com.finora.app.features.budgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.util.formatFcfa
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraRed
import com.finora.app.ui.theme.FinoraOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetHistoryScreen(
    onNavigateBack: () -> Unit,
    viewModel: BudgetHistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Historique des Budgets", fontWeight = FontWeight.Bold) },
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
            if (uiState.entries.isEmpty()) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Aucun historique disponible.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(uiState.entries) { entry ->
                BudgetHistoryCard(entry)
            }
        }
    }
}

@Composable
private fun BudgetHistoryCard(entry: BudgetHistoryEntry) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column {
                Text(entry.categoryName.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black), color = FinoraBlue)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Limite: ${entry.budget.limitAmount.formatFcfa()}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            val colorGoodStart = FinoraGreen
            val colorGoodEnd = FinoraGreen.copy(alpha = 0.5f)
            val colorOverStart = FinoraRed
            val colorOverEnd = FinoraOrange
            
            val barHeight = 80.dp
            val maxSpent = entry.periods.maxOfOrNull { it.spent }?.toFloat() ?: 1f
            val maxValue = maxOf(maxSpent, entry.budget.limitAmount.toFloat())

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight + 30.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                entry.periods.forEach { period ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        val ratio = (period.spent.toFloat() / maxValue).coerceIn(0.05f, 1f)
                        val limitRatio = (period.limit.toFloat() / maxValue).coerceIn(0.01f, 1f)
                        val limitColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(barHeight),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val limitY = size.height * (1f - limitRatio)
                                // Draw limit line
                                drawLine(
                                    color = limitColor,
                                    start = Offset(0f, limitY),
                                    end = Offset(size.width, limitY),
                                    strokeWidth = 3f,
                                )
                                
                                val barTop = size.height * (1f - ratio)
                                val brush = Brush.verticalGradient(
                                    colors = if (period.isOver) listOf(colorOverStart, colorOverEnd) else listOf(colorGoodStart, colorGoodEnd)
                                )
                                
                                val barWidth = size.width * 0.6f
                                val startX = (size.width - barWidth) / 2f
                                
                                drawRoundRect(
                                    brush = brush,
                                    topLeft = Offset(startX, barTop),
                                    size = Size(barWidth, size.height - barTop),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(period.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            period.spent.formatFcfa(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                            color = if (period.isOver) FinoraRed else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
