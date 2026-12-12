package com.finora.app.stress.scale

import com.finora.app.core.compat.currentTimeMillis

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.forecast.PredictSalaryUseCase
import com.finora.app.features.bilan.BilanUiState
import com.finora.app.features.bilan.BilanViewModel
import com.finora.app.features.goals.GoalDetailViewModel
import com.finora.app.stress.FakeCategoryRepo
import com.finora.app.stress.FakeRuleRepo
import com.finora.app.stress.FakeTxRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.math.BigInteger
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ChronoUnit
import kotlin.random.Random

/**
 * Money math that lives inside ViewModels (Bilan month/year totals and top categories, goal
 * detail effort). Robolectric only provides the main looper and a Context for PreferenceManager.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ViewModelMathScaleTest : DakarTest() {

    private fun <T> await(flow: StateFlow<T>, timeoutMs: Long = 120_000, done: (T) -> Boolean): T {
        var latest: T = flow.value
        val job = CoroutineScope(Dispatchers.Unconfined).launch { flow.collect { latest = it } }
        val deadline = currentTimeMillis() + timeoutMs
        while (!done(latest)) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
            check(currentTimeMillis() < deadline) { "timeout, last=$latest" }
        }
        job.cancel()
        return latest
    }

    private class GoalRepo(goals: List<Goal>) : GoalRepository {
        val flow = MutableStateFlow(goals)
        override fun getAllGoals() = flow
        override suspend fun insertGoal(goal: Goal) {}
        override suspend fun updateGoal(goal: Goal) {}
        override suspend fun updateGoalPriority(id: Long, priority: Int) {}
        override suspend fun deleteGoal(goal: Goal) {}
        override suspend fun deleteAll() {}
    }

    private fun bilan(rows: List<Transaction>, categories: List<Category>): BilanUiState {
        val repo = FakeTxRepo(); runBlocking { repo.insertTransactions(rows) }
        val vm = BilanViewModel(repo, FakeRuleRepo(emptyList()), FakeCategoryRepo(categories), com.finora.app.stress.FakeDebtRepo(),
            PreferenceManager(ApplicationProvider.getApplicationContext()), ComputeForecastUseCase(), PredictSalaryUseCase())
        return await(vm.uiState) { it.isLoaded }
    }

    @Test fun `Bilan - month, year, top-5 categories and Jan-1 balance equal the oracle for 1M past transactions`() {
        val today = LocalDate.now(zone)
        val rnd = Random(103)
        val cats = (1L..40L).map { Category(id = it, name = "c$it") }
        val rows = List(1_000_000) { i ->
            val amount = when (i % 500) { 0 -> 999_999_999_999L; 1 -> 1L; else -> rnd.nextLong(1, 3_000_000) }
            tx(today.minusDays(rnd.nextLong(0, 399)), amount, if (i % 6 == 0) TransactionType.INCOME else TransactionType.EXPENSE,
                cat = rnd.nextLong(1, 41), hour = rnd.nextInt(24), minute = rnd.nextInt(60), id = i + 1L)
        }
        val t0 = System.nanoTime()
        val s = bilan(rows, cats)
        println("SCALE bilan n=1000000 time=${(System.nanoTime() - t0) / 1_000_000}ms (incl. VM + forecast)")

        val m0 = startMs(today.withDayOfMonth(1)); val m1 = startMs(today.withDayOfMonth(1).plusMonths(1))
        val y0 = startMs(LocalDate.of(today.year, 1, 1)); val y1 = startMs(LocalDate.of(today.year + 1, 1, 1))
        var mIn = BigInteger.ZERO; var mOut = BigInteger.ZERO; var yIn = BigInteger.ZERO; var yOut = BigInteger.ZERO
        var bal = BigInteger.ZERO; var beforeYear = BigInteger.ZERO
        val byCat = HashMap<Long, BigInteger>()
        for (r in rows) {
            val a = big(r.amountPositive); val signed = if (r.type == TransactionType.INCOME) a else -a
            bal += signed
            if (r.occurredAt < y0) beforeYear += signed
            if (r.occurredAt in m0 until m1) {
                if (r.type == TransactionType.INCOME) mIn += a else { mOut += a; byCat[r.categoryId] = (byCat[r.categoryId] ?: BigInteger.ZERO) + a }
            }
            if (r.occurredAt in y0 until y1) { if (r.type == TransactionType.INCOME) yIn += a else yOut += a }
        }
        assertEquals(mOut.toLong(), s.monthSpent)
        assertEquals(mIn.toLong(), s.monthEarned)
        assertEquals(yIn.toLong(), s.yearEarned)
        assertEquals(yOut.toLong(), s.yearSpent)
        assertEquals(bal.toLong(), s.balance)
        assertEquals("Jan 1st balance", beforeYear.toLong(), s.yearStartBalance)
        val top = byCat.entries.sortedByDescending { it.value }.take(5).map { it.value.toLong() }
        assertEquals(top, s.topCategories.map { it.amount })
        // shares of the top categories never exceed the month's spending
        assertTrue(s.topCategories.sumOf { it.amount } <= s.monthSpent)
    }

    /**
     * Bilan says "Nothing is dated in the future" but the add sheet's date picker allows it: an
     * expense entered for next month is counted in this month's "Dépensé" (month window has no end).
     */
    @Test fun `fixed - Bilan counts an expense dated next month in this month's spending`() {
        val today = LocalDate.now(zone)
        val rows = listOf(
            tx(today, 10_000, id = 1),
            tx(today.withDayOfMonth(1).plusMonths(1).plusDays(4), 250_000, id = 2) // rent entered ahead of time
        )
        val s = bilan(rows, listOf(Category(id = 2, name = "Loyer")))
        assertEquals("this month's spending", 10_000L, s.monthSpent)
    }

    /**
     * Target 100 000, nothing saved, deadline in 90 days (3 months by the screen's 30.44-day month):
     * 3 x 33 333 = 99 999, so following the advice misses the target. Needed: ceil(100 000 / 3) = 33 334.
     */
    @Test fun `fixed - goal required monthly effort is floored and never reaches the target`() {
        val today = LocalDate.now(zone)
        val goal = Goal(id = 1, name = "Moto", targetAmount = 100_000, deadline = startMs(today.plusDays(90)), createdAt = 0)
        val vm = GoalDetailViewModel(GoalRepo(listOf(goal)), FakeTxRepo(), PreferenceManager(ApplicationProvider.getApplicationContext()), SavedStateHandle(mapOf("goalId" to 1L)))
        val s = await(vm.uiState) { !it.isLoading }
        val months = Math.ceil(ChronoUnit.DAYS.between(today, today.plusDays(90)) / 30.44).toLong()
        assertEquals(3L, months)
        assertEquals("ceil(100000 / 3)", 33_334L, s.requiredMonthlyEffort)
    }
}
