package com.finora.app.features.recurring

import com.finora.app.domain.model.Cadence
import org.junit.Assert.assertEquals
import org.junit.Test
import com.finora.app.core.time.LocalDate

class RuleScheduleTest {
    private val today = LocalDate.of(2026, 12, 10)

    @Test fun `day still ahead this month starts this month`() =
        assertEquals(LocalDate.of(2026, 12, 14), RuleSchedule.nextOn(today, 14))

    @Test fun `day already passed starts next month`() =
        assertEquals(LocalDate.of(2027, 1, 5), RuleSchedule.nextOn(today, 5))

    @Test fun `today counts as this month`() =
        assertEquals(today, RuleSchedule.nextOn(today, 10))

    @Test fun `options offer this month and next month`() =
        assertEquals(
            listOf(LocalDate.of(2026, 12, 14), LocalDate.of(2027, 1, 14)),
            RuleSchedule.startOptions(today, 14),
        )

    @Test fun `31 clamps to month end`() {
        assertEquals(LocalDate.of(2027, 2, 28), RuleSchedule.nextOn(LocalDate.of(2027, 2, 3), 31))
        assertEquals(
            listOf(LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31)),
            RuleSchedule.startOptions(LocalDate.of(2027, 2, 3), 31),
        )
    }

    @Test fun `edited rule keeps its later date visible`() =
        assertEquals(
            listOf(LocalDate.of(2026, 12, 14), LocalDate.of(2027, 1, 14), LocalDate.of(2027, 3, 14)),
            RuleSchedule.startOptions(today, 14, LocalDate.of(2027, 3, 14)),
        )

    @Test fun `summary says the whole schedule`() {
        assertEquals(
            "Le 14 de chaque mois, à partir du 14 janvier 2027.",
            RuleSchedule.summary(Cadence.MONTHLY, 14, LocalDate.of(2027, 1, 14), today),
        )
        assertEquals(
            "Le dernier jour de chaque mois, à partir du 31 décembre.",
            RuleSchedule.summary(Cadence.MONTHLY, 31, LocalDate.of(2026, 12, 31), today),
        )
        assertEquals(
            "Le 1er de chaque mois, à partir du 1er janvier 2027.",
            RuleSchedule.summary(Cadence.MONTHLY, 1, LocalDate.of(2027, 1, 1), today),
        )
        assertEquals(
            "Chaque lundi, à partir du 14 décembre.",
            RuleSchedule.summary(Cadence.WEEKLY, 14, LocalDate.of(2026, 12, 14), today),
        )
    }

    @Test fun `starting today warns it is booked at once`() =
        assertEquals(
            "Le 10 de chaque mois, à partir d'aujourd'hui. Le premier paiement est ajouté à vos opérations dès aujourd'hui.",
            RuleSchedule.summary(Cadence.MONTHLY, 10, today, today),
        )
}
