@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.finora.app.features.home

import com.finora.app.core.compat.lowercase
import com.finora.app.core.compat.uppercase
import com.finora.app.core.compat.titlecase

import com.finora.app.core.compat.currentTimeMillis

import org.koin.compose.viewmodel.koinViewModel
import com.finora.app.core.ui.formatTimeOrNullFr
import com.finora.app.ui.theme.heroInset
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.ui.theme.FinoraEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import com.finora.app.core.ui.finoraEnter
import com.finora.app.core.ui.FinoraBottomAction
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.key
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.RollingMoneyText
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive
import com.finora.app.core.time.DateTimeFormatter
import com.finora.app.core.compat.Locale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.finora.app.core.ui.ActionRow
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.Transaction
import com.finora.app.core.ui.formatTimeFr
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.HIDDEN_AMOUNT
import com.finora.app.core.ui.LocalAmountsHidden
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.TaskListRow
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.HealthScore
import com.finora.app.domain.model.ScoreTrend
import com.finora.app.features.transactions.AddTransactionFlow
import com.finora.app.features.transactions.TransactionsViewModel
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.card
import com.finora.app.ui.theme.heroMuted
import com.finora.app.ui.theme.tabular
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ChronoUnit

/**
 * Accueil answers three questions: how much do I have, how much can I spend today, what needs me.
 * Then two ways out (Bilan, Assistant) and one primary action. Adding opens the sheet in place.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = koinViewModel(),
    transactionsViewModel: TransactionsViewModel = koinViewModel(),
    onNavigateToSettings: () -> Unit = {},
    onNavigateToWaveInbox: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
    onNavigateToDuplicates: () -> Unit = {},
    onNavigateToBilan: () -> Unit = {},
    onNavigateToCapacity: () -> Unit = {},
    onNavigateToAssistant: () -> Unit = {},
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToRecurring: () -> Unit = {},
    onOpenTransaction: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val setupDismissed by viewModel.setupChecklistDismissed.collectAsState()
    val hidden = LocalAmountsHidden.current
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = rememberFinoraHaptics()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
        topBar = {
            // Editorial header: contextual eyebrow (today's date) + large title. The settings
            // circle sits on the same 20dp gutter as the hero card's edge.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FinoraSpacing.gutter)
                    .padding(top = FinoraSpacing.l, bottom = FinoraSpacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        todayEyebrow(state.payday),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        // Greets like a person would: "Bonsoir." from 18h until 5h.
                        // With the first name when we have a short one: "Bonsoir, Awa."
                        run {
                            val hello = com.finora.app.core.time.LocalTime.now().hour.let { h -> if (h >= 18 || h < 5) "Bonsoir" else "Bonjour" }
                            val first = state.userName?.trim()?.substringBefore(' ')?.takeIf { it.isNotEmpty() && it.length <= 12 }
                            if (first != null) "$hello, $first." else "$hello."
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                FinoraIconButton(
                    onClick = onNavigateToSettings,
                    icon = Icons.Rounded.Settings,
                    contentDescription = "Réglages",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        },
        bottomBar = {
            FinoraBottomAction(text = "Ajouter une opération", onClick = { showAdd = true })
        },
    ) { padding ->
        if (!state.isLoaded) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        // Lazy: on the first frame only the sections on screen are composed and measured;
        // "Comprendre et décider" and long "Aujourd'hui" lists wait until they scroll in.
        val pageScroll = androidx.compose.foundation.lazy.rememberLazyListState()
        com.finora.app.core.ui.ScrollToTopOnTabReselect(pageScroll)
        androidx.compose.foundation.lazy.LazyColumn(
            state = pageScroll,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = FinoraSpacing.xl),
        ) {
          item(key = "hero", contentType = "hero") {
            Box(Modifier.finoraEnter(0)) {
                BalanceHero(
                    balance = state.balance,
                    safeToSpendToday = state.safeToSpendToday,
                    todayExpense = state.todayExpense,
                    todayShare = state.todayShare,
                    hidden = hidden,
                    onToggleHidden = {
                        haptics.tick()
                        viewModel.setBalanceVisibility(hidden)
                    },
                )
            }
          }

            val setup = setupSteps(
                state,
                onAdd = { showAdd = true },
                onSalary = onNavigateToRecurring,
                onBudget = onNavigateToBudgets,
                onGoal = onNavigateToGoals,
            )
            if (!setupDismissed && setup.any { !it.done }) {
              item(key = "setup", contentType = "setup") {
                SetupChecklist(setup, onDismiss = { haptics.tick(); viewModel.dismissSetupChecklist() })
              }
            }

            val tasks = todoItems(state, hidden, onNavigateToWaveInbox, onNavigateToBudgets, onNavigateToDebts, onNavigateToDuplicates)
            if (tasks.isNotEmpty()) {
              item(key = "tasks", contentType = "tasks") {
               Column {
                SectionHeading("À faire", Modifier.padding(horizontal = FinoraSpacing.gutter))
                tasks.forEachIndexed { i, todo ->
                    TaskListRow(
                        title = todo.title,
                        status = todo.status,
                        onClick = todo.onClick,
                        statusTone = todo.tone,
                        hint = todo.hint,
                        showDivider = i < tasks.lastIndex,
                    )
                }
               }
              }
            }

          item(key = "today", contentType = "today") {
            // New entries grow the section smoothly instead of pushing everything down at once.
            Column(Modifier.finoraEnter(1).animateContentSize(tween(240, easing = FinoraEasing.Out))) {
                SectionHeading("Aujourd'hui", Modifier.padding(horizontal = FinoraSpacing.gutter))
                if (state.todayCount == 0) {
                    Text(
                        "Rien pour l'instant. Ce que vous ajoutez aujourd'hui apparaîtra ici.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = FinoraSpacing.gutter),
                    )
                } else {
                    TodayTotals(
                        expense = state.todayExpense,
                        income = state.todayIncome,
                        modifier = Modifier.padding(horizontal = FinoraSpacing.gutter).padding(bottom = FinoraSpacing.s),
                    )
                    val more = state.todayCount - state.todayEntries.size
                    // On a card, like the same rows in Opérations and every list in Plans.
                    com.finora.app.core.ui.FinoraGroup {
                        state.todayEntries.forEachIndexed { i, tx ->
                            key(tx.id) {
                                TodayRow(tx, state.categories[tx.categoryId], showDivider = i < state.todayEntries.lastIndex || more > 0) { onOpenTransaction(tx.id) }
                            }
                        }
                        if (more > 0) {
                            // A real link, not a dead caption: it opens the full list.
                            FinoraTextButton(
                                if (more == 1) "Voir l'autre opération" else "Voir les $more autres",
                                onClick = onNavigateToTransactions,
                                modifier = Modifier.padding(horizontal = FinoraSpacing.card - FinoraSpacing.s),
                            )
                        }
                    }
                }
            }
          }

          item(key = "decide", contentType = "decide") {
            Column(Modifier.finoraEnter(2)) {
                SectionHeading("Comprendre et décider", Modifier.padding(horizontal = FinoraSpacing.gutter))
                com.finora.app.core.ui.FinoraGroup {
                    // A first answer before opening: what is left this month; the health score word for the Assistant.
                    val hiddenAmounts = com.finora.app.core.ui.LocalAmountsHidden.current
                    val bilanLine = if (hiddenAmounts) null else if (state.monthNet >= 0)
                        "Il vous reste ${state.monthNet.formatFcfaFr()} ce mois-ci".frTypo()
                    else "Vous avez dépensé ${(-state.monthNet).formatFcfaFr()} de plus que gagné".frTypo()
                    ActionRow(title = "Bilan du mois", onClick = onNavigateToBilan, supporting = bilanLine, leadingIcon = Icons.Rounded.BarChart, accent = 2)
                    // Same supporting line as in Plans: one entry, one description.
                    ActionRow(title = "Ce que je peux financer", onClick = onNavigateToCapacity, supporting = "Crédit max, simulations", leadingIcon = Icons.Rounded.Calculate, accent = 1)
                    val score = state.healthScore?.value
                    val assistantLine = score?.let {
                        "Santé financière : $it sur 100 · " + when { it >= 70 -> "bonne"; it >= 40 -> "correcte"; else -> "à renforcer" }
                    }?.frTypo()
                    ActionRow(title = "Assistant", onClick = onNavigateToAssistant, supporting = assistantLine, leadingIcon = Icons.Rounded.Forum, accent = 0, showDivider = false)
                }
            }
          }
        }
    }

    AddTransactionFlow(
        viewModel = transactionsViewModel,
        showAdd = showAdd,
        onCloseAdd = { showAdd = false },
        snackbarHostState = snackbarHostState,
    )
}

private data class SetupStep(val title: String, val why: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val done: Boolean, val onClick: () -> Unit)

/** The four things that make Finora useful, in the order they pay off. */
private fun setupSteps(state: HomeUiState, onAdd: () -> Unit, onSalary: () -> Unit, onBudget: () -> Unit, onGoal: () -> Unit) = listOf(
    SetupStep("Ajouter une dépense", "Taxi, repas, crédit : dix secondes, depuis le bouton en bas.", Icons.Rounded.Add, state.hasOwnEntry, onAdd),
    SetupStep("Enregistrer votre salaire", "Paiements récurrents : il s'ajoutera seul chaque jour de paie.", Icons.Rounded.Repeat, state.hasIncomeRule, onSalary),
    SetupStep("Créer un budget", "Un plafond par catégorie, par exemple 40 000 FCFA de restaurant.", Icons.Rounded.PieChart, state.budgetCount > 0, onBudget),
    SetupStep("Fixer un objectif", "Mettre de côté pour un projet, à votre rythme.", Icons.Rounded.Flag, state.goals.isNotEmpty(), onGoal),
)

/**
 * "Premiers pas": a short guided setup on Accueil, so a new user sees what the app does and
 * where things live. Done steps stay, ticked; the card leaves when all are done or on "Masquer".
 */
@Composable
private fun SetupChecklist(steps: List<SetupStep>, onDismiss: () -> Unit) {
    val done = steps.count { it.done }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = FinoraSpacing.gutter, end = FinoraSpacing.gutter - FinoraSpacing.s),
        ) {
            // On the heading's baseline, not centred on its padded box (it sat too high).
            SectionHeading("Premiers pas · $done sur ${steps.size}", Modifier.weight(1f).alignByBaseline())
            FinoraTextButton("Masquer", onClick = onDismiss, modifier = Modifier.alignByBaseline())
        }
        com.finora.app.core.ui.FinoraGroup {
            steps.forEachIndexed { i, step ->
                ActionRow(
                    title = step.title,
                    onClick = step.onClick,
                    supporting = if (step.done) "Fait" else step.why.frTypo(),
                    leadingIcon = if (step.done) Icons.Rounded.CheckCircle else step.icon,
                    accent = i % 3,
                    showDivider = i < steps.lastIndex,
                )
            }
        }
    }
}

private data class Todo(
    val title: String,
    val status: String,
    val onClick: () -> Unit,
    val tone: FinoraTone = FinoraTone.Neutral,
    val hint: String? = null,
)

private fun todoItems(
    state: HomeUiState,
    hidden: Boolean,
    onWave: () -> Unit,
    onBudgets: () -> Unit,
    onDebts: () -> Unit,
    onDuplicates: () -> Unit,
): List<Todo> = buildList {
    if (state.pendingWaveCount > 0) add(Todo("Opérations Wave", "${state.pendingWaveCount} à valider", onWave))
    val over = state.budgetStatuses.count { it.isOverBudget }
    if (over > 0) add(Todo("Budgets", if (over == 1) "1 dépassé" else "$over dépassés", onBudgets, FinoraTone.Negative))
    val due = state.nextDebtPaymentDate
    if (due != null && state.totalIOwe > 0) {
        val days = ChronoUnit.DAYS.between(LocalDate.now(), due)
        val label = when {
            days < 0 -> "En retard"
            days == 0L -> "Aujourd'hui"
            days == 1L -> "Demain"
            // Close dates as a countdown, far ones without the year when it is this year.
            days <= 7L -> "Dans $days jours"
            due.year == LocalDate.now().year -> due.format(com.finora.app.core.time.DateTimeFormatter.ofPattern("d MMM", com.finora.app.core.compat.Locale.FRENCH))
            else -> due.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()
        }
        val amount = if (hidden) HIDDEN_AMOUNT else state.nextDebtPaymentAmount.formatFcfaFr()
        add(Todo("Prochain remboursement", label, onDebts, if (days <= 0) FinoraTone.Negative else FinoraTone.Neutral, amount))
    }
    if (state.duplicateCount > 0) add(Todo("Doublons possibles", "${state.duplicateCount} à vérifier", onDuplicates))
}

/** "Mercredi 9 décembre": the contextual eyebrow above the greeting. */
private fun todayEyebrow(payday: Int): String {
    val today = LocalDate.now()
    val date = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
        .replaceFirstChar { it.titlecase(Locale.FRENCH) }
    // A payday of 31 falls on the last day of shorter months.
    fun paydayOf(d: LocalDate) = payday.coerceIn(1, d.lengthOfMonth())
    val tomorrow = today.plusDays(1)
    return when {
        payday !in 1..31 -> date
        today.dayOfMonth == paydayOf(today) -> "$date · Jour de paie"
        tomorrow.dayOfMonth == paydayOf(tomorrow) -> "$date · Paie demain"
        else -> date
    }
}

/**
 * The one hero of Accueil: balance in display type (digits roll when it changes), the eye
 * toggle top-right, and "Disponible aujourd'hui" in a quieter inset panel. Static surface:
 * only the eye is pressable.
 */
@Composable
private fun BalanceHero(balance: Long, safeToSpendToday: Long, hidden: Boolean, onToggleHidden: () -> Unit, todayExpense: Long = 0L, todayShare: Long = 0L) {
    val cs = MaterialTheme.colorScheme
    val onHero = cs.onPrimary
    Column(
        Modifier
            .padding(horizontal = FinoraSpacing.gutter)
            .fillMaxWidth()
            .background(cs.primary, FinoraShapes.hero)
            // The eye's 48dp target hugs the top-right corner, so its glyph lines up optically
            // with the 24dp text inset instead of floating 24dp further in.
            .padding(start = FinoraSpacing.l, end = FinoraSpacing.s, top = FinoraSpacing.s, bottom = FinoraSpacing.l),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Solde", style = MaterialTheme.typography.titleSmall, color = cs.heroMuted, modifier = Modifier.weight(1f))
            FinoraIconButton(
                onClick = onToggleHidden,
                icon = if (hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                contentDescription = if (hidden) "Afficher les montants" else "Masquer les montants",
                iconColor = onHero,
            )
        }
        RollingMoneyText(
            balance,
            style = MaterialTheme.typography.displayLarge,
            color = onHero,
            unitColor = cs.heroMuted,
            modifier = Modifier.padding(end = FinoraSpacing.m),
        )
        Column(
            Modifier
                .padding(top = FinoraSpacing.m, end = FinoraSpacing.m)
                .fillMaxWidth()
                // A solid Leonardo step (1.3:1) instead of a 10% overlay, which gave 1.37 in light and 1.19 in dark.
                .background(cs.heroInset, FinoraShapes.small)
                .padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.sm)
                // Read as one sentence: "Disponible aujourd'hui, 4 500 francs CFA".
                .semantics(mergeDescendants = true) {},
        ) {
            Text("Disponible aujourd'hui", style = MaterialTheme.typography.labelMedium, color = cs.heroMuted)
            RollingMoneyText(
                safeToSpendToday,
                style = MaterialTheme.typography.displaySmall,
                tone = if (safeToSpendToday < 0) FinoraTone.Negative else FinoraTone.Neutral,
                color = onHero,
                unitColor = cs.heroMuted,
            )
            // A zero or negative figure alone feels like a verdict: say why, kindly.
            if (safeToSpendToday <= 0 && !hidden) {
                Text(
                    // Say the real reason: today's share already spent (it comes back tomorrow),
                    // or nothing left once upcoming bills are set aside.
                    (if (todayShare > 0L && todayExpense > 0L)
                        "Vous avez dépensé ${todayExpense.formatFcfaFr()} aujourd'hui, plus que la part du jour. Le montant repart demain."
                    else "Vos charges à venir passent d'abord : mieux vaut attendre la paie pour les dépenses non essentielles.").frTypo(),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.heroMuted,
                    modifier = Modifier.padding(top = FinoraSpacing.xs),
                )
            }
        }
    }
}

/** "Dépensé −12 500 FCFA   Gagné +50 000 FCFA": wraps to two lines at large text sizes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayTotals(expense: Long, income: Long, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        // "Dépensé 0 FCFA" on a payday says nothing: show only what happened.
        if (expense > 0 || income == 0L) TotalPair("Dépensé", expense, FinoraTone.Negative)
        if (income > 0) TotalPair("Gagné", income, FinoraTone.Positive)
    }
}

@Composable
private fun TotalPair(label: String, amount: Long, tone: FinoraTone) {
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RollingMoneyText(amount, style = MaterialTheme.typography.titleSmall, tone = tone, color = toneColor(tone))
    }
}

@Composable
private fun toneColor(tone: FinoraTone) = when (tone) {
    FinoraTone.Positive -> MaterialTheme.colorScheme.positive
    FinoraTone.Negative -> MaterialTheme.colorScheme.negative
    FinoraTone.Neutral -> MaterialTheme.colorScheme.onSurface
}

/** One of today's operations: name on one line (ellipsis), time, signed tabular amount. */
@Composable
private fun TodayRow(tx: Transaction, category: com.finora.app.domain.model.Category?, showDivider: Boolean, onClick: () -> Unit) {
    val income = tx.type == TransactionType.INCOME
    FinoraRow(onClick = onClick, onClickLabel = "Ouvrir", showDivider = showDivider) {
        // Same tile as the row in Opérations: one operation looks the same on both screens.
        com.finora.app.core.ui.CategoryTile(category?.id, category?.icon)
        Column(Modifier.weight(1f)) {
            val title = com.finora.app.features.transactions.transactionTitle(tx, category)
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(category?.name?.takeIf { it != title }, tx.occurredAt.formatTimeOrNullFr()).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        MoneyText(tx.amountPositive, style = MaterialTheme.typography.titleSmall, tone = if (income) FinoraTone.Positive else FinoraTone.Negative)
    }
}

@Preview
@Composable
private fun BalanceHeroPreview() = FinoraTheme {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(vertical = FinoraSpacing.m)) {
        BalanceHero(balance = 1_250_000, safeToSpendToday = 18_500, hidden = false, onToggleHidden = {})
        TodayTotals(12_500, 50_000, Modifier.padding(FinoraSpacing.gutter))
        TodayRow(
            Transaction(id = 1, occurredAt = currentTimeMillis(), amountPositive = 2_500, type = TransactionType.EXPENSE, categoryId = 1, merchant = "Boulangerie du marché Kermel, rue Félix Faure"),
            category = null,
            showDivider = false,
        ) {}
    }
}
