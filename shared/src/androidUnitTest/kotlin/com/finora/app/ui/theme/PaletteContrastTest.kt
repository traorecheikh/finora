package com.finora.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Guards the Leonardo contract: colours are placed by contrast ratio against their background,
 * and one step has one ratio whatever the hue (sage, lilac, sand, red tint all sit at the same
 * distance from the canvas). See core/ui/DESIGN.md, "Colour ratios".
 */
class PaletteContrastTest {

    private fun channel(c: Float): Double = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun lum(c: Color) = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    private fun ratio(a: Color, b: Color): Double {
        val (hi, lo) = listOf(lum(a), lum(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun check(p: FinoraPalette, tile: Double, onTile: Double, status: Double) {
        listOf(p.sage, p.lilac, p.sand, p.redTint, p.greenTint, p.sunTint).forEach {
            assertEquals("tile step", tile, ratio(it, p.background), 0.03)
        }
        listOf(p.onSage to p.sage, p.onLilac to p.lilac, p.onSand to p.sand).forEach { (fg, bg) ->
            assertEquals("text on tile", onTile, ratio(fg, bg), 0.1)
        }
        listOf(p.green, p.red, p.sun).forEach { assertEquals("status", status, ratio(it, p.background), 0.06) }
        // Status words stay readable on their own tints and on cards (WCAG AA).
        assertTrue(ratio(p.red, p.redTint) >= 4.5)
        assertTrue(ratio(p.green, p.greenTint) >= 4.5)
        assertTrue(ratio(p.sun, p.sunTint) >= 4.5)
        listOf(p.green, p.red, p.sun, p.textMuted, p.textTertiary).forEach { assertTrue(ratio(it, p.card) >= 4.5) }
        assertTrue("text", ratio(p.text, p.background) >= 7.0)
        assertTrue("interactive outline", ratio(p.border, p.background) >= 3.0)
        assertTrue("on brand", ratio(p.onBrand, p.brand) >= 7.0)
        assertTrue("hero secondary", ratio(p.heroMuted, p.brand) >= 4.5)
        // Hierarchy: muted must sit clearly below text, tertiary below muted, in both themes.
        assertTrue("muted below text", ratio(p.text, p.background) / ratio(p.textMuted, p.background) >= 1.8)
        assertEquals("muted to tertiary step", 1.22, ratio(p.textMuted, p.background) / ratio(p.textTertiary, p.background), 0.05)
        assertTrue("tertiary on raised", ratio(p.textTertiary, p.raised) >= 4.5)
        assertTrue("border on raised", ratio(p.border, p.raised) >= 3.0)
        assertEquals("hero inset step", 1.3, ratio(p.heroInset, p.brand), 0.03)
        assertTrue("hero secondary on inset", ratio(p.heroMuted, p.heroInset) >= 4.5)
        assertTrue("hero figure on inset", ratio(p.onBrand, p.heroInset) >= 7.0)
    }

    @Test fun light() = check(FinoraLightPalette, tile = 1.16, onTile = 7.5, status = 6.0)

    @Test fun dark() = check(FinoraDarkPalette, tile = 1.55, onTile = 8.5, status = 10.0)
}
