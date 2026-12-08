package com.finora.app.features.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatTimeFr
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.caption
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.negativeContainer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.Locale

private enum class Period { All, Month, Week }

/**
 * Opérations: day-grouped list, search, period filter, swipe to delete with undo, pinned
 * "Ajouter une opération". With [duplicatesOnly] it is the "Doublons possibles" review list.
 */
@Composable
fun TransactionsScreen(
    waveSuggestionId: Long? = null,
    transactionId: Long? = null,
    duplicatesOnly: Boolean = false,
    viewModel: TransactionsViewModel = hiltViewModel(),
    onNavigateToDetail: (Long) -> Unit = {},
    onNavigateBack: () -> Unit = {},
    /** Set by the detail screen: delete this id here so "Annuler" is offered. */
    pendingDeleteId: Long? = null,
    onPendingDeleteHandled: () -> Unit = {},
    flashMessage: String? = null,
    onFlashShown: () -> Unit = {},
) {
    val categories by viewModel.categories.collectAsState()
    val waveDraft by viewModel.waveSuggestionDraft.collectAsState()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Transaction?>(null) }
    var consumedRouteTransactionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbarHostState)

    LaunchedEffect(transactionId) {
        if (transactionId != null && consumedRouteTransactionId != transactionId) {
            editing = viewModel.getTransactionById(transactionId)
            consumedRouteTransactionId = transactionId
        }
    }
    LaunchedEffect(waveSuggestionId) { if (waveSuggestionId != null) viewModel.loadWaveSuggestion(waveSuggestionId) }
    LaunchedEffect(waveDraft) { if (waveDraft != null) showAdd = true }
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
            undo.show(this, "Opération supprimée", onUndo = { viewModel.undoDelete(tx) }, onExpire = { viewModel.clearUndo() })
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
        topBar = {
            if (duplicatesOnly) FinoraTopBar(title = "Doublons possibles", onBack = onNavigateBack)
            else FinoraTopBar(title = "Opérations")
        },
        bottomBar = {
            if (!duplicatesOnly) {
                FinoraButton(
                    onClick = { showAdd = true },
                    text = "Ajouter une opération",
                    leadingIcon = Icons.Rounded.Add,
                    modifier = Modifier.padding(FinoraSpacing.m),
                )
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding).fillMaxSize()
        if (duplicatesOnly) {
            DuplicatesList(viewModel, categories, onNavigateToDetail, modifier)
        } else {
            JournalList(viewModel, categories, onNavigateToDetail, modifier)
        }
    }

    AddTransactionFlow(
        viewModel = viewModel,
        showAdd = showAdd,
        onCloseAdd = { showAdd = false },
        snackbarHostState = snackbarHostState,
        editing = editing,
        onCloseEdit = { editing = null },
    )
}

@Composable
private fun JournalList(
    viewModel: TransactionsViewModel,
    categories: Map<Long, Category>,
    onOpen: (Long) -> Unit,
    modifier: Modifier,
) {
    val transactions = viewModel.transactions.collectAsLazyPagingItems()
    val query by viewModel.searchQuery.collectAsState()
    val pagingError by viewModel.pagingError.collectAsState()
    var period by rememberSaveable { mutableStateOf(Period.All) }
    val zone = remember { ZoneId.systemDefault() }

    LaunchedEffect(transactions.loadState) { viewModel.onPagingLoadStateChanged(transactions.loadState) }
    LaunchedEffect(period) {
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

    LazyColumn(modifier, contentPadding = PaddingValues(bottom = FinoraSpacing.l)) {
        item(key = "filters", contentType = "filters") {
            Column(
                Modifier.padding(horizontal = FinoraSpacing.m).padding(bottom = FinoraSpacing.s),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
            ) {
                FinoraTextField(
                    value = query,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = "Rechercher",
                    leadingIcon = Icons.Rounded.Search,
                    trailingIcon = if (query.isEmpty()) null else {
                        { FinoraIconButton(onClick = { viewModel.setSearchQuery("") }, icon = Icons.Rounded.Clear, contentDescription = "Effacer la recherche") }
                    },
                )
                ChoiceRow(
                    options = listOf(Period.All to "Tout", Period.Month to "Ce mois", Period.Week to "7 jours"),
                    selected = period,
                    onSelect = { period = it },
                )
            }
        }

        val refresh = transactions.loadState.refresh
        when {
            pagingError != null -> item(key = "error") {
                Row(Modifier.fillMaxWidth().padding(FinoraSpacing.m), verticalAlignment = Alignment.CenterVertically) {
                    Text(pagingError.orEmpty(), color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    FinoraTextButton("Réessayer", onClick = { viewModel.clearPagingError(); transactions.retry() })
                }
            }
            refresh is LoadState.Loading && transactions.itemCount == 0 -> item(key = "loading") { FinoraLoading() }
            refresh is LoadState.NotLoading && transactions.itemCount == 0 -> item(key = "empty") {
                if (query.isNotBlank() || period != Period.All) {
                    FinoraEmptyState(icon = Icons.Rounded.Search, title = "Aucun résultat")
                } else {
                    FinoraEmptyState(icon = Icons.AutoMirrored.Rounded.ReceiptLong, title = "Aucune opération")
                }
            }
            else -> items(
                count = transactions.itemCount,
                key = transactions.itemKey { it.id },
                contentType = { "tx" },
            ) { index ->
                val tx = transactions[index] ?: return@items
                val previous = if (index > 0) transactions.peek(index - 1) else null
                val day = tx.day(zone)
                Column {
                    if (previous == null || previous.day(zone) != day) DayHeader(day)
                    SwipeToDelete(onDelete = { viewModel.deleteTransaction(tx) }) {
                        TransactionRow(tx, categories[tx.categoryId], onOpen = { onOpen(tx.id) }, onDelete = { viewModel.deleteTransaction(tx) })
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicatesList(
    viewModel: TransactionsViewModel,
    categories: Map<Long, Category>,
    onOpen: (Long) -> Unit,
    modifier: Modifier,
) {
    val pairs by viewModel.duplicatePairs.collectAsState()
    if (pairs.isEmpty()) {
        FinoraEmptyState(icon = Icons.Rounded.Check, title = "Aucun doublon", modifier = modifier)
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = FinoraSpacing.l)) {
        items(pairs, key = { "${it.first.id}-${it.second.id}" }) { pair ->
            Column(Modifier.padding(bottom = FinoraSpacing.l)) {
                listOf(pair.first, pair.second).forEach { tx ->
                    SwipeToDelete(onDelete = { viewModel.deleteTransaction(tx) }) {
                        TransactionRow(tx, categories[tx.categoryId], onOpen = { onOpen(tx.id) }, onDelete = { viewModel.deleteTransaction(tx) }, showDate = true)
                    }
                }
                FinoraTextButton("Garder les deux", onClick = { viewModel.keepBoth(pair) }, modifier = Modifier.padding(horizontal = FinoraSpacing.m))
            }
        }
    }
}

private val DAY_FORMAT = DateTimeFormatterBuilder()
    .appendText(ChronoField.DAY_OF_WEEK)
    .appendLiteral(' ')
    .appendValue(ChronoField.DAY_OF_MONTH)
    .appendLiteral(' ')
    .appendText(ChronoField.MONTH_OF_YEAR)
    .toFormatter(Locale.FRENCH)

private fun Transaction.day(zone: ZoneId): LocalDate = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalDate()

@Composable
private fun DayHeader(day: LocalDate) {
    val today = LocalDate.now()
    val label = when {
        day == today -> "Aujourd'hui"
        day == today.minusDays(1) -> "Hier"
        day.year == today.year -> DAY_FORMAT.format(day).replaceFirstChar { it.uppercase() }
        else -> day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()
    }
    Text(
        label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FinoraSpacing.m)
            .padding(top = FinoraSpacing.l, bottom = FinoraSpacing.xs)
            .semantics { heading() },
    )
}

/** Swipe left to delete; the caller's snackbar offers "Annuler". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.EndToStart) { onDelete(); true } else false
    })
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.negativeContainer).padding(horizontal = FinoraSpacing.l),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.negative)
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.background)) { content() }
    }
}

/** Merchant (or category), muted category and time, signed amount. Delete is also an a11y action. */
@Composable
private fun TransactionRow(
    tx: Transaction,
    category: Category?,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    showDate: Boolean = false,
) {
    val income = tx.type == TransactionType.INCOME
    val title = tx.merchant?.takeIf { it.isNotBlank() } ?: category?.name ?: "Opération"
    val time = if (showDate) tx.occurredAt.formatDateFr() + ", " + tx.occurredAt.formatTimeFr() else tx.occurredAt.formatTimeFr()
    val meta = listOfNotNull(category?.name?.takeIf { it != title }, time).joinToString(" · ")
    FinoraRow(
        onClick = onOpen,
        modifier = Modifier.semantics { customActions = listOf(CustomAccessibilityAction("Supprimer") { onDelete(); true }) },
    ) {
        CategoryIcon(category?.icon, null, Modifier.size(32.dp))
        Column(Modifier.weight(1f).heightIn(min = FinoraSpacing.minTouch), verticalArrangement = Arrangement.Center) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, style = MaterialTheme.typography.caption, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        MoneyText(tx.amountPositive, tone = if (income) FinoraTone.Positive else FinoraTone.Negative)
    }
}
