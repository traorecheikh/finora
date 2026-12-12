package com.finora.web

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document

// Phase 1 shell: proves the Compose/Wasm build, PWA install and offline cache.
// Screens move here from :app once they live in the shared module.
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(document.body!!) {
        MaterialTheme(colorScheme = lightColorScheme(background = Color(0xFFF3F1EB))) {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF3F1EB)).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Finora", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color(0xFF232A23))
                Text("Version web — bientôt disponible", color = Color(0xFF232A23))
            }
        }
    }
}
