package com.finora.app.stress.scale

import com.finora.app.domain.model.Goal
import com.finora.app.features.goals.GoalAllocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.time.YearMonth
import kotlin.random.Random

/** Flow 3: goal contributions / withdrawals and the balance allocation (no double counting). */
class GoalScaleTest : DakarTest() {

    /** Independent waterfall from the documented rule (GoalAllocation KDoc), with BigInteger. */
    private fun oracleAllocate(goals: List<Goal>, balance: Long): Map<Long, BigInteger> {
        val ordered = goals.sortedWith(compareBy<Goal> { it.priority }.thenBy { it.deadline ?: Long.MAX_VALUE }.thenBy { it.id })
        var pool = big(balance).max(BigInteger.ZERO)
        val alloc = LinkedHashMap<Long, BigInteger>()
        for (g in ordered) {
            val target = big(g.targetAmount).max(BigInteger.ZERO)
            val e = big(g.currentAmount).max(BigInteger.ZERO).min(target).min(pool)
            alloc[g.id] = e; pool -= e
        }
        for (g in ordered) {
            val target = big(g.targetAmount).max(BigInteger.ZERO)
            val add = (target - alloc[g.id]!!).max(BigInteger.ZERO).min(pool)
            alloc[g.id] = alloc[g.id]!! + add; pool -= add
        }
        return alloc
    }

    @Test fun `1M contribute-withdraw ops on 1000 goals - earmark in 0-target and equals oracle`() {
        val rnd = Random(9)
        val goals = HashMap<Long, Goal>()
        val oracle = HashMap<Long, BigInteger>()
        for (id in 1L..1000L) {
            val target = when (id % 5) { 0L -> 999_999_999_999L; 1L -> 1L; else -> rnd.nextLong(1, 10_000_000) }
            goals[id] = Goal(id = id, name = "g$id", targetAmount = target, priority = rnd.nextInt(3), createdAt = 0)
            oracle[id] = BigInteger.ZERO
        }
        var month = YearMonth.of(2000, 1)
        val t0 = System.nanoTime()
        repeat(1_000_000) { i ->
            val id = rnd.nextLong(1, 1001)
            val g = goals[id]!!
            val amount = when (i % 50) { 0 -> 1L; 1 -> 999_999_999_999L; else -> rnd.nextLong(1, 5_000_000) }
            if (i % 10_000 == 0) month = month.plusMonths(1)
            val target = big(g.targetAmount)
            if (rnd.nextInt(3) == 0) {
                goals[id] = GoalAllocation.withdraw(g, amount)
                oracle[id] = (oracle[id]!! - big(amount)).max(BigInteger.ZERO)
            } else {
                goals[id] = GoalAllocation.contribute(g, amount, month)
                oracle[id] = (oracle[id]!! + big(amount)).min(target)
            }
            val now = goals[id]!!
            assertEquals("goal $id op $i", oracle[id]!!.toLong(), now.currentAmount)
            assertTrue(now.currentAmount in 0..now.targetAmount)
            assertEquals(now.currentAmount == now.targetAmount && now.targetAmount > 0, now.isCompleted)
        }
        println("SCALE goal-contribute ops=1000000 time=${(System.nanoTime() - t0) / 1_000_000}ms")

        // Allocation of the final state against many balances.
        val list = goals.values.toList()
        for (balance in listOf(Long.MIN_VALUE, -1L, 0L, 1L, 123_456_789L, 999_999_999_999L, Long.MAX_VALUE / 2, Long.MAX_VALUE)) {
            val p = GoalAllocation.allocate(list, balance)
            val o = oracleAllocate(list, balance)
            var sum = BigInteger.ZERO
            for (g in list) {
                assertEquals("balance=$balance goal ${g.id}", o[g.id]!!.toLong(), p[g.id]!!.allocated)
                assertTrue(p[g.id]!!.fraction in 0f..1f)
                sum += big(p[g.id]!!.allocated)
            }
            assertTrue("never counts money twice: $sum > $balance", sum <= big(balance).max(BigInteger.ZERO))
            // GoalsViewModel.unallocatedBalance formula must conserve: allocated + unallocated == max(0, balance)
            val unallocated = (balance.coerceAtLeast(0L) - p.values.sumOf { it.allocated }).coerceAtLeast(0L)
            assertEquals(big(balance).max(BigInteger.ZERO), sum + big(unallocated))
        }
    }

    @Test fun `allocation scale curve`() {
        val rnd = Random(2)
        Scale.curve("goal-allocate", build = { n ->
            List(n) { Goal(id = it.toLong(), name = "", targetAmount = rnd.nextLong(1, 1_000_000), currentAmount = rnd.nextLong(0, 1_000_000), priority = rnd.nextInt(5), createdAt = 0) }
        }) { GoalAllocation.allocate(it, 50_000_000_000L) }
    }

    @Test fun `streak - 30 years of monthly contributions`() {
        var g = Goal(id = 1, name = "x", targetAmount = Long.MAX_VALUE, createdAt = 0)
        var m = YearMonth.of(1996, 1)
        repeat(360) { k ->
            g = GoalAllocation.contribute(g, 1, m)
            g = GoalAllocation.contribute(g, 1, m) // same month: unchanged
            assertEquals(k + 1, g.streakCount)
            assertEquals(k + 1, GoalAllocation.effectiveStreak(g, m.plusMonths(1)))
            assertEquals(0, GoalAllocation.effectiveStreak(g, m.plusMonths(2)))
            m = m.plusMonths(1)
        }
    }

    /**
     * contribute() documents "The earmark is capped at the target"; current + amount overflows for
     * targets imported above Long.MAX/2 (not reachable from the 12-digit amount field).
     */
    @Test fun `fixed - contribute overflows near Long MAX and yields a negative earmark`() {
        val g = Goal(id = 1, name = "x", targetAmount = Long.MAX_VALUE, currentAmount = Long.MAX_VALUE / 2 + 10, createdAt = 0)
        val r = GoalAllocation.contribute(g, Long.MAX_VALUE / 2 + 10, YearMonth.of(2026, 12))
        assertTrue("earmark=${r.currentAmount}", r.currentAmount in 0..g.targetAmount)
    }
}
