package com.finora.app.features.budgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.ExperimentalMaterial3Api
import com.finora.app.core.util.formatFcfa

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetHistoryScreen(
    onNavigateBack: () -> Unit,
    viewModel: BudgetHistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Historique des budgets") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.entries.isEmpty()) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Aucun budget configuré.", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(entry.categoryName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "Limite: ${entry.budget.limitAmount.formatFcfa()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val colorGood = Color(0xFF4CAF50)
            val colorOver = Color(0xFFF44336)
            val barHeight = 32.dp
            val maxSpent = entry.periods.maxOfOrNull { it.spent }?.toFloat() ?: 1f
            val maxValue = maxOf(maxSpent, entry.budget.limitAmount.toFloat())

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight + 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                entry.periods.forEach { period ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        val ratio = (period.spent.toFloat() / maxValue).coerceIn(0.02f, 1f)
                        val limitRatio = (period.limit.toFloat() / maxValue).coerceIn(0.01f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(barHeight),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val limitY = size.height * (1f - limitRatio)
                                drawLine(
                                    color = Color.Gray.copy(alpha = 0.5f),
                                    start = Offset(0f, limitY),
                                    end = Offset(size.width, limitY),
                                    strokeWidth = 2f
                                )
                                val barTop = size.height * (1f - ratio)
                                drawRect(
                                    color = if (period.isOver) colorOver else colorGood,
                                    topLeft = Offset(size.width * 0.1f, barTop),
                                    size = Size(size.width * 0.8f, size.height - barTop)
                                )
                            }
                        }
                        Text(period.label, style = MaterialTheme.typography.labelSmall)
                        Text(
                            period.spent.formatFcfa(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (period.isOver) colorOver else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
