package com.finora.app.features.transactions

import com.finora.app.core.ui.formatTimeOrNullFr
import com.finora.app.ui.theme.card
import com.finora.app.core.ui.groupedItem
import com.finora.app.core.ui.FinoraBottomAction
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.tooling.preview.Preview
import com.finora.app.core.ui.FinoraSearchField
import com.finora.app.core.ui.FinoraSegmented
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.accent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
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
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTextButton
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
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.negativeContainer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.Locale

private enum class Period(val label: String) { All("Tout"), Month("Ce mois"), Week("7 jours") }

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
    // The id survives rotation; the row is reloaded from it, so an open edit is never lost.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<Transaction?>(null) }
    LaunchedEffect(editingId) {
        if (editingId != null && editing?.id != editingId) editing = viewModel.getTransactionById(editingId!!)
    }
    LaunchedEffect(editing?.id) { editingId = editing?.id }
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
            undo.show(this, tx.merchant?.trim()?.takeIf { it.isNotEmpty() }?.let { "« $it » supprimée".frTypo() } ?: "Opération supprimée", onUndo = { viewModel.undoDelete(tx) }, onExpire = { viewModel.clearUndo() })
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
        topBar = {
            if (duplicatesOnly) {
                FinoraTopBar(title = "Doublons possibles", onBack = onNavigateBack)
            } else {
                // Tab root: editorial large title, aligned with Accueil's header.
                Text(
                    "Opérations",
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FinoraSpacing.gutter)
                        .padding(top = FinoraSpacing.l, bottom = FinoraSpacing.m)
                        .semantics { heading() },
                )
            }
        },
        bottomBar = {
            if (!duplicatesOnly) {
                FinoraBottomAction(text = "Ajouter une opération", onClick = { showAdd = true })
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
    val focusManager = LocalFocusManager.current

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

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    com.finora.app.core.ui.ScrollToTopOnTabReselect(listState)
    // Scrolling the results puts the keyboard away, so the list gets the whole screen.
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) focusManager.clearFocus() }
    // Back clears an active search first, instead of leaving the tab with a hidden filter.
    androidx.activity.compose.BackHandler(enabled = query.isNotBlank()) {
        viewModel.setSearchQuery("")
        focusManager.clearFocus()
    }
    LazyColumn(modifier, state = listState, contentPadding = PaddingValues(bottom = FinoraSpacing.xl)) {
        item(key = "filters", contentType = "filters") {
            Column(
                Modifier.padding(horizontal = FinoraSpacing.gutter).padding(bottom = FinoraSpacing.s),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
            ) {
                FinoraSearchField(
                    value = query,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = "Nom, catégorie ou note",
                    label = "Rechercher une opération",
                    onSearch = { focusManager.clearFocus() },
                )
                FinoraSegmented(
                    options = Period.entries,
                    selected = period,
                    onSelect = { period = it },
                    label = { it.label },
                )
            }
        }

        val refresh = transactions.loadState.refresh
        when {
            pagingError != null -> item(key = "error") {
                // Icon + words + action: the problem is never signalled by colour alone.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.m),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                    Text(
                        pagingError.orEmpty().frTypo(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    FinoraTextButton("Réessayer", onClick = { viewModel.clearPagingError(); transactions.retry() })
                }
            }
            refresh is LoadState.Loading && transactions.itemCount == 0 -> item(key = "loading") { FinoraLoading() }
            refresh is LoadState.NotLoading && transactions.itemCount == 0 -> item(key = "empty") {
                if (query.isNotBlank() || period != Period.All) {
                    FinoraEmptyState(
                        icon = Icons.Rounded.SearchOff,
                        // Repeat what they typed: it shows we searched for exactly that.
                        title = if (query.isNotBlank()) "Aucun résultat pour « ${query.trim()} »".frTypo() else "Aucun résultat sur cette période",
                        // Name the second filter too: a search can miss only because of the period.
                        body = if (query.isNotBlank() && period != Period.All) "Recherche limitée à : ${period.label.lowercase()}.".frTypo() else null,
                        // Name what the button clears.
                        actionLabel = when {
                            query.isNotBlank() && period != Period.All -> "Effacer les filtres"
                            query.isNotBlank() -> "Effacer la recherche"
                            else -> "Voir toutes les opérations"
                        },
                        onAction = { viewModel.setSearchQuery(""); period = Period.All },
                        modifier = Modifier.fillParentMaxHeight(0.7f),
                    )
                } else {
                    FinoraEmptyState(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "Aucune opération pour l'instant",
                        body = "Touchez « Ajouter une opération » en bas de l'écran pour commencer.".frTypo(),
                        // Fills what is left under the filters, so it sits low, near the button it points to.
                        modifier = Modifier.fillParentMaxHeight(0.7f),
                    )
                }
            }
            else -> {
                if (query.isNotBlank()) item(key = "count") {
                    val n = transactions.itemCount
                    // Pages load 50 at a time: until the end is reached, the honest figure is "more than".
                    val complete = transactions.loadState.append.endOfPaginationReached
                    // How many matched, read out by TalkBack as the list changes.
                    Text(
                        when {
                            !complete -> "Plus de $n résultats"
                            n == 1 -> "1 résultat"
                            else -> "$n résultats"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.xs)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                items(
                count = transactions.itemCount,
                key = transactions.itemKey { it.id },
                contentType = { "tx" },
            ) { index ->
                val tx = transactions[index] ?: return@items
                val previous = if (index > 0) transactions.peek(index - 1) else null
                val day = tx.day(zone)
                val next = if (index < transactions.itemCount - 1) transactions.peek(index + 1) else null
                // A new or deleted operation slides its neighbours into place instead of jumping.
                Column(Modifier.animateItem()) {
                    if (previous == null || previous.day(zone) != day) {
                        // The day's net sits on the header, except while searching (it would not
                        // match the filtered rows below).
                        val net = if (query.isBlank()) viewModel.dayNet(day).collectAsState().value else null
                        DayHeader(day, net)
                    }
                    // Each day is one card, like every other list in the app.
                    val firstOfDay = previous == null || previous.day(zone) != day
                    val lastOfDay = next == null || next.day(zone) != day
                    androidx.compose.foundation.layout.Box(Modifier.groupedItem(firstOfDay, lastOfDay)) {
                        SwipeToDelete(onDelete = { viewModel.deleteTransaction(tx) }) {
                            TransactionRow(
                                tx,
                                categories[tx.categoryId],
                                onOpen = { onOpen(tx.id) },
                                onDelete = { viewModel.deleteTransaction(tx) },
                                // The last row of a day has no separator: the card ends there.
                                showDivider = !lastOfDay,
                            )
                        }
                    }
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
        FinoraEmptyState(icon = Icons.Rounded.Check, title = "Aucun doublon à vérifier", modifier = modifier)
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = FinoraSpacing.xl)) {
        item(key = "intro", contentType = "intro") {
            Text(
                "Même montant, même nom, à quelques minutes d'intervalle. Supprimez celle en trop (glissez vers la gauche) ou gardez les deux.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = FinoraSpacing.gutter).padding(bottom = FinoraSpacing.s),
            )
        }
        itemsIndexed(pairs, key = { _, it -> "${it.first.id}-${it.second.id}" }, contentType = { _, _ -> "pair" }) { i, pair ->
            Column(Modifier.padding(top = if (i == 0) FinoraSpacing.s else FinoraSpacing.l)) {
                Text(
                    "Paire ${i + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = FinoraSpacing.gutter).semantics { heading() },
                )
                listOf(pair.first, pair.second).forEachIndexed { j, tx ->
                    SwipeToDelete(onDelete = { viewModel.deleteTransaction(tx) }) {
                        TransactionRow(
                            tx,
                            categories[tx.categoryId],
                            onOpen = { onOpen(tx.id) },
                            onDelete = { viewModel.deleteTransaction(tx) },
                            showDate = true,
                            showDivider = j == 0,
                        )
                    }
                }
                FinoraTextButton("Garder les deux", onClick = { viewModel.keepBoth(pair) }, modifier = Modifier.padding(horizontal = FinoraSpacing.gutter - FinoraSpacing.xs))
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
private fun DayHeader(day: LocalDate, net: Long? = null) {
    val today = LocalDate.now()
    val label = when {
        day == today -> "Aujourd'hui"
        day == today.minusDays(1) -> "Hier"
        day.year == today.year -> DAY_FORMAT.format(day).replaceFirstChar { it.uppercase() }
        else -> day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = FinoraSpacing.gutter)
            .padding(top = FinoraSpacing.l, bottom = FinoraSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (net != null && net != 0L) {
            // Quiet, same colour as the label: a summary, not a second row of amounts.
            MoneyText(
                kotlin.math.abs(net),
                tone = if (net > 0) FinoraTone.Positive else FinoraTone.Negative,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Swipe left to delete; the caller's snackbar offers "Annuler". The red tray is inset and
 * rounded like the row's pressed tone, says "Supprimer" in words, and gives one haptic tick
 * when the swipe passes the point of no return (and again if the finger backs off).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val haptics = rememberFinoraHaptics()
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.EndToStart) { onDelete(); true } else false
    })
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(state.targetValue) {
        val nowArmed = state.targetValue == SwipeToDismissBoxValue.EndToStart
        if (nowArmed != armed) { haptics.tick(); armed = nowArmed }
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val cs = MaterialTheme.colorScheme
            Row(
                Modifier
                    .fillMaxSize()
                    // Fills the row edge to edge; the day card's clip rounds the corners.
                    .background(cs.negativeContainer)
                    .padding(horizontal = FinoraSpacing.card),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Supprimer", style = MaterialTheme.typography.labelLarge, color = cs.negative)
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = cs.negative)
            }
        },
    ) {
        // The row is opaque in the card's colour so the red only shows where it has slid away.
        Box(Modifier.background(MaterialTheme.colorScheme.card)) { content() }
    }
}

/**
 * Category tile, merchant (or category) on one line with an ellipsis, muted category and time,
 * signed tabular amount. Delete is also offered as a TalkBack action.
 */
@Composable
private fun TransactionRow(
    tx: Transaction,
    category: Category?,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    showDate: Boolean = false,
    showDivider: Boolean = true,
) {
    val income = tx.type == TransactionType.INCOME
    val title = transactionTitle(tx, category)
    // Date-only entries (recurring, imports) have no time to show: never a fake "00:00".
    val clock = tx.occurredAt.formatTimeOrNullFr()
    val time = if (showDate) listOfNotNull(tx.occurredAt.formatDateFr(), clock).joinToString(", ") else clock
    val meta = listOfNotNull(category?.name?.takeIf { it != title }, time).joinToString(" · ")
    FinoraRow(
        onClick = onOpen,
        onClickLabel = "Ouvrir",
        showDivider = showDivider,
        modifier = Modifier.semantics { customActions = listOf(CustomAccessibilityAction("Supprimer") { onDelete(); true }) },
    ) {
        com.finora.app.core.ui.CategoryTile(category?.id, category?.icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        MoneyText(tx.amountPositive, style = MaterialTheme.typography.titleSmall, tone = if (income) FinoraTone.Positive else FinoraTone.Negative)
    }
}

/**
 * One naming rule for an operation, on every screen: its name, else the first line of its note,
 * else its category, else which way the money went. Never a vague "Opération".
 */
fun transactionTitle(tx: Transaction, category: Category?): String =
    tx.merchant?.takeIf { it.isNotBlank() }
        // Older recurring entries were noted "Auto: Salaire": show just the name.
        ?: tx.note?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()?.removePrefix("Auto: ")
        ?: category?.name
        ?: if (tx.type == TransactionType.INCOME) "Revenu" else "Dépense"

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun TransactionRowPreview() = FinoraTheme {
    Column {
        DayHeader(LocalDate.now())
        TransactionRow(
            Transaction(id = 1, occurredAt = System.currentTimeMillis(), amountPositive = 12_500, type = TransactionType.EXPENSE, categoryId = 1, merchant = "Supermarché Auchan Sacré-Cœur, Dakar Plateau"),
            null, onOpen = {}, onDelete = {},
        )
        TransactionRow(
            Transaction(id = 2, occurredAt = System.currentTimeMillis(), amountPositive = 350_000, type = TransactionType.INCOME, categoryId = 2, merchant = "Salaire"),
            null, onOpen = {}, onDelete = {}, showDivider = false,
        )
    }
}
