package com.finora.app.features.goals

import com.finora.app.domain.model.Goal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ZoneOffset

class GoalDeadlineTest {

    private val today = LocalDate.of(2026, 12, 10)

    @Test
    fun `presets give exactly their number of months`() {
        listOf(3, 6, 12, 24).forEach { m ->
            assertEquals(m.toLong(), GoalDeadline.monthsLeft(today, today.plusMonths(m.toLong())))
        }
    }

    @Test
    fun `seven week deadline is two months, never zero`() {
        assertEquals(2L, GoalDeadline.monthsLeft(today, today.plusWeeks(7)))
    }

    @Test
    fun `deadline within the month counts as one month`() {
        assertEquals(1L, GoalDeadline.monthsLeft(today, today.plusDays(1)))
        assertEquals(1L, GoalDeadline.monthsLeft(today, today.plusDays(20)))
    }

    @Test
    fun `deadline today or past never divides by zero`() {
        assertEquals(1L, GoalDeadline.monthsLeft(today, today))
        assertEquals(1L, GoalDeadline.monthsLeft(today, today.minusMonths(3)))
        assertEquals(50_000L, GoalDeadline.monthlyEffort(50_000L, today, today.minusDays(1)))
    }

    @Test
    fun `month end start date rounds up`() {
        val jan31 = LocalDate.of(2027, 1, 31)
        assertEquals(1L, GoalDeadline.monthsLeft(jan31, LocalDate.of(2027, 2, 28)))
        assertEquals(3L, GoalDeadline.monthsLeft(jan31, jan31.plusMonths(3)))
    }

    @Test
    fun `monthly effort is rounded up so following it reaches the target`() {
        assertEquals(100_000L, GoalDeadline.monthlyEffort(300_000L, today, today.plusMonths(3)))
        assertEquals(33_334L, GoalDeadline.monthlyEffort(100_000L, today, today.plusMonths(3)))
        // 7 weeks: 2 months of saving.
        assertEquals(175_000L, GoalDeadline.monthlyEffort(350_000L, today, today.plusWeeks(7)))
    }

    @Test
    fun `monthly effort is zero when nothing is left and does not overflow`() {
        assertEquals(0L, GoalDeadline.monthlyEffort(0L, today, today.plusMonths(6)))
        assertEquals(0L, GoalDeadline.monthlyEffort(-5L, today, today.plusMonths(6)))
        val huge = Long.MAX_VALUE - 1
        val effort = GoalDeadline.monthlyEffort(huge, today, today.plusMonths(2))
        assertTrue(effort > 0L && effort * 2 >= huge)
    }

    @Test
    fun `label writes the date in words`() {
        assertEquals("15 août 2027", GoalDeadline.label(LocalDate.of(2027, 8, 15)))
        assertEquals("1er mars 2027", GoalDeadline.label(LocalDate.of(2027, 3, 1)))
    }

    @Test
    fun `picker utc millis map to the same day in any zone`() {
        val day = LocalDate.of(2027, 8, 15)
        val utc = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals(day, GoalDeadline.fromPickerMillis(utc))
        assertEquals(utc, GoalDeadline.toPickerMillis(day))
        // Stored deadline round-trips in a zone far from UTC.
        val zone = ZoneId.of("Pacific/Kiritimati")
        assertEquals(day, GoalDeadline.fromMillis(GoalDeadline.toMillis(day, zone), zone))
    }

    // ── Editing a goal ───────────────────────────────────────────────────────

    @Test
    fun `raising a reached target makes the goal active again`() {
        val phone = Goal(id = 1, name = "Téléphone", targetAmount = 300_000, currentAmount = 300_000, isCompleted = true)
        val edited = GoalAllocation.edit(phone, "Téléphone", 350_000, null)
        assertFalse(edited.isCompleted)
        assertEquals(0L, edited.currentAmount)
        val progress = GoalAllocation.allocate(listOf(edited), 300_000)[1]!!
        assertFalse(progress.isCompleted)
        assertEquals(50_000L, 350_000L - progress.allocated)
    }

    @Test
    fun `lowering the target of an open goal to what the balance covers reaches it`() {
        val goal = Goal(id = 1, name = "Voyage", targetAmount = 500_000)
        val edited = GoalAllocation.edit(goal, " Voyage court ", 200_000, 123L)
        assertEquals("Voyage court", edited.name)
        assertEquals(123L, edited.deadline)
        assertTrue(GoalAllocation.allocate(listOf(edited), 250_000)[1]!!.isCompleted)
        assertEquals(listOf(1L), GoalAllocation.toClose(listOf(edited), 250_000).map { it.id })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `editing to a zero target is refused`() {
        GoalAllocation.edit(Goal(id = 1, name = "X", targetAmount = 10), "X", 0, null)
    }
}

class GoalPaceTest {
    private val today = com.finora.app.core.time.LocalDate.of(2026, 12, 10)

    @org.junit.Test fun `on track when the monthly surplus covers the effort`() {
        val deadline = today.plusMonths(12)
        org.junit.Assert.assertTrue(GoalPace.isOnTrack(1_200_000, today, deadline, 100_000))
        org.junit.Assert.assertFalse(GoalPace.isOnTrack(1_200_000, today, deadline, 99_999))
        org.junit.Assert.assertFalse(GoalPace.isOnTrack(1_200_000, today, today.minusDays(1), 1_000_000))
    }

    @org.junit.Test fun `opening balance is not monthly money`() {
        val zone = com.finora.app.core.time.ZoneId.systemDefault()
        fun tx(amount: Long, type: com.finora.app.domain.model.TransactionType, source: String) = com.finora.app.domain.model.Transaction(
            occurredAt = today.atStartOfDay(zone).toInstant().toEpochMilli(), amountPositive = amount, type = type, categoryId = 1, source = source,
        )
        val txs = listOf(
            tx(1_500_000, com.finora.app.domain.model.TransactionType.INCOME, "initial"),
            tx(450_000, com.finora.app.domain.model.TransactionType.INCOME, "recurring"),
            tx(150_000, com.finora.app.domain.model.TransactionType.EXPENSE, "manual"),
        )
        org.junit.Assert.assertEquals(300_000L, GoalPace.monthlySurplus(txs, 1, today, zone))
    }

    @org.junit.Test fun `reach date rounds up whole months`() {
        org.junit.Assert.assertEquals(today.plusMonths(3), GoalPace.reachDate(250_000, today, 100_000))
        org.junit.Assert.assertEquals(null, GoalPace.reachDate(250_000, today, 0))
    }
}
