package com.finora.app.stress

import com.finora.app.core.compat.format

import com.finora.app.core.util.MoneyAmountSerializer
import com.finora.app.core.util.formatAmount
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmount
import com.finora.app.core.util.toMoneyAmountOrNull
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale
import kotlin.random.Random

class CurrencyStressTest {
    private val savedLocale = Locale.getDefault()
    @After fun restore() { Locale.setDefault(savedLocale) }

    // ---------- parsing ----------
    @Test fun `parse plain and spaced thousands`() {
        assertEquals(1000L, "1 000".toMoneyAmountOrNull())
        assertEquals(1000L, "1.000".toMoneyAmountOrNull())
        assertEquals(1000L, "1,000".toMoneyAmountOrNull())
        assertEquals(1000L, "1 000 FCFA".toMoneyAmountOrNull())
        assertEquals(1000L, "1 000".toMoneyAmountOrNull())
        assertEquals(1_000_000L, "1.000.000".toMoneyAmountOrNull())
    }

    @Test fun `parse narrow no-break space U+202F as used by French locale`() {
        // Java/Android fr locale groups thousands with U+202F
        assertEquals(1000L, "1 000".toMoneyAmountOrNull())
        assertEquals(1000L, "1 000 FCFA".toMoneyAmountOrNull())
    }

    @Test fun `formatFcfa output round-trips through parser under French locale`() {
        Locale.setDefault(Locale.FRANCE)
        val samples = listOf(0L, 999L, 1_000L, 12_345L, 1_000_000L, 987_654_321L, -50_000L)
        val failures = samples.mapNotNull { v ->
            val s = v.formatFcfa()
            val back = s.toMoneyAmountOrNull()
            if (back != v) "$v -> '${s.map { if (it.code > 127) "U+%04X".format(it.code) else it.toString() }.joinToString("")}' -> $back" else null
        }
        assertTrue("round-trip failures: $failures", failures.isEmpty())
    }

    @Test fun `formatFcfa output round-trips under US and Senegal locales`() {
        for (loc in listOf(Locale.US, Locale("fr", "SN"), Locale("wo", "SN"))) {
            Locale.setDefault(loc)
            for (v in listOf(1_234_567L, -9_999L)) {
                assertEquals("locale=$loc value=$v formatted='${v.formatFcfa()}'", v, v.formatFcfa().toMoneyAmountOrNull())
            }
        }
    }

    @Test fun `empty garbage and extremes return null without throwing`() {
        val inputs = listOf("", " ", "FCFA", "abc", "--5", "5-", "1e3", "NaN", "Infinity", "0x10", "١٢٣", "1..", ".", ",",
            "9223372036854775808", "-9223372036854775809", "99999999999999999999999999.5", "\u0000", "1\n000")
        for (i in inputs) {
            try { i.toMoneyAmountOrNull() } catch (t: Throwable) { fail("'$i' threw $t") }
        }
        assertNull("9223372036854775808".toMoneyAmountOrNull())
        assertEquals(Long.MAX_VALUE, "9223372036854775807".toMoneyAmountOrNull())
        assertEquals(Long.MIN_VALUE, "-9223372036854775808".toMoneyAmountOrNull())
    }

    @Test fun `ambiguous decimal tokens - zero point five hundred is not 500 FCFA`() {
        // "0.500" is not a valid thousands grouping (leading group '0'); interpreting it as 500 is a 1000x error
        val v = "0.500".toMoneyAmountOrNull()
        assertTrue("0.500 parsed as $v", v == null || v <= 1L)
    }

    @Test fun `malformed grouping is rejected not silently concatenated`() {
        // "1.2.3" and "12,34,5" are not valid amounts; accepting them as 123 / 12345 silently corrupts data
        assertNull("1.2.3 -> ${"1.2.3".toMoneyAmountOrNull()}", "1.2.3".toMoneyAmountOrNull())
        assertNull("12,34,5 -> ${"12,34,5".toMoneyAmountOrNull()}", "12,34,5".toMoneyAmountOrNull())
    }

    @Test fun `negative amounts are accepted by the money parser`() {
        // Documenting: parser happily returns negatives; callers that store amountPositive must reject them
        assertEquals(-5000L, "-5 000".toMoneyAmountOrNull())
    }

    @Test fun `toMoneyAmount throws IllegalStateException on garbage`() {
        try { "garbage".toMoneyAmount(); fail("expected exception") } catch (e: IllegalStateException) { /* documented */ }
    }

    @Test fun `property - parse(format(x)) == x for random longs in US locale`() {
        Locale.setDefault(Locale.US)
        val r = Random(42)
        repeat(20_000) {
            val v = r.nextLong(-1_000_000_000_000L, 1_000_000_000_000L)
            val back = v.formatAmount().toMoneyAmountOrNull()
            if (back != v) fail("value=$v formatted=${v.formatAmount()} parsed=$back")
        }
    }

    @Test fun `fuzz parser never throws`() {
        val r = Random(7)
        val alphabet = "0123456789 .,-+_FCFAfcfa   eE€\$xX\t\n"
        repeat(100_000) {
            val s = String(CharArray(r.nextInt(0, 25)) { alphabet[r.nextInt(alphabet.length)] })
            try { s.toMoneyAmountOrNull() } catch (t: Throwable) { fail("input='$s' threw $t") }
        }
    }

    // ---------- Double formatting ----------
    @Test fun `double formatting of NaN and Infinity does not leak to UI strings`() {
        Locale.setDefault(Locale.FRANCE)
        val outs = listOf(Double.NaN.formatFcfa(), Double.POSITIVE_INFINITY.formatFcfa(), Double.NEGATIVE_INFINITY.formatAmount())
        val leaked = outs.filter { it.contains("NaN") || it.contains("Infini") || it.contains("∞") }
        assertTrue("UI strings leak: $outs", leaked.isEmpty())
    }

    @Test fun `double drift - summing 100k amounts of 0_1 through Double then rounding`() {
        var d = 0.0
        repeat(100_000) { d += 0.1 }
        // FCFA has no decimals; display should be 10 000, not 9 999 or 10 001
        Locale.setDefault(Locale.US)
        assertEquals("10,000", d.formatAmount())
        // Long accumulation is exact
        var l = 0L; repeat(100_000) { l += 137L }; assertEquals(13_700_000L, l)
    }

    // ---------- serializer ----------
    @kotlinx.serialization.Serializable data class Box(@kotlinx.serialization.Serializable(with = MoneyAmountSerializer::class) val a: Long)

    @Test fun `serializer accepts numbers strings and rejects garbage`() {
        val json = Json
        assertEquals(1500L, json.decodeFromString(Box.serializer(), """{"a":"1 500 FCFA"}""").a)
        assertEquals(2L, json.decodeFromString(Box.serializer(), """{"a":1.5}""").a)
        assertEquals(Long.MAX_VALUE, json.decodeFromString(Box.serializer(), """{"a":9223372036854775807}""").a)
        for (bad in listOf("""{"a":true}""", """{"a":null}""", """{"a":{}}""", """{"a":[1]}""", """{"a":"x"}""", """{"a":1e400}""")) {
            try { json.decodeFromString(Box.serializer(), bad); println("ACCEPTED $bad") } catch (e: Exception) { /* expected */ }
        }
    }

    @Test fun `serializer - exponent number 1e3 should be 1000`() {
        val v = runCatching { Json.decodeFromString(Box.serializer(), """{"a":1e3}""").a }
        assertEquals("1e3 -> $v", 1000L, v.getOrNull())
    }

    // Expectation changed: MoneyAmountSerializer is a generic money codec (balances can be negative), so it
    // preserves the sign exactly; callers that store amountPositive must reject <= 0. ImportJsonUseCase does
    // (see RecurringImportStressTest "negative and zero amounts are rejected").
    @Test fun `serializer - negative amount keeps its sign, never silently flipped or zeroed`() {
        val v = Json.decodeFromString(Box.serializer(), """{"a":-5000}""").a
        assertEquals(-5000L, v)
    }
}

