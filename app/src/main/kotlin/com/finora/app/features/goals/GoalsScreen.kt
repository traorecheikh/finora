package com.finora.app.features.goals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.ui.unit.sp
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
import com.finora.app.ui.theme.FinoraRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(
    viewModel: GoalsViewModel = hiltViewModel(),
    onNavigateToDetail: (Long) -> Unit = {},
    onNavigateToDebts: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val goals = state.goals
    val wealthGoals = goals.filter { it.goal.kind != GoalKind.DEBT }
    val debtGoals = goals.filter { it.goal.kind == GoalKind.DEBT }
    var showAddSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Pathways de Fortune", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                actions = {
                    IconButton(onClick = { showAddSheet = true }) {
                        Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = "Nouveau Pathway", tint = FinoraGreen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                val totalProgress = if (goals.isNotEmpty()) {
                    val avgProgress = goals.map { g ->
                        if (g.goal.targetAmount > 0L)
                            (g.goal.currentAmount.toDouble() / g.goal.targetAmount.toDouble()).coerceIn(0.0, 1.0)
                        else 0.0
                    }.average()
                    (avgProgress * 100.0).toInt().coerceIn(0, 100)
                } else 0

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
                ) {
                    Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(FinoraGreen.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Flag, null, tint = FinoraGreen)
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text("ACCOMPLISSEMENT GLOBAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${totalProgress}% Réalisé", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ÉPARGNE NETTE MENSUELLE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            state.monthlySurplus.formatAmount() + " FCFA",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (state.monthlySurplus >= 0L) FinoraGreen else FinoraRed
                        )
                        Text(
                            "Revenus du mois - dépenses du mois. C'est la capacité réelle à financer vos objectifs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "Progression calculée sur le solde disponible total, alloué par priorité — non cloisonné par objectif.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (goals.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillParentMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("Aucun Pathway défini.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                item {
                    Text(
                        text = "Patrimoine (${wealthGoals.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (wealthGoals.isEmpty()) {
                    item {
                        Text(
                            "Aucun objectif patrimoine.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else items(wealthGoals, key = { it.goal.id }) { goalWithEta ->
                    GoalItem(
                        goal = goalWithEta.goal,
                        statusLabel = goalWithEta.statusLabel,
                        isDelayed = goalWithEta.isDelayed,
                        timeProgress = goalWithEta.timeProgress,
                        onDelete = { viewModel.deleteGoal(goalWithEta.goal) },
                        onClick = { onNavigateToDetail(goalWithEta.goal.id) }
                    )
                }

                if (debtGoals.isNotEmpty()) {
                    item {
                        Text(
                            text = "Engagements (${debtGoals.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(debtGoals, key = { it.goal.id }) { goalWithEta ->
                        GoalItem(
                            goal = goalWithEta.goal,
                            statusLabel = goalWithEta.statusLabel,
                            isDelayed = goalWithEta.isDelayed,
                            timeProgress = goalWithEta.timeProgress,
                            accentColor = FinoraRed,
                            onDelete = { viewModel.deleteGoal(goalWithEta.goal) },
                            onClick = { onNavigateToDetail(goalWithEta.goal.id) }
                        )
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onNavigateToDebts() },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, FinoraRed.copy(alpha = 0.20f))
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(FinoraRed.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.AccountBalanceWallet, null, tint = FinoraRed)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("MES ENGAGEMENTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Maîtriser vos remboursements", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = FinoraRed.copy(alpha = 0.5f))
                        }
                    }
                }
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
}

@Composable
fun GoalItem(
    goal: Goal,
    statusLabel: String,
    isDelayed: Boolean,
    timeProgress: Float?,
    accentColor: Color = FinoraBlue,
    onDelete: () -> Unit,
    onClick: () -> Unit = {}
) {
    val progress = if (goal.targetAmount > 0L) {
        (goal.currentAmount.toDouble() / goal.targetAmount.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            com.finora.app.core.ui.FinoraDualRing(
                progress = progress,
                timeProgress = timeProgress,
                size = 64.dp,
                strokeWidth = 6.dp,
                progressColor = if (goal.isCompleted) FinoraGreen else accentColor
            )
            
            Spacer(modifier = Modifier.width(20.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = goal.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.width(8.dp))
                    AssistChip(
                        onClick = {},
                        label = { Text(if (goal.kind == GoalKind.DEBT) "Dette" else "Patrimoine") },
                        enabled = false
                    )
                    if (goal.isCompleted) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.Star, null, tint = FinoraGreen, modifier = Modifier.size(16.dp))
                    } else if (isDelayed) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.Warning, null, tint = FinoraRed, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = if (goal.isCompleted) "FÉLICITATIONS ! Objectif atteint. ✨" else statusLabel, 
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp, fontWeight = if (goal.isCompleted) FontWeight.Black else FontWeight.Normal), 
                    color = if (goal.isCompleted) FinoraGreen else if (isDelayed) FinoraRed else accentColor
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                val progressLabel = if (goal.kind == GoalKind.DEBT) "Remboursé" else "Construit"
                Text(
                    text = "${(progress * 100).toInt()}% · $progressLabel: ${goal.currentAmount.formatAmount()} / ${goal.targetAmount.formatAmount()} FCFA",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGoalSheet(onDismiss: () -> Unit, onConfirm: (String, Long, Long?, GoalKind) -> Unit) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var selectedDeadline by remember { mutableStateOf<java.time.LocalDate?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedKind by remember { mutableStateOf(GoalKind.WEALTH_PATHWAY) }

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Nouveau Pathway"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FinoraTextField(
                value = name,
                onValueChange = { name = it },
                label = "Nom de l'objectif",
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    GoalKind.WEALTH_PATHWAY to "Patrimoine",
                    GoalKind.DEBT to "Dette"
                ).forEach { (kind, label) ->
                    FilterChip(
                        selected = selectedKind == kind,
                        onClick = { selectedKind = kind },
                        label = { Text(label) }
                    )
                }
            }
            FinoraTextField(
                value = amount,
                onValueChange = { amount = it },
                label = "Solde Cible (FCFA)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            
            Column {
                Text(
                    text = "Échéance souhaitée",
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
                        text = selectedDeadline?.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) ?: "Sélectionner une date",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (selectedDeadline == null) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
                    )
                }
                
                val amountVal = amount.toMoneyAmountOrNull()
                if (amountVal != null && selectedDeadline != null) {
                    val months = java.time.temporal.ChronoUnit.MONTHS.between(java.time.LocalDate.now(), selectedDeadline!!)
                    val requiredPerMonth = if (months > 0) amountVal / months else amountVal
                    if (requiredPerMonth > 1_000_000L || months <= 0) {
                        Text(
                            text = "⚠ L'effort requis est de ${requiredPerMonth.formatAmount()} FCFA/mois. L'échéance est-elle réaliste ?",
                            color = FinoraRed,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                        )
                    }
                }
            }
            
            val deadlineIsValid = selectedDeadline == null || !selectedDeadline!!.isBefore(java.time.LocalDate.now().plusDays(1))
            if (selectedDeadline != null && !deadlineIsValid) {
                Text(
                    text = "⚠ L'échéance ne peut pas être dans le passé.",
                    color = FinoraRed,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            FinoraButton(
                onClick = {
                    val amountVal = amount.toMoneyAmountOrNull()
                    if (name.isNotBlank() && amountVal != null && deadlineIsValid) {
                        val deadlineMs = selectedDeadline?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                        onConfirm(name, amountVal, deadlineMs, selectedKind)
                    }
                },
                text = "Lancer le Pathway",
                enabled = name.isNotBlank() && amount.toMoneyAmountOrNull() != null && deadlineIsValid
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
