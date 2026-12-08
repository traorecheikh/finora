package com.finora.app.features.categories

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.domain.model.Category
import kotlinx.coroutines.delay
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private const val NEW_CATEGORY = "Nouvelle catégorie"
private const val DELETE = "Supprimer"
private const val CANCEL = "Annuler"
private const val MERGE = "Fusionner avec…"

@OptIn(ExperimentalMaterial3Api::class)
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
    var mergeSource by remember { mutableStateOf<Category?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val undo = com.finora.app.core.ui.rememberUndoSnackbar(snackbar)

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
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            com.finora.app.core.ui.FinoraTopBar(title = "Catégories", onBack = onNavigateBack) {
                IconButton(onClick = { showAddSheet = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = NEW_CATEGORY)
                }
            }
        }
    ) { paddingValues ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items = categories, key = { it.id }) { category ->
                CategoryGridItem(category, onClick = { editingCategory = category })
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
        AlertDialog(
            onDismissRequest = viewModel::cancelDelete,
            title = { Text("$DELETE « ${preview.category.name} » ?") },
            text = {
                Text(
                    if (preview.isProtected) "Non supprimable"
                    else "${preview.affectedTransactions} transactions concernées"
                )
            },
            confirmButton = {
                if (!preview.isProtected) {
                    Row {
                        TextButton(
                            onClick = { mergeSource = preview.category; viewModel.cancelDelete() },
                            enabled = !busy
                        ) { Text(MERGE) }
                        TextButton(onClick = { viewModel.deleteCategory(preview.category) }, enabled = !busy) {
                            Text(DELETE, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = viewModel::cancelDelete) { Text(CANCEL) } }
        )
    }

    mergeSource?.let { source ->
        AlertDialog(
            onDismissRequest = { mergeSource = null },
            title = { Text(MERGE) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(categories.filter { it.id != source.id }, key = { it.id }) { target ->
                        ListItem(
                            headlineContent = { Text(target.name) },
                            leadingContent = { CategoryIcon(iconPath = target.icon, modifier = Modifier.size(24.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp).clickable(enabled = !busy) {
                                viewModel.mergeCategories(source.id, target.id)
                                mergeSource = null
                            }
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { mergeSource = null }) { Text(CANCEL) } }
        )
    }
}

@Composable
fun CategoryGridItem(category: Category, onClick: () -> Unit) {
    val scale = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((category.id % 10) * 50L)
        scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
    }

    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(8.dp).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                CategoryIcon(iconPath = category.icon, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = category.name,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryFormSheet(
    initialCategory: Category? = null,
    takenNames: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by rememberSaveable { mutableStateOf(initialCategory?.name ?: "") }
    var selectedIcon by rememberSaveable { mutableStateOf(initialCategory?.icon ?: "icons/other.png") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val iconLabel = "Icône"
    val error = when {
        !submitted -> null
        name.isBlank() -> "Requis"
        name.trim().lowercase() in takenNames -> "Déjà utilisé"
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

    com.finora.app.core.ui.GuardedBottomSheet(
        isDirty = name != (initialCategory?.name ?: "") || selectedIcon != (initialCategory?.icon ?: "icons/other.png"),
        onDismiss = onDismiss,
        title = if (initialCategory != null) "Modifier" else NEW_CATEGORY
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FinoraTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = "Nom",
                modifier = Modifier.fillMaxWidth()
            )
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

            Text(iconLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(48.dp),
                modifier = Modifier.heightIn(max = 220.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(availableIcons) { index, iconPath ->
                    val isSelected = selectedIcon == iconPath
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent)
                            .selectable(selected = isSelected, role = Role.RadioButton) { selectedIcon = iconPath }
                            .semantics { contentDescription = "$iconLabel ${index + 1}" },
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryIcon(iconPath = iconPath, modifier = Modifier.size(24.dp))
                    }
                }
            }

            FinoraButton(
                onClick = {
                    submitted = true
                    if (name.isNotBlank() && name.trim().lowercase() !in takenNames) onConfirm(name.trim(), selectedIcon)
                },
                text = if (initialCategory != null) "Enregistrer" else "Créer"
            )

            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.negative)
                ) { Text(DELETE) }
            }
        }
    }
}
