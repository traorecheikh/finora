package com.finora.app.features.onboarding

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.ui.theme.FinoraBlue
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onCompleted: () -> Unit = {},
    onNavigateToMigration: () -> Unit = {}
) {
    var step by remember { mutableIntStateOf(1) }
    var userName by remember { mutableStateOf("") }
    var balance by remember { mutableStateOf("") }
    var lastSalaryBalance by remember { mutableStateOf("") }
    var payday by remember { mutableIntStateOf(1) }
    val pendingRules = remember { mutableStateListOf<RecurringRule>() }
    var showAddRuleSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (targetState > initialState) {
                    slideInHorizontally { width -> width } + fadeIn() togetherWith
                            slideOutHorizontally { width -> -width } + fadeOut()
                } else {
                    slideInHorizontally { width -> -width } + fadeIn() togetherWith
                            slideOutHorizontally { width -> width } + fadeOut()
                }
            },
            label = "OnboardingSteps"
        ) { currentStep ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                when (currentStep) {
                    1 -> {
                        Text(
                            text = "Bienvenue sur Finora 👋", 
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Votre compagnon financier intelligent.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(modifier = Modifier.height(48.dp))
                        
                        FinoraButton(
                            onClick = { step = 2 }, 
                            text = "C'est parti ! 🚀"
                        )
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        Surface(
                            color = FinoraBlue.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "DÉJÀ UTILISATEUR KOALA ?",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = FinoraBlue
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Retrouvez toutes vos données en un instant.",
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                OutlinedButton(
                                    onClick = onNavigateToMigration,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FinoraBlue)
                                ) {
                                    Text("Importer ma sauvegarde")
                                }
                            }
                        }
                    }
                    2 -> {
                        Text("Comment t'appelles-tu ?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Pour personnaliser ton expérience.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        
                        Spacer(modifier = Modifier.height(48.dp))
                        
                        FinoraTextField(
                            value = userName,
                            onValueChange = { userName = it },
                            placeholder = "Ton prénom",
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center)
                        )
                        
                        Spacer(modifier = Modifier.height(48.dp))
                        
                        FinoraButton(
                            onClick = { step = 3 },
                            text = "Continuer",
                            enabled = userName.isNotBlank()
                        )
                    }
                    3 -> {
                        Text("On part de combien ? 💰", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Solde total actuel (Comptes + Espèces)", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        Box(contentAlignment = Alignment.Center) {
                            if (balance.isEmpty()) {
                                Text(
                                    "0",
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontSize = 56.sp, 
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                )
                            }
                            BasicTextField(
                                value = balance,
                                onValueChange = { if (it.all { char -> char.isDigit() }) balance = it },
                                textStyle = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 56.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                cursorBrush = SolidColor(FinoraBlue),
                                modifier = Modifier.width(IntrinsicSize.Min)
                            )
                        }
                        Text("FCFA ACTUELS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        // New Section: Last Salary Context
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("HISTORIQUE DU MOIS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Text("Combien avais-tu après ton dernier salaire ?", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(12.dp))
                                FinoraTextField(
                                    value = lastSalaryBalance,
                                    onValueChange = { if (it.all { char -> char.isDigit() }) lastSalaryBalance = it },
                                    placeholder = "Ex: 500000",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(32.dp))
                        
                        FinoraButton(
                            onClick = { step = 4 },
                            text = "Continuer",
                            enabled = balance.isNotBlank() && balance.toMoneyAmountOrNull() != null
                        )
                    }
                    4 -> {
                        Text("Vos charges fixes 📉", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Loyer, abonnements, salaire...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        
                        Spacer(modifier = Modifier.height(24.dp))

                        val total = pendingRules.sumOf { if (it.type == TransactionType.EXPENSE) -it.amountPositive else it.amountPositive }
                        if (pendingRules.isNotEmpty()) {
                            Surface(
                                color = if (total >= 0) FinoraBlue.copy(alpha = 0.1f) else Color(0xFFFFEBEE),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        "Bilan mensuel : ",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        "${if (total > 0) "+" else ""}${total.formatFcfa()}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (total >= 0) FinoraBlue else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        if (pendingRules.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(pendingRules) { rule ->
                                    val typeColor = if (rule.type == TransactionType.INCOME) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(rule.label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                                                Text("${rule.cadence.display}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    rule.amountPositive.formatFcfa(),
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = typeColor
                                                )
                                                IconButton(onClick = { pendingRules.remove(rule) }) {
                                                    Icon(Icons.Default.Delete, "Supprimer", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                                    .clickable { showAddRuleSheet = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Ajouter une première règle", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        if (pendingRules.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showAddRuleSheet = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Ajouter une autre règle")
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                        
                        FinoraButton(
                            onClick = { 
                                // Auto-detect payday from main income if available
                                val incomeRules = pendingRules.filter { it.type == TransactionType.INCOME }
                                if (incomeRules.isNotEmpty()) {
                                    val mainIncome = incomeRules.maxBy { it.amountPositive }
                                    val day = java.time.Instant.ofEpochMilli(mainIncome.nextDate)
                                        .atZone(java.time.ZoneId.systemDefault())
                                        .toLocalDate().dayOfMonth
                                    payday = day.coerceIn(1, 28)
                                }
                                step = 5 
                            },
                            text = if (pendingRules.isEmpty()) "Passer cette étape" else "Continuer",
                            containerColor = if (pendingRules.isEmpty()) MaterialTheme.colorScheme.secondary else FinoraBlue
                        )
                    }
                    5 -> {
                        val incomeRules = pendingRules.filter { it.type == TransactionType.INCOME }
                        Text(
                            text = if (incomeRules.size > 1) "Cycle mensuel 🗓️" else "Jour de paie 🗓️", 
                            style = MaterialTheme.typography.headlineMedium, 
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                incomeRules.size > 1 -> "Tu as plusieurs sources de revenus. Quel jour souhaites-tu marquer le début de ton mois financier ?"
                                incomeRules.size == 1 -> "Nous avons pré-rempli ton jour de paie au ${payday}. Est-ce correct ?"
                                else -> "Quel jour reçois-tu ton salaire en général ?"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        
                        Spacer(modifier = Modifier.height(48.dp))
                        
                        Text(
                            text = "$payday",
                            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold, color = FinoraBlue)
                        )
                        Text("Chaque mois", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        Slider(
                            value = payday.toFloat(),
                            onValueChange = { payday = it.toInt() },
                            valueRange = 1f..28f,
                            steps = 27,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                            colors = SliderDefaults.colors(thumbColor = FinoraBlue, activeTrackColor = FinoraBlue)
                        )
                        
                        Spacer(modifier = Modifier.height(48.dp))
                        
                        FinoraButton(
                            onClick = {
                                viewModel.completeOnboarding(
                                    initialBalance = balance.toMoneyAmountOrNull() ?: 0L,
                                    lastSalaryBalance = lastSalaryBalance.toMoneyAmountOrNull() ?: 0L,
                                    recurringRules = pendingRules.toList(),
                                    name = userName,
                                    payday = payday
                                )
                                onCompleted()
                            },
                            text = "Terminer l'installation 🎉"
                        )
                    }
                }
            }
        }
    }

    if (showAddRuleSheet) {
        AddOnboardingRuleSheet(
            onDismiss = { showAddRuleSheet = false },
            onConfirm = { label, type, amount, cadence, nextDateMillis ->
                pendingRules.add(RecurringRule(label = label, type = type, amountPositive = amount, cadence = cadence, nextDate = nextDateMillis, isActive = true))
                showAddRuleSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOnboardingRuleSheet(
    onDismiss: () -> Unit,
    onConfirm: (String, TransactionType, Long, Cadence, Long) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amount by remember { mutableStateOf("") }
    var cadenceExpanded by remember { mutableStateOf(false) }
    var cadence by remember { mutableStateOf(Cadence.MONTHLY) }
    
    // Date Selection
    var nextDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = nextDateMillis)

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { nextDateMillis = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Annuler") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Ajouter une règle"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FinoraTextField(
                value = label,
                onValueChange = { label = it },
                label = "Libellé",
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
                    Text("Dépense", fontWeight = if (expenseSelected) FontWeight.Bold else FontWeight.Normal)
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
                    Text("Revenu", fontWeight = if (!expenseSelected) FontWeight.Bold else FontWeight.Normal)
                }
            }
            
            FinoraTextField(
                value = amount,
                onValueChange = { amount = it },
                label = "Montant (FCFA)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            // Date Picker Field
            val formattedDate = remember(nextDateMillis) {
                val date = java.time.Instant.ofEpochMilli(nextDateMillis)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                java.time.format.DateTimeFormatter.ofPattern("dd MMMM yyyy", java.util.Locale.FRENCH).format(date)
            }
            
            FinoraTextField(
                value = formattedDate,
                onValueChange = {},
                readOnly = true,
                label = "Prochaine échéance",
                trailingIcon = { 
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.DateRange, contentDescription = "Choisir une date")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDatePicker = true }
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
            
            Spacer(modifier = Modifier.height(16.dp))

            FinoraButton(
                onClick = { 
                    amount.toMoneyAmountOrNull()?.let { 
                        if (it > 0L && label.isNotBlank()) {
                            onConfirm(label, type, it, cadence, nextDateMillis) 
                        }
                    } 
                },
                text = "Ajouter",
                enabled = label.isNotBlank() && amount.toMoneyAmountOrNull() != null
            )
        }
    }
}
