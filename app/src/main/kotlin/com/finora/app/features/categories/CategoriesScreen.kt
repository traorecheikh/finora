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
import com.finora.app.core.ui.CategoryIcon
import com.finora.app.core.ui.FinoraBottomSheet
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.domain.model.Category
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraRed
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    viewModel: CategoriesViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val categories by viewModel.categories.collectAsState()
    var showAddSheet by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Configuration des Catégories", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = { showAddSheet = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nouvelle Catégorie", tint = FinoraBlue)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { paddingValues ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = categories,
                key = { it.id }
            ) { category ->
                CategoryGridItem(category, onClick = { editingCategory = category })
            }
        }
    }

    if (showAddSheet) {
        CategoryFormSheet(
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
            onDismiss = { editingCategory = null },
            onConfirm = { name, icon ->
                viewModel.updateCategory(category.copy(name = name, icon = icon))
                editingCategory = null
            },
            onDelete = {
                viewModel.deleteCategory(category)
                editingCategory = null
            }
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
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember(initialCategory) { mutableStateOf(initialCategory?.name ?: "") }
    var selectedIcon by remember(initialCategory) { mutableStateOf(initialCategory?.icon ?: "icons/other.png") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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

    FinoraBottomSheet(
        onDismissRequest = onDismiss,
        title = if (initialCategory != null) "Modifier Catégorie" else "Nouvelle Catégorie"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FinoraTextField(
                value = name,
                onValueChange = { name = it },
                label = "Nom de la catégorie",
                placeholder = "Ex: Café, Jeux Vidéo...",
                modifier = Modifier.fillMaxWidth()
            )

            Text("Icône", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                modifier = Modifier.height(200.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(availableIcons) { iconPath ->
                    val isSelected = selectedIcon == iconPath
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(if (isSelected) FinoraBlue.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { selectedIcon = iconPath }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryIcon(iconPath = iconPath, modifier = Modifier.size(24.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            FinoraButton(
                onClick = { onConfirm(name, selectedIcon) },
                text = if (initialCategory != null) "Mettre à jour" else "Créer la catégorie",
                enabled = name.isNotBlank()
            )

            if (onDelete != null) {
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = FinoraRed)
                ) {
                    Text("Supprimer la catégorie")
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Supprimer cette catégorie ?") },
            text = { Text("Toutes les transactions associées seront déplacées vers la catégorie par défaut.") },
            confirmButton = {
                TextButton(onClick = { onDelete?.invoke(); showDeleteConfirm = false }) { 
                    Text("Supprimer", color = FinoraRed) 
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Annuler") }
            }
        )
    }
}
