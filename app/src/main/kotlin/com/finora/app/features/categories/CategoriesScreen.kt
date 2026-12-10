package com.finora.app.features.categories

import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import com.finora.app.core.ui.groupedItem
import com.finora.app.ui.theme.negative
import com.finora.app.core.ui.CharactersLeft
import com.finora.app.core.ui.ConfirmOnSave
import com.finora.app.core.ui.FinoraBottomAction
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraFormGroup
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.ui.InsetText
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.WarningText
import com.finora.app.core.ui.categoryIconLabel
import com.finora.app.core.ui.finoraFocus
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.domain.model.Category
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.FinoraDuration
import com.finora.app.ui.theme.FinoraRadius
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.pressScale
import com.finora.app.ui.theme.surfacePressed
import kotlinx.coroutines.delay

private const val ADD = "Ajouter une catégorie"
private const val DELETE = "Supprimer la catégorie"
private const val DEFAULT_ICON = "icons/other.png"

@Composable
fun CategoriesScreen(
    viewModel: CategoriesViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    ConfirmOnSave(viewModel.saveSignal)
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val pending by viewModel.pendingDeletion.collectAsStateWithLifecycle()
    val busy by viewModel.isBusy.collectAsStateWithLifecycle()
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    // The id survives rotation; the category is looked up from it.
    var editingCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingCategory = categories.firstOrNull { it.id == editingCategoryId }
    val snackbar = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbar)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CategoryEvent.Removed -> undo.showAndAwait(event.message, onUndo = { viewModel.undoRemoval(event.removal) })
                is CategoryEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }

    // The list has no loading flag: wait for the page transition before calling it empty,
    // so an empty state never flashes while Room answers.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(FinoraDuration.PAGE.toLong()); settled = true }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbar) },
        topBar = { FinoraTopBar(title = "Catégories", onBack = onNavigateBack) },
        bottomBar = { FinoraBottomAction(text = ADD, onClick = { showAddSheet = true }) },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(bottom = FinoraSpacing.xl)
        ) {
            if (categories.isNotEmpty()) {
                item(key = "count") {
                    Text(
                        if (categories.size == 1) "1 catégorie" else "${categories.size} catégories",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = FinoraSpacing.gutter, end = FinoraSpacing.gutter, top = FinoraSpacing.m, bottom = FinoraSpacing.xs),
                    )
                }
            } else if (settled) {
                item(key = "empty") {
                    FinoraEmptyState(accent = 1, icon = Icons.AutoMirrored.Rounded.Label, title = "Aucune catégorie pour l'instant", modifier = Modifier.fillParentMaxHeight(0.7f))
                }
            }
            itemsIndexed(items = categories, key = { _, it -> it.id }) { index, category ->
                Box(Modifier.groupedItem(index, categories.lastIndex)) {
                FinoraRow(
                    onClick = { editingCategoryId = category.id },
                    onClickLabel = "Modifier",
                    showDivider = index != categories.lastIndex,
                ) {
                    com.finora.app.core.ui.CategoryTile(category.id, category.icon)
                    Text(
                        category.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // Rows open the editor: say so, like every other tappable list.
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                }
            }
        }
    }

    val takenNames = categories.map { it.name.trim().lowercase() }

    if (showAddSheet) {
        CategoryFormSheet(
            takenNames = takenNames,
            onDismiss = { showAddSheet = false },
            onConfirm = { name, icon ->
                viewModel.addCategory(name, icon)
                showAddSheet = false
            }
        )
    }

    editingCategory?.let { category ->
        CategoryFormSheet(
            initialCategory = category,
            takenNames = takenNames - category.name.trim().lowercase(),
            onDismiss = { editingCategoryId = null },
            onConfirm = { name, icon ->
                viewModel.updateCategory(category.copy(name = name, icon = icon))
                editingCategoryId = null
            },
            onDelete = {
                viewModel.requestDelete(category)
                editingCategoryId = null
            }
        )
    }

    pending?.let { preview ->
        CategoryDeleteSheet(
            preview = preview,
            targets = categories.filter { it.id != preview.category.id },
            busy = busy,
            onCancel = viewModel::cancelDelete,
            onDelete = { target -> viewModel.deleteCategory(preview.category, target?.id) }
        )
    }
}

/**
 * Delete step: says how many operations move, lets the user pick where (merge). With no
 * choice they go to the default category.
 */
@Composable
private fun CategoryDeleteSheet(
    preview: CategoryDeletionPreview,
    targets: List<Category>,
    busy: Boolean,
    onCancel: () -> Unit,
    onDelete: (Category?) -> Unit
) {
    var target by remember(preview.category.id) { mutableStateOf<Category?>(null) }
    GuardedBottomSheet(isDirty = false, onDismiss = onCancel, title = "Supprimer « ${preview.category.name} » ?".frTypo()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l)
        ) {
            if (preview.isProtected) {
                InsetText("« ${preview.category.name} » est la catégorie par défaut : elle ne peut pas être supprimée.".frTypo())
            } else {
                if (preview.affectedTransactions > 0) {
                    val n = preview.affectedTransactions
                    // Plural agreement, and where they go when nothing is picked.
                    WarningText(
                        (if (n == 1) "1 opération sera déplacée" else "$n opérations seront déplacées") +
                            if (target == null) ". Sans choix, elles iront dans la catégorie par défaut." else "."
                    )
                    RadioGroup(
                        options = targets,
                        selected = target,
                        onSelect = { target = it },
                        optionLabel = { it.name },
                        legend = "Déplacer vers…"
                    )
                }
                FinoraButton(
                    onClick = { onDelete(target) },
                    text = DELETE,
                    loading = busy,
                    variant = FinoraButtonVariant.Warning
                )
            }
            FinoraTextButton(
                text = "Annuler",
                onClick = onCancel,
                enabled = !busy,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
fun CategoryFormSheet(
    initialCategory: Category? = null,
    takenNames: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by rememberSaveable { mutableStateOf(initialCategory?.name ?: "") }
    var selectedIcon by rememberSaveable { mutableStateOf(initialCategory?.icon ?: DEFAULT_ICON) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberFinoraHaptics()
    val focusManager = LocalFocusManager.current
    val error = when {
        !submitted -> null
        name.isBlank() -> "Entrez un nom"
        name.trim().lowercase() in takenNames -> "Une catégorie porte déjà ce nom"
        else -> null
    }

    val availableIcons = listOf(
        "icons/beauty.png", "icons/bills.png", "icons/bonus.png", "icons/business.png",
        "icons/charity.png", "icons/clothing.png", "icons/education.png", "icons/entertainment.png",
        "icons/family.png", "icons/fitness.png", "icons/food.png", "icons/freelance.png",
        "icons/gift.png", "icons/groceries.png", "icons/health.png", "icons/insurance.png",
        "icons/investment.png", "icons/maintenance.png", "icons/other.png", "icons/pets.png",
        "icons/refund.png", "icons/rental.png", "icons/rent.png", "icons/restaurant.png",
        "icons/salary.png", "icons/shopping.png", "icons/subscriptions.png", "icons/tech.png",
        "icons/transport.png", "icons/travel.png", "icons/utilities.png"
    )

    GuardedBottomSheet(
        isDirty = name != (initialCategory?.name ?: "") || selectedIcon != (initialCategory?.icon ?: DEFAULT_ICON),
        onDismiss = onDismiss,
        title = if (initialCategory != null) "Modifier la catégorie" else "Nouvelle catégorie"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l)) {
            Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                FinoraTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = "Nom",
                    error = error,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth()
                )
                CharactersLeft(name.length, 40)
            }

            FinoraFormGroup(label = "Icône", hint = "Choisie : ${categoryIconLabel(selectedIcon)}".frTypo()) {
                // The category's own icon first, so the current choice is in view without
                // scrolling the grid (order fixed when the sheet opens, not on every tap).
                val ordered = remember(availableIcons) {
                    val own = initialCategory?.icon
                    if (own != null && own in availableIcons) listOf(own) + (availableIcons - own) else availableIcons
                }
                IconPicker(
                    icons = ordered,
                    selected = selectedIcon,
                    onSelect = { selectedIcon = it; haptics.tick() },
                )
            }

            FinoraButton(
                onClick = {
                    submitted = true
                    if (name.isNotBlank() && name.trim().lowercase() !in takenNames) {
                        onConfirm(name.trim(), selectedIcon)
                    } else {
                        haptics.reject()
                    }
                },
                text = if (initialCategory != null) "Enregistrer les modifications" else ADD
            )

            // Destructive, quiet and last: the delete sheet that follows explains and confirms.
            if (onDelete != null) {
                FinoraTextButton(
                    text = DELETE,
                    onClick = onDelete,
                    color = MaterialTheme.colorScheme.negative,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

/**
 * Icon grid (radio group). Selected tile: sage fill, 2dp primary ring and a check badge, so the
 * choice reads without colour. Every tile is a 48dp+ target named in French for TalkBack.
 */
@Composable
private fun IconPicker(icons: List<String>, selected: String, onSelect: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    LazyVerticalGrid(
        columns = GridCells.Adaptive(52.dp),
        modifier = Modifier.heightIn(max = 232.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s)
    ) {
        items(icons, key = { it }) { iconPath ->
            val isSelected = selected == iconPath
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val fill = when {
                isSelected -> cs.primaryContainer
                pressed -> cs.surfacePressed
                else -> cs.surfaceVariant
            }
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .pressScale(interaction)
                    .finoraFocus(cornerRadius = FinoraRadius.s)
                    .background(fill, FinoraShapes.tag)
                    .then(if (isSelected) Modifier.border(FinoraBorder.input, cs.primary, FinoraShapes.tag) else Modifier)
                    .selectable(
                        selected = isSelected,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.RadioButton,
                    ) { if (!isSelected) onSelect(iconPath) }
                    .semantics { contentDescription = categoryIconLabel(iconPath) },
                contentAlignment = Alignment.Center
            ) {
                CategoryIcon(iconPath = iconPath, modifier = Modifier.size(28.dp))
                if (isSelected) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(FinoraSpacing.xs)
                            .size(16.dp)
                            .background(cs.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(12.dp))
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun IconPickerPreview() = FinoraTheme {
    Column(Modifier.padding(FinoraSpacing.gutter)) {
        IconPicker(listOf("icons/food.png", "icons/rent.png", "icons/transport.png", "icons/health.png", "icons/other.png"), "icons/rent.png") {}
    }
}
