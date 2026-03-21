package com.finora.app.features.debts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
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
import com.finora.app.core.ui.FinoraDualRing
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.DebtDirection
import com.finora.app.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtDetailScreen(
    viewModel: DebtDetailViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val debt = uiState.debt
    val metrics = uiState.metrics
    val rule = uiState.recurringRule
    val payments = uiState.payments

    var showOverflow by remember { mutableStateOf(false) }
    var showPaymentSheet by remember { mutableStateOf(false) }
    var showCompleteConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (debt == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val zoneId = ZoneId.systemDefault()
    val today = LocalDate.now()
    val accentColor = if (debt.direction == DebtDirection.I_OWE) FinoraRed else FinoraGreen

    val timeProgress: Float? = debt.deadlineDate?.let { dlMs ->
        val deadline = Instant.ofEpochMilli(dlMs).atZone(zoneId).toLocalDate()
        val created = Instant.ofEpochMilli(debt.createdAt).atZone(zoneId).toLocalDate()
        val total = ChronoUnit.DAYS.between(created, deadline).toDouble().coerceAtLeast(1.0)
        val elapsed = ChronoUnit.DAYS.between(created, today).toDouble().coerceAtLeast(0.0)
        (elapsed / total).toFloat().coerceIn(0f, 1f)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(debt.counterparty, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = { showOverflow = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                    }
                    DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                        DropdownMenuItem(
                            text = { Text("Marquer comme soldée") },
                            leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = FinoraGreen) },
                            onClick = { showOverflow = false; showCompleteConfirm = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Supprimer", color = FinoraRed) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = FinoraRed) },
                            onClick = { showOverflow = false; showDeleteConfirm = true }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        bottomBar = {
            if (!debt.isCompleted) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { showCompleteConfirm = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("Solder") }
                    FinoraButton(
                        onClick = { showPaymentSheet = true },
                        text = "Versement manuel",
                        modifier = Modifier.weight(1.4f)
                    )
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(0.dp),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.12f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            FinoraDualRing(
                                progress = metrics?.progressFraction ?: 0f,
                                timeProgress = timeProgress,
                                progressColor = accentColor,
                                size = 120.dp,
                                strokeWidth = 10.dp
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    debt.remainingAmount.formatFcfa(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = accentColor
                                )
                                Text(
                                    "restant",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "${"%.0f".format((metrics?.progressFraction ?: 0f) * 100)}% remboursé",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip("Payé", (metrics?.paidAmount ?: 0L).formatFcfa(), FinoraGreen, Modifier.weight(1f))
                    StatChip("Restant", debt.remainingAmount.formatFcfa(), accentColor, Modifier.weight(1f))
                    if (metrics != null && metrics.nextPaymentAmount > 0L) {
                        StatChip("Prochain", metrics.nextPaymentAmount.formatFcfa(), FinoraPurple, Modifier.weight(1f))
                    }
                }
            }

            if (rule != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(0.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "PLAN DE REMBOURSEMENT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "${rule.amountPositive.formatFcfa()} ${rule.cadence.display.lowercase()}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            if (metrics != null && metrics.estimatedPayoffDate != null) {
                                Text(
                                    "Solde estimé le ${metrics.estimatedPayoffDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { metrics?.progressFraction ?: 0f },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = accentColor,
                                trackColor = accentColor.copy(alpha = 0.12f)
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "HISTORIQUE DES VERSEMENTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (payments.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Aucun versement enregistré",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(payments, key = { it.id }) { tx ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(0.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = FinoraGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
                                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Text(
                                tx.amountPositive.formatFcfa(),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = FinoraGreen
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPaymentSheet) {
        ManualPaymentSheet(
            onDismiss = { showPaymentSheet = false },
            onConfirm = { amount ->
                viewModel.recordManualPayment(debt, amount)
                showPaymentSheet = false
            }
        )
    }

    if (showCompleteConfirm) {
        AlertDialog(
            onDismissRequest = { showCompleteConfirm = false },
            title = { Text("Marquer comme soldée ?") },
            text = { Text("La dette \"${debt.label}\" sera marquée comme intégralement remboursée.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.recordManualPayment(debt, debt.remainingAmount)
                    showCompleteConfirm = false
                    onNavigateBack()
                }) { Text("Confirmer") }
            },
            dismissButton = {
                TextButton(onClick = { showCompleteConfirm = false }) { Text("Annuler") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Supprimer cette dette ?") },
            text = { Text("\"${debt.label}\" sera définitivement supprimée avec son plan de remboursement.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDebtWithRule(debt)
                        showDeleteConfirm = false
                        onNavigateBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.06f)),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.12f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = color)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualPaymentSheet(
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var amountStr by remember { mutableStateOf("") }
    val amount = amountStr.toMoneyAmountOrNull()

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Versement manuel"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FinoraTextField(
                value = amountStr,
                onValueChange = { amountStr = it },
                label = "Montant versé (FCFA)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Annuler")
                }
                FinoraButton(
                    onClick = { amount?.let { onConfirm(it) } },
                    text = "Enregistrer",
                    enabled = amount != null && amount > 0L,
                    modifier = Modifier.weight(1.4f)
                )
            }
        }
    }
}

