package com.finora.app.features.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.util.formatFcfa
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
    var balance by remember { mutableStateOf("") }
    val pendingRules = remember { mutableStateListOf<RecurringRule>() }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (step) {
            1 -> {
                Text(
                    text = "Bienvenue sur Finora", 
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Votre intelligence financière personnelle technique et hors-ligne.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(48.dp))
                
                Button(
                    onClick = { step = 2 }, 
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { 
                    Text("Nouvelle Configuration", style = MaterialTheme.typography.titleMedium) 
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Partnership Section
                Surface(
                    color = FinoraBlue.copy(alpha = 0.05f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "DÉJÀ UTILISATEUR KOALA ?",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = FinoraBlue
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Grâce à notre partenariat, migrez vos données en un clic avec votre fichier .koala",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = onNavigateToMigration,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Migrer mes données")
                        }
                    }
                }
            }
            2 -> {
                Text("Solde initial", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Entrez votre solde total actuel (épargne + compte courant).", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(value = balance, onValueChange = { balance = it }, label = { Text("Solde (FCFA)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(32.dp))
                Button(onClick = { step = 3 }, enabled = balance.isNotBlank() && balance.toDoubleOrNull() != null, modifier = Modifier.fillMaxWidth()) { Text("Suivant") }
            }
            3 -> {
                Text("Éléments récurrents", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Ajoutez vos revenus et dépenses fixes (Loyer, Salaire, Abonnements…)", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))

                if (pendingRules.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pendingRules) { rule ->
                            val typeColor = if (rule.type == TransactionType.INCOME) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                            ListItem(
                                headlineContent = { Text(rule.label) },
                                supportingContent = { Text("${rule.cadence.display} · ${rule.amountPositive.formatFcfa()}", style = MaterialTheme.typography.bodySmall, color = typeColor) },
                                trailingContent = { IconButton(onClick = { pendingRules.remove(rule) }) { Icon(Icons.Default.Delete, contentDescription = "Supprimer") } }
                            )
                            HorizontalDivider()
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedButton(onClick = { showAddRuleDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Ajouter une règle")
                }
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        viewModel.completeOnboarding(initialBalance = balance.toDoubleOrNull() ?: 0.0, recurringRules = pendingRules.toList())
                        onCompleted()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = pendingRules.isNotEmpty()
                ) {
                    Text(if (pendingRules.isEmpty()) "Ajoutez au moins 1 règle" else "Terminer (${pendingRules.size} règle${if (pendingRules.size > 1) "s" else ""})")
                }
            }
        }
    }

    if (showAddRuleDialog) {
        AddOnboardingRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onConfirm = { label, type, amount, cadence ->
                val nextDate = LocalDate.now(ZoneId.systemDefault()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                pendingRules.add(RecurringRule(label = label, type = type, amountPositive = amount, cadence = cadence, nextDate = nextDate, isActive = true))
                showAddRuleDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOnboardingRuleDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, TransactionType, Double, Cadence) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amount by remember { mutableStateOf("") }
    var cadenceExpanded by remember { mutableStateOf(false) }
    var cadence by remember { mutableStateOf(Cadence.MONTHLY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter une règle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Libellé") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = type == TransactionType.EXPENSE, onClick = { type = TransactionType.EXPENSE })
                    Text("Dépense", modifier = Modifier.padding(end = 16.dp))
                    RadioButton(selected = type == TransactionType.INCOME, onClick = { type = TransactionType.INCOME })
                    Text("Revenu")
                }
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Montant (FCFA)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                ExposedDropdownMenuBox(expanded = cadenceExpanded, onExpandedChange = { cadenceExpanded = it }) {
                    OutlinedTextField(
                        value = cadence.display, onValueChange = {}, readOnly = true,
                        label = { Text("Fréquence") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cadenceExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = cadenceExpanded, onDismissRequest = { cadenceExpanded = false }) {
                        Cadence.entries.forEach { c ->
                            DropdownMenuItem(text = { Text(c.display) }, onClick = { cadence = c; cadenceExpanded = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { amount.toDoubleOrNull()?.let { if (it > 0 && label.isNotBlank()) onConfirm(label, type, it, cadence) } },
                enabled = label.isNotBlank() && amount.toDoubleOrNull() != null
            ) { Text("Ajouter") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
