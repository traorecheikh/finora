package com.finora.app.features.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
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
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.domain.model.Category
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.surfacePressed

private const val ADD = "Ajouter une catégorie"
private const val DELETE = "Supprimer la catégorie"
private const val DEFAULT_ICON = "icons/other.png"

@Composable
fun CategoriesScreen(
    viewModel: CategoriesViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val pending by viewModel.pendingDeletion.collectAsStateWithLifecycle()
    val busy by viewModel.isBusy.collectAsStateWithLifecycle()
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { FinoraSnackbarHost(snackbar) },
        topBar = { FinoraTopBar(title = "Catégories", onBack = onNavigateBack) }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(bottom = FinoraSpacing.xl)
        ) {
            item(key = "add") {
                Box(Modifier.padding(FinoraSpacing.m)) {
                    FinoraButton(onClick = { showAddSheet = true }, text = ADD)
                }
            }
            items(items = categories, key = { it.id }) { category ->
                FinoraRow(onClick = { editingCategory = category }, onClickLabel = "Modifier") {
                    CategoryIcon(iconPath = category.icon, modifier = Modifier.size(24.dp))
                    Text(
                        category.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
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
            onDismiss = { editingCategory = null },
            onConfirm = { name, icon ->
                viewModel.updateCategory(category.copy(name = name, icon = icon))
                editingCategory = null
            },
            onDelete = {
                viewModel.requestDelete(category)
                editingCategory = null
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
    GuardedBottomSheet(isDirty = false, onDismiss = onCancel, title = "Supprimer « ${preview.category.name} » ?") {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l)
        ) {
            if (preview.isProtected) {
                InsetText("Catégorie non supprimable")
            } else {
                if (preview.affectedTransactions > 0) {
                    WarningText("${preview.affectedTransactions} opérations seront déplacées")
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
                    enabled = !busy,
                    variant = FinoraButtonVariant.Warning
                )
            }
            FinoraTextButton(text = "Annuler", onClick = onCancel)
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
    val error = when {
        !submitted -> null
        name.isBlank() -> "Entrez un nom"
        name.trim().lowercase() in takenNames -> "Nom déjà utilisé"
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
        title = if (initialCategory != null) "Modifier" else ADD
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l)) {
            FinoraTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = "Nom",
                error = error,
                modifier = Modifier.fillMaxWidth()
            )

            FinoraFormGroup(label = "Icône", hint = categoryIconLabel(selectedIcon)) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(48.dp),
                    modifier = Modifier.heightIn(max = 220.dp),
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)
                ) {
                    items(availableIcons) { iconPath ->
                        val isSelected = selectedIcon == iconPath
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .finoraFocus()
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.surfacePressed else Color.Transparent,
                                    FinoraShapes.small
                                )
                                .then(
                                    if (isSelected) Modifier.border(FinoraBorder.input, MaterialTheme.colorScheme.onSurface, FinoraShapes.small)
                                    else Modifier
                                )
                                .selectable(selected = isSelected, role = Role.RadioButton) { selectedIcon = iconPath }
                                .semantics { contentDescription = categoryIconLabel(iconPath) },
                            contentAlignment = Alignment.Center
                        ) {
                            CategoryIcon(iconPath = iconPath, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }

            FinoraButton(
                onClick = {
                    submitted = true
                    if (name.isNotBlank() && name.trim().lowercase() !in takenNames) onConfirm(name.trim(), selectedIcon)
                },
                text = if (initialCategory != null) "Enregistrer" else ADD
            )

            if (onDelete != null) {
                FinoraButton(onClick = onDelete, text = DELETE, variant = FinoraButtonVariant.Warning)
            }
        }
    }
}
