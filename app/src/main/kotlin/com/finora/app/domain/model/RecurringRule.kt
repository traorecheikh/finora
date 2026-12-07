package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.json.JSONObject

@Entity(tableName = "recurring_rules")
data class RecurringRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val type: TransactionType,
    val amountPositive: Long,
    val cadence: Cadence,
    val nextDate: Long,
    val echeanceDate: Long? = null,
    val hypothesisAnnualGrowthRatePct: Double? = null,
    val promotionEventsJson: String? = null,
    val categoryId: Long? = null,
    val isActive: Boolean = true,
    val debtId: Long? = null
)

/**
 * Day-of-month the rule was originally scheduled on (1..31, 31 = month-end).
 *
 * The schema has no anchor column, so the processor stores the anchor in the sub-second part of
 * [RecurringRule.nextDate]: start-of-day + anchorDay milliseconds. Every reader converts nextDate
 * to a LocalDate, so those few milliseconds are invisible elsewhere. A nextDate written by the UI
 * (exact start of day, or a picker timestamp) falls back to [Cadence.defaultAnchorDay].
 */
fun RecurringRule.anchorDay(zoneId: ZoneId = ZoneId.systemDefault()): Int {
    val date = runCatching { Instant.ofEpochMilli(nextDate).atZone(zoneId).toLocalDate() }.getOrNull()
        ?: return 1
    val startOfDay = runCatching { date.atStartOfDay(zoneId).toInstant().toEpochMilli() }.getOrNull()
    val offset = startOfDay?.let { nextDate - it }
    return if (offset != null && offset in 1L..31L) offset.toInt() else Cadence.defaultAnchorDay(date)
}

/** Encodes [date] as a rule nextDate carrying [anchorDay] (see [anchorDay]). */
fun encodeRuleNextDate(date: LocalDate, anchorDay: Int, zoneId: ZoneId = ZoneId.systemDefault()): Long =
    date.atStartOfDay(zoneId).toInstant().toEpochMilli() + anchorDay.coerceIn(1, 31)

fun RecurringRule.nextLocalDate(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate? =
    runCatching { Instant.ofEpochMilli(nextDate).atZone(zoneId).toLocalDate() }.getOrNull()

/**
 * First occurrence on or after [from] (null if inactive or past its end date).
 * Jumps over long gaps arithmetically instead of stepping one occurrence at a time, so a corrupt
 * or very old nextDate cannot hang the caller.
 */
fun RecurringRule.calculateNextOccurrence(from: LocalDate): LocalDate? {
    if (!isActive) return null
    val zoneId = ZoneId.systemDefault()
    val current = nextLocalDate(zoneId) ?: return null
    val next = cadence.firstOnOrAfter(current, from, anchorDay(zoneId))
    echeanceDate?.let {
        val echeance = Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
        if (next.isAfter(echeance)) return null
    }
    return next
}

/**
 * First occurrence of a series starting at [start] that is on or after [from], in O(1) steps.
 */
fun Cadence.firstOnOrAfter(start: LocalDate, from: LocalDate, anchorDay: Int = Cadence.defaultAnchorDay(start)): LocalDate {
    if (!start.isBefore(from)) return start
    var current = when (this) {
        Cadence.DAILY -> from
        Cadence.WEEKLY, Cadence.BIWEEKLY -> {
            val step = if (this == Cadence.WEEKLY) 7L else 14L
            val gap = ChronoUnit.DAYS.between(start, from)
            start.plusDays(((gap + step - 1) / step) * step)
        }
        Cadence.MONTHLY, Cadence.BIMONTHLY, Cadence.YEARLY -> {
            val stepMonths = when (this) { Cadence.MONTHLY -> 1L; Cadence.BIMONTHLY -> 2L; else -> 12L }
            val gapMonths = ChronoUnit.MONTHS.between(start.withDayOfMonth(1), from.withDayOfMonth(1))
            val steps = (gapMonths / stepMonths - 1).coerceAtLeast(0)
            val base = start.plusMonths(steps * stepMonths)
            base.withDayOfMonth(anchorDay.coerceIn(1, 31).coerceAtMost(base.lengthOfMonth()))
        }
    }
    var guard = 0
    while (current.isBefore(from) && guard++ < 64) current = advance(current, anchorDay)
    return current
}

data class PromotionEvent(
    val effectiveDateEpochMs: Long,
    val multiplier: Double
)

fun RecurringRule.promotionEvents(): List<PromotionEvent> {
    val raw = promotionEventsJson ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val date = obj.optLong("effectiveDateEpochMs", 0L)
                val multiplier = obj.optDouble("multiplier", 0.0)
                if (date > 0L && multiplier > 0.0) {
                    add(PromotionEvent(date, multiplier))
                }
            }
        }.sortedBy { it.effectiveDateEpochMs }
    }.getOrDefault(emptyList())
}

fun List<PromotionEvent>.toPromotionEventsJson(): String {
    val arr = JSONArray()
    sortedBy { it.effectiveDateEpochMs }.forEach { ev ->
        val obj = JSONObject()
        obj.put("effectiveDateEpochMs", ev.effectiveDateEpochMs)
        obj.put("multiplier", ev.multiplier)
        arr.put(obj)
    }
    return arr.toString()
}
