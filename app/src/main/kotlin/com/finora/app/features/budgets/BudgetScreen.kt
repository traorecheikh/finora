package com.finora.app.features.budgets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.rememberUndoSnackbar
import androidx.compose.material.icons.rounded.PieChart
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.RolloverPolicy
import kotlin.math.roundToLong
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private const val NEW_BUDGET = "Nouveau budget"
private const val CANCEL = "Annuler"
private const val REQUIRED = "Requis"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    viewModel: BudgetViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {}
) {
    val statuses by viewModel.budgetStatuses.collectAsStateWithLifecycle()
    val monthlyNetFlow by viewModel.monthlyNetFlow.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<Budget?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbar)

    LaunchedEffect(viewModel) {
        viewModel.deletedEvents.collect { budget ->
            undo.showAndAwait("Budget supprimé", onUndo = { viewModel.undoDelete(budget) })
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            FinoraTopBar(title = "Budgets", onBack = onNavigateBack) {
                TextButton(onClick = onNavigateToHistory) { Text("Historique") }
                IconButton(onClick = { showAddSheet = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = NEW_BUDGET)
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (statuses.isEmpty()) {
                item {
                    FinoraEmptyState(
                        icon = Icons.Rounded.PieChart,
                        title = "Aucun budget",
                        actionLabel = "Créer un budget",
                        onAction = { showAddSheet = true }
                    )
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Dépensé", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${statuses.sumOf { it.spent }.formatFcfaFr()} / ${statuses.sumOf { it.budget.limitAmount }.formatFcfaFr()}",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                items(statuses, key = { it.budget.id }) { status ->
                    BudgetStatusCard(
                        status = status,
                        categoryName = categories.find { it.id == status.budget.categoryId }?.name,
                        onEdit = { editingBudget = status.budget },
                        onDelete = { viewModel.deleteBudget(status.budget) }
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddBudgetSheet(
            categories = categories,
            netMonthlyFlow = monthlyNetFlow,
            onDismiss = { showAddSheet = false },
            onConfirm = { period, scope, categoryId, limit, rollover ->
                viewModel.addBudget(period, scope, categoryId, limit, rollover)
                showAddSheet = false
            }
        )
    }

    editingBudget?.let { budget ->
        AddBudgetSheet(
            initialBudget = budget,
            categories = categories,
            netMonthlyFlow = monthlyNetFlow,
            onDismiss = { editingBudget = null },
            onConfirm = { period, scope, categoryId, limit, rollover ->
                viewModel.updateBudget(
                    budget.copy(period = period, scope = scope, categoryId = categoryId, limitAmount = limit, rolloverPolicy = rollover)
                )
                editingBudget = null
            }
        )
    }
}

@Composable
fun BudgetStatusCard(status: BudgetStatus, categoryName: String? = null, onEdit: () -> Unit, onDelete: () -> Unit) {
    val progress = if (status.effectiveLimit > 0L) {
        (status.spent.toDouble() / status.effectiveLimit.toDouble()).toFloat().coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(progress, tween(600), label = "BudgetProgress")
    val progressColor = when {
        progress >= 1f -> MaterialTheme.colorScheme.negative
        progress >= 0.8f -> MaterialTheme.colorScheme.warning
        else -> MaterialTheme.colorScheme.positive
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(start = 16.dp, bottom = 16.dp, end = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(top = 12.dp)) {
                    Text(
                        categoryName ?: status.budget.scope.display,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(status.budget.period.display, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${(progress * 100).toInt()}%", fontWeight = FontWeight.Bold, color = progressColor)
                Text(
                    "${status.spent.formatFcfaFr()} / ${status.effectiveLimit.formatFcfaFr()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp).heightIn(min = 10.dp).clip(RoundedCornerShape(6.dp)),
                color = progressColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
            if (status.isOverBudget) {
                Text(
                    "Dépassé : ${(status.spent - status.effectiveLimit).formatFcfaFr()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.negative,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBudgetSheet(
    initialBudget: Budget? = null,
    categories: List<Category>,
    netMonthlyFlow: Long = 0L,
    onDismiss: () -> Unit,
    onConfirm: (BudgetPeriod, BudgetScope, Long?, Long, RolloverPolicy) -> Unit
) {
    var period by rememberSaveable { mutableStateOf(initialBudget?.period ?: BudgetPeriod.MONTHLY) }
    var scope by rememberSaveable { mutableStateOf(initialBudget?.scope ?: BudgetScope.GLOBAL) }
    var limitAmount by rememberSaveable { mutableStateOf(initialBudget?.limitAmount?.toString() ?: "") }
    var carryOver by rememberSaveable { mutableStateOf(initialBudget?.rolloverPolicy == RolloverPolicy.CARRYOVER) }
    var categoryId by rememberSaveable { mutableStateOf(initialBudget?.categoryId) }
    var percentMode by rememberSaveable { mutableStateOf(false) }
    var percentText by rememberSaveable { mutableStateOf("10") }
    var categoryExpanded by remember { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    val percent = percentText.toIntOrNull()?.takeIf { it in 1..100 }
    val percentLimit = percent?.let {
        val monthly = (netMonthlyFlow.toDouble() * it / 100.0).roundToLong()
        if (period == BudgetPeriod.MONTHLY) monthly else (monthly / 4.345).roundToLong()
    }?.takeIf { it > 0L }
    val resolvedLimit = if (percentMode) percentLimit else limitAmount.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val categoryMissing = scope == BudgetScope.CATEGORY && categoryId == null

    val dirty = initialBudget?.let {
        it.period != period || it.scope != scope || it.limitAmount.toString() != limitAmount ||
            (it.rolloverPolicy == RolloverPolicy.CARRYOVER) != carryOver || it.categoryId != categoryId
    } ?: (limitAmount.isNotEmpty() || categoryId != null)
    GuardedBottomSheet(
        isDirty = dirty,
        onDismiss = onDismiss,
        title = if (initialBudget != null) "Modifier le budget" else NEW_BUDGET
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BudgetPeriod.entries.forEach { p ->
                    FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.display) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BudgetScope.entries.forEach { s ->
                    FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(s.display) })
                }
            }

            if (scope == BudgetScope.CATEGORY) {
                ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                    Box(Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
                        FinoraTextField(
                            value = categories.find { it.id == categoryId }?.name ?: "Choisir",
                            onValueChange = {},
                            readOnly = true,
                            label = "Catégorie",
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                        categories.forEach { cat ->
                            DropdownMenuItem(text = { Text(cat.name) }, onClick = { categoryId = cat.id; categoryExpanded = false })
                        }
                    }
                }
                if (submitted && categoryMissing) Text(REQUIRED, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            if (netMonthlyFlow > 0L) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !percentMode, onClick = { percentMode = false }, label = { Text("Montant") })
                    FilterChip(selected = percentMode, onClick = { percentMode = true }, label = { Text("% du net") })
                }
            }

            if (percentMode) {
                FinoraTextField(
                    value = percentText,
                    onValueChange = { percentText = it.filter(Char::isDigit).take(3) },
                    label = "%",
                    trailingIcon = { Text("= ${(percentLimit ?: 0L).formatFcfaFr()}", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                FinoraAmountField(
                    value = limitAmount,
                    onValueChange = { limitAmount = it },
                    label = "Limite",
                    error = if (submitted && resolvedLimit == null) REQUIRED else null
                )
            }
            if (percentMode && submitted && resolvedLimit == null) Text(REQUIRED, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(value = carryOver, role = Role.Switch, onValueChange = { carryOver = it }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Reporter le reste", Modifier.weight(1f))
                Switch(checked = carryOver, onCheckedChange = null)
            }

            FinoraButton(
                onClick = {
                    submitted = true
                    if (resolvedLimit != null && !categoryMissing) {
                        onConfirm(period, scope, categoryId.takeIf { scope == BudgetScope.CATEGORY }, resolvedLimit,
                            if (carryOver) RolloverPolicy.CARRYOVER else RolloverPolicy.NONE)
                    }
                },
                text = if (initialBudget != null) "Enregistrer" else "Créer"
            )
        }
    }
}
