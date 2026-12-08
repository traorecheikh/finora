package com.finora.app.features.assistant

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ai.SimulationResult
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraMarkdownParser
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.features.home.HealthScoreSection
import com.finora.app.features.insights.ChartEmpty
import com.finora.app.features.insights.NetWorthSparkline
import com.finora.app.features.insights.RecommendationCard
import kotlinx.coroutines.flow.collectLatest
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

@Composable
fun AssistantScreen(
    initialPrompt: String? = null,
    viewModel: AssistantViewModel = hiltViewModel(),
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToRecurringRules: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToForecast: () -> Unit = {},
    onToggleBottomBar: (Boolean) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val chatListState = rememberLazyListState()
    var userMessage by rememberSaveable { mutableStateOf("") }
    var isChatOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) userMessage = initialPrompt
    }
    LaunchedEffect(Unit) { onToggleBottomBar(true) }
    DisposableEffect(Unit) { onDispose { onToggleBottomBar(true) } }
    LaunchedEffect(state.chatHistory.size) {
        if (state.chatHistory.isNotEmpty()) chatListState.animateScrollToItem(state.chatHistory.size - 1)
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
    // Back closes the conversation before leaving the tab.
    BackHandler(enabled = isChatOpen) { isChatOpen = false }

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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.statusBarsPadding()) {
                FinoraTopBar(title = "Assistant", onBack = if (isChatOpen) ({ isChatOpen = false }) else null)
                if (!isChatOpen) {
                    ModeSelector(
                        selected = state.selectedMode,
                        onSelect = viewModel::onModeSelected,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        },
        bottomBar = {
            if (isChatOpen) {
                ChatInput(
                    value = userMessage,
                    onValueChange = { userMessage = it },
                    onSend = {
                        if (userMessage.isNotBlank()) {
                            viewModel.onSendMessage(userMessage)
                            userMessage = ""
                        }
                    }
                )
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.isLoading -> FinoraLoading()
                isChatOpen -> ChatList(state, chatListState)
                else -> Crossfade(state.selectedMode, label = "mode") { mode ->
                    when (mode) {
                        AssistantMode.ANALYSE -> AnalyseModeContent(
                            state = state,
                            onChatOpen = { isChatOpen = true },
                            onApplyInsight = viewModel::onApplyInsight,
                            onDismissInsight = viewModel::onDismissInsight,
                            actionLabelFor = viewModel::actionLabelFor
                        )
                        AssistantMode.PATRIMOINE -> PatrimoineModeContent(
                            state = state,
                            onConfigureIncomeRules = onNavigateToRecurringRules,
                            onAnchorClick = {
                                viewModel.onAnchorClicked(it)
                                isChatOpen = true
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSelector(selected: AssistantMode, onSelect: (AssistantMode) -> Unit, modifier: Modifier = Modifier) {
    val modes = AssistantMode.entries
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = mode == selected,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, modes.size)
            ) {
                Text(if (mode == AssistantMode.ANALYSE) "Analyse" else "Patrimoine")
            }
        }
    }
}

@Composable
private fun ChatList(state: AssistantUiState, listState: androidx.compose.foundation.lazy.LazyListState) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(state.chatHistory, key = { it.timestamp }) { ChatBubble(it) }
        if (state.isProcessing) item {
            CircularProgressIndicator(
                Modifier.padding(8.dp).size(20.dp).semantics { contentDescription = "Réponse en cours" },
                strokeWidth = 2.dp
            )
        }
    }
}

@Composable
private fun ChatInput(value: String, onValueChange: (String) -> Unit, onSend: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val hint = "Votre question"
            FinoraTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = hint,
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.weight(1f).semantics { contentDescription = hint },
                shape = RoundedCornerShape(24.dp)
            )
            FilledIconButton(onClick = onSend, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Envoyer")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp).semantics { heading() }
    )
}

@Composable
private fun AssistantCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun AnalyseModeContent(
    state: AssistantUiState,
    onChatOpen: () -> Unit,
    onApplyInsight: (Insight) -> Unit,
    onDismissInsight: (Insight) -> Unit,
    actionLabelFor: (Insight) -> String
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item { AskCard(available = state.isAssistantAvailable, onClick = onChatOpen) }

        item {
            SectionTitle("Ce mois")
            MetricsGrid(
                listOf(
                    Metric("Disponible par jour", state.dailyDisposableIncome.formatFcfa(), if (state.dailyDisposableIncome >= 0L) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative),
                    Metric("Dépense par jour", state.burnRateDaily.formatFcfa(), if (state.burnRateDaily > state.dailyDisposableIncome && state.dailyDisposableIncome > 0L) MaterialTheme.colorScheme.warning else null),
                    Metric("Bilan", state.netFlowMonth.formatFcfa(), if (state.netFlowMonth >= 0L) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative),
                    Metric("Paie dans", "${state.daysUntilPayday} jours", if (state.daysUntilPayday <= 5) MaterialTheme.colorScheme.warning else null),
                    Metric("Budgets dépassés", "${state.budgetPressureCount}", if (state.budgetPressureCount == 0) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative)
                )
            )
        }

        if (state.insights.isNotEmpty()) {
            item { SectionTitle("Conseils") }
            items(state.insights) { RecommendationCard(it, actionLabelFor(it), { onApplyInsight(it) }, { onDismissInsight(it) }) }
        }

        state.simulationResult?.takeIf { it.goalResults.isNotEmpty() }?.let { result ->
            item { GoalsForecast(result, state.goals.associate { it.goal.id to it.goal.name }) }
        }

        item {
            val title = "Dépenses par catégorie"
            SectionTitle(title)
            AssistantCard { CategoryDonutChart(state.spendingDistribution, title) }
        }

        item {
            val title = "Dépenses sur 14 jours"
            SectionTitle(title)
            AssistantCard { DailySpendingBarChart(state.dailySpendingTrend, title) }
        }

        state.healthScore?.let { score ->
            item {
                SectionTitle("Santé financière")
                HealthScoreSection(score)
            }
        }
    }
}

@Composable
private fun AskCard(available: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = available,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Text(
                if (available) "Poser une question" else "Assistant indisponible",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            if (available) Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun GoalsForecast(result: SimulationResult, goalNames: Map<Long, String>) {
    SectionTitle("Vos objectifs")
    AssistantCard {
        Text(result.overallRecommendation, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        result.goalResults.forEach { goal ->
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            goalNames[goal.goalId]?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
            Text(goal.estimatedDateLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (goal.monthlySavingsDelta > 0L) {
                Text(
                    "+${goal.monthlySavingsDelta.formatFcfa()} par mois requis",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.warning
                )
            }
        }
    }
}

/** Bars of daily spending. Axis from 0, max label, first/last day, text summary for TalkBack. */
@Composable
fun DailySpendingBarChart(trend: List<DailySpend>, title: String) {
    if (trend.size < 2) {
        ChartEmpty(Modifier.fillMaxWidth())
        return
    }
    val max = trend.maxOf { it.amount }.coerceAtLeast(1L)
    val peak = trend.maxBy { it.amount }
    val summary = "$title : ${trend.first().day} → ${trend.last().day}, max ${peak.amount.formatFcfa()} (${peak.day})"
    val barColor = MaterialTheme.colorScheme.primary
    val axisStyle = MaterialTheme.typography.labelSmall
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = summary }) {
        Text(max.formatFcfa(), style = axisStyle, color = axisColor)
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).height(120.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            trend.forEach { day ->
                val fraction = (day.amount.toDouble() / max).toFloat().coerceIn(0f, 1f)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(fraction.coerceAtLeast(0.01f))
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (day.amount > 0) barColor.copy(alpha = 0.7f) else Color.Transparent)
                )
            }
        }
        HorizontalDivider(color = axisColor.copy(alpha = 0.3f))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(trend.first().day, style = axisStyle, color = axisColor)
            Text(trend.last().day, style = axisStyle, color = axisColor)
        }
    }
}

/** Share of spending per category; the legend lists every value as text. */
@Composable
fun CategoryDonutChart(distribution: List<CategorySpend>, title: String) {
    if (distribution.isEmpty()) {
        ChartEmpty(Modifier.fillMaxWidth())
        return
    }
    val total = distribution.sumOf { it.amount }
    val summary = "$title : " + distribution.joinToString { "${it.categoryName} ${(it.percentage * 100).toInt()} %" }
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = summary },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                var startAngle = -90f
                distribution.forEach { item ->
                    val sweep = item.percentage * 360f
                    drawArc(item.color, startAngle, sweep, useCenter = false, style = Stroke(width = 12.dp.toPx()))
                    startAngle += sweep
                }
            }
            Text(total.formatFcfa(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.width(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            distribution.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(item.color))
                    Spacer(Modifier.width(8.dp))
                    Text(item.categoryName, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${(item.percentage * 100).toInt()} %", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

@Composable
fun PatrimoineModeContent(
    state: AssistantUiState,
    onConfigureIncomeRules: () -> Unit,
    onAnchorClick: (InsightAnchor) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            val label = "Patrimoine"
            AssistantCard {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    state.currentNetWorth.formatFcfa(),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (state.currentNetWorth >= 0L) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
                )
                Text(
                    "${"%.1f".format(state.liquidityRatio)} mois de dépenses couverts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                NetWorthTrend(state, label, onAnchorClick)
            }
        }

        item {
            SectionTitle("Prévisions")
            AssistantCard {
                if (state.projectionSetupBlocked) {
                    Text("Ajoutez la date de vos revenus", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.warning)
                    Button(onClick = onConfigureIncomeRules, modifier = Modifier.heightIn(min = 48.dp)) { Text("Compléter") }
                } else {
                    ProjectionRow("Dans 30 jours", state.projectedNetWorth30d, state.currentNetWorth)
                    ProjectionRow("Dans 6 mois", state.projectedNetWorth6m, state.currentNetWorth)
                    ProjectionRow("Dans 1 an", state.projection1y, state.currentNetWorth)
                }
            }
        }

        item {
            SectionTitle("Épargne de secours")
            EmergencyFundCard(state)
        }
    }
}

@Composable
private fun NetWorthTrend(state: AssistantUiState, label: String, onAnchorClick: (InsightAnchor) -> Unit) {
    val trend = state.netWorthTrend
    NetWorthSparkline(
        points = trend,
        animationProgress = 1f,
        summaryLabel = label,
        showAxis = true,
        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp).height(100.dp)
    )
    // Notable peaks/dips as tappable chips under the chart (opens the chat about that day).
    val anchors = state.anchors.filter { it.dayIndex in trend.indices }
    if (trend.size >= 2 && anchors.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            anchors.take(3).forEach { anchor ->
                AssistChip(
                    onClick = { onAnchorClick(anchor) },
                    label = { Text("${anchor.formattedDate} · ${anchor.label}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = AssistChipDefaults.assistChipColors(
                        labelColor = if (anchor.type == AnchorType.PEAK) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.warning
                    )
                )
            }
        }
    }
}

@Composable
private fun EmergencyFundCard(state: AssistantUiState) {
    val target = state.emergencyFundTarget.coerceAtLeast(1L)
    val progress = (state.currentNetWorth.coerceIn(0L, target).toDouble() / target).toFloat()
    val color = when {
        progress >= 1f -> MaterialTheme.colorScheme.positive
        progress >= 0.6f -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.warning
    }
    AssistantCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "Cible ${state.emergencyFundTarget.formatFcfa()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("${(progress * 100).toInt()} %", style = MaterialTheme.typography.labelLarge, color = color)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        if (state.emergencyFundGap > 0L) {
            Text(
                "Manque ${state.emergencyFundGap.formatFcfa()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProjectionRow(label: String, projected: Long, current: Long) {
    val diff = projected - current
    val color = if (diff >= 0) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(projected.formatFcfa(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Text(
            (if (diff >= 0) "+" else "") + diff.formatFcfa(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

private data class Metric(val title: String, val value: String, val color: Color?)

@Composable
private fun MetricsGrid(metrics: List<Metric>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        metrics.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { metric ->
                    AssistantCard(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(metric.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            metric.value,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = metric.color ?: MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ChatBubble(message: Message) {
    val fromUser = message.isFromUser
    val bgColor = if (fromUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val textColor = if (fromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val shape = if (fromUser) RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (fromUser) Alignment.End else Alignment.Start) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!fromUser) Avatar(Icons.Rounded.AutoAwesome)
            Surface(
                color = bgColor,
                shape = shape,
                modifier = Modifier.widthIn(max = 300.dp).let { if (fromUser) it else it.border(1.dp, MaterialTheme.colorScheme.surfaceVariant, shape) }
            ) {
                Text(
                    text = FinoraMarkdownParser.parse(message.text),
                    modifier = Modifier.padding(16.dp, 12.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = textColor
                )
            }
            if (fromUser) Avatar(Icons.Rounded.Person)
        }
    }
}

@Composable
private fun Avatar(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
