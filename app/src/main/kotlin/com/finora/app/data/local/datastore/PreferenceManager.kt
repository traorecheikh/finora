package com.finora.app.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import com.finora.app.domain.model.AnomalySensitivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "finora_preferences")

data class JsonImportSummarySnapshot(
    val importedCount: Int,
    val skippedInvalidDateCount: Int,
    val skippedInvalidTypeCount: Int,
    val runEpochMs: Long
)

@Singleton
class PreferenceManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    private val LAST_HEALTH_SCORE = intPreferencesKey("last_health_score")
    private val DARK_MODE = booleanPreferencesKey("dark_mode")
    private val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    private val APP_LANGUAGE = stringPreferencesKey("app_language")
    private val USER_NAME = stringPreferencesKey("user_name")
    private val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    private val APP_LOCK_TIMEOUT_MINUTES = intPreferencesKey("app_lock_timeout_minutes")
    private val LAST_UNLOCK_EPOCH_MS = longPreferencesKey("last_unlock_epoch_ms")
    private val RECURRING_LAST_FAILURE_MESSAGE = stringPreferencesKey("recurring_last_failure_message")
    private val RECURRING_LAST_FAILURE_EPOCH_MS = longPreferencesKey("recurring_last_failure_epoch_ms")
    private val IMPORT_LAST_IMPORTED_COUNT = intPreferencesKey("import_last_imported_count")
    private val IMPORT_LAST_SKIPPED_INVALID_DATE_COUNT = intPreferencesKey("import_last_skipped_invalid_date_count")
    private val IMPORT_LAST_SKIPPED_INVALID_TYPE_COUNT = intPreferencesKey("import_last_skipped_invalid_type_count")
    private val IMPORT_LAST_RUN_EPOCH_MS = longPreferencesKey("import_last_run_epoch_ms")
    private val RECURRING_DISCOVERY_LAST_RUN_EPOCH_MS = longPreferencesKey("recurring_discovery_last_run_epoch_ms")
    private val RECURRING_DISCOVERY_CANDIDATE_COUNT = intPreferencesKey("recurring_discovery_candidate_count")
    private val RECURRING_DISCOVERY_SCAN_WATERMARK_EPOCH_MS = longPreferencesKey("recurring_discovery_scan_watermark_epoch_ms")
    private val ANALYTICS_REFRESH_LAST_RUN_EPOCH_MS = longPreferencesKey("analytics_refresh_last_run_epoch_ms")
    private val ANALYTICS_REFRESH_LAST_INSIGHT_COUNT = intPreferencesKey("analytics_refresh_last_insight_count")
    private val REMINDER_LAST_RUN_EPOCH_MS = longPreferencesKey("reminder_last_run_epoch_ms")
    private val REMINDER_LAST_MESSAGE = stringPreferencesKey("reminder_last_message")
    private val COPILOT_RISK_OVERRIDE_MERCHANTS = stringSetPreferencesKey("copilot_risk_override_merchants")
    private val ANOMALY_SENSITIVITY = stringPreferencesKey("anomaly_sensitivity")
    private val DISCRETIONARY_CATEGORY_IDS = stringSetPreferencesKey("discretionary_category_ids")
    private val INSIGHT_ANOMALY_RULES_ENABLED = booleanPreferencesKey("insight_anomaly_rules_enabled")
    private val INSIGHT_LIFESTYLE_INFLATION_ENABLED = booleanPreferencesKey("insight_lifestyle_inflation_enabled")
    private val INSIGHT_GHOST_SUBSCRIPTION_ENABLED = booleanPreferencesKey("insight_ghost_subscription_enabled")

    val isOnboardingCompleted: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[ONBOARDING_COMPLETED] ?: false
    }

    val lastHealthScore: Flow<Int?> = context.dataStore.data.map { preferences ->
        preferences[LAST_HEALTH_SCORE]
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setLastHealthScore(score: Int) {
        context.dataStore.edit { preferences ->
            preferences[LAST_HEALTH_SCORE] = score
        }
    }

    val isDarkMode: Flow<Boolean> = context.dataStore.data.map { it[DARK_MODE] ?: false }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[DARK_MODE] = enabled }
    }

    val notificationsEnabled: Flow<Boolean> = context.dataStore.data.map { it[NOTIFICATIONS_ENABLED] ?: true }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[NOTIFICATIONS_ENABLED] = enabled }
    }

    val appLanguage: Flow<String> = context.dataStore.data.map { it[APP_LANGUAGE] ?: "fr" }

    suspend fun setAppLanguage(languageCode: String) {
        context.dataStore.edit { it[APP_LANGUAGE] = languageCode }
    }

    val userName: Flow<String?> = context.dataStore.data.map { it[USER_NAME] }

    suspend fun setUserName(name: String) {
        context.dataStore.edit { it[USER_NAME] = name }
    }

    val appLockEnabled: Flow<Boolean> = context.dataStore.data.map { it[APP_LOCK_ENABLED] ?: true }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[APP_LOCK_ENABLED] = enabled }
    }

    val appLockTimeoutMinutes: Flow<Int> = context.dataStore.data.map { it[APP_LOCK_TIMEOUT_MINUTES] ?: 5 }

    suspend fun setAppLockTimeoutMinutes(minutes: Int) {
        context.dataStore.edit { it[APP_LOCK_TIMEOUT_MINUTES] = minutes.coerceIn(1, 120) }
    }

    val lastUnlockEpochMs: Flow<Long?> = context.dataStore.data.map { it[LAST_UNLOCK_EPOCH_MS] }

    suspend fun setLastUnlockEpochMs(epochMs: Long) {
        context.dataStore.edit { it[LAST_UNLOCK_EPOCH_MS] = epochMs }
    }

    val recurringLastFailureMessage: Flow<String?> = context.dataStore.data.map { it[RECURRING_LAST_FAILURE_MESSAGE] }

    val recurringLastFailureEpochMs: Flow<Long?> = context.dataStore.data.map { it[RECURRING_LAST_FAILURE_EPOCH_MS] }

    suspend fun setRecurringLastFailure(message: String, epochMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit {
            it[RECURRING_LAST_FAILURE_MESSAGE] = message
            it[RECURRING_LAST_FAILURE_EPOCH_MS] = epochMs
        }
    }

    suspend fun clearRecurringLastFailure() {
        context.dataStore.edit {
            it.remove(RECURRING_LAST_FAILURE_MESSAGE)
            it.remove(RECURRING_LAST_FAILURE_EPOCH_MS)
        }
    }

    val lastJsonImportSummary: Flow<JsonImportSummarySnapshot?> = context.dataStore.data.map { prefs ->
        val runEpochMs = prefs[IMPORT_LAST_RUN_EPOCH_MS] ?: return@map null
        JsonImportSummarySnapshot(
            importedCount = prefs[IMPORT_LAST_IMPORTED_COUNT] ?: 0,
            skippedInvalidDateCount = prefs[IMPORT_LAST_SKIPPED_INVALID_DATE_COUNT] ?: 0,
            skippedInvalidTypeCount = prefs[IMPORT_LAST_SKIPPED_INVALID_TYPE_COUNT] ?: 0,
            runEpochMs = runEpochMs
        )
    }

    suspend fun setLastJsonImportSummary(
        importedCount: Int,
        skippedInvalidDateCount: Int,
        skippedInvalidTypeCount: Int,
        runEpochMs: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit {
            it[IMPORT_LAST_IMPORTED_COUNT] = importedCount.coerceAtLeast(0)
            it[IMPORT_LAST_SKIPPED_INVALID_DATE_COUNT] = skippedInvalidDateCount.coerceAtLeast(0)
            it[IMPORT_LAST_SKIPPED_INVALID_TYPE_COUNT] = skippedInvalidTypeCount.coerceAtLeast(0)
            it[IMPORT_LAST_RUN_EPOCH_MS] = runEpochMs
        }
    }

    val recurringDiscoveryLastRunEpochMs: Flow<Long?> = context.dataStore.data.map { it[RECURRING_DISCOVERY_LAST_RUN_EPOCH_MS] }
    val recurringDiscoveryCandidateCount: Flow<Int> = context.dataStore.data.map { it[RECURRING_DISCOVERY_CANDIDATE_COUNT] ?: 0 }
    val recurringDiscoveryScanWatermarkEpochMs: Flow<Long?> = context.dataStore.data.map { it[RECURRING_DISCOVERY_SCAN_WATERMARK_EPOCH_MS] }

    suspend fun setRecurringDiscoverySnapshot(
        candidateCount: Int,
        runEpochMs: Long = System.currentTimeMillis(),
        scanWatermarkEpochMs: Long = runEpochMs
    ) {
        context.dataStore.edit {
            it[RECURRING_DISCOVERY_CANDIDATE_COUNT] = candidateCount.coerceAtLeast(0)
            it[RECURRING_DISCOVERY_LAST_RUN_EPOCH_MS] = runEpochMs
            it[RECURRING_DISCOVERY_SCAN_WATERMARK_EPOCH_MS] = scanWatermarkEpochMs
        }
    }

    val analyticsRefreshLastRunEpochMs: Flow<Long?> = context.dataStore.data.map { it[ANALYTICS_REFRESH_LAST_RUN_EPOCH_MS] }
    val analyticsRefreshLastInsightCount: Flow<Int> = context.dataStore.data.map { it[ANALYTICS_REFRESH_LAST_INSIGHT_COUNT] ?: 0 }

    suspend fun setAnalyticsRefreshSnapshot(
        insightCount: Int,
        runEpochMs: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit {
            it[ANALYTICS_REFRESH_LAST_INSIGHT_COUNT] = insightCount.coerceAtLeast(0)
            it[ANALYTICS_REFRESH_LAST_RUN_EPOCH_MS] = runEpochMs
        }
    }

    val reminderLastRunEpochMs: Flow<Long?> = context.dataStore.data.map { it[REMINDER_LAST_RUN_EPOCH_MS] }
    val reminderLastMessage: Flow<String?> = context.dataStore.data.map { it[REMINDER_LAST_MESSAGE] }

    suspend fun setBehavioralReminderSnapshot(
        message: String,
        runEpochMs: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit {
            it[REMINDER_LAST_MESSAGE] = message
            it[REMINDER_LAST_RUN_EPOCH_MS] = runEpochMs
        }
    }

    val coPilotRiskOverrideMerchants: Flow<Set<String>> = context.dataStore.data.map {
        it[COPILOT_RISK_OVERRIDE_MERCHANTS] ?: emptySet()
    }

    suspend fun addCoPilotRiskOverrideMerchant(normalizedMerchant: String) {
        val merchant = normalizedMerchant.trim().lowercase()
        if (merchant.isBlank()) return
        context.dataStore.edit {
            val existing = it[COPILOT_RISK_OVERRIDE_MERCHANTS] ?: emptySet()
            it[COPILOT_RISK_OVERRIDE_MERCHANTS] = (existing + merchant).take(100).toSet()
        }
    }

    val anomalySensitivity: Flow<AnomalySensitivity> = context.dataStore.data.map {
        AnomalySensitivity.from(it[ANOMALY_SENSITIVITY] ?: AnomalySensitivity.BALANCED.key)
    }

    suspend fun setAnomalySensitivity(value: AnomalySensitivity) {
        context.dataStore.edit { it[ANOMALY_SENSITIVITY] = value.key }
    }

    val discretionaryCategoryIds: Flow<Set<Long>?> = context.dataStore.data.map { prefs ->
        val raw = prefs[DISCRETIONARY_CATEGORY_IDS] ?: return@map null
        raw.mapNotNull { it.toLongOrNull() }.toSet()
    }

    suspend fun setDiscretionaryCategoryIds(ids: Set<Long>?) {
        context.dataStore.edit {
            if (ids == null) {
                it.remove(DISCRETIONARY_CATEGORY_IDS)
            } else {
                it[DISCRETIONARY_CATEGORY_IDS] = ids.map { id -> id.toString() }.toSet()
            }
        }
    }

    val insightAnomalyRulesEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[INSIGHT_ANOMALY_RULES_ENABLED] ?: true
    }

    suspend fun setInsightAnomalyRulesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[INSIGHT_ANOMALY_RULES_ENABLED] = enabled }
    }

    val insightLifestyleInflationEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[INSIGHT_LIFESTYLE_INFLATION_ENABLED] ?: true
    }

    suspend fun setInsightLifestyleInflationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[INSIGHT_LIFESTYLE_INFLATION_ENABLED] = enabled }
    }

    val insightGhostSubscriptionEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[INSIGHT_GHOST_SUBSCRIPTION_ENABLED] ?: true
    }

    suspend fun setInsightGhostSubscriptionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[INSIGHT_GHOST_SUBSCRIPTION_ENABLED] = enabled }
    }
}
