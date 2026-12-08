package com.finora.app.core.ui

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

@Composable
fun CategoryIcon(
    iconPath: String?,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fallbackIcon = Icons.Default.Category

    if (iconPath != null) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(Uri.parse("file:///android_asset/$iconPath"))
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            modifier = modifier,
            error = androidx.compose.ui.graphics.vector.rememberVectorPainter(fallbackIcon),
            fallback = androidx.compose.ui.graphics.vector.rememberVectorPainter(fallbackIcon)
        )
    } else {
        Icon(
            imageVector = fallbackIcon,
            contentDescription = contentDescription,
            modifier = modifier
        )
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
