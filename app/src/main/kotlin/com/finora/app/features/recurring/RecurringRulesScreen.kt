package com.finora.app.features.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.PromotionEvent
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private const val ADD = "Ajouter"
private const val DELETE = "Supprimer"
private const val DUE = "Échéance"
private const val CHOOSE = "Choisir"
private const val REQUIRED = "Requis"
private const val CANCEL = "Annuler"

private val dayFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
private fun RecurringRule.actionVerb() = if (type == TransactionType.INCOME) "Encaisser" else "Payer"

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
        topBar = {
            FinoraTopBar(title = "Paiements récurrents", onBack = onNavigateBack) {
                IconButton(onClick = { showAddSheet = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = ADD)
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (rules.isEmpty()) {
                item {
                    FinoraEmptyState(
                        icon = Icons.Rounded.Repeat,
                        title = "Aucun paiement récurrent",
                        actionLabel = ADD,
                        onAction = { showAddSheet = true }
                    )
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Total("Entrées", totalIncome.formatFcfa())
                        Total("Sorties", totalExpenses.formatFcfa(), Alignment.End)
                    }
                }
                items(rules, key = { it.id }) { rule ->
                    RecurringRuleItem(
                        rule = rule,
                        onToggle = { viewModel.toggleRule(rule) },
                        onEdit = { editingRule = rule },
                        onDelete = { ruleToDelete = rule },
                        onTriggerNow = { ruleToTrigger = rule }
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
            }
        )
    }

    ruleToDelete?.let { rule ->
        FinoraConfirmDialog(
            title = "$DELETE « ${rule.label} » ?",
            body = "Cette action est définitive.",
            confirmLabel = DELETE,
            destructive = true,
            onConfirm = { viewModel.deleteRule(rule); ruleToDelete = null },
            onDismiss = { ruleToDelete = null }
        )
    }

    ruleToTrigger?.let { rule ->
        FinoraConfirmDialog(
            title = "${rule.actionVerb()} « ${rule.label} » maintenant ?",
            body = rule.amountPositive.formatFcfa(),
            confirmLabel = rule.actionVerb(),
            destructive = false,
            onConfirm = { viewModel.triggerRuleNow(rule); ruleToTrigger = null },
            onDismiss = { ruleToTrigger = null }
        )
    }
}

@Composable
private fun Total(label: String, amount: String, alignment: Alignment.Horizontal = Alignment.Start) {
    Column(horizontalAlignment = alignment) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(amount, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
fun RecurringRuleItem(
    rule: RecurringRule,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTriggerNow: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(rule.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    "${rule.amountPositive.formatFcfa()} · ${rule.cadence.display}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (rule.type == TransactionType.INCOME) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.onSurface
                )
                val daysUntil = ChronoUnit.DAYS.between(LocalDate.now(), rule.nextDate.toLocalDate())
                if (rule.isActive && daysUntil >= 0) {
                    Text(
                        if (daysUntil == 0L) "Aujourd'hui" else rule.nextDate.toLocalDate().format(dayFormatter),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (daysUntil <= 1L) MaterialTheme.colorScheme.warning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (rule.type == TransactionType.INCOME) {
                    rule.echeanceDate?.let {
                        Text("$DUE ${it.toLocalDate().format(dayFormatter)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (rule.isActive) {
                    TextButton(onClick = onTriggerNow, contentPadding = PaddingValues(horizontal = 0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(rule.actionVerb())
                    }
                }
            }
            Switch(
                checked = rule.isActive,
                onCheckedChange = { onToggle() },
                modifier = Modifier.semantics { contentDescription = rule.label }
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "$DELETE ${rule.label}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecurringRuleSheet(
    initialRule: RecurringRule? = null,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onConfirm: (String, TransactionType, Long, Cadence, Long?, Long?, Double?, List<PromotionEvent>, LocalDate?) -> Unit
) {
    var label by rememberSaveable(initialRule) { mutableStateOf(initialRule?.label ?: "") }
    var type by rememberSaveable(initialRule) { mutableStateOf(initialRule?.type ?: TransactionType.EXPENSE) }
    var amount by rememberSaveable(initialRule) { mutableStateOf(initialRule?.amountPositive?.toString() ?: "") }
    var cadence by rememberSaveable(initialRule) { mutableStateOf(initialRule?.cadence ?: Cadence.MONTHLY) }
    var selectedCategoryId by rememberSaveable(initialRule) { mutableStateOf(initialRule?.categoryId) }
    var echeanceDateMillis by rememberSaveable(initialRule) { mutableStateOf(initialRule?.echeanceDate) }
    var startDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var cadenceExpanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    val amountValue = amount.toLongOrNull()?.takeIf { it > 0L }
    val labelError = if (submitted && label.isBlank()) REQUIRED else null
    val amountError = if (submitted && amountValue == null) REQUIRED else null
    val dueError = submitted && type == TransactionType.INCOME && echeanceDateMillis == null
    val isDirty = initialRule == null && (label.isNotBlank() || amount.isNotBlank()) ||
        initialRule != null && (label != initialRule.label || amountValue != initialRule.amountPositive)

    GuardedBottomSheet(
        isDirty = isDirty,
        onDismiss = onDismiss,
        title = if (initialRule != null) "Modifier" else "Nouveau paiement"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TransactionType.EXPENSE to "Dépense", TransactionType.INCOME to "Revenu").forEachIndexed { i, (t, text) ->
                    SegmentedButton(selected = type == t, onClick = { type = t }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(text) }
                }
            }

            FinoraTextField(value = label, onValueChange = { label = it }, label = "Libellé", modifier = Modifier.fillMaxWidth())
            labelError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            FinoraAmountField(value = amount, onValueChange = { amount = it }, label = "Montant", error = amountError)

            ExposedDropdownMenuBox(expanded = cadenceExpanded, onExpandedChange = { cadenceExpanded = it }) {
                Box(modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
                    FinoraTextField(
                        value = cadence.display, onValueChange = {}, readOnly = true, label = "Fréquence",
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cadenceExpanded) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ExposedDropdownMenu(expanded = cadenceExpanded, onDismissRequest = { cadenceExpanded = false }) {
                    Cadence.entries.forEach { c ->
                        DropdownMenuItem(text = { Text(c.display) }, onClick = { cadence = c; cadenceExpanded = false })
                    }
                }
            }

            ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                Box(modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
                    FinoraTextField(
                        value = categories.find { it.id == selectedCategoryId }?.name ?: "",
                        onValueChange = {}, readOnly = true, label = "Catégorie", placeholder = CHOOSE,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                    categories.forEach { cat ->
                        DropdownMenuItem(text = { Text(cat.name) }, onClick = { selectedCategoryId = cat.id; categoryExpanded = false })
                    }
                }
            }

            if (type == TransactionType.INCOME) {
                OutlinedButton(onClick = { showDueDatePicker = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("$DUE : ${echeanceDateMillis?.toLocalDate()?.format(dayFormatter) ?: CHOOSE}")
                }
                if (dueError) Text(REQUIRED, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } else if (initialRule == null) {
                OutlinedButton(onClick = { showStartDatePicker = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Début : ${startDateMillis?.toLocalDate()?.format(dayFormatter) ?: "Aujourd'hui"}")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        FinoraButton(
            onClick = {
                submitted = true
                val value = amountValue ?: return@FinoraButton
                if (label.isBlank() || (type == TransactionType.INCOME && echeanceDateMillis == null)) return@FinoraButton
                onConfirm(
                    label.trim(), type, value, cadence, selectedCategoryId,
                    if (type == TransactionType.INCOME) echeanceDateMillis else null,
                    null, emptyList(),
                    if (type == TransactionType.EXPENSE) startDateMillis?.toLocalDate() else null
                )
            },
            text = if (initialRule != null) "Enregistrer" else ADD
        )
    }

    if (showDueDatePicker) {
        RuleDatePicker(echeanceDateMillis, onPick = { echeanceDateMillis = it }, onDismiss = { showDueDatePicker = false })
    }
    if (showStartDatePicker) {
        RuleDatePicker(startDateMillis, onPick = { startDateMillis = it }, onDismiss = { showStartDatePicker = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleDatePicker(initial: Long?, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial ?: System.currentTimeMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(state.selectedDateMillis); onDismiss() }) { Text(CHOOSE) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(CANCEL) } }
    ) {
        DatePicker(state = state)
    }
}
