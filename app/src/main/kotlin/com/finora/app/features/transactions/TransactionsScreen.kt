package com.finora.app.features.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.category.CategorySuggestion
import com.finora.app.domain.usecase.transaction.DuplicateMatch
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraRed
import java.text.SimpleDateFormat
import java.util.*
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    waveSuggestionId: Long? = null,
    transactionId: Long? = null,
    categoryId: Long? = null,
    viewModel: TransactionsViewModel = hiltViewModel(),
    onNavigateToDetail: (Long) -> Unit = {}
) {
    val transactions = viewModel.transactions.collectAsLazyPagingItems()
    val categories by viewModel.categories.collectAsState()
    val templates by viewModel.templates.collectAsState()
    val categorySuggestion by viewModel.categorySuggestion.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedCategoryId by viewModel.selectedCategoryId.collectAsState()
    val dateRange by viewModel.dateRange.collectAsState()
    val waveSuggestionDraft by viewModel.waveSuggestionDraft.collectAsState()
    var showAddSheet by remember { mutableStateOf(false) }
    var showBulkSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }
    var consumedRouteTransactionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var duplicatePending by remember { mutableStateOf<Triple<Transaction, DuplicateMatch, Pair<Long?, Long?>>?>(null) }
    var balanceRiskPending by remember { mutableStateOf<Triple<Transaction, Long, Pair<Long?, Long?>>?>(null) }
    var transactionToDelete by remember { mutableStateOf<Transaction?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(categoryId) {
        if (categoryId != null) viewModel.selectCategory(categoryId)
    }

    LaunchedEffect(transactionId) {
        if (transactionId != null && consumedRouteTransactionId != transactionId) {
            editingTransaction = viewModel.getTransactionById(transactionId)
            consumedRouteTransactionId = transactionId
        }
    }

    LaunchedEffect(waveSuggestionId) {
        if (waveSuggestionId != null) {
            viewModel.loadWaveSuggestion(waveSuggestionId)
        }
    }

    LaunchedEffect(waveSuggestionDraft) {
        if (waveSuggestionDraft != null) {
            showAddSheet = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.event.collectLatest { event ->
            when (event) {
                is TransactionEvent.DuplicateDetected ->
                    duplicatePending = Triple(event.pending, event.match, event.waveSuggestionId to event.fee)
                is TransactionEvent.BalanceRiskDetected ->
                    balanceRiskPending = Triple(event.pending, event.projectedBalance, event.waveSuggestionId to event.fee)
                is TransactionEvent.Message ->
                    snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item(key = "header") {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp, 16.dp, 16.dp, 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Transactions",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
                        IconButton(
                            onClick = { 
                                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                showAddSheet = true 
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .background(FinoraBlue.copy(alpha = 0.1f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Ajouter",
                                tint = FinoraBlue
                            )
                        }
                    }
                    FinoraTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = "Rechercher transactions, marchands, notes…",
                        leadingIcon = Icons.Rounded.Search,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(16.dp),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Effacer")
                                }
                            }
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategoryId == null,
                            onClick = { viewModel.selectCategory(null) },
                            label = { Text("Toutes") }
                        )
                        categories.values.forEach { category ->
                            FilterChip(
                                selected = selectedCategoryId == category.id,
                                onClick = { viewModel.selectCategory(category.id) },
                                label = { Text(category.name) },
                                leadingIcon = {
                                    CategoryIcon(category.icon, null, modifier = Modifier.size(18.dp))
                                }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showBulkSheet = true }) {
                            Text("Saisie groupée")
                        }
                    }
                    if (templates.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            templates.take(8).forEach { template ->
                                AssistChip(
                                    onClick = { viewModel.applyTemplate(template) },
                                    label = { Text(template.name) }
                                )
                            }
                        }
                    }
                }
            }

            if (transactions.loadState.refresh is LoadState.Loading) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FinoraBlue)
                    }
                }
            } else if (transactions.loadState.refresh is LoadState.NotLoading && transactions.itemCount == 0) {
                item(key = "empty") {
                    Box(modifier = Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Aucune transaction", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = { showAddSheet = true }) {
                                Text("Ajouter une transaction")
                            }
                        }
                    }
                }
            } else {
                item(key = "tx_spacer_top") { Spacer(modifier = Modifier.height(8.dp)) }
                items(
                    count = transactions.itemCount,
                    key = transactions.itemKey { it.id }
                ) { index ->
                    val transaction = transactions[index] ?: return@items
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        TransactionCard(
                            transaction = transaction,
                            category = categories[transaction.categoryId],
                            onEdit = { onNavigateToDetail(it.id) },
                            onDelete = { transactionToDelete = transaction }
                        )
                    }
                }
                if (transactions.loadState.append is LoadState.Loading) {
                    item(key = "paging_append_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = FinoraBlue)
                        }
                    }
                }
            }
        }

        // Add Sheet
        if (showAddSheet) {
            AddTransactionSheet(
                categories = categories.values.toList(),
                categorySuggestion = categorySuggestion,
                waveSuggestionDraft = waveSuggestionDraft,
                onMerchantChanged = { viewModel.onMerchantDraftChanged(it) },
                onDismiss = {
                    viewModel.clearCategorySuggestion()
                    viewModel.clearWaveSuggestionDraft()
                    showAddSheet = false
                },
                onSaveTemplate = { name, amount, type, categoryId, merchant, note ->
                    viewModel.saveTemplate(name, amount, type, categoryId, merchant, note)
                },
                onAdd = { amount, type, categoryId, merchant, note, date ->
                    viewModel.addTransaction(
                        amount = amount, 
                        type = type, 
                        categoryId = categoryId, 
                        merchant = merchant, 
                        note = note, 
                        occurredAt = date,
                        waveSuggestionId = waveSuggestionDraft?.id,
                        fee = waveSuggestionDraft?.fee
                    )
                    viewModel.clearCategorySuggestion()
                    viewModel.clearWaveSuggestionDraft()
                    showAddSheet = false
                }
            )
        }

        // Edit Sheet
        editingTransaction?.let { tx ->
            AddTransactionSheet(
                categories = categories.values.toList(),
                initialTransaction = tx,
                onDismiss = { editingTransaction = null },
                onAdd = { amount, type, categoryId, merchant, note, date ->
                    viewModel.updateTransaction(tx.copy(
                        amountPositive = amount, type = type, categoryId = categoryId ?: tx.categoryId,
                        merchant = merchant, note = note, occurredAt = date
                    ))
                    editingTransaction = null
                }
            )
        }

        // Duplicate proposal dialog
        duplicatePending?.let { (pending, match, waveData) ->
            AlertDialog(
                onDismissRequest = { duplicatePending = null },
                title = { Text("Transaction similaire détectée") },
                text = {
                    Text(
                        "Confiance ${match.confidencePercent}%: une transaction de ${match.existing.amountPositive.formatFcfa()} semble similaire. Voulez-vous quand même l'enregistrer ?"
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.forceSaveTransaction(pending, waveData.first)
                        duplicatePending = null
                    }) { Text("Enregistrer quand même") }
                },
                dismissButton = {
                    TextButton(onClick = { duplicatePending = null }) { Text("Annuler") }
                }
            )
        }

        balanceRiskPending?.let { (pending, projectedBalance, waveData) ->
            AlertDialog(
                onDismissRequest = { balanceRiskPending = null },
                title = { Text("Alerte assistant") },
                text = {
                    Text(
                        "Cette dépense peut ramener votre solde à ${projectedBalance.formatFcfa()}. Continuer ?"
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.forceSaveAfterRisk(pending, waveData.first)
                        balanceRiskPending = null
                    }) { Text("Continuer") }
                },
                dismissButton = {
                    TextButton(onClick = { balanceRiskPending = null }) { Text("Annuler") }
                }
            )
        }

        transactionToDelete?.let { tx ->
            AlertDialog(
                onDismissRequest = { transactionToDelete = null },
                title = { Text("Supprimer la transaction ?") },
                text = {
                    Text(
                        "Cette action est irréversible. ${tx.amountPositive.formatFcfa()} sera supprimé."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteTransaction(tx)
                            transactionToDelete = null
                        }
                    ) { Text("Supprimer") }
                },
                dismissButton = {
                    TextButton(onClick = { transactionToDelete = null }) { Text("Annuler") }
                }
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
fun TransactionCard(
    transaction: Transaction,
    category: Category?,
    onEdit: (Transaction) -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.FRENCH) }
    val amountColor = if (transaction.type == TransactionType.INCOME) FinoraGreen else FinoraRed

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEdit(transaction) }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                CategoryIcon(
                    iconPath = category?.icon,
                    contentDescription = "Catégorie ${category?.name ?: "Autre"}",
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = transaction.merchant ?: category?.name ?: "Autre",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    transaction.note?.takeIf { it.isNotEmpty() }?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = dateFormat.format(Date(transaction.occurredAt)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (transaction.type == TransactionType.EXPENSE) "- " else "+ ") + transaction.amountPositive.formatFcfa(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Supprimer",
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionSheet(
    categories: List<Category>,
    categorySuggestion: CategorySuggestion? = null,
    waveSuggestionDraft: com.finora.app.domain.model.WaveSuggestion? = null,
    onMerchantChanged: ((String) -> Unit)? = null,
    initialTransaction: Transaction? = null,
    onDismiss: () -> Unit,
    onSaveTemplate: ((name: String, amount: Long, type: TransactionType, categoryId: Long?, merchant: String?, note: String?) -> Unit)? = null,
    onAdd: (amount: Long, type: TransactionType, categoryId: Long?, merchant: String?, note: String?, occurredAt: Long) -> Unit
) {
    var amount by remember(initialTransaction, waveSuggestionDraft) { 
        mutableStateOf(initialTransaction?.amountPositive?.toString() ?: waveSuggestionDraft?.amount?.toString() ?: "") 
    }
    var type by remember(initialTransaction, waveSuggestionDraft) { 
        mutableStateOf(initialTransaction?.type ?: waveSuggestionDraft?.type ?: TransactionType.EXPENSE) 
    }
    var merchant by remember(initialTransaction, waveSuggestionDraft) { 
        mutableStateOf(initialTransaction?.merchant ?: waveSuggestionDraft?.counterparty ?: "") 
    }
    var note by remember(initialTransaction, waveSuggestionDraft) { 
        mutableStateOf(initialTransaction?.note ?: waveSuggestionDraft?.let { "Wave: ${it.counterparty}" } ?: "") 
    }
    var selectedDate by remember(initialTransaction, waveSuggestionDraft) {
        mutableStateOf(
            if (initialTransaction != null)
                Instant.ofEpochMilli(initialTransaction.occurredAt).atZone(ZoneId.systemDefault()).toLocalDate()
            else if (waveSuggestionDraft != null)
                Instant.ofEpochMilli(waveSuggestionDraft.detectedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            else java.time.LocalDate.now()
        )
    }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val initialTime = remember(initialTransaction, waveSuggestionDraft) {
        when {
            initialTransaction != null -> Instant.ofEpochMilli(initialTransaction.occurredAt).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0)
            waveSuggestionDraft != null -> Instant.ofEpochMilli(waveSuggestionDraft.detectedAt).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0)
            else -> LocalTime.now().withSecond(0).withNano(0)
        }
    }
    var selectedTimeText by remember(initialTransaction, waveSuggestionDraft) {
        mutableStateOf(initialTime.format(timeFormatter))
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var templateName by remember { mutableStateOf("") }
    var categoryExpanded by remember { mutableStateOf(false) }
    var userCategoryLocked by remember { mutableStateOf(initialTransaction != null) }
    var selectedCategory by remember(categories, initialTransaction) {
        mutableStateOf(
            if (initialTransaction != null) categories.firstOrNull { it.id == initialTransaction.categoryId }
            else null // Do not default to the first category! Let the ViewModel handle fallback/suggestions.
        )
    }
    val suggestedCategory = categorySuggestion?.let { suggestion ->
        categories.firstOrNull { it.id == suggestion.categoryId }?.let { suggestion to it }
    }

    LaunchedEffect(categorySuggestion?.categoryId, categorySuggestion?.action, userCategoryLocked) {
        if (initialTransaction != null || userCategoryLocked) return@LaunchedEffect
        val suggestion = categorySuggestion ?: return@LaunchedEffect
        if (suggestion.action == SuggestionAction.AUTO_PREFILL) {
            selectedCategory = categories.firstOrNull { it.id == suggestion.categoryId } ?: selectedCategory
        }
    }

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = if (initialTransaction != null) "Modifier la transaction" else "Nouvelle transaction"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Type Selection (Segmented Control style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val expenseSelected = type == TransactionType.EXPENSE
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (expenseSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .clickable { type = TransactionType.EXPENSE },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Dépense",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (expenseSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (expenseSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (!expenseSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .clickable { type = TransactionType.INCOME },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Revenu",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (!expenseSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (!expenseSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Amount Input
            FinoraTextField(
                value = amount,
                onValueChange = { amount = it },
                label = "Montant",
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            )

            // Category Dropdown
            ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                Box(modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)) {
                    FinoraTextField(
                        value = selectedCategory?.name ?: "Sans catégorie",
                        onValueChange = {},
                        readOnly = true,
                        label = "Catégorie",
                        leadingIcon = null,
                        leadingIconComposable = {
                            if (selectedCategory != null) {
                                CategoryIcon(
                                    iconPath = selectedCategory?.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            leadingIcon = {
                                CategoryIcon(
                                    iconPath = cat.icon,
                                    contentDescription = cat.name,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            text = { Text(cat.name) },
                            onClick = {
                                selectedCategory = cat
                                userCategoryLocked = true
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }

            if (initialTransaction == null && suggestedCategory != null) {
                val (suggestion, category) = suggestedCategory
                val hint = when (suggestion.action) {
                    SuggestionAction.AUTO_PREFILL ->
                        "Catégorie pré-remplie: ${category.name} (${suggestion.confidencePercent}% de confiance)."
                    SuggestionAction.ASK_CONFIRMATION ->
                        "Suggestion: ${category.name} (${suggestion.confidencePercent}% de confiance)."
                    SuggestionAction.NO_GUESS -> null
                }
                if (hint != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (suggestion.action == SuggestionAction.ASK_CONFIRMATION) {
                            TextButton(
                                onClick = {
                                    selectedCategory = category
                                    userCategoryLocked = true
                                }
                            ) { Text("Appliquer") }
                        }
                    }
                }
            }

            // Merchant & Note
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FinoraTextField(
                    value = merchant,
                    onValueChange = {
                        merchant = it
                        onMerchantChanged?.invoke(it)
                    },
                    label = "Marchand",
                    placeholder = "Optionnel",
                    modifier = Modifier.weight(1f)
                )
                
                // Date Picker Trigger
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Date",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.FRENCH)),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
            
            FinoraTextField(
                value = note,
                onValueChange = { note = it },
                label = "Note",
                placeholder = "Optionnel",
                modifier = Modifier.fillMaxWidth()
            )

            FinoraTextField(
                value = selectedTimeText,
                onValueChange = { selectedTimeText = it },
                label = "Heure (HH:mm)",
                placeholder = "09:30",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.fillMaxWidth()
            )

            val amountValue = amount.toMoneyAmountOrNull()
            if (initialTransaction == null && onSaveTemplate != null) {
                FinoraTextField(
                    value = templateName,
                    onValueChange = { templateName = it },
                    label = "Nom du modèle",
                    placeholder = "Ex: Transport quotidien",
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val validAmount = amountValue ?: return@OutlinedButton
                        val autoName = templateName.ifBlank {
                            merchant.ifBlank { 
                                val catName = selectedCategory?.name ?: if (type == TransactionType.EXPENSE) "Dépense" else "Revenu"
                                "$catName ${validAmount.formatFcfa()}" 
                            }
                        }
                        onSaveTemplate(
                            autoName,
                            validAmount,
                            type,
                            selectedCategory?.id,
                            merchant.ifBlank { null },
                            note.ifBlank { null }
                        )
                    },
                    enabled = amountValue != null && amountValue > 0L,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enregistrer comme modèle")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val isValidAmount = amountValue != null && amountValue > 0L
            val parsedTime = runCatching { LocalTime.parse(selectedTimeText, timeFormatter) }.getOrNull()
            if (!isValidAmount && amount.isNotEmpty()) {
                Text(
                    text = "Montant invalide ou manquant",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            if (parsedTime == null) {
                Text(
                    text = "Heure invalide (HH:mm)",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            FinoraButton(
                onClick = {
                    amountValue?.let { a ->
                        if (a > 0L) {
                            val chosenTime = parsedTime ?: return@let
                            val ms = selectedDate.atTime(chosenTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                            onAdd(a, type, selectedCategory?.id, merchant.ifBlank { null }, note.ifBlank { null }, ms)
                        }
                    }
                },
                text = if (initialTransaction != null) "Modifier" else "Ajouter",
                enabled = isValidAmount && parsedTime != null
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        key(showDatePicker, selectedDate) {
            val datePickerState = rememberDatePickerState(
                initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            )
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        datePickerState.selectedDateMillis?.let { ms ->
                            selectedDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
                        }
                        showDatePicker = false
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annuler") } }
            ) { DatePicker(state = datePickerState) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkTransactionSheet(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var rawLines by remember { mutableStateOf("") }
    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = "Saisie groupée"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Format par ligne: montant;type;marchand;note;yyyy-MM-dd",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Exemple: 500;depense;Bus;Trajet matin;2026-02-22",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FinoraTextField(
                value = rawLines,
                onValueChange = { rawLines = it },
                label = "Lignes",
                placeholder = "Une transaction par ligne",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            )
            FinoraButton(
                onClick = { onSubmit(rawLines) },
                text = "Importer",
                enabled = rawLines.isNotBlank()
            )
        }
    }
}
