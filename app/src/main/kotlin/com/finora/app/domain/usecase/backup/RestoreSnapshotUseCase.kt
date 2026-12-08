package com.finora.app.domain.usecase.backup

import android.util.Base64
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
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
import kotlinx.serialization.json.int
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
 * Reads snapshot format v2 (full dump) and the legacy v1 format.
 */
class RestoreSnapshotUseCase @Inject constructor(
    private val database: FinoraDatabase,
    private val createSnapshotUseCase: CreateSnapshotUseCase
) {
    private val converters = Converters()

    suspend operator fun invoke(file: File): Result<RestoreSummary> =
        invoke(runCatching { file.readText() }.getOrElse {
            return Result.failure(RestoreException(MSG_UNREADABLE, it))
        })

    suspend operator fun invoke(content: String): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        try {
            val plan = parse(content)
            val currentVersion = database.openHelper.readableDatabase.version
            if (plan.schemaVersion > currentVersion) throw RestoreException(MSG_NEWER)

            val safety = createSnapshotUseCase(SnapshotKind.SAFETY).getOrElse {
                throw RestoreException(MSG_SAFETY_FAILED, it)
            }

            val restored = database.withTransaction {
                val db = database.openHelper.writableDatabase
                apply(db, plan).also {
                    // Snapshots from schema <= 16 have no anchorDay (and may carry it encoded in
                    // nextDate's milliseconds): move it into the column, as the old 16→17 migration did.
                    RecurringAnchorBackfill.apply(db, ZoneId.systemDefault())
                    if (plan.schemaVersion == 0) {
                        // v1 snapshots don't hold debts: debts are kept, but rules were re-created
                        // with new ids. Drop links that now point nowhere so debts stay consistent.
                        db.execSQL(
                            "UPDATE debts SET recurringRuleId = NULL WHERE recurringRuleId IS NOT NULL " +
                                "AND recurringRuleId NOT IN (SELECT id FROM recurring_rules)"
                        )
                    }
                }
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

    /** What to restore: tables to wipe and rows to insert per table. */
    private class Plan(
        val schemaVersion: Int,
        val wipeTables: List<String>,
        val rows: Map<String, List<JsonObject>>
    )

    private fun parse(content: String): Plan {
        val root = runCatching { snapshotJson.parseToJsonElement(content).jsonObject }
            .getOrElse { throw RestoreException(MSG_INVALID, it) }
        return if (root.containsKey("tables")) {
            val snap = runCatching { snapshotJson.decodeFromJsonElement(FinoraSnapshotV2.serializer(), root) }
                .getOrElse { throw RestoreException(MSG_INVALID, it) }
            if (snap.format != FinoraSnapshotV2.FORMAT) throw RestoreException(MSG_INVALID)
            Plan(snap.schemaVersion, wipeTables = ALL_TABLES, rows = snap.tables)
        } else {
            val legacy = runCatching { snapshotJson.decodeFromJsonElement(FinoraSnapshot.serializer(), root) }
                .getOrElse { throw RestoreException(MSG_INVALID, it) }
            legacyPlan(legacy)
        }
    }

    private fun apply(db: SupportSQLiteDatabase, plan: Plan): Int {
        val existing = database.userTables().toSet()
        val wipe = if (plan.wipeTables === ALL_TABLES) existing.toList() else plan.wipeTables.filter { it in existing }
        wipe.forEach { db.execSQL("DELETE FROM `$it`") }

        val now = System.currentTimeMillis()
        var total = 0
        for ((table, rows) in plan.rows) {
            if (table !in existing) {
                if (rows.isEmpty() || table in RETIRED_TABLES) continue
                throw RestoreException(MSG_INVALID)
            }
            val columns = tableColumns(db, table)
            for (row in rows) {
                insertRow(db, table, columns, row, now)
            }
            val count = db.query("SELECT COUNT(*) FROM `$table`").use { c -> c.moveToFirst(); c.getInt(0) }
            if (count != rows.size) throw RestoreException(MSG_FAILED)
            total += rows.size
        }
        return total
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

    private fun insertRow(db: SupportSQLiteDatabase, table: String, columns: List<Column>, row: JsonObject, now: Long) {
        val names = mutableListOf<String>()
        val args = mutableListOf<Any?>()
        for (col in columns) {
            val element = row[col.name]
            if (element != null) {
                names += col.name
                args += toSqlValue(element)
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
        val sql = "INSERT INTO `$table` (${names.joinToString { "`$it`" }}) VALUES (${names.joinToString { "?" }})"
        db.execSQL(sql, args.toTypedArray())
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
