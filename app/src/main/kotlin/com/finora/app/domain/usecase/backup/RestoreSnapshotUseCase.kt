package com.finora.app.domain.usecase.backup

import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteStatement
import com.finora.app.data.local.Converters
import com.finora.app.data.local.FinoraDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Restore failure with a short French message for the UI. */
class RestoreException(val userMessage: String, cause: Throwable? = null) : Exception(userMessage, cause)

data class RestoreSummary(val restoredRows: Int, val safetySnapshot: File)

/**
 * Restores a snapshot safely:
 *  1. reads and validates the whole file first (nothing is touched if it is unreadable);
 *  2. takes an automatic safety snapshot of the current data (aborts if that fails);
 *  3. wipes and re-inserts inside ONE Room transaction and checks row counts;
 *     any error rolls everything back, so the user never ends up with a half-empty database.
 * Files are streamed row by row, so a 1M-row backup never sits in memory.
 */
class RestoreSnapshotUseCase @Inject constructor(
    private val database: FinoraDatabase,
    private val createSnapshotUseCase: CreateSnapshotUseCase
) {
    private val converters = Converters()

    suspend operator fun invoke(content: String): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        val tmp = runCatching { File.createTempFile("finora_restore_", ".json").apply { writeText(content) } }
            .getOrElse { return@withContext Result.failure(RestoreException(MSG_UNREADABLE, it)) }
        try { invoke(tmp) } finally { tmp.delete() }
    }

    suspend operator fun invoke(file: File): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        try {
            if (!file.canRead()) throw RestoreException(MSG_UNREADABLE)
            val header = scan(file)
            val currentVersion = database.openHelper.readableDatabase.version
            if (header.schemaVersion > currentVersion) throw RestoreException(MSG_NEWER)

            val safety = createSnapshotUseCase(SnapshotKind.SAFETY).getOrElse {
                throw RestoreException(MSG_SAFETY_FAILED, it)
            }

            val restored = database.withTransaction {
                val db = database.openHelper.writableDatabase
                val count = applyStreaming(db, file)
                // A value Room cannot convert would make every later read crash: refuse the
                // file and roll back instead.
                checkConvertible(db)
                count
            }
            Result.success(RestoreSummary(restored, safety))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: RestoreException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(RestoreException(MSG_FAILED, e))
        }
    }

    private class Header(val schemaVersion: Int)

    /**
     * First pass: checks the whole file is valid JSON of the expected shape without keeping any
     * row in memory, and reads the header.
     */
    private fun scan(file: File): Header {
        var format: String? = null
        var schemaVersion: Int? = null
        var hasTables = false
        try {
            JsonReader(file.bufferedReader()).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "format" -> format = r.nextString()
                        "schemaVersion" -> schemaVersion = r.nextInt()
                        "tables" -> {
                            hasTables = true
                            r.beginObject()
                            while (r.hasNext()) {
                                r.nextName()
                                r.beginArray()
                                while (r.hasNext()) readRow(r)
                                r.endArray()
                            }
                            r.endObject()
                        }
                        else -> r.skipValue()
                    }
                }
                r.endObject()
                if (r.peek() != JsonToken.END_DOCUMENT) throw RestoreException(MSG_INVALID)
            }
        } catch (e: RestoreException) {
            throw e
        } catch (e: Exception) {
            throw RestoreException(MSG_INVALID, e)
        }
        if (!hasTables || format != FinoraSnapshotV2.FORMAT || schemaVersion == null) throw RestoreException(MSG_INVALID)
        return Header(schemaVersion = schemaVersion!!)
    }

    /** One row as column -> SQL value (Long, Double, String, ByteArray or null). */
    private fun readRow(r: JsonReader): Map<String, Any?> {
        val row = HashMap<String, Any?>()
        r.beginObject()
        while (r.hasNext()) {
            val name = r.nextName()
            row[name] = when (r.peek()) {
                JsonToken.NULL -> { r.nextNull(); null }
                JsonToken.NUMBER -> r.nextString().let { it.toLongOrNull() ?: it.toDouble() }
                JsonToken.STRING -> r.nextString()
                JsonToken.BOOLEAN -> if (r.nextBoolean()) 1L else 0L
                JsonToken.BEGIN_OBJECT -> {
                    var blob: ByteArray? = null
                    r.beginObject()
                    while (r.hasNext()) {
                        if (r.nextName() == CreateSnapshotUseCase.BLOB_KEY) blob = Base64.decode(r.nextString(), Base64.NO_WRAP)
                        else throw RestoreException(MSG_INVALID)
                    }
                    r.endObject()
                    blob ?: throw RestoreException(MSG_INVALID)
                }
                else -> throw RestoreException(MSG_INVALID)
            }
        }
        r.endObject()
        return row
    }

    /** Second pass, inside the transaction: wipe every table, then insert rows as they are read. */
    private fun applyStreaming(db: SupportSQLiteDatabase, file: File): Int {
        val existing = database.userTables().toSet()
        existing.forEach { db.execSQL("DELETE FROM `$it`") }
        val now = System.currentTimeMillis()
        var total = 0
        JsonReader(file.bufferedReader()).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                if (r.nextName() != "tables") { r.skipValue(); continue }
                r.beginObject()
                while (r.hasNext()) {
                    val table = r.nextName()
                    if (table !in existing) throw RestoreException(MSG_INVALID)
                    val inserter = RowInserter(db, table, tableColumns(db, table), now)
                    var rows = 0
                    r.beginArray()
                    while (r.hasNext()) {
                        inserter.insert(readRow(r))
                        rows++
                    }
                    r.endArray()
                    inserter.close()
                    val count = db.query("SELECT COUNT(*) FROM `$table`").use { c -> c.moveToFirst(); c.getInt(0) }
                    if (count != rows) throw RestoreException(MSG_FAILED)
                    total += rows
                }
                r.endObject()
            }
            r.endObject()
        }
        return total
    }

    /** Inserts rows of one table, reusing one compiled statement per set of columns. */
    private class RowInserter(
        private val db: SupportSQLiteDatabase,
        private val table: String,
        private val columns: List<Column>,
        private val now: Long
    ) {
        private val statements = HashMap<List<String>, SupportSQLiteStatement>()

        fun insert(row: Map<String, Any?>) {
            val names = ArrayList<String>(columns.size)
            val args = ArrayList<Any?>(columns.size)
            for (col in columns) {
                if (row.containsKey(col.name)) {
                    names += col.name
                    args += row[col.name]
                } else if (col.notNull && !col.hasDefault) {
                    // Column added after the snapshot was taken: fill a neutral value.
                    names += col.name
                    args += when {
                        col.name in TIMESTAMP_COLUMNS -> now
                        col.type.contains("INT") || col.type.contains("REAL") -> 0L
                        else -> throw RestoreException(MSG_INVALID)
                    }
                }
            }
            if (names.isEmpty()) return
            val stmt = statements.getOrPut(names) {
                db.compileStatement(
                    "INSERT INTO `$table` (${names.joinToString { "`$it`" }}) VALUES (${names.joinToString { "?" }})"
                )
            }
            stmt.clearBindings()
            args.forEachIndexed { i, v ->
                val idx = i + 1
                when (v) {
                    null -> stmt.bindNull(idx)
                    is Long -> stmt.bindLong(idx, v)
                    is Double -> stmt.bindDouble(idx, v)
                    is String -> stmt.bindString(idx, v)
                    is ByteArray -> stmt.bindBlob(idx, v)
                    else -> throw RestoreException(MSG_INVALID)
                }
            }
            stmt.executeInsert()
        }

        fun close() = statements.values.forEach { it.close() }
    }

    private fun checkConvertible(db: SupportSQLiteDatabase) {
        val checks: List<Triple<String, String, (String) -> Any?>> = listOf(
            Triple("transactions", "type", converters::toTransactionType),
            Triple("transactions", "metadata", converters::toMap),
            Triple("wave_suggestions", "type", converters::toTransactionType),
            Triple("recurring_rules", "type", converters::toTransactionType),
            Triple("recurring_rules", "cadence", converters::toCadence),
            Triple("budgets", "period", converters::toBudgetPeriod),
            Triple("budgets", "scope", converters::toBudgetScope),
            Triple("budgets", "rolloverPolicy", converters::toRolloverPolicy),
            Triple("goals", "kind", converters::toGoalKind),
            Triple("debts", "direction", converters::toDebtDirection),
        )
        val existing = database.userTables().toSet()
        for ((table, column, convert) in checks) {
            if (table !in existing) continue
            db.query("SELECT DISTINCT `$column` FROM `$table` WHERE `$column` IS NOT NULL").use { c ->
                while (c.moveToNext()) {
                    runCatching { convert(c.getString(0)) }.getOrElse { throw RestoreException(MSG_INVALID, it) }
                }
            }
        }
    }

    private class Column(val name: String, val type: String, val notNull: Boolean, val hasDefault: Boolean)

    private fun tableColumns(db: SupportSQLiteDatabase, table: String): List<Column> {
        val cols = mutableListOf<Column>()
        db.query("PRAGMA table_info(`$table`)").use { c ->
            val nameIdx = c.getColumnIndex("name")
            val typeIdx = c.getColumnIndex("type")
            val notNullIdx = c.getColumnIndex("notnull")
            val defaultIdx = c.getColumnIndex("dflt_value")
            val pkIdx = c.getColumnIndex("pk")
            while (c.moveToNext()) {
                val isIntegerPk = c.getInt(pkIdx) > 0 && c.getString(typeIdx).equals("INTEGER", true)
                cols += Column(
                    name = c.getString(nameIdx),
                    type = c.getString(typeIdx).uppercase(),
                    notNull = c.getInt(notNullIdx) == 1 && !isIntegerPk,
                    hasDefault = !c.isNull(defaultIdx)
                )
            }
        }
        return cols
    }

    companion object {
        private val TIMESTAMP_COLUMNS = setOf("createdAt", "updatedAt", "lastUsedAt", "recordedAt")

        const val MSG_UNREADABLE = "Impossible de lire ce fichier de sauvegarde."
        const val MSG_INVALID = "Ce fichier n'est pas une sauvegarde Finora valide."
        const val MSG_NEWER = "Cette sauvegarde vient d'une version plus récente de Finora. Mets l'application à jour."
        const val MSG_SAFETY_FAILED = "Restauration annulée : impossible de sauvegarder vos données actuelles."
        const val MSG_FAILED = "La restauration a échoué. Vos données actuelles n'ont pas été modifiées."
    }
}
