package com.finora.app.features.debts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraDualRing
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Cadence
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
    var showAddSheet by remember { mutableStateOf(false) }

    val iOweDebts = debts.filter { it.direction == DebtDirection.I_OWE && !it.isCompleted }
    val theyOweDebts = debts.filter { it.direction == DebtDirection.THEY_OWE && !it.isCompleted }
    val completedDebts = debts.filter { it.isCompleted }

    val totalIOwe = iOweDebts.sumOf { it.remainingAmount }
    val totalOwedToMe = theyOweDebts.sumOf { it.remainingAmount }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Dettes & Créances", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = FinoraBlue,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Ajouter une dette")
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SummaryChip(
                        label = "Je dois",
                        amount = totalIOwe,
                        color = FinoraRed,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryChip(
                        label = "On me doit",
                        amount = totalOwedToMe,
                        color = FinoraGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (debts.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillParentMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AttachMoney,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            "Aucune dette enregistrée",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            "Ajoutez une dette pour suivre vos remboursements",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FinoraButton(
                            onClick = { showAddSheet = true },
                            text = "Ajouter une dette",
                            modifier = Modifier.width(240.dp)
                        )
                    }
                }
            } else {
                if (iOweDebts.isNotEmpty()) {
                    item {
                        Text(
                            "CE QUE JE DOIS",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(iOweDebts, key = { it.id }) { debt ->
                        DebtCard(
                            debt = debt,
                            metrics = metrics[debt.id],
                            accentColor = FinoraRed,
                            onClick = { onNavigateToDetail(debt.id) }
                        )
                    }
                }

                if (theyOweDebts.isNotEmpty()) {
                    item {
                        Text(
                            "CE QU'ON ME DOIT",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(theyOweDebts, key = { it.id }) { debt ->
                        DebtCard(
                            debt = debt,
                            metrics = metrics[debt.id],
                            accentColor = FinoraGreen,
                            onClick = { onNavigateToDetail(debt.id) }
                        )
                    }
                }

                if (completedDebts.isNotEmpty()) {
                    item {
                        Text(
                            "SOLDÉES",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(completedDebts, key = { it.id }) { debt ->
                        DebtCard(
                            debt = debt,
                            metrics = metrics[debt.id],
                            accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { onNavigateToDetail(debt.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddDebtSheet(
            categories = categories,
            onDismiss = { showAddSheet = false },
            onGetPlans = { amount, deadline, safeSpend ->
                viewModel.getSuggestedPlans(amount, deadline, safeSpend)
            },
            onConfirm = { label, counterparty, direction, amount, deadline, notes, plan, startDate, categoryId ->
                viewModel.addDebt(label, counterparty, direction, amount, deadline, notes, plan, startDate, categoryId)
                showAddSheet = false
            }
        )
    }
}

@Composable
private fun SummaryChip(
    label: String,
    amount: Long,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.15f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                amount.formatFcfa(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}

@Composable
private fun DebtCard(
    debt: Debt,
    metrics: DebtMetrics?,
    accentColor: Color,
    onClick: () -> Unit
) {
    val today = LocalDate.now()
    val zoneId = ZoneId.systemDefault()
    val hasPlan = debt.recurringRuleId != null

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.12f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        debt.counterparty,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        debt.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (metrics != null) {
                    FinoraDualRing(
                        progress = metrics.progressFraction,
                        timeProgress = debt.deadlineDate?.let {
                            val deadline = Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                            val totalDays = ChronoUnit.DAYS.between(
                                Instant.ofEpochMilli(debt.createdAt).atZone(zoneId).toLocalDate(),
                                deadline
                            ).toDouble().coerceAtLeast(1.0)
                            val elapsed = ChronoUnit.DAYS.between(
                                Instant.ofEpochMilli(debt.createdAt).atZone(zoneId).toLocalDate(),
                                today
                            ).toDouble().coerceAtLeast(0.0)
                            (elapsed / totalDays).toFloat().coerceIn(0f, 1f)
                        },
                        progressColor = accentColor,
                        size = 52.dp,
                        strokeWidth = 5.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { metrics?.progressFraction ?: 0f },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = accentColor,
                trackColor = accentColor.copy(alpha = 0.12f)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${debt.remainingAmount.formatFcfa()} restants",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = accentColor
                )

                if (!hasPlan) {
                    Badge(
                        containerColor = FinoraOrange.copy(alpha = 0.12f),
                        contentColor = FinoraOrange
                    ) {
                        Text(
                            "Aucun plan • Configurer",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    metrics?.nextPaymentDate?.let { nextDate ->
                        val daysUntil = ChronoUnit.DAYS.between(today, nextDate)
                        val label = when {
                            daysUntil < 0 -> "En retard"
                            daysUntil == 0L -> "Aujourd'hui"
                            daysUntil == 1L -> "Demain"
                            else -> "dans $daysUntil j"
                        }
                        Badge(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            Text(
                                "Prochain: ${metrics.nextPaymentAmount.formatFcfa()} $label",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDebtSheet(
    categories: List<Category>,
    onDismiss: () -> Unit,
    onGetPlans: (Long, Long?, Long) -> List<ReimbursementPlan>,
    onConfirm: (String, String, DebtDirection, Long, Long?, String?, ReimbursementPlan?, LocalDate?, Long?) -> Unit
) {
    var step by remember { mutableStateOf(1) }
    var direction by remember { mutableStateOf(DebtDirection.I_OWE) }
    var counterparty by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showNotes by remember { mutableStateOf(false) }
    var hasDeadline by remember { mutableStateOf(false) }
    var deadlineMillis by remember { mutableStateOf<Long?>(null) }
    var showDeadlinePicker by remember { mutableStateOf(false) }
    var selectedPlan by remember { mutableStateOf<ReimbursementPlan?>(null) }
    var noPlan by remember { mutableStateOf(false) }
    var startDateMillis by remember { mutableStateOf<Long?>(null) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var plans by remember { mutableStateOf<List<ReimbursementPlan>>(emptyList()) }
    var customAmountStr by remember { mutableStateOf("") }
    var customCadence by remember { mutableStateOf(Cadence.MONTHLY) }
    var customCadenceExpanded by remember { mutableStateOf(false) }

    val zoneId = ZoneId.systemDefault()

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = when (step) {
            1 -> "Nouvelle dette (1/5)"
            2 -> "Montant & objet (2/5)"
            3 -> "Date limite (3/5)"
            4 -> "Plan de remboursement (4/5)"
            else -> "Premier versement (5/5)"
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                (1..5).forEach { dot ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(if (dot == step) 10.dp else 7.dp)
                            .clip(RoundedCornerShape(50.dp))
                            .background(if (dot == step) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (step) {
                    1 -> {
                        Text(
                            "Dans quel sens va la dette ?",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        DirectionCard(
                            label = "Je dois de l'argent",
                            subtitle = "À quelqu'un d'autre",
                            selected = direction == DebtDirection.I_OWE,
                            onClick = { direction = DebtDirection.I_OWE }
                        )
                        DirectionCard(
                            label = "On me doit de l'argent",
                            subtitle = "Quelqu'un me doit",
                            selected = direction == DebtDirection.THEY_OWE,
                            onClick = { direction = DebtDirection.THEY_OWE }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FinoraTextField(
                            value = counterparty,
                            onValueChange = { counterparty = it },
                            label = if (direction == DebtDirection.I_OWE) "À qui devez-vous ?" else "Qui vous doit ?",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    2 -> {
                        Text(
                            "Quel montant ?",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FinoraTextField(
                            value = amountStr,
                            onValueChange = { amountStr = it },
                            label = "Montant (FCFA)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FinoraTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = "Pour quoi ? (ex: Prêt MacBook)",
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            onClick = { showNotes = !showNotes },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                if (showNotes) "Masquer les notes" else "Ajouter une note (facultatif)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = showNotes) {
                            FinoraTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = "Note (facultatif)",
                                modifier = Modifier.fillMaxWidth()
                            )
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
                    }

                    3 -> {
                        Text(
                            "Y a-t-il une date limite ?",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        DeadlineOptionCard(
                            label = "Non, je rembourse à mon rythme",
                            subtitle = "Nous suggérerons un plan sur 12 mois",
                            selected = !hasDeadline,
                            onClick = { hasDeadline = false; deadlineMillis = null }
                        )
                        DeadlineOptionCard(
                            label = "Oui, avant une date précise",
                            subtitle = deadlineMillis?.let {
                                Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                                    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                            } ?: "Choisir une date",
                            selected = hasDeadline,
                            onClick = { hasDeadline = true; showDeadlinePicker = true }
                        )
                    }

                    4 -> {
                        val amount = amountStr.toMoneyAmountOrNull() ?: 0L
                        LaunchedEffect(step) {
                            if (plans.isEmpty()) {
                                plans = onGetPlans(amount, deadlineMillis, 5000L)
                            }
                        }
                        Text(
                            "Choisissez votre rythme",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        plans.forEach { plan ->
                            PlanCard(
                                plan = plan,
                                selected = selectedPlan == plan && !noPlan,
                                onClick = { selectedPlan = plan; noPlan = false }
                            )
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                noPlan = true; selectedPlan = null
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(0.dp),
                            border = BorderStroke(
                                1.dp,
                                if (noPlan) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Text(
                                "Sans plan de remboursement",
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!noPlan && selectedPlan == null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Plan personnalisé",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FinoraTextField(
                                value = customAmountStr,
                                onValueChange = { customAmountStr = it },
                                label = "Montant par période (FCFA)",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            ExposedDropdownMenuBox(expanded = customCadenceExpanded, onExpandedChange = { customCadenceExpanded = it }) {
                                Box(modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
                                    FinoraTextField(
                                        value = customCadence.display,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = "Fréquence",
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customCadenceExpanded) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                ExposedDropdownMenu(expanded = customCadenceExpanded, onDismissRequest = { customCadenceExpanded = false }) {
                                    Cadence.entries.forEach { c ->
                                        DropdownMenuItem(text = { Text(c.display) }, onClick = { customCadence = c; customCadenceExpanded = false })
                                    }
                                }
                            }
                        }
                    }

                    5 -> {
                        Text(
                            "Premier versement",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Quand souhaitez-vous effectuer le premier remboursement ?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val startLabel = startDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                        } ?: "Aujourd'hui"
                        OutlinedButton(
                            onClick = { showStartDatePicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Premier versement : $startLabel")
                        }
                        val effectivePlan = selectedPlan ?: customAmountStr.toMoneyAmountOrNull()?.let { amt ->
                            ReimbursementPlan(
                                cadence = customCadence,
                                amountPerPeriod = amt,
                                totalPeriods = 0,
                                estimatedMonths = 0.0,
                                monthlyImpact = amt,
                                isAffordable = true,
                                tag = "Personnalisé"
                            )
                        }
                        if (effectivePlan != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = FinoraBlue.copy(alpha = 0.06f)),
                                elevation = CardDefaults.cardElevation(0.dp),
                                border = BorderStroke(1.dp, FinoraBlue.copy(alpha = 0.12f))
                            ) {
                                Text(
                                    "Votre plan : ${effectivePlan.amountPerPeriod.formatFcfa()} ${effectivePlan.cadence.display.lowercase()} à partir du $startLabel",
                                    modifier = Modifier.padding(14.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinoraBlue
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 1) {
                    OutlinedButton(
                        onClick = { step-- },
                        modifier = Modifier.weight(1f)
                    ) { Text("Retour") }
                } else {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) { Text("Annuler") }
                }

                val canAdvance = when (step) {
                    1 -> counterparty.isNotBlank()
                    2 -> amountStr.toMoneyAmountOrNull() != null && label.isNotBlank()
                    3 -> !hasDeadline || deadlineMillis != null
                    4 -> noPlan || selectedPlan != null || (customAmountStr.toMoneyAmountOrNull() != null)
                    else -> true
                }
                FinoraButton(
                    onClick = {
                        if (step < 5 && !(step == 4 && noPlan)) {
                            step++
                        } else {
                            val amount = amountStr.toMoneyAmountOrNull() ?: return@FinoraButton
                            val effectivePlan = when {
                                noPlan -> null
                                selectedPlan != null -> selectedPlan
                                else -> customAmountStr.toMoneyAmountOrNull()?.let { amt ->
                                    ReimbursementPlan(
                                        cadence = customCadence,
                                        amountPerPeriod = amt,
                                        totalPeriods = 0,
                                        estimatedMonths = 0.0,
                                        monthlyImpact = amt,
                                        isAffordable = true,
                                        tag = "Personnalisé"
                                    )
                                }
                            }
                            val startDate = startDateMillis?.let {
                                Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                            }
                            onConfirm(label, counterparty, direction, amount, deadlineMillis, notes, effectivePlan, startDate, selectedCategoryId)
                        }
                    },
                    text = if (step == 5 || (step == 4 && noPlan)) "Créer la dette" else "Suivant →",
                    enabled = canAdvance,
                    modifier = Modifier.weight(1.4f)
                )
            }
        }
    }

    if (showDeadlinePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = deadlineMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDeadlinePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    deadlineMillis = state.selectedDateMillis
                    showDeadlinePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDeadlinePicker = false }) { Text("Annuler") } }
        ) { DatePicker(state = state) }
    }

    if (showStartDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = startDateMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    startDateMillis = state.selectedDateMillis
                    showStartDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showStartDatePicker = false }) { Text("Annuler") } }
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun DirectionCard(
    label: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().height(80.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) FinoraBlue.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DeadlineOptionCard(
    label: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) FinoraBlue.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PlanCard(
    plan: ReimbursementPlan,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) FinoraBlue.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Badge(
                        containerColor = FinoraPurple.copy(alpha = 0.12f),
                        contentColor = FinoraPurple
                    ) {
                        Text(plan.tag, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    if (!plan.isAffordable) {
                        Badge(
                            containerColor = FinoraRed.copy(alpha = 0.12f),
                            contentColor = FinoraRed
                        ) {
                            Text("Budget tendu", modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    } else {
                        Badge(
                            containerColor = FinoraGreen.copy(alpha = 0.12f),
                            contentColor = FinoraGreen
                        ) {
                            Text("Abordable", modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "${plan.amountPerPeriod.formatFcfa()}/${plan.cadence.display.lowercase()}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    "Soldé en ~${"%.0f".format(plan.estimatedMonths)} mois · Impact: ${plan.monthlyImpact.formatFcfa()}/mois",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = FinoraBlue)
            )
        }
    }
}
