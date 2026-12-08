package com.finora.app.features.budgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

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
            com.finora.app.core.ui.FinoraTopBar(title = "Historique", onBack = onNavigateBack)
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when {
                uiState.isLoading -> item { com.finora.app.core.ui.FinoraLoading() }
                uiState.entries.isEmpty() -> item {
                    com.finora.app.core.ui.FinoraEmptyState(icon = Icons.Rounded.History, title = "Aucun historique")
                }
                else -> items(uiState.entries) { entry -> BudgetHistoryCard(entry) }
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(entry.categoryName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(entry.budget.limitAmount.formatFcfaFr(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val barHeight = 80.dp
            val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            val maxValue = maxOf(entry.periods.maxOfOrNull { it.spent } ?: 0L, entry.budget.limitAmount).toFloat().coerceAtLeast(1f)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                entry.periods.forEach { period ->
                    val over = period.spent - period.limit
                    Column(
                        Modifier.weight(1f).semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val limitRatio = (period.limit.toFloat() / maxValue).coerceIn(0f, 1f)
                        val barColor = if (period.isOver) MaterialTheme.colorScheme.negative else MaterialTheme.colorScheme.positive
                        Canvas(Modifier.fillMaxWidth().height(barHeight)) {
                            val limitY = size.height * (1f - limitRatio)
                            drawLine(trackColor, Offset(0f, limitY), Offset(size.width, limitY), strokeWidth = 3f)
                            val barTop = size.height * (1f - period.barFraction)
                            val barWidth = size.width * 0.6f
                            if (period.barFraction > 0f) drawRoundRect(
                                color = barColor,
                                topLeft = Offset((size.width - barWidth) / 2f, barTop),
                                size = Size(barWidth, size.height - barTop),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(period.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            period.spent.formatFcfaFr(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (period.isOver) MaterialTheme.colorScheme.negative else MaterialTheme.colorScheme.onSurface
                        )
                        if (period.isOver) {
                            Text("+${over.formatFcfaFr()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.negative)
                        }
                    }
                }
            }
        }
    }
}
