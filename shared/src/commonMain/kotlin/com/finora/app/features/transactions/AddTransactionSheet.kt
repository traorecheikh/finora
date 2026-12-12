@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.finora.app.features.transactions

import com.finora.app.core.ui.formatRelativeDateFr
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.finora.app.core.ui.FinoraChip
import com.finora.app.core.ui.FinoraSegmented
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.card
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.ErrorSummary
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraFormGroup
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.fits
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.runtime.key
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.domain.model.forType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.usecase.category.CategorySuggestion
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.LocalTime
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ZoneOffset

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

    val haptics = rememberFinoraHaptics()
    LaunchedEffect(viewModel) {
        viewModel.event.collect { event ->
            when (event) {
                is TransactionEvent.DuplicateDetected -> duplicate = event
                is TransactionEvent.BalanceRiskDetected -> risk = event
                is TransactionEvent.Message -> snackbarHostState.showSnackbar(event.text)
                // Confirmation only once the database has it: haptic, then a short receipt.
                is TransactionEvent.Saved -> {
                    haptics.confirm()
                    val what = when {
                        event.edited -> "Modifications enregistrées"
                        event.type == TransactionType.INCOME -> "Revenu ajouté · ${event.amount.formatFcfaFr()}"
                        else -> "Dépense ajoutée · ${event.amount.formatFcfaFr()}"
                    }
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(what)
                }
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
            merchantSuggestions = viewModel.recentMerchants.collectAsState().value,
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
            title = "Déjà enregistrée ?".frTypo(),
            body = "Une opération de ${event.match.existing.amountPositive.formatFcfaFr()} existe déjà ${
                when (val d = event.match.existing.occurredAt.formatRelativeDateFr()) {
                    "Aujourd'hui" -> "aujourd'hui"
                    "Hier" -> "hier"
                    else -> "le $d"
                }
            }.",
            confirmLabel = "Enregistrer quand même",
            destructive = false,
            onConfirm = { viewModel.forceSaveTransaction(event.pending, event.waveSuggestionId); duplicate = null },
            onDismiss = { duplicate = null },
        )
    }
    risk?.let { event ->
        FinoraConfirmDialog(
            title = "Votre solde passera sous zéro",
            body = "Après cette dépense : ${if (event.projectedBalance < 0) "−" else ""}${kotlin.math.abs(event.projectedBalance).formatFcfaFr()}.".frTypo(),
            confirmLabel = "Enregistrer quand même",
            destructive = false,
            onConfirm = { viewModel.forceSaveAfterRisk(event.pending, event.waveSuggestionId); risk = null },
            onDismiss = { risk = null },
        )
    }
}

/**
 * One short sheet, amount first and focused. Frequent task: no question pages, no animation
 * beyond the sheet itself. Errors appear on submit (summary + inline, same text).
 * Keyboard path: amount -> Suivant -> name -> Suivant -> note -> OK (closes the keyboard).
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
    merchantSuggestions: List<String> = emptyList(),
) {
    val zone = ZoneId.systemDefault()
    val formKey = initialTransaction?.id ?: waveSuggestionDraft?.id ?: 0L
    val startAt = initialTransaction?.occurredAt ?: waveSuggestionDraft?.detectedAt
    val startAmount = (initialTransaction?.amountPositive ?: initialAmount)?.toString().orEmpty()
    val startType = initialTransaction?.type ?: waveSuggestionDraft?.type ?: TransactionType.EXPENSE
    val startMerchant = initialTransaction?.merchant ?: waveSuggestionDraft?.counterparty ?: ""
    val startNote = initialTransaction?.note ?: ""
    val today = LocalDate.now(zone)
    val isEdit = initialTransaction != null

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
    val startDate = remember(formKey) { startAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: today }
    // A changed date or category alone counts too: swiping down never drops them silently.
    val isDirty = amount != startAmount || merchant != startMerchant || note != startNote || type != startType ||
        date != startDate || categoryId != initialTransaction?.categoryId
    val amountFocus = remember { FocusRequester() }
    val merchantFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val haptics = rememberFinoraHaptics()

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

    var submitting by remember { mutableStateOf(false) }
    fun amountProblem(): String? = if ((amount.toLongOrNull() ?: 0L) <= 0L) AMOUNT_ERROR else null

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isEdit) "Modifier l'opération" else "Nouvelle opération",
        isDirty = isDirty,
    ) {
        // Fields scroll; the save button stays pinned under them, just above the keyboard, where
        // the thumb already is after typing the amount (One UI interaction zone).
        Column(Modifier.imePadding()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = FinoraSpacing.m),
        ) {
            amountError?.let { ErrorSummary(listOf(it to { runCatching { amountFocus.requestFocus() }; Unit })) }

            FinoraAmountField(
                value = amount,
                onValueChange = { amount = it; if (amountError != null) amountError = amountProblem() },
                label = "Montant",
                error = amountError,
                hint = waveFee.takeIf { it > 0 }?.let { "Frais Wave inclus : ${it.formatFcfaFr()}".frTypo() }
                    // A gentle check, never a block: an extra zero is the most common typo.
                    ?: "Montant élevé : vérifiez le nombre de zéros.".frTypo()
                        .takeIf { (amount.toLongOrNull() ?: 0L) >= LARGE_AMOUNT && !isEdit },
                imeAction = ImeAction.Next,
                onImeAction = { runCatching { merchantFocus.requestFocus() } },
                modifier = Modifier.focusRequester(amountFocus),
            )

            FinoraSegmented(
                options = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
                selected = type,
                onSelect = { t ->
                    type = t
                    // "Restaurant" picked, then switched to Revenu: back to Automatique, not a wrong pick.
                    if (!isEdit && categories.firstOrNull { it.id == categoryId }?.fits(t) == false) {
                        categoryId = null
                        categoryLocked = false
                    }
                },
                label = { if (it == TransactionType.INCOME) "Revenu" else "Dépense" },
            )

            FinoraFormGroup(label = "Catégorie") {
                CategoryPicker(
                    categories = categories,
                    type = type,
                    selectedId = categoryId,
                    // "Automatique" only makes sense for a new entry: editing keeps the stored category.
                    showAutomatic = !isEdit,
                    onSelect = { id ->
                        categoryId = id
                        categoryLocked = id != null
                    },
                )
                val suggested = categorySuggestion
                    ?.takeIf { !isEdit && it.action == SuggestionAction.ASK_CONFIRMATION && it.categoryId != categoryId }
                    ?.let { s -> categories.firstOrNull { it.id == s.categoryId } }
                if (suggested != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Suggérée : ${suggested.name}".frTypo(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        FinoraTextButton("Appliquer", onClick = { haptics.tick(); categoryId = suggested.id; categoryLocked = true })
                    }
                }
            }

            FinoraFormGroup(label = "Date") {
                DateQuickPicks(
                    date = date,
                    today = today,
                    otherLabel = date.atStartOfDay(zone).toInstant().toEpochMilli().formatDateFr(),
                    onPick = { date = it },
                    onOther = { showDatePicker = true },
                )
            }

            FinoraTextField(
                value = merchant,
                onValueChange = { merchant = it; onMerchantChanged(it) },
                label = "Nom (facultatif)",
                // Shop and people names: every word capitalised ("Marché Sandaga").
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { runCatching { noteFocus.requestFocus() } }),
                modifier = Modifier.focusRequester(merchantFocus),
            )
            // Names already used, matching what is typed: one tap instead of retyping "Auchan".
            val typed = merchant.trim()
            val matches = if (typed.isEmpty()) emptyList() else merchantSuggestions.filter {
                it.startsWith(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true)
            }.take(3)
            // Scrolled into view as they appear: suggestions hidden under the keyboard help no one.
            val chipsInView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
            val hasMatches = matches.isNotEmpty()
            LaunchedEffect(hasMatches) {
                if (hasMatches) { kotlinx.coroutines.delay(220); runCatching { chipsInView.bringIntoView() } }
            }
            androidx.compose.animation.AnimatedVisibility(visible = hasMatches) {
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.bringIntoViewRequester(chipsInView),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(FinoraSpacing.s),
                ) {
                    matches.forEach { name ->
                        FinoraChip(
                            label = name,
                            selected = false,
                            onClick = { merchant = name; onMerchantChanged(name); runCatching { noteFocus.requestFocus() } },
                        )
                    }
                }
            }
            FinoraTextField(
                value = note,
                onValueChange = { note = it },
                label = "Note (facultatif)",
                singleLine = false,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.focusRequester(noteFocus),
            )

        }
            FinoraButton(
                onClick = {
                    if (submitting) return@FinoraButton // a double tap never saves twice
                    amountError = amountProblem()
                    if (amountError != null) {
                        haptics.reject()
                        return@FinoraButton
                    }
                    val time = startAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: LocalTime.now(zone)
                    val at = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
                    // No haptic here: the success tick fires when the save is confirmed (TransactionEvent.Saved).
                    submitting = true
                    onSave(amount.toLong(), type, categoryId, merchant.trim().ifBlank { null }, note.trim().ifBlank { null }, at) // stray spaces and blank lines never get saved
                },
                text = when {
                    isEdit -> "Enregistrer les modifications"
                    type == TransactionType.INCOME -> "Ajouter le revenu"
                    else -> "Ajouter la dépense"
                },
            )
        }
    }

    if (showDatePicker) {
        // An operation has happened: days after today cannot be picked.
        val lastSelectable = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis < lastSelectable
                override fun isSelectableYear(year: Int) = year <= today.year
            },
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
            shape = FinoraShapes.dialog,
            tonalElevation = 0.dp,
            colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.card),
        ) { DatePicker(state = pickerState, colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.card)) }
    }
}

/**
 * Categories as wrapping rows of chips (icon + name), no sideways scrolling. Only the ones that
 * fit [type] (no "Salaire" for an expense), the likely ones first; past [COLLAPSED_CATEGORIES] a
 * "Plus" chip opens the rest. The selected one always shows. [showAutomatic] adds a leading
 * "Automatique" chip (null id) so a manual choice can be undone.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun CategoryPicker(
    categories: List<Category>,
    type: TransactionType,
    selectedId: Long?,
    showAutomatic: Boolean,
    onSelect: (Long?) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val forType = remember(categories, type) { categories.forType(type) }
    val visible = remember(forType, selectedId, expanded) {
        val head = if (expanded) forType else forType.take(COLLAPSED_CATEGORIES)
        // A selected category further down (or from the other type, when editing) stays visible.
        val selected = categories.firstOrNull { it.id == selectedId }
        if (selected != null && selected !in head) head + selected else head
    }
    val hiddenCount = forType.size - visible.count { it in forType }
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        modifier = Modifier.fillMaxWidth().animateContentSize(tween(200, easing = FinoraEasing.Out)),
    ) {
        if (showAutomatic) {
            FinoraChip(
                label = "Automatique",
                selected = selectedId == null,
                onClick = { if (selectedId != null) onSelect(null) },
                leading = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }, singleSelect = true)
        }
        visible.forEach { cat ->
            key(cat.id) {
                FinoraChip(
                    label = cat.name,
                    selected = cat.id == selectedId,
                    onClick = { if (cat.id != selectedId) onSelect(cat.id) },
                    // Same 16dp as the check icon that replaces it, so the chip never changes width.
                    leading = { CategoryIcon(cat.icon, null, Modifier.size(16.dp)) }, singleSelect = true)
            }
        }
        if (hiddenCount > 0) {
            FinoraChip(
                label = "Plus ($hiddenCount)",
                selected = false,
                onClick = { expanded = true },
                leading = { Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp)) })
        } else if (expanded && forType.size > COLLAPSED_CATEGORIES) {
            FinoraChip(
                label = "Moins",
                selected = false,
                onClick = { expanded = false },
                leading = { Icon(Icons.Rounded.ExpandLess, contentDescription = null, modifier = Modifier.size(16.dp)) })
        }
    }
}

/** Chips shown before "Plus": about three rows on a phone. */
private const val COLLAPSED_CATEGORIES = 8

/**
 * Most entries happen today or yesterday: two quick chips, then a third that opens the calendar
 * and, once another day is chosen, shows that date (selected).
 */
@Composable
private fun DateQuickPicks(
    date: LocalDate,
    today: LocalDate,
    otherLabel: String,
    onPick: (LocalDate) -> Unit,
    onOther: () -> Unit,
) {
    val yesterday = today.minusDays(1)
    val isOther = date != today && date != yesterday
    Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s), modifier = Modifier.fillMaxWidth()) {
        FinoraChip("Aujourd'hui", selected = date == today, onClick = { if (date != today) onPick(today) }, singleSelect = true)
        FinoraChip("Hier", selected = date == yesterday, onClick = { if (date != yesterday) onPick(yesterday) }, singleSelect = true)
        FinoraChip(
            label = if (isOther) otherLabel else "Autre date",
            selected = isOther,
            onClick = onOther,
            leading = { Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) }, singleSelect = true)
    }
}

@Preview
@Composable
private fun DateQuickPicksPreview() = FinoraTheme {
    val today = LocalDate.of(2026, 12, 9)
    Column(Modifier.padding(FinoraSpacing.gutter), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
        DateQuickPicks(date = today, today = today, otherLabel = "", onPick = {}, onOther = {})
        DateQuickPicks(date = today.minusDays(5), today = today, otherLabel = "4 déc. 2026", onPick = {}, onOther = {})
    }
}

/** From this amount the sheet asks, softly, to double-check the zeros. */
private const val LARGE_AMOUNT = 1_000_000L
