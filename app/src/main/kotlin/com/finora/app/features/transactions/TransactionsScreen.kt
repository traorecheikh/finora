package com.finora.app.features.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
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
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraRed
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel = hiltViewModel()
) {
    val transactions by viewModel.transactions.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    var showAddSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }
    var duplicatePending by remember { mutableStateOf<Pair<Transaction, Transaction>?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.event.collectLatest { event ->
            when (event) {
                is TransactionEvent.DuplicateDetected ->
                    duplicatePending = event.pending to event.existing
                is TransactionEvent.Message ->
                    snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = FinoraBlue,
                contentColor = Color.White
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Ajouter")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            Text(
                text = "Transactions",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp)
            )

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text("Rechercher transactions, marchands, notes…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Effacer")
                        }
                    }
                }
            )

            if (transactions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Aucune transaction", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(transactions, key = { it.id }) { transaction ->
                        TransactionCard(
                            transaction = transaction,
                            category = categories[transaction.categoryId],
                            onEdit = { editingTransaction = it },
                            onDelete = { viewModel.deleteTransaction(transaction) }
                        )
                    }
                }
            }
        }

        // Add dialog
        if (showAddSheet) {
            AddTransactionDialog(
                categories = categories.values.toList(),
                onDismiss = { showAddSheet = false },
                onAdd = { amount, type, categoryId, merchant, note, date ->
                    viewModel.addTransaction(amount, type, categoryId, merchant, note, date)
                    showAddSheet = false
                }
            )
        }

        // Edit dialog
        editingTransaction?.let { tx ->
            AddTransactionDialog(
                categories = categories.values.toList(),
                initialTransaction = tx,
                onDismiss = { editingTransaction = null },
                onAdd = { amount, type, categoryId, merchant, note, date ->
                    viewModel.updateTransaction(tx.copy(
                        amountPositive = amount, type = type, categoryId = categoryId,
                        merchant = merchant, note = note, occurredAt = date
                    ))
                    editingTransaction = null
                }
            )
        }

        // Duplicate proposal dialog
        duplicatePending?.let { (pending, existing) ->
            AlertDialog(
                onDismissRequest = { duplicatePending = null },
                title = { Text("Transaction similaire détectée") },
                text = { Text("Une transaction de ${existing.amountPositive.formatFcfa()} existe déjà à cette date. Voulez-vous quand même l'enregistrer ?") },
                confirmButton = {
                    Button(onClick = {
                        viewModel.forceSaveTransaction(pending)
                        duplicatePending = null
                    }) { Text("Enregistrer quand même") }
                },
                dismissButton = {
                    TextButton(onClick = { duplicatePending = null }) { Text("Annuler") }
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
    val dateFormat = SimpleDateFormat("dd MMM", Locale.getDefault())
    val amountColor = if (transaction.type == TransactionType.INCOME) FinoraGreen else FinoraRed

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Supprimer",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionDialog(
    categories: List<Category>,
    initialTransaction: Transaction? = null,
    onDismiss: () -> Unit,
    onAdd: (amount: Double, type: TransactionType, categoryId: Long, merchant: String?, note: String?, occurredAt: Long) -> Unit
) {
    var amount by remember(initialTransaction) { mutableStateOf(initialTransaction?.amountPositive?.toString() ?: "") }
    var type by remember(initialTransaction) { mutableStateOf(initialTransaction?.type ?: TransactionType.EXPENSE) }
    var merchant by remember(initialTransaction) { mutableStateOf(initialTransaction?.merchant ?: "") }
    var note by remember(initialTransaction) { mutableStateOf(initialTransaction?.note ?: "") }
    var selectedDate by remember(initialTransaction) {
        mutableStateOf(
            if (initialTransaction != null)
                java.time.Instant.ofEpochMilli(initialTransaction.occurredAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            else java.time.LocalDate.now()
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var selectedCategory by remember(categories, initialTransaction) {
        mutableStateOf(
            if (initialTransaction != null) categories.firstOrNull { it.id == initialTransaction.categoryId }
            else categories.firstOrNull()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTransaction != null) "Modifier la transaction" else "Ajouter une transaction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Montant") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = type == TransactionType.EXPENSE, onClick = { type = TransactionType.EXPENSE })
                    Text("Dépense", modifier = Modifier.padding(end = 16.dp))
                    RadioButton(selected = type == TransactionType.INCOME, onClick = { type = TransactionType.INCOME })
                    Text("Revenu")
                }
                ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                    OutlinedTextField(
                        value = selectedCategory?.name ?: "Sans catégorie",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Catégorie") },
                        leadingIcon = {
                            CategoryIcon(iconPath = selectedCategory?.icon, modifier = Modifier.size(24.dp))
                        },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                leadingIcon = { CategoryIcon(iconPath = cat.icon, modifier = Modifier.size(20.dp)) },
                                text = { Text(cat.name) },
                                onClick = { selectedCategory = cat; categoryExpanded = false }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = merchant, onValueChange = { merchant = it },
                    label = { Text("Marchand (optionnel)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("Note (optionnel)") },
                    modifier = Modifier.fillMaxWidth()
                )
                // Date row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable { showDatePicker = true }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Date", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    amount.toDoubleOrNull()?.let { a ->
                        if (a > 0) {
                            val ms = selectedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                            onAdd(a, type, selectedCategory?.id ?: 1L, merchant.ifBlank { null }, note.ifBlank { null }, ms)
                        }
                    }
                },
                enabled = amount.toDoubleOrNull()?.let { it > 0 } == true
            ) {
                Text(if (initialTransaction != null) "Modifier" else "Ajouter")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { ms ->
                        selectedDate = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annuler") } }
        ) { DatePicker(state = datePickerState) }
    }
}
