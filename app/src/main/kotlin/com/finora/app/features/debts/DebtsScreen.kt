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
import androidx.compose.material.icons.rounded.Warning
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
import com.finora.app.core.ui.FinoraIconButton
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
    val monthlySurplus by viewModel.monthlySurplus.collectAsState()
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
                title = { Text("Mes Engagements", fontWeight = FontWeight.Black) },
                navigationIcon = {
                    FinoraIconButton(
                        onClick = onNavigateBack,
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Retour",
                        modifier = Modifier.padding(start = 8.dp),
                        containerColor = Color.Transparent
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = FinoraBlue,
                contentColor = Color.White,
                shape = RoundedCornerShape(20.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Nouvel engagement", modifier = Modifier.size(28.dp))
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SummaryChip(
                        label = "À REMBOURSER",
                        amount = totalIOwe,
                        color = FinoraRed,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryChip(
                        label = "À RÉCUPÉRER",
                        amount = totalOwedToMe,
                        color = FinoraGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (debts.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillParentMaxWidth().padding(vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(80.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.AttachMoney,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Text(
                            "Aucun engagement actif",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                        )
                        Text(
                            "Gardez une vision claire de ce que vous devez et de ce qu'on vous doit.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FinoraButton(
                            onClick = { showAddSheet = true },
                            text = "Lancer un engagement",
                            modifier = Modifier.width(260.dp)
                        )
                    }
                }
            } else {
                if (iOweDebts.isNotEmpty()) {
                    item {
                        Text(
                            "MES DETTES",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp, fontWeight = FontWeight.Black),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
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
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "MES CRÉANCES",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp, fontWeight = FontWeight.Black),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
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
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "HISTORIQUE (SOLDÉES)",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp, fontWeight = FontWeight.Black),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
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
            onGetPlans = { amount, deadline, startDate ->
                viewModel.getSuggestedPlans(amount, deadline, (monthlySurplus / 30).coerceAtLeast(1L), startDate)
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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.15f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black), color = color.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                amount.formatFcfa(),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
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
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        debt.counterparty.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                    Text(
                        debt.label,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                    )
                }

                if (metrics != null) {
                    FinoraDualRing(
                        progress = metrics.progressFraction,
                        timeProgress = debt.deadlineDate?.let {
                            val deadline = Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                            val created = Instant.ofEpochMilli(debt.createdAt).atZone(zoneId).toLocalDate()
                            val total = ChronoUnit.DAYS.between(created, deadline).toDouble().coerceAtLeast(1.0)
                            val elapsed = ChronoUnit.DAYS.between(created, today).toDouble().coerceAtLeast(0.0)
                            (elapsed / total).toFloat().coerceIn(0f, 1f)
                        },
                        progressColor = accentColor,
                        size = 56.dp,
                        strokeWidth = 6.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        "RESTANT",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                    Text(
                        debt.remainingAmount.formatFcfa(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        color = accentColor
                    )
                }

                if (!hasPlan && !debt.isCompleted) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(FinoraOrange.copy(alpha = 0.1f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "PAS DE PLAN",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                            color = FinoraOrange
                        )
                    }
                } else if (hasPlan && !debt.isCompleted) {
                    metrics?.nextPaymentDate?.let { nextDate ->
                        val daysUntil = ChronoUnit.DAYS.between(today, nextDate)
                        val label = when {
                            daysUntil < 0 -> "RETARD"
                            daysUntil == 0L -> "AUJOURD'HUI"
                            daysUntil == 1L -> "DEMAIN"
                            else -> "DANS $daysUntil J"
                        }
                        val color = if (daysUntil < 0) FinoraRed else MaterialTheme.colorScheme.onSurfaceVariant
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.5.sp, fontWeight = FontWeight.Black),
                                color = color.copy(alpha = 0.6f)
                            )
                            Text(
                                metrics.nextPaymentAmount.formatFcfa(),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                color = color
                            )
                        }
                    }
                } else if (debt.isCompleted) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(FinoraGreen.copy(alpha = 0.1f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "TERMINÉ ✨",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                            color = FinoraGreen
                        )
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
    onGetPlans: (Long, Long?, LocalDate?) -> List<ReimbursementPlan>,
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
            1 -> "Le Partenaire (1/5)"
            2 -> "L'Enjeu (2/5)"
            3 -> "L'Échéance (3/5)"
            4 -> "Premier Versement (4/5)"
            else -> "Stratégie de Libération (5/5)"
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                (1..5).forEach { dot ->
                    val isPast = dot < step
                    val isCurrent = dot == step
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(6.dp)
                            .width(if (isCurrent) 24.dp else 12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (isCurrent) FinoraBlue 
                                else if (isPast) FinoraBlue.copy(alpha = 0.3f) 
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (step) {
                    1 -> {
                        Text(
                            "Commençons par le sens de cet engagement.",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                        )
                        DirectionCard(
                            label = "Je dois de l'argent",
                            subtitle = "C'est une dette que je vais rembourser",
                            selected = direction == DebtDirection.I_OWE,
                            onClick = { direction = DebtDirection.I_OWE }
                        )
                        DirectionCard(
                            label = "On me doit de l'argent",
                            subtitle = "C'est une créance que je vais récupérer",
                            selected = direction == DebtDirection.THEY_OWE,
                            onClick = { direction = DebtDirection.THEY_OWE }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FinoraTextField(
                            value = counterparty,
                            onValueChange = { counterparty = it },
                            label = if (direction == DebtDirection.I_OWE) "À qui devez-vous cet argent ?" else "Qui est votre débiteur ?",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    2 -> {
                        Text(
                            "Quel est le montant et l'objet de cet accord ?",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                        )
                        FinoraTextField(
                            value = amountStr,
                            onValueChange = { amountStr = it },
                            label = "Montant total (FCFA)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FinoraTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = "Objet (ex: Prêt amical, Facture, Loyer...)",
                            modifier = Modifier.fillMaxWidth()
                        )
                        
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
                            "Y a-t-il une échéance finale ?",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                        )
                        DeadlineOptionCard(
                            label = "Pas de date fixe",
                            subtitle = "Liberté totale de remboursement",
                            selected = !hasDeadline,
                            onClick = { hasDeadline = false; deadlineMillis = null }
                        )
                        DeadlineOptionCard(
                            label = "Une date limite précise",
                            subtitle = deadlineMillis?.let {
                                Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                                    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                            } ?: "Cliquer pour définir la date",
                            selected = hasDeadline,
                            onClick = { hasDeadline = true; showDeadlinePicker = true }
                        )
                    }

                    4 -> {
                        Text(
                            "À partir de quand commencez-vous à rembourser ?",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                        )
                        Text(
                            "Cette date détermine la fenêtre de remboursement et les formules proposées.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val startLabel = startDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                        } ?: "Aujourd'hui"
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { showStartDatePicker = true },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, if (startDateMillis != null) FinoraBlue.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AttachMoney, null, tint = FinoraBlue)
                                Spacer(Modifier.width(16.dp))
                                Column {
                                    Text(startLabel, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                                    if (startDateMillis == null) {
                                        Text("Cliquer pour choisir une date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    5 -> {
                        val amount = amountStr.toMoneyAmountOrNull() ?: 0L
                        val startDateLocal = startDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                        }
                        LaunchedEffect(step) {
                            plans = onGetPlans(amount, deadlineMillis, startDateLocal)
                        }
                        Text(
                            "Quelle est votre stratégie de libération ?",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                        )
                        if (plans.isNotEmpty() && plans.all { !it.isAffordable }) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = FinoraRed.copy(alpha = 0.08f)),
                                border = BorderStroke(1.dp, FinoraRed.copy(alpha = 0.25f))
                            ) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Warning, null, tint = FinoraRed, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            "Échéance irréaliste",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                                            color = FinoraRed
                                        )
                                        Text(
                                            "Tous les plans dépassent votre capacité mensuelle estimée. Envisagez de reculer l'échéance ou la date de début.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FinoraRed.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                        } else if (plans.isNotEmpty() && plans.any { !it.isAffordable }) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = FinoraOrange.copy(alpha = 0.08f)),
                                border = BorderStroke(1.dp, FinoraOrange.copy(alpha = 0.25f))
                            ) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Warning, null, tint = FinoraOrange, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "Certains plans marqués BUDGET TENDU dépassent votre surplus mensuel estimé.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FinoraOrange.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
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
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(0.dp),
                            border = BorderStroke(
                                1.dp,
                                if (noPlan) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Text(
                                "Remboursement ponctuel (pas de plan récurrent)",
                                modifier = Modifier.padding(20.dp),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (noPlan) FinoraBlue else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val effectivePlan = selectedPlan
                        if (effectivePlan != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = FinoraBlue.copy(alpha = 0.05f)),
                                border = BorderStroke(1.dp, FinoraBlue.copy(alpha = 0.1f))
                            ) {
                                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Add, null, tint = FinoraBlue, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "Plan : ${effectivePlan.amountPerPeriod.formatFcfa()} ${effectivePlan.cadence.display.lowercase()} jusqu'à extinction.",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = FinoraBlue
                                    )
                                }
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
                    FinoraButton(
                        onClick = { step-- },
                        text = "Retour",
                        modifier = Modifier.weight(1f),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    FinoraButton(
                        onClick = onDismiss,
                        text = "Annuler",
                        modifier = Modifier.weight(1f),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }

                val canAdvance = when (step) {
                    1 -> counterparty.isNotBlank()
                    2 -> amountStr.toMoneyAmountOrNull() != null && label.isNotBlank()
                    3 -> !hasDeadline || deadlineMillis != null
                    4 -> true
                    5 -> noPlan || selectedPlan != null || (customAmountStr.toMoneyAmountOrNull() != null)
                    else -> true
                }
                FinoraButton(
                    onClick = {
                        if (step < 5) {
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
                    text = if (step == 5) "Créer la dette" else "Suivant →",
                    enabled = canAdvance,
                    modifier = Modifier.weight(1.4f)
                )
            }
        }
    }

    if (showDeadlinePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = deadlineMillis ?: System.currentTimeMillis())
        FinoraBottomSheet(
            onDismissRequest = { showDeadlinePicker = false },
            title = "Choisir l'échéance"
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DatePicker(
                    state = state,
                    showModeToggle = false,
                    colors = DatePickerDefaults.colors(
                        containerColor = Color.Transparent,
                        selectedDayContainerColor = FinoraBlue,
                        todayContentColor = FinoraBlue,
                        todayDateBorderColor = FinoraBlue
                    )
                )
                Spacer(Modifier.height(16.dp))
                FinoraButton(
                    onClick = {
                        deadlineMillis = state.selectedDateMillis
                        showDeadlinePicker = false
                    },
                    text = "Confirmer la date",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showStartDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = startDateMillis ?: System.currentTimeMillis())
        FinoraBottomSheet(
            onDismissRequest = { showStartDatePicker = false },
            title = "Date du premier versement"
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DatePicker(
                    state = state,
                    showModeToggle = false,
                    colors = DatePickerDefaults.colors(
                        containerColor = Color.Transparent,
                        selectedDayContainerColor = FinoraBlue,
                        todayContentColor = FinoraBlue
                    )
                )
                Spacer(Modifier.height(16.dp))
                FinoraButton(
                    onClick = {
                        startDateMillis = state.selectedDateMillis
                        showStartDatePicker = false
                    },
                    text = "Confirmer",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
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
        modifier = Modifier.fillMaxWidth().height(90.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) FinoraBlue.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Black))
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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) FinoraBlue.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Black))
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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) FinoraBlue.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) FinoraBlue else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(FinoraPurple.copy(alpha = 0.1f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(plan.tag, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = FinoraPurple)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (!plan.isAffordable) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(FinoraRed.copy(alpha = 0.1f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("BUDGET TENDU", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = FinoraRed)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(FinoraGreen.copy(alpha = 0.1f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("ABORDABLE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = FinoraGreen)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "${plan.amountPerPeriod.formatFcfa()} / ${plan.cadence.display.lowercase()}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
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
