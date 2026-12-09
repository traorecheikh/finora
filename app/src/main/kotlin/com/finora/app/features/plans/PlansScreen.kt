package com.finora.app.features.plans

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.ActionRow
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTopBar

/** Plans: one menu for everything set up once and checked now and then. One status line each. */
@Composable
fun PlansScreen(
    viewModel: PlansViewModel = hiltViewModel(),
    onNavigateToBudgets: () -> Unit,
    onNavigateToGoals: () -> Unit,
    onNavigateToDebts: () -> Unit,
    onNavigateToRecurring: () -> Unit,
    onNavigateToCategories: () -> Unit,
    onNavigateToCapacity: () -> Unit = {},
) {
    val s by viewModel.uiState.collectAsState()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        topBar = { FinoraTopBar(title = "Plans") },
    ) { padding ->
        if (!s.isLoaded) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            ActionRow("Ce que je peux financer", onNavigateToCapacity, supporting = "Crédit max, simulations", leadingIcon = Icons.Rounded.Calculate)
            ActionRow(
                title = "Budgets",
                supporting = when {
                    s.budgetsOver > 0 -> count(s.budgetsOver, "dépassé")
                    else -> count(s.budgets, "en cours")
                },
                onClick = onNavigateToBudgets,
                leadingIcon = Icons.Rounded.PieChart,
            )
            ActionRow("Objectifs", onNavigateToGoals, supporting = count(s.goalsInProgress, "en cours"), leadingIcon = Icons.Rounded.Flag)
            ActionRow("Dettes", onNavigateToDebts, supporting = count(s.debtsActive, "en cours"), leadingIcon = Icons.Rounded.Handshake)
            ActionRow("Paiements récurrents", onNavigateToRecurring, supporting = count(s.recurringActive, "actif"), leadingIcon = Icons.Rounded.Repeat)
            ActionRow("Catégories", onNavigateToCategories, supporting = "${s.categories}", leadingIcon = Icons.AutoMirrored.Rounded.Label)
        }
    }
}

/** "Aucun", "1 dépassé", "3 dépassés"; "en cours" is invariable. */
private fun count(n: Int, word: String): String = when {
    n == 0 -> "Aucun"
    n == 1 || word.contains(' ') -> "$n $word"
    else -> "$n ${word}s"
}
