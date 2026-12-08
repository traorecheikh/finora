package com.finora.app.features.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.ErrorSummary
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraFormGroup
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.usecase.category.CategorySuggestion
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.caption
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private const val AMOUNT_ERROR = "Entrez un montant"

/**
 * The add/edit sheet plus its follow-up questions (possible duplicate, negative balance) and
 * messages. Hosted by Accueil and Opérations so adding never needs a navigation step.
 */
@Composable
fun AddTransactionFlow(
    viewModel: TransactionsViewModel,
    showAdd: Boolean,
    onCloseAdd: () -> Unit,
    snackbarHostState: SnackbarHostState,
    editing: Transaction? = null,
    onCloseEdit: () -> Unit = {},
) {
    val categories by viewModel.categories.collectAsState()
    val suggestion by viewModel.categorySuggestion.collectAsState()
    val waveDraft by viewModel.waveSuggestionDraft.collectAsState()
    val wavePrefill by viewModel.waveDraftPrefill.collectAsState()
    var duplicate by remember { mutableStateOf<TransactionEvent.DuplicateDetected?>(null) }
    var risk by remember { mutableStateOf<TransactionEvent.BalanceRiskDetected?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.event.collect { event ->
            when (event) {
                is TransactionEvent.DuplicateDetected -> duplicate = event
                is TransactionEvent.BalanceRiskDetected -> risk = event
                is TransactionEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    if (showAdd) {
        val close = {
            viewModel.clearCategorySuggestion()
            viewModel.clearWaveSuggestionDraft()
            onCloseAdd()
        }
        AddTransactionSheet(
            categories = categories.values.toList(),
            categorySuggestion = suggestion,
            waveSuggestionDraft = waveDraft,
            waveFee = wavePrefill?.fee ?: 0L,
            initialAmount = (wavePrefill?.totalAmount ?: waveDraft?.amount),
            onMerchantChanged = viewModel::onMerchantDraftChanged,
            onDismiss = close,
            onSave = { amount, type, categoryId, merchant, note, at ->
                viewModel.addTransaction(
                    amount = amount, type = type, categoryId = categoryId, merchant = merchant, note = note,
                    occurredAt = at, waveSuggestionId = waveDraft?.id,
                    // Stored as metadata only: the amount already includes the fee.
                    fee = wavePrefill?.fee ?: waveDraft?.fee,
                )
                close()
            },
        )
    }

    editing?.let { tx ->
        AddTransactionSheet(
            categories = categories.values.toList(),
            initialTransaction = tx,
            onDismiss = onCloseEdit,
            onSave = { amount, type, categoryId, merchant, note, at ->
                viewModel.updateTransaction(
                    tx.copy(
                        amountPositive = amount, type = type, categoryId = categoryId ?: tx.categoryId,
                        merchant = merchant, note = note, occurredAt = at,
                    )
                )
                onCloseEdit()
            },
        )
    }

    duplicate?.let { event ->
        FinoraConfirmDialog(
            title = "Déjà enregistrée ?",
            body = "${event.match.existing.amountPositive.formatFcfaFr()}, ${event.match.existing.occurredAt.formatDateFr()}",
            confirmLabel = "Enregistrer",
            destructive = false,
            onConfirm = { viewModel.forceSaveTransaction(event.pending, event.waveSuggestionId); duplicate = null },
            onDismiss = { duplicate = null },
        )
    }
    risk?.let { event ->
        FinoraConfirmDialog(
            title = "Solde négatif",
            body = "Solde après : ${event.projectedBalance.formatFcfaFr()}",
            confirmLabel = "Enregistrer",
            destructive = false,
            onConfirm = { viewModel.forceSaveAfterRisk(event.pending, event.waveSuggestionId); risk = null },
            onDismiss = { risk = null },
        )
    }
}

/**
 * One short sheet, amount first and focused. Frequent task: no question pages, no animation
 * beyond the sheet itself. Errors appear on submit (summary + inline, same text).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionSheet(
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (amount: Long, type: TransactionType, categoryId: Long?, merchant: String?, note: String?, occurredAt: Long) -> Unit,
    initialTransaction: Transaction? = null,
    categorySuggestion: CategorySuggestion? = null,
    waveSuggestionDraft: WaveSuggestion? = null,
    waveFee: Long = 0L,
    initialAmount: Long? = null,
    onMerchantChanged: (String) -> Unit = {},
) {
    val zone = ZoneId.systemDefault()
    val formKey = initialTransaction?.id ?: waveSuggestionDraft?.id ?: 0L
    val startAt = initialTransaction?.occurredAt ?: waveSuggestionDraft?.detectedAt
    val startAmount = (initialTransaction?.amountPositive ?: initialAmount)?.toString().orEmpty()
    val startType = initialTransaction?.type ?: waveSuggestionDraft?.type ?: TransactionType.EXPENSE
    val startMerchant = initialTransaction?.merchant ?: waveSuggestionDraft?.counterparty ?: ""
    val startNote = initialTransaction?.note ?: ""
    val today = LocalDate.now(zone)

    var amount by rememberSaveable(formKey) { mutableStateOf(startAmount) }
    var amountError by rememberSaveable(formKey) { mutableStateOf<String?>(null) }
    var type by rememberSaveable(formKey) { mutableStateOf(startType) }
    var merchant by rememberSaveable(formKey) { mutableStateOf(startMerchant) }
    var note by rememberSaveable(formKey) { mutableStateOf(startNote) }
    var date by rememberSaveable(formKey) {
        mutableStateOf(startAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: today)
    }
    var categoryId by rememberSaveable(formKey) { mutableStateOf(initialTransaction?.categoryId) }
    var categoryLocked by rememberSaveable(formKey) { mutableStateOf(initialTransaction != null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    val selectedCategory = categories.firstOrNull { it.id == categoryId }
    val isDirty = amount != startAmount || merchant != startMerchant || note != startNote || type != startType
    val amountFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(formKey) {
        if (amount.isEmpty()) {
            runCatching { amountFocus.requestFocus() }
            keyboard?.show()
        }
    }
    LaunchedEffect(categorySuggestion?.categoryId, categorySuggestion?.action, categoryLocked) {
        if (categoryLocked) return@LaunchedEffect
        val s = categorySuggestion ?: return@LaunchedEffect
        if (s.action == SuggestionAction.AUTO_PREFILL) categoryId = s.categoryId
    }

    fun amountProblem(): String? = if ((amount.toLongOrNull() ?: 0L) <= 0L) AMOUNT_ERROR else null

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = if (initialTransaction != null) "Modifier l'opération" else "Nouvelle opération",
        isDirty = isDirty,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
            modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
        ) {
            amountError?.let { ErrorSummary(listOf(it to { runCatching { amountFocus.requestFocus() }; Unit })) }

            FinoraAmountField(
                value = amount,
                onValueChange = { amount = it; if (amountError != null) amountError = amountProblem() },
                label = "Montant",
                error = amountError,
                hint = waveFee.takeIf { it > 0 }?.let { "Frais Wave inclus : ${it.formatFcfaFr()}" },
                modifier = Modifier.focusRequester(amountFocus),
            )

            ChoiceRow(
                options = listOf(TransactionType.EXPENSE to "Dépense", TransactionType.INCOME to "Revenu"),
                selected = type,
                onSelect = { type = it },
            )

            FinoraFormGroup(label = "Catégorie") {
                Box {
                    FinoraButton(
                        onClick = { categoryMenu = true },
                        text = selectedCategory?.name ?: "Automatique",
                        variant = FinoraButtonVariant.Secondary,
                    )
                    DropdownMenu(
                        expanded = categoryMenu,
                        onDismissRequest = { categoryMenu = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        categories.forEach { cat ->
                            FinoraRow(
                                onClick = { categoryId = cat.id; categoryLocked = true; categoryMenu = false },
                                showDivider = false,
                            ) {
                                CategoryIcon(cat.icon, null, Modifier.size(24.dp))
                                Text(cat.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
                val suggested = categorySuggestion
                    ?.takeIf { initialTransaction == null && it.action == SuggestionAction.ASK_CONFIRMATION && it.categoryId != categoryId }
                    ?.let { s -> categories.firstOrNull { it.id == s.categoryId } }
                if (suggested != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Suggérée : ${suggested.name}",
                            style = MaterialTheme.typography.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        FinoraTextButton("Appliquer", onClick = { categoryId = suggested.id; categoryLocked = true })
                    }
                }
            }

            FinoraFormGroup(label = "Date") {
                FinoraButton(
                    onClick = { showDatePicker = true },
                    text = if (date == today) "Aujourd'hui" else date.atStartOfDay(zone).toInstant().toEpochMilli().formatDateFr(),
                    variant = FinoraButtonVariant.Secondary,
                    leadingIcon = Icons.Rounded.CalendarToday,
                )
            }

            FinoraTextField(
                value = merchant,
                onValueChange = { merchant = it; onMerchantChanged(it) },
                label = "Nom (facultatif)",
            )
            FinoraTextField(
                value = note,
                onValueChange = { note = it },
                label = "Note (facultatif)",
                singleLine = false,
                maxLines = 4,
            )

            FinoraButton(
                onClick = {
                    amountError = amountProblem()
                    if (amountError != null) return@FinoraButton
                    val time = startAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: LocalTime.now(zone)
                    val at = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
                    onSave(amount.toLong(), type, categoryId, merchant.ifBlank { null }, note.ifBlank { null }, at)
                },
                text = "Enregistrer",
            )
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                FinoraTextButton("Choisir", onClick = {
                    pickerState.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDatePicker = false
                })
            },
            dismissButton = { FinoraTextButton("Annuler", onClick = { showDatePicker = false }) },
            colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        ) { DatePicker(state = pickerState) }
    }
}

/** Pick one of two to four short options shown side by side (Dépense/Revenu, periods). */
@Composable
internal fun <T> ChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            FinoraButton(
                onClick = { onSelect(value) },
                text = label,
                variant = if (isSelected) FinoraButtonVariant.Primary else FinoraButtonVariant.Secondary,
                fullWidth = false,
                modifier = Modifier.weight(1f).semantics { this.selected = isSelected },
            )
        }
    }
}
