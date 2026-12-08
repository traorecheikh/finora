package com.finora.app.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private const val STEPS = 3

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onCompleted: () -> Unit = {},
    onNavigateToMigration: () -> Unit = {}
) {
    val draft by viewModel.draft.collectAsState()
    val commitState by viewModel.commitState.collectAsState()
    var showAddRuleSheet by rememberSaveable { mutableStateOf(false) }
    val step = draft.step.coerceIn(1, STEPS)
    val saving = commitState is OnboardingCommitState.Saving

    LaunchedEffect(commitState) { if (commitState is OnboardingCommitState.Done) onCompleted() }
    BackHandler(enabled = step > 1 && !saving) { viewModel.setStep(step - 1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
            if (step > 1) {
                IconButton(onClick = { viewModel.setStep(step - 1) }, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
                }
            }
            LinearProgressIndicator(
                progress = { step / STEPS.toFloat() },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Text("$step/$STEPS", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(24.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (step) {
                1 -> WelcomeStep(draft.userName, viewModel::setUserName)
                2 -> BalanceStep(draft, viewModel)
                else -> RulesStep(draft, onRemove = viewModel::removeRuleAt, onAdd = { showAddRuleSheet = true })
            }
        }

        (commitState as? OnboardingCommitState.Failed)?.let {
            Text(it.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
        }
        when (step) {
            1 -> {
                FinoraButton(onClick = { viewModel.setStep(2) }, text = "Commencer")
                TextButton(onClick = onNavigateToMigration, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Importer une sauvegarde")
                }
            }
            2 -> {
                var showError by rememberSaveable { mutableStateOf(false) }
                if (showError && draft.balanceText.toMoneyAmountOrNull() == null) {
                    Text("Saisissez votre solde", color = MaterialTheme.colorScheme.error)
                }
                FinoraButton(
                    onClick = {
                        if (draft.balanceText.toMoneyAmountOrNull() == null) showError = true else viewModel.setStep(3)
                    },
                    text = "Continuer"
                )
            }
            else -> FinoraButton(
                onClick = { if (!saving) viewModel.completeOnboarding() },
                text = if (saving) "…" else "Terminer",
                enabled = !saving
            )
        }
    }

    if (showAddRuleSheet) {
        AddOnboardingRuleSheet(
            onDismiss = { showAddRuleSheet = false },
            onConfirm = { label, type, amount, cadence, nextDateMillis ->
                viewModel.addRule(
                    RecurringRule(label = label, type = type, amountPositive = amount, cadence = cadence, nextDate = nextDateMillis, isActive = true)
                )
                showAddRuleSheet = false
            }
        )
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun WelcomeStep(name: String, onNameChange: (String) -> Unit) {
    StepTitle("Bienvenue")
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text("Prénom (facultatif)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun BalanceStep(draft: OnboardingDraft, viewModel: OnboardingViewModel) {
    StepTitle("Votre solde")
    FinoraAmountField(
        value = draft.balanceText,
        onValueChange = viewModel::setBalanceText,
        label = "Solde actuel",
        error = null,
        allowNegative = true,
    )
    FinoraAmountField(
        value = draft.lastSalaryBalanceText,
        onValueChange = viewModel::setLastSalaryBalanceText,
        label = "Après la dernière paie (facultatif)",
        error = null,
    )
    Text("Jour de paie", style = MaterialTheme.typography.titleMedium)
    Text(
        if (draft.payday >= 31) "Fin du mois" else "Le ${draft.payday}",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )
    Slider(
        value = draft.payday.toFloat(),
        onValueChange = { viewModel.setPayday(it.toInt()) },
        valueRange = 1f..31f,
        steps = 29,
    )
}

@Composable
private fun RulesStep(draft: OnboardingDraft, onRemove: (Int) -> Unit, onAdd: () -> Unit) {
    StepTitle("Charges fixes")
    val total = draft.rules.sumOf { if (it.type == TransactionType.EXPENSE.name) -it.amountPositive else it.amountPositive }
    if (draft.rules.isNotEmpty()) {
        Text(
            "Par mois : ${if (total > 0) "+" else ""}${total.formatFcfa()}",
            style = MaterialTheme.typography.titleMedium,
            color = if (total >= 0) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
        )
    }
    draft.rules.forEachIndexed { index, rule ->
        val income = rule.type == TransactionType.INCOME.name
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(Modifier.padding(start = 16.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(rule.label, modifier = Modifier.weight(1f))
                Text(
                    (if (income) "+ " else "- ") + rule.amountPositive.formatFcfa(),
                    fontWeight = FontWeight.Bold,
                    color = if (income) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
                )
                IconButton(onClick = { onRemove(index) }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Supprimer ${rule.label}")
                }
            }
        }
    }
    OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Ajouter")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOnboardingRuleSheet(
    onDismiss: () -> Unit,
    onConfirm: (String, TransactionType, Long, Cadence, Long) -> Unit
) {
    var label by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf("") }
    var cadence by rememberSaveable { mutableStateOf(Cadence.MONTHLY) }
    var nextDateMillis by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var cadenceExpanded by remember { mutableStateOf(false) }
    val amountValue = amount.toLongOrNull()?.takeIf { it > 0 }

    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Charge fixe", isDirty = label.isNotBlank() || amount.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.imePadding()) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TransactionType.EXPENSE to "Dépense", TransactionType.INCOME to "Revenu").forEachIndexed { i, (t, text) ->
                    SegmentedButton(selected = type == t, onClick = { type = t }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(text) }
                }
            }
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Nom") },
                placeholder = { Text("Loyer") },
                isError = submitted && label.isBlank(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            FinoraAmountField(
                value = amount,
                onValueChange = { amount = it },
                label = "Montant",
                error = if (submitted && amountValue == null) "Saisissez un montant" else null,
            )
            OutlinedCard(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Prochaine date", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(nextDateMillis.formatDateFr())
                }
            }
            ExposedDropdownMenuBox(expanded = cadenceExpanded, onExpandedChange = { cadenceExpanded = it }) {
                OutlinedTextField(
                    value = cadence.display,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Fréquence") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cadenceExpanded) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(expanded = cadenceExpanded, onDismissRequest = { cadenceExpanded = false }) {
                    Cadence.entries.forEach { c ->
                        DropdownMenuItem(text = { Text(c.display) }, onClick = { cadence = c; cadenceExpanded = false })
                    }
                }
            }
            FinoraButton(
                onClick = {
                    submitted = true
                    val a = amountValue ?: return@FinoraButton
                    if (label.isNotBlank()) onConfirm(label.trim(), type, a, cadence, nextDateMillis)
                },
                text = "Ajouter"
            )
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = nextDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { nextDateMillis = it }
                    showDatePicker = false
                }) { Text("Choisir") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annuler") } }
        ) { DatePicker(state = dateState) }
    }
}
