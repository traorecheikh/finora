@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.finora.app.features.recurring

import com.finora.app.core.compat.lowercase
import com.finora.app.core.compat.uppercase
import com.finora.app.core.compat.titlecase

import com.finora.app.core.compat.currentTimeMillis

import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.foundation.selection.selectableGroup
import com.finora.app.core.ui.groupedItem
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.card
import com.finora.app.core.ui.ConfirmOnSave
import com.finora.app.core.ui.FinoraBottomAction
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.bleedHorizontally
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.ErrorSummary
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraChip
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraFormGroup
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSegmented
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.PromotionEvent
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.ui.theme.FinoraDuration
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import kotlinx.coroutines.delay
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.DateTimeFormatter
import com.finora.app.core.compat.Locale

private const val ADD_ONE = "Ajouter un paiement"
private const val DELETE = "Supprimer"
private const val TODAY = "Aujourd'hui"
private const val CHOOSE = "Choisir"

private val dayFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
/** Rhythms set by their day of the month ("le 14") rather than by a date. */
private val Cadence.isByDay get() = this == Cadence.MONTHLY || this == Cadence.BIMONTHLY
private fun LocalDate.toMillis(): Long = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
private fun RecurringRule.actionVerb() = if (type == TransactionType.INCOME) "Encaisser" else "Payer"

/** Day of month for monthly rules (front-loaded French phrase), the cadence name otherwise. */
private fun RecurringRule.schedule(): String =
    if (cadence == Cadence.MONTHLY) {
        val day = effectiveAnchorDay()
        "le ${if (day == 1) "1er" else day} de chaque mois"
    } else {
        // Same words as the frequency chips ("chaque semaine", not "hebdomadaire").
        cadence.everyLabel().lowercase(Locale.FRENCH)
    }

private fun Long.dayLabel(): String =
    toLocalDate().let {
        when (it) {
            LocalDate.now() -> TODAY
            // Tomorrow is a word, not a date to decode.
            LocalDate.now().plusDays(1) -> "Demain"
            else -> it.format(dayFormatter)
        }
    }

@Composable
fun RecurringRulesScreen(
    viewModel: RecurringRulesViewModel = koinViewModel(),
    onNavigateBack: () -> Unit = {},
    /** Opened from "Enregistrer votre salaire": the add sheet opens pre-filled for a salary. */
    addSalary: Boolean = false,
) {
    ConfirmOnSave(viewModel.saveSignal)
    val rules by viewModel.rules.collectAsState()
    val categories by viewModel.categories.collectAsState()
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var salaryPresetShown by rememberSaveable { mutableStateOf(false) }
    var showSalarySheet by rememberSaveable { mutableStateOf(false) }
    val payday by viewModel.payday.collectAsState()
    LaunchedEffect(addSalary) {
        if (addSalary && !salaryPresetShown) { salaryPresetShown = true; showSalarySheet = true }
    }
    // Ids survive rotation; the rules are looked up from them.
    var editingRuleId by rememberSaveable { mutableStateOf<Long?>(null) }
    var ruleToDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var ruleToTriggerId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingRule = rules.firstOrNull { it.id == editingRuleId }
    val ruleToDelete = rules.firstOrNull { it.id == ruleToDeleteId }
    val ruleToTrigger = rules.firstOrNull { it.id == ruleToTriggerId }
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    val undo = com.finora.app.core.ui.rememberUndoSnackbar(snackbarHostState)
    LaunchedEffect(viewModel) {
        viewModel.ruleEvents.collect { e ->
            when (e) {
                is RecurringRulesViewModel.RuleEvent.Deleted -> undo.showAndAwait(
                    "« ${e.rule.label} » supprimé".frTypo(), onUndo = { viewModel.restoreRule(e.rule) })
                is RecurringRulesViewModel.RuleEvent.Message -> snackbarHostState.showSnackbar(e.text.frTypo())
            }
        }
    }

    val haptics = rememberFinoraHaptics()
    val active = rules.filter { it.isActive }
    val paused = rules.filterNot { it.isActive }
    // Per month, whatever the rhythm: a weekly 10 000 counts as about 43 333, not 10 000.
    val totalIncome = active.filter { it.type == TransactionType.INCOME }.sumOf { it.monthlyEquivalent() }
    val totalExpenses = active.filter { it.type == TransactionType.EXPENSE }.sumOf { it.monthlyEquivalent() }
    val iconOf = { rule: RecurringRule -> categories.find { it.id == rule.categoryId }?.icon }

    // No loading flag in the view model: wait for the page transition before calling the list
    // empty, so the empty state never flashes while Room answers.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(FinoraDuration.PAGE.toLong()); settled = true }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        topBar = { FinoraTopBar(title = "Paiements récurrents", onBack = onNavigateBack) },
        snackbarHost = { com.finora.app.core.ui.FinoraSnackbarHost(snackbarHostState) },
        bottomBar = { FinoraBottomAction(text = ADD_ONE, onClick = { showAddSheet = true }) },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(bottom = FinoraSpacing.xl)
        ) {
            if (rules.isNotEmpty()) {
                item(key = "totals") {
                    FinoraCard(Modifier.padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.s)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
                            Total("Entrées par mois", totalIncome, FinoraTone.Positive, Modifier.weight(1f))
                            Total("Sorties par mois", totalExpenses, FinoraTone.Negative, Modifier.weight(1f), Alignment.End)
                        }
                    }
                }
                item(key = "spacer") { Spacer(Modifier.height(FinoraSpacing.s)) }
                itemsIndexed(active, key = { _, it -> it.id }) { index, rule ->
                    Box(Modifier.groupedItem(index, active.lastIndex)) {
                        RecurringRuleRow(rule = rule, iconPath = iconOf(rule), showDivider = index != active.lastIndex, onEdit = { editingRuleId = rule.id })
                    }
                }
                if (paused.isNotEmpty()) {
                    item(key = "paused") {
                        SectionHeading("En pause", Modifier.padding(horizontal = FinoraSpacing.gutter))
                    }
                    itemsIndexed(paused, key = { _, it -> it.id }) { index, rule ->
                        Box(Modifier.groupedItem(index, paused.lastIndex)) {
                            RecurringRuleRow(rule = rule, iconPath = iconOf(rule), showDivider = index != paused.lastIndex, onEdit = { editingRuleId = rule.id })
                        }
                    }
                }
            } else if (settled) {
                item(key = "empty") {
                    FinoraEmptyState(
                        accent = 2,
                        icon = Icons.Rounded.Repeat,
                        title = "Aucun paiement récurrent",
                        body = "Loyer, abonnements, salaire : ajoutez-les une fois, Finora s'en souvient.".frTypo(),
                        modifier = Modifier.fillParentMaxHeight(0.7f),
                    )
                }
            }
        }
    }

    if (showSalarySheet) {
        val zone = com.finora.app.core.time.ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        fun paydayIn(d: LocalDate) = d.withDayOfMonth(payday.coerceIn(1, 31).coerceAtMost(d.lengthOfMonth()))
        // The next pay after today: this month's if still ahead, otherwise next month's.
        val next = paydayIn(today).takeIf { it.isAfter(today) } ?: paydayIn(today.plusMonths(1))
        AddRecurringRuleSheet(
            preset = RecurringRule(
                label = "Salaire",
                type = TransactionType.INCOME,
                amountPositive = 0L,
                cadence = Cadence.MONTHLY,
                categoryId = categories.firstOrNull { it.name == "Salaire" }?.id,
                nextDate = next.atStartOfDay(zone).toInstant().toEpochMilli(),
                anchorDay = payday.coerceIn(1, 31),
            ),
            categories = categories,
            onDismiss = { showSalarySheet = false },
            onConfirm = { label, type, amount, cadence, categoryId, echeanceDate, _, _, startDate, anchorDay ->
                viewModel.addRule(label, type, amount, cadence, categoryId, echeanceDate, null, emptyList(), startDate, null, anchorDay)
                showSalarySheet = false
            }
        )
    }

    if (showAddSheet) {
        AddRecurringRuleSheet(
            categories = categories,
            onDismiss = { showAddSheet = false },
            onConfirm = { label, type, amount, cadence, categoryId, echeanceDate, _, _, startDate, anchorDay ->
                viewModel.addRule(label, type, amount, cadence, categoryId, echeanceDate, null, emptyList(), startDate, null, anchorDay)
                showAddSheet = false
            }
        )
    }

    editingRule?.let { rule ->
        AddRecurringRuleSheet(
            initialRule = rule,
            categories = categories,
            onDismiss = { editingRuleId = null },
            onConfirm = { label, type, amount, cadence, categoryId, _, _, _, startDate, anchorDay ->
                val zone = com.finora.app.core.time.ZoneId.systemDefault()
                viewModel.updateRule(
                    rule.copy(
                        label = label, type = type, amountPositive = amount,
                        cadence = cadence,
                        categoryId = categoryId,
                        // An income has no end date (older versions stored the next pay date
                        // there by mistake); an expense keeps its own (e.g. a debt's deadline).
                        echeanceDate = if (type == TransactionType.INCOME) null else rule.echeanceDate,
                        // The sheet's date and day move the schedule (expenses too, now).
                        nextDate = startDate?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: rule.nextDate,
                        anchorDay = anchorDay ?: startDate?.dayOfMonth ?: rule.anchorDay,
                        hypothesisAnnualGrowthRatePct = null,
                        promotionEventsJson = null
                    )
                )
                editingRuleId = null
            },
            onToggle = { viewModel.toggleRule(rule); editingRuleId = null },
            onTriggerNow = { ruleToTriggerId = rule.id; editingRuleId = null },
            onDelete = { ruleToDeleteId = rule.id; editingRuleId = null }
        )
    }

    ruleToDelete?.let { rule ->
        FinoraConfirmDialog(
            title = "$DELETE « ${rule.label} » ?".frTypo(),
            body = "Les opérations déjà créées restent.",
            confirmLabel = DELETE,
            destructive = true,
            onConfirm = { viewModel.deleteRule(rule); ruleToDeleteId = null },
            onDismiss = { ruleToDeleteId = null }
        )
    }

    ruleToTrigger?.let { rule ->
        FinoraConfirmDialog(
            title = "${rule.actionVerb()} « ${rule.label} » maintenant ?".frTypo(),
            body = (if (rule.type == TransactionType.INCOME) "Un revenu de ${rule.amountPositive.formatFcfaFr()} sera ajouté aujourd'hui."
                else "Une dépense de ${rule.amountPositive.formatFcfaFr()} sera ajoutée aujourd'hui.").frTypo(),
            confirmLabel = rule.actionVerb(),
            destructive = false,
            onConfirm = { viewModel.triggerRuleNow(rule); ruleToTriggerId = null },
            onDismiss = { ruleToTriggerId = null }
        )
    }
}

@Composable
private fun Total(
    label: String,
    amount: Long,
    tone: FinoraTone,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start,
) {
    Column(modifier, horizontalAlignment = alignment) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MoneyText(amount = amount, tone = tone, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * Category tile, name (one line), then "Le 5 de chaque mois · Prochain : 12 mars" muted below;
 * amount on the right. Paused rules keep their schedule but drop the next date. Tap to edit.
 */
@Composable
fun RecurringRuleRow(
    rule: RecurringRule,
    onEdit: () -> Unit,
    iconPath: String? = null,
    showDivider: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val income = rule.type == TransactionType.INCOME
    val next = rule.nextDate
    val schedule = rule.schedule().replaceFirstChar { it.titlecase(Locale.FRENCH) }
    val supporting = if (rule.isActive) {
        val day = next.dayLabel().let { if (it == TODAY || it == "Demain") it.lowercase(Locale.FRENCH) else it }
        "$schedule · prochain : $day".frTypo() // same word for money in and out
    } else {
        // Greyed text alone does not say why: name the state.
        "$schedule · En pause"
    }
    FinoraRow(onClick = onEdit, onClickLabel = "Modifier", showDivider = showDivider) {
        // Same coloured tile as Opérations and Catégories: a category keeps one colour everywhere.
        com.finora.app.core.ui.CategoryTile(rule.categoryId, iconPath)
        Column(Modifier.weight(1f)) {
            Text(
                rule.label,
                style = MaterialTheme.typography.titleSmall,
                color = if (rule.isActive) cs.onSurface else cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(supporting, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        MoneyText(
            amount = rule.amountPositive,
            tone = if (income) FinoraTone.Positive else FinoraTone.Neutral,
            style = MaterialTheme.typography.titleSmall,
            color = if (rule.isActive) Color.Unspecified else cs.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecurringRuleSheet(
    initialRule: RecurringRule? = null,
    /** Values to start a NEW rule from (e.g. a salary); unlike [initialRule] it is not an edit. */
    preset: RecurringRule? = null,
    categories: List<Category>,
    onDismiss: () -> Unit,
    /** label, type, amount, cadence, category, end date, growth, promotions, first date, anchor day. */
    onConfirm: (String, TransactionType, Long, Cadence, Long?, Long?, Double?, List<PromotionEvent>, LocalDate?, Int?) -> Unit,
    onToggle: (() -> Unit)? = null,
    onTriggerNow: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    var label by rememberSaveable(initialRule) { mutableStateOf((initialRule ?: preset)?.label ?: "") }
    var type by rememberSaveable(initialRule) { mutableStateOf((initialRule ?: preset)?.type ?: TransactionType.EXPENSE) }
    var amount by rememberSaveable(initialRule) { mutableStateOf(initialRule?.amountPositive?.toString() ?: "") }
    var cadence by rememberSaveable(initialRule) { mutableStateOf((initialRule ?: preset)?.cadence ?: Cadence.MONTHLY) }
    var selectedCategoryId by rememberSaveable(initialRule) { mutableStateOf((initialRule ?: preset)?.categoryId) }
    // When the next payment falls, for every rule (an expense too, and when editing): the user
    // sets the day ("le 14") and whether it starts this month or the next. A past date is not
    // offered: it would book payments the balance already counts.
    val today = remember { LocalDate.now() }
    val base0 = initialRule ?: preset
    var firstMillis by rememberSaveable(initialRule) {
        mutableStateOf(
            base0?.let { r ->
                r.nextDate.takeIf { !it.toLocalDate().isBefore(today) }
                    // Not yet moved past today (the worker had not run): the next one on its day.
                    ?: r.takeIf { it.cadence.isByDay }?.let { RuleSchedule.nextOn(today, it.effectiveAnchorDay()).toMillis() }
            }
        )
    }
    var dayText by rememberSaveable(initialRule) {
        mutableStateOf(base0?.let { if (it.cadence.isByDay) it.effectiveAnchorDay().toString() else "" } ?: "")
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberFinoraHaptics()
    val focusManager = LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val labelFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val dateFocus = remember { FocusRequester() }

    val income = type == TransactionType.INCOME
    val amountValue = amount.toLongOrNull()?.takeIf { it > 0L }
    val labelError = if (submitted && label.isBlank()) "Entrez un nom" else null
    val amountError = if (submitted && amountValue == null) "Entrez un montant" else null
    // Monthly and every-2-months rules are set by their day of the month; the others by a date.
    val byDay = cadence.isByDay
    val day = dayText.toIntOrNull()?.takeIf { it in 1..31 }
    val first = firstMillis?.toLocalDate()
    val anchor = if (byDay) day else first?.let(Cadence::defaultAnchorDay)
    val dueError = when {
        !submitted -> null
        byDay && day == null -> "Entrez un jour entre 1 et 31"
        first == null -> "Choisissez une date"
        else -> null
    }
    val errors = listOfNotNull<Pair<String, () -> Unit>>(
        labelError?.let { it to { labelFocus.requestFocus() } },
        amountError?.let { it to { amountFocus.requestFocus() } },
        dueError?.let { it to { dateFocus.requestFocus() } },
    )
    // Every field counts: changing only the rhythm or the category is still a change to keep.
    val base = initialRule ?: preset
    val isDirty = (label != (base?.label ?: "")) ||
        (amountValue != initialRule?.amountPositive && amount.isNotBlank()) ||
        (type != (base?.type ?: TransactionType.EXPENSE)) ||
        (cadence != (base?.cadence ?: Cadence.MONTHLY)) ||
        (selectedCategoryId != base?.categoryId) ||
        (firstMillis != base?.nextDate?.takeIf { !it.toLocalDate().isBefore(today) }) ||
        (byDay && day != base?.takeIf { it.cadence.isByDay }?.effectiveAnchorDay())

    GuardedBottomSheet(
        isDirty = isDirty,
        onDismiss = onDismiss,
        title = if (initialRule != null) "Modifier le paiement" else ADD_ONE
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l)
        ) {
            ErrorSummary(errors)

            FinoraFormGroup(label = "Type") {
                FinoraSegmented(
                    options = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
                    selected = type,
                    onSelect = { type = it },
                    label = { if (it == TransactionType.INCOME) "Revenu" else "Dépense" },
                )
            }

            FinoraTextField(
                value = label,
                onValueChange = { label = it },
                label = "Nom",
                error = labelError,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { amountFocus.requestFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(labelFocus)
            )

            FinoraAmountField(
                value = amount,
                onValueChange = { amount = it },
                label = "Montant",
                error = amountError,
                imeAction = ImeAction.Done,
                onImeAction = { focusManager.clearFocus() },
                modifier = Modifier.focusRequester(amountFocus)
            )

            // Chips, most common first: six full-width radio rows filled the whole sheet.
            FinoraFormGroup(label = "Fréquence") {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                    modifier = Modifier.selectableGroup(),
                ) {
                    CADENCE_ORDER.forEach { c ->
                        FinoraChip(label = c.everyLabel(), selected = c == cadence, onClick = {
                            cadence = c
                            // Switching to a monthly rhythm: its day comes from the date already set.
                            if (c.isByDay && dayText.isEmpty()) {
                                firstMillis?.toLocalDate()?.let { dayText = Cadence.defaultAnchorDay(it).toString() }
                            }
                        }, singleSelect = true)
                    }
                }
            }

            if (categories.isNotEmpty()) {
                // Same picker as an operation: wraps on lines, only the type's categories,
                // "Automatique" files it by its name ("Loyer" → Logement).
                FinoraFormGroup(label = "Catégorie") {
                    com.finora.app.features.transactions.CategoryPicker(
                        categories = categories,
                        type = type,
                        selectedId = selectedCategoryId,
                        showAutomatic = true,
                        onSelect = { selectedCategoryId = it },
                    )
                }
            }

            if (byDay) {
                FinoraTextField(
                    value = dayText,
                    onValueChange = { v ->
                        dayText = v.filter(Char::isDigit).take(2)
                        // A new day moves the start to that day's next date, unless the chosen
                        // start already falls on it.
                        val d = dayText.toIntOrNull()?.takeIf { it in 1..31 }
                        val f = firstMillis?.toLocalDate()
                        if (d != null && (f == null || f != RuleSchedule.dayIn(com.finora.app.core.time.YearMonth.from(f), d))) {
                            firstMillis = RuleSchedule.nextOn(today, d).toMillis()
                        }
                    },
                    label = if (income) "Jour du versement" else "Jour du paiement",
                    hint = "De 1 à 31. En fin de mois ? Indiquez 31.",
                    error = dueError?.takeIf { day == null },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    // ✓ closes the keyboard so the start dates below come into view.
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(dateFocus),
                )
            }

            // Where the schedule starts. Monthly: this month's date or next month's, as chips.
            FinoraFormGroup(
                label = if (income) "Prochain versement" else "Premier paiement",
                error = dueError?.takeIf { !byDay || day != null },
            ) {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                    modifier = Modifier.selectableGroup(),
                ) {
                    if (byDay && day != null) {
                        RuleSchedule.startOptions(today, day, first).forEach { d ->
                            FinoraChip(
                                label = RuleSchedule.chipWords(d, today),
                                selected = d == first,
                                onClick = { firstMillis = d.toMillis() },
                                singleSelect = true,
                            )
                        }
                    }
                    val custom = first != null && !(byDay && day != null && first in RuleSchedule.startOptions(today, day, first))
                    FinoraChip(
                        label = if (custom) RuleSchedule.chipWords(first!!, today) else if (byDay) "Autre date" else "Choisir une date",
                        selected = custom,
                        onClick = { showDatePicker = true },
                        leading = { androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleSelect = true,
                        modifier = if (byDay) Modifier else Modifier.focusRequester(dateFocus),
                    )
                }
                // The whole schedule in words, so nothing about the dates is a guess.
                RuleSchedule.summary(cadence, anchor ?: 1, first.takeIf { anchor != null }, today)?.let {
                    Text(
                        it.frTypo(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (initialRule != null) {
                if (initialRule.isActive && onTriggerNow != null) {
                    FinoraButton(
                        onClick = onTriggerNow,
                        text = "${initialRule.actionVerb()} maintenant",
                        variant = FinoraButtonVariant.Secondary
                    )
                }
                // Quiet secondary actions; delete is last, in the error colour, and asks first.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    onToggle?.let {
                        FinoraTextButton(text = if (initialRule.isActive) "Mettre en pause" else "Reprendre", onClick = it)
                    }
                    Spacer(Modifier.weight(1f))
                    onDelete?.let {
                        FinoraTextButton(text = DELETE, onClick = it, color = MaterialTheme.colorScheme.negative)
                    }
                }
            }
        }
        // Pinned under the fields, above the keyboard, like the operation sheet.
            FinoraButton(
                modifier = Modifier.padding(top = FinoraSpacing.m).imePadding(),
                onClick = {
                    submitted = true
                    val value = amountValue
                    if (value == null || label.isBlank() || first == null || anchor == null) {
                        haptics.reject()
                        return@FinoraButton
                    }
                    onConfirm(
                        label.trim(), type, value, cadence, selectedCategoryId,
                        null, // no end date from this sheet
                        null, emptyList(),
                        first, anchor
                    )
                },
                text = if (initialRule != null) "Enregistrer les modifications" else "Ajouter le paiement"
            )
    }

    if (showDatePicker) {
        RuleDatePicker(
            initial = firstMillis,
            onPick = { picked ->
                if (picked != null) {
                    val d = picked.toLocalDate()
                    firstMillis = d.toMillis()
                    // The calendar sets the day too: picking 14 January means "le 14".
                    if (byDay) dayText = Cadence.defaultAnchorDay(d).toString()
                }
            },
            onDismiss = { showDatePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleDatePicker(initial: Long?, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    // The calendar works in UTC midnights; convert both ways so no time zone shifts the day.
    val today = LocalDate.now()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (initial?.toLocalDate() ?: today).atStartOfDay(com.finora.app.core.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
        // From today on: a past start would book payments the balance already includes.
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                !Instant.ofEpochMilli(utcTimeMillis).atZone(com.finora.app.core.time.ZoneOffset.UTC).toLocalDate().isBefore(today)
            override fun isSelectableYear(year: Int) = year >= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            FinoraTextButton(text = CHOOSE, onClick = {
                onPick(state.selectedDateMillis?.let {
                    Instant.ofEpochMilli(it).atZone(com.finora.app.core.time.ZoneOffset.UTC).toLocalDate().toMillis()
                })
                onDismiss()
            })
        },
        dismissButton = { FinoraTextButton(text = "Annuler", onClick = onDismiss) },
        // Same calendar as the operation form: Finora card colour, dialog radius, no tint.
        shape = com.finora.app.ui.theme.FinoraShapes.dialog,
        tonalElevation = 0.dp,
        colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.card),
    ) {
        DatePicker(state = state, colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.card))
    }
}

@Preview
@Composable
private fun RecurringRuleRowPreview() = FinoraTheme {
    Column {
        RecurringRuleRow(
            rule = RecurringRule(
                id = 1, label = "Loyer de l'appartement", type = TransactionType.EXPENSE, amountPositive = 150_000,
                cadence = Cadence.MONTHLY, nextDate = currentTimeMillis(),
            ),
            onEdit = {},
        )
    }
}

/** Amount per month for any cadence, so totals add like with like. */
private fun RecurringRule.monthlyEquivalent(): Long = when (cadence) {
    com.finora.app.domain.model.Cadence.DAILY -> amountPositive * 365 / 12
    com.finora.app.domain.model.Cadence.WEEKLY -> amountPositive * 52 / 12
    com.finora.app.domain.model.Cadence.BIWEEKLY -> amountPositive * 26 / 12
    com.finora.app.domain.model.Cadence.BIMONTHLY -> amountPositive / 2
    com.finora.app.domain.model.Cadence.MONTHLY -> amountPositive
    com.finora.app.domain.model.Cadence.YEARLY -> amountPositive / 12
}

/** Frequencies in the order people pick them. */
private val CADENCE_ORDER = listOf(Cadence.MONTHLY, Cadence.WEEKLY, Cadence.BIWEEKLY, Cadence.BIMONTHLY, Cadence.YEARLY, Cadence.DAILY)

/** "Chaque mois", "Toutes les 2 semaines": the rhythm as people say it. */
internal fun Cadence.everyLabel(): String = when (this) {
    Cadence.DAILY -> "Chaque jour"
    Cadence.WEEKLY -> "Chaque semaine"
    Cadence.BIWEEKLY -> "Toutes les 2 semaines"
    Cadence.MONTHLY -> "Chaque mois"
    Cadence.BIMONTHLY -> "Tous les 2 mois"
    Cadence.YEARLY -> "Chaque année"
}
