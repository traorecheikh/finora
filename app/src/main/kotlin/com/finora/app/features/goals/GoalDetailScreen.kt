package com.finora.app.features.goals

import com.finora.app.ui.theme.negative
import androidx.compose.material.icons.rounded.Flag
import com.finora.app.core.ui.ConfirmOnSave
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraGroup
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.InsetText
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.heroMuted
import com.finora.app.ui.theme.tabular
import java.time.Instant
import java.time.ZoneId

private const val DETAIL = 0

@Composable
fun GoalDetailScreen(
    onNavigateBack: () -> Unit,
    viewModel: GoalDetailViewModel = hiltViewModel(),
    /** Called after a delete with the receipt for the list below ("« Voyage » supprimé"). */
    onDeleted: (String) -> Unit = { onNavigateBack() },
) {
    ConfirmOnSave(viewModel.saveSignal)
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(DETAIL) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var showEdit by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(deleted) { if (deleted) onDeleted("« ${ui.goalName.ifBlank { "Objectif" }} » supprimé") }
    BackHandler(enabled = step != DETAIL) { step = DETAIL }

    FlowSteps(step, style = com.finora.app.core.ui.FlowStyle("Objectif", androidx.compose.material.icons.Icons.Rounded.Flag, accent = 1)) { page ->
        // Money is no longer moved by hand: goals fill from the balance and close once reached.
        if (page != DETAIL) return@FlowSteps
        val loaded = !ui.isLoading && ui.goalId != 0L
        val snackbarHostState = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
        androidx.compose.runtime.LaunchedEffect(viewModel) { viewModel.messages.collect { snackbarHostState.showSnackbar(it) } }
        Scaffold(
            snackbarHost = { com.finora.app.core.ui.FinoraSnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            // The root Scaffold already applies the system bar insets.
            contentWindowInsets = WindowInsets(0),
            topBar = { FinoraTopBar(title = ui.goalName.ifBlank { "Objectif" }, onBack = onNavigateBack) },
        ) { padding ->
            when {
                ui.isLoading -> FinoraLoading(Modifier.padding(padding))
                ui.goalId == 0L -> FinoraEmptyState(
                    accent = 1,
                    icon = Icons.Rounded.SearchOff,
                    title = "Objectif introuvable",
                    body = "Il a peut-être été supprimé.",
                    actionLabel = "Retour aux objectifs",
                    onAction = onNavigateBack,
                    modifier = Modifier.padding(padding),
                )
                else -> GoalDetailContent(
                    ui = ui,
                    onWithdraw = { viewModel.release() },
                    onEdit = { showEdit = true },
                    onDelete = { confirmDelete = true },
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }

    if (showEdit && ui.goalId != 0L) {
        EditGoalSheet(
            name = ui.goalName,
            targetAmount = ui.targetAmount,
            deadline = ui.deadline,
            saved = ui.currentAmount,
            onDismiss = { showEdit = false },
            onSave = { name, target, deadline ->
                viewModel.updateGoal(name, target, deadline)
                showEdit = false
            },
        )
    }

    if (confirmDelete) {
        FinoraConfirmDialog(
            title = "Supprimer « ${ui.goalName} » ?".frTypo(),
            body = "L'argent déjà mis de côté reste dans votre solde.",
            confirmLabel = "Supprimer",
            destructive = true,
            onConfirm = { confirmDelete = false; viewModel.deleteGoal() },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun GoalDetailContent(
    ui: GoalDetailUiState,
    onWithdraw: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = FinoraSpacing.s, bottom = FinoraSpacing.xl),
    ) {
        // The key figure of the screen, the only hero.
        FinoraCard(tone = FinoraCardTone.Hero, modifier = Modifier.padding(horizontal = FinoraSpacing.gutter)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Épargné", style = MaterialTheme.typography.titleSmall, color = cs.heroMuted, modifier = Modifier.weight(1f))
                if (ui.isCompleted) FinoraTag("Atteint", tone = FinoraTone.Positive)
            }
            MoneyText(ui.currentAmount, style = MaterialTheme.typography.displayMedium, color = cs.onPrimary)
            if (ui.hasValidTarget) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                    Text("Objectif :".frTypo(), style = MaterialTheme.typography.bodyLarge, color = cs.heroMuted)
                    MoneyText(ui.targetAmount, style = MaterialTheme.typography.bodyLarge, color = cs.heroMuted)
                }
            }
        }

        // Progress sits on the canvas: a bar on the forest hero would lose its contrast.
        Column(
            Modifier.padding(horizontal = FinoraSpacing.gutter).padding(top = FinoraSpacing.l),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        ) {
            if (ui.hasValidTarget) {
                val percent = percentLabel(ui.progressFraction)
                FinoraProgressBar(
                    progress = ui.progressFraction,
                    tone = if (ui.isCompleted) FinoraTone.Positive else FinoraTone.Neutral,
                    contentDescription = "$percent de l'objectif atteint",
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "$percent atteint",
                        style = MaterialTheme.typography.titleSmall.tabular,
                        modifier = Modifier.weight(1f),
                    )
                    val left = (ui.targetAmount - ui.currentAmount).coerceAtLeast(0L)
                    if (left > 0L) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                            Text("Reste", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            MoneyText(left, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
            } else {
                Text("Montant cible manquant", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
            }
            // Reaching a goal deserves more than a tag: say it, warmly, and say what comes next.
            if (ui.isCompleted) {
                com.finora.app.core.ui.InsetText(
                    // Reached is for good: the goal is closed and keeps its money aside until used.
                    (if (ui.contributedAmount > 0L)
                        "Bravo, objectif atteint ! ${ui.contributedAmount.formatFcfaFr()} restent de côté pour « ${ui.goalName.ifBlank { "cet objectif" }} », même si votre solde baisse. Achat fait ? Touchez « J'ai utilisé cet argent » : le montant revient à vos autres objectifs."
                    else "Objectif atteint. L'argent a été utilisé : il ne compte plus pour cet objectif.").frTypo(),
                    modifier = Modifier.padding(top = FinoraSpacing.s),
                )
            }
        }

        val deadline = ui.deadline?.let { GoalDeadline.label(GoalDeadline.fromMillis(it)) }
        val showFacts = ui.projectedCompletionLabel.isNotBlank() || ui.requiredMonthlyEffort > 0L || deadline != null
        if (showFacts) {
            Spacer(Modifier.height(FinoraSpacing.section))
            // Once reached nothing is a forecast any more: plain "Détails" and "Date prévue".
            FinoraGroup(title = if (ui.isCompleted) "Détails" else "Prévisions") {
                // Value is a String (shown as is) or a Long amount (shown with MoneyText).
                val rows = listOfNotNull<Pair<String, Any>>(
                    // Once reached, the tag and the bar already say it: no third "Atteint" here.
                    ui.projectedCompletionLabel.takeIf { it.isNotBlank() && it != "Atteint" }?.let { "Fin estimée" to it },
                    ui.requiredMonthlyEffort.takeIf { it > 0L }?.let { "À mettre de côté par mois" to it },
                    deadline?.let { (if (ui.isCompleted) "Date prévue" else "Échéance") to it },
                )
                rows.forEachIndexed { i, (key, value) ->
                    FactRow(key, showDivider = i < rows.lastIndex) {
                        if (value is Long) MoneyText(value, style = MaterialTheme.typography.titleSmall) else FactText(value.toString())
                    }
                }
            }
        }

        if (ui.nextAction.isNotBlank()) {
            // Hidden amounts stay hidden here too: the advice keeps its meaning without the figure.
            val hidden = com.finora.app.core.ui.LocalAmountsHidden.current
            val advice = if (hidden && ui.nextAction.contains("FCFA")) "Mettez un peu plus de côté chaque mois" else ui.nextAction
            InsetText(
                advice.frTypo(),
                Modifier.padding(horizontal = FinoraSpacing.gutter).padding(top = FinoraSpacing.l),
            )
        }

        Column(
            Modifier.padding(horizontal = FinoraSpacing.gutter).padding(top = FinoraSpacing.section),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        ) {
            // Reached and still kept aside: once spent (the phone is bought), free the amount
            // for the other goals. The goal stays reached.
            if (ui.isCompleted && ui.contributedAmount > 0L) {
                FinoraButton(
                    onClick = onWithdraw,
                    text = "J'ai utilisé cet argent",
                    variant = FinoraButtonVariant.Secondary,
                    enabled = !ui.isBusy,
                )
            }
            FinoraButton(
                onClick = onEdit,
                text = "Modifier l'objectif",
                variant = FinoraButtonVariant.Secondary,
                enabled = !ui.isBusy,
            )
            FinoraTextButton("Supprimer l'objectif", onClick = onDelete, color = cs.negative)
        }
    }
}

/**
 * Read-only fact inside a [FinoraGroup]: muted key on the left, value on the right (wraps,
 * never clipped), read by TalkBack as one item. Inset divider between rows.
 */
@Composable
internal fun FactRow(key: String, showDivider: Boolean, value: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = FinoraSpacing.card, vertical = FinoraSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
        ) {
            Text(key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            value()
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = FinoraSpacing.card))
        }
    }
}

/** Value text of a [FactRow]: emphasised, end-aligned, wraps when long. */
@Composable
internal fun FactText(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun GoalDetailContentPreview() = FinoraTheme {
    GoalDetailContent(
        ui = GoalDetailUiState(
            goalId = 1,
            goalName = "Fonds d'urgence",
            targetAmount = 500_000,
            currentAmount = 225_000,
            projectedCompletionLabel = "Mars 2027",
            requiredMonthlyEffort = 25_000,
            progressFraction = 0.45f,
            nextAction = "Ajoutez 25 000 FCFA ce mois-ci pour rester dans les temps.",
            contributedAmount = 50_000,
            isLoading = false,
        ),
        onWithdraw = {},
        onDelete = {},
    )
}
