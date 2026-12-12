package com.finora.app.core.ui

import androidx.compose.ui.semantics.contentDescription
import com.finora.app.ui.theme.tabular
import com.finora.app.ui.theme.pressScale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.accent
import com.finora.app.ui.theme.card

/**
 * Identity of a flow: its name ("Nouvel objectif"), icon and section colour (0 sage, 1 lilac,
 * 2 sand, the same tile the section uses everywhere). Provided by [com.finora.app.features.flow.FlowSteps];
 * question pages then draw their reading area as a coloured header panel instead of bare canvas.
 */
@Immutable
data class FlowStyle(val name: String, val icon: ImageVector, val accent: Int)

/** Where the person is in the flow: step [step] of [total]. */
@Immutable
data class FlowProgress(val step: Int, val total: Int)

val LocalFlowStyle = staticCompositionLocalOf<FlowStyle?> { null }
val LocalFlowProgress = compositionLocalOf<FlowProgress?> { null }

/** Height of the reading area chosen by [ThumbZoneColumn] (0 when space is short). */
internal val LocalReadingHeight = compositionLocalOf { 0.dp }

/**
 * Reading area of a flow page. With a [FlowStyle]: a rounded panel in the section's tile colour
 * (Leonardo step 1.16:1 light / 1.55:1 dark), a round back button and "2 sur 4" on top, a large
 * faint icon as decoration, and at the bottom the flow's name then the question in large type,
 * all in the tile's ink (7.5:1 / 8.5:1). Without one: back link, question and hint on the canvas.
 */
@Composable
fun FlowHeader(title: String, onBack: (() -> Unit)?, hint: String? = null, backEnabled: Boolean = true) {
    val style = LocalFlowStyle.current
    if (style == null) {
        if (onBack != null) FinoraBackLink(onClick = onBack, enabled = backEnabled, modifier = Modifier.offset(x = -FinoraSpacing.xs))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title.frTypo(), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val cs = MaterialTheme.colorScheme
    val tone = cs.accent(style.accent)
    // Decoration one small Leonardo step off the tile (about 1.3:1): present, never competing with text.
    val decor = remember(tone) { lerp(tone.container, tone.content, 0.14f) }
    val progress = LocalFlowProgress.current
    val minHeight: Dp = LocalReadingHeight.current
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(FinoraShapes.hero)
            .background(tone.container),
    ) {
        // Only when the panel has room (keyboard down): compact, it would run under the text.
        if (minHeight > 0.dp) {
            Icon(
                style.icon,
                contentDescription = null,
                tint = decor,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 24.dp, y = 40.dp).size(150.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .padding(FinoraSpacing.card),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) RoundBackButton(onBack, backEnabled)
                Box(Modifier.weight(1f))
                if (progress != null && progress.step in 1..progress.total) {
                    Text(
                        "${progress.step} sur ${progress.total}".frTypo(),
                        style = MaterialTheme.typography.labelLarge.tabular,
                        color = cs.onSurface,
                        modifier = Modifier
                            .background(cs.card, FinoraShapes.pill)
                            .padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.s)
                            .semantics { contentDescription = "Étape ${progress.step} sur ${progress.total}" },
                    )
                }
            }
            Column(
                Modifier.padding(top = FinoraSpacing.l),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
                    Icon(style.icon, contentDescription = null, tint = tone.content, modifier = Modifier.size(18.dp))
                    Text(style.name, style = MaterialTheme.typography.labelLarge, color = tone.content)
                }
                Text(
                    title.frTypo(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = tone.content,
                    modifier = Modifier.semantics { heading() },
                )
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = tone.content)
            }
        }
    }
}

/** 48dp round back button on the card colour, for the coloured flow header. */
@Composable
private fun RoundBackButton(onClick: () -> Unit, enabled: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(FinoraSpacing.minTouch)
            .pressScale(interaction, enabled)
            .finoraFocus(cornerRadius = FinoraSpacing.minTouch / 2)
            .background(MaterialTheme.colorScheme.card, CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Retour" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
    }
}
