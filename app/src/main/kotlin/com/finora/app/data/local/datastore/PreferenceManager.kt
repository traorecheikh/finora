package com.finora.app.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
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
    private val PAYDAY_DAY = intPreferencesKey("payday_day")
    private val DISMISSED_INSIGHT_KEYS = stringSetPreferencesKey("dismissed_insight_keys")
    private val APP_LANGUAGE = stringPreferencesKey("app_language")
    private val WEEKLY_REVIEW_LAST_SHOWN_DATE = stringPreferencesKey("weekly_review_last_shown_date")

    val isOnboardingCompleted: Flow<Boolean> = context.dataStore.data.map { it[ONBOARDING_COMPLETED] ?: false }
    val lastHealthScore: Flow<Int?> = context.dataStore.data.map { it[LAST_HEALTH_SCORE] }
    val isDarkMode: Flow<Boolean> = context.dataStore.data.map { it[DARK_MODE] ?: false }
    val notificationsEnabled: Flow<Boolean> = context.dataStore.data.map { it[NOTIFICATIONS_ENABLED] ?: true }
    val appLanguage: Flow<String> = context.dataStore.data.map { it[APP_LANGUAGE] ?: "fr" }
    val userName: Flow<String?> = context.dataStore.data.map { it[USER_NAME] }
    val appLockEnabled: Flow<Boolean> = context.dataStore.data.map { it[APP_LOCK_ENABLED] ?: true }
    val appLockTimeoutMinutes: Flow<Int> = context.dataStore.data.map { it[APP_LOCK_TIMEOUT_MINUTES] ?: 5 }
    val lastUnlockEpochMs: Flow<Long?> = context.dataStore.data.map { it[LAST_UNLOCK_EPOCH_MS] }
    val recurringLastFailureMessage: Flow<String?> = context.dataStore.data.map { it[RECURRING_LAST_FAILURE_MESSAGE] }
    val recurringLastFailureEpochMs: Flow<Long?> = context.dataStore.data.map { it[RECURRING_LAST_FAILURE_EPOCH_MS] }
    val coPilotRiskOverrideMerchants: Flow<Set<String>> = context.dataStore.data.map { it[COPILOT_RISK_OVERRIDE_MERCHANTS] ?: emptySet() }
    val anomalySensitivity: Flow<AnomalySensitivity> = context.dataStore.data.map { AnomalySensitivity.from(it[ANOMALY_SENSITIVITY] ?: AnomalySensitivity.BALANCED.key) }
    val discretionaryCategoryIds: Flow<Set<Long>?> = context.dataStore.data.map { prefs -> prefs[DISCRETIONARY_CATEGORY_IDS]?.mapNotNull { it.toLongOrNull() }?.toSet() }
    val insightAnomalyRulesEnabled: Flow<Boolean> = context.dataStore.data.map { it[INSIGHT_ANOMALY_RULES_ENABLED] ?: true }
    val insightLifestyleInflationEnabled: Flow<Boolean> = context.dataStore.data.map { it[INSIGHT_LIFESTYLE_INFLATION_ENABLED] ?: true }
    val insightGhostSubscriptionEnabled: Flow<Boolean> = context.dataStore.data.map { it[INSIGHT_GHOST_SUBSCRIPTION_ENABLED] ?: true }
    val paydayDay: Flow<Int> = context.dataStore.data.map { it[PAYDAY_DAY] ?: 1 }
    val dismissedInsightKeys: Flow<Set<String>> = context.dataStore.data.map { it[DISMISSED_INSIGHT_KEYS] ?: emptySet() }
    val weeklyReviewLastShownDate: Flow<String?> = context.dataStore.data.map { it[WEEKLY_REVIEW_LAST_SHOWN_DATE] }

    val lastJsonImportSummary: Flow<JsonImportSummarySnapshot?> = context.dataStore.data.map { prefs ->
        val runEpochMs = prefs[IMPORT_LAST_RUN_EPOCH_MS] ?: return@map null
        JsonImportSummarySnapshot(
            importedCount = prefs[IMPORT_LAST_IMPORTED_COUNT] ?: 0,
            skippedInvalidDateCount = prefs[IMPORT_LAST_SKIPPED_INVALID_DATE_COUNT] ?: 0,
            skippedInvalidTypeCount = prefs[IMPORT_LAST_SKIPPED_INVALID_TYPE_COUNT] ?: 0,
            runEpochMs = runEpochMs
        )
    }

    val analyticsRefreshLastRunEpochMs: Flow<Long?> = context.dataStore.data.map { it[ANALYTICS_REFRESH_LAST_RUN_EPOCH_MS] }
    val reminderLastRunEpochMs: Flow<Long?> = context.dataStore.data.map { it[REMINDER_LAST_RUN_EPOCH_MS] }
    val recurringDiscoveryScanWatermarkEpochMs: Flow<Long?> = context.dataStore.data.map { it[RECURRING_DISCOVERY_SCAN_WATERMARK_EPOCH_MS] }

    suspend fun setOnboardingCompleted(completed: Boolean) = context.dataStore.edit { it[ONBOARDING_COMPLETED] = completed }
    suspend fun setLastHealthScore(score: Int) = context.dataStore.edit { it[LAST_HEALTH_SCORE] = score }
    suspend fun setDarkMode(enabled: Boolean) = context.dataStore.edit { it[DARK_MODE] = enabled }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[NOTIFICATIONS_ENABLED] = enabled }
    suspend fun setAppLanguage(languageCode: String) = context.dataStore.edit { it[APP_LANGUAGE] = languageCode }
    suspend fun setUserName(name: String) = context.dataStore.edit { it[USER_NAME] = name }
    suspend fun setAppLockEnabled(enabled: Boolean) = context.dataStore.edit { it[APP_LOCK_ENABLED] = enabled }
    suspend fun setAppLockTimeoutMinutes(minutes: Int) = context.dataStore.edit { it[APP_LOCK_TIMEOUT_MINUTES] = minutes.coerceIn(1, 120) }
    suspend fun setLastUnlockEpochMs(epochMs: Long) = context.dataStore.edit { it[LAST_UNLOCK_EPOCH_MS] = epochMs }
    
    suspend fun setLastJsonImportSummary(imported: Int, skippedDate: Int, skippedType: Int, runMs: Long = System.currentTimeMillis()) = context.dataStore.edit {
        it[IMPORT_LAST_IMPORTED_COUNT] = imported
        it[IMPORT_LAST_SKIPPED_INVALID_DATE_COUNT] = skippedDate
        it[IMPORT_LAST_SKIPPED_INVALID_TYPE_COUNT] = skippedType
        it[IMPORT_LAST_RUN_EPOCH_MS] = runMs
    }

    suspend fun setAnalyticsRefreshSnapshot(count: Int, runMs: Long = System.currentTimeMillis()) = context.dataStore.edit {
        it[ANALYTICS_REFRESH_LAST_INSIGHT_COUNT] = count
        it[ANALYTICS_REFRESH_LAST_RUN_EPOCH_MS] = runMs
    }

    suspend fun setBehavioralReminderSnapshot(message: String, runMs: Long = System.currentTimeMillis()) = context.dataStore.edit {
        it[REMINDER_LAST_MESSAGE] = message
        it[REMINDER_LAST_RUN_EPOCH_MS] = runMs
    }

    suspend fun setRecurringDiscoverySnapshot(candidateCount: Int, runMs: Long = System.currentTimeMillis(), scanWatermark: Long = runMs) = context.dataStore.edit {
        it[RECURRING_DISCOVERY_CANDIDATE_COUNT] = candidateCount
        it[RECURRING_DISCOVERY_LAST_RUN_EPOCH_MS] = runMs
        it[RECURRING_DISCOVERY_SCAN_WATERMARK_EPOCH_MS] = scanWatermark
    }

    suspend fun addCoPilotRiskOverrideMerchant(normalizedMerchant: String) {
        val merchant = normalizedMerchant.trim().lowercase()
        if (merchant.isBlank()) return
        context.dataStore.edit { it[COPILOT_RISK_OVERRIDE_MERCHANTS] = (it[COPILOT_RISK_OVERRIDE_MERCHANTS] ?: emptySet()) + merchant }
    }
    
    suspend fun setAnomalySensitivity(value: AnomalySensitivity) = context.dataStore.edit { it[ANOMALY_SENSITIVITY] = value.key }
    suspend fun setDiscretionaryCategoryIds(ids: Set<Long>?) = context.dataStore.edit { if (ids == null) it.remove(DISCRETIONARY_CATEGORY_IDS) else it[DISCRETIONARY_CATEGORY_IDS] = ids.map { it.toString() }.toSet() }
    suspend fun setInsightAnomalyRulesEnabled(enabled: Boolean) = context.dataStore.edit { it[INSIGHT_ANOMALY_RULES_ENABLED] = enabled }
    suspend fun setInsightLifestyleInflationEnabled(enabled: Boolean) = context.dataStore.edit { it[INSIGHT_LIFESTYLE_INFLATION_ENABLED] = enabled }
    suspend fun setInsightGhostSubscriptionEnabled(enabled: Boolean) = context.dataStore.edit { it[INSIGHT_GHOST_SUBSCRIPTION_ENABLED] = enabled }
    suspend fun setPaydayDay(day: Int) = context.dataStore.edit { it[PAYDAY_DAY] = day.coerceIn(1, 28) }
    suspend fun dismissInsight(key: String) = context.dataStore.edit { it[DISMISSED_INSIGHT_KEYS] = (it[DISMISSED_INSIGHT_KEYS] ?: emptySet()) + key }
    suspend fun setWeeklyReviewLastShownDate(date: String) = context.dataStore.edit { it[WEEKLY_REVIEW_LAST_SHOWN_DATE] = date }
    suspend fun setRecurringLastFailure(message: String, epochMs: Long = System.currentTimeMillis()) = context.dataStore.edit { it[RECURRING_LAST_FAILURE_MESSAGE] = message; it[RECURRING_LAST_FAILURE_EPOCH_MS] = epochMs }
    suspend fun clearRecurringLastFailure() = context.dataStore.edit { it.remove(RECURRING_LAST_FAILURE_MESSAGE); it.remove(RECURRING_LAST_FAILURE_EPOCH_MS) }
}
