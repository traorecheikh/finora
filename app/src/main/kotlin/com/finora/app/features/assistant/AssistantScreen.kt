package com.finora.app.features.assistant

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraMarkdownParser
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.SummaryList
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.HealthScore
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.ui.theme.FinoraDuration
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.LocalReducedMotion
import kotlinx.coroutines.flow.collectLatest

private val PROMPTS = listOf("Où va mon argent ?", "Épargner plus", "Abonnements")

/** Signed amount as text for summary rows (minus sign U+2212), sign never colour-only. */
private fun Long.signedFcfa(): String = (if (this < 0) "−" else "") + kotlin.math.abs(this).formatFcfaFr()

@Composable
fun AssistantScreen(
    initialPrompt: String? = null,
    viewModel: AssistantViewModel = hiltViewModel(),
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToRecurringRules: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToForecast: () -> Unit = {},
    onToggleBottomBar: (Boolean) -> Unit = {},
    onNavigateBack: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    var userMessage by rememberSaveable { mutableStateOf("") }
    val send = { text: String ->
        if (text.isNotBlank()) {
            viewModel.onSendMessage(text.trim())
            userMessage = ""
        }
    }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) userMessage = initialPrompt
    }
    LaunchedEffect(Unit) { onToggleBottomBar(true) }
    DisposableEffect(Unit) { onDispose { onToggleBottomBar(true) } }
    LaunchedEffect(state.chatHistory.size, state.isProcessing) {
        val count = listState.layoutInfo.totalItemsCount
        if (state.chatHistory.isNotEmpty() && count > 0) listState.scrollToItem(count - 1)
    }
    LaunchedEffect(viewModel) {
        viewModel.event.collectLatest { event ->
            when (event.destination) {
                InsightDestination.TRANSACTIONS -> onNavigateToTransactions()
                InsightDestination.BUDGETS -> onNavigateToBudgets()
                InsightDestination.RECURRING_RULES -> onNavigateToRecurringRules()
                InsightDestination.GOALS -> onNavigateToGoals()
                InsightDestination.FORECAST -> onNavigateToForecast()
            }
        }
    }

    if (state.showAiConsentDialog) {
        FinoraConfirmDialog(
            title = "Partager vos chiffres avec l'IA ?",
            body = "Vos montants partent chez Google Gemini.",
            confirmLabel = "Accepter",
            dismissLabel = "Refuser",
            destructive = false,
            onConfirm = viewModel::acceptAiConsent,
            onDismiss = viewModel::declineAiConsent
        )
    }

    // Messages already on screen when it opens do not animate; only new ones do.
    val shown = remember { state.chatHistory.mapTo(HashSet()) { it.timestamp } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FinoraTopBar(title = "Assistant", onBack = onNavigateBack, modifier = Modifier.statusBarsPadding()) },
        bottomBar = {
            // Always shown: when the assistant is unavailable the view model answers with a notice.
            ChatInput(value = userMessage, onValueChange = { userMessage = it }, onSend = { send(userMessage) })
        }
    ) { padding ->
        if (state.isLoading) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = FinoraSpacing.m, end = FinoraSpacing.m, bottom = FinoraSpacing.l)
        ) {
            analysisSections(
                state = state,
                onApplyInsight = viewModel::onApplyInsight,
                onDismissInsight = viewModel::onDismissInsight,
                actionLabelFor = viewModel::actionLabelFor,
                onCompleteIncome = onNavigateToRecurringRules
            )
            if (state.chatHistory.isEmpty()) {
                item(key = "prompts") {
                    Column(Modifier.padding(top = FinoraSpacing.l)) {
                        PROMPTS.forEach { prompt -> FinoraTextButton(text = prompt, onClick = { send(prompt) }) }
                    }
                }
            }
            items(state.chatHistory, key = { it.timestamp }) { message ->
                val isNew = remember(message.timestamp) { shown.add(message.timestamp) }
                ChatMessage(message, animate = isNew, modifier = Modifier.padding(top = FinoraSpacing.m))
            }
            if (state.isProcessing) {
                item(key = "processing") {
                    Text(
                        "Réponse en cours",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = FinoraSpacing.m).semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        }
    }
}

/** Input pinned at the bottom, above the keyboard. */
@Composable
private fun ChatInput(value: String, onValueChange: (String) -> Unit, onSend: () -> Unit) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(FinoraSpacing.m),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)
        ) {
            FinoraTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = "Votre question",
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.weight(1f)
            )
            FinoraButton(onClick = onSend, text = "Envoyer", fullWidth = false, enabled = value.isNotBlank())
        }
    }
}

/** The analysis as plain sections: headings and summary lists, no cards. */
private fun LazyListScope.analysisSections(
    state: AssistantUiState,
    onApplyInsight: (Insight) -> Unit,
    onDismissInsight: (Insight) -> Unit,
    actionLabelFor: (Insight) -> String,
    onCompleteIncome: () -> Unit
) {
    item(key = "month") {
        SectionHeading("Ce mois")
        SummaryList(
            listOf(
                SummaryRow("Disponible par jour", state.dailyDisposableIncome.signedFcfa()),
                SummaryRow("Dépenses par jour", state.burnRateDaily.formatFcfaFr()),
                SummaryRow("Bilan", state.netFlowMonth.signedFcfa()),
                SummaryRow("Prochaine paie", "${state.daysUntilPayday} jours"),
                SummaryRow("Budgets dépassés", "${state.budgetPressureCount}")
            )
        )
    }

    state.healthScore?.let { score -> item(key = "score") { HealthScoreRows(score) } }

    if (state.insights.isNotEmpty()) {
        item(key = "insights-title") { SectionHeading("Conseils") }
        items(state.insights, key = { "insight-${it.id}" }) { insight ->
            InsightRow(insight, actionLabelFor(insight), { onApplyInsight(insight) }, { onDismissInsight(insight) })
        }
    }

    item(key = "worth") {
        SectionHeading("Patrimoine")
        if (state.projectionSetupBlocked) {
            FinoraTextButton(text = "Ajouter vos revenus", onClick = onCompleteIncome)
        }
        val target = state.emergencyFundTarget.coerceAtLeast(0L)
        SummaryList(
            buildList {
                add(SummaryRow("Aujourd'hui", state.currentNetWorth.signedFcfa()))
                if (!state.projectionSetupBlocked) {
                    add(SummaryRow("30 jours", state.projectedNetWorth30d.signedFcfa()))
                    add(SummaryRow("6 mois", state.projectedNetWorth6m.signedFcfa()))
                    add(SummaryRow("1 an", state.projection1y.signedFcfa()))
                }
                add(SummaryRow("Mois couverts", "%.1f".format(state.liquidityRatio)))
                if (target > 0L) {
                    val saved = state.currentNetWorth.coerceIn(0L, target)
                    add(SummaryRow("Épargne de secours", "${saved.formatFcfaFr()} sur ${target.formatFcfaFr()}"))
                }
            }
        )
    }

    state.simulationResult?.takeIf { it.goalResults.isNotEmpty() }?.let { result ->
        item(key = "goals") {
            val names = state.goals.associate { it.goal.id to it.goal.name }
            SectionHeading("Objectifs")
            Text(result.overallRecommendation, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            SummaryList(result.goalResults.mapNotNull { g -> names[g.goalId]?.let { SummaryRow(it, g.estimatedDateLabel) } })
        }
    }
}

/** Score out of 100 as text, then a plain ink bar. */
@Composable
private fun HealthScoreRows(score: HealthScore) {
    val value = score.value.coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
        SectionHeading("Santé financière")
        Text("Score : $value sur 100", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(Modifier.fillMaxWidth(value / 100f).height(8.dp).background(MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
private fun InsightRow(insight: Insight, actionLabel: String, onApply: () -> Unit, onDismiss: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.s)) {
        Text(insight.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(FinoraMarkdownParser.parse(insight.action), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
            FinoraTextButton(text = actionLabel, onClick = onApply)
            FinoraTextButton(text = "Ignorer", onClick = onDismiss)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * One chat message as a text block: the user's on the right on surfaceAlt, the assistant's
 * on the left with no background. New messages fade in and rise 8dp (180 ms ease-out);
 * no animation under reduced motion.
 */
@Composable
fun ChatMessage(message: Message, modifier: Modifier = Modifier, animate: Boolean = false) {
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(if (animate && !reduced) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) progress.animateTo(1f, tween(FinoraDuration.SMALL, easing = FinoraEasing.Out))
    }
    val rise = with(LocalDensity.current) { 8.dp.toPx() }
    val fromUser = message.isFromUser
    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = progress.value
                translationY = (1f - progress.value) * rise
            },
        contentAlignment = if (fromUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Text(
            text = if (fromUser) AnnotatedString(message.text) else FinoraMarkdownParser.parse(message.text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = if (fromUser) {
                Modifier
                    .fillMaxWidth(0.85f)
                    .wrapContentWidth(Alignment.End)
                    .background(MaterialTheme.colorScheme.surfaceVariant, FinoraShapes.small)
                    .padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.s)
            } else {
                Modifier
            }
        )
    }
}
