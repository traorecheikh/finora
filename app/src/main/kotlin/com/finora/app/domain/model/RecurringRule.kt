package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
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

fun RecurringRule.calculateNextOccurrence(from: java.time.LocalDate): java.time.LocalDate? {
    if (!isActive) return null
    val zoneId = java.time.ZoneId.systemDefault()
    var current = java.time.Instant.ofEpochMilli(nextDate).atZone(zoneId).toLocalDate()
    
    if (!current.isBefore(from)) return current
    
    while (current.isBefore(from)) {
        current = cadence.advance(current)
    }
    
    echeanceDate?.let {
        val echeance = java.time.Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
        if (current.isAfter(echeance)) return null
    }
    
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
