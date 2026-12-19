package eus.christian.myapplication.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.domain.model.AppLanguage
import eus.christian.myapplication.domain.model.CycleSettings
import eus.christian.myapplication.domain.model.ThemeMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "app_preferences")

@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("app_language")
        val CATALOG_VERSION = intPreferencesKey("catalog_version")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val CHECKIN_REMINDER_HOUR = intPreferencesKey("checkin_reminder_hour")
        val STEPS_TRACKING_ENABLED = booleanPreferencesKey("steps_tracking_enabled")
        val ACTIVE_REST_SESSION = stringPreferencesKey("active_rest_session_id")
        val ACTIVE_REST_END = longPreferencesKey("active_rest_end_ms")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val STEP_TRACKER_DAY = stringPreferencesKey("step_tracker_day")
        val STEP_TRACKER_LAST_RAW = longPreferencesKey("step_tracker_last_raw")
        val STEP_TRACKER_STEPS = intPreferencesKey("step_tracker_steps")
        val AUTO_PUBLIC_STATS = booleanPreferencesKey("auto_public_stats")
        val PUBLIC_STATS_PENDING = booleanPreferencesKey("public_stats_sync_pending")
        val CHECKIN_REMINDER_ENABLED = booleanPreferencesKey("checkin_reminder_enabled")
        val WORKOUT_NOTIFICATIONS_ENABLED = booleanPreferencesKey("workout_notifications_enabled")
        val SESSION_REMINDER_ENABLED = booleanPreferencesKey("session_reminder_enabled")
        val SESSION_REMINDER_HOUR = intPreferencesKey("session_reminder_hour")
        val CYCLE_ENABLED = booleanPreferencesKey("cycle_enabled")
        val CYCLE_LAST_PERIOD_START = stringPreferencesKey("cycle_last_period_start")
        val CYCLE_LENGTH = intPreferencesKey("cycle_length_days")
        val CYCLE_PERIOD_LENGTH = intPreferencesKey("cycle_period_length_days")
        val CYCLE_PREGNANCY = booleanPreferencesKey("cycle_pregnancy")
        val CYCLE_PREGNANCY_START = stringPreferencesKey("cycle_pregnancy_start")
        val STEP_DAILY_GOAL = intPreferencesKey("step_daily_goal")
        val STEP_WEEKLY_GOAL = intPreferencesKey("step_weekly_goal")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        prefs[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    }

    val language: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM
    }

    val catalogVersion: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.CATALOG_VERSION] ?: 0
    }

    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_DONE] ?: false
    }

    val checkinReminderHour: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.CHECKIN_REMINDER_HOUR] ?: 20
    }

    val stepsTrackingEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.STEPS_TRACKING_ENABLED] ?: false
    }

    val soundEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.SOUND_ENABLED] ?: true
    }

    val hapticsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.HAPTICS_ENABLED] ?: true
    }

    val autoPublicStats: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_PUBLIC_STATS] ?: true
    }

    val publicStatsSyncPending: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.PUBLIC_STATS_PENDING] ?: false
    }

    val checkinReminderEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.CHECKIN_REMINDER_ENABLED] ?: true
    }

    val workoutNotificationsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.WORKOUT_NOTIFICATIONS_ENABLED] ?: true
    }

    val sessionReminderEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.SESSION_REMINDER_ENABLED] ?: true
    }

    val sessionReminderHour: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.SESSION_REMINDER_HOUR] ?: 18).coerceIn(0, 23)
    }

    val stepDailyGoal: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.STEP_DAILY_GOAL] ?: 10_000).coerceIn(1_000, 100_000)
    }

    val stepWeeklyGoal: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.STEP_WEEKLY_GOAL] ?: 70_000).coerceIn(5_000, 500_000)
    }

    val cycleSettings: Flow<CycleSettings> = context.dataStore.data.map { prefs ->
        CycleSettings(
            enabled = prefs[Keys.CYCLE_ENABLED] ?: false,
            lastPeriodStart = prefs[Keys.CYCLE_LAST_PERIOD_START]?.let { value ->
                runCatching { java.time.LocalDate.parse(value) }.getOrNull()
            },
            cycleLengthDays = (prefs[Keys.CYCLE_LENGTH] ?: 28).coerceIn(18, 60),
            periodLengthDays = (prefs[Keys.CYCLE_PERIOD_LENGTH] ?: 5).coerceIn(1, 15),
            pregnancy = prefs[Keys.CYCLE_PREGNANCY] ?: false,
            pregnancyStart = prefs[Keys.CYCLE_PREGNANCY_START]?.let { value ->
                runCatching { java.time.LocalDate.parse(value) }.getOrNull()
            },
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME] = mode.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setCatalogVersion(version: Int) {
        context.dataStore.edit { it[Keys.CATALOG_VERSION] = version }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setCheckinReminderHour(hour: Int) {
        context.dataStore.edit { it[Keys.CHECKIN_REMINDER_HOUR] = hour.coerceIn(0, 23) }
    }

    suspend fun setStepsTrackingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STEPS_TRACKING_ENABLED] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setAutoPublicStats(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PUBLIC_STATS] = enabled }
    }

    suspend fun setPublicStatsSyncPending(pending: Boolean) {
        context.dataStore.edit { it[Keys.PUBLIC_STATS_PENDING] = pending }
    }

    suspend fun setCheckinReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CHECKIN_REMINDER_ENABLED] = enabled }
    }

    suspend fun setWorkoutNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WORKOUT_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setSessionReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SESSION_REMINDER_ENABLED] = enabled }
    }

    suspend fun setSessionReminderHour(hour: Int) {
        context.dataStore.edit { it[Keys.SESSION_REMINDER_HOUR] = hour.coerceIn(0, 23) }
    }

    suspend fun setStepGoals(dailyGoal: Int, weeklyGoal: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STEP_DAILY_GOAL] = dailyGoal.coerceIn(1_000, 100_000)
            prefs[Keys.STEP_WEEKLY_GOAL] = weeklyGoal.coerceIn(5_000, 500_000)
        }
    }

    suspend fun updateCycleSettings(settings: CycleSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CYCLE_ENABLED] = settings.enabled
            settings.lastPeriodStart?.let { prefs[Keys.CYCLE_LAST_PERIOD_START] = it.toString() }
                ?: prefs.remove(Keys.CYCLE_LAST_PERIOD_START)
            prefs[Keys.CYCLE_LENGTH] = settings.cycleLengthDays.coerceIn(18, 60)
            prefs[Keys.CYCLE_PERIOD_LENGTH] = settings.periodLengthDays.coerceIn(1, 15)
            prefs[Keys.CYCLE_PREGNANCY] = settings.pregnancy
            settings.pregnancyStart?.let { prefs[Keys.CYCLE_PREGNANCY_START] = it.toString() }
                ?: prefs.remove(Keys.CYCLE_PREGNANCY_START)
        }
    }

    suspend fun readStepTrackerState(): Triple<java.time.LocalDate, Long, Int>? {
        val prefs = context.dataStore.data.first()
        val day = prefs[Keys.STEP_TRACKER_DAY]?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() } ?: return null
        val raw = prefs[Keys.STEP_TRACKER_LAST_RAW] ?: return null
        val steps = prefs[Keys.STEP_TRACKER_STEPS] ?: 0
        return Triple(day, raw, steps)
    }

    suspend fun saveStepTrackerState(day: java.time.LocalDate, lastRaw: Long, stepsToday: Int) {
        context.dataStore.edit {
            it[Keys.STEP_TRACKER_DAY] = day.toString()
            it[Keys.STEP_TRACKER_LAST_RAW] = lastRaw
            it[Keys.STEP_TRACKER_STEPS] = stepsToday
        }
    }

    suspend fun saveActiveRest(sessionId: String, endEpochMs: Long) {
        context.dataStore.edit {
            it[Keys.ACTIVE_REST_SESSION] = sessionId
            it[Keys.ACTIVE_REST_END] = endEpochMs
        }
    }

    suspend fun clearActiveRest() {
        context.dataStore.edit {
            it.remove(Keys.ACTIVE_REST_SESSION)
            it.remove(Keys.ACTIVE_REST_END)
        }
    }

    suspend fun readActiveRest(): Pair<String, Long>? {
        val prefs = context.dataStore.data.map { it }.first()
        val session = prefs[Keys.ACTIVE_REST_SESSION] ?: return null
        val end = prefs[Keys.ACTIVE_REST_END] ?: return null
        return session to end
    }
}
