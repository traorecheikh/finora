package com.finora.app.features.debts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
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
            CircularProgressIndicator(color = FinoraBlue, strokeWidth = 3.dp, modifier = Modifier.size(48.dp))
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
                title = { 
                    Column {
                        Text(debt.counterparty, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
                        Text(debt.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    FinoraIconButton(
                        onClick = onNavigateBack,
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Retour",
                        modifier = Modifier.padding(start = 8.dp),
                        containerColor = Color.Transparent
                    )
                },
                actions = {
                    FinoraIconButton(
                        onClick = { showOverflow = true },
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = "Options",
                        modifier = Modifier.padding(end = 8.dp),
                        containerColor = Color.Transparent
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        bottomBar = {
            if (!debt.isCompleted) {
                Surface(
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FinoraButton(
                            onClick = { showCompleteConfirm = true },
                            text = "Solder",
                            modifier = Modifier.weight(1f).height(54.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                        FinoraButton(
                            onClick = { showPaymentSheet = true },
                            text = "Versement manuel",
                            modifier = Modifier.weight(1.4f).height(54.dp)
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(32.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(0.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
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
                                size = 160.dp,
                                strokeWidth = 12.dp
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    debt.remainingAmount.formatFcfa(),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                                    color = accentColor
                                )
                                Text(
                                    "RESTANT",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            "${((metrics?.progressFraction ?: 0f) * 100).toInt()}% LIBÉRÉ",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 1.sp),
                            color = accentColor
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatChip("PAYÉ", (metrics?.paidAmount ?: 0L).formatFcfa(), FinoraGreen, Modifier.weight(1f))
                    StatChip("RESTANT", debt.remainingAmount.formatFcfa(), accentColor, Modifier.weight(1f))
                    if (metrics != null && metrics.nextPaymentAmount > 0L) {
                        StatChip("PROCHAIN", metrics.nextPaymentAmount.formatFcfa(), FinoraPurple, Modifier.weight(1f))
                    }
                }
            }

            if (rule != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(0.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                "STRATÉGIE DE LIBÉRATION",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                "${rule.amountPositive.formatFcfa()} ${rule.cadence.display.lowercase()}",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                            )
                            if (metrics != null && metrics.estimatedPayoffDate != null) {
                                Text(
                                    "Liberté totale estimée le ${metrics.estimatedPayoffDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            LinearProgressIndicator(
                                progress = { metrics?.progressFraction ?: 0f },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                color = accentColor,
                                trackColor = accentColor.copy(alpha = 0.1f)
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "HISTORIQUE DES VERSEMENTS",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }

            if (payments.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Aucun versement enregistré",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(payments, key = { it.id }) { tx ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(0.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(32.dp).clip(CircleShape).background(FinoraGreen.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = FinoraGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
                                        .format(DateTimeFormatter.ofPattern("dd MMMM yyyy")),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                            }
                            Text(
                                tx.amountPositive.formatFcfa(),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Black),
                                color = FinoraGreen
                            )
                        }
                    }
                }
            }
        }
    }

    if (showOverflow) {
        FinoraBottomSheet(
            onDismissRequest = { showOverflow = false },
            title = "Options de l'engagement"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.finora.app.core.ui.FinoraMenuOption(
                    text = "Marquer comme soldée",
                    icon = Icons.Rounded.CheckCircle,
                    color = FinoraGreen,
                    onClick = { showOverflow = false; showCompleteConfirm = true }
                )
                com.finora.app.core.ui.FinoraMenuOption(
                    text = "Supprimer l'engagement",
                    icon = Icons.Rounded.Delete,
                    color = FinoraRed,
                    onClick = { showOverflow = false; showDeleteConfirm = true }
                )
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
        FinoraBottomSheet(
            onDismissRequest = { showCompleteConfirm = false },
            title = "Solder l'engagement"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(64.dp).clip(CircleShape).background(FinoraGreen.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = FinoraGreen, modifier = Modifier.size(32.dp))
                }
                Text(
                    "Confirmer la libération ?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                )
                Text(
                    "L'engagement \"${debt.label}\" sera marqué comme entièrement soldé. Cette action enregistrera un versement de ${debt.remainingAmount.formatFcfa()}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FinoraButton(
                        onClick = { showCompleteConfirm = false },
                        text = "Annuler",
                        modifier = Modifier.weight(1f).height(54.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                    FinoraButton(
                        onClick = {
                            viewModel.recordManualPayment(debt, debt.remainingAmount)
                            showCompleteConfirm = false
                            onNavigateBack()
                        },
                        text = "Confirmer",
                        modifier = Modifier.weight(1.4f).height(54.dp)
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        FinoraBottomSheet(
            onDismissRequest = { showDeleteConfirm = false },
            title = "Supprimer l'engagement"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(64.dp).clip(CircleShape).background(FinoraRed.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Delete, null, tint = FinoraRed, modifier = Modifier.size(32.dp))
                }
                Text(
                    "Suppression définitive ?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                )
                Text(
                    "Vous êtes sur le point de supprimer \"${debt.label}\" ainsi que tout son historique et son plan de remboursement. Cette action est irréversible.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FinoraButton(
                        onClick = { showDeleteConfirm = false },
                        text = "Garder",
                        modifier = Modifier.weight(1f).height(54.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                    FinoraButton(
                        onClick = {
                            viewModel.deleteDebtWithRule(debt)
                            showDeleteConfirm = false
                            onNavigateBack()
                        },
                        text = "Supprimer",
                        modifier = Modifier.weight(1.4f).height(54.dp),
                        containerColor = FinoraRed,
                        contentColor = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(0.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.15f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Black), color = color.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Black), color = color)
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
                FinoraButton(
                    onClick = onDismiss, 
                    text = "Annuler",
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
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

