package com.finora.app.features.budgets

import com.finora.app.core.ui.FinoraGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.SectionHeading
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.features.goals.AmountOfTarget
import com.finora.app.features.goals.percentLabel
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.tabular

/** Past periods of each budget: one line per period, spent out of the limit. */
@Composable
fun BudgetHistoryScreen(
    onNavigateBack: () -> Unit,
    viewModel: BudgetHistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        topBar = { FinoraTopBar(title = "Historique des budgets", onBack = onNavigateBack) }
    ) { padding ->
        when {
            uiState.isLoading -> FinoraLoading(Modifier.padding(padding))
            uiState.entries.isEmpty() -> FinoraEmptyState(
                accent = 0,
                icon = Icons.Rounded.History,
                title = "Aucun historique pour l'instant",
                body = "Les périodes passées de vos budgets apparaîtront ici.",
                modifier = Modifier.padding(padding),
            )
            else -> HistoryList(uiState.entries, Modifier.padding(padding))
        }
    }
}

@Composable
private fun HistoryList(entries: List<BudgetHistoryEntry>, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = FinoraSpacing.xl),
    ) {
        items(entries, key = { it.budget.id }) { entry -> HistoryEntry(entry) }
    }
}

@Composable
private fun HistoryEntry(entry: BudgetHistoryEntry) {
    Column {
        SectionHeading(entry.categoryName, Modifier.padding(horizontal = FinoraSpacing.gutter))
        // One card per budget, periods separated by inset dividers, like every other grouped list.
        FinoraGroup {
        entry.periods.forEachIndexed { i, period ->
            val fraction = if (period.limit > 0L) period.spent.toFloat() / period.limit else 0f
            val percent = percentLabel(fraction)
            Column(
                Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .padding(horizontal = FinoraSpacing.card, vertical = FinoraSpacing.m),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
                    Text(
                        period.label,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (period.isOver) {
                        FinoraTag("Dépassé", tone = FinoraTone.Negative)
                    } else {
                        Text(percent, style = MaterialTheme.typography.labelMedium.tabular, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                FinoraProgressBar(
                    progress = fraction,
                    tone = if (period.isOver) FinoraTone.Negative else FinoraTone.Neutral,
                    contentDescription = if (period.isOver) "Budget dépassé, $percent utilisé" else "$percent utilisé",
                )
                AmountOfTarget(period.spent, period.limit)
            }
            if (i < entry.periods.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = FinoraSpacing.card))
            }
        }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun HistoryListPreview() = FinoraTheme {
    HistoryList(
        listOf(
            BudgetHistoryEntry(
                budget = Budget(id = 1, period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 250_000, rolloverPolicy = RolloverPolicy.NONE),
                categoryName = "Toutes les dépenses",
                periods = listOf(
                    BudgetPeriodHistory("Novembre 2026", spent = 231_000, limit = 250_000),
                    BudgetPeriodHistory("Octobre 2026", spent = 268_500, limit = 250_000),
                ),
            ),
        ),
    )
}
