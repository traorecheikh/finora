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
