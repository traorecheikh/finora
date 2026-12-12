package com.finora.app.stress.scale

import com.finora.app.domain.model.Goal
import com.finora.app.features.goals.GoalAllocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import kotlin.random.Random

/** Flow 3: goals share the balance; reached goals close for good (no double counting). */
class GoalScaleTest : DakarTest() {

    /** Independent model of the documented rule (GoalAllocation KDoc), with BigInteger. */
    private fun oracleReserved(goals: List<Goal>, balance: Long): Map<Long, BigInteger> {
        val ordered = goals.sortedWith(compareBy<Goal> { it.priority }.thenBy { it.id })
        var pool = big(balance).max(BigInteger.ZERO)
        val out = LinkedHashMap<Long, BigInteger>()
        for (g in ordered.filter { it.isCompleted && it.targetAmount > 0 }) {
            val r = big(g.currentAmount).max(BigInteger.ZERO).min(big(g.targetAmount)).min(pool)
            out[g.id] = r; pool -= r
        }
        for (g in ordered.filter { it.id !in out }) {
            val r = big(g.targetAmount).max(BigInteger.ZERO).min(pool)
            out[g.id] = r; pool -= r
        }
        return out
    }

    @Test fun `100k balance changes on 1000 goals - matches oracle, never over the balance, reached never reopens`() {
        val rnd = Random(9)
        var goals = (1L..1000L).map { id ->
            val target = when (id % 5) { 0L -> 999_999_999_999L; 1L -> 1L; else -> rnd.nextLong(1, 10_000_000) }
            Goal(id = id, name = "g$id", targetAmount = target, priority = rnd.nextInt(3), createdAt = 0)
        }
        val everClosed = HashSet<Long>()
        repeat(100_000) { i ->
            val balance = when (i % 50) { 0 -> -5_000L; 1 -> 999_999_999_999L; else -> rnd.nextLong(0, 3_000_000_000L) }
            if (i % 997 == 0) goals = goals.map { if (it.isCompleted && rnd.nextBoolean()) GoalAllocation.release(it) else it }
            val r = GoalAllocation.allocate(goals, balance)
            val oracle = oracleReserved(goals, balance)
            goals.forEach { g -> assertEquals("goal ${g.id} op $i", oracle[g.id]!!.toLong(), r[g.id]!!.reserved) }
            assertTrue(r.values.sumOf { big(it.reserved) } <= big(balance).max(BigInteger.ZERO))
            val closing = GoalAllocation.toClose(goals, balance).associateBy { it.id }
            goals = goals.map { closing[it.id] ?: it }
            goals.filter { it.isCompleted }.forEach { everClosed += it.id }
            assertTrue("a reached goal never reopens on its own", everClosed.all { id -> goals.first { it.id == id }.isCompleted })
        }
    }

    @Test fun `allocation scale curve`() {
        val rnd = Random(2)
        Scale.curve("goal-allocate", build = { n ->
            List(n) { Goal(id = it.toLong(), name = "", targetAmount = rnd.nextLong(1, 1_000_000), currentAmount = rnd.nextLong(0, 1_000_000), isCompleted = rnd.nextInt(4) == 0, priority = rnd.nextInt(5), createdAt = 0) }
        }) { GoalAllocation.allocate(it, 50_000_000_000L) }
    }
}
