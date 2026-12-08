package com.finora.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RecurringAnchorBackfillTest {
    private val zone = ZoneId.of("Africa/Dakar")
    private val paris = ZoneId.of("Europe/Paris")

    private fun startOfDay(date: LocalDate, z: ZoneId = zone) = date.atStartOfDay(z).toInstant().toEpochMilli()

    @Test fun `encoded milliseconds become the anchor and nextDate is stripped to start of day`() {
        val feb28 = startOfDay(LocalDate.of(2026, 2, 28))
        val result = RecurringAnchorBackfill.backfill(feb28 + 31, zone)!!
        assertEquals(31, result.anchorDay)
        assertEquals(feb28, result.nextDate)
    }

    @Test fun `every encoded value 1 to 31 is recognised`() {
        val base = startOfDay(LocalDate.of(2026, 4, 30))
        for (anchor in 1..31) {
            val result = RecurringAnchorBackfill.backfill(base + anchor, zone)!!
            assertEquals(anchor, result.anchorDay)
            assertEquals(base, result.nextDate)
        }
    }

    @Test fun `plain start of day falls back to the day of nextDate unchanged`() {
        val apr15 = startOfDay(LocalDate.of(2026, 4, 15))
        assertEquals(RecurringAnchorBackfill.Result(apr15, 15), RecurringAnchorBackfill.backfill(apr15, zone))
    }

    @Test fun `plain month-end date backfills as month-end like the old fallback`() {
        val apr30 = startOfDay(LocalDate.of(2026, 4, 30))
        assertEquals(RecurringAnchorBackfill.Result(apr30, 31), RecurringAnchorBackfill.backfill(apr30, zone))
    }

    @Test fun `non-encoded time of day keeps nextDate and uses its day`() {
        val noon = startOfDay(LocalDate.of(2026, 3, 15)) + 12 * 3_600_000L
        assertEquals(RecurringAnchorBackfill.Result(noon, 15), RecurringAnchorBackfill.backfill(noon, zone))
        // 32 ms is outside the encoding range.
        val just = startOfDay(LocalDate.of(2026, 3, 15)) + 32
        assertEquals(RecurringAnchorBackfill.Result(just, 15), RecurringAnchorBackfill.backfill(just, zone))
    }

    @Test fun `start of day is computed in the given zone`() {
        val jan31Paris = startOfDay(LocalDate.of(2026, 1, 31), paris)
        val result = RecurringAnchorBackfill.backfill(jan31Paris + 31, paris)!!
        assertEquals(31, result.anchorDay)
        assertEquals(jan31Paris, result.nextDate)
    }
}
