package com.finora.app.features.budgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.SectionHeading
import com.finora.app.features.flow.ThinProgressBar
import com.finora.app.features.flow.progressLabel
import com.finora.app.ui.theme.FinoraSpacing

/** Past periods of each budget: one line per period, spent out of the limit. */
@Composable
fun BudgetHistoryScreen(
    onNavigateBack: () -> Unit,
    viewModel: BudgetHistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FinoraTopBar(title = "Historique", onBack = onNavigateBack) }
    ) { padding ->
        when {
            uiState.isLoading -> FinoraLoading(Modifier.padding(padding))
            uiState.entries.isEmpty() -> FinoraEmptyState(icon = Icons.Rounded.History, title = "Aucun historique", modifier = Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = FinoraSpacing.m, end = FinoraSpacing.m, bottom = FinoraSpacing.xl),
            ) {
                items(uiState.entries) { entry -> HistoryEntry(entry) }
            }
        }
    }
}

@Composable
private fun HistoryEntry(entry: BudgetHistoryEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
        SectionHeading(entry.categoryName)
        entry.periods.forEach { period ->
            Column(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)
            ) {
                Row {
                    Text(period.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    if (period.isOver) FinoraTag("Dépassé", tone = FinoraTone.Negative)
                }
                ThinProgressBar(if (period.limit > 0L) period.spent.toFloat() / period.limit else 0f, over = period.isOver)
                Text(
                    progressLabel(period.spent, period.limit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
