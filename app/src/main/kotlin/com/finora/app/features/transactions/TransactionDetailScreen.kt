package com.finora.app.features.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.SummaryList
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.TransactionType
import com.finora.app.ui.theme.FinoraSpacing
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
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(transactionId) { viewModel.loadTransaction(transactionId) }
    LaunchedEffect(Unit) { viewModel.events.collectLatest { snackbarHostState.showSnackbar(it) } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
        topBar = { FinoraTopBar(title = "Opération", onBack = onNavigateBack) },
    ) { padding ->
        val tx = state.transaction
        when {
            state.isLoading -> FinoraLoading(Modifier.padding(padding))
            tx == null -> FinoraEmptyState(icon = Icons.Rounded.SearchOff, title = "Introuvable", modifier = Modifier.padding(padding))
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(FinoraSpacing.m),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
            ) {
                CategoryIcon(state.category?.icon, null, Modifier.size(40.dp))
                Text(
                    tx.merchant?.takeIf { it.isNotBlank() } ?: state.category?.name ?: "Opération",
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.semantics { heading() },
                )
                MoneyText(
                    tx.amountPositive,
                    tone = if (tx.type == TransactionType.INCOME) FinoraTone.Positive else FinoraTone.Negative,
                    style = MaterialTheme.typography.displayMedium,
                )
                SummaryList(
                    listOfNotNull(
                        state.category?.let { SummaryRow("Catégorie", it.name) },
                        SummaryRow("Date", tx.occurredAt.formatDateTimeFr()),
                        tx.metadata?.get("fee_amount")?.toLongOrNull()?.let { SummaryRow("Frais", it.formatFcfaFr()) },
                        tx.note?.takeIf { it.isNotBlank() }?.let { SummaryRow("Note", it) },
                    )
                )
                FinoraButton(onClick = { onNavigateToEdit(transactionId) }, text = "Modifier")
                FinoraButton(
                    onClick = { viewModel.duplicateTransaction(); onDoneWithMessage("Opération dupliquée") },
                    text = "Dupliquer",
                    variant = FinoraButtonVariant.Secondary,
                )
                FinoraButton(
                    onClick = { viewModel.convertToRecurring() },
                    text = "Répéter chaque mois",
                    variant = FinoraButtonVariant.Secondary,
                )
                FinoraButton(
                    onClick = { if (onDeleteRequested != null) onDeleteRequested(transactionId) else confirmDelete = true },
                    text = "Supprimer",
                    variant = FinoraButtonVariant.Warning,
                )
            }
        }
    }

    if (confirmDelete) {
        FinoraConfirmDialog(
            title = "Supprimer l'opération ?",
            confirmLabel = "Supprimer",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.deleteTransaction()
                onNavigateBack()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
