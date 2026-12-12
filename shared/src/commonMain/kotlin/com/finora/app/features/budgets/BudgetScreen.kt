package com.finora.app.features.budgets

import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.runtime.produceState
import com.finora.app.core.ui.groupedItem
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.card
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import com.finora.app.ui.theme.negative
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.ConfirmOnSave
import com.finora.app.core.ui.FinoraBottomAction
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.platform.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraCheckbox
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ConfirmationPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.CHOOSE_ANSWER
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.features.goals.AmountOfTarget
import com.finora.app.features.goals.percentLabel
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.tabular

private const val NEW_BUDGET = "Nouveau budget"
private const val ALL_SPENDING = "Toutes les dépenses"
private const val ONE_CATEGORY = "Une catégorie"
private const val CHOOSE_CATEGORY = "Choisissez une catégorie"
private const val LIMIT_QUESTION = "Combien au maximum ?"

@Composable
fun BudgetScreen(
    viewModel: BudgetViewModel = koinViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {}
) {
    ConfirmOnSave(viewModel.saveSignal)
    val statuses by viewModel.budgetStatuses.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editing = statuses.firstOrNull { it.budget.id == editingId }?.budget
    val snackbar = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbar)

    val latestCategories = androidx.compose.runtime.rememberUpdatedState(categories)
    LaunchedEffect(viewModel) {
        viewModel.deletedEvents.collect { budget ->
            undo.showAndAwait(budgetDeletedMessage(budget.categoryId, latestCategories.value), onUndo = { viewModel.undoDelete(budget) })
        }
    }

    if (adding || editing != null) {
        BudgetFlow(
            spentLastMonth = viewModel::spentLastMonth,
            spentByCategory = viewModel::spentByCategoryLast30Days,
            initial = editing,
            categories = categories,
            onDismiss = { adding = false; editingId = null },
            onDelete = editing?.let { b -> { viewModel.deleteBudget(b); editingId = null } },
            onConfirm = { period, scope, categoryId, limit, rollover ->
                if (editing == null) {
                    viewModel.addBudget(period, scope, categoryId, limit, rollover)
                } else {
                    viewModel.updateBudget(
                        editing.copy(period = period, scope = scope, categoryId = categoryId, limitAmount = limit, rolloverPolicy = rollover)
                    )
                }
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbar) },
        // Main action in the thumb zone, not in the top corner.
        bottomBar = { FinoraBottomAction(text = NEW_BUDGET, onClick = { adding = true }) },
        topBar = {
            FinoraTopBar(title = "Budgets", onBack = onNavigateBack) {
                FinoraTextButton("Historique", onClick = onNavigateToHistory)
            }
        }
    ) { padding ->
        if (isLoading) {
            FinoraLoading(Modifier.padding(padding))
        } else if (statuses.isEmpty()) {
            FinoraEmptyState(
                accent = 0,
                icon = Icons.Rounded.PieChart,
                title = "Aucun budget pour l'instant",
                body = "Fixez une limite : Finora vous prévient avant de la dépasser.".frTypo(),
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }
        BudgetList(
            statuses = statuses,
            categoryName = { id -> categories.find { it.id == id }?.name },
            categoryIcon = { id -> categories.find { it.id == id }?.icon },
            onOpen = { editingId = it },
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
private fun BudgetList(
    statuses: List<BudgetStatus>,
    categoryName: (Long?) -> String?,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    categoryIcon: (Long?) -> String? = { null },
) {
    val over = statuses.count { it.isOverBudget }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = FinoraSpacing.s, bottom = FinoraSpacing.xl)) {
        item(key = "spent") {
            // Supporting card: a summary, not a hero. The budgets below are the content.
            FinoraCard(
                tone = FinoraCardTone.Sage,
                modifier = Modifier
                    .padding(horizontal = FinoraSpacing.gutter)
                    .padding(bottom = FinoraSpacing.m)
                    .semantics(mergeDescendants = true) {},
            ) {
                Text("Dépensé", style = MaterialTheme.typography.labelMedium)
                // "Toutes les dépenses" already includes every category: with one, its figure is
                // the total (summing would count a category budget twice).
                val global = statuses.filter { it.budget.scope == BudgetScope.GLOBAL }
                val total = if (global.isNotEmpty()) global.maxOf { it.spent } else statuses.sumOf { it.spent }
                MoneyText(total, style = MaterialTheme.typography.displaySmall, color = LocalContentColor.current)
                Text(
                    listOfNotNull(
                        if (statuses.size == 1) "1 budget" else "${statuses.size} budgets",
                        when (over) {
                            0 -> null
                            1 -> "1 dépassé"
                            else -> "$over dépassés"
                        },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        itemsIndexed(statuses, key = { _, s -> s.budget.id }) { i, status ->
            // One card for the whole list (rounded only at its ends), like the groups on Plans and Réglages.
            Box(Modifier.groupedItem(i, statuses.lastIndex)) {
                BudgetRow(
                    status,
                    categoryName(status.budget.categoryId),
                    categoryIcon(status.budget.categoryId),
                    showDivider = i < statuses.lastIndex,
                ) { onOpen(status.budget.id) }
            }
        }
    }
}

@Composable
private fun BudgetRow(status: BudgetStatus, categoryName: String?, categoryIcon: String?, showDivider: Boolean, onClick: () -> Unit) {
    val fraction = if (status.effectiveLimit > 0L) (status.spent.toDouble() / status.effectiveLimit).toFloat() else 0f
    val percent = percentLabel(fraction)
    FinoraRow(onClick = onClick, showDivider = showDivider, onClickLabel = "Modifier le budget") {
        // The category's own tile, or the Budgets chart in sage for "Toutes les dépenses".
        val catId = status.budget.categoryId
        if (catId != null) com.finora.app.core.ui.CategoryTile(catId, categoryIcon)
        else com.finora.app.core.ui.IconBubble(androidx.compose.material.icons.Icons.Rounded.PieChart, accentKey = 0)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
                Text(
                    categoryName ?: ALL_SPENDING,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (status.isOverBudget) {
                    FinoraTag("Dépassé", tone = FinoraTone.Negative)
                } else {
                    Text(percent, style = MaterialTheme.typography.labelMedium.tabular, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            FinoraProgressBar(
                progress = fraction,
                tone = if (status.isOverBudget) FinoraTone.Negative else FinoraTone.Neutral,
                contentDescription = if (status.isOverBudget) "Budget dépassé, $percent utilisé" else "$percent utilisé",
            )
            AmountOfTarget(status.spent, status.effectiveLimit, trailing = if (status.budget.period == BudgetPeriod.WEEKLY) "par semaine" else "par mois")
            // The number that matters before spending: what is left (or by how much it is over).
            val left = status.effectiveLimit - status.spent
            val hidden = com.finora.app.core.ui.LocalAmountsHidden.current
            val leftAmount = if (hidden) com.finora.app.core.ui.HIDDEN_AMOUNT else kotlin.math.abs(left).formatFcfaFr()
            Text(
                // How long the rest has to last: 48 000 FCFA means more over 2 days than over 15.
                if (left >= 0) {
                    val days = status.daysLeft
                    when {
                        days == null -> "Reste $leftAmount"
                        days == 1 -> "Reste $leftAmount pour aujourd'hui"
                        else -> "Reste $leftAmount pour $days jours"
                    }
                } else "Dépassé de $leftAmount",
                // What is left is the figure people look for: full ink, not a footnote.
                style = MaterialTheme.typography.labelLarge,
                color = if (left < 0) MaterialTheme.colorScheme.negative else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

// Pages of the budget flow. CATEGORY only for a category budget.
private const val SCOPE = 1
private const val CATEGORY = 2
private const val PERIOD = 3
private const val LIMIT = 4
private const val CHECK = 5
private const val DONE = 6

/**
 * New budget: scope, category, period, limit, check, confirmation. Editing opens on the
 * check page, where each answer can be changed and the budget deleted.
 */
@Composable
private fun BudgetFlow(
    initial: Budget?,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onConfirm: (BudgetPeriod, BudgetScope, Long?, Long, RolloverPolicy) -> Unit,
    spentLastMonth: suspend (Long?) -> Long = { 0L },
    spentByCategory: suspend () -> Map<Long, Long> = { emptyMap() },
) {
    var step by rememberSaveable { mutableIntStateOf(if (initial != null) CHECK else SCOPE) }
    var fromCheck by rememberSaveable { mutableStateOf(initial != null) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }
    var scope by rememberSaveable { mutableStateOf(initial?.scope) }
    var categoryId by rememberSaveable { mutableStateOf(initial?.categoryId) }
    var period by rememberSaveable { mutableStateOf(initial?.period) }
    var limitStr by rememberSaveable { mutableStateOf(initial?.limitAmount?.toString().orEmpty()) }
    var carryOver by rememberSaveable { mutableStateOf(initial?.rolloverPolicy == RolloverPolicy.CARRYOVER) }
    val limit = limitStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val isCategory = scope == BudgetScope.CATEGORY
    val focus = remember { FocusRequester() }
    var saved by rememberSaveable { mutableStateOf(false) }
    val missingCategory = isCategory && categoryId == null
    val haptics = rememberFinoraHaptics()
    fun fail() { showError = true; haptics.reject() }

    // A category budget never reaches the check page without its category.
    fun toCheck() = if (missingCategory) CATEGORY else CHECK
    fun next(default: Int) { step = if (fromCheck) toCheck() else default }
    fun submitLimit() { if (limit == null) fail() else step = toCheck() }
    fun back() = when {
        step == DONE || (initial != null && step == CHECK) -> onDismiss()
        fromCheck && step == CATEGORY -> step = CHECK
        fromCheck && step != CHECK -> step = toCheck()
        step == SCOPE -> onDismiss()
        step == PERIOD && !isCategory -> step = SCOPE
        else -> step--
    }
    fun change(to: Int) { fromCheck = true; step = to }
    BackHandler(onBack = ::back)

    FlowSteps(step, style = com.finora.app.core.ui.FlowStyle("Budget", androidx.compose.material.icons.Icons.Rounded.PieChart, accent = 0), total = CHECK) { page ->
        when (page) {
            SCOPE -> QuestionPage(
                title = "Que voulez-vous limiter ?",
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = {
                    when {
                        scope == null -> fail()
                        scope == BudgetScope.CATEGORY && categoryId == null -> step = CATEGORY
                        else -> next(PERIOD)
                    }
                },
            ) {
                RadioGroup(
                    options = BudgetScope.entries,
                    selected = scope,
                    onSelect = { scope = it },
                    optionLabel = { if (it == BudgetScope.GLOBAL) ALL_SPENDING else ONE_CATEGORY },
                    // Say what each choice means in practice, as the goal and debt flows do.
                    optionHint = {
                        if (it == BudgetScope.GLOBAL) "Un plafond pour tout ce que vous dépensez"
                        else "Par exemple : Restaurant, Transport, Loisirs"
                    },
                )
            }

            CATEGORY -> QuestionPage(
                title = "Quelle catégorie ?",
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (categoryId == null) fail() else next(PERIOD) },
            ) {
                // Where the money actually goes comes first, with the amount as a hint: those
                // are the categories worth a limit. The rest follow alphabetically.
                val spent by produceState(emptyMap<Long, Long>()) { value = runCatching { spentByCategory() }.getOrDefault(emptyMap()) }
                val ordered = remember(categories, spent) {
                    // "Sans catégorie" is where unsorted entries land, not something to cap
                    // (unless it is already the budget being edited).
                    categories
                        .filter { !it.name.equals("Sans catégorie", ignoreCase = true) || it.id == initial?.categoryId }
                        .sortedWith(compareByDescending<Category> { spent[it.id] ?: 0L }.thenBy { it.name.lowercase() })
                }
                RadioGroup(
                    options = ordered.map { it.id },
                    selected = categoryId,
                    onSelect = { categoryId = it },
                    optionLabel = { id -> categories.first { it.id == id }.name },
                    optionHint = { id -> spent[id]?.takeIf { it > 0L }?.let { "${it.formatFcfaFr()} dépensés sur 30 jours" } },
                )
            }

            PERIOD -> QuestionPage(
                title = "Sur quelle période ?",
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (period == null) fail() else next(LIMIT) },
            ) {
                // Monthly first (the usual choice), in the same words as recurring payments,
                // with the dates the current period covers.
                RadioGroup(
                    options = listOf(BudgetPeriod.MONTHLY, BudgetPeriod.WEEKLY),
                    selected = period,
                    onSelect = { period = it },
                    optionLabel = { it.everyLabel() },
                    optionHint = { it.currentSpanHint() },
                )
            }

            LIMIT -> QuestionPage(
                title = LIMIT_QUESTION,
                // A real reference beats a blank field: last month's spending for this scope.
                hint = androidx.compose.runtime.produceState<Long?>(null, scope, categoryId) {
                    value = runCatching { spentLastMonth(categoryId.takeIf { isCategory }) }.getOrNull()
                }.value?.takeIf { it > 0L && !com.finora.app.core.ui.LocalAmountsHidden.current }
                    ?.let { "Le mois dernier, vous avez dépensé ${it.formatFcfaFr()}.".frTypo() },
                error = ENTER_AMOUNT.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = ::back,
                onPrimary = ::submitLimit,
            ) {
                QuestionAmountField(
                    limitStr, { limitStr = it }, Modifier.focusRequester(focus),
                    onDone = ::submitLimit,
                    accessibilityLabel = LIMIT_QUESTION, errorMessage = ENTER_AMOUNT.takeIf { showError },
                )
                FinoraCheckbox(
                    checked = carryOver,
                    onCheckedChange = { carryOver = it },
                    // An option, not part of the field: a clear gap so it doesn't read as the field's hint.
                    modifier = Modifier.padding(top = FinoraSpacing.m),
                    label = "Reporter ce qui reste",
                    hint = "Ce qui reste s'ajoute à la période suivante ; un dépassement s'en déduit.".frTypo(),
                )
            }

            CHECK -> CheckAnswersPage(
                rows = listOfNotNull(
                    SummaryRow("Dépenses", if (isCategory) ONE_CATEGORY else ALL_SPENDING, onChange = { change(SCOPE) }),
                    if (isCategory) {
                        SummaryRow("Catégorie", categories.find { it.id == categoryId }?.name.orEmpty(), onChange = { change(CATEGORY) })
                    } else null,
                    SummaryRow("Période", period?.everyLabel().orEmpty(), onChange = { change(PERIOD) }),
                    SummaryRow(
                        "Limite",
                        (limit ?: 0L).formatFcfaFr() + if (carryOver) " · reste reporté" else "",
                        onChange = { change(LIMIT) }
                    ),
                ),
                onBack = ::back,
                primaryLabel = "Enregistrer le budget",
                primaryEnabled = !saved,
                errors = if (missingCategory) listOf(CHOOSE_CATEGORY to { change(CATEGORY) }) else emptyList(),
                onPrimary = {
                    if (saved || missingCategory) return@CheckAnswersPage
                    val p = period ?: return@CheckAnswersPage
                    val s = scope ?: return@CheckAnswersPage
                    val l = limit ?: return@CheckAnswersPage
                    saved = true
                    onConfirm(p, s, categoryId.takeIf { isCategory }, l, if (carryOver) RolloverPolicy.CARRYOVER else RolloverPolicy.NONE)
                    step = DONE
                },
            ) {
                if (onDelete != null) FinoraTextButton("Supprimer le budget", onClick = onDelete, color = MaterialTheme.colorScheme.negative)
            }

            else -> ConfirmationPage(
                title = "Budget enregistré",
                // Repeat what was set, so the person leaves sure of it.
                body = limit?.let { l ->
                    val per = if (period == BudgetPeriod.WEEKLY) "par semaine" else "par mois"
                    val what = if (isCategory) categories.find { it.id == categoryId }?.name ?: "cette catégorie" else "toutes les dépenses"
                    "${l.formatFcfaFr()} $per · $what"
                },
                next = "Finora vous prévient quand vous approchez de la limite, avant de la dépasser.",
                onDone = onDismiss,
            )
        }
    }
}

@Preview
@Composable
private fun BudgetListPreview() = FinoraTheme {
    BudgetList(
        statuses = listOf(
            BudgetStatus(Budget(id = 1, period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 250_000, rolloverPolicy = RolloverPolicy.NONE), spent = 180_000),
            BudgetStatus(Budget(id = 2, period = BudgetPeriod.WEEKLY, scope = BudgetScope.CATEGORY, categoryId = 7, limitAmount = 20_000, rolloverPolicy = RolloverPolicy.NONE), spent = 26_500),
        ),
        categoryName = { if (it == 7L) "Transport" else null },
        onOpen = {},
    )
}

/** "Budget « Transport » supprimé", or "Budget global supprimé": the undo names what it restores. */
private fun budgetDeletedMessage(categoryId: Long?, categories: List<Category>): String {
    val name = categoryId?.let { id -> categories.firstOrNull { it.id == id }?.name }
    return if (name != null) "Budget « $name » supprimé".frTypo() else "Budget global supprimé"
}

private fun BudgetPeriod.everyLabel() = if (this == BudgetPeriod.MONTHLY) "Chaque mois" else "Chaque semaine"

/** "Du 1er au 31 décembre" / "Du lundi 7 au dimanche 13 décembre": the period that is running now. */
private fun BudgetPeriod.currentSpanHint(today: com.finora.app.core.time.LocalDate = com.finora.app.core.time.LocalDate.now()): String {
    val fr = com.finora.app.core.compat.Locale.FRENCH
    return if (this == BudgetPeriod.MONTHLY) {
        val month = com.finora.app.core.time.DateTimeFormatter.ofPattern("MMMM", fr).format(today)
        "Du 1er au ${today.lengthOfMonth()} $month"
    } else {
        val monday = today.with(com.finora.app.core.time.DayOfWeek.MONDAY)
        val sunday = monday.plusDays(6)
        val f = com.finora.app.core.time.DateTimeFormatter.ofPattern(if (monday.month == sunday.month) "d" else "d MMMM", fr)
        "Du lundi ${f.format(monday)} au dimanche ${com.finora.app.core.time.DateTimeFormatter.ofPattern("d MMMM", fr).format(sunday)}"
    }
}
