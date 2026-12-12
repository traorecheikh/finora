package com.finora.app.vm

import com.finora.app.domain.model.Goal
import com.finora.app.features.goals.GoalAllocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalAllocationTest {

    private fun goal(id: Long, target: Long, priority: Int = 0, current: Long = 0L, deadline: Long? = null) =
        Goal(id = id, name = "g$id", targetAmount = target, priority = priority, currentAmount = current, deadline = deadline, createdAt = 0L)

    @Test
    fun `leftover balance is never given to two goals`() {
        val goals = listOf(goal(1, 100_000, priority = 0), goal(2, 100_000, priority = 1), goal(3, 100_000, priority = 2))
        val result = GoalAllocation.allocate(goals, balance = 150_000)
        assertEquals(100_000L, result[1]!!.allocated)
        assertEquals(50_000L, result[2]!!.allocated)
        assertEquals(0L, result[3]!!.allocated)
        assertEquals(150_000L, result.values.sumOf { it.allocated })
        assertTrue(result[1]!!.isCompleted)
        assertFalse(result[2]!!.isCompleted)
    }

    @Test
    fun `total allocation never exceeds balance and negative balance allocates nothing`() {
        val goals = listOf(goal(1, 50_000), goal(2, 50_000, priority = 1))
        assertEquals(60_000L, GoalAllocation.allocate(goals, 60_000).values.sumOf { it.reserved })
        assertEquals(0L, GoalAllocation.allocate(goals, -10_000).values.sumOf { it.reserved })
    }

    private fun closed(id: Long, target: Long, kept: Long = target) =
        goal(id, target).copy(isCompleted = true, currentAmount = kept)

    @Test
    fun `a reached goal stays reached when the balance drops`() {
        val goals = listOf(closed(1, 150_000), goal(2, 500_000))
        val r = GoalAllocation.allocate(goals, 100_000)
        assertTrue(r[1]!!.isCompleted)
        assertEquals(150_000L, r[1]!!.allocated)
        assertEquals(100_000L, r[1]!!.reserved)
        assertEquals(0L, r[2]!!.allocated)
    }

    @Test
    fun `a closed goal keeps its money aside before open goals`() {
        val r = GoalAllocation.allocate(listOf(goal(1, 500_000), closed(2, 150_000)), 400_000)
        assertEquals(150_000L, r[2]!!.reserved)
        assertEquals(250_000L, r[1]!!.allocated)
    }

    @Test
    fun `money used frees it for the other goals, the goal stays reached`() {
        val released = GoalAllocation.release(closed(1, 150_000))
        val r = GoalAllocation.allocate(listOf(released, goal(2, 500_000)), 400_000)
        assertTrue(r[1]!!.isCompleted)
        assertEquals(0L, r[1]!!.reserved)
        assertEquals(400_000L, r[2]!!.allocated)
    }

    @Test
    fun `goals the balance covers are closed once, with their target kept aside`() {
        val goals = listOf(goal(1, 100_000), goal(2, 300_000), closed(3, 50_000))
        val toClose = GoalAllocation.toClose(goals, 200_000)
        assertEquals(listOf(1L), toClose.map { it.id })
        assertTrue(toClose[0].isCompleted)
        assertEquals(100_000L, toClose[0].currentAmount)
    }

    @Test
    fun `raising a reached goal's target opens it again`() {
        val edited = GoalAllocation.edit(closed(1, 150_000), "g1", 200_000, null)
        assertFalse(edited.isCompleted)
        assertEquals(0L, edited.currentAmount)
        val lowered = GoalAllocation.edit(closed(1, 150_000), "g1", 100_000, null)
        assertTrue(lowered.isCompleted)
        assertEquals(100_000L, lowered.currentAmount)
    }

    @Test
    fun `a deadline does not take money from an older goal`() {
        // Setting a date on goal 2 must not empty goal 1 (it used to drop a reached goal to 0).
        val goals = listOf(goal(1, 100_000), goal(2, 100_000, deadline = 1_000L))
        val result = GoalAllocation.allocate(goals, 100_000)
        assertEquals(100_000L, result[1]!!.allocated)
        assertEquals(0L, result[2]!!.allocated)
    }

    @Test
    fun `zero target is neither completed nor NaN`() {
        val result = GoalAllocation.allocate(listOf(goal(1, 0)), 1_000_000)[1]!!
        assertFalse(result.isCompleted)
        assertFalse(result.hasValidTarget)
        assertEquals(0f, result.fraction)
        assertFalse(result.fraction.isNaN())
    }
}
