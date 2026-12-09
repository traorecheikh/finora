package com.finora.app.stress.db

import android.app.Application
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.usecase.backup.CreateSnapshotUseCase
import com.finora.app.domain.usecase.backup.RestoreSnapshotUseCase
import com.finora.app.domain.usecase.backup.SnapshotKind
import com.finora.app.domain.usecase.backup.SnapshotStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** CreateSnapshotUseCase + RestoreSnapshotUseCase: round trip, cost, and failure safety. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class BackupStressTest {

    @get:org.junit.Rule val watcher = StressLog.watcher()

    @Before fun zone() = useDakar()

    private class Kit(val h: DbHarness) {
        val store = SnapshotStore(h.context)
        val create = CreateSnapshotUseCase(h.db, store, PreferenceManager(h.context))
        val restore = RestoreSnapshotUseCase(h.db, create)
    }

    /** Every table populated, with REAL, NULL, unicode and max-amount values. */
    private fun populate(h: DbHarness, n: Int) {
        h.insertCategories(DataGen.categories())
        h.bulkInsert(DataGen.transactions(n).mapIndexed { i, t ->
            if (i % 97 == 0) t.copy(metadata = mapOf("debt_id" to "${i % 12}", "fee_amount" to "50"), recurringRuleId = null) else t
        })
        val db = h.db
        runBlocking {
            repeat(50) { i ->
                db.recurringRuleDao().insertRule(RecurringRule(label = "Règle $i", type = TransactionType.EXPENSE, amountPositive = 1_000L + i,
                    cadence = Cadence.values()[i % 6], nextDate = 1_800_000_000_000L + i, hypothesisAnnualGrowthRatePct = if (i % 3 == 0) 2.0 else 3.75,
                    anchorDay = if (i % 2 == 0) 31 else null, categoryId = if (i % 5 == 0) null else 2L))
                db.debtDao().insertDebt(Debt(label = "Dette $i", counterparty = "Ndèye", direction = DebtDirection.values()[i % 2],
                    originalAmount = DataGen.MAX_AMOUNT, remainingAmount = 12_345, createdAt = i.toLong(), interestRatePercent = if (i % 2 == 0) null else 12.5))
                db.goalDao().insertGoal(Goal(name = "Objectif é$i", targetAmount = 1_000_000, currentAmount = 10L * i, createdAt = 1))
                db.budgetDao().insertBudget(Budget(period = BudgetPeriod.values()[i % 2], scope = BudgetScope.CATEGORY, categoryId = 1L + i % 20,
                    limitAmount = 50_000, rolloverPolicy = RolloverPolicy.CARRYOVER, createdAt = 7))
            }
            db.merchantCategoryLearningDao().upsertLearning((0 until 500).map { MerchantCategoryLearning("marchand $it", 1L + it % 20, it, 99) })
        }
        val w = db.openHelper.writableDatabase
        repeat(200) { i ->
            w.execSQL("INSERT INTO wave_suggestions (amount, type, counterparty, fee, waveBalance, rawText, detectedAt, status) VALUES (?,?,?,?,?,?,?,?)",
                arrayOf<Any?>(5_000L + i, "EXPENSE", "Wave ${i}", if (i % 2 == 0) null else 50L, 123_456L, "Vous avez envoyé ${i} F", 1_700_000_000_000L + i, "PENDING"))
            w.execSQL("INSERT INTO health_score_history (score, recordedAt) VALUES (?, ?)", arrayOf<Any?>(i % 100, 1_700_000_000_000L + i))
        }
    }

    @Test fun round_trip_10k() = roundTrip(10_000)
    @Test fun round_trip_100k() = roundTrip(100_000)
    @Test fun round_trip_1M() = roundTrip(1_000_000)

    private fun roundTrip(n: Int) {
        DbHarness().use { h ->
            populate(h, n)
            val kit = Kit(h)
            val before = h.tableHashes()
            val rulesBefore = effectiveRules(h)
            val file = try {
                Metrics.timeWithPeak("CreateSnapshotUseCase", n) { runBlocking { kit.create(SnapshotKind.REGULAR) } }.getOrThrow()
            } catch (e: OutOfMemoryError) {
                StressLog.line("[stress-db] CreateSnapshot OOM at N=$n (heap max ${Runtime.getRuntime().maxMemory() shr 20} MB)"); throw e
            }
            StressLog.line("[stress-db] snapshot file N=$n size=${file.length() / 1024} KB (${file.length() / n} B/tx)")

            // Scramble the DB so the restore has to put everything back.
            runBlocking { h.txDao.deleteAllTransactions(); h.db.goalDao().deleteAllGoals() }
            assertNotEquals(before, h.tableHashes())

            val result = try {
                Metrics.timeWithPeak("RestoreSnapshotUseCase (incl. safety snapshot)", n) { runBlocking { kit.restore(file) } }
            } catch (e: OutOfMemoryError) {
                StressLog.line("[stress-db] Restore OOM at N=$n"); throw e
            }
            assertTrue("restore failed: ${result.exceptionOrNull()?.cause}", result.isSuccess)
            val restored = h.tableHashes()
            // recurring_rules: RecurringAnchorBackfill runs on every restore and fills NULL anchorDay
            // (schedule-neutral); compare it on the effective anchor instead of raw bytes.
            val diff = before.keys.filter { it != "recurring_rules" && before[it] != restored[it] }.map { "$it ${before[it]} -> ${restored[it]}" }
            assertEquals("tables differ after restore: $diff", emptyList<String>(), diff)
            assertEquals(rulesBefore, effectiveRules(h))
            StressLog.line("[stress-db]   recurring_rules raw hash ${before["recurring_rules"]} -> ${restored["recurring_rules"]} (anchorDay backfilled)")
            // Every row still decodes through Room and the balance matches.
            assertEquals(n, runBlocking { h.txDao.getAllTransactions().first() }.size)
        }
    }

    @Test
    fun corrupt_or_invalid_files_leave_db_untouched_100k() {
        DbHarness().use { h ->
            populate(h, 100_000)
            val kit = Kit(h)
            val good = runBlocking { kit.create(SnapshotKind.REGULAR) }.getOrThrow()
            val text = good.readText()
            val before = h.tableHashes()
            val dir = File(h.context.cacheDir, "bad").apply { mkdirs() }
            fun bad(name: String, content: String) = File(dir, name).apply { writeText(content) }

            val cases = mapOf(
                "truncated" to bad("t.json", text.substring(0, text.length / 2)),
                "empty" to bad("e.json", ""),
                "not json" to bad("n.json", "\u0000\u0001garbage"),
                "newer schema" to bad("v.json", text.replaceFirst("\"schemaVersion\":18", "\"schemaVersion\":99")),
                // Last transaction row violates NOT NULL: the inserts before it must roll back.
                "null amount in last row" to bad("a.json", text.replaceLast("\"amountPositive\":", "\"amountPositive\":null,\"x\":")),
                "duplicate id" to bad("d.json", text.replaceFirst("\"transactions\":[{\"id\":1,", "\"transactions\":[{\"id\":2,")),
            )
            for ((label, f) in cases) {
                val r = Metrics.time("Restore rejected: $label", 100_000) { runBlocking { kit.restore(f) } }
                assertTrue("$label should fail", r.isFailure)
                assertEquals("$label touched the DB", before, h.tableHashes())
            }
        }
    }

    /**
     * Restore copies values verbatim: a TEXT enum that is not a TransactionType is accepted, and
     * afterwards every Room read of the transactions table throws (Converters.toTransactionType).
     */
    @Test
    fun `fixed - restore accepts an invalid transaction type and every later read crashes`() {
        DbHarness().use { h ->
            populate(h, 1_000)
            val kit = Kit(h)
            val text = runBlocking { kit.create(SnapshotKind.REGULAR) }.getOrThrow().readText()
            val txStart = text.indexOf("\"transactions\":[")
            val i = text.indexOf("\"type\":\"EXPENSE\"", txStart)
            val tampered = text.substring(0, i) + "\"type\":\"expense\"" + text.substring(i + "\"type\":\"EXPENSE\"".length)
            val f = File(h.context.cacheDir, "type.json").apply { writeText(tampered) }
            val r = runBlocking { kit.restore(f) }
            val read = runCatching { runBlocking { h.txDao.getAllTransactions().first() } }
            StressLog.line("[stress-db] restore=${r.isSuccess} read=${read.exceptionOrNull()}")
            // Expected: either the restore is rejected, or the data stays readable.
            assertTrue("restore succeeded but reads now fail: ${read.exceptionOrNull()}", r.isFailure || read.isSuccess)
        }
    }

    private fun effectiveRules(h: DbHarness) = runBlocking { h.db.recurringRuleDao().getAllRules().first() }
        .map { it.copy(anchorDay = it.effectiveAnchorDay(DAKAR)) }.sortedBy { it.id }

    private fun String.replaceLast(old: String, new: String): String {
        val i = lastIndexOf(old)
        return if (i < 0) this else substring(0, i) + new + substring(i + old.length)
    }
}
