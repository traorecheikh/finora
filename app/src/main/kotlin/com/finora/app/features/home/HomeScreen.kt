package com.finora.app.features.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.HIDDEN_AMOUNT
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.*
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive
import com.finora.app.ui.theme.warning
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    onNavigateToForecast: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToAddTransaction: () -> Unit = {},
    onNavigateToWaveInbox: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToAssistant: (String?) -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
    onNavigateToInsights: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = onNavigateToSettings,
) {
    val state by viewModel.uiState.collectAsState()
    val visible = state.isBalanceVisible
    fun money(v: Long) = if (visible) v.formatFcfa() else HIDDEN_AMOUNT

    val weekly = state.weeklyReviewData
    if (state.showWeeklyReview && weekly != null) {
        WeeklyReviewSheet(
            data = weekly,
            isVisible = visible,
            onDismiss = { viewModel.dismissWeeklyReview() },
            onAdjustBudgets = onNavigateToBudgets
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNavigateToAddTransaction,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Ajouter") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        }
    ) { padding ->
        if (!state.isLoaded) {
            FinoraLoading(Modifier.padding(padding).padding(top = 48.dp))
            return@Scaffold
        }
        val attention = attentionItems(state, ::money, onNavigateToWaveInbox, onNavigateToDebts, onNavigateToBudgets, onNavigateToAssistant)

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 24.dp, bottom = 120.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        state.userName?.takeIf { it.isNotBlank() }?.let { "Bonjour, $it" } ?: "Bonjour",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    IconButton(onClick = { viewModel.setBalanceVisibility(!visible) }) {
                        Icon(
                            if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (visible) "Masquer les montants" else "Afficher les montants"
                        )
                    }
                }
            }

            item { BalanceCard(balance = money(state.balance), today = money(state.safeToSpendToday), todayPositive = state.safeToSpendToday > 0) }

            item { SectionHeader("À voir") }
            if (attention.isEmpty()) {
                item {
                    Text("Rien à signaler", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
                }
            } else {
                items(attention) { AttentionRow(it) }
            }

            item { SectionHeader("Objectifs", "Voir", onNavigateToGoals) }
            if (state.goals.isEmpty()) {
                item { TextButton(onClick = onNavigateToGoals, modifier = Modifier.heightIn(min = 48.dp)) { Text("Créer un objectif") } }
            } else {
                items(state.goals.take(3), key = { "goal-${it.id}" }) { GoalRow(it, onNavigateToGoals) }
            }
        }
    }
}

private enum class Urgency { High, Medium, Normal }

private data class AttentionItem(
    val icon: ImageVector,
    val text: String,
    val urgency: Urgency,
    val onClick: () -> Unit,
)

private fun attentionItems(
    state: HomeUiState,
    money: (Long) -> String,
    onWave: () -> Unit,
    onDebts: () -> Unit,
    onBudgets: () -> Unit,
    onAssistant: (String?) -> Unit,
): List<AttentionItem> = buildList {
    if (state.pendingWaveCount > 0) {
        val n = state.pendingWaveCount
        add(AttentionItem(Icons.Rounded.Wallet, if (n == 1) "1 opération Wave à valider" else "$n opérations Wave à valider", Urgency.Normal, onWave))
    }
    val over = state.budgetStatuses.count { it.isOverBudget }
    if (over > 0) {
        add(AttentionItem(Icons.Rounded.PieChart, if (over == 1) "Budget dépassé" else "$over budgets dépassés", Urgency.High, onBudgets))
    }
    val due = state.nextDebtPaymentDate
    if (due != null && state.totalIOwe > 0) {
        val days = ChronoUnit.DAYS.between(LocalDate.now(), due)
        val whenLabel = when {
            days < 0 -> "en retard"
            days == 0L -> "aujourd'hui"
            days == 1L -> "demain"
            else -> due.format(DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH))
        }
        add(AttentionItem(Icons.Rounded.Payments, "Dette ${money(state.nextDebtPaymentAmount)}, $whenLabel", if (days <= 1) Urgency.High else Urgency.Medium, onDebts))
    }
    state.insights.take(2).forEach { insight ->
        val urgency = when (insight.urgency.lowercase()) {
            "critique" -> Urgency.High
            "élevée" -> Urgency.Medium
            else -> Urgency.Normal
        }
        add(AttentionItem(Icons.Rounded.Lightbulb, insight.title, urgency) { onAssistant(insight.action) })
    }
}

@Composable
private fun AttentionRow(item: AttentionItem) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = item.onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(item.text, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            UrgencyChip(item.urgency)
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Urgency as text, not only as color (H12). */
@Composable
private fun UrgencyChip(urgency: Urgency) {
    val (label, color) = when (urgency) {
        Urgency.High -> "Urgent" to MaterialTheme.colorScheme.negative
        Urgency.Medium -> "Bientôt" to MaterialTheme.colorScheme.warning
        Urgency.Normal -> return
    }
    Text(
        label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .padding(horizontal = 4.dp)
    )
}

/** Plain balance card: total balance and what can be spent today (H1, H11). */
@Composable
private fun BalanceCard(balance: String, today: String, todayPositive: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 140.dp).padding(20.dp)) {
            Text("Solde", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(balance, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Disponible aujourd'hui",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    today,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (todayPositive) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
                )
            }
        }
    }
}

@Composable
private fun GoalRow(goal: Goal, onClick: () -> Unit) {
    val progress = if (goal.targetAmount > 0) (goal.currentAmount.toFloat() / goal.targetAmount).coerceIn(0f, 1f) else 0f
    val percent = (progress * 100).toInt()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Row {
            Text(goal.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$percent %", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
fun SectionHeader(title: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.semantics { heading() }
        )
        if (actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

/** Score card, also shown by the assistant. */
@Composable
fun HealthScoreSection(score: HealthScore, history: List<HealthScoreHistory> = emptyList()) {
    val cs = MaterialTheme.colorScheme
    val color = when {
        score.value >= 75 -> cs.positive
        score.value >= 50 -> cs.warning
        else -> cs.negative
    }
    val trend = when (score.trend) {
        ScoreTrend.IMPROVING -> "En hausse"
        ScoreTrend.DECLINING -> "En baisse"
        ScoreTrend.STABLE -> "Stable"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                    CircularProgressIndicator(progress = { score.value / 100f }, color = color, strokeWidth = 6.dp, modifier = Modifier.fillMaxSize())
                    Text("${score.value}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Santé financière", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(trend, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            score.components.forEach { comp ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(comp.description, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("${(comp.score * 100).toInt()} %", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
            if (history.size >= 3) {
                Text(
                    "${history.first().score} → ${history.last().score}",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

/** Balance trend line, also shown by the assistant. Announced as a one-line summary (H10). */
@Composable
fun SparklineCard(values: List<Long>) {
    if (values.size < 2) return
    val change = values.last() - values.first()
    val color = if (change >= 0) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
    val changeText = (if (change >= 0) "+" else "") + change.formatFcfa()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(20.dp).clearAndSetSemantics { contentDescription = "Solde sur 30 jours : $changeText" }) {
            Row(Modifier.fillMaxWidth()) {
                Text("30 jours", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(changeText, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = color)
            }
            Spacer(Modifier.height(12.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(48.dp)) {
                val max = values.max().toDouble()
                val min = values.min().toDouble()
                val range = (max - min).coerceAtLeast(1.0)
                val path = Path()
                values.forEachIndexed { i, v ->
                    val x = i.toFloat() / (values.size - 1) * size.width
                    val y = size.height - (((v - min) / range).toFloat() * size.height)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
    }
}

@Composable
fun WeeklyReviewSheet(
    data: WeeklyReviewData,
    onDismiss: () -> Unit,
    onAdjustBudgets: () -> Unit,
    isVisible: Boolean = true,
) {
    fun money(v: Long) = if (isVisible) v.formatFcfa() else HIDDEN_AMOUNT
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Votre semaine") {
        WeekLine("Revenus", money(data.weekIncome), MaterialTheme.colorScheme.positive)
        WeekLine("Dépenses", money(data.weekExpense), MaterialTheme.colorScheme.negative)
        if (data.topMerchants.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            data.topMerchants.take(3).forEach { (merchant, amount) ->
                WeekLine(merchant, money(amount), MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Fermer") }
            FinoraButton(onClick = { onDismiss(); onAdjustBudgets() }, text = "Budgets", modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun WeekLine(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.Bold, color = color)
    }
}
