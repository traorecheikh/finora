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
    if (iconPath != null) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(Uri.parse("file:///android_asset/$iconPath"))
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            modifier = modifier
        )
    } else {
        Icon(
            imageVector = Icons.Default.Category,
            contentDescription = contentDescription,
            modifier = modifier
        )
    }
}
