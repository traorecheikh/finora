package com.finora.app.features.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.TransactionType
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive
import kotlinx.coroutines.flow.collectLatest

/**
 * [onDeleteRequested]: when set, the previous screen deletes and offers "Annuler".
 * [onDoneWithMessage]: leaves the screen and shows the message on the previous one.
 */
@Composable
fun TransactionDetailScreen(
    transactionId: Long,
    viewModel: TransactionDetailViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToEdit: (Long) -> Unit,
    onDeleteRequested: ((Long) -> Unit)? = null,
    onDoneWithMessage: (String) -> Unit = { onNavigateBack() },
) {
    val state by viewModel.uiState.collectAsState()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(transactionId) { viewModel.loadTransaction(transactionId) }
    LaunchedEffect(Unit) { viewModel.events.collectLatest { snackbarHostState.showSnackbar(it) } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            FinoraTopBar(title = "", onBack = onNavigateBack) {
                if (state.transaction != null) {
                    IconButton(onClick = { onNavigateToEdit(transactionId) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Plus d'actions")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Dupliquer") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                onClick = {
                                    menuOpen = false
                                    viewModel.duplicateTransaction()
                                    onDoneWithMessage("Dupliquée")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Créer un modèle") },
                                leadingIcon = { Icon(Icons.Rounded.Save, null) },
                                onClick = { menuOpen = false; viewModel.saveAsTemplate() }
                            )
                            DropdownMenuItem(
                                text = { Text("Rendre mensuelle") },
                                leadingIcon = { Icon(Icons.Rounded.Repeat, null) },
                                onClick = { menuOpen = false; viewModel.convertToRecurring() }
                            )
                            DropdownMenuItem(
                                text = { Text("Supprimer", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuOpen = false
                                    if (onDeleteRequested != null) onDeleteRequested(transactionId) else confirmDelete = true
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        val tx = state.transaction
        when {
            state.isLoading -> FinoraLoading(Modifier.padding(padding))
            tx == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Introuvable", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    CategoryIcon(state.category?.icon, null, modifier = Modifier.size(40.dp))
                }
                Text(
                    tx.merchant?.takeIf { it.isNotBlank() } ?: state.category?.name ?: "Opération",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                val income = tx.type == TransactionType.INCOME
                Text(
                    (if (income) "+ " else "- ") + tx.amountPositive.formatFcfa(),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = if (income) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
                )
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        state.category?.let { DetailItem("Catégorie", it.name) }
                        DetailItem("Date", tx.occurredAt.formatDateTimeFr())
                        tx.metadata?.get("fee_amount")?.toLongOrNull()?.let { DetailItem("Frais", it.formatFcfa()) }
                        tx.note?.takeIf { it.isNotBlank() }?.let { DetailItem("Note", it) }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        FinoraConfirmDialog(
            title = "Supprimer ?",
            confirmLabel = "Supprimer",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.deleteTransaction()
                onNavigateBack()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun DetailItem(label: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
    }
}
