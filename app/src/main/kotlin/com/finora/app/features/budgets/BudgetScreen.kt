package com.finora.app.features.budgets

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.util.formatAmount
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    viewModel: BudgetViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val statuses by viewModel.budgetStatuses.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    val totalBudget = statuses.sumOf { it.budget.limitAmount }
    val totalSpent = statuses.sumOf { it.spent }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Gestion des Budgets", fontWeight = FontWeight.Bold) },
                navigationIcon = { 
                    IconButton(onClick = onNavigateBack) { 
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") 
                    } 
                },
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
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
            // 1. Technical Summary
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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

            if (statuses.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillParentMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("Aucun budget actif.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(statuses, key = { it.budget.id }) { status ->
                    BudgetStatusCard(status = status, onDelete = { viewModel.deleteBudget(status.budget) })
                }
            }
        }
    }

    if (showAddDialog) {
        val categories by viewModel.categories.collectAsState()
        AddBudgetDialog(
            categories = categories,
            onDismiss = { showAddDialog = false },
            onConfirm = { period, scope, categoryId, limit, rollover ->
                viewModel.addBudget(period, scope, categoryId, limit, rollover)
                showAddDialog = false
            }
        )
    }
}

@Composable
fun BudgetStatusCard(status: BudgetStatus, onDelete: () -> Unit) {
    val progress = if (status.budget.limitAmount > 0) (status.spent / status.budget.limitAmount).toFloat().coerceIn(0f, 1f) else 0f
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
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                    text = "${status.spent.formatFcfa()} / ${status.budget.limitAmount.formatFcfa()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = progressColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            
            if (status.isOverBudget) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = FinoraRed, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Dépassement: ${(status.spent - status.budget.limitAmount).formatAmount()} FCFA",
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
fun AddBudgetDialog(
    categories: List<com.finora.app.domain.model.Category>,
    onDismiss: () -> Unit,
    onConfirm: (BudgetPeriod, BudgetScope, Long?, Double, RolloverPolicy) -> Unit
) {
    var period by remember { mutableStateOf(BudgetPeriod.MONTHLY) }
    var scope by remember { mutableStateOf(BudgetScope.GLOBAL) }
    var limitAmount by remember { mutableStateOf("") }
    var rolloverPolicy by remember { mutableStateOf(RolloverPolicy.NONE) }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var categoryExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouveau Budget", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Text("Période", style = MaterialTheme.typography.labelMedium)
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
                    Text("Périmètre", style = MaterialTheme.typography.labelMedium)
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
                    val selectedName = categories.find { it.id == selectedCategoryId }?.name ?: "Choisir..."
                    ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                        OutlinedTextField(
                            value = selectedName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Catégorie") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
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

                OutlinedTextField(
                    value = limitAmount, onValueChange = { limitAmount = it },
                    label = { Text("Limite (FCFA)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            val canConfirm = limitAmount.toDoubleOrNull()?.let { it > 0 } == true &&
                    (scope != BudgetScope.CATEGORY || selectedCategoryId != null)
            Button(
                onClick = { limitAmount.toDoubleOrNull()?.let { if (it > 0) onConfirm(period, scope, selectedCategoryId, it, rolloverPolicy) } },
                enabled = canConfirm
            ) { Text("Créer le budget") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
