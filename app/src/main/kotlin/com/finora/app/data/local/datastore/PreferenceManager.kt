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
    private val THEME_MODE = stringPreferencesKey("theme_mode")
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
    private val DISMISSED_INSIGHT_EXPIRATIONS = stringPreferencesKey("dismissed_insight_expirations")
    private val APP_LANGUAGE = stringPreferencesKey("app_language")
    private val WEEKLY_REVIEW_LAST_SHOWN_DATE = stringPreferencesKey("weekly_review_last_shown_date")
    private val IS_BALANCE_VISIBLE = booleanPreferencesKey("is_balance_visible")
    private val SETUP_CHECKLIST_DISMISSED = booleanPreferencesKey("setup_checklist_dismissed")
    private val FORECAST_HORIZON_DAYS = intPreferencesKey("forecast_horizon_days")
    private val FORECAST_CONSERVATISM = floatPreferencesKey("forecast_conservatism")
    private val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
    private val AUTO_CAT_CONFIDENCE_THRESHOLD = floatPreferencesKey("auto_cat_confidence_threshold")
    private val LAST_BACKUP_EPOCH_MS = longPreferencesKey("last_backup_epoch_ms")
    private val AUTO_SNAPSHOT_ENABLED = booleanPreferencesKey("auto_snapshot_enabled")
    private val AI_CONSENT_ACCEPTED = booleanPreferencesKey("ai_consent_accepted")
    private val AI_CONSENT_EPOCH_MS = longPreferencesKey("ai_consent_epoch_ms")

    val isOnboardingCompleted: Flow<Boolean> = context.dataStore.data.map { it[ONBOARDING_COMPLETED] ?: false }
    val lastHealthScore: Flow<Int?> = context.dataStore.data.map { it[LAST_HEALTH_SCORE] }
    val isDarkMode: Flow<Boolean> = context.dataStore.data.map { it[DARK_MODE] ?: false }

    /**
     * "system" (follow the phone), "light" or "dark". Someone who had switched the old dark-mode
     * toggle on keeps dark; everyone else now follows the phone.
     */
    val themeMode: Flow<String> = context.dataStore.data.map {
        it[THEME_MODE] ?: if (it[DARK_MODE] == true) THEME_DARK else THEME_SYSTEM
    }
    val notificationsEnabled: Flow<Boolean> = context.dataStore.data.map { it[NOTIFICATIONS_ENABLED] ?: true }
    val appLanguage: Flow<String> = context.dataStore.data.map { it[APP_LANGUAGE] ?: "fr" }
    val userName: Flow<String?> = context.dataStore.data.map { it[USER_NAME] }
    val isBalanceVisible: Flow<Boolean> = context.dataStore.data.map { it[IS_BALANCE_VISIBLE] ?: true }
    /** "Premiers pas" card on Accueil closed by the user. */
    val setupChecklistDismissed: Flow<Boolean> = context.dataStore.data.map { it[SETUP_CHECKLIST_DISMISSED] ?: false }
    val forecastHorizonDays: Flow<Int> = context.dataStore.data.map { it[FORECAST_HORIZON_DAYS] ?: 90 }
    val forecastConservatism: Flow<Float> = context.dataStore.data.map { it[FORECAST_CONSERVATISM] ?: 1.0f }
    val hapticFeedbackEnabled: Flow<Boolean> = context.dataStore.data.map { it[HAPTIC_FEEDBACK_ENABLED] ?: true }
    val autoCatConfidenceThreshold: Flow<Float> = context.dataStore.data.map { it[AUTO_CAT_CONFIDENCE_THRESHOLD] ?: 0.6f }
    val lastBackupEpochMs: Flow<Long?> = context.dataStore.data.map { it[LAST_BACKUP_EPOCH_MS] }
    val autoSnapshotEnabled: Flow<Boolean> = context.dataStore.data.map { it[AUTO_SNAPSHOT_ENABLED] ?: true }
    val appLockEnabled: Flow<Boolean> = context.dataStore.data.map { it[APP_LOCK_ENABLED] ?: true }
    val appLockTimeoutMinutes: Flow<Int> = context.dataStore.data.map { it[APP_LOCK_TIMEOUT_MINUTES] ?: 5 }
    /** True once the user explicitly agreed to send financial context to the AI assistant. */
    val aiConsentAccepted: Flow<Boolean> = context.dataStore.data.map { it[AI_CONSENT_ACCEPTED] ?: false }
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
    
    val dismissedInsightExpirations: Flow<Map<String, Long>> = context.dataStore.data.map { prefs ->
        val json = prefs[DISMISSED_INSIGHT_EXPIRATIONS] ?: return@map emptyMap<String, Long>()
        try {
            kotlinx.serialization.json.Json.decodeFromString<Map<String, Long>>(json)
        } catch (e: Exception) {
            emptyMap()
        }
    }
    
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
    suspend fun setThemeMode(mode: String) = context.dataStore.edit { it[THEME_MODE] = mode }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[NOTIFICATIONS_ENABLED] = enabled }
    suspend fun setAppLanguage(languageCode: String) = context.dataStore.edit { it[APP_LANGUAGE] = languageCode }
    suspend fun setUserName(name: String) = context.dataStore.edit { it[USER_NAME] = name }
    suspend fun setAppLockEnabled(enabled: Boolean) = context.dataStore.edit { it[APP_LOCK_ENABLED] = enabled }
    suspend fun setAppLockTimeoutMinutes(minutes: Int) = context.dataStore.edit { it[APP_LOCK_TIMEOUT_MINUTES] = minutes.coerceIn(1, 120) }
    suspend fun setLastUnlockEpochMs(epochMs: Long) = context.dataStore.edit { it[LAST_UNLOCK_EPOCH_MS] = epochMs }
    suspend fun setAiConsentAccepted(accepted: Boolean, epochMs: Long = System.currentTimeMillis()) = context.dataStore.edit {
        it[AI_CONSENT_ACCEPTED] = accepted
        if (accepted) it[AI_CONSENT_EPOCH_MS] = epochMs else it.remove(AI_CONSENT_EPOCH_MS)
    }
    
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
    suspend fun setPaydayDay(day: Int) = context.dataStore.edit { it[PAYDAY_DAY] = day.coerceIn(1, 31) }
    suspend fun setBalanceVisible(visible: Boolean) = context.dataStore.edit { it[IS_BALANCE_VISIBLE] = visible }
    suspend fun setSetupChecklistDismissed(dismissed: Boolean) = context.dataStore.edit { it[SETUP_CHECKLIST_DISMISSED] = dismissed }
    suspend fun setForecastHorizonDays(days: Int) = context.dataStore.edit { it[FORECAST_HORIZON_DAYS] = days }
    suspend fun setForecastConservatism(value: Float) = context.dataStore.edit { it[FORECAST_CONSERVATISM] = value }
    suspend fun setHapticFeedbackEnabled(enabled: Boolean) = context.dataStore.edit { it[HAPTIC_FEEDBACK_ENABLED] = enabled }
    suspend fun setAutoCatConfidenceThreshold(value: Float) = context.dataStore.edit { it[AUTO_CAT_CONFIDENCE_THRESHOLD] = value }
    suspend fun setLastBackupEpochMs(epochMs: Long) = context.dataStore.edit { it[LAST_BACKUP_EPOCH_MS] = epochMs }
    suspend fun setAutoSnapshotEnabled(enabled: Boolean) = context.dataStore.edit { it[AUTO_SNAPSHOT_ENABLED] = enabled }
    
    suspend fun dismissInsight(key: String) = context.dataStore.edit { 
        val currentExpirationsJson = it[DISMISSED_INSIGHT_EXPIRATIONS] ?: "{}"
        val currentExpirations = try {
            kotlinx.serialization.json.Json.decodeFromString<Map<String, Long>>(currentExpirationsJson).toMutableMap()
        } catch (e: Exception) {
            mutableMapOf()
        }
        currentExpirations[key] = System.currentTimeMillis()
        it[DISMISSED_INSIGHT_EXPIRATIONS] = kotlinx.serialization.json.Json.encodeToString(currentExpirations)
    }
    
    suspend fun setWeeklyReviewLastShownDate(date: String) = context.dataStore.edit { it[WEEKLY_REVIEW_LAST_SHOWN_DATE] = date }
    suspend fun setRecurringLastFailure(message: String, epochMs: Long = System.currentTimeMillis()) = context.dataStore.edit { it[RECURRING_LAST_FAILURE_MESSAGE] = message; it[RECURRING_LAST_FAILURE_EPOCH_MS] = epochMs }
    suspend fun clearRecurringLastFailure() = context.dataStore.edit { it.remove(RECURRING_LAST_FAILURE_MESSAGE); it.remove(RECURRING_LAST_FAILURE_EPOCH_MS) }
}

const val THEME_SYSTEM = "system"
const val THEME_LIGHT = "light"
const val THEME_DARK = "dark"
