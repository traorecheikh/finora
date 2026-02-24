package com.finora.app.features.goals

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
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Flag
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
import com.finora.app.core.util.formatAmount
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.GoalKind
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(viewModel: GoalsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val goals = state.goals
    var showAddSheet by remember { mutableStateOf(false) }
    var addGoalKind by remember { mutableStateOf(GoalKind.SAVINGS) }
    var selectedGoalForContribution by remember { mutableStateOf<Goal?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Objectifs Patrimoniaux", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                actions = {
                    IconButton(onClick = { 
                        addGoalKind = GoalKind.WEALTH_PATHWAY
                        showAddSheet = true 
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = "Balance Pathway", tint = FinoraGreen)
                    }
                    IconButton(onClick = { 
                        addGoalKind = GoalKind.SAVINGS
                        showAddSheet = true 
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nouvel Objectif", tint = FinoraBlue)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                val totalProgress = if (goals.isNotEmpty()) {
                    val totalTarget = goals.sumOf { it.goal.targetAmount }
                    val totalCurrent = goals.sumOf { it.goal.currentAmount }
                    if (totalTarget > 0L) ((totalCurrent.toDouble() / totalTarget.toDouble()) * 100.0).toInt() else 0
                } else 0

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(FinoraGreen.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Flag, null, tint = FinoraGreen)
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text("PROGRESSION GLOBALE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${totalProgress}% Réalisé", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                            if (state.monthlySurplus > 0) {
                                Text("Surplus mensuel estimé : ${state.monthlySurplus.formatAmount()} F", style = MaterialTheme.typography.labelSmall, color = FinoraGreen)
                            }
                        }
                    }
                }
            }

            if (goals.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillParentMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("Aucun objectif défini.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(goals) { goalWithEta ->
                    GoalItem(
                        goal = goalWithEta.goal,
                        estimatedMonths = goalWithEta.estimatedMonths,
                        onContribute = { selectedGoalForContribution = goalWithEta.goal },
                        onDelete = { viewModel.deleteGoal(goalWithEta.goal) }
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddGoalSheet(
            kind = addGoalKind,
            onDismiss = { showAddSheet = false },
            onConfirm = { name, amount, deadline, kind ->
                viewModel.addGoal(name, amount, deadline, kind)
                showAddSheet = false
            }
        )
    }

    selectedGoalForContribution?.let { goal ->
        ContributeToGoalSheet(
            goal = goal,
            onDismiss = { selectedGoalForContribution = null },
            onConfirm = { amount ->
                viewModel.contributeToGoal(goal, amount)
                selectedGoalForContribution = null
            }
        )
    }
}

@Composable
fun GoalItem(goal: Goal, estimatedMonths: Double?, onContribute: () -> Unit, onDelete: () -> Unit) {
    val progress = if (goal.targetAmount > 0L) {
        (goal.currentAmount.toDouble() / goal.targetAmount.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = goal.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    
                    if (goal.isCompleted) {
                        Text("Objectif atteint ! ✨", style = MaterialTheme.typography.labelSmall, color = FinoraGreen)
                    } else if (estimatedMonths != null) {
                        val label = if (estimatedMonths < 1.0) "Réalisable ce mois" else "Réalisable dans ${estimatedMonths.toInt()} mois"
                        Text(label, style = MaterialTheme.typography.labelSmall, color = FinoraBlue)
                    } else {
                        Text("Aucun surplus détecté pour cet objectif", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = FinoraBlue
                )
                Text(
                    text = "${goal.currentAmount.formatAmount()} / ${goal.targetAmount.formatAmount()} FCFA",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = FinoraBlue,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            if (goal.kind == GoalKind.SAVINGS) {
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onContribute,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FinoraBlue.copy(alpha = 0.05f), contentColor = FinoraBlue),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("Contribuer à l'objectif", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContributeToGoalSheet(goal: Goal, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var amount by remember { mutableStateOf("") }
    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Contribuer à « ${goal.name} »"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FinoraTextField(
                value = amount,
                onValueChange = { amount = it },
                label = "Montant (FCFA)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            FinoraButton(
                onClick = { amount.toMoneyAmountOrNull()?.let { if (it > 0L) onConfirm(it) } },
                text = "Ajouter",
                enabled = amount.toMoneyAmountOrNull()?.let { it > 0L } == true
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGoalSheet(kind: GoalKind, onDismiss: () -> Unit, onConfirm: (String, Long, Long?, GoalKind) -> Unit) {
    var name by remember(kind) { mutableStateOf(if (kind == GoalKind.WEALTH_PATHWAY) "Objectif Patrimoine" else "") }
    var amount by remember { mutableStateOf("") }
    var selectedDeadline by remember { mutableStateOf<java.time.LocalDate?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = if (kind == GoalKind.WEALTH_PATHWAY) "Nouveau Pathway" else "Nouvel Objectif"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FinoraTextField(
                value = name,
                onValueChange = { name = it },
                label = "Nom de l'objectif",
                modifier = Modifier.fillMaxWidth()
            )
            FinoraTextField(
                value = amount,
                onValueChange = { amount = it },
                label = if (kind == GoalKind.WEALTH_PATHWAY) "Solde Cible (FCFA)" else "Montant Cible (FCFA)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            
            if (kind == GoalKind.WEALTH_PATHWAY) {
                Text(
                    "Ce Pathway suit votre solde total. Finora vous alertera lors des paliers de 25%, 50% et 75%.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // Date Picker Trigger
            Column {
                Text(
                    text = "Échéance",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = selectedDeadline?.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) ?: "Sélectionner une date (Optionnel)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (selectedDeadline == null) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            FinoraButton(
                onClick = {
                    val amountVal = amount.toMoneyAmountOrNull()
                    if (name.isNotBlank() && amountVal != null) {
                        val deadlineMs = selectedDeadline?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                        onConfirm(name, amountVal, deadlineMs, kind)
                    }
                },
                text = if (kind == GoalKind.WEALTH_PATHWAY) "Lancer le Pathway" else "Créer l'objectif",
                enabled = name.isNotBlank() && amount.toMoneyAmountOrNull() != null
            )
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { ms ->
                        selectedDeadline = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annuler") } }
        ) { DatePicker(state = datePickerState) }
    }
}
