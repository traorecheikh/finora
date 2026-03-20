package com.finora.app.features.budgets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatAmount
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    viewModel: BudgetViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {}
) {
    val statuses by viewModel.budgetStatuses.collectAsState()
    val monthlyNetFlow by viewModel.monthlyNetFlow.collectAsState()
    var showAddSheet by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<com.finora.app.domain.model.Budget?>(null) }
    var budgetToDelete by remember { mutableStateOf<BudgetStatus?>(null) }
    var quickPercent by remember { mutableStateOf<Int?>(null) }

    val totalBudget = statuses.sumOf { it.budget.limitAmount }
    val totalSpent = statuses.sumOf { it.spent }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Budgets", fontWeight = FontWeight.Bold) },
                navigationIcon = { 
                    IconButton(onClick = onNavigateBack) { 
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") 
                    } 
                },
                actions = {
                    TextButton(onClick = onNavigateToHistory) { Text("Historique") }
                    IconButton(onClick = { showAddSheet = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nouveau Budget", tint = FinoraBlue)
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
            // 1. Technical Summary (only when budgets exist)
            if (statuses.isNotEmpty()) item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("VUE D'ENSEMBLE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(totalSpent.formatFcfa(), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
                                Text("CONSOMMÉ", style = MaterialTheme.typography.labelSmall, color = FinoraGreen)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(totalBudget.formatFcfa(), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                                Text("ENVELOPPE GLOBALE", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("ALLOCATIONS % DU NET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Net du cycle: ${monthlyNetFlow.formatFcfa()}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (monthlyNetFlow >= 0L) FinoraGreen else FinoraRed
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 20).forEach { pct ->
                                AssistChip(
                                    onClick = {
                                        quickPercent = pct
                                        showAddSheet = true
                                    },
                                    label = { Text("$pct%") }
                                )
                            }
                        }
                        Text(
                            "Exemple: allouer 5% du net mensuel à une enveloppe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (statuses.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillParentMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("Aucun budget actif.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(statuses, key = { it.budget.id }) { status ->
                    BudgetStatusCard(
                        status = status, 
                        onEdit = { editingBudget = status.budget },
                        onDelete = { budgetToDelete = status }
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        val categories by viewModel.categories.collectAsState()
        AddBudgetSheet(
            categories = categories,
            netMonthlyFlow = monthlyNetFlow,
            initialNetPercent = quickPercent,
            onDismiss = {
                quickPercent = null
                showAddSheet = false
            },
            onConfirm = { period, scope, categoryId, limit, rollover ->
                viewModel.addBudget(period, scope, categoryId, limit, rollover)
                quickPercent = null
                showAddSheet = false
            }
        )
    }

    editingBudget?.let { budget ->
        val categories by viewModel.categories.collectAsState()
        AddBudgetSheet(
            initialBudget = budget,
            categories = categories,
            netMonthlyFlow = monthlyNetFlow,
            onDismiss = { editingBudget = null },
            onConfirm = { period, scope, categoryId, limit, rollover ->
                viewModel.updateBudget(budget.copy(
                    period = period, scope = scope, categoryId = categoryId,
                    limitAmount = limit, rolloverPolicy = rollover
                ))
                editingBudget = null
            }
        )
    }

    budgetToDelete?.let { status ->
        AlertDialog(
            onDismissRequest = { budgetToDelete = null },
            title = { Text("Supprimer ce budget ?") },
            text = {
                Text(
                    "Le budget ${status.budget.scope.display.lowercase()} (${status.budget.period.display.lowercase()}) sera supprimé définitivement."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteBudget(status.budget)
                        budgetToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { budgetToDelete = null }) { Text("Annuler") }
            }
        )
    }
}

@Composable
fun BudgetStatusCard(status: BudgetStatus, onEdit: () -> Unit, onDelete: () -> Unit) {
    val progress = if (status.effectiveLimit > 0L) {
        (status.spent.toDouble() / status.effectiveLimit.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    
    // Animation
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 1000),
        label = "BudgetProgress"
    )
    
    val progressColor = when {
        progress >= 1f -> FinoraRed
        progress >= 0.8f -> FinoraOrange
        else -> FinoraGreen
    }
    
    val icon = when (status.budget.period) {
        BudgetPeriod.WEEKLY -> Icons.Rounded.DonutLarge
        BudgetPeriod.MONTHLY -> Icons.Rounded.DateRange
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(), 
                horizontalArrangement = Arrangement.SpaceBetween, 
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            status.budget.scope.display, 
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            status.budget.period.display, 
                            style = MaterialTheme.typography.bodySmall, 
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDelete) { 
                    Icon(
                        Icons.Default.Delete, 
                        contentDescription = "Supprimer", 
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    ) 
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Progress Bar with value inside/above
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = progressColor
                )
                Text(
                    text = "${status.spent.formatFcfa()} / ${status.effectiveLimit.formatFcfa()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)),
                color = progressColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
            
            if (status.isOverBudget) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = FinoraRed, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Dépassement: ${(status.spent - status.effectiveLimit).formatAmount()} FCFA",
                        style = MaterialTheme.typography.labelSmall,
                        color = FinoraRed
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBudgetSheet(
    initialBudget: com.finora.app.domain.model.Budget? = null,
    categories: List<com.finora.app.domain.model.Category>,
    netMonthlyFlow: Long = 0L,
    initialNetPercent: Int? = null,
    onDismiss: () -> Unit,
    onConfirm: (BudgetPeriod, BudgetScope, Long?, Long, RolloverPolicy) -> Unit
) {
    var period by remember(initialBudget) { mutableStateOf(initialBudget?.period ?: BudgetPeriod.MONTHLY) }
    var scope by remember(initialBudget) { mutableStateOf(initialBudget?.scope ?: BudgetScope.GLOBAL) }
    var limitAmount by remember(initialBudget) { mutableStateOf(initialBudget?.limitAmount?.toString() ?: "") }
    var rolloverPolicy by remember(initialBudget) { mutableStateOf(initialBudget?.rolloverPolicy ?: RolloverPolicy.NONE) }
    var selectedCategoryId by remember(initialBudget) { mutableStateOf(initialBudget?.categoryId) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var inputMode by remember(initialBudget, initialNetPercent, netMonthlyFlow) {
        mutableStateOf(
            if (initialBudget == null && initialNetPercent != null && netMonthlyFlow > 0L) BudgetInputMode.PERCENT_OF_NET
            else BudgetInputMode.FIXED
        )
    }
    var netPercentText by remember(initialBudget, initialNetPercent) {
        mutableStateOf(initialNetPercent?.toString() ?: "10")
    }

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = if (initialBudget != null) "Modifier le Budget" else "Nouveau Budget"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column {
                Text("Période", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    BudgetPeriod.entries.forEach { p ->
                        FilterChip(
                            selected = period == p,
                            onClick = { period = p },
                            label = { Text(p.display) },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
            }

            Column {
                Text("Périmètre", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    BudgetScope.entries.forEach { s ->
                        FilterChip(
                            selected = scope == s,
                            onClick = { scope = s },
                            label = { Text(s.display) },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
            }

            if (scope == BudgetScope.CATEGORY) {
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
            }

            FinoraTextField(
                value = limitAmount,
                onValueChange = { limitAmount = it },
                label = "Limite (FCFA)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            if (netMonthlyFlow > 0L) {
                Column {
                    Text("Mode de calcul", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = inputMode == BudgetInputMode.FIXED,
                            onClick = { inputMode = BudgetInputMode.FIXED },
                            label = { Text("Montant fixe") }
                        )
                        FilterChip(
                            selected = inputMode == BudgetInputMode.PERCENT_OF_NET,
                            onClick = { inputMode = BudgetInputMode.PERCENT_OF_NET },
                            label = { Text("% du net") }
                        )
                    }
                }
            }

            val parsedPercent = netPercentText.toIntOrNull()?.coerceIn(1, 100)
            val derivedMonthly = if (parsedPercent != null && netMonthlyFlow > 0L) {
                ((netMonthlyFlow.toDouble() * parsedPercent.toDouble()) / 100.0).roundToLong()
            } else null
            val derivedForPeriod = when {
                derivedMonthly == null -> null
                period == BudgetPeriod.MONTHLY -> derivedMonthly
                else -> (derivedMonthly.toDouble() / 4.345).roundToLong().coerceAtLeast(1L)
            }

            if (inputMode == BudgetInputMode.PERCENT_OF_NET) {
                FinoraTextField(
                    value = netPercentText,
                    onValueChange = { netPercentText = it },
                    label = "Pourcentage du net (${netMonthlyFlow.formatFcfa()})",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Enveloppe estimée: ${(derivedForPeriod ?: 0L).formatFcfa()} (${period.display.lowercase()})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))

            val resolvedLimit = if (inputMode == BudgetInputMode.PERCENT_OF_NET) derivedForPeriod else limitAmount.toMoneyAmountOrNull()
            val canConfirm = resolvedLimit?.let { it > 0L } == true &&
                    (scope != BudgetScope.CATEGORY || selectedCategoryId != null)
            
            FinoraButton(
                onClick = { resolvedLimit?.let { if (it > 0L) onConfirm(period, scope, selectedCategoryId, it, rolloverPolicy) } },
                text = if (initialBudget != null) "Mettre à jour" else "Créer le budget",
                enabled = canConfirm
            )
        }
    }
}

private enum class BudgetInputMode {
    FIXED,
    PERCENT_OF_NET
}
