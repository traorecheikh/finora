package com.finora.app.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive
import com.finora.app.ui.theme.tabular

/**
 * True when the user chose to hide amounts. Provide it once near the root:
 * `CompositionLocalProvider(LocalAmountsHidden provides hidden) { ... }`.
 * [MoneyText] then shows [HIDDEN_AMOUNT] everywhere without extra plumbing.
 */
val LocalAmountsHidden = compositionLocalOf { false }

/**
 * An FCFA amount: tabular figures, "FCFA" suffix, explicit sign for money in/out.
 *
 * - [tone] Positive -> green with "+", Negative -> red with "−" (U+2212), Neutral -> text colour,
 *   "−" only when [amount] is negative. Colour is never the only signal: the sign is always shown
 *   when [signed].
 * - [amount] may be signed or absolute; the displayed digits are absolute.
 * - [hidden] shows "•••••" and is announced "Montant masqué".
 * - TalkBack reads "plus 12 500 francs CFA".
 *
 * Use displayLarge for the balance, displaySmall in cards, bodyLarge/titleSmall in rows.
 */
@Composable
fun MoneyText(
    amount: Long,
    modifier: Modifier = Modifier,
    tone: FinoraTone = FinoraTone.Neutral,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    signed: Boolean = tone != FinoraTone.Neutral,
    hidden: Boolean = LocalAmountsHidden.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
) {
    val cs = MaterialTheme.colorScheme
    val direction = when (tone) {
        FinoraTone.Positive -> 1
        FinoraTone.Negative -> -1
        FinoraTone.Neutral -> 0
    }
    val text = if (hidden) HIDDEN_AMOUNT else formatSignedFcfaFr(amount, signed, direction)
    val spoken = if (hidden) "Montant masqué" else spokenFcfaFr(amount, signed, direction)
    val resolved = when {
        color.isSpecified -> color
        hidden -> cs.onSurface
        amount == 0L -> cs.onSurfaceVariant
        tone == FinoraTone.Positive -> cs.positive
        tone == FinoraTone.Negative -> cs.negative
        else -> cs.onSurface
    }
    Text(
        text = text,
        style = style.tabular,
        color = resolved,
        textAlign = textAlign,
        modifier = modifier.semantics { contentDescription = spoken },
    )
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun MoneyTextPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MoneyText(1_250_000, style = MaterialTheme.typography.displayLarge)
        MoneyText(12_500, tone = FinoraTone.Positive)
        MoneyText(3_000, tone = FinoraTone.Negative)
        MoneyText(3_000, hidden = true)
    }
}
