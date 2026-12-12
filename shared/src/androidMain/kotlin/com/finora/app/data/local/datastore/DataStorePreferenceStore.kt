package com.finora.app.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey as dsBoolean
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey as dsFloat
import androidx.datastore.preferences.core.intPreferencesKey as dsInt
import androidx.datastore.preferences.core.longPreferencesKey as dsLong
import androidx.datastore.preferences.core.stringPreferencesKey as dsString
import androidx.datastore.preferences.core.stringSetPreferencesKey as dsStringSet
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Same file name as before the multiplatform move, so existing settings are kept.
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "finora_preferences")

class DataStorePreferenceStore(private val context: Context) : PreferenceStore {
    override val data: Flow<Prefs> = context.dataStore.data.map { DataStorePrefs(it) }

    override suspend fun edit(transform: suspend (MutablePrefs) -> Unit) {
        context.dataStore.edit { transform(MutableDataStorePrefs(it)) }
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> PrefKey<T>.toDataStore(): Preferences.Key<T> = when (type) {
    PrefType.BOOLEAN -> dsBoolean(name)
    PrefType.INT -> dsInt(name)
    PrefType.LONG -> dsLong(name)
    PrefType.FLOAT -> dsFloat(name)
    PrefType.STRING -> dsString(name)
    PrefType.STRING_SET -> dsStringSet(name)
} as Preferences.Key<T>

private class DataStorePrefs(private val prefs: Preferences) : Prefs {
    override fun <T> get(key: PrefKey<T>): T? = prefs[key.toDataStore()]
}

private class MutableDataStorePrefs(private val prefs: androidx.datastore.preferences.core.MutablePreferences) : MutablePrefs {
    override fun <T> get(key: PrefKey<T>): T? = prefs[key.toDataStore()]
    override fun <T> set(key: PrefKey<T>, value: T) { prefs[key.toDataStore()] = value }
    override fun remove(key: PrefKey<*>) { prefs.remove(key.toDataStore()) }
}
