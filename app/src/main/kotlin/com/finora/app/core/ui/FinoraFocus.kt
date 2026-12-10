package com.finora.app.core.ui

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.FinoraRadius
import com.finora.app.ui.theme.LocalFocusRingColor

/**
 * Keyboard focus ring (HeroUI focus-visible style): a 2dp accent ring drawn 2dp outside the
 * element, only while THIS element is focused. It watches `isFocused`, not `hasFocus`, so a
 * parent never lights up together with its child (the old double ring).
 *
 * Put it BEFORE the clickable/focusable in the chain. Touch taps on buttons do not take focus,
 * so the ring only appears for keyboard, D-pad and switch users. Text fields do not use it:
 * their own accent border shows focus.
 *
 * @param cornerRadius match the element's shape.
 * @param underline ignored, kept for source compatibility.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.finoraFocus(cornerRadius: Dp = FinoraRadius.field, underline: Boolean = true): Modifier =
    this then FocusRingElement(cornerRadius)

// A Modifier.Node instead of `composed {}`: no per-use composition, remember or state object,
// and Compose can skip the element when its corner radius has not changed.
private data class FocusRingElement(val cornerRadius: Dp) : ModifierNodeElement<FocusRingNode>() {
    override fun create() = FocusRingNode(cornerRadius)
    override fun update(node: FocusRingNode) {
        if (node.cornerRadius != cornerRadius) {
            node.cornerRadius = cornerRadius
            node.invalidateDraw()
        }
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "finoraFocus"
        properties["cornerRadius"] = cornerRadius
    }
}

private class FocusRingNode(var cornerRadius: Dp) :
    Modifier.Node(), FocusEventModifierNode, DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var focused = false

    override fun onFocusEvent(focusState: FocusState) {
        if (focused != focusState.isFocused) {
            focused = focusState.isFocused
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!focused) return
        val w = FinoraBorder.focus.toPx()
        val o = FinoraBorder.focusOffset.toPx() + w / 2f
        drawRoundRect(
            color = currentValueOf(LocalFocusRingColor),
            topLeft = Offset(-o, -o),
            size = Size(size.width + 2 * o, size.height + 2 * o),
            cornerRadius = CornerRadius(cornerRadius.toPx() + o),
            style = Stroke(width = w),
        )
    }
}

/**
 * Focuses this field and opens the keyboard when its page appears (after the page transition),
 * so a one-question step needs no extra tap. Use on the single input of a step.
 */
fun Modifier.focusOnAppear(): Modifier = composed {
    val requester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(280)
        runCatching { requester.requestFocus(); keyboard?.show() }
    }
    focusRequester(requester)
}
