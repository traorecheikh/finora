package com.finora.app.stress.scale

import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.formatSignedFcfaFr
import com.finora.app.core.ui.groupFcfaDigits
import com.finora.app.core.ui.sanitizeAmountInput
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.util.Locale
import kotlin.random.Random

/** Flow 9: French formatting and parsing round-trip. */
class FormatParseScaleTest : DakarTest() {
    private val savedLocale = Locale.getDefault()
    @After fun restoreLocale() { Locale.setDefault(savedLocale) }

    private fun values(rnd: Random, n: Int): Sequence<Long> = sequenceOf(
        0L, 1L, -1L, 999L, 1_000L, -1_000L, 999_999_999_999L, -999_999_999_999L,
        Long.MAX_VALUE, Long.MIN_VALUE, Long.MAX_VALUE / 2, Long.MIN_VALUE / 2, Long.MIN_VALUE + 1
    ) + generateSequence {
        when (rnd.nextInt(4)) {
            0 -> rnd.nextLong()
            1 -> rnd.nextLong(-1_000_000_000_000L, 1_000_000_000_000L)
            2 -> rnd.nextLong(-100_000, 100_000)
            else -> 10.0.let { Math.pow(it, rnd.nextInt(0, 19).toDouble()).toLong() * (if (rnd.nextBoolean()) 1 else -1) }
        }
    }.take(n)

    /**
     * Oracle formatter: grouping by thousands written independently with BigInteger. Separators are
     * normalised to '_' so this checks the digits and group positions; the separator character
     * itself is checked by the BUG test below.
     */
    private fun oracleFr(v: Long): String {
        val s = BigInteger.valueOf(v).abs().toString()
        val sb = StringBuilder()
        for ((i, c) in s.withIndex()) { if (i > 0 && (s.length - i) % 3 == 0) sb.append('_'); sb.append(c) }
        return (if (v < 0) "-" else "") + sb + "_FCFA"
    }

    private fun normaliseSpaces(s: String) = s.map { if (it == ' ' || it == '\u00A0' || it == '\u202F') '_' else it }.joinToString("")

    @Test fun `1M amounts - formatFcfaFr matches oracle and parses back exactly`() {
        val rnd = Random(83)
        var n = 0
        val t0 = System.nanoTime()
        for (v in values(rnd, 1_000_000)) {
            val s = v.formatFcfaFr()
            if (normaliseSpaces(s) != oracleFr(v)) throw AssertionError("format $v -> '$s' expected '${oracleFr(v)}'")
            val back = s.toMoneyAmountOrNull()
            if (back != v) throw AssertionError("round-trip $v -> '$s' -> $back")
            n++
        }
        println("SCALE format-parse-fr n=$n time=${(System.nanoTime() - t0) / 1_000_000}ms")
    }

    @Test fun `1M amounts - signed format (U+2212 minus, plus) parses back to the signed value`() {
        val rnd = Random(89)
        for (v in values(rnd, 1_000_000)) {
            for (signed in listOf(true, false)) {
                val s = formatSignedFcfaFr(v, signed)
                val back = s.toMoneyAmountOrNull()
                if (back != v) throw AssertionError("signed=$signed $v -> '$s' -> $back")
            }
            // direction forces the sign of the absolute digits
            if (v != Long.MIN_VALUE) {
                assertEquals(-kotlin.math.abs(v), formatSignedFcfaFr(v, true, -1).toMoneyAmountOrNull())
                assertEquals(kotlin.math.abs(v), formatSignedFcfaFr(v, true, 1).toMoneyAmountOrNull())
            }
        }
    }

    @Test fun `locale formatter round-trips under fr-FR, fr-SN and en-US for 300k amounts each`() {
        for (loc in listOf(Locale.FRANCE, Locale("fr", "SN"), Locale.US)) {
            Locale.setDefault(loc)
            val rnd = Random(97)
            for (v in values(rnd, 300_000)) {
                val s = v.formatFcfa()
                val back = s.toMoneyAmountOrNull()
                if (back != v) throw AssertionError("locale=$loc $v -> '$s' -> $back")
            }
        }
    }

    @Test fun `amount field sanitizer keeps at most 12 digits and parses to the same value`() {
        val rnd = Random(101)
        repeat(1_000_000) {
            val raw = buildString { repeat(rnd.nextInt(0, 20)) { append("0123456789 .,-a"[rnd.nextInt(15)]) } }
            val clean = sanitizeAmountInput(raw)
            assertTrue(clean.length <= 12 && clean.all { it in '0'..'9' })
            if (clean.isNotEmpty()) {
                assertEquals(clean.toLong(), groupFcfaDigits(clean).toMoneyAmountOrNull())
            }
        }
    }

    /**
     * FinoraComponents.FCFA_GROUP_SEPARATOR is documented as "Narrow no-break space" and
     * groupFcfaDigits as "Groups ... with U+202F", but the constant is an ASCII space (U+0020):
     * "12 500 FCFA" can wrap between "12" and "500" on a narrow screen (reads as 12 FCFA).
     */
    @Test fun `fixed - thousands separator is a breakable ASCII space, not the documented U+202F`() {
        val s = 12_500L.formatFcfaFr()
        assertEquals("12\u202F500", s.substringBefore('F').trimEnd(' ', '\u00A0'))
    }
}
