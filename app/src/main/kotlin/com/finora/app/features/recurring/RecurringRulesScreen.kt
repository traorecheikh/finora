package com.finora.app.features.recurring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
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
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.ErrorSummary
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraFormGroup
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.PromotionEvent
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.ui.theme.FinoraSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val ADD = "Ajouter"
private const val DELETE = "Supprimer"
private const val DUE = "Échéance"
private const val TODAY = "Aujourd'hui"
private const val CHOOSE = "Choisir"

private val dayFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
private fun RecurringRule.actionVerb() = if (type == TransactionType.INCOME) "Encaisser" else "Payer"

/** Day of month for monthly rules (front-loaded French phrase), the cadence name otherwise. */
private fun RecurringRule.schedule(): String =
    if (cadence == Cadence.MONTHLY) {
        val day = effectiveAnchorDay()
        "le ${if (day == 1) "1er" else day} de chaque mois"
    } else {
        cadence.display.lowercase(Locale.FRENCH)
    }

private fun Long.dayLabel(): String =
    toLocalDate().let { if (it == LocalDate.now()) TODAY else it.format(dayFormatter) }

@Composable
fun RecurringRulesScreen(
    viewModel: RecurringRulesViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val rules by viewModel.rules.collectAsState()
    val categories by viewModel.categories.collectAsState()
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<RecurringRule?>(null) }
    var ruleToDelete by remember { mutableStateOf<RecurringRule?>(null) }
    var ruleToTrigger by remember { mutableStateOf<RecurringRule?>(null) }

    val active = rules.filter { it.isActive }
    val totalIncome = active.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
    val totalExpenses = active.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FinoraTopBar(title = "Paiements récurrents", onBack = onNavigateBack) }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(bottom = FinoraSpacing.xl)
        ) {
            item(key = "add") {
                Box(Modifier.padding(FinoraSpacing.m)) {
                    FinoraButton(onClick = { showAddSheet = true }, text = ADD)
                }
            }
            if (rules.isNotEmpty()) {
                item(key = "totals") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.s),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Total("Entrées", totalIncome, FinoraTone.Positive)
                        Total("Sorties", totalExpenses, FinoraTone.Negative, Alignment.End)
                    }
                }
                items(rules, key = { it.id }) { rule ->
                    RecurringRuleRow(rule = rule, onEdit = { editingRule = rule })
                }
            } else {
                item(key = "empty") {
                    Text(
                        "Aucun paiement récurrent",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = FinoraSpacing.m)
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddRecurringRuleSheet(
            categories = categories,
            onDismiss = { showAddSheet = false },
            onConfirm = { label, type, amount, cadence, categoryId, echeanceDate, _, _, startDate ->
                viewModel.addRule(label, type, amount, cadence, categoryId, echeanceDate, null, emptyList(), startDate, null)
                showAddSheet = false
            }
        )
    }

    editingRule?.let { rule ->
        AddRecurringRuleSheet(
            initialRule = rule,
            categories = categories,
            onDismiss = { editingRule = null },
            onConfirm = { label, type, amount, cadence, categoryId, echeanceDate, _, _, _ ->
                viewModel.updateRule(
                    rule.copy(
                        label = label, type = type, amountPositive = amount,
                        cadence = cadence,
                        categoryId = categoryId,
                        echeanceDate = echeanceDate,
                        hypothesisAnnualGrowthRatePct = null,
                        promotionEventsJson = null
                    )
                )
                editingRule = null
            },
            onToggle = { viewModel.toggleRule(rule); editingRule = null },
            onTriggerNow = { ruleToTrigger = rule; editingRule = null },
            onDelete = { ruleToDelete = rule; editingRule = null }
        )
    }

    ruleToDelete?.let { rule ->
        FinoraConfirmDialog(
            title = "$DELETE « ${rule.label} » ?",
            confirmLabel = DELETE,
            destructive = true,
            onConfirm = { viewModel.deleteRule(rule); ruleToDelete = null },
            onDismiss = { ruleToDelete = null }
        )
    }

    ruleToTrigger?.let { rule ->
        FinoraConfirmDialog(
            title = "${rule.actionVerb()} « ${rule.label} » maintenant ?",
            body = rule.amountPositive.formatFcfaFr(),
            confirmLabel = rule.actionVerb(),
            destructive = false,
            onConfirm = { viewModel.triggerRuleNow(rule); ruleToTrigger = null },
            onDismiss = { ruleToTrigger = null }
        )
    }
}

@Composable
private fun Total(label: String, amount: Long, tone: FinoraTone, alignment: Alignment.Horizontal = Alignment.Start) {
    Column(horizontalAlignment = alignment) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MoneyText(amount = amount, tone = tone, style = MaterialTheme.typography.titleMedium)
    }
}

/** Name · amount, then the schedule, next date muted below. Tap to edit. */
@Composable
fun RecurringRuleRow(rule: RecurringRule, onEdit: () -> Unit) {
    FinoraRow(onClick = onEdit, onClickLabel = "Modifier") {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${rule.label} · ", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                MoneyText(
                    amount = rule.amountPositive,
                    tone = if (rule.type == TransactionType.INCOME) FinoraTone.Positive else FinoraTone.Neutral,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(rule.schedule(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            val next = if (rule.type == TransactionType.INCOME) rule.echeanceDate ?: rule.nextDate else rule.nextDate
            if (rule.isActive) {
                Text(next.dayLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!rule.isActive) FinoraTag("En pause")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecurringRuleSheet(
    initialRule: RecurringRule? = null,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onConfirm: (String, TransactionType, Long, Cadence, Long?, Long?, Double?, List<PromotionEvent>, LocalDate?) -> Unit,
    onToggle: (() -> Unit)? = null,
    onTriggerNow: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    var label by rememberSaveable(initialRule) { mutableStateOf(initialRule?.label ?: "") }
    var type by rememberSaveable(initialRule) { mutableStateOf(initialRule?.type ?: TransactionType.EXPENSE) }
    var amount by rememberSaveable(initialRule) { mutableStateOf(initialRule?.amountPositive?.toString() ?: "") }
    var cadence by rememberSaveable(initialRule) { mutableStateOf(initialRule?.cadence ?: Cadence.MONTHLY) }
    var selectedCategoryId by rememberSaveable(initialRule) { mutableStateOf(initialRule?.categoryId) }
    var echeanceDateMillis by rememberSaveable(initialRule) { mutableStateOf(initialRule?.echeanceDate) }
    var startDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val labelFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val dateFocus = remember { FocusRequester() }

    val income = type == TransactionType.INCOME
    val amountValue = amount.toLongOrNull()?.takeIf { it > 0L }
    val labelError = if (submitted && label.isBlank()) "Entrez un nom" else null
    val amountError = if (submitted && amountValue == null) "Entrez un montant" else null
    val dueError = if (submitted && income && echeanceDateMillis == null) "Choisissez une date" else null
    val errors = listOfNotNull<Pair<String, () -> Unit>>(
        labelError?.let { it to { labelFocus.requestFocus() } },
        amountError?.let { it to { amountFocus.requestFocus() } },
        dueError?.let { it to { dateFocus.requestFocus() } },
    )
    val isDirty = initialRule == null && (label.isNotBlank() || amount.isNotBlank()) ||
        initialRule != null && (label != initialRule.label || amountValue != initialRule.amountPositive)

    GuardedBottomSheet(
        isDirty = isDirty,
        onDismiss = onDismiss,
        title = if (initialRule != null) "Modifier" else ADD
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).imePadding(),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l)
        ) {
            ErrorSummary(errors)

            RadioGroup(
                options = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
                selected = type,
                onSelect = { type = it },
                optionLabel = { if (it == TransactionType.INCOME) "Revenu" else "Dépense" },
                legend = "Type"
            )

            FinoraTextField(
                value = label,
                onValueChange = { label = it },
                label = "Nom",
                error = labelError,
                modifier = Modifier.fillMaxWidth().focusRequester(labelFocus)
            )

            FinoraAmountField(
                value = amount,
                onValueChange = { amount = it },
                label = "Montant",
                error = amountError,
                modifier = Modifier.focusRequester(amountFocus)
            )

            RadioGroup(
                options = Cadence.entries,
                selected = cadence,
                onSelect = { cadence = it },
                optionLabel = { it.display },
                legend = "Fréquence"
            )

            ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                Box(modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
                    FinoraTextField(
                        value = categories.find { it.id == selectedCategoryId }?.name ?: "",
                        onValueChange = {}, readOnly = true, label = "Catégorie",
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    categories.forEach { cat ->
                        DropdownMenuItem(text = { Text(cat.name) }, onClick = { selectedCategoryId = cat.id; categoryExpanded = false })
                    }
                }
            }

            if (income || initialRule == null) {
                val picked = if (income) echeanceDateMillis else startDateMillis
                FinoraFormGroup(label = if (income) DUE else "Début", error = dueError) {
                    FinoraButton(
                        onClick = { showDatePicker = true },
                        text = picked?.dayLabel() ?: if (income) CHOOSE else TODAY,
                        variant = FinoraButtonVariant.Secondary,
                        modifier = Modifier.focusRequester(dateFocus)
                    )
                }
            }

            FinoraButton(
                onClick = {
                    submitted = true
                    val value = amountValue ?: return@FinoraButton
                    if (label.isBlank() || (income && echeanceDateMillis == null)) return@FinoraButton
                    onConfirm(
                        label.trim(), type, value, cadence, selectedCategoryId,
                        if (income) echeanceDateMillis else null,
                        null, emptyList(),
                        if (!income) startDateMillis?.toLocalDate() else null
                    )
                },
                text = if (initialRule != null) "Enregistrer" else ADD
            )

            if (initialRule != null) {
                if (initialRule.isActive && onTriggerNow != null) {
                    FinoraButton(
                        onClick = onTriggerNow,
                        text = "${initialRule.actionVerb()} maintenant",
                        variant = FinoraButtonVariant.Secondary
                    )
                }
                onToggle?.let {
                    FinoraTextButton(text = if (initialRule.isActive) "Mettre en pause" else "Reprendre", onClick = it)
                }
                onDelete?.let {
                    FinoraButton(onClick = it, text = DELETE, variant = FinoraButtonVariant.Warning)
                }
            }
        }
    }

    if (showDatePicker) {
        RuleDatePicker(
            initial = if (income) echeanceDateMillis else startDateMillis,
            onPick = { if (income) echeanceDateMillis = it else startDateMillis = it },
            onDismiss = { showDatePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleDatePicker(initial: Long?, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial ?: System.currentTimeMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { FinoraTextButton(text = CHOOSE, onClick = { onPick(state.selectedDateMillis); onDismiss() }) },
        dismissButton = { FinoraTextButton(text = "Annuler", onClick = onDismiss) }
    ) {
        DatePicker(state = state)
    }
}
