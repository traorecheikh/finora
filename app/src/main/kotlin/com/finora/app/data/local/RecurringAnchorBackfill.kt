package com.finora.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import com.finora.app.domain.model.Cadence
import com.finora.app.data.local.FinoraDatabase.Companion.columnNames
import java.time.Instant
import java.time.ZoneId

/**
 * Moves the recurring-rule anchor out of nextDate into the `anchorDay` column (schema v17).
 *
 * Before v17 the recurring processor stored the anchor day in the milliseconds of nextDate:
 * start of day + anchorDay (1..31) ms. Rows with that encoding get anchorDay = that value and a
 * nextDate stripped back to start of day; any other row gets the anchor its nextDate implied so
 * far ([Cadence.defaultAnchorDay]: its day, or 31 on a month's last day) and keeps its nextDate,
 * so no existing schedule changes.
 */
object RecurringAnchorBackfill {

    data class Result(val nextDate: Long, val anchorDay: Int)

    /** Pure: the anchor and cleaned nextDate for a stored [nextDate]; null if it is not a valid date. */
    fun backfill(nextDate: Long, zoneId: ZoneId): Result? = runCatching {
        val date = Instant.ofEpochMilli(nextDate).atZone(zoneId).toLocalDate()
        val startOfDay = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val offset = nextDate - startOfDay
        if (offset in 1L..31L) Result(startOfDay, offset.toInt()) else Result(nextDate, Cadence.defaultAnchorDay(date))
    }.getOrNull()

    /** Fills anchorDay for every recurring rule that has none. Idempotent; no-op without the column. */
    fun apply(db: SupportSQLiteDatabase, zoneId: ZoneId) {
        if ("anchorDay" !in db.columnNames("recurring_rules")) return
        val rows = mutableListOf<Pair<Long, Long>>()
        db.query("SELECT id, nextDate FROM recurring_rules WHERE anchorDay IS NULL").use { c ->
            while (c.moveToNext()) rows += c.getLong(0) to c.getLong(1)
        }
        for ((id, nextDate) in rows) {
            val result = backfill(nextDate, zoneId) ?: continue
            db.execSQL(
                "UPDATE recurring_rules SET anchorDay = ?, nextDate = ? WHERE id = ?",
                arrayOf<Any>(result.anchorDay, result.nextDate, id)
            )
        }
    }
}
