package com.finora.app.features.plans

import com.finora.app.core.ui.formatFcfaFr
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.ActionRow
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraGroup
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.StatusDot
import com.finora.app.core.ui.frTypo
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.lead

/**
 * Plans: a calm hub for everything set up once and checked now and then. Large title and a
 * short lead, the two plans people open most as tinted cards (sage, lilac), the rest as rows
 * in one grouped surface. One status line each, from real counts.
 */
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
    ) { padding ->
        PlansContent(
            state = s,
            modifier = Modifier.padding(padding),
            onNavigateToBudgets = onNavigateToBudgets,
            onNavigateToGoals = onNavigateToGoals,
            onNavigateToDebts = onNavigateToDebts,
            onNavigateToRecurring = onNavigateToRecurring,
            onNavigateToCategories = onNavigateToCategories,
            onNavigateToCapacity = onNavigateToCapacity,
        )
    }
}

@Composable
private fun PlansContent(
    state: PlansUiState,
    modifier: Modifier = Modifier,
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
    onNavigateToRecurring: () -> Unit = {},
    onNavigateToCategories: () -> Unit = {},
    onNavigateToCapacity: () -> Unit = {},
) {
    val pageScroll = rememberScrollState()
    com.finora.app.core.ui.ScrollToTopOnTabReselect(pageScroll)
    Column(modifier.fillMaxSize().verticalScroll(pageScroll)) {
        // Editorial header: stays in place while the counts load, so nothing jumps.
        Column(
            Modifier.padding(start = FinoraSpacing.gutter, end = FinoraSpacing.gutter, top = FinoraSpacing.l),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        ) {
            Text("Plans", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            Text(
                "Budgets, objectifs et engagements : préparés une fois, suivis de temps en temps.".frTypo(),
                style = MaterialTheme.typography.lead,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(FinoraSpacing.l))

        if (!state.isLoaded) {
            FinoraLoading()
            return@Column
        }

        // The two most-visited plans as tinted cards, side by side; equal heights.
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = FinoraSpacing.gutter),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
        ) {
            PlanCard(
                title = "Budgets",
                icon = Icons.Rounded.PieChart,
                tone = FinoraCardTone.Sage,
                onClick = onNavigateToBudgets,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                if (state.budgetsOver > 0) {
                    StatusDot(count(state.budgetsOver, "dépassé"), FinoraTone.Negative)
                } else {
                    // The figure people open Budgets for, when one budget sums things up.
                    val left = state.budgetLeft?.takeIf { it >= 0 && !com.finora.app.core.ui.LocalAmountsHidden.current }
                    CardStatus(left?.let { "Reste ${it.formatFcfaFr()}" } ?: count(state.budgets, "en cours"))
                }
            }
            PlanCard(
                title = "Objectifs",
                icon = Icons.Rounded.Flag,
                tone = FinoraCardTone.Lilac,
                onClick = onNavigateToGoals,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                CardStatus(
                    when {
                        state.goalsReached == 0 -> count(state.goalsInProgress, "en cours")
                        state.goalsInProgress == 0 -> count(state.goalsReached, "atteint")
                        else -> "${count(state.goalsInProgress, "en cours")} · ${count(state.goalsReached, "atteint")}"
                    }.frTypo(),
                )
            }
        }
        Spacer(Modifier.height(FinoraSpacing.l))

        FinoraGroup {
            // Coloured tiles like Réglages. A concept keeps its colour on every screen
            // (Dettes and Catégories lilac, Récurrents sand), and neighbours never match.
            // The amounts, which is what "Dettes" is about; the count when amounts are hidden.
            val hidden = com.finora.app.core.ui.LocalAmountsHidden.current
            val debtLine = listOfNotNull(
                state.iOwe.takeIf { it > 0 }?.let { "Vous devez ${it.formatFcfaFr()}" },
                state.owedToMe.takeIf { it > 0 }?.let { "on vous doit ${it.formatFcfaFr()}" },
            ).joinToString(" · ").replaceFirstChar { it.uppercase() }.takeIf { it.isNotEmpty() && !hidden }
            ActionRow("Dettes", onNavigateToDebts, supporting = debtLine ?: count(state.debtsActive, "en cours", feminine = true),
                leadingIcon = androidx.compose.material.icons.Icons.Rounded.Handshake, accent = 1)
            ActionRow("Paiements récurrents", onNavigateToRecurring, supporting = state.nextRecurring?.let { "Prochain : $it".frTypo() } ?: count(state.recurringActive, "actif"),
                leadingIcon = androidx.compose.material.icons.Icons.Rounded.Repeat, accent = 2)
            ActionRow(
                "Catégories",
                onNavigateToCategories,
                supporting = if (state.categories == 1) "1 catégorie" else "${state.categories} catégories",
                leadingIcon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Label, accent = 1,
                showDivider = false,
            )
        }
        Spacer(Modifier.height(FinoraSpacing.section))

        FinoraGroup(title = "Simuler") {
            ActionRow(
                "Ce que je peux financer",
                onNavigateToCapacity,
                supporting = "Crédit max, simulations",
                leadingIcon = androidx.compose.material.icons.Icons.Rounded.Calculate, accent = 1,
                showDivider = false,
            )
        }
        Spacer(Modifier.height(FinoraSpacing.section))
    }
}

/** Tinted card for one plan: icon, title, one status line. The whole card is the target. */
@Composable
private fun PlanCard(
    title: String,
    icon: ImageVector,
    tone: FinoraCardTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    status: @Composable () -> Unit,
) {
    FinoraCard(modifier = modifier, tone = tone, onClick = onClick, onClickLabel = "Ouvrir") {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(FinoraSpacing.s))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = LocalContentColor.current,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        status()
    }
}

@Composable
private fun CardStatus(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current)
}

/** "Aucun" ("Aucune" for dettes), "1 dépassé", "3 dépassés"; "en cours" is invariable. */
private fun count(n: Int, word: String, feminine: Boolean = false): String = when {
    n == 0 -> if (feminine) "Aucune" else "Aucun"
    n == 1 || word.contains(' ') -> "$n $word"
    else -> "$n ${word}s"
}.replace(' ', '\u00A0') // "3 atteints" never splits across lines; only " · " may break.

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun PlansPreview() = FinoraTheme {
    PlansContent(
        PlansUiState(budgets = 4, budgetsOver = 1, goalsInProgress = 2, debtsActive = 1, recurringActive = 5, categories = 18, isLoaded = true),
    )
}
