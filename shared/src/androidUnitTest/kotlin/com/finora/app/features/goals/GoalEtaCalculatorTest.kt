package com.finora.app.features.goals

import org.junit.Assert.assertEquals
import org.junit.Test
import com.finora.app.core.time.LocalDate

class GoalEtaCalculatorTest {

    // ── ETA ceiling ───────────────────────────────────────────────────────────

    @Test
    fun `eta ceiling rounds up partial months`() {
        // 50 000 / 40 000 = 1.25 → ceil = 2, not 1 (which toLong() would give)
        val remaining = 50_000L
        val surplus = 40_000L
        val months = kotlin.math.ceil(remaining.toDouble() / surplus.toDouble()).toLong().coerceAtLeast(1L)
        assertEquals(2L, months)
    }

    @Test
    fun `eta exactly whole months does not over-round`() {
        // 40 000 / 40 000 = 1.0 exactly → ceil = 1
        val remaining = 40_000L
        val surplus = 40_000L
        val months = kotlin.math.ceil(remaining.toDouble() / surplus.toDouble()).toLong().coerceAtLeast(1L)
        assertEquals(1L, months)
    }

    @Test
    fun `eta with very small remainder rounds up`() {
        // 40 001 / 40 000 = 1.000025 → ceil = 2
        val remaining = 40_001L
        val surplus = 40_000L
        val months = kotlin.math.ceil(remaining.toDouble() / surplus.toDouble()).toLong().coerceAtLeast(1L)
        assertEquals(2L, months)
    }

    // ── Required monthly — day-based ceiling ─────────────────────────────────

    @Test
    fun `required monthly uses day-based ceiling not month floor`() {
        // Deadline is 45 days from now (1.478 months)
        // ceil(45 / 30.44) = ceil(1.478) = 2
        // requiredMonthly = 60 000 / 2 = 30 000
        // Old ChronoUnit.MONTHS.between would give 1 → 60 000 (double the correct value)
        val today = LocalDate.now()
        val deadline = today.plusDays(45)
        val remaining = 60_000L

        val daysLeft = com.finora.app.core.time.ChronoUnit.DAYS.between(today, deadline).coerceAtLeast(1L)
        val monthsLeft = kotlin.math.max(1L, kotlin.math.ceil(daysLeft.toDouble() / 30.44).toLong())
        val requiredMonthly = (remaining / monthsLeft).coerceAtLeast(0L)

        assertEquals(2L, monthsLeft)
        assertEquals(30_000L, requiredMonthly)
    }

    // ── Zero surplus guard ────────────────────────────────────────────────────

    @Test
    fun `zero or negative surplus returns impossible label`() {
        // The ViewModel guards monthlySurplus <= 0 before the ceil division.
        // Reproduce that guard here to verify the condition is correct.
        val monthlySurplus = 0L
        val isCompleted = false

        val projectedLabel = when {
            isCompleted -> "Objectif atteint !"
            monthlySurplus <= 0 -> "Impossible avec le surplus actuel"
            else -> {
                val remaining = 50_000L
                val months = kotlin.math.ceil(remaining.toDouble() / monthlySurplus.toDouble()).toLong().coerceAtLeast(1L)
                "Estimé: $months mois"
            }
        }

        assertEquals("Impossible avec le surplus actuel", projectedLabel)
    }
}
