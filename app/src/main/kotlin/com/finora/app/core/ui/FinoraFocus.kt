package com.finora.app.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.focus

/**
 * GOV.UK focus style: a 3dp yellow outline around the element plus a 4dp ink underline
 * along its bottom edge, shown while the element (or a child, e.g. a text field) has focus.
 *
 * Put it BEFORE the clickable/focusable/text field in the chain, because onFocusChanged
 * observes focus targets that come after it:
 * `Modifier.finoraFocus().clickable { }`. Touch taps on buttons do not take focus, so the
 * ring only appears for keyboard/D-pad/switch users, and for text fields while editing.
 *
 * @param cornerRadius match the element's shape (4dp for controls, 0dp for full-width rows).
 * @param underline set false for text fields, whose own border turns ink when focused.
 */
fun Modifier.finoraFocus(cornerRadius: Dp = 4.dp, underline: Boolean = true): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val yellow = MaterialTheme.colorScheme.focus
    val ink = MaterialTheme.colorScheme.primary
    this
        .onFocusChanged { focused = it.hasFocus }
        .drawWithContent {
            drawContent()
            if (focused) {
                val w = FinoraBorder.focus.toPx()
                drawRoundRect(
                    color = yellow,
                    topLeft = Offset(-w / 2f, -w / 2f),
                    size = Size(size.width + w, size.height + w),
                    cornerRadius = CornerRadius(cornerRadius.toPx() + w / 2f),
                    style = Stroke(width = w),
                )
                if (underline) {
                    val u = FinoraBorder.focusUnderline.toPx()
                    drawRect(color = ink, topLeft = Offset(0f, size.height - u), size = Size(size.width, u))
                }
            }
        }
}
