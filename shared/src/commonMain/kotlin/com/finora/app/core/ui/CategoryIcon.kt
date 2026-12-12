package com.finora.app.core.ui

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import com.finora.app.ui.theme.accent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import com.finora.app.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Decoded icon images, kept for the session: there are only a few dozen small PNGs. */
private val iconBitmapCache = mutableMapOf<String, ImageBitmap>()

@OptIn(ExperimentalResourceApi::class)
private suspend fun loadIconBitmap(path: String): ImageBitmap? =
    iconBitmapCache[path] ?: runCatching { Res.readBytes("files/$path").decodeToImageBitmap() }
        .getOrNull()?.also { iconBitmapCache[path] = it }

@Composable
fun CategoryIcon(
    iconPath: String?,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    /** Tint of the generic fallback glyph (the illustrated icons keep their own colours). */
    fallbackTint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
) {
    val fallbackIcon = Icons.Default.Category
    val bitmap by produceState(iconBitmapCache[iconPath], iconPath) {
        if (iconPath != null && value == null) value = loadIconBitmap(iconPath)
    }
    val image = bitmap

    if (iconPath != null && image != null) {
        Image(bitmap = image, contentDescription = contentDescription, modifier = modifier)
    } else {
        Icon(
            imageVector = fallbackIcon,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = if (fallbackTint == androidx.compose.ui.graphics.Color.Unspecified) androidx.compose.material3.LocalContentColor.current else fallbackTint,
        )
    }
}

/**
 * A category's icon on its 44dp tile, the same footprint and radius as [IconBubble]. The tile
 * colour (sage, lilac or sand) comes from the category id, so a category keeps one colour on
 * every screen: Opérations, Accueil, Catégories, Paiements récurrents. Decorative.
 */
@Composable
fun CategoryTile(categoryId: Long?, iconPath: String?, modifier: Modifier = Modifier) {
    val tone = androidx.compose.material3.MaterialTheme.colorScheme.accent((categoryId ?: 0L).hashCode())
    androidx.compose.foundation.layout.Box(
        modifier.size(44.dp).background(tone.container, com.finora.app.ui.theme.FinoraShapes.tag),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        CategoryIcon(iconPath, null, Modifier.size(24.dp), fallbackTint = tone.content)
    }
}

/** French label for a category icon asset ("icons/rent.png" -> "Loyer"), for pickers and TalkBack. */
fun categoryIconLabel(iconPath: String?): String {
    val key = iconPath?.substringAfterLast('/')?.substringBeforeLast('.') ?: return "Autre"
    return CATEGORY_ICON_LABELS[key] ?: key.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

val CATEGORY_ICON_LABELS: Map<String, String> = mapOf(
    "beauty" to "Beauté",
    "bills" to "Factures",
    "bonus" to "Prime",
    "business" to "Activité",
    "charity" to "Dons",
    "clothing" to "Vêtements",
    "education" to "Études",
    "entertainment" to "Loisirs",
    "family" to "Famille",
    "fingerprint" to "Personnel",
    "fitness" to "Sport",
    "food" to "Repas",
    "freelance" to "Freelance",
    "gift" to "Cadeaux",
    "groceries" to "Courses",
    "health" to "Santé",
    "insurance" to "Assurance",
    "investment" to "Placements",
    "maintenance" to "Entretien",
    "other" to "Autre",
    "pets" to "Animaux",
    "refund" to "Remboursement",
    "rent" to "Loyer",
    "rental" to "Location",
    "restaurant" to "Restaurant",
    "salary" to "Salaire",
    "shopping" to "Achats",
    "subscriptions" to "Abonnements",
    "tech" to "High-tech",
    "transport" to "Transport",
    "travel" to "Voyages",
    "utilities" to "Eau et électricité",
    "apple_music" to "Apple Music",
    "chatgpt" to "ChatGPT",
    "claude" to "Claude",
    "disney" to "Disney+",
    "gemini" to "Gemini",
    "icloud" to "iCloud",
    "netflix" to "Netflix",
    "spotify" to "Spotify",
    "youtube" to "YouTube",
)
