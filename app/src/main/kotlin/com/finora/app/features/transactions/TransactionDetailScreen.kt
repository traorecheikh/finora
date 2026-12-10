@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.finora.app.features.transactions

import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.ui.formatRelativeDateTimeFr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraGroup
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.IconBubble
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.core.ui.frTypo
import com.finora.app.domain.model.TransactionType
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.negative
import kotlinx.coroutines.flow.collectLatest

/**
 * One operation: editorial header (type and category eyebrow, name as the title, the amount
 * large), the facts in one grouped surface, then a single primary action ("Modifier"), quieter
 * secondary actions as rows, and the destructive action last, as red text.
 *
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
    onOpenRecurring: () -> Unit = {},
    onOpenDebt: (Long) -> Unit = {},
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
            tx == null -> FinoraEmptyState(
                icon = Icons.Rounded.SearchOff,
                title = "Cette opération n'existe plus",
                actionLabel = "Retour",
                onAction = onNavigateBack,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val income = tx.type == TransactionType.INCOME
                val categoryName = state.category?.name
                // The same title as in the lists (one function), legacy "Auto: " prefix included.
                val title = transactionTitle(tx, state.category)
                val fee = tx.metadata?.get("fee_amount")?.toLongOrNull()?.takeIf { it > 0 }
                // Notes the app wrote itself say nothing the header doesn't ("Remboursement · Moussa"
                // under "Remboursement" / "Moussa", "Paiement récurrent" next to its link): hidden.
                val autoNotes = setOf("Remboursement · $title", "Paiement récurrent", "Auto: $title", title)
                val note = tx.note?.trim()?.takeIf { it.isNotBlank() && it !in autoNotes }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = FinoraSpacing.xl),
                ) {
                    // Long-press the header to copy the amount (digits only), e.g. to paste it in Wave.
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    val haptics = rememberFinoraHaptics()
                    val scope = rememberCoroutineScope()
                    // With amounts hidden, the amount is not copied: privacy holds everywhere.
                    val hidden = com.finora.app.core.ui.LocalAmountsHidden.current
                    Box(
                        if (hidden) Modifier else Modifier.combinedClickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClickLabel = null,
                            onLongClickLabel = "Copier le montant",
                            onClick = {},
                            onLongClick = {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(tx.amountPositive.toString()))
                                haptics.tick()
                                scope.launch { snackbarHostState.showSnackbar("Montant copié") }
                            },
                        )
                    ) {
                        DetailHeader(
                            // The category has its own row below: said once, not twice.
                            // A debt payment says what it is, in the direction the money went.
                            eyebrow = when {
                                tx.metadata?.containsKey(com.finora.app.domain.repository.TransactionRepository.METADATA_DEBT_ID) == true ->
                                    if (income) "Remboursement reçu" else "Remboursement"
                                income -> "Revenu"
                                else -> "Dépense"
                            },
                            categoryId = state.category?.id,
                            categoryIcon = state.category?.icon,
                            title = title,
                            amount = tx.amountPositive,
                            income = income,
                        )
                    }

                    FinoraGroup(Modifier.padding(top = FinoraSpacing.l)) {
                        val facts = buildList<@Composable () -> Unit> {
                            // Always shown: "Sans catégorie" is an answer, an absent row is a question.
                            add { Fact("Catégorie") { FactValue(categoryName ?: "Sans catégorie") } }
                            add { Fact("Date") { FactValue(tx.occurredAt.formatRelativeDateTimeFr().replaceFirstChar { it.uppercase() }) } }
                            if (fee != null) add { Fact("Frais") { MoneyText(fee, style = MaterialTheme.typography.bodyLarge) } }
                            if (note != null) add { Fact("Note") { FactValue(note) } }
                        }
                        facts.forEachIndexed { i, fact ->
                            fact()
                            if (i < facts.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = FinoraSpacing.card),
                                )
                            }
                        }
                    }

                    // One primary action; the others are quieter rows below it.
                    FinoraButton(
                        onClick = { onNavigateToEdit(transactionId) },
                        text = "Modifier",
                        modifier = Modifier.padding(horizontal = FinoraSpacing.gutter).padding(top = FinoraSpacing.l),
                    )
                    Spacer(Modifier.height(FinoraSpacing.s))
                    SecondaryAction("Dupliquer", Icons.Rounded.ContentCopy, accent = 1, showDivider = true) {
                        // Leave only once the copy exists; a failure stays here with its message.
                        viewModel.duplicateTransaction(onDone = onDoneWithMessage)
                    }
                    // Sand, the colour of Paiements récurrents everywhere. An entry that already comes
                    // from a recurring payment links to it instead of offering to create a second one.
                    // A repayment links to its debt, where the payment is counted.
                    val debtId = tx.metadata?.get(com.finora.app.domain.repository.TransactionRepository.METADATA_DEBT_ID)?.toLongOrNull()
                    // No "Répéter chaque mois" there: a plain rule would pay without counting toward
                    // the debt; its repayment plan is set on the debt itself.
                    if (debtId != null) {
                        SecondaryAction("Voir la dette", Icons.Rounded.Handshake, accent = 1, showDivider = false) { onOpenDebt(debtId) }
                    } else if (tx.recurringRuleId != null) {
                        SecondaryAction("Voir le paiement récurrent", Icons.Rounded.Repeat, accent = 2, showDivider = false, onClick = onOpenRecurring)
                    } else {
                        SecondaryAction("Répéter chaque mois", Icons.Rounded.Repeat, accent = 2, showDivider = false) {
                            viewModel.convertToRecurring()
                        }
                    }
                    FinoraTextButton(
                        text = "Supprimer l'opération",
                        onClick = { if (onDeleteRequested != null) onDeleteRequested(transactionId) else confirmDelete = true },
                        color = MaterialTheme.colorScheme.negative,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = FinoraSpacing.m),
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        FinoraConfirmDialog(
            title = "Supprimer l'opération ?".frTypo(),
            body = "Elle disparaîtra de votre historique et de vos totaux.",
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

/** Eyebrow (type, category), the name as the screen's heading, then the signed amount, large. */
@Composable
private fun DetailHeader(eyebrow: String, title: String, amount: Long, income: Boolean, categoryId: Long? = null, categoryIcon: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.gutter).padding(top = FinoraSpacing.s),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        // The category's tile beside the eyebrow: the same picture as the row it was opened from.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            com.finora.app.core.ui.CategoryTile(categoryId, categoryIcon)
            Text(eyebrow, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(FinoraSpacing.xs))
        // Long names wrap: the title is never truncated on the detail screen.
        Text(title.frTypo(), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
        MoneyText(
            amount,
            tone = if (income) FinoraTone.Positive else FinoraTone.Negative,
            style = MaterialTheme.typography.displayMedium,
            modifier = Modifier.padding(top = FinoraSpacing.s),
        )
    }
}

/** A fact inside the group: muted label above, value below, so long values wrap cleanly. */
@Composable
private fun Fact(label: String, value: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = FinoraSpacing.card, vertical = FinoraSpacing.sm),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        value()
    }
}

@Composable
private fun FactValue(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
}

/** Secondary action as a calm row (icon tile + verb), no chevron: it acts, it does not navigate. */
@Composable
private fun SecondaryAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Int, showDivider: Boolean, onClick: () -> Unit) {
    FinoraRow(onClick = onClick, showDivider = showDivider) {
        IconBubble(icon, accentKey = accent)
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun DetailHeaderPreview() = FinoraTheme {
    Column(Modifier.padding(vertical = FinoraSpacing.m)) {
        DetailHeader(eyebrow = "Dépense · Courses", title = "Auchan Sacré-Cœur", amount = 12_500, income = false)
        FinoraGroup(Modifier.padding(top = FinoraSpacing.l)) {
            Fact("Date") { FactValue("9 déc. 2026, 14:30") }
            Fact("Frais") { MoneyText(250, style = MaterialTheme.typography.bodyLarge) }
        }
        Row(Modifier.padding(FinoraSpacing.gutter)) { FinoraButton(onClick = {}, text = "Modifier") }
    }
}
