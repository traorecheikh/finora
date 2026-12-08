package com.finora.app.features.goals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.rememberUndoSnackbar
import androidx.compose.material.icons.rounded.Flag
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.GoalKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

// Shared labels (one source per word).
private const val NEW_GOAL = "Nouvel objectif"
private const val ADD = "Ajouter"
private const val WITHDRAW = "Retirer"
private const val DELETE = "Supprimer"
private const val CANCEL = "Annuler"
private const val SAVINGS = "Épargne"
private const val DONE = "Atteint"
private const val REQUIRED = "Requis"
private const val PICK = "Choisir"

internal fun LocalDate.formatFr(): String =
    atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()

private enum class MoveKind { ADD, WITHDRAW }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(
    viewModel: GoalsViewModel = hiltViewModel(),
    onNavigateToDetail: (Long) -> Unit = {},
    onNavigateToDebts: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val busyIds by viewModel.busyGoalIds.collectAsStateWithLifecycle()
    val wealthGoals = state.goals.filter { it.goal.kind != GoalKind.DEBT }
    val debtGoals = state.goals.filter { it.goal.kind == GoalKind.DEBT }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Goal?>(null) }
    var moving by remember { mutableStateOf<Pair<Goal, MoveKind>?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbar)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is GoalEvent.Deleted -> undo.showAndAwait("Objectif supprimé", onUndo = { viewModel.undoDelete(event.goal) })
                is GoalEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            FinoraTopBar(title = "Objectifs") {
                IconButton(onClick = { showAddSheet = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = NEW_GOAL)
                }
            }
        }
    ) { paddingValues ->
        if (state.isLoading) {
            FinoraLoading(Modifier.padding(paddingValues))
            return@Scaffold
        }
        val savingsColor = MaterialTheme.colorScheme.primary
        val debtColor = MaterialTheme.colorScheme.negative
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.unallocatedBalance > 0L) item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Disponible", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(state.unallocatedBalance.formatFcfaFr(), fontWeight = FontWeight.Bold)
                }
            }

            if (state.goals.isEmpty()) {
                item {
                    FinoraEmptyState(
                        icon = Icons.Rounded.Flag,
                        title = "Aucun objectif",
                        actionLabel = "Créer un objectif",
                        onAction = { showAddSheet = true }
                    )
                }
            }

            fun section(title: String, list: List<GoalWithEta>, accent: Color) {
                if (list.isEmpty()) return
                item(key = "h-$title") {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(list, key = { it.goal.id }) { g ->
                    GoalItem(
                        item = g,
                        accentColor = accent,
                        busy = g.goal.id in busyIds,
                        onClick = { onNavigateToDetail(g.goal.id) },
                        onAdd = { moving = g.goal to MoveKind.ADD },
                        onWithdraw = { moving = g.goal to MoveKind.WITHDRAW },
                        onDelete = { toDelete = g.goal }
                    )
                }
            }
            section(SAVINGS, wealthGoals, savingsColor)
            section("Dettes", debtGoals, debtColor)

            item(key = "debts") {
                ListItem(
                    headlineContent = { Text("Mes dettes") },
                    trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null) },
                    modifier = Modifier.clickable(onClick = onNavigateToDebts).heightIn(min = 48.dp),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }
    }

    if (showAddSheet) {
        AddGoalSheet(
            onDismiss = { showAddSheet = false },
            onConfirm = { name, amount, deadline, kind ->
                viewModel.addGoal(name, amount, deadline, kind)
                showAddSheet = false
            }
        )
    }

    toDelete?.let { goal ->
        FinoraConfirmDialog(
            title = "$DELETE « ${goal.name} » ?",
            confirmLabel = DELETE,
            destructive = true,
            onConfirm = { viewModel.deleteGoal(goal); toDelete = null },
            onDismiss = { toDelete = null }
        )
    }

    moving?.let { (goal, kind) ->
        AmountDialog(
            title = if (kind == MoveKind.ADD) ADD else WITHDRAW,
            onDismiss = { moving = null },
            onConfirm = { amount ->
                if (kind == MoveKind.ADD) viewModel.contribute(goal.id, amount) else viewModel.withdraw(goal.id, amount)
                moving = null
            }
        )
    }
}

/** Small amount dialog shared by goals list and detail. Validates on submit. */
@Composable
internal fun AmountDialog(title: String, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            FinoraAmountField(
                value = text,
                onValueChange = { text = it; error = false },
                label = "Montant",
                error = if (error) REQUIRED else null
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = text.toMoneyAmountOrNull()
                if (amount == null || amount <= 0L) error = true else onConfirm(amount)
            }) { Text(title) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(CANCEL) } }
    )
}

@Composable
fun GoalItem(
    item: GoalWithEta,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    busy: Boolean = false,
    onClick: () -> Unit = {},
    onAdd: () -> Unit = {},
    onWithdraw: () -> Unit = {},
    onDelete: () -> Unit
) {
    val goal = item.goal
    var menu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            com.finora.app.core.ui.FinoraDualRing(
                progress = item.progressFraction,
                timeProgress = item.timeProgress,
                size = 56.dp,
                strokeWidth = 6.dp,
                progressColor = if (goal.isCompleted) MaterialTheme.colorScheme.positive else accentColor
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(goal.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    if (goal.isCompleted) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.Star, contentDescription = DONE, tint = MaterialTheme.colorScheme.positive, modifier = Modifier.size(16.dp))
                    } else if (item.isDelayed) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.Warning, contentDescription = "En retard", tint = MaterialTheme.colorScheme.negative, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    if (item.hasValidTarget) "${(item.progressFraction * 100).toInt()}% · ${goal.currentAmount.formatFcfaFr()} / ${goal.targetAmount.formatFcfaFr()}"
                    else "Cible manquante",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val status = if (goal.isCompleted) DONE else item.statusLabel.lineSequence().firstOrNull().orEmpty()
                if (status.isNotBlank()) {
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.isDelayed) MaterialTheme.colorScheme.negative else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }, enabled = !busy) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(ADD) }, onClick = { menu = false; onAdd() })
                    DropdownMenuItem(text = { Text(WITHDRAW) }, onClick = { menu = false; onWithdraw() })
                    DropdownMenuItem(
                        text = { Text(DELETE, color = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGoalSheet(onDismiss: () -> Unit, onConfirm: (String, Long, Long?, GoalKind) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var deadlineEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var kind by rememberSaveable { mutableStateOf(GoalKind.WEALTH_PATHWAY) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    val today = LocalDate.now()
    val deadline = deadlineEpochDay?.let(LocalDate::ofEpochDay)
    val amountVal = amount.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val deadlineValid = deadline == null || deadline.isAfter(today)
    val nameError = submitted && name.isBlank()
    val amountError = submitted && amountVal == null

    GuardedBottomSheet(isDirty = name.isNotBlank() || amount.isNotEmpty() || deadline != null, onDismiss = onDismiss, title = NEW_GOAL) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FinoraTextField(value = name, onValueChange = { name = it.take(60) }, label = "Nom", modifier = Modifier.fillMaxWidth())
            if (nameError) Text(REQUIRED, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(GoalKind.WEALTH_PATHWAY to SAVINGS, GoalKind.DEBT to "Dette").forEach { (k, label) ->
                    FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(label) })
                }
            }

            FinoraAmountField(
                value = amount,
                onValueChange = { amount = it },
                label = "Montant cible",
                error = if (amountError) REQUIRED else null
            )

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text("Échéance (facultatif) : ${deadline?.formatFr() ?: PICK}") }
            if (!deadlineValid) {
                Text("Date passée", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } else if (amountVal != null && deadline != null) {
                val months = ChronoUnit.MONTHS.between(today, deadline).coerceAtLeast(1L)
                Text(
                    "≈ ${(amountVal / months).formatFcfaFr()} par mois",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            FinoraButton(
                onClick = {
                    submitted = true
                    if (name.isNotBlank() && amountVal != null && deadlineValid) {
                        val ms = deadline?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                        onConfirm(name.trim(), amountVal, ms, kind)
                    }
                },
                text = "Créer"
            )
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        deadlineEpochDay = Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).toLocalDate().toEpochDay()
                    }
                    showDatePicker = false
                }) { Text(PICK) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(CANCEL) } }
        ) { DatePicker(state = pickerState) }
    }
}
