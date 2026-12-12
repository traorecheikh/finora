package com.finora.app.domain.model

import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ChronoUnit

@kotlinx.serialization.Serializable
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
    val debtId: Long? = null,
    /**
     * Day-of-month the schedule is anchored on (1..31; 31 = last day of the month), so a rule on
     * the 31st falls on Feb 28 and comes back to Mar 31 instead of drifting. Null = derive it from
     * [nextDate] (see [effectiveAnchorDay]). Set it from the date the user picked.
     */
    val anchorDay: Int? = null
)

/**
 * Anchor day used for scheduling: [RecurringRule.anchorDay], else derived from nextDate's day
 * ([Cadence.defaultAnchorDay]: a last-day-of-month date means month-end, i.e. 31).
 */
fun RecurringRule.effectiveAnchorDay(zoneId: ZoneId = ZoneId.systemDefault()): Int =
    anchorDay?.coerceIn(1, 31) ?: nextLocalDate(zoneId)?.let(Cadence::defaultAnchorDay) ?: 1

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
    val next = cadence.firstOnOrAfter(current, from, effectiveAnchorDay(zoneId))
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
        val arr = kotlinx.serialization.json.Json.parseToJsonElement(raw).jsonArray
        buildList {
            for (element in arr) {
                val obj = element.jsonObject
                val date = obj["effectiveDateEpochMs"]?.jsonPrimitive?.longOrNull ?: 0L
                val multiplier = obj["multiplier"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                if (date > 0L && multiplier > 0.0) {
                    add(PromotionEvent(date, multiplier))
                }
            }
        }.sortedBy { it.effectiveDateEpochMs }
    }.getOrDefault(emptyList())
}

fun List<PromotionEvent>.toPromotionEventsJson(): String {
    return buildJsonArray {
        sortedBy { it.effectiveDateEpochMs }.forEach { ev ->
            add(buildJsonObject {
                put("effectiveDateEpochMs", ev.effectiveDateEpochMs)
                put("multiplier", ev.multiplier)
            })
        }
    }.toString()
}
