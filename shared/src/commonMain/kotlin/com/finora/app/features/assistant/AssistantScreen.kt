@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.finora.app.features.assistant

import com.finora.app.core.compat.format

import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.FinoraTone
import androidx.compose.ui.graphics.compositeOver
import com.finora.app.core.ui.HIDDEN_AMOUNT
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import com.finora.app.core.platform.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraMarkdownParser
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.SummaryList
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.finoraFocus
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.domain.model.HealthScore
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.ui.theme.FinoraDuration
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.ui.theme.FinoraRadius
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.LocalReducedMotion
import com.finora.app.ui.theme.card
import com.finora.app.ui.theme.pressScale
import com.finora.app.ui.theme.sage
import kotlinx.coroutines.flow.collectLatest

private val PROMPTS = listOf("Où va mon argent ?", "Épargner plus", "Abonnements")

/** Bubbles: large radius, the corner nearest the speaker tighter, like a soft tail. */
private val UserBubble = RoundedCornerShape(FinoraRadius.card, FinoraRadius.card, FinoraRadius.s, FinoraRadius.card)
private val AssistantBubble = RoundedCornerShape(FinoraRadius.card, FinoraRadius.card, FinoraRadius.card, FinoraRadius.s)

/** Signed amount as text for summary rows (minus sign U+2212), sign never colour-only. */
private fun Long.signedFcfa(hidden: Boolean = false): String =
    if (hidden) HIDDEN_AMOUNT else (if (this < 0) "−" else "") + kotlin.math.abs(this).formatFcfaFr()

/** "Masquer les montants" holds in the assistant's figures too. */
private fun Long.fcfaOrHidden(hidden: Boolean): String = if (hidden) HIDDEN_AMOUNT else formatFcfaFr()

/** "Aujourd'hui", "Demain", "Dans 1 jour"… with French plural. */
private fun daysLabel(days: Int): String = when {
    days <= 0 -> "Aujourd'hui"
    days == 1 -> "Demain"
    else -> "Dans $days jours"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    initialPrompt: String? = null,
    viewModel: AssistantViewModel = koinViewModel(),
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToRecurringRules: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToForecast: () -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
    onToggleBottomBar: (Boolean) -> Unit = {},
    onNavigateBack: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    var userMessage by rememberSaveable { mutableStateOf("") }
    val amountsHidden = com.finora.app.core.ui.LocalAmountsHidden.current
    val send = { text: String ->
        // One question at a time: no double send while the answer is being written.
        if (text.isNotBlank() && !state.isProcessing) {
            viewModel.onSendMessage(text.trim())
            userMessage = ""
        }
    }

    // Once only: after a rotation the field keeps what was typed since.
    var promptApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialPrompt) {
        if (!promptApplied && !initialPrompt.isNullOrBlank()) { userMessage = initialPrompt; promptApplied = true }
    }
    LaunchedEffect(Unit) { onToggleBottomBar(true) }
    DisposableEffect(Unit) { onDispose { onToggleBottomBar(true) } }
    // Keep the latest message in view: on a new message, while a reply is pending, and when the
    // keyboard opens (otherwise it would cover the end of the conversation). Instant: frequent.
    val imeVisible = isImeVisible()
    LaunchedEffect(state.chatHistory.size, state.isProcessing, imeVisible) {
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
                InsightDestination.DEBTS -> onNavigateToDebts()
            }
        }
    }

    if (state.showAiConsentDialog) {
        FinoraConfirmDialog(
            title = com.finora.app.core.ai.AiConsentCopy.TITLE.frTypo(),
            body = com.finora.app.core.ai.AiConsentCopy.BODY.frTypo(),
            confirmLabel = com.finora.app.core.ai.AiConsentCopy.ACCEPT,
            dismissLabel = com.finora.app.core.ai.AiConsentCopy.DECLINE,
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
            ChatInput(value = userMessage, onValueChange = { userMessage = it }, onSend = { send(userMessage) }, busy = state.isProcessing)
        }
    ) { padding ->
        if (state.isLoading) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = FinoraSpacing.gutter, end = FinoraSpacing.gutter, bottom = FinoraSpacing.l)
        ) {
            analysisSections(
                hidden = amountsHidden,
                state = state,
                onApplyInsight = viewModel::onApplyInsight,
                onDismissInsight = viewModel::onDismissInsight,
                actionLabelFor = viewModel::actionLabelFor,
                onCompleteIncome = onNavigateToRecurringRules
            )
            if (state.chatHistory.isEmpty()) {
                item(key = "prompts") {
                    Column(
                        Modifier.padding(top = FinoraSpacing.section),
                        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                    ) {
                        Text(
                            "Posez une question ou essayez :".frTypo(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                        ) {
                            PROMPTS.forEach { prompt ->
                                FinoraButton(
                                    onClick = { send(prompt) },
                                    text = prompt.frTypo(),
                                    variant = FinoraButtonVariant.Secondary,
                                    fullWidth = false,
                                )
                            }
                        }
                    }
                }
            }
            // The reply slot starts empty: the "Réponse en cours…" bubble stands in for it, never a blank one.
            val visibleHistory = state.chatHistory.filter { it.isFromUser || it.text.isNotBlank() }
            itemsIndexed(visibleHistory, key = { _, m -> m.timestamp }) { index, message ->
                val isNew = remember(message.timestamp) { shown.add(message.timestamp) }
                // Consecutive messages from the same side sit closer together, like a thread.
                val sameSpeaker = visibleHistory.getOrNull(index - 1)?.isFromUser == message.isFromUser
                val top = when {
                    index == 0 -> FinoraSpacing.section
                    sameSpeaker -> FinoraSpacing.s
                    else -> FinoraSpacing.m
                }
                ChatMessage(message, animate = isNew, modifier = Modifier.padding(top = top))
            }
            if (state.isProcessing) {
                item(key = "processing") {
                    Box(Modifier.fillMaxWidth().padding(top = FinoraSpacing.m)) {
                        Text(
                            "Réponse en cours…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.card, AssistantBubble)
                                .padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.sm)
                                .semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Input pinned at the bottom, above the keyboard: a capsule field that grows to 4 lines and a
 * round send button. Keyboard action "Envoyer" sends too. The button greys out (and says so to
 * TalkBack) while the field is empty.
 */
@Composable
private fun ChatInput(value: String, onValueChange: (String) -> Unit, onSend: () -> Unit, busy: Boolean = false) {
    Row(
        Modifier
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .fillMaxWidth()
            .padding(start = FinoraSpacing.gutter, end = FinoraSpacing.m, top = FinoraSpacing.s, bottom = FinoraSpacing.s),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)
    ) {
        FinoraTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = "Votre question",
            accessibilityLabel = "Votre question",
            singleLine = false,
            maxLines = 4,
            // Hero radius on a 56dp field resolves to a capsule; it stays soft as it grows.
            shape = FinoraShapes.hero,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            modifier = Modifier.weight(1f)
        )
        SendButton(enabled = value.isNotBlank() && !busy, onClick = onSend)
    }
}

/** 56dp round send button (matches the field height), primary when there is something to send. */
@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        !enabled -> cs.surfaceVariant
        pressed -> cs.onPrimary.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.pressed).compositeOver(cs.primary)
        else -> cs.primary
    }
    Box(
        Modifier
            .size(FinoraSpacing.minTouch + FinoraSpacing.s)
            .pressScale(interaction, enabled)
            .finoraFocus(cornerRadius = (FinoraSpacing.minTouch + FinoraSpacing.s) / 2) // ring follows the circle
            .background(bg, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.Send,
            contentDescription = "Envoyer",
            tint = if (enabled) cs.onPrimary else cs.onSurfaceVariant,
        )
    }
}

/** The analysis as plain sections: headings and summary lists, no card per row. */
private fun LazyListScope.analysisSections(
    hidden: Boolean,
    state: AssistantUiState,
    onApplyInsight: (Insight) -> Unit,
    onDismissInsight: (Insight) -> Unit,
    actionLabelFor: (Insight) -> String,
    onCompleteIncome: () -> Unit
) {
    item(key = "month") {
        Column {
            SectionHeading("Ce mois")
            SummaryList(
                listOf(
                    SummaryRow("Disponible aujourd'hui", state.dailyDisposableIncome.signedFcfa(hidden)),
                    SummaryRow("Dépenses par jour", state.burnRateDaily.fcfaOrHidden(hidden)),
                    SummaryRow("Reste ce mois", state.netFlowMonth.signedFcfa(hidden)),
                    SummaryRow("Prochaine paie", daysLabel(state.daysUntilPayday)),
                    SummaryRow("Budgets dépassés", if (state.budgetPressureCount == 0) "Aucun" else "${state.budgetPressureCount}")
                )
            )
        }
    }

    state.healthScore?.let { score -> item(key = "score") { HealthScoreRows(score) } }

    if (state.insights.isNotEmpty()) {
        item(key = "insights-title") { SectionHeading("Conseils") }
        itemsIndexed(state.insights, key = { _, it -> "insight-${it.id}" }) { index, insight ->
            // On a card, like every other list; the list's own gutter is already applied.
            val r = com.finora.app.ui.theme.FinoraRadius.card
            val top = if (index == 0) r else 0.dp
            val bottom = if (index == state.insights.lastIndex) r else 0.dp
            androidx.compose.foundation.layout.Box(
                Modifier
                    .background(MaterialTheme.colorScheme.card, androidx.compose.foundation.shape.RoundedCornerShape(top, top, bottom, bottom))
                    .padding(horizontal = FinoraSpacing.card)
                    .padding(top = if (index == 0) FinoraSpacing.s else 0.dp, bottom = if (index == state.insights.lastIndex) FinoraSpacing.s else 0.dp),
            ) {
                InsightRow(
                    insight = insight,
                    actionLabel = actionLabelFor(insight),
                    onApply = { onApplyInsight(insight) },
                    onDismiss = { onDismissInsight(insight) },
                    showDivider = index < state.insights.lastIndex,
                )
            }
        }
    }

    item(key = "worth") {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
            SectionHeading("Patrimoine")
            if (state.projectionSetupBlocked) {
                Text(
                    "Ajoutez vos revenus pour voir votre patrimoine dans 30 jours, 6 mois et 1 an.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FinoraTextButton(text = "Ajouter vos revenus", onClick = onCompleteIncome)
            }
            val target = state.emergencyFundTarget.coerceAtLeast(0L)
            SummaryList(
                buildList {
                    add(SummaryRow("Aujourd'hui", state.currentNetWorth.signedFcfa(hidden)))
                    if (!state.projectionSetupBlocked) {
                        add(SummaryRow("30 jours", state.projectedNetWorth30d.signedFcfa(hidden)))
                        add(SummaryRow("6 mois", state.projectedNetWorth6m.signedFcfa(hidden)))
                        add(SummaryRow("1 an", state.projection1y.signedFcfa(hidden)))
                    }
                    add(SummaryRow("Mois couverts", "${"%.1f".format(com.finora.app.core.compat.Locale.FRENCH, state.liquidityRatio).removeSuffix(",0")} mois"))
                    if (target > 0L) {
                        val saved = state.currentNetWorth.coerceIn(0L, target)
                        add(SummaryRow("Épargne de secours", "${saved.fcfaOrHidden(hidden)} sur ${target.fcfaOrHidden(hidden)}"))
                    }
                },
                // The bar sits inside the card, right under "Épargne de secours", which it echoes.
                footer = if (target > 0L) {
                    {
                        val f = state.currentNetWorth.coerceIn(0L, target).toFloat() / target
                        // Full: green, the same "done" colour as a reached goal.
                        FinoraProgressBar(progress = f, tone = if (f >= 1f) FinoraTone.Positive else FinoraTone.Neutral)
                    }
                } else null,
            )
        }
    }

    state.simulationResult?.takeIf { it.goalResults.isNotEmpty() }?.let { result ->
        item(key = "goals") {
            val names = state.goals.associate { it.goal.id to it.goal.name }
            Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
                SectionHeading("Objectifs")
                Text(result.overallRecommendation.frTypo(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                SummaryList(result.goalResults.mapNotNull { g -> names[g.goalId]?.let { SummaryRow(it, g.estimatedDateLabel) } })
            }
        }
    }
}

/** Score out of 100 in words, then a rounded bar (the text carries the value). */
@Composable
private fun HealthScoreRows(score: HealthScore) {
    val value = score.value.coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
        SectionHeading("Santé financière")
        // A number alone doesn't say whether it is good: add the word, and tint the bar to match.
        val (word, tone) = when {
            value >= 70 -> "Bonne" to FinoraTone.Positive
            value >= 40 -> "Correcte" to FinoraTone.Neutral
            else -> "À renforcer" to FinoraTone.Negative
        }
        Text("Score : $value sur 100 · $word".frTypo(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        FinoraProgressBar(progress = value / 100f, tone = tone)
    }
}

@Composable
private fun InsightRow(insight: Insight, actionLabel: String, onApply: () -> Unit, onDismiss: () -> Unit, showDivider: Boolean) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.s), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        // A word that sorts the advice before it is read: good news, to watch, urgent.
        val (tagText, tagTone) = when {
            insight.kind == "win" || insight.kind == "positive" || insight.urgency == "positive" -> "Bonne nouvelle" to FinoraTone.Positive
            insight.urgency == "critique" || insight.urgency == "élevée" -> "Urgent" to FinoraTone.Negative
            else -> "À surveiller" to FinoraTone.Neutral
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
            Text(insight.title.frTypo(), style = MaterialTheme.typography.titleSmall, color = cs.onSurface, modifier = Modifier.weight(1f, fill = false))
            com.finora.app.core.ui.FinoraTag(tagText, tone = tagTone)
        }
        Text(FinoraMarkdownParser.parse(insight.action), style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.l)) {
            FinoraTextButton(text = actionLabel, onClick = onApply)
            // Quieter than the action it sits next to.
            // Good news is not "ignored", just put away.
            FinoraTextButton(text = if (tagTone == FinoraTone.Positive) "Masquer" else "Ignorer", onClick = onDismiss, color = cs.onSurfaceVariant)
        }
        if (showDivider) HorizontalDivider(color = cs.outlineVariant, modifier = Modifier.padding(top = FinoraSpacing.xs))
    }
}

/**
 * One chat message as a rounded bubble, at most 85 % of the width. The user's sits on the right
 * on sage; the assistant's on the left on the card surface, selectable so advice can be copied.
 * New messages fade in and rise 8dp (180 ms ease-out); no animation under reduced motion.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatMessage(message: Message, modifier: Modifier = Modifier, animate: Boolean = false) {
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(if (animate && !reduced) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) progress.animateTo(1f, tween(FinoraDuration.SMALL, easing = FinoraEasing.Out))
    }
    val rise = with(LocalDensity.current) { FinoraSpacing.s.toPx() }
    val fromUser = message.isFromUser
    val cs = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = progress.value
                translationY = (1f - progress.value) * rise
            },
        contentAlignment = if (fromUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        val bubble = Modifier
            .fractionWidthIn(0.85f)
            .background(if (fromUser) cs.sage.container else cs.card, if (fromUser) UserBubble else AssistantBubble)
            .padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.sm)
        if (fromUser) {
            Text(
                text = AnnotatedString(message.text),
                style = MaterialTheme.typography.bodyLarge,
                color = cs.sage.content,
                modifier = bubble,
            )
        } else {
            SelectionContainer(bubble) {
                Text(
                    text = FinoraMarkdownParser.parse(message.text),
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurface,
                )
            }
        }
    }
}

/** Caps the width at [fraction] of the parent while letting short messages hug their text. */
private fun Modifier.fractionWidthIn(fraction: Float): Modifier = layout { measurable, constraints ->
    val max = (constraints.maxWidth * fraction).toInt()
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = max))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Preview
@Composable
private fun ChatPreview() = FinoraTheme {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(FinoraSpacing.gutter)) {
        ChatMessage(Message("Où va mon argent ?", isFromUser = true, timestamp = 1))
        ChatMessage(
            Message("Ce mois-ci, **Courses** représente 32 % de vos dépenses.\n- Transport : 64 500 FCFA\n- Restaurants : 31 000 FCFA", isFromUser = false, timestamp = 2),
            modifier = Modifier.padding(top = FinoraSpacing.m),
        )
        Box(Modifier.padding(top = FinoraSpacing.l)) { ChatInput(value = "", onValueChange = {}, onSend = {}) }
    }
}
