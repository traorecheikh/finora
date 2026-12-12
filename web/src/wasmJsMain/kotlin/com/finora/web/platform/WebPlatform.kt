package com.finora.web.platform

import com.finora.app.core.platform.AssistantAi
import com.finora.app.core.platform.AutoBackup
import com.finora.app.core.platform.WaveNotifications
import com.finora.app.core.security.DeviceSecurity
import com.finora.app.data.local.datastore.MapPrefs
import com.finora.app.data.local.datastore.PrefKey
import com.finora.app.data.local.datastore.PrefType
import com.finora.app.data.local.datastore.PreferenceStore
import com.finora.app.data.local.datastore.Prefs
import kotlinx.browser.localStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** Settings in localStorage, each value saved with its type so it reads back the same. */
class LocalStoragePreferenceStore : PreferenceStore {
    /** Remembers each key's type as it is written. */
    private val types = mutableMapOf<String, PrefType>()
    private val state = MutableStateFlow(load())
    override val data: Flow<Prefs> = state

    override suspend fun edit(transform: suspend (com.finora.app.data.local.datastore.MutablePrefs) -> Unit) {
        val next = state.value.copy()
        transform(TypedPrefs(next, types))
        save(next)
        state.value = next
    }

    private class TypedPrefs(val inner: MapPrefs, val types: MutableMap<String, PrefType>) : com.finora.app.data.local.datastore.MutablePrefs {
        override fun <T> get(key: PrefKey<T>): T? = inner[key]
        override fun <T> set(key: PrefKey<T>, value: T) { types[key.name] = key.type; inner[key] = value }
        override fun remove(key: PrefKey<*>) { types.remove(key.name); inner.remove(key) }
    }

    private fun load(): MapPrefs {
        val raw = runCatching { localStorage.getItem(KEY) }.getOrNull() ?: return MapPrefs()
        val values = mutableMapOf<String, Any>()
        runCatching {
            Json.parseToJsonElement(raw).jsonObject.forEach { (name, entry) ->
                val obj = entry.jsonObject
                val type = PrefType.valueOf(obj["t"]!!.jsonPrimitive.content)
                val v = obj["v"]!!
                types[name] = type
                values[name] = when (type) {
                    PrefType.BOOLEAN -> v.jsonPrimitive.boolean
                    PrefType.INT -> v.jsonPrimitive.int
                    PrefType.LONG -> v.jsonPrimitive.long
                    PrefType.FLOAT -> v.jsonPrimitive.float
                    PrefType.STRING -> v.jsonPrimitive.content
                    PrefType.STRING_SET -> v.jsonArray.map { it.jsonPrimitive.content }.toSet()
                }
            }
        }.onFailure { println("Finora: settings unreadable, using defaults: ${it.message}") }
        return MapPrefs(values)
    }

    private fun save(prefs: MapPrefs) {
        val obj = JsonObject(prefs.asMap().mapNotNull { (name, value) ->
            val type = types[name] ?: return@mapNotNull null
            val v: JsonElement = when (value) {
                is Set<*> -> JsonArray(value.map { JsonPrimitive(it.toString()) })
                is Boolean -> JsonPrimitive(value)
                is Number -> JsonPrimitive(value)
                else -> JsonPrimitive(value.toString())
            }
            name to JsonObject(mapOf("t" to JsonPrimitive(type.name), "v" to v))
        }.toMap())
        runCatching { localStorage.setItem(KEY, obj.toString()) }
    }

    fun clear() {
        types.clear()
        runCatching { localStorage.removeItem(KEY) }
        state.value = MapPrefs()
    }

    private companion object { const val KEY = "finora.prefs.v1" }
}

/** No device lock to ask for in a browser: the app lock stays off. */
object WebDeviceSecurity : DeviceSecurity {
    override fun isDeviceSecure() = false
}

/** The assistant needs a server-side key: not offered on the web. */
object WebAssistantAi : AssistantAi {
    override fun isAvailable() = false
    override fun generateStreamingResponse(prompt: String, contextData: String): Flow<String> = emptyFlow()
}

/** Data already lives in the browser; backups are the export file from Réglages. */
object WebAutoBackup : AutoBackup {
    override suspend fun createSnapshot(): Result<Unit> = Result.success(Unit)
}

object WebWaveNotifications : WaveNotifications {
    override fun cancel(suggestionId: Long) = Unit
}
