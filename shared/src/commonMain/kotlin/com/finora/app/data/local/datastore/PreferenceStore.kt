package com.finora.app.data.local.datastore

import kotlinx.coroutines.flow.Flow

/** Typed key, named like the DataStore key it maps to on Android. */
class PrefKey<T> internal constructor(val name: String, val type: PrefType)

enum class PrefType { BOOLEAN, INT, LONG, FLOAT, STRING, STRING_SET }

fun booleanPreferencesKey(name: String) = PrefKey<Boolean>(name, PrefType.BOOLEAN)
fun intPreferencesKey(name: String) = PrefKey<Int>(name, PrefType.INT)
fun longPreferencesKey(name: String) = PrefKey<Long>(name, PrefType.LONG)
fun floatPreferencesKey(name: String) = PrefKey<Float>(name, PrefType.FLOAT)
fun stringPreferencesKey(name: String) = PrefKey<String>(name, PrefType.STRING)
fun stringSetPreferencesKey(name: String) = PrefKey<Set<String>>(name, PrefType.STRING_SET)

/** Read-only snapshot of all preferences. */
interface Prefs {
    operator fun <T> get(key: PrefKey<T>): T?
}

interface MutablePrefs : Prefs {
    operator fun <T> set(key: PrefKey<T>, value: T)
    fun remove(key: PrefKey<*>)
}

/** Key-value preferences: DataStore on Android, localStorage on the web. */
interface PreferenceStore {
    val data: Flow<Prefs>
    suspend fun edit(transform: suspend (MutablePrefs) -> Unit)
}

/** Map-backed snapshot shared by the platform stores. */
class MapPrefs(private val values: MutableMap<String, Any> = mutableMapOf()) : MutablePrefs {
    @Suppress("UNCHECKED_CAST")
    override fun <T> get(key: PrefKey<T>): T? = values[key.name] as T?
    override fun <T> set(key: PrefKey<T>, value: T) { values[key.name] = value as Any }
    override fun remove(key: PrefKey<*>) { values.remove(key.name) }
    fun asMap(): Map<String, Any> = values
    fun copy() = MapPrefs(values.toMutableMap())
}
