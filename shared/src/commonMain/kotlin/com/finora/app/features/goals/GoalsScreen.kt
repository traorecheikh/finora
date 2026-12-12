package com.finora.app.features.goals

import com.finora.app.core.compat.currentTimeMillis

import org.koin.compose.viewmodel.koinViewModel
import com.finora.app.core.ui.groupedItem
import com.finora.app.core.ui.CharactersLeft
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.focusOnAppear
import com.finora.app.core.ui.ConfirmOnSave
import com.finora.app.core.ui.FinoraBottomAction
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.ActionRow
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraDualRing
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.HIDDEN_AMOUNT
import com.finora.app.core.ui.InsetText
import com.finora.app.core.ui.LocalAmountsHidden
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.GoalKind
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ConfirmationPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.progressLabel
import com.finora.app.features.flow.inMonthsLabel
import com.finora.app.features.flow.CHOOSE_ANSWER
import com.finora.app.features.flow.WHEN_QUESTION
import com.finora.app.features.flow.AMOUNT_QUESTION
import com.finora.app.features.flow.ENTER_NAME
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.positive
import com.finora.app.ui.theme.tabular
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import kotlin.math.roundToInt

private const val NEW_GOAL = "Nouvel objectif"

internal fun LocalDate.formatFr(): String =
    atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()


@Composable
fun GoalsScreen(
    viewModel: GoalsViewModel = koinViewModel(),
    onNavigateToDetail: (Long) -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
    onNavigateBack: (() -> Unit)? = null,
    flashMessage: String? = null,
    onFlashShown: () -> Unit = {},
) {
    ConfirmOnSave(viewModel.saveSignal)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    // Receipt from a detail screen (e.g. after a delete), shown once here where the list is.
    LaunchedEffect(flashMessage) { flashMessage?.let { onFlashShown(); snackbar.showSnackbar(it.frTypo()) } }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event -> if (event is GoalEvent.Message) snackbar.showSnackbar(event.text.frTypo()) }
    }

    if (showAdd) {
        AddGoalFlow(
            available = state.unallocatedBalance,
            onDismiss = { showAdd = false },
            onConfirm = { name, amount, deadline -> viewModel.addGoal(name, amount, deadline, GoalKind.WEALTH_PATHWAY) }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbar) },
        // Main action in the thumb zone, not in the top corner.
        bottomBar = { FinoraBottomAction(text = NEW_GOAL, onClick = { showAdd = true }) },
        topBar = {
            FinoraTopBar(title = "Objectifs", onBack = onNavigateBack) {
            }
        }
    ) { padding ->
        if (state.isLoading) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        GoalsContent(
            goals = state.goals,
            unallocatedBalance = state.unallocatedBalance,
            onAdd = { showAdd = true },
            onOpen = onNavigateToDetail,
            onOpenDebts = onNavigateToDebts,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
private fun GoalsContent(
    goals: List<GoalWithEta>,
    unallocatedBalance: Long,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onOpenDebts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Goals still in progress first (they are the ones to act on), reached ones after; the
    // sort is stable, so each group keeps its order.
    val (debtGoals, savings) = goals
        .sortedBy { it.goal.targetAmount > 0L && it.goal.currentAmount >= it.goal.targetAmount }
        .partition { it.goal.kind == GoalKind.DEBT }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = FinoraSpacing.s, bottom = FinoraSpacing.xl)) {
        if (unallocatedBalance > 0L) item(key = "available") {
            // Supporting card, not a hero: the goals themselves are the content of this screen.
            FinoraCard(
                tone = FinoraCardTone.Sage,
                modifier = Modifier
                    .padding(horizontal = FinoraSpacing.gutter)
                    .semantics(mergeDescendants = true) {},
            ) {
                Text("Disponible", style = MaterialTheme.typography.labelMedium)
                MoneyText(unallocatedBalance, style = MaterialTheme.typography.displaySmall, color = LocalContentColor.current)
                Text("Pas encore réservé à un objectif", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (goals.isEmpty()) item(key = "empty") {
            FinoraEmptyState(
                accent = 1,
                icon = Icons.Rounded.Flag,
                title = "Aucun objectif pour l'instant",
                body = "Fixez un montant à atteindre : Finora suit vos progrès.".frTypo(),
                modifier = Modifier.fillParentMaxHeight(0.7f),
            )
        }
        listOf("Épargne" to savings, "Dettes" to debtGoals).forEach { (title, list) ->
            if (list.isEmpty()) return@forEach
            item(key = "h-$title") { SectionHeading(title, Modifier.padding(horizontal = FinoraSpacing.gutter)) }
            itemsIndexed(list, key = { _, g -> g.goal.id }) { i, g ->
                androidx.compose.foundation.layout.Box(Modifier.groupedItem(i, list.lastIndex)) {
                    GoalRow(g, showDivider = i < list.lastIndex) { onOpen(g.goal.id) }
                }
            }
        }
        item(key = "debts") {
            ActionRow(
                title = "Mes dettes",
                supporting = "Ce que vous devez et ce qu'on vous doit",
                leadingIcon = Icons.Rounded.Handshake,
                onClick = onOpenDebts,
                showDivider = false,
                // On a card like every other link list; section spacing above.
                modifier = Modifier.padding(top = FinoraSpacing.section).groupedItem(0, 0),
            )
        }
    }
}

@Composable
private fun GoalRow(item: GoalWithEta, showDivider: Boolean, onClick: () -> Unit) {
    val goal = item.goal
    FinoraRow(onClick = onClick, showDivider = showDivider, onClickLabel = "Ouvrir l'objectif") {
        // Decorative: the percentage next to it carries the value. Lilac flag, green check once reached.
        com.finora.app.core.ui.ProgressAvatar(
            progress = item.progressFraction,
            accent = 1,
            done = goal.isCompleted,
            icon = Icons.Rounded.Flag,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
                Text(
                    goal.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                when {
                    goal.isCompleted -> FinoraTag("Atteint", tone = FinoraTone.Positive)
                    item.isDelayed -> FinoraTag("En retard", tone = FinoraTone.Negative)
                }
            }
            if (item.hasValidTarget) {
                AmountOfTarget(goal.currentAmount, goal.targetAmount)
            } else {
                Text(MISSING_TARGET, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Reached: the "Atteint" tag and the green check already say 100 %.
        if (item.hasValidTarget && !goal.isCompleted) {
            Text(
                percentLabel(item.progressFraction),
                // Same as budgets: the percentage is a quiet echo of the bar, not a second headline.
                style = MaterialTheme.typography.labelMedium.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val MISSING_TARGET = "Montant cible manquant"

/** "45 %" with a narrow no-break space (French typography). Not clamped: 120 % reads as over. */
internal fun percentLabel(fraction: Float): String =
    "${(fraction.takeIf { it.isFinite() } ?: 0f).times(100).roundToInt()}\u202F%"

/**
 * "12 500 FCFA sur 50 000 FCFA" with tabular figures, muted metadata style. Respects the
 * "hide amounts" setting like MoneyText. [trailing] is appended after a middle dot.
 */
@Composable
internal fun AmountOfTarget(
    current: Long,
    target: Long,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val hidden = LocalAmountsHidden.current
    val amounts = if (hidden) "$HIDDEN_AMOUNT sur $HIDDEN_AMOUNT" else progressLabel(current, target)
    Text(
        listOfNotNull(amounts, trailing).joinToString(" · "),
        style = style.tabular,
        color = color,
        modifier = if (hidden) {
            modifier.semantics { contentDescription = listOfNotNull("Montants masqués", trailing).joinToString(", ") }
        } else {
            modifier
        },
    )
}

private const val NAME_QUESTION = "Quel est votre objectif ?"

// Pages of the new-goal flow.
private const val NAME = 1
private const val AMOUNT = 2
private const val DEADLINE = 3
private const val CHECK = 4
private const val DONE = 5

/** Months offered for the deadline; [PICK_DATE] = a day from the calendar; 0 = no date. */
private const val PICK_DATE = -1
private val GOAL_MONTHS = GOAL_PRESET_MONTHS + listOf(PICK_DATE, 0)

@Composable
private fun AddGoalFlow(available: Long = 0L, onDismiss: () -> Unit, onConfirm: (String, Long, Long?) -> Unit) {
    // Money not yet set aside when the flow opened (saving the goal changes it).
    val availableAtStart = rememberSaveable { available }
    var step by rememberSaveable { mutableIntStateOf(NAME) }
    var fromCheck by rememberSaveable { mutableStateOf(false) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var amountStr by rememberSaveable { mutableStateOf("") }
    var months by rememberSaveable { mutableStateOf<Int?>(null) }
    // Day picked in the calendar (epoch day), used when months == PICK_DATE.
    var pickedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val today = remember { LocalDate.now() }
    val deadlineDate: LocalDate? = when (val m = months) {
        null, 0 -> null
        PICK_DATE -> pickedDay?.let(LocalDate::ofEpochDay)
        else -> today.plusMonths(m.toLong())
    }
    val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val focus = remember { FocusRequester() }
    var saved by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberFinoraHaptics()

    fun next(default: Int) { step = if (fromCheck) CHECK else default }
    // Leaving with something typed asks first, like every sheet does.
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    fun back() = when {
        step == DONE -> onDismiss()
        step == NAME -> if (name.isNotBlank() || amountStr.isNotBlank()) confirmLeave = true else onDismiss()
        else -> step--
    }
    fun change(to: Int) { fromCheck = true; step = to }
    fun fail() { showError = true; haptics.reject() }
    fun submitName() { if (name.isBlank()) fail() else next(AMOUNT) }
    fun submitAmount() { if (amount == null) fail() else next(DEADLINE) }
    BackHandler(onBack = ::back)
    if (confirmLeave) {
        FinoraConfirmDialog(
            title = "Abandonner les modifications ?",
            body = "Ce que vous avez saisi sera perdu.",
            confirmLabel = "Abandonner",
            dismissLabel = "Continuer",
            destructive = true,
            onConfirm = { confirmLeave = false; onDismiss() },
            onDismiss = { confirmLeave = false },
        )
    }

    FlowSteps(step, style = com.finora.app.core.ui.FlowStyle("Nouvel objectif", androidx.compose.material.icons.Icons.Rounded.Flag, accent = 1), total = CHECK) { page ->
        when (page) {
            NAME -> QuestionPage(
                title = NAME_QUESTION,
                hint = "Par exemple : un téléphone, un voyage, un fonds d'urgence".frTypo(),
                error = ENTER_NAME.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = ::back,
                onPrimary = ::submitName,
            ) {
                FinoraTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { submitName() }),
                    modifier = Modifier.focusRequester(focus).focusOnAppear(),
                    accessibilityLabel = NAME_QUESTION,
                    errorMessage = ENTER_NAME.takeIf { showError },
                )
                CharactersLeft(name.length, 60)
            }

            AMOUNT -> QuestionPage(
                title = AMOUNT_QUESTION,
                // The answer from the page before, so the question is about something concrete.
                hint = "Le prix de « ${name.trim()} », à peu près".frTypo().takeIf { name.isNotBlank() },
                error = ENTER_AMOUNT.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = ::back,
                onPrimary = ::submitAmount,
            ) {
                QuestionAmountField(
                    amountStr, { amountStr = it }, Modifier.focusRequester(focus),
                    onDone = ::submitAmount,
                    accessibilityLabel = AMOUNT_QUESTION, errorMessage = ENTER_AMOUNT.takeIf { showError },
                )
            }

            DEADLINE -> QuestionPage(
                title = WHEN_QUESTION,
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (months == null || (months == PICK_DATE && pickedDay == null)) fail() else step = CHECK },
            ) {
                RadioGroup(
                    options = GOAL_MONTHS,
                    selected = months,
                    onSelect = { m ->
                        // The calendar opens on tap (again to change the day); kept only once a day is picked.
                        if (m == PICK_DATE) showPicker = true else months = m
                    },
                    // Each choice shows its monthly effort, so the date is chosen knowingly: the date
                    // leads, the effort sits under it as a hint (one idea per line, easy to compare).
                    optionLabel = { m ->
                        when {
                            m != PICK_DATE -> inMonthsLabel(m)
                            pickedDay != null -> "Le " + GoalDeadline.label(LocalDate.ofEpochDay(pickedDay!!))
                            else -> CHOOSE_DATE
                        }
                    },
                    optionHint = { m ->
                        val a = amount
                        val d = when (m) {
                            0 -> null
                            PICK_DATE -> pickedDay?.let(LocalDate::ofEpochDay)
                            else -> today.plusMonths(m.toLong())
                        }
                        when {
                            a != null && d != null -> "${GoalDeadline.monthlyEffort(a, today, d).formatFcfaFr()} par mois"
                            m == PICK_DATE -> "Un jour précis, dans le calendrier"
                            else -> null
                        }
                    },
                )
                if (showPicker) {
                    GoalDatePicker(
                        initial = pickedDay?.let(LocalDate::ofEpochDay),
                        onPick = { pickedDay = it.toEpochDay(); months = PICK_DATE },
                        onDismiss = { showPicker = false },
                    )
                }
            }

            CHECK -> CheckAnswersPage(
                rows = listOf(
                    SummaryRow("Objectif", name.trim(), onChange = { change(NAME) }),
                    SummaryRow("Montant", (amount ?: 0L).formatFcfaFr(), onChange = { change(AMOUNT) }),
                    SummaryRow(
                        "Échéance",
                        if (months == PICK_DATE) deadlineDate?.let { "Le " + GoalDeadline.label(it) } ?: inMonthsLabel(0)
                        else com.finora.app.features.flow.inMonthsWithDateLabel(months ?: 0, today),
                        onChange = { change(DEADLINE) },
                    ),
                ),
                onBack = ::back,
                primaryLabel = "Créer l'objectif",
                primaryEnabled = !saved,
                onPrimary = {
                    if (saved) return@CheckAnswersPage
                    val a = amount ?: return@CheckAnswersPage
                    val deadline = deadlineDate?.let { GoalDeadline.toMillis(it) }
                    saved = true
                    onConfirm(name.trim(), a, deadline)
                    step = DONE
                },
            ) {
                // Same rounding as the choice page and the goal screen: following it reaches the target.
                val d = deadlineDate
                if (amount != null && d != null) InsetText("Environ ${GoalDeadline.monthlyEffort(amount, today, d).formatFcfaFr()} à mettre de côté par mois")
            }

            else -> ConfirmationPage(
                title = "Objectif créé",
                body = name.trim(),
                onDone = onDismiss,
                // Goals draw on money not yet set aside: when there was already enough, say so.
                next = when {
                    amount != null && availableAtStart >= amount ->
                        "Vous avez déjà de quoi : ${amount.formatFcfaFr()} sont mis de côté pour cet objectif.".frTypo()
                    // Part of it is already there: say how much, then what's left.
                    availableAtStart > 0L ->
                        "${availableAtStart.formatFcfaFr()} sont déjà mis de côté pour cet objectif. Finora suit le reste et vous dit si l'échéance reste tenable.".frTypo()
                    else -> "Mettez de côté à votre rythme : Finora suit vos progrès et vous dit si l'échéance reste tenable."
                },
            )
        }
    }
}

@Preview
@Composable
private fun GoalsContentPreview() = FinoraTheme {
    val now = currentTimeMillis()
    GoalsContent(
        goals = listOf(
            GoalWithEta(Goal(id = 1, name = "Fonds d'urgence", targetAmount = 500_000, currentAmount = 225_000, createdAt = now), progressFraction = 0.45f),
            GoalWithEta(Goal(id = 2, name = "Téléphone", targetAmount = 150_000, currentAmount = 150_000, isCompleted = true, createdAt = now), progressFraction = 1f),
        ),
        unallocatedBalance = 82_500,
        onAdd = {},
        onOpen = {},
        onOpenDebts = {},
    )
}
