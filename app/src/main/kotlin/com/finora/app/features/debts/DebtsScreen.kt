package com.finora.app.features.debts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraDualRing
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.usecase.debt.DebtMetrics
import com.finora.app.domain.usecase.debt.ReimbursementPlan
import com.finora.app.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

internal const val I_OWE_LABEL = "Je dois"
internal const val THEY_OWE_LABEL = "On me doit"
internal const val TODAY_LABEL = "Aujourd'hui"
internal const val NEVER_PAID_OFF_LABEL = "Paiement trop faible pour solder"
internal const val AMOUNT_LABEL = "Montant"
internal const val AMOUNT_REQUIRED = "Montant requis"
private const val ADD_DEBT_LABEL = "Ajouter une dette"

internal val DebtDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)

internal fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

/** Share of the time between creation and deadline already elapsed, or null without deadline. */
internal fun Debt.timeProgress(today: LocalDate = LocalDate.now()): Float? = deadlineDate?.let {
    val created = createdAt.toLocalDate()
    val total = ChronoUnit.DAYS.between(created, it.toLocalDate()).toDouble().coerceAtLeast(1.0)
    (ChronoUnit.DAYS.between(created, today) / total).toFloat().coerceIn(0f, 1f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    viewModel: DebtsViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToDetail: (Long) -> Unit = {}
) {
    val debts by viewModel.debts.collectAsState()
    val metrics by viewModel.metrics.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val monthlySurplus by viewModel.monthlySurplus.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    var showAdd by rememberSaveable { mutableStateOf(false) }

    if (showAdd) {
        AddDebtFlow(
            categories = categories,
            isSaving = isSaving,
            onDismiss = { showAdd = false },
            onGetPlans = { amount, deadline, startDate ->
                viewModel.getSuggestedPlans(amount, deadline, (monthlySurplus / 30).coerceAtLeast(1L), startDate)
            },
            onConfirm = { label, counterparty, direction, amount, deadline, plan, startDate, categoryId ->
                viewModel.addDebt(label, counterparty, direction, amount, deadline, null, plan, startDate, categoryId)
                showAdd = false
            }
        )
        return
    }

    val iOwe = debts.filter { it.direction == DebtDirection.I_OWE && !it.isCompleted }
    val theyOwe = debts.filter { it.direction == DebtDirection.THEY_OWE && !it.isCompleted }
    val completed = debts.filter { it.isCompleted }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FinoraTopBar(title = "Dettes", onBack = onNavigateBack, modifier = Modifier.statusBarsPadding())
        },
        floatingActionButton = {
            if (debts.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = ADD_DEBT_LABEL, modifier = Modifier.size(28.dp))
                }
            }
        }
    ) { paddingValues ->
        if (debts.isEmpty()) {
            FinoraEmptyState(
                icon = Icons.Rounded.AttachMoney,
                title = "Aucune dette",
                actionLabel = ADD_DEBT_LABEL,
                onAction = { showAdd = true },
                modifier = Modifier.padding(paddingValues)
            )
            return@Scaffold
        }
        val oweColor = MaterialTheme.colorScheme.negative
        val owedColor = MaterialTheme.colorScheme.positive
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            listOf(
                Triple(I_OWE_LABEL, iOwe, oweColor),
                Triple(THEY_OWE_LABEL, theyOwe, owedColor),
            ).forEach { (title, group, color) ->
                if (group.isNotEmpty()) {
                    item(key = title) { SectionHeader(title, group.sumOf { it.remainingAmount }, color) }
                    items(group, key = { it.id }) { debt ->
                        DebtCard(debt, metrics[debt.id], color) { onNavigateToDetail(debt.id) }
                    }
                }
            }
            if (completed.isNotEmpty()) {
                item(key = "done") { SectionHeader("Soldées", null, MaterialTheme.colorScheme.onSurfaceVariant) }
                items(completed, key = { it.id }) { debt ->
                    DebtCard(debt, metrics[debt.id], MaterialTheme.colorScheme.onSurfaceVariant) { onNavigateToDetail(debt.id) }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, total: Long?, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        if (total != null) {
            Text(total.formatFcfa(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = color)
        }
    }
}

@Composable
private fun DebtCard(debt: Debt, metrics: DebtMetrics?, accentColor: Color, onClick: () -> Unit) {
    val today = LocalDate.now()
    val status: Pair<String, Color>? = when {
        debt.isCompleted -> "Soldée" to MaterialTheme.colorScheme.positive
        metrics?.neverPaidOff == true -> NEVER_PAID_OFF_LABEL to MaterialTheme.colorScheme.negative
        debt.recurringRuleId == null -> "Sans plan" to MaterialTheme.colorScheme.warning
        else -> metrics?.nextPaymentDate?.let { next ->
            val days = ChronoUnit.DAYS.between(today, next)
            when {
                days < 0 -> "En retard" to MaterialTheme.colorScheme.negative
                days == 0L -> TODAY_LABEL to MaterialTheme.colorScheme.onSurfaceVariant
                days == 1L -> "Demain" to MaterialTheme.colorScheme.onSurfaceVariant
                else -> "Dans $days jours" to MaterialTheme.colorScheme.onSurfaceVariant
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (metrics != null) {
                val pct = (metrics.progressFraction * 100).toInt()
                FinoraDualRing(
                    progress = metrics.progressFraction,
                    timeProgress = debt.timeProgress(today),
                    progressColor = accentColor,
                    size = 48.dp,
                    strokeWidth = 5.dp,
                    modifier = Modifier.semantics { contentDescription = "$pct % remboursé" }
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(debt.counterparty, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black))
                Text(debt.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                status?.let { (text, color) ->
                    Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = color)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Reste", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    debt.remainingAmount.formatFcfa(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                    color = accentColor
                )
            }
        }
    }
}

/**
 * Full-screen, 3-step flow (2 when someone owes me: no repayment plan). System Back steps back;
 * leaving with input asks before discarding.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDebtFlow(
    categories: List<Category>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onGetPlans: (Long, Long?, LocalDate?) -> List<ReimbursementPlan>,
    onConfirm: (String, String, DebtDirection, Long, Long?, ReimbursementPlan?, LocalDate?, Long?) -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var iOwe by rememberSaveable { mutableStateOf(true) }
    var counterparty by rememberSaveable { mutableStateOf("") }
    var amountStr by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var deadlineMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var startDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var planIndex by rememberSaveable { mutableIntStateOf(-1) } // -1 = no plan
    var datePicker by rememberSaveable { mutableStateOf<String?>(null) } // "deadline" | "start"
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    val direction = if (iOwe) DebtDirection.I_OWE else DebtDirection.THEY_OWE
    val lastStep = if (iOwe) 3 else 2
    val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val dirty = counterparty.isNotBlank() || amountStr.isNotBlank() || label.isNotBlank()
    val startDate = startDateMillis?.toLocalDate()
    val plans = remember(step, amount, deadlineMillis, startDateMillis) {
        if (step == 3 && amount != null) onGetPlans(amount, deadlineMillis, startDate) else emptyList()
    }

    fun back() {
        when {
            step > 1 -> step--
            dirty -> confirmDiscard = true
            else -> onDismiss()
        }
    }
    BackHandler(onBack = ::back)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FinoraTopBar(title = "Nouvelle dette", onBack = ::back, modifier = Modifier.statusBarsPadding()) {
                Text("$step/$lastStep", modifier = Modifier.padding(end = 16.dp))
            }
        },
        bottomBar = {
            FinoraButton(
                onClick = {
                    val stepValid = step != 1 || (counterparty.isNotBlank() && amount != null && label.isNotBlank())
                    when {
                        !stepValid -> showErrors = true
                        step < lastStep -> step++
                        amount != null -> onConfirm(
                            label.trim(), counterparty.trim(), direction, amount, deadlineMillis,
                            plans.getOrNull(planIndex).takeIf { iOwe }, startDate, selectedCategoryId
                        )
                    }
                },
                text = if (step < lastStep) "Suivant" else "Créer",
                enabled = !isSaving,
                modifier = Modifier.navigationBarsPadding().imePadding().padding(16.dp)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (step) {
                1 -> {
                    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(true to I_OWE_LABEL, false to THEY_OWE_LABEL).forEach { (value, text) ->
                            ChoiceCard(text, selected = iOwe == value, modifier = Modifier.weight(1f)) { iOwe = value }
                        }
                    }
                    ValidatedField(counterparty, { counterparty = it }, "Nom", showErrors && counterparty.isBlank(), "Nom requis")
                    FinoraAmountField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = AMOUNT_LABEL,
                        error = AMOUNT_REQUIRED.takeIf { showErrors && amount == null }
                    )
                    ValidatedField(label, { label = it }, "Motif", showErrors && label.isBlank(), "Motif requis")
                }

                2 -> {
                    DateRow("Date limite (optionnel)", deadlineMillis?.toLocalDate()?.format(DebtDateFormat) ?: "Aucune") {
                        datePicker = "deadline"
                    }
                    if (iOwe) {
                        DateRow("Premier paiement", startDate?.format(DebtDateFormat) ?: TODAY_LABEL) { datePicker = "start" }
                    }
                    CategoryPicker(categories, selectedCategoryId) { selectedCategoryId = it }
                }

                else -> {
                    if (plans.isNotEmpty() && plans.none { it.isAffordable }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.negative)
                            Text("Trop cher pour votre budget", color = MaterialTheme.colorScheme.negative, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        plans.forEachIndexed { i, plan ->
                            PlanCard(plan, selected = planIndex == i) { planIndex = i }
                        }
                        ChoiceCard("Pas de plan", selected = planIndex == -1, modifier = Modifier.fillMaxWidth()) { planIndex = -1 }
                    }
                }
            }
        }
    }

    datePicker?.let { which ->
        val current = if (which == "deadline") deadlineMillis else startDateMillis
        val state = rememberDatePickerState(initialSelectedDateMillis = current ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { datePicker = null },
            confirmButton = {
                TextButton(onClick = {
                    if (which == "deadline") deadlineMillis = state.selectedDateMillis else startDateMillis = state.selectedDateMillis
                    datePicker = null
                }) { Text("Choisir") }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (which == "deadline") deadlineMillis = null else startDateMillis = null
                    datePicker = null
                }) { Text("Effacer") }
            }
        ) { DatePicker(state = state, showModeToggle = false) }
    }

    if (confirmDiscard) {
        FinoraConfirmDialog(
            title = "Abandonner la saisie ?",
            confirmLabel = "Abandonner",
            dismissLabel = "Continuer",
            destructive = true,
            onConfirm = { confirmDiscard = false; onDismiss() },
            onDismiss = { confirmDiscard = false }
        )
    }
}

@Composable
private fun ValidatedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    errorText: String
) {
    Column {
        FinoraTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            modifier = Modifier.fillMaxWidth()
        )
        if (isError) {
            Text(errorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        }
    }
}

@Composable
private fun DateRow(label: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(16.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPicker(categories: List<Category>, selectedId: Long?, onSelect: (Long?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        Box(modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
            FinoraTextField(
                value = categories.find { it.id == selectedId }?.name ?: "",
                onValueChange = {},
                readOnly = true,
                label = "Catégorie (optionnel)",
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            categories.forEach { cat ->
                DropdownMenuItem(text = { Text(cat.name) }, onClick = { onSelect(cat.id); expanded = false })
            }
        }
    }
}

@Composable
private fun ChoiceCard(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    SelectableCard(selected, onClick, modifier) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary))
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun PlanCard(plan: ReimbursementPlan, selected: Boolean, onClick: () -> Unit) {
    SelectableCard(selected, onClick, Modifier.fillMaxWidth()) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary))
        Column(Modifier.weight(1f)) {
            Text(
                "${plan.amountPerPeriod.formatFcfa()} · ${plan.cadence.display.lowercase()}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
            )
            Text(
                "≈ ${"%.0f".format(plan.estimatedMonths)} mois",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (plan.lastPaymentAmount != plan.amountPerPeriod) {
                Text(
                    "Dernier : ${plan.lastPaymentAmount.formatFcfa()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!plan.isAffordable) {
                Text("Budget serré", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.negative)
            }
        }
    }
}

@Composable
private fun SelectableCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(
                BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                RoundedCornerShape(16.dp)
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}
