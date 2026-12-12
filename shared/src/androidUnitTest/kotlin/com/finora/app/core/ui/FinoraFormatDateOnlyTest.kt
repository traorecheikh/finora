package com.finora.app.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.LocalDateTime
import com.finora.app.core.time.ZoneId

class FinoraFormatDateOnlyTest {
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 12, 10)
    private fun at(dt: LocalDateTime) = dt.atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `midnight entry has no time`() {
        val t = at(today.atStartOfDay())
        assertNull(t.formatTimeOrNullFr())
        assertEquals("aujourd'hui", t.formatRelativeDateTimeFr(today))
        assertEquals("hier", at(today.minusDays(1).atStartOfDay()).formatRelativeDateTimeFr(today))
    }

    @Test
    fun `real time is kept`() {
        val t = at(today.atTime(14, 30))
        assertEquals("14:30", t.formatTimeOrNullFr())
        assertEquals("aujourd'hui à 14:30", t.formatRelativeDateTimeFr(today))
    }

    @Test
    fun `one second past midnight is a real time`() {
        assertEquals("00:00", at(today.atTime(0, 0, 1)).formatTimeOrNullFr())
    }
}
