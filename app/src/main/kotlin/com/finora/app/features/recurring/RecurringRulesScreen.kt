package com.finora.app.features.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.PromotionEvent
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.promotionEvents
import com.finora.app.domain.model.toPromotionEventsJson
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringRulesScreen(
    viewModel: RecurringRulesViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val rules by viewModel.rules.collectAsState()
    val categories by viewModel.categories.collectAsState()
    var showAddSheet by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<RecurringRule?>(null) }
    var ruleToDelete by remember { mutableStateOf<RecurringRule?>(null) }

    val totalRecurringExpenses = rules.filter { it.type == TransactionType.EXPENSE && it.isActive }.sumOf { it.amountPositive }
    val totalRecurringIncome = rules.filter { it.type == TransactionType.INCOME && it.isActive }.sumOf { it.amountPositive }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Flux Récurrents", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = { showAddSheet = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nouvelle Règle", tint = FinoraBlue)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("ENTRÉES FIXES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(totalRecurringIncome.formatFcfa(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = FinoraGreen)
                        }
                        HorizontalDivider(modifier = Modifier.height(40.dp).width(1.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                        Column(horizontalAlignment = Alignment.End) {
                            Text("SORTIES FIXES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(totalRecurringExpenses.formatFcfa(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = FinoraRed)
                        }
                    }
                }
            }

            if (rules.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillParentMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("Aucun flux programmé.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    RecurringRuleItem(
                        rule = rule,
                        onToggle = { viewModel.toggleRule(rule) },
                        onEdit = { editingRule = rule },
                        onDelete = { ruleToDelete = rule },
                        onTriggerNow = { viewModel.triggerRuleNow(rule) }
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddRecurringRuleSheet(
            categories = categories,
            onDismiss = { showAddSheet = false },
            onConfirm = { label, type, amount, cadence, categoryId, echeanceDate, growthPct, promotionEvents ->
                viewModel.addRule(label, type, amount, cadence, categoryId, echeanceDate, growthPct, promotionEvents)
                showAddSheet = false
            }
        )
    }

    editingRule?.let { rule ->
        AddRecurringRuleSheet(
            initialRule = rule,
            categories = categories,
            onDismiss = { editingRule = null },
            onConfirm = { label, type, amount, cadence, categoryId, echeanceDate, growthPct, promotionEvents ->
                viewModel.updateRule(rule.copy(
                    label = label, type = type, amountPositive = amount,
                    cadence = cadence,
                    categoryId = categoryId,
                    echeanceDate = echeanceDate,
                    hypothesisAnnualGrowthRatePct = growthPct,
                    promotionEventsJson = promotionEvents.toPromotionEventsJson()
                ))
                editingRule = null
            }
        )
    }

    ruleToDelete?.let { rule ->
        AlertDialog(
            onDismissRequest = { ruleToDelete = null },
            title = { Text("Supprimer ce flux ?") },
            text = {
                Text(
                    "\"${rule.label}\" (${rule.amountPositive.formatFcfa()}) sera supprimé définitivement."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteRule(rule)
                        ruleToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { ruleToDelete = null }) { Text("Annuler") }
            }
        )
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
    val amountColor = if (rule.type == TransactionType.INCOME) FinoraGreen else MaterialTheme.colorScheme.onSurface

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(rule.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Badge(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                        Text(rule.cadence.display, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        rule.amountPositive.formatFcfa(),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = amountColor
                    )
                }
                val nextDate = Instant.ofEpochMilli(rule.nextDate).atZone(ZoneId.systemDefault()).toLocalDate()
                val today = LocalDate.now()
                val daysUntil = ChronoUnit.DAYS.between(today, nextDate)
                if (daysUntil >= 0) {
                    val nextLabel = when {
                        daysUntil == 0L -> "Aujourd'hui"
                        daysUntil == 1L -> "Demain"
                        else -> "dans $daysUntil jours"
                    }
                    val nextColor = when {
                        daysUntil <= 1L -> FinoraOrange
                        daysUntil <= 3L -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(nextLabel, style = MaterialTheme.typography.labelSmall, color = nextColor)
                }
                if (rule.type == TransactionType.INCOME) {
                    val echeanceLabel = rule.echeanceDate?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                        "Échéance: $d"
                    } ?: "Échéance non définie"
                    Text(echeanceLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (rule.isActive) {
                    TextButton(
                        onClick = onTriggerNow,
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = FinoraBlue)
                    ) {
                        Text(
                            if (rule.type == TransactionType.INCOME) "Encaisser maintenant" else "Payer maintenant",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Switch(
                checked = rule.isActive, 
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(checkedThumbColor = FinoraBlue, checkedTrackColor = FinoraBlue.copy(alpha = 0.2f))
            )
            
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecurringRuleSheet(
    initialRule: RecurringRule? = null,
    categories: List<com.finora.app.domain.model.Category>,
    onDismiss: () -> Unit,
    onConfirm: (String, TransactionType, Long, Cadence, Long?, Long?, Double?, List<PromotionEvent>) -> Unit
) {
    var label by remember(initialRule) { mutableStateOf(initialRule?.label ?: "") }
    var type by remember(initialRule) { mutableStateOf(initialRule?.type ?: TransactionType.EXPENSE) }
    var amount by remember(initialRule) { mutableStateOf(initialRule?.amountPositive?.toString() ?: "") }
    var cadenceExpanded by remember { mutableStateOf(false) }
    var cadence by remember(initialRule) { mutableStateOf(initialRule?.cadence ?: Cadence.MONTHLY) }
    var selectedCategoryId by remember(initialRule) { mutableStateOf(initialRule?.categoryId) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var echeanceDateMillis by remember(initialRule) { mutableStateOf(initialRule?.echeanceDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var annualGrowthInput by remember(initialRule) {
        mutableStateOf(
            initialRule?.hypothesisAnnualGrowthRatePct?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "6"
        )
    }
    var promotionEvents by remember(initialRule) { mutableStateOf(initialRule?.promotionEvents() ?: emptyList()) }
    var showPromotionDialog by remember { mutableStateOf(false) }
    var promotionDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var promotionMultiplierInput by remember { mutableStateOf("1.2") }
    val scrollState = rememberScrollState()

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = if (initialRule != null) "Modifier la Règle" else "Nouvelle Règle"
    ) {
        val growthPct = annualGrowthInput.toDoubleOrNull()
        val isIncomeSetupValid = if (type == TransactionType.INCOME) {
            echeanceDateMillis != null && growthPct != null && growthPct >= 0.0
        } else true
        val canSubmit = label.isNotBlank() && amount.toMoneyAmountOrNull() != null && isIncomeSetupValid

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FinoraTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = "Libellé",
                    placeholder = "Ex: Loyer, Netflix...",
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val expenseSelected = type == TransactionType.EXPENSE
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (expenseSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable { type = TransactionType.EXPENSE },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Dépense",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (expenseSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (expenseSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (!expenseSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable { type = TransactionType.INCOME },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Revenu",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (!expenseSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (!expenseSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FinoraTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = "Montant (FCFA)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(expanded = cadenceExpanded, onExpandedChange = { cadenceExpanded = it }) {
                    Box(modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
                        FinoraTextField(
                            value = cadence.display,
                            onValueChange = {},
                            readOnly = true,
                            label = "Fréquence",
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

                val selectedName = categories.find { it.id == selectedCategoryId }?.name ?: "Choisir une catégorie..."
                ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                    Box(modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
                        FinoraTextField(
                            value = selectedName,
                            onValueChange = {},
                            readOnly = true,
                            label = "Catégorie",
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.name) },
                                onClick = { selectedCategoryId = cat.id; categoryExpanded = false }
                            )
                        }
                    }
                }

                if (type == TransactionType.INCOME) {
                    val dateLabel = echeanceDateMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                    } ?: "Choisir une date d'échéance"
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Échéance: $dateLabel")
                    }

                    FinoraTextField(
                        value = annualGrowthInput,
                        onValueChange = { annualGrowthInput = it },
                        label = "Croissance annuelle hypothétique (%)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Promotions (hypothétique 5 ans)", style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { showPromotionDialog = true }) { Text("Ajouter") }
                        }
                        if (promotionEvents.isEmpty()) {
                            Text(
                                "Aucune promotion définie. Exemple: passage stage -> CDD.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            promotionEvents.sortedBy { it.effectiveDateEpochMs }.forEachIndexed { index, event ->
                                val date = Instant.ofEpochMilli(event.effectiveDateEpochMs).atZone(ZoneId.systemDefault()).toLocalDate()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("$date · x${event.multiplier}", style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { promotionEvents = promotionEvents.filterIndexed { i, _ -> i != index } }) {
                                        Text("Supprimer")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Annuler")
                }
                FinoraButton(
                    onClick = {
                        amount.toMoneyAmountOrNull()?.let {
                            if (it > 0L && label.isNotBlank() && isIncomeSetupValid) {
                                onConfirm(
                                    label,
                                    type,
                                    it,
                                    cadence,
                                    selectedCategoryId,
                                    if (type == TransactionType.INCOME) echeanceDateMillis else null,
                                    if (type == TransactionType.INCOME) growthPct else null,
                                    if (type == TransactionType.INCOME) promotionEvents else emptyList()
                                )
                            }
                        }
                    },
                    text = if (initialRule != null) "Mettre à jour" else "Créer la règle",
                    enabled = canSubmit,
                    modifier = Modifier.weight(1.4f)
                )
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = echeanceDateMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    echeanceDateMillis = state.selectedDateMillis
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annuler") } }
        ) {
            DatePicker(state = state)
        }
    }

    if (showPromotionDialog) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = promotionDateMillis)
        AlertDialog(
            onDismissRequest = { showPromotionDialog = false },
            title = { Text("Ajouter une promotion") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DatePicker(state = dateState)
                    FinoraTextField(
                        value = promotionMultiplierInput,
                        onValueChange = { promotionMultiplierInput = it },
                        label = "Multiplicateur (ex: 2.0 = +100%)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val mult = promotionMultiplierInput.toDoubleOrNull()
                    val date = dateState.selectedDateMillis
                    if (mult != null && mult > 0.0 && date != null) {
                        promotionEvents = (promotionEvents + PromotionEvent(date, mult)).sortedBy { it.effectiveDateEpochMs }
                        promotionDateMillis = date
                    }
                    showPromotionDialog = false
                }) { Text("Ajouter") }
            },
            dismissButton = { TextButton(onClick = { showPromotionDialog = false }) { Text("Annuler") } }
        )
    }
}
