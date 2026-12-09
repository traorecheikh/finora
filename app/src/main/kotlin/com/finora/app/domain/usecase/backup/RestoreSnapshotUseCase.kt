package com.finora.app.domain.usecase.backup

import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteStatement
import com.finora.app.data.local.Converters
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.RecurringAnchorBackfill
import com.finora.app.domain.model.FinoraSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.time.ZoneId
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
 * Format v2 files are streamed row by row (a 1M-row backup never sits in memory); the small
 * legacy v1 format is still read whole.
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
            val legacy = if (header.isV2) null else legacyPlan(parseLegacy(file))

            val safety = createSnapshotUseCase(SnapshotKind.SAFETY).getOrElse {
                throw RestoreException(MSG_SAFETY_FAILED, it)
            }

            val restored = database.withTransaction {
                val db = database.openHelper.writableDatabase
                val count = if (legacy != null) applyLegacy(db, legacy) else applyStreaming(db, file)
                // A value Room cannot convert would make every later read crash: refuse the
                // file and roll back instead.
                checkConvertible(db)
                // Snapshots from schema <= 16 have no anchorDay (and may carry it encoded in
                // nextDate's milliseconds): move it into the column, as the old 16→17 migration did.
                RecurringAnchorBackfill.apply(db, ZoneId.systemDefault())
                if (legacy != null) {
                    // v1 snapshots don't hold debts: debts are kept, but rules were re-created
                    // with new ids. Drop links that now point nowhere so debts stay consistent.
                    db.execSQL(
                        "UPDATE debts SET recurringRuleId = NULL WHERE recurringRuleId IS NOT NULL " +
                            "AND recurringRuleId NOT IN (SELECT id FROM recurring_rules)"
                    )
                }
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

    private class Header(val isV2: Boolean, val schemaVersion: Int)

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
        if (!hasTables) return Header(isV2 = false, schemaVersion = 0)
        if (format != FinoraSnapshotV2.FORMAT || schemaVersion == null) throw RestoreException(MSG_INVALID)
        return Header(isV2 = true, schemaVersion = schemaVersion!!)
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
                    if (table !in existing) {
                        r.beginArray()
                        val hasRows = r.hasNext()
                        if (hasRows && table !in RETIRED_TABLES) throw RestoreException(MSG_INVALID)
                        while (r.hasNext()) r.skipValue()
                        r.endArray()
                        continue
                    }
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

    /** What a legacy v1 file restores: tables to wipe and rows to insert per table. */
    private class Plan(
        val schemaVersion: Int,
        val wipeTables: List<String>,
        val rows: Map<String, List<JsonObject>>
    )

    private fun parseLegacy(file: File): FinoraSnapshot = runCatching {
        snapshotJson.decodeFromString(FinoraSnapshot.serializer(), file.readText())
    }.getOrElse { throw RestoreException(MSG_INVALID, it) }

    private fun applyLegacy(db: SupportSQLiteDatabase, plan: Plan): Int {
        val existing = database.userTables().toSet()
        plan.wipeTables.filter { it in existing }.forEach { db.execSQL("DELETE FROM `$it`") }
        val now = System.currentTimeMillis()
        var total = 0
        for ((table, rows) in plan.rows) {
            if (table !in existing) {
                if (rows.isEmpty()) continue
                throw RestoreException(MSG_INVALID)
            }
            val inserter = RowInserter(db, table, tableColumns(db, table), now)
            rows.forEach { row -> inserter.insert(row.mapValues { (_, v) -> toSqlValue(v) }) }
            inserter.close()
            val count = db.query("SELECT COUNT(*) FROM `$table`").use { c -> c.moveToFirst(); c.getInt(0) }
            if (count != rows.size) throw RestoreException(MSG_FAILED)
            total += rows.size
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


    private fun toSqlValue(element: JsonElement): Any? = when (element) {
        is JsonNull -> null
        is JsonPrimitive -> when {
            element.isString -> element.content
            element.longOrNull != null -> element.longOrNull
            element.doubleOrNull != null -> element.doubleOrNull
            element.booleanOrNull != null -> if (element.booleanOrNull == true) 1L else 0L
            else -> element.content
        }
        is JsonObject -> element[CreateSnapshotUseCase.BLOB_KEY]?.jsonPrimitive?.content
            ?.let { Base64.decode(it, Base64.NO_WRAP) }
            ?: throw RestoreException(MSG_INVALID)
        else -> throw RestoreException(MSG_INVALID)
    }


    /** v1 snapshots only hold five tables and no ids for rules/transactions; restore exactly those. */
    private fun legacyPlan(s: FinoraSnapshot): Plan {
        val now = System.currentTimeMillis()
        val rows = linkedMapOf(
            "categories" to s.categories.map {
                buildJsonObject {
                    put("id", it.id); put("name", it.name); put("icon", it.icon); put("color", it.color)
                }
            },
            "transactions" to s.transactions.map {
                buildJsonObject {
                    put("occurredAt", it.occurredAt)
                    put("amountPositive", it.amountPositive)
                    put("type", converters.fromTransactionType(it.type))
                    put("categoryId", it.categoryId)
                    put("merchant", it.merchant)
                    put("note", it.note)
                    put("source", it.source)
                }
            },
            "recurring_rules" to s.recurringRules.map {
                buildJsonObject {
                    put("label", it.label)
                    put("type", converters.fromTransactionType(it.type))
                    put("amountPositive", it.amountPositive)
                    put("cadence", converters.fromCadence(it.cadence))
                    put("nextDate", it.nextDate)
                    put("echeanceDate", it.echeanceDate)
                    put("hypothesisAnnualGrowthRatePct", it.hypothesisAnnualGrowthRatePct)
                    put("promotionEventsJson", it.promotionEventsJson)
                    put("categoryId", it.categoryId)
                    put("isActive", if (it.isActive) 1 else 0)
                    put("anchorDay", it.anchorDay)
                }
            },
            "budgets" to s.budgets.map {
                buildJsonObject {
                    put("period", converters.fromBudgetPeriod(it.period))
                    put("scope", converters.fromBudgetScope(it.scope))
                    put("categoryId", it.categoryId)
                    put("limitAmount", it.limitAmount)
                    put("rolloverPolicy", converters.fromRolloverPolicy(it.rolloverPolicy))
                    put("createdAt", now)
                }
            },
            "goals" to s.goals.map {
                buildJsonObject {
                    put("name", it.name)
                    put("targetAmount", it.targetAmount)
                    put("currentAmount", it.currentAmount)
                    put("deadline", it.deadline)
                    put("isCompleted", if (it.isCompleted) 1 else 0)
                    put("kind", converters.fromGoalKind(it.kind))
                    put("priority", it.priority)
                    put("createdAt", now)
                }
            }
        )
        return Plan(schemaVersion = 0, wipeTables = rows.keys.toList(), rows = rows)
    }

    companion object {
        /** Marker: wipe every user table present in the database. */
        private val ALL_TABLES: List<String> = listOf("*")
        /** Tables older snapshots may hold that no longer exist; their rows are dropped. */
        private val RETIRED_TABLES = setOf("transaction_templates")
        private val TIMESTAMP_COLUMNS = setOf("createdAt", "updatedAt", "lastUsedAt", "recordedAt")

        const val MSG_UNREADABLE = "Impossible de lire ce fichier de sauvegarde."
        const val MSG_INVALID = "Ce fichier n'est pas une sauvegarde Finora valide."
        const val MSG_NEWER = "Cette sauvegarde vient d'une version plus récente de Finora. Mets l'application à jour."
        const val MSG_SAFETY_FAILED = "Restauration annulée : impossible de sauvegarder tes données actuelles."
        const val MSG_FAILED = "La restauration a échoué. Tes données actuelles n'ont pas été modifiées."
    }
}
