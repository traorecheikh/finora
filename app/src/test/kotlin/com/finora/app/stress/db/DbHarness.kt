package com.finora.app.stress.db

import com.finora.app.core.compat.format

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.finora.app.data.local.Converters
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import java.io.Closeable
import java.math.BigInteger
import java.security.MessageDigest
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import java.util.TimeZone
import kotlin.random.Random

/** Dakar (UTC+0, no DST): the app's target zone. Every stress test runs in it. */
val DAKAR: ZoneId = ZoneId.of("Africa/Dakar")

fun useDakar() {
    TimeZone.setDefault(TimeZone.getTimeZone(DAKAR.id))
}

fun LocalDate.ms(zone: ZoneId = DAKAR): Long = atStartOfDay(zone).toInstant().toEpochMilli()

/** In-memory Room database (real SQLite through Robolectric's native mode) plus fast bulk loaders. */
class DbHarness : Closeable {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db: FinoraDatabase = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val txDao: TransactionDao get() = db.transactionDao()
    private val converters = Converters()

    fun insertCategories(categories: List<Category>) = runBlocking {
        categories.forEach { db.categoryDao().insertCategory(it) }
    }

    /** Batched inserts (10k rows per SQL transaction) through one compiled statement. */
    fun bulkInsert(rows: List<Transaction>, batch: Int = 10_000) {
        val w = db.openHelper.writableDatabase
        val st = w.compileStatement(
            "INSERT INTO transactions (id, occurredAt, amountPositive, type, categoryId, merchant, " +
                "normalizedMerchant, note, recurringRuleId, source, metadata) VALUES (?,?,?,?,?,?,?,?,?,?,?)"
        )
        rows.chunked(batch).forEach { chunk ->
            w.beginTransaction()
            try {
                for (t in chunk) {
                    st.clearBindings()
                    if (t.id == 0L) st.bindNull(1) else st.bindLong(1, t.id)
                    st.bindLong(2, t.occurredAt)
                    st.bindLong(3, t.amountPositive)
                    st.bindString(4, t.type.name)
                    st.bindLong(5, t.categoryId)
                    t.merchant?.let { st.bindString(6, it) } ?: st.bindNull(6)
                    t.normalizedMerchant?.let { st.bindString(7, it) } ?: st.bindNull(7)
                    t.note?.let { st.bindString(8, it) } ?: st.bindNull(8)
                    t.recurringRuleId?.let { st.bindLong(9, it) } ?: st.bindNull(9)
                    st.bindString(10, t.source)
                    converters.fromMap(t.metadata)?.let { st.bindString(11, it) } ?: st.bindNull(11)
                    st.executeInsert()
                }
                w.setTransactionSuccessful()
            } finally {
                w.endTransaction()
            }
        }
        st.close()
    }

    /** Order-sensitive SHA-256 of every row of every user table (rowid order). */
    fun tableHashes(): Map<String, String> {
        val w = db.openHelper.readableDatabase
        val tables = mutableListOf<String>()
        w.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' " +
                "AND name NOT IN ('android_metadata','room_master_table') ORDER BY name"
        ).use { c -> while (c.moveToNext()) tables += c.getString(0) }
        return tables.associateWith { table ->
            val md = MessageDigest.getInstance("SHA-256")
            var n = 0
            w.query("SELECT * FROM `$table` ORDER BY rowid").use { c ->
                while (c.moveToNext()) {
                    n++
                    for (i in 0 until c.columnCount) {
                        val cell = when (c.getType(i)) {
                            android.database.Cursor.FIELD_TYPE_NULL -> "N"
                            android.database.Cursor.FIELD_TYPE_INTEGER -> "I" + c.getLong(i)
                            android.database.Cursor.FIELD_TYPE_FLOAT -> "F" + c.getDouble(i)
                            android.database.Cursor.FIELD_TYPE_BLOB -> "B" + c.getBlob(i).contentToString()
                            else -> "S" + c.getString(i)
                        }
                        md.update(cell.toByteArray()); md.update(0)
                    }
                    md.update(1)
                }
            }
            "$n:" + md.digest().joinToString("") { "%02x".format(it) }.take(16)
        }
    }

    override fun close() = db.close()
}

fun TransactionDao.getCurrentBalanceBlocking(): Long = runBlocking { getCurrentBalance() }

/** Deterministic synthetic ledger: random rows plus adversarial blocks. */
object DataGen {
    val CATEGORY_NAMES = listOf(
        "Courses", "Transport", "Logement", "Santé", "Éducation", "Café & Thé", "Restaurant",
        "Factures", "Services", "Shopping", "Loisirs", "Salaire", "Épargne", "Dons", "Famille",
        "Téléphone", "Électricité", "Assurance", "Autre", "Sans catégorie"
    )
    val MERCHANTS = listOf(
        "Café Touba", "Boulangerie Épi d'Or", "ORANGE MONEY", "Auchan Sénégal", "Total Énergies",
        "SENELEC", "Sen'Eau", "Yango", "Pharmacie Guigon", "Marché Kermel", "Wave", "Free Sénégal",
        "École Mariama Bâ", "Station Shell", "Résidence Ngor", "Chez Loutcha", "Élégance Couture",
        "Dakar Dem Dikk", "Clinique Pasteur", "Supermarché Casino"
    ) + (1..180).map { "Commerce n°$it" }

    const val MAX_AMOUNT = 1_000_000_000_000L
    /** Fixed instant shared by the "same timestamp" block. */
    val SAME_TS: Long = LocalDate.of(2025, 6, 15).ms() + 12 * 3_600_000L

    fun categories(): List<Category> = CATEGORY_NAMES.mapIndexed { i, n -> Category(id = i + 1L, name = n) }

    /**
     * [n] transactions over the last 5 years (none in the future), ids 1..n:
     *  ~1% at MAX_AMOUNT, ~1% at the very same millisecond, ~3% on period boundaries
     *  (first ms of a month/year/Monday, last ms before it), the rest random.
     */
    fun transactions(n: Int, seed: Long = 42L, today: LocalDate = LocalDate.now(DAKAR)): List<Transaction> {
        val rnd = Random(seed)
        val endMs = today.plusDays(1).ms() - 1 // last ms of today
        val startMs = today.minusYears(5).ms()
        val boundaries = buildList {
            var m = today.minusYears(5).withDayOfMonth(1)
            while (!m.isAfter(today)) {
                add(m.ms()); add(m.ms() - 1); add(m.ms() + 1)
                m = m.plusMonths(1)
            }
            var w = today.minusWeeks(60).let { it.minusDays(it.dayOfWeek.value - 1L) }
            while (!w.isAfter(today)) { add(w.ms()); add(w.ms() - 1); w = w.plusWeeks(1) }
        }.filter { it in startMs..endMs }
        return List(n) { i ->
            val kind = rnd.nextInt(100)
            val occurredAt = when (kind) {
                0 -> SAME_TS
                1, 2, 3 -> boundaries[rnd.nextInt(boundaries.size)]
                else -> startMs + (rnd.nextDouble() * (endMs - startMs)).toLong()
            }
            val amount = when {
                kind == 4 -> MAX_AMOUNT
                rnd.nextInt(10) == 0 -> 1L + rnd.nextLong(100L)
                else -> 100L + rnd.nextLong(2_000_000L)
            }
            val merchant = if (rnd.nextInt(10) == 0) null else MERCHANTS[rnd.nextInt(MERCHANTS.size)]
            Transaction(
                id = i + 1L,
                occurredAt = occurredAt,
                amountPositive = amount,
                type = if (rnd.nextInt(10) < 3) TransactionType.INCOME else TransactionType.EXPENSE,
                categoryId = 1L + rnd.nextInt(CATEGORY_NAMES.size),
                merchant = merchant,
                normalizedMerchant = merchant?.trim()?.lowercase(),
                note = if (rnd.nextInt(4) == 0) "note ${rnd.nextInt(1000)} électricité" else null,
                source = "manual"
            )
        }
    }
}

/** Independent arithmetic: BigInteger, never Long. */
object Oracle {
    fun signed(t: Transaction): BigInteger =
        BigInteger.valueOf(t.amountPositive).let { if (t.type == TransactionType.INCOME) it else it.negate() }

    fun balance(rows: List<Transaction>, pred: (Transaction) -> Boolean = { true }): BigInteger =
        rows.fold(BigInteger.ZERO) { acc, t -> if (pred(t)) acc + signed(t) else acc }

    fun total(rows: List<Transaction>, type: TransactionType, pred: (Transaction) -> Boolean = { true }): BigInteger =
        rows.fold(BigInteger.ZERO) { acc, t -> if (t.type == type && pred(t)) acc + BigInteger.valueOf(t.amountPositive) else acc }
}

/** Appends to app/build/stress-db/report.log (survives concurrent Gradle runs that wipe test-results). */
object StressLog {
    private val file = java.io.File("build/stress-db/report.log").apply { parentFile?.mkdirs() }

    @Synchronized
    fun line(s: String) {
        println(s)
        file.appendText(s + "\n")
    }

    fun watcher(): org.junit.rules.TestWatcher = object : org.junit.rules.TestWatcher() {
        override fun starting(d: org.junit.runner.Description) = line("[stress-db] >>> ${d.className.substringAfterLast('.')}.${d.methodName}")
        override fun succeeded(d: org.junit.runner.Description) = line("[stress-db] PASS ${d.methodName}")
        override fun failed(e: Throwable, d: org.junit.runner.Description) =
            line("[stress-db] FAIL ${d.methodName}: ${e.javaClass.simpleName}: ${e.message?.take(3000)}")
    }
}

/** Timing + peak-heap recorder; lines are grep-able in the test XML reports ("[stress-db]"). */
object Metrics {
    data class Entry(val label: String, val n: Int, val ms: Double, val ok: Boolean?, val peakMb: Long?)

    val entries = mutableListOf<Entry>()

    fun <T> time(label: String, n: Int, check: ((T) -> Boolean)? = null, block: () -> T): T {
        val t0 = System.nanoTime()
        val r = block()
        val ms = (System.nanoTime() - t0) / 1e6
        val ok = check?.invoke(r)
        entries += Entry(label, n, ms, ok, null)
        StressLog.line("[stress-db] %-48s N=%-8d %10.2f ms %s".format(label, n, ms, ok?.let { if (it) "OK" else "MISMATCH" } ?: ""))
        return r
    }

    /** Runs [block] and reports the peak heap used during it (sampled every 2 ms; GC'd baseline). */
    fun <T> timeWithPeak(label: String, n: Int, block: () -> T): T {
        val rt = Runtime.getRuntime()
        System.gc()
        val base = rt.totalMemory() - rt.freeMemory()
        val peakRef = java.util.concurrent.atomic.AtomicLong(base)
        val running = com.finora.app.core.compat.AtomicBoolean(true)
        val sampler = Thread {
            while (running.get()) {
                peakRef.accumulateAndGet(rt.totalMemory() - rt.freeMemory()) { a, b -> maxOf(a, b) }
                try { Thread.sleep(2) } catch (_: InterruptedException) { break }
            }
        }.apply { isDaemon = true; start() }
        val t0 = System.nanoTime()
        val r = try { block() } finally { running.set(false); sampler.join() }
        val peak = peakRef.get()
        val ms = (System.nanoTime() - t0) / 1e6
        val peakMb = (peak - base).coerceAtLeast(0) / (1024 * 1024)
        entries += Entry(label, n, ms, null, peakMb)
        StressLog.line("[stress-db] %-48s N=%-8d %10.2f ms  peak+heap=%d MB (abs %d MB)".format(label, n, ms, peakMb, peak / (1024 * 1024)))
        return r
    }
}
