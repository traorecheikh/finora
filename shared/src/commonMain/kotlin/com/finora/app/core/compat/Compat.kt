@file:Suppress("unused")

package com.finora.app.core.compat

import com.finora.app.core.compat.Synchronized

// Multiplatform stand-ins for the few java.util / java.text helpers Finora's shared code uses.

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/** Locale tag only: shared formatting is French (numbers use a comma) unless the locale is US/ROOT. */
class Locale private constructor(val tag: String) {
    internal val commaDecimal: Boolean get() = tag.startsWith("fr")
    override fun toString() = tag

    companion object {
        val FRENCH = Locale("fr")
        val FRANCE = Locale("fr-FR")
        val US = Locale("en-US")
        val ENGLISH = Locale("en")
        val ROOT = Locale("")
        fun getDefault(): Locale = FRENCH
    }
}

fun currentTimeMillis(): Long = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()

/** Unicode normalisation; NFD is used to strip accents. */
object Normalizer {
    enum class Form { NFC, NFD, NFKC, NFKD }
    fun normalize(src: CharSequence, form: Form): String = platformNormalize(src.toString(), form.name)
}

internal expect fun platformNormalize(text: String, form: String): String

/**
 * printf-style formatting for the specifiers Finora uses:
 * %s %d %,d %.Nf %,.Nf %x %02x %X %% and width/zero-padding flags.
 */
fun String.format(vararg args: Any?): String = formatWith(this, Locale.ROOT, args)
fun String.format(locale: Locale, vararg args: Any?): String = formatWith(this, locale, args)
fun String.Companion.format(format: String, vararg args: Any?): String = formatWith(format, Locale.ROOT, args)
fun String.Companion.format(locale: Locale, format: String, vararg args: Any?): String = formatWith(format, locale, args)

private val SPEC = Regex("%([-0,+ ]*)(\\d+)?(?:\\.(\\d+))?([sdfxXc%])")

private fun formatWith(format: String, locale: Locale, args: Array<out Any?>): String {
    var argIndex = 0
    return SPEC.replace(format) { m ->
        val flags = m.groupValues[1]
        val width = m.groupValues[2].toIntOrNull() ?: 0
        val precision = m.groupValues[3].toIntOrNull()
        val conv = m.groupValues[4][0]
        if (conv == '%') return@replace "%"
        val arg = args.getOrNull(argIndex++)
        val grouping = ',' in flags
        val body = when (conv) {
            's' -> arg.toString()
            'c' -> arg.toString()
            'd' -> groupDigits((arg as Number).toLong().toString(), grouping, locale)
            'f' -> fixed((arg as Number).toDouble(), precision ?: 6, grouping, locale)
            'x' -> (arg as Number).toLong().let { if (arg is Byte) (it and 0xFF) else it }.toString(16)
            'X' -> (arg as Number).toLong().let { if (arg is Byte) (it and 0xFF) else it }.toString(16).uppercase()
            else -> m.value
        }
        val signed = if ('+' in flags && conv in "df" && !body.startsWith("-")) "+$body" else body
        when {
            signed.length >= width -> signed
            '-' in flags -> signed.padEnd(width)
            '0' in flags -> if (signed.startsWith("-")) "-" + signed.drop(1).padStart(width - 1, '0') else signed.padStart(width, '0')
            else -> signed.padStart(width)
        }
    }
}

private fun fixed(value: Double, precision: Int, grouping: Boolean, locale: Locale): String {
    if (value.isNaN()) return "NaN"
    if (value.isInfinite()) return if (value > 0) "Infinity" else "-Infinity"
    val factor = 10.0.pow(precision)
    val scaled = (abs(value) * factor).roundToLong()
    val intPart = (scaled / factor.toLong()).toString()
    val frac = if (precision > 0) (scaled % factor.toLong()).toString().padStart(precision, '0') else ""
    val negative = value < 0 && scaled != 0L
    val sep = if (locale.commaDecimal) "," else "."
    val digits = groupDigits(intPart, grouping, locale)
    return (if (negative) "-" else "") + digits + if (precision > 0) sep + frac else ""
}

private fun groupDigits(digits: String, grouping: Boolean, locale: Locale): String {
    if (!grouping) return digits
    val negative = digits.startsWith("-")
    val raw = digits.removePrefix("-")
    val sep = if (locale.commaDecimal) " " else ","
    val grouped = raw.reversed().chunked(3).joinToString(sep).reversed()
    return if (negative) "-$grouped" else grouped
}

/** Single-threaded platforms (Wasm) need no atomics; Android gets the real ones via actual typealias. */
expect class AtomicBoolean(initialValue: Boolean) {
    fun get(): Boolean
    fun set(newValue: Boolean)
    fun compareAndSet(expectedValue: Boolean, newValue: Boolean): Boolean
    fun getAndSet(newValue: Boolean): Boolean
}

/**
 * Rounds a plain decimal string ("-1234.56") half-up (away from zero) to a Long, like
 * BigDecimal(s).setScale(0, HALF_UP).longValueExact(). Throws on malformed input or overflow.
 */
fun decimalStringToLongHalfUp(text: String): Long {
    val negative = text.startsWith("-")
    val body = text.removePrefix("-").removePrefix("+")
    val dot = body.indexOf('.')
    val intDigits = if (dot < 0) body else body.substring(0, dot)
    val fracDigits = if (dot < 0) "" else body.substring(dot + 1)
    require(intDigits.isNotEmpty() || fracDigits.isNotEmpty()) { "Not a number: $text" }
    require(intDigits.all { it in '0'..'9' } && fracDigits.all { it in '0'..'9' }) { "Not a number: $text" }
    val digits = intDigits.trimStart('0').ifEmpty { "0" }
    var value = (if (negative) "-$digits" else digits).toLongOrNull()
        ?: throw ArithmeticException("Overflow: $text")
    if (fracDigits.isNotEmpty() && fracDigits[0] >= '5') {
        if (value == Long.MAX_VALUE || value == Long.MIN_VALUE) throw ArithmeticException("Overflow: $text")
        value += if (negative) -1 else 1
    }
    return value
}

/** java.util.concurrent.ConcurrentHashMap stand-in (a plain map on single-threaded Wasm). */
expect class ConcurrentHashMap<K, V>() : MutableMap<K, V>

/** The java.lang.Math functions Finora uses. */
object Math {
    fun floorMod(a: Int, b: Int): Int = ((a % b) + b) % b
    fun floorMod(a: Long, b: Long): Long = ((a % b) + b) % b
    fun round(a: Double): Long = kotlin.math.floor(a + 0.5).toLong()
    fun round(a: Float): Int = kotlin.math.floor(a + 0.5f).toInt()
    fun multiplyExact(a: Long, b: Long): Long {
        val r = a * b
        if (a != 0L && (r / a != b || (a == -1L && b == Long.MIN_VALUE))) throw ArithmeticException("long overflow")
        return r
    }
    fun multiplyExact(a: Int, b: Int): Int {
        val r = a.toLong() * b
        if (r != r.toInt().toLong()) throw ArithmeticException("integer overflow")
        return r.toInt()
    }
    fun addExact(a: Long, b: Long): Long {
        val r = a + b
        if (((a xor r) and (b xor r)) < 0) throw ArithmeticException("long overflow")
        return r
    }
}

/** Locale-taking case helpers (French and root locales behave like the default here). */
fun String.lowercase(locale: Locale): String = lowercase()
fun String.uppercase(locale: Locale): String = uppercase()
fun Char.titlecase(locale: Locale): String = titlecase()

/** @Synchronized on Android; ignored on single-threaded Wasm. */
@OptIn(ExperimentalMultiplatform::class)
@OptionalExpectation
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
expect annotation class Synchronized()
