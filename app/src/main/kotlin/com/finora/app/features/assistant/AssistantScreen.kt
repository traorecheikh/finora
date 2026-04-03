package com.finora.app.features.assistant

import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ai.SimulationResult
import com.finora.app.core.ui.FinoraMarkdownParser
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.features.goals.GoalItem
import com.finora.app.features.insights.RecommendationCard
import com.finora.app.features.insights.TrendCard
import com.finora.app.features.insights.NetWorthSparkline
import com.finora.app.features.home.SparklineCard
import com.finora.app.features.home.HealthScoreSection
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed
import kotlinx.coroutines.flow.collectLatest
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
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
    var userMessage by remember { mutableStateOf("") }
    var isChatFocused by remember { mutableStateOf(false) }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) {
            userMessage = initialPrompt
            isChatFocused = false
        }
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                TopAppBar(
                    title = { Text(if (isChatFocused) "Conversation" else "Mon Assistant Finora", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                    navigationIcon = { if (isChatFocused) IconButton(onClick = { isChatFocused = false }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
                if (!isChatFocused) {
                    SoftSegmentedControl(
                        selectedMode = state.selectedMode,
                        onModeSelected = { viewModel.onModeSelected(it) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = FinoraBlue, modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.height(16.dp))
                        Text("Analyse en cours...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                AnimatedContent(
                    targetState = if (isChatFocused) "CHAT" else state.selectedMode.name,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(300)) + scaleIn(initialScale = 0.98f)).togetherWith(fadeOut(animationSpec = tween(200)) + scaleOut(targetScale = 0.98f))
                    },
                    label = "ModeExpansion",
                    modifier = Modifier.fillMaxSize()
                ) { targetMode ->
                    when (targetMode) {
                        "CHAT" -> {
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
                        }
                        AssistantMode.ANALYSE.name -> {
                            AnalyseModeContent(
                                state = state,
                                onChatOpen = { isChatFocused = true },
                                onApplyInsight = { viewModel.onApplyInsight(it) },
                                onDismissInsight = { viewModel.onDismissInsight(it) },
                                actionLabelFor = { viewModel.actionLabelFor(it) }
                            )
                        }
                        AssistantMode.PATRIMOINE.name -> {
                            PatrimoineModeContent(
                                state = state,
                                onConfigureIncomeRules = onNavigateToRecurringRules,
                                onAnchorClickAction = { 
                                    viewModel.onAnchorClicked(it)
                                    isChatFocused = true
                                }
                            )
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
                        FinoraTextField(value = userMessage, onValueChange = { userMessage = it }, placeholder = "Demander conseil à Finora...", modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp))
                        IconButton(onClick = { if (userMessage.isNotBlank()) { viewModel.onSendMessage(userMessage); userMessage = ""; isChatFocused = true } }, modifier = Modifier.clip(CircleShape).background(FinoraBlue).size(48.dp)) { Icon(Icons.AutoMirrored.Rounded.Send, null, tint = Color.White) }
                    }
                }
            }
        }
    }
}

@Composable
fun SoftSegmentedControl(
    selectedMode: AssistantMode,
    onModeSelected: (AssistantMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(24.dp),
        color = FinoraBlue.copy(alpha = 0.05f)
    ) {
        Row(Modifier.fillMaxSize().padding(4.dp)) {
            AssistantMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                val bgColor by animateColorAsState(if (isSelected) FinoraBlue else Color.Transparent)
                val textColor by animateColorAsState(if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .background(bgColor)
                        .clickable { onModeSelected(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (mode == AssistantMode.ANALYSE) "Analyse" else "Patrimoine",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = textColor
                    )
                }
            }
        }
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
    val metricCards = listOf(
        AssistantMetricCardData(
            title = "Disponible aujourd'hui",
            value = state.dailyDisposableIncome.formatFcfa(),
            subtitle = "Après budget + récurrents",
            color = if (state.dailyDisposableIncome >= 0L) FinoraGreen else FinoraRed,
            explainer = "Limite quotidienne suggérée pour rester dans vos habitudes de consommation tout en tendant sereinement vers la fin du mois."
        ),
        AssistantMetricCardData(
            title = "Burn rate / jour",
            value = state.burnRateDaily.formatFcfa(),
            subtitle = "Dépense moyenne (30j)",
            color = if (state.burnRateDaily > state.dailyDisposableIncome && state.dailyDisposableIncome > 0L) FinoraOrange else FinoraBlue,
            explainer = "Moyenne de vos dépenses quotidiennes sur les 30 derniers jours. Sert à estimer votre rythme de consommation actuel."
        ),
        AssistantMetricCardData(
            title = "Performance mensuelle",
            value = state.netFlowMonth.formatFcfa(),
            subtitle = if (state.netFlowMonth < 0 && state.isNetFlowMonthSafe) "Consommation choisie" else "Flux net",
            color = if (state.netFlowMonth >= 0L) FinoraGreen else if (state.isNetFlowMonthSafe) FinoraBlue else FinoraRed,
            explainer = "Différence entre vos revenus et dépenses réelles sur le mois en cours."
        ),
        AssistantMetricCardData(
            title = "Marge de sécurité",
            value = state.treasuryMargin.formatFcfa(),
            subtitle = "Buffer opérationnel",
            color = FinoraBlue,
            explainer = "Capacité à absorber un imprévu. Calculée en soustrayant votre niveau habituel de dépenses mensuelles de votre solde actuel, déduction faite des dépassements de budgets."
        ),
        AssistantMetricCardData(
            title = "Avant salaire",
            value = "${state.daysUntilPayday} jours",
            subtitle = "Charges prévues: ${state.recurringUntilPayday.formatFcfa()}",
            color = if (state.daysUntilPayday <= 5) FinoraOrange else FinoraBlue,
            explainer = "Nombre de jours restants avant la prochaine paie et charges récurrentes prévues d'ici là."
        ),
        AssistantMetricCardData(
            title = "Budgets sous tension",
            value = "${state.budgetPressureCount}",
            subtitle = "Dépassement total: ${state.budgetOvershoot.formatFcfa()}",
            color = if (state.budgetPressureCount == 0) FinoraGreen else FinoraRed,
            explainer = "Nombre d'enveloppes dépassées et montant total d'excès à corriger pour rétablir la trajectoire."
        )
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. SAVINGS MOMENTUM
        item {
            SavingsMomentumSection(state.savingsMomentum)
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onChatOpen() },
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = FinoraBlue),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White) }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Conversation Mentore", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        Text("Échangeons sur ton futur financier.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
        }

        // 2. NEURAL SIMULATION
        state.simulationResult?.let {
            item {
                NeuralSimulationSection(it)
            }
        }

        // CHART 1: Category Distribution
        if (state.spendingDistribution.isNotEmpty()) {
            item {
                SectionTitle("RÉPARTITION DE TES HABITUDES")
                CategoryDonutChart(state.spendingDistribution)
            }
        }

        // CHART 2: Daily Spending Trend
        if (state.dailySpendingTrend.isNotEmpty()) {
            item {
                SectionTitle("RYTHME QUOTIDIEN (14J)")
                DailySpendingBarChart(state.dailySpendingTrend)
            }
        }

        // CHART 3: Health Score Breakdown
        state.healthScore?.let { score ->
            item {
                SectionTitle("SANTÉ FINANCIÈRE")
                HealthScoreSection(score)
            }
        }
        
        // INSIGHTS
        if (state.insights.isNotEmpty()) {
            item { SectionTitle("SIGNAUX PRIORITAIRES") }
            items(state.insights) { RecommendationCard(it, actionLabelFor(it), { onApplyInsight(it) }, { onDismissInsight(it) }) }
        }

        item { SectionTitle("VOTRE ÉTAT DE SANTÉ") }
        item {
            AssistantMetricsGrid(metricCards)
        }
    }
}

@Composable
fun SavingsMomentumSection(momentum: Float) {
    val infiniteTransition = rememberInfiniteTransition(label = "Pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Scale"
    )

    val label = when {
        momentum >= 0.9f -> "Momentum d'épargne d'élite"
        momentum >= 0.6f -> "Vitesse de croisière stable"
        else -> "Rythme de vie accéléré"
    }
    val color = when {
        momentum >= 0.9f -> FinoraGreen
        momentum >= 0.6f -> FinoraBlue
        else -> FinoraRed
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.1f))
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(14.dp).graphicsLayer { scaleX = pulseScale; scaleY = pulseScale }.clip(CircleShape).background(color)
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}

@Composable
fun NeuralSimulationSection(result: SimulationResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timeline, null, tint = FinoraBlue, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text("STRATÈGE DE VIE (ALGORITHMIQUE)", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp), color = Color.White.copy(alpha = 0.6f))
            }
            Text(
                text = result.overallRecommendation,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                color = Color.White
            )
            Text(
                text = "Projections calculées sur vos règles récurrentes et historique de 30 jours.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.6f)
            )
            result.goalResults.forEach { goalResult ->
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = goalResult.estimatedDateLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                    LinearProgressIndicator(
                        progress = { goalResult.confidenceScore },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = if (goalResult.confidenceScore > 0.7f) FinoraGreen else FinoraOrange,
                        trackColor = Color.White.copy(alpha = 0.1f)
                    )
                    if (goalResult.monthlySavingsDelta > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, null, tint = FinoraOrange, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Épargnez ${goalResult.monthlySavingsDelta.formatFcfa()} de plus/mois pour atteindre cet objectif à temps.",
                                style = MaterialTheme.typography.labelSmall,
                                color = FinoraOrange
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DailySpendingBarChart(trend: List<DailySpend>) {
    val maxSpend = trend.maxOfOrNull { it.amount }?.toDouble()?.coerceAtLeast(1.0) ?: 1.0
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                trend.forEach { daySpend ->
                    val barHeight = (daySpend.amount.toDouble() / maxSpend).toFloat().coerceIn(0.02f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(barHeight)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (daySpend.amount > maxSpend * 0.8) FinoraRed.copy(alpha = 0.6f) 
                                else FinoraBlue.copy(alpha = 0.6f)
                            )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(trend.first().day, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Flux journaliers", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(trend.last().day, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun CategoryDonutChart(distribution: List<CategorySpend>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    var startAngle = -90f
                    distribution.forEach { item: CategorySpend ->
                        val sweepAngle = item.percentage * 360f
                        drawArc(
                            color = item.color,
                            startAngle = startAngle,
                            sweepAngle = sweepAngle,
                            useCenter = false,
                            style = Stroke(width = 12.dp.toPx())
                        )
                        startAngle += sweepAngle
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Vie", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${(distribution.sumOf { it.amount }).formatFcfa()}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
            Spacer(Modifier.width(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                distribution.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(item.color))
                        Spacer(Modifier.width(8.dp))
                        Text(item.categoryName, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${(item.percentage * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}

@Composable
fun ResilienceScoreCard(state: AssistantUiState) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text("SCORE DE RÉSILIENCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${state.stabilityScore}/100", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black), color = FinoraBlue)
                }
                Box(Modifier.size(48.dp).clip(CircleShape).background(FinoraBlue.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Security, null, tint = FinoraBlue)
                }
            }
            Spacer(Modifier.height(20.dp))
            LinearProgressIndicator(
                progress = { state.stabilityScore / 100f },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                color = FinoraBlue,
                trackColor = FinoraBlue.copy(alpha = 0.1f)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Ce score évalue ta capacité à survivre à un choc financier sans changer ton mode de vie.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
fun PatrimoineModeContent(
    state: AssistantUiState,
    onConfigureIncomeRules: () -> Unit,
    onAnchorClickAction: (InsightAnchor) -> Unit
) {
    var showLiquidityInfo by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("VALEUR DE TON PATRIMOINE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(state.currentNetWorth.formatFcfa(), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = if (state.currentNetWorth >= 0L) FinoraGreen else FinoraRed)
                    Spacer(Modifier.height(16.dp))
                    
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WealthSmallMetric(
                            label = "Liquidité",
                            value = "${"%.1f".format(state.liquidityRatio)}x",
                            desc = "Mois de dépenses",
                            color = if (state.liquidityRatio > 3) FinoraGreen else FinoraOrange,
                            modifier = Modifier.weight(1f),
                            onClick = { showLiquidityInfo = true }
                        )
                        WealthSmallMetric(
                            label = "Diversité",
                            value = "${state.diversificationScore}%",
                            desc = "Sante répartition",
                            color = if (state.diversificationScore > 60) FinoraBlue else FinoraOrange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    
                    Spacer(Modifier.height(24.dp))
                    Text("TENDANCE 30 JOURS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth().height(100.dp)) {
                        val width = maxWidth
                        val height = maxHeight
                        val max = state.netWorthTrend.maxOrNull() ?: 0L
                        val min = state.netWorthTrend.minOrNull() ?: 0L
                        val range = (max - min).toDouble().coerceAtLeast(1.0)

                        NetWorthSparkline(points = state.netWorthTrend, animationProgress = 1f, modifier = Modifier.fillMaxSize())
                        
                        state.anchors.forEach { anchor ->
                            val x = (anchor.dayIndex.toFloat() / (state.netWorthTrend.size - 1).coerceAtLeast(1)) * width.value
                            val y = height.value - ((((state.netWorthTrend[anchor.dayIndex] - min).toDouble() / range).toFloat()) * height.value)
                            InsightBubble(
                                text = anchor.label,
                                color = if (anchor.type == AnchorType.PEAK) FinoraGreen else FinoraOrange,
                                onClick = { onAnchorClickAction(anchor) },
                                modifier = Modifier.offset(x = (x - 40).dp, y = (y - 35).dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionTitle("PROJECTIONS ALGORITHMIQUES")
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (state.projectionSetupBlocked) {
                        Text(
                            "Projection bloquée: configure l'échéance de ${state.projectionSetupMissingCount} revenu(x) récurrent(s).",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinoraOrange
                        )
                        FinoraButton(
                            onClick = onConfigureIncomeRules,
                            text = "Configurer mes revenus"
                        )
                    } else {
                        ProjectionRow("Dans 30 jours", state.projectedNetWorth30d, state.currentNetWorth)
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ProjectionRow("Dans 6 mois", state.projectedNetWorth6m, state.currentNetWorth, badge = "Réaliste")
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ProjectionRow("Dans 1 an", state.projection1y, state.currentNetWorth, badge = "Réaliste")
                    }
                }
            }
        }

        item {
            SectionTitle("RÉSILIENCE FINANCIÈRE")
            ResilienceScoreCard(state)
        }

        item {
            SectionTitle("FONDS DE SÉCURITÉ")
            EmergencyFundCard(state)
        }

        item {
            SectionTitle("TES AMBITIONS PATRIMONIALES")
        }

        item {
            PathwaysSection(state.pathways)
        }

        items(state.goals) { goalWithEta ->
            GoalItem(
                goal = goalWithEta.goal, 
                statusLabel = goalWithEta.statusLabel, 
                isDelayed = goalWithEta.isDelayed, 
                timeProgress = goalWithEta.timeProgress,
                onDelete = {}
            )
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = FinoraBlue.copy(alpha = 0.05f))
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = FinoraBlue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Ton parcours est unique. Finora apprend de chaque mouvement pour éclairer ta route vers l'indépendance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (showLiquidityInfo) {
        AlertDialog(
            onDismissRequest = { showLiquidityInfo = false },
            confirmButton = {
                TextButton(onClick = { showLiquidityInfo = false }) { Text("OK") }
            },
            title = { Text("Liquidité") },
            text = {
                Text(
                    "La liquidité (x) représente le nombre de mois de dépenses que votre patrimoine actuel peut couvrir. " +
                        "Exemple: 3.8x = environ 3,8 mois de dépenses. Cette métrique est maintenant incluse dans le score de santé financière."
                )
            }
        )
    }
}

@Composable
fun PathwaysSection(pathways: List<Pathway>) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        items(pathways) { pathway ->
            PathwayCard(pathway) {
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            }
        }
    }
}

@Composable
fun PathwayCard(pathway: Pathway, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .width(160.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(FinoraBlue.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(pathway.icon, null, tint = FinoraBlue, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(pathway.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(pathway.target.formatFcfa(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            
            val result = pathway.result
            if (result != null) {
                val color = if (result.confidenceScore > 0.7f) FinoraGreen else if (result.confidenceScore > 0.4f) FinoraOrange else FinoraRed
                Text(
                    text = if (result.confidenceScore > 0.7f) "Plutôt réaliste" else if (result.confidenceScore > 0.4f) "Possible avec effort" else "Horizon lointain",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = color
                )
            }
        }
    }
}

@Composable
fun WealthSmallMetric(
    label: String,
    value: String,
    desc: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val baseModifier = modifier
        .clip(RoundedCornerShape(16.dp))
        .background(color.copy(alpha = 0.05f))
    val clickableModifier = if (onClick != null) baseModifier.clickable(onClick = onClick) else baseModifier

    Column(clickableModifier.padding(12.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = color)
        Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
    }
}

@Composable
fun EmergencyFundCard(state: AssistantUiState) {
    val covered = (state.currentNetWorth.coerceAtLeast(0L)).coerceAtMost(state.emergencyFundTarget.coerceAtLeast(1L))
    val progress = (covered.toDouble() / state.emergencyFundTarget.coerceAtLeast(1L).toDouble()).toFloat().coerceIn(0f, 1f)
    val color = when {
        progress >= 1f -> FinoraGreen
        progress >= 0.6f -> FinoraBlue
        else -> FinoraOrange
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Objectif 6 mois de dépenses", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = color)
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(8.dp)),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                "Cible: ${state.emergencyFundTarget.formatFcfa()} · Écart: ${state.emergencyFundGap.formatFcfa()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Principal poste de dépense: ${state.topExpenseCategoryName} (${state.topExpenseCategoryShare}%)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ProjectionRow(label: String, projected: Long, current: Long, badge: String? = null) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (badge == "Hypothétique") FinoraBlue.copy(alpha = 0.12f) else FinoraGreen.copy(alpha = 0.12f)
                    ) {
                        Text(
                            badge,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (badge == "Hypothétique") FinoraBlue else FinoraGreen
                        )
                    }
                }
            }
            Text(projected.formatFcfa(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        val diff = projected - current
        val color = if (diff >= 0) FinoraGreen else FinoraRed
        Surface(shape = RoundedCornerShape(12.dp), color = color.copy(alpha = 0.1f)) {
            Text(
                (if (diff >= 0) "+" else "") + diff.formatFcfa(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}


@Composable
fun InsightBubble(
    text: String,
    color: Color = FinoraBlue,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.9f),
        tonalElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = color
        )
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
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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
