package com.finora.app.domain.usecase.backup

import android.content.Context
import android.database.Cursor
import android.util.Base64
import androidx.room.withTransaction
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.datastore.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Snapshot format v2: a full, table-by-table dump of the Room database (every row, every column,
 * original ids), so a restore brings back debts, templates, merchant learning, Wave suggestions,
 * health history and every transaction <-> recurring rule link.
 *
 * Version 1 files ([com.finora.app.domain.model.FinoraSnapshot]) are still readable by
 * [RestoreSnapshotUseCase].
 */
@Serializable
data class FinoraSnapshotV2(
    val format: String = FORMAT,
    val version: Int = 2,
    /** Room schema version of the database the snapshot was taken from. */
    val schemaVersion: Int,
    val timestamp: Long,
    val tables: Map<String, List<JsonObject>>
) {
    companion object {
        const val FORMAT = "finora-snapshot"
    }
}

enum class SnapshotKind(val filePrefix: String) {
    /** Daily automatic or user-requested snapshot. */
    REGULAR("finora_backup_"),
    /** Taken automatically right before a restore or an import wipes data. */
    SAFETY("finora_safety_")
}

/** Where snapshots live and how many are kept. */
@Singleton
class SnapshotStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val backupDir: File get() = File(context.filesDir, "backups").also { it.mkdirs() }

    /** Shared via FileProvider (cache-path "exports/"); cleaned regularly. */
    val exportDir: File get() = File(context.cacheDir, "exports").also { it.mkdirs() }

    fun list(): List<File> = backupDir.listFiles { f -> f.isFile && f.extension == "json" }
        ?.sortedByDescending { it.lastModified() }
        .orEmpty()

    fun prune(kind: SnapshotKind, keep: Int = KEEP_PER_KIND) {
        list().filter { it.name.startsWith(kind.filePrefix) }
            .drop(keep)
            .forEach { it.delete() }
    }

    /** Deletes exported/shared files older than [maxAgeMs] from the cache export folder. */
    fun cleanExportCache(maxAgeMs: Long = EXPORT_MAX_AGE_MS, nowMs: Long = System.currentTimeMillis()) {
        exportDir.listFiles()?.forEach { f ->
            if (nowMs - f.lastModified() > maxAgeMs) f.delete()
        }
    }

    companion object {
        const val KEEP_PER_KIND = 5
        const val EXPORT_MAX_AGE_MS = 60 * 60 * 1000L
    }
}

/** Tables that hold user data (everything except SQLite/Room/Android bookkeeping). */
internal fun FinoraDatabase.userTables(): List<String> {
    val names = mutableListOf<String>()
    openHelper.readableDatabase.query(
        "SELECT name FROM sqlite_master WHERE type = 'table' " +
            "AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table') " +
            "ORDER BY name"
    ).use { c -> while (c.moveToNext()) names += c.getString(0) }
    return names
}

internal val snapshotJson = Json {
    prettyPrint = false
    encodeDefaults = true
    ignoreUnknownKeys = true
}

class CreateSnapshotUseCase @Inject constructor(
    private val database: FinoraDatabase,
    private val store: SnapshotStore,
    private val preferenceManager: PreferenceManager
) {
    suspend operator fun invoke(kind: SnapshotKind = SnapshotKind.REGULAR): Result<File> = runCatching {
        withContext(Dispatchers.IO) {
            val timestamp = System.currentTimeMillis()
            val target = File(store.backupDir, "${kind.filePrefix}$timestamp.json")
            val tmp = File(store.backupDir, "${target.name}.tmp")
            try {
                // Rows are written as they are read: a 1M-row database never sits in memory.
                // Same JSON as FinoraSnapshotV2 (format, version, schemaVersion, timestamp, tables).
                database.withTransaction {
                    val db = database.openHelper.readableDatabase
                    tmp.bufferedWriter().use { out ->
                        out.write("{\"format\":")
                        out.write(snapshotJson.encodeToString(String.serializer(), FinoraSnapshotV2.FORMAT))
                        out.write(",\"version\":2,\"schemaVersion\":${db.version},\"timestamp\":$timestamp,\"tables\":{")
                        database.userTables().forEachIndexed { t, table ->
                            if (t > 0) out.write(",")
                            out.write(snapshotJson.encodeToString(String.serializer(), table))
                            out.write(":[")
                            db.query("SELECT * FROM `$table`").use { c ->
                                var first = true
                                while (c.moveToNext()) {
                                    if (!first) out.write(",")
                                    first = false
                                    out.write(snapshotJson.encodeToString(JsonObject.serializer(), c.toJsonRow()))
                                }
                            }
                            out.write("]")
                        }
                        out.write("}}")
                    }
                }
                if (!tmp.renameTo(target)) error("Impossible d'enregistrer la sauvegarde")
            } finally {
                tmp.delete()
            }

            store.prune(kind)
            if (kind == SnapshotKind.REGULAR) preferenceManager.setLastBackupEpochMs(timestamp)
            target
        }
    }

    private fun Cursor.toJsonRow(): JsonObject = buildJsonObject {
        for (i in 0 until columnCount) {
            val value: JsonElement = when (getType(i)) {
                Cursor.FIELD_TYPE_NULL -> JsonNull
                Cursor.FIELD_TYPE_INTEGER -> JsonPrimitive(getLong(i))
                Cursor.FIELD_TYPE_FLOAT -> JsonPrimitive(getDouble(i))
                Cursor.FIELD_TYPE_BLOB -> buildJsonObject {
                    put(BLOB_KEY, JsonPrimitive(Base64.encodeToString(getBlob(i), Base64.NO_WRAP)))
                }
                else -> JsonPrimitive(getString(i))
            }
            put(getColumnName(i), value)
        }
    }

    companion object {
        internal const val BLOB_KEY = "\$blob"
    }
}
