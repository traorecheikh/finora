package com.finora.app.features.assistant

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.activity.compose.BackHandler
import com.finora.app.core.ui.FinoraMarkdownParser
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatFcfa
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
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
    var userMessage by remember { mutableStateOf("") }
    var isChatFocused by remember { mutableStateOf(false) }
    var showAdvancedMetrics by remember { mutableStateOf(false) }

    LaunchedEffect(isChatFocused) { onToggleBottomBar(!isChatFocused) }
    DisposableEffect(Unit) { onDispose { onToggleBottomBar(true) } }
    BackHandler(enabled = isChatFocused) { isChatFocused = false }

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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (isChatFocused) "Conversation" else "Assistant Finora", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                navigationIcon = { if (isChatFocused) IconButton(onClick = { isChatFocused = false }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            AnimatedContent(
                targetState = isChatFocused,
                transitionSpec = {
                    (slideInVertically { if (targetState) it else -it } + fadeIn()).togetherWith(slideOutVertically { if (targetState) -it else it } + fadeOut())
                },
                label = "ChatExpansion",
                modifier = Modifier.fillMaxSize()
            ) { focused ->
                if (focused) {
                    Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                        LazyColumn(
                            state = chatListState,
                            modifier = Modifier.fillMaxSize().padding(bottom = 88.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(state.chatHistory, key = { it.timestamp }) { ChatBubble(it) }
                            if (state.isProcessing) item { CircularProgressIndicator(Modifier.padding(8.dp).size(20.dp), strokeWidth = 2.dp) }
                        }
                    }
                } else {
                    val metricCards = listOf(
                        AssistantMetricCardData(
                            title = "Reste à vivre mensuel",
                            value = state.monthlyDisposableIncome.formatFcfa(),
                            subtitle = "Après charges essentielles",
                            color = if (state.monthlyDisposableIncome >= 0L) FinoraGreen else FinoraRed,
                            explainer = "Montant disponible ce mois après dépenses déjà enregistrées."
                        ),
                        AssistantMetricCardData(
                            title = "Reste à vivre journalier",
                            value = state.dailyDisposableIncome.formatFcfa(),
                            subtitle = "Budget quotidien restant",
                            color = if (state.dailyDisposableIncome >= 0L) FinoraGreen else FinoraRed,
                            explainer = "Reste à vivre mensuel réparti sur les jours restants du mois."
                        ),
                        AssistantMetricCardData(
                            title = "Marge de manoeuvre",
                            value = state.treasuryMargin.formatFcfa(),
                            subtitle = "Buffer prudent",
                            color = if (state.treasuryMargin > 0L) FinoraBlue else FinoraRed,
                            explainer = "Point bas projeté moins réserves d'objectifs, dépassements et buffer de confiance."
                        ),
                        AssistantMetricCardData(
                            title = "Flux net mensuel",
                            value = state.netFlowMonth.formatFcfa(),
                            subtitle = "Mois en cours",
                            color = if (state.netFlowMonth >= 0L) FinoraGreen else FinoraRed,
                            explainer = "Revenus du mois moins dépenses du mois."
                        ),
                        AssistantMetricCardData(
                            title = "Flux net 30 jours",
                            value = state.netFlow30d.formatFcfa(),
                            subtitle = "Glissant",
                            color = if (state.netFlow30d >= 0L) FinoraGreen else FinoraRed,
                            explainer = "Revenus - dépenses sur les 30 derniers jours."
                        ),
                        AssistantMetricCardData(
                            title = "Flux net 90 jours",
                            value = state.netFlow90d.formatFcfa(),
                            subtitle = "Tendance longue",
                            color = if (state.netFlow90d >= 0L) FinoraGreen else FinoraRed,
                            explainer = "Revenus - dépenses sur les 90 derniers jours."
                        ),
                        AssistantMetricCardData(
                            title = "Burn rate mensuel",
                            value = state.burnRateMonthly.formatFcfa(),
                            subtitle = "Dépenses 30j",
                            color = FinoraOrange,
                            explainer = "Total des dépenses sur les 30 derniers jours."
                        ),
                        AssistantMetricCardData(
                            title = "Autonomie trésorerie",
                            value = if (state.isRunwayCapped) "${state.cashRunwayDays}+ jours" else "${state.cashRunwayDays} jours",
                            subtitle = "Avant solde négatif",
                            color = if (state.isRunwayCapped || state.cashRunwayDays >= 30) FinoraGreen else FinoraOrange,
                            explainer = "Nombre de jours avant solde négatif selon la projection actuelle."
                        ),
                        AssistantMetricCardData(
                            title = "Volatilité dépenses",
                            value = "${"%.1f".format(state.expenseVolatility30d)}%",
                            subtitle = "30 derniers jours",
                            color = if (state.expenseVolatility30d <= 35.0) FinoraGreen else FinoraOrange,
                            explainer = "Variabilité quotidienne des dépenses sur 30 jours."
                        ),
                        AssistantMetricCardData(
                            title = "Volatilité revenus",
                            value = "${"%.1f".format(state.incomeVolatility90d)}%",
                            subtitle = "90 derniers jours",
                            color = if (state.incomeVolatility90d <= 45.0) FinoraGreen else FinoraOrange,
                            explainer = "Variabilité quotidienne des revenus sur 90 jours."
                        ),
                        AssistantMetricCardData(
                            title = "Point bas projeté",
                            value = state.projectedLowestPoint90d.formatFcfa(),
                            subtitle = "Projection 90 jours",
                            color = if (state.projectedLowestPoint90d >= 0L) FinoraGreen else FinoraRed,
                            explainer = "Solde le plus bas attendu sur la projection."
                        ),
                        AssistantMetricCardData(
                            title = "Risque solde négatif",
                            value = "${state.negativeBalanceRiskPercent90d}%",
                            subtitle = "Probabilité 90j",
                            color = when {
                                state.negativeBalanceRiskPercent90d < 20 -> FinoraGreen
                                state.negativeBalanceRiskPercent90d < 50 -> FinoraOrange
                                else -> FinoraRed
                            },
                            explainer = "Probabilité pondérée d’atteindre un solde négatif sur 90 jours."
                        ),
                        AssistantMetricCardData(
                            title = "Score stabilité",
                            value = "${state.stabilityScore}/100",
                            subtitle = "Indice global",
                            color = when {
                                state.stabilityScore >= 75 -> FinoraGreen
                                state.stabilityScore >= 50 -> FinoraOrange
                                else -> FinoraRed
                            },
                            explainer = "Score synthétique basé sur flux, budgets et runway."
                        )
                    )
                    val keyMetricCards = metricCards.take(6)
                    val advancedMetricCards = metricCards.drop(6)

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        item { Text("TABLEAU DE BORD", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp, fontWeight = FontWeight.Bold), color = FinoraBlue.copy(alpha = 0.6f)) }
                        item {
                            Card(Modifier.fillMaxWidth().height(180.dp), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)) {
                                Column(Modifier.padding(20.dp)) {
                                    Text("PATRIMOINE NET ACTUEL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(state.currentNetWorth.formatFcfa(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = if (state.currentNetWorth >= 0L) FinoraGreen else FinoraRed)
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Projection 30 jours", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            state.projectedNetWorth30d.formatFcfa(),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (state.projectedNetWorth30d >= state.currentNetWorth) FinoraGreen else FinoraRed
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    com.finora.app.features.insights.NetWorthSparkline(points = state.netWorthTrend, animationProgress = 1f, modifier = Modifier.fillMaxWidth().weight(1f))
                                }
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                                com.finora.app.features.insights.TrendCard("Épargne", "${"%.1f".format(state.savingsRate30d)}%", "vs mois dernier", FinoraGreen, Modifier.weight(1f))
                                com.finora.app.features.insights.TrendCard("Intelligence", "Gamma", "Finora Intelligence", FinoraBlue, Modifier.weight(1f))
                            }
                        }
                        item {
                            Text(
                                "MÉTRIQUES CLÉS",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistantMetricsGrid(keyMetricCards)
                                if (advancedMetricCards.isNotEmpty()) {
                                    TextButton(
                                        onClick = { showAdvancedMetrics = !showAdvancedMetrics },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(if (showAdvancedMetrics) "Masquer les métriques avancées" else "Afficher les métriques avancées")
                                    }
                                    if (showAdvancedMetrics) {
                                        Text(
                                            "MÉTRIQUES AVANCÉES",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                letterSpacing = 1.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        AssistantMetricsGrid(advancedMetricCards)
                                    }
                                }
                            }
                        }
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { isChatFocused = true },
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = FinoraBlue),
                                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                            ) {
                                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White) }
                                    Spacer(Modifier.width(16.dp))
                                    Column {
                                        Text("Parler à Finora", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                        Text("Posez une question sur vos finances.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                                    }
                                }
                            }
                        }
                        if (state.insights.isNotEmpty()) {
                            item { Text("SIGNAUX PRIORITAIRES", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            items(state.insights) { com.finora.app.features.insights.RecommendationCard(it, viewModel.actionLabelFor(it), { viewModel.onApplyInsight(it) }, { viewModel.onDismissInsight(it) }) }
                        }
                    }
                }
            }

            if (isChatFocused) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(),
                    tonalElevation = 8.dp,
                    shadowElevation = 16.dp
                ) {
                    Row(Modifier.padding(16.dp).imePadding(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FinoraTextField(value = userMessage, onValueChange = { userMessage = it }, placeholder = "Demander à Finora...", modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp))
                        IconButton(onClick = { if (userMessage.isNotBlank()) { viewModel.onSendMessage(userMessage); userMessage = ""; isChatFocused = true } }, modifier = Modifier.clip(CircleShape).background(FinoraBlue).size(48.dp)) { Icon(Icons.AutoMirrored.Rounded.Send, null, tint = Color.White) }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatBubble(message: Message) {
    val alignment = if (message.isFromUser) Alignment.End else Alignment.Start
    val bgColor = if (message.isFromUser) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val textColor = if (message.isFromUser) Color.White else MaterialTheme.colorScheme.onSurface
    val shape = if (message.isFromUser) RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!message.isFromUser) Box(Modifier.size(32.dp).clip(CircleShape).background(FinoraBlue.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp), tint = FinoraBlue) }
            Surface(color = bgColor, shape = shape, modifier = Modifier.widthIn(max = 300.dp).let { if (message.isFromUser) it else it.border(1.dp, MaterialTheme.colorScheme.surfaceVariant, shape) }) {
                Text(text = FinoraMarkdownParser.parse(message.text), modifier = Modifier.padding(16.dp, 12.dp), style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp, letterSpacing = 0.2.sp), color = textColor)
            }
            if (message.isFromUser) Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Person, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

private data class AssistantMetricCardData(
    val title: String,
    val value: String,
    val subtitle: String,
    val color: Color,
    val explainer: String
)

@Composable
private fun AssistantMetricsGrid(metrics: List<AssistantMetricCardData>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        metrics.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { item ->
                    AssistantMetricCard(item, Modifier.weight(1f))
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AssistantMetricCard(
    metric: AssistantMetricCardData,
    modifier: Modifier = Modifier
) {
    var showInfo by remember { mutableStateOf(false) }
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = metric.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { showInfo = true }, modifier = Modifier.size(20.dp)) {
                    Icon(Icons.Rounded.Info, contentDescription = "Info", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = metric.value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = metric.color
            )
            Text(
                text = metric.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (showInfo) {
                AlertDialog(
                    onDismissRequest = { showInfo = false },
                    confirmButton = {
                        TextButton(onClick = { showInfo = false }) { Text("OK") }
                    },
                    title = { Text(metric.title) },
                    text = { Text(metric.explainer) }
                )
            }
        }
    }
}
