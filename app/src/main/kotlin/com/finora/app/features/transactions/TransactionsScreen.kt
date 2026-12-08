package com.finora.app.features.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTimePickerDialog
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.category.CategorySuggestion
import com.finora.app.domain.usecase.transaction.DuplicateMatch
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class Period { All, Month, Week }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    waveSuggestionId: Long? = null,
    transactionId: Long? = null,
    categoryId: Long? = null,
    viewModel: TransactionsViewModel = hiltViewModel(),
    onNavigateToDetail: (Long) -> Unit = {},
    /** Set by the detail screen: delete this id here so "Annuler" is offered. */
    pendingDeleteId: Long? = null,
    onPendingDeleteHandled: () -> Unit = {},
    flashMessage: String? = null,
    onFlashShown: () -> Unit = {},
) {
    val transactions = viewModel.transactions.collectAsLazyPagingItems()
    val categories by viewModel.categories.collectAsState()
    val templates by viewModel.templates.collectAsState()
    val categorySuggestion by viewModel.categorySuggestion.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedCategoryId by viewModel.selectedCategoryId.collectAsState()
    val waveSuggestionDraft by viewModel.waveSuggestionDraft.collectAsState()
    val wavePrefill by viewModel.waveDraftPrefill.collectAsState()
    val pagingError by viewModel.pagingError.collectAsState()
    var period by rememberSaveable { mutableStateOf(Period.All) }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var showBulkSheet by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }
    var consumedRouteTransactionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var duplicatePending by remember { mutableStateOf<Triple<Transaction, DuplicateMatch, Pair<Long?, Long?>>?>(null) }
    var balanceRiskPending by remember { mutableStateOf<Triple<Transaction, Long, Pair<Long?, Long?>>?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbarHostState)
    val scope = rememberCoroutineScope()

    LaunchedEffect(categoryId) { if (categoryId != null) viewModel.selectCategory(categoryId) }
    LaunchedEffect(transactionId) {
        if (transactionId != null && consumedRouteTransactionId != transactionId) {
            editingTransaction = viewModel.getTransactionById(transactionId)
            consumedRouteTransactionId = transactionId
        }
    }
    LaunchedEffect(waveSuggestionId) { if (waveSuggestionId != null) viewModel.loadWaveSuggestion(waveSuggestionId) }
    LaunchedEffect(waveSuggestionDraft) { if (waveSuggestionDraft != null) showAddSheet = true }
    LaunchedEffect(transactions.loadState) { viewModel.onPagingLoadStateChanged(transactions.loadState) }
    LaunchedEffect(period) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = when (period) {
            Period.All -> null
            Period.Month -> today.withDayOfMonth(1)
            Period.Week -> today.minusDays(6)
        }
        viewModel.setDateRange(start?.let {
            it.atStartOfDay(zone).toInstant().toEpochMilli() to today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        })
    }
    LaunchedEffect(pendingDeleteId) {
        val id = pendingDeleteId ?: return@LaunchedEffect
        onPendingDeleteHandled()
        viewModel.getTransactionById(id)?.let(viewModel::deleteTransaction)
    }
    LaunchedEffect(flashMessage) {
        val message = flashMessage ?: return@LaunchedEffect
        onFlashShown()
        snackbarHostState.showSnackbar(message)
    }
    LaunchedEffect(Unit) {
        viewModel.deletedEvents.collect { tx ->
            undo.show(this, "Supprimée", onUndo = { viewModel.undoDelete(tx) }, onExpire = { viewModel.clearUndo() })
        }
    }
    LaunchedEffect(Unit) {
        viewModel.event.collectLatest { event ->
            when (event) {
                is TransactionEvent.DuplicateDetected ->
                    duplicatePending = Triple(event.pending, event.match, event.waveSuggestionId to event.fee)
                is TransactionEvent.BalanceRiskDetected ->
                    balanceRiskPending = Triple(event.pending, event.projectedBalance, event.waveSuggestionId to event.fee)
                is TransactionEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddSheet = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Ajouter") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp)
        ) {
            item(key = "header") {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Opérations",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).semantics { heading() }
                        )
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Plus d'actions")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Ajouter plusieurs") },
                                    onClick = { menuOpen = false; showBulkSheet = true }
                                )
                            }
                        }
                    }
                    FinoraTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = "Rechercher",
                        leadingIcon = Icons.Rounded.Search,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Effacer")
                                }
                            }
                        }
                    )
                    ChipRow {
                        listOf(Period.All to "Tout", Period.Month to "Ce mois", Period.Week to "7 jours").forEach { (p, label) ->
                            FilterChip(selected = period == p, onClick = { period = p }, label = { Text(label) })
                        }
                        VerticalDivider(Modifier.height(32.dp).padding(horizontal = 4.dp))
                        categories.values.forEach { category ->
                            FilterChip(
                                selected = selectedCategoryId == category.id,
                                onClick = { viewModel.selectCategory(if (selectedCategoryId == category.id) null else category.id) },
                                label = { Text(category.name) },
                                leadingIcon = { CategoryIcon(category.icon, null, modifier = Modifier.size(18.dp)) }
                            )
                        }
                    }
                    if (templates.isNotEmpty()) {
                        ChipRow {
                            templates.take(8).forEach { template ->
                                AssistChip(
                                    onClick = {
                                        viewModel.applyTemplate(template)
                                        scope.launch { snackbarHostState.showSnackbar("${template.name} ajouté") }
                                    },
                                    label = { Text(template.name) },
                                    leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) }
                                )
                            }
                        }
                    }
                }
            }

            val refresh = transactions.loadState.refresh
            when {
                pagingError != null -> item(key = "error") {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(pagingError.orEmpty(), color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.clearPagingError(); transactions.retry() }) { Text("Réessayer") }
                    }
                }
                refresh is LoadState.Loading && transactions.itemCount == 0 -> item(key = "loading") { FinoraLoading() }
                refresh is LoadState.NotLoading && transactions.itemCount == 0 -> item(key = "empty") {
                    val filtered = searchQuery.isNotBlank() || selectedCategoryId != null || period != Period.All
                    if (filtered) {
                        FinoraEmptyState(icon = Icons.Rounded.Search, title = "Aucun résultat")
                    } else {
                        FinoraEmptyState(
                            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                            title = "Aucune opération",
                            actionLabel = "Ajouter",
                            onAction = { showAddSheet = true }
                        )
                    }
                }
                else -> {
                    items(count = transactions.itemCount, key = transactions.itemKey { it.id }) { index ->
                        val transaction = transactions[index] ?: return@items
                        SwipeToDeleteRow(onDelete = { viewModel.deleteTransaction(transaction) }) {
                            TransactionCard(
                                transaction = transaction,
                                category = categories[transaction.categoryId],
                                onEdit = { onNavigateToDetail(it.id) },
                                onDelete = { viewModel.deleteTransaction(transaction) }
                            )
                        }
                    }
                    if (transactions.loadState.append is LoadState.Loading) {
                        item(key = "append") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
        }

        if (showAddSheet) {
            AddTransactionSheet(
                categories = categories.values.toList(),
                categorySuggestion = categorySuggestion,
                waveSuggestionDraft = waveSuggestionDraft,
                wavePrefill = wavePrefill,
                onMerchantChanged = { viewModel.onMerchantDraftChanged(it) },
                onDismiss = {
                    viewModel.clearCategorySuggestion()
                    viewModel.clearWaveSuggestionDraft()
                    showAddSheet = false
                },
                onSaveTemplate = { name, amount, type, catId, merchant, note ->
                    viewModel.saveTemplate(name, amount, type, catId, merchant, note)
                },
                onAdd = { amount, type, catId, merchant, note, date ->
                    viewModel.addTransaction(
                        amount = amount,
                        type = type,
                        categoryId = catId,
                        merchant = merchant,
                        note = note,
                        occurredAt = date,
                        waveSuggestionId = waveSuggestionDraft?.id,
                        // Fee is stored as metadata only; the amount already includes it.
                        fee = wavePrefill?.fee ?: waveSuggestionDraft?.fee
                    )
                    viewModel.clearCategorySuggestion()
                    viewModel.clearWaveSuggestionDraft()
                    showAddSheet = false
                }
            )
        }

        editingTransaction?.let { tx ->
            AddTransactionSheet(
                categories = categories.values.toList(),
                initialTransaction = tx,
                onDismiss = { editingTransaction = null },
                onAdd = { amount, type, catId, merchant, note, date ->
                    viewModel.updateTransaction(
                        tx.copy(
                            amountPositive = amount, type = type, categoryId = catId ?: tx.categoryId,
                            merchant = merchant, note = note, occurredAt = date
                        )
                    )
                    editingTransaction = null
                }
            )
        }

        duplicatePending?.let { (pending, match, waveData) ->
            FinoraConfirmDialog(
                title = "Déjà enregistrée ?",
                body = "${match.existing.amountPositive.formatFcfa()}, ${match.existing.occurredAt.formatDateFr()}",
                confirmLabel = "Enregistrer",
                destructive = false,
                onConfirm = {
                    viewModel.forceSaveTransaction(pending, waveData.first)
                    duplicatePending = null
                },
                onDismiss = { duplicatePending = null }
            )
        }

        balanceRiskPending?.let { (pending, projectedBalance, waveData) ->
            FinoraConfirmDialog(
                title = "Solde négatif",
                body = "Solde après : ${projectedBalance.formatFcfa()}",
                confirmLabel = "Continuer",
                destructive = false,
                onConfirm = {
                    viewModel.forceSaveAfterRisk(pending, waveData.first)
                    balanceRiskPending = null
                },
                onDismiss = { balanceRiskPending = null }
            )
        }

        if (showBulkSheet) {
            BulkTransactionSheet(
                onDismiss = { showBulkSheet = false },
                onSubmit = { raw ->
                    viewModel.addBulkTransactionsFromRaw(raw)
                    showBulkSheet = false
                }
            )
        }
    }
}

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** Swipe left to delete; undo is offered by the caller's snackbar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDeleteRow(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.EndToStart) { onDelete(); true } else false
    })
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(16.dp)).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    ) { content() }
}

@Composable
fun TransactionCard(
    transaction: Transaction,
    category: Category?,
    onEdit: (Transaction) -> Unit,
    onDelete: () -> Unit
) {
    val income = transaction.type == TransactionType.INCOME
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEdit(transaction) }
                .semantics { customActions = listOf(CustomAccessibilityAction("Supprimer") { onDelete(); true }) }
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIcon(iconPath = category?.icon, contentDescription = null, modifier = Modifier.size(40.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    transaction.merchant?.takeIf { it.isNotBlank() } ?: category?.name ?: "Opération",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    transaction.occurredAt.formatDateTimeFr(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                (if (income) "+ " else "- ") + transaction.amountPositive.formatFcfa(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (income) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionSheet(
    categories: List<Category>,
    categorySuggestion: CategorySuggestion? = null,
    waveSuggestionDraft: com.finora.app.domain.model.WaveSuggestion? = null,
    wavePrefill: WaveDraftPrefill? = null,
    onMerchantChanged: ((String) -> Unit)? = null,
    initialTransaction: Transaction? = null,
    onDismiss: () -> Unit,
    onSaveTemplate: ((name: String, amount: Long, type: TransactionType, categoryId: Long?, merchant: String?, note: String?) -> Unit)? = null,
    onAdd: (amount: Long, type: TransactionType, categoryId: Long?, merchant: String?, note: String?, occurredAt: Long) -> Unit
) {
    val zone = ZoneId.systemDefault()
    val formKey = initialTransaction?.id ?: waveSuggestionDraft?.id ?: 0L
    val startAt = initialTransaction?.occurredAt ?: waveSuggestionDraft?.detectedAt
    // Wave: the prefill total already includes the fee; never add it again.
    val initialAmount = initialTransaction?.amountPositive?.toString()
        ?: (wavePrefill?.totalAmount ?: waveSuggestionDraft?.amount)?.toString()
        ?: ""
    val initialType = initialTransaction?.type ?: waveSuggestionDraft?.type ?: TransactionType.EXPENSE
    val initialMerchant = initialTransaction?.merchant ?: waveSuggestionDraft?.counterparty ?: ""
    val initialNote = initialTransaction?.note ?: ""

    var amount by rememberSaveable(formKey) { mutableStateOf(initialAmount) }
    var amountError by rememberSaveable(formKey) { mutableStateOf<String?>(null) }
    var type by rememberSaveable(formKey) { mutableStateOf(initialType) }
    var merchant by rememberSaveable(formKey) { mutableStateOf(initialMerchant) }
    var note by rememberSaveable(formKey) { mutableStateOf(initialNote) }
    var date by rememberSaveable(formKey) {
        mutableStateOf(startAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: LocalDate.now(zone))
    }
    var minuteOfDay by rememberSaveable(formKey) {
        val t = startAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: LocalTime.now(zone)
        mutableStateOf(t.hour * 60 + t.minute)
    }
    var categoryId by rememberSaveable(formKey) { mutableStateOf(initialTransaction?.categoryId) }
    var userCategoryLocked by rememberSaveable(formKey) { mutableStateOf(initialTransaction != null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }
    val selectedCategory = categories.firstOrNull { it.id == categoryId }
    val isDirty = amount != initialAmount || merchant != initialMerchant || note != initialNote || type != initialType

    LaunchedEffect(categorySuggestion?.categoryId, categorySuggestion?.action, userCategoryLocked) {
        if (initialTransaction != null || userCategoryLocked) return@LaunchedEffect
        val suggestion = categorySuggestion ?: return@LaunchedEffect
        if (suggestion.action == SuggestionAction.AUTO_PREFILL) categoryId = suggestion.categoryId
    }

    fun amountProblem(): String? = if ((amount.toLongOrNull() ?: 0L) <= 0L) "Saisissez un montant" else null

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = if (initialTransaction != null) "Modifier" else "Nouvelle opération",
        isDirty = isDirty
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()).imePadding()
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TransactionType.EXPENSE to "Dépense", TransactionType.INCOME to "Revenu").forEachIndexed { i, (t, label) ->
                    SegmentedButton(
                        selected = type == t,
                        onClick = { type = t },
                        shape = SegmentedButtonDefaults.itemShape(i, 2)
                    ) { Text(label) }
                }
            }

            FinoraAmountField(
                value = amount,
                onValueChange = { amount = it; if (amountError != null) amountError = amountProblem() },
                label = "Montant",
                error = amountError,
                onBlur = { if (amount.isNotEmpty()) amountError = amountProblem() },
            )
            wavePrefill?.takeIf { it.fee > 0 }?.let {
                Text(
                    "Frais Wave inclus : ${it.fee.formatFcfa()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                OutlinedTextField(
                    value = selectedCategory?.name ?: "Automatique",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Catégorie") },
                    leadingIcon = selectedCategory?.let { { CategoryIcon(it.icon, null, Modifier.size(24.dp)) } },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            leadingIcon = { CategoryIcon(cat.icon, null, Modifier.size(20.dp)) },
                            text = { Text(cat.name) },
                            onClick = {
                                categoryId = cat.id
                                userCategoryLocked = true
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }
            val suggested = categorySuggestion
                ?.takeIf { initialTransaction == null && it.action == SuggestionAction.ASK_CONFIRMATION && it.categoryId != categoryId }
                ?.let { s -> categories.firstOrNull { it.id == s.categoryId } }
            if (suggested != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Suggérée : ${suggested.name}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { categoryId = suggested.id; userCategoryLocked = true }) { Text("Appliquer") }
                }
            }

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it; onMerchantChanged?.invoke(it) },
                label = { Text("Nom (facultatif)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PickerField("Date", date.atStartOfDay(zone).toInstant().toEpochMilli().formatDateFr(), Modifier.weight(1f)) { showDatePicker = true }
                PickerField("Heure", "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60), Modifier.weight(1f)) { showTimePicker = true }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (facultatif)") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            FinoraButton(
                onClick = {
                    amountError = amountProblem()
                    val a = amount.toLongOrNull() ?: return@FinoraButton
                    if (amountError != null) return@FinoraButton
                    val ms = date.atTime(minuteOfDay / 60, minuteOfDay % 60).atZone(zone).toInstant().toEpochMilli()
                    onAdd(a, type, categoryId, merchant.ifBlank { null }, note.ifBlank { null }, ms)
                },
                text = if (initialTransaction != null) "Enregistrer" else "Ajouter"
            )
            if (initialTransaction == null && onSaveTemplate != null) {
                TextButton(
                    onClick = {
                        amountError = amountProblem()
                        val a = amount.toLongOrNull()?.takeIf { it > 0 } ?: return@TextButton
                        val name = merchant.ifBlank { selectedCategory?.name ?: a.formatFcfa() }
                        onSaveTemplate(name, a, type, categoryId, merchant.ifBlank { null }, note.ifBlank { null })
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Créer un modèle") }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        date = Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("Choisir") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annuler") } }
        ) { DatePicker(state = pickerState) }
    }
    if (showTimePicker) {
        FinoraTimePickerDialog(
            initialHour = minuteOfDay / 60,
            initialMinute = minuteOfDay % 60,
            onConfirm = { h, m -> minuteOfDay = h * 60 + m; showTimePicker = false },
            onDismiss = { showTimePicker = false }
        )
    }
}

@Composable
private fun PickerField(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = modifier.heightIn(min = 56.dp), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun BulkTransactionSheet(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var rawLines by rememberSaveable { mutableStateOf("") }
    FinoraBottomSheet(onDismissRequest = onDismiss, title = "Ajouter plusieurs", isDirty = rawLines.isNotBlank()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = rawLines,
                onValueChange = { rawLines = it },
                label = { Text("Une ligne par opération") },
                placeholder = { Text("5000;dépense;Boutique") },
                minLines = 5,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp)
            )
            FinoraButton(onClick = { if (rawLines.isNotBlank()) onSubmit(rawLines) }, text = "Importer")
        }
    }
}
