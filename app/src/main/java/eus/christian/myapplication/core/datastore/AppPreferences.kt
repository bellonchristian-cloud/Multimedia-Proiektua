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
        val DEFAULT_REST_SEC = intPreferencesKey("default_rest_sec")
        val DEFAULT_TARGET_RIR = intPreferencesKey("default_target_rir")
        val REST_AUTO_START = booleanPreferencesKey("rest_auto_start")
        val EXERCISE_REST_OVERRIDES = stringPreferencesKey("exercise_rest_overrides")
        val EXERCISE_RIR_OVERRIDES = stringPreferencesKey("exercise_rir_overrides")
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
        val WORKOUT_SESSION_ID = stringPreferencesKey("workout_session_id")
        val WORKOUT_SESSION_NAME = stringPreferencesKey("workout_session_name")
        val WORKOUT_SESSION_STARTED_MS = longPreferencesKey("workout_session_started_ms")
        val WORKOUT_EXERCISE_NAME = stringPreferencesKey("workout_exercise_name")
        val WORKOUT_EXERCISE_INDEX = intPreferencesKey("workout_exercise_index")
        val WORKOUT_EXERCISE_TOTAL = intPreferencesKey("workout_exercise_total")
        val WORKOUT_SET_NUMBER = intPreferencesKey("workout_set_number")
        val WORKOUT_SET_TOTAL = intPreferencesKey("workout_set_total")
        val WORKOUT_SETS_COMPLETED = intPreferencesKey("workout_sets_completed")
        val WORKOUT_SET_WEIGHT = longPreferencesKey("workout_set_weight_centi")
        val WORKOUT_SET_REPS = intPreferencesKey("workout_set_reps")
        val WORKOUT_SESSION_EXERCISE_ID = stringPreferencesKey("workout_session_exercise_id")
        val WORKOUT_ACTIVE_SET_ID = stringPreferencesKey("workout_active_set_id")
        val WORKOUT_EXERCISE_SEGMENTS = stringPreferencesKey("workout_exercise_segments")
        val WORKOUT_EXERCISE_DONE = stringPreferencesKey("workout_exercise_done")
        val WORKOUT_PROGRESS_SETS = intPreferencesKey("workout_progress_sets")
        val ACTIVE_REST_TOTAL_SEC = intPreferencesKey("active_rest_total_sec")
        val ACTIVE_REST_PAUSED = booleanPreferencesKey("active_rest_paused")
        val ACTIVE_REST_REMAINING_MS = longPreferencesKey("active_rest_remaining_ms")
        val ACTIVE_REST_SET_NUMBER = intPreferencesKey("active_rest_set_number")
        val ACTIVE_REST_SET_TOTAL = intPreferencesKey("active_rest_set_total")
        val ACTIVE_REST_SET_REPS = intPreferencesKey("active_rest_set_reps")
        val ACTIVE_REST_SET_WEIGHT = longPreferencesKey("active_rest_set_weight_centi")
        val WORKOUT_SESSION_PAUSED = booleanPreferencesKey("workout_session_paused")
        val WORKOUT_SESSION_PAUSED_AT = longPreferencesKey("workout_session_paused_at_ms")
        val WORKOUT_SESSION_PAUSED_TOTAL = longPreferencesKey("workout_session_paused_total_ms")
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

    val defaultRestSec: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.DEFAULT_REST_SEC] ?: 120).coerceIn(0, 1800)
    }

    val defaultTargetRir: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.DEFAULT_TARGET_RIR] ?: 2).coerceIn(0, 10)
    }

    val restAutoStart: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.REST_AUTO_START] ?: true
    }

    val exerciseRestOverrides: Flow<Map<String, Int>> = context.dataStore.data.map { prefs ->
        parseExerciseRestOverrides(prefs[Keys.EXERCISE_REST_OVERRIDES])
    }

    val exerciseRirOverrides: Flow<Map<String, Int>> = context.dataStore.data.map { prefs ->
        parseExerciseRirOverrides(prefs[Keys.EXERCISE_RIR_OVERRIDES])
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

    suspend fun setDefaultRestSec(seconds: Int) {
        context.dataStore.edit { prefs ->
            val normalized = seconds.coerceIn(0, 1800)
            prefs[Keys.DEFAULT_REST_SEC] = normalized
            val pruned = parseExerciseRestOverrides(prefs[Keys.EXERCISE_REST_OVERRIDES])
                .filterValues { it != normalized }
            writeExerciseRestOverrides(prefs, pruned)
        }
    }

    suspend fun setDefaultTargetRir(rir: Int) {
        context.dataStore.edit { prefs ->
            val normalized = rir.coerceIn(0, 10)
            prefs[Keys.DEFAULT_TARGET_RIR] = normalized
            val pruned = parseExerciseRirOverrides(prefs[Keys.EXERCISE_RIR_OVERRIDES])
                .filterValues { it != normalized }
            writeExerciseRirOverrides(prefs, pruned)
        }
    }

    suspend fun setRestAutoStart(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REST_AUTO_START] = enabled }
    }

    suspend fun setExerciseRestOverride(exerciseId: String, seconds: Int) {
        context.dataStore.edit { prefs ->
            val normalized = seconds.coerceIn(0, 1800)
            val base = (prefs[Keys.DEFAULT_REST_SEC] ?: 120).coerceIn(0, 1800)
            val overrides = parseExerciseRestOverrides(prefs[Keys.EXERCISE_REST_OVERRIDES]).toMutableMap()
            if (normalized == base) {
                overrides.remove(exerciseId)
            } else {
                overrides[exerciseId] = normalized
            }
            writeExerciseRestOverrides(prefs, overrides)
        }
    }

    suspend fun removeExerciseRestOverride(exerciseId: String) {
        context.dataStore.edit { prefs ->
            val overrides = parseExerciseRestOverrides(prefs[Keys.EXERCISE_REST_OVERRIDES]).toMutableMap()
            overrides.remove(exerciseId)
            writeExerciseRestOverrides(prefs, overrides)
        }
    }

    suspend fun setExerciseRirOverride(exerciseId: String, rir: Int) {
        context.dataStore.edit { prefs ->
            val normalized = rir.coerceIn(0, 10)
            val base = (prefs[Keys.DEFAULT_TARGET_RIR] ?: 2).coerceIn(0, 10)
            val overrides = parseExerciseRirOverrides(prefs[Keys.EXERCISE_RIR_OVERRIDES]).toMutableMap()
            if (normalized == base) {
                overrides.remove(exerciseId)
            } else {
                overrides[exerciseId] = normalized
            }
            writeExerciseRirOverrides(prefs, overrides)
        }
    }

    suspend fun removeExerciseRirOverride(exerciseId: String) {
        context.dataStore.edit { prefs ->
            val overrides = parseExerciseRirOverrides(prefs[Keys.EXERCISE_RIR_OVERRIDES]).toMutableMap()
            overrides.remove(exerciseId)
            writeExerciseRirOverrides(prefs, overrides)
        }
    }

    suspend fun effectiveTargetRir(exerciseId: String): Int {
        val prefs = context.dataStore.data.first()
        val base = (prefs[Keys.DEFAULT_TARGET_RIR] ?: 2).coerceIn(0, 10)
        return parseExerciseRirOverrides(prefs[Keys.EXERCISE_RIR_OVERRIDES])[exerciseId] ?: base
    }

    suspend fun effectiveRestSec(exerciseId: String): Int {
        val prefs = context.dataStore.data.first()
        val base = (prefs[Keys.DEFAULT_REST_SEC] ?: 120).coerceIn(0, 1800)
        return parseExerciseRestOverrides(prefs[Keys.EXERCISE_REST_OVERRIDES])[exerciseId] ?: base
    }

    private fun parseExerciseRestOverrides(raw: String?): Map<String, Int> =
        raw.orEmpty().split(',').mapNotNull { entry ->
            val separator = entry.lastIndexOf('=')
            if (separator <= 0) return@mapNotNull null
            val id = entry.substring(0, separator)
            val seconds = entry.substring(separator + 1).toIntOrNull() ?: return@mapNotNull null
            id to seconds.coerceIn(0, 1800)
        }.toMap()

    private fun writeExerciseRestOverrides(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        overrides: Map<String, Int>,
    ) {
        if (overrides.isEmpty()) {
            prefs.remove(Keys.EXERCISE_REST_OVERRIDES)
        } else {
            prefs[Keys.EXERCISE_REST_OVERRIDES] = overrides.entries
                .sortedBy { it.key }
                .joinToString(",") { (id, seconds) -> "$id=$seconds" }
        }
    }

    private fun parseExerciseRirOverrides(raw: String?): Map<String, Int> =
        raw.orEmpty().split(',').mapNotNull { entry ->
            val separator = entry.lastIndexOf('=')
            if (separator <= 0) return@mapNotNull null
            val id = entry.substring(0, separator)
            val rir = entry.substring(separator + 1).toIntOrNull() ?: return@mapNotNull null
            id to rir.coerceIn(0, 10)
        }.toMap()

    private fun writeExerciseRirOverrides(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        overrides: Map<String, Int>,
    ) {
        if (overrides.isEmpty()) {
            prefs.remove(Keys.EXERCISE_RIR_OVERRIDES)
        } else {
            prefs[Keys.EXERCISE_RIR_OVERRIDES] = overrides.entries
                .sortedBy { it.key }
                .joinToString(",") { (id, rir) -> "$id=$rir" }
        }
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

    suspend fun saveWorkoutSnapshot(
        sessionId: String,
        sessionName: String,
        sessionStartedAtMs: Long?,
        exerciseName: String?,
        exerciseIndex: Int,
        exerciseTotal: Int,
        setNumber: Int,
        setTotal: Int,
        setsCompleted: Int,
        weightKg: Double?,
        reps: Int?,
        sessionExerciseId: String? = null,
        activeSetId: String? = null,
        exerciseSegments: List<Int>? = null,
        exerciseDone: List<Boolean>? = null,
        progressSets: Int = 0,
    ) {
        context.dataStore.edit { prefs ->
            val previousSession = prefs[Keys.WORKOUT_SESSION_ID]
            if (previousSession != null && previousSession != sessionId) {
                clearRestKeys(prefs)
                clearPauseKeys(prefs)
            }
            prefs[Keys.WORKOUT_SESSION_ID] = sessionId
            prefs[Keys.WORKOUT_SESSION_NAME] = sessionName
            if (sessionStartedAtMs != null) prefs[Keys.WORKOUT_SESSION_STARTED_MS] = sessionStartedAtMs else prefs.remove(Keys.WORKOUT_SESSION_STARTED_MS)
            if (exerciseName != null) prefs[Keys.WORKOUT_EXERCISE_NAME] = exerciseName else prefs.remove(Keys.WORKOUT_EXERCISE_NAME)
            prefs[Keys.WORKOUT_EXERCISE_INDEX] = exerciseIndex
            prefs[Keys.WORKOUT_EXERCISE_TOTAL] = exerciseTotal
            prefs[Keys.WORKOUT_SET_NUMBER] = setNumber
            prefs[Keys.WORKOUT_SET_TOTAL] = setTotal
            prefs[Keys.WORKOUT_SETS_COMPLETED] = setsCompleted
            if (weightKg != null) prefs[Keys.WORKOUT_SET_WEIGHT] = (weightKg * 100).toLong() else prefs.remove(Keys.WORKOUT_SET_WEIGHT)
            if (reps != null) prefs[Keys.WORKOUT_SET_REPS] = reps else prefs.remove(Keys.WORKOUT_SET_REPS)
            if (sessionExerciseId != null) prefs[Keys.WORKOUT_SESSION_EXERCISE_ID] = sessionExerciseId else prefs.remove(Keys.WORKOUT_SESSION_EXERCISE_ID)
            if (activeSetId != null) prefs[Keys.WORKOUT_ACTIVE_SET_ID] = activeSetId else prefs.remove(Keys.WORKOUT_ACTIVE_SET_ID)
            if (exerciseSegments != null) prefs[Keys.WORKOUT_EXERCISE_SEGMENTS] = exerciseSegments.joinToString(",") else prefs.remove(Keys.WORKOUT_EXERCISE_SEGMENTS)
            if (exerciseDone != null) prefs[Keys.WORKOUT_EXERCISE_DONE] = exerciseDone.joinToString(",") { if (it) "1" else "0" } else prefs.remove(Keys.WORKOUT_EXERCISE_DONE)
            prefs[Keys.WORKOUT_PROGRESS_SETS] = progressSets
        }
    }

    suspend fun clearWorkoutSnapshot() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.WORKOUT_SESSION_ID)
            prefs.remove(Keys.WORKOUT_SESSION_NAME)
            prefs.remove(Keys.WORKOUT_SESSION_STARTED_MS)
            prefs.remove(Keys.WORKOUT_EXERCISE_NAME)
            prefs.remove(Keys.WORKOUT_EXERCISE_INDEX)
            prefs.remove(Keys.WORKOUT_EXERCISE_TOTAL)
            prefs.remove(Keys.WORKOUT_SET_NUMBER)
            prefs.remove(Keys.WORKOUT_SET_TOTAL)
            prefs.remove(Keys.WORKOUT_SETS_COMPLETED)
            prefs.remove(Keys.WORKOUT_SET_WEIGHT)
            prefs.remove(Keys.WORKOUT_SET_REPS)
            prefs.remove(Keys.WORKOUT_SESSION_EXERCISE_ID)
            prefs.remove(Keys.WORKOUT_ACTIVE_SET_ID)
            prefs.remove(Keys.WORKOUT_EXERCISE_SEGMENTS)
            prefs.remove(Keys.WORKOUT_EXERCISE_DONE)
            prefs.remove(Keys.WORKOUT_PROGRESS_SETS)
            clearRestKeys(prefs)
            clearPauseKeys(prefs)
        }
    }

    val workoutTimer: Flow<WorkoutTimerSnapshot> = context.dataStore.data.map { prefs ->
        WorkoutTimerSnapshot(
            sessionId = prefs[Keys.WORKOUT_SESSION_ID],
            sessionName = prefs[Keys.WORKOUT_SESSION_NAME] ?: "",
            sessionStartedAtMs = prefs[Keys.WORKOUT_SESSION_STARTED_MS],
            exerciseName = prefs[Keys.WORKOUT_EXERCISE_NAME] ?: "",
            exerciseIndex = prefs[Keys.WORKOUT_EXERCISE_INDEX] ?: 0,
            exerciseTotal = prefs[Keys.WORKOUT_EXERCISE_TOTAL] ?: 0,
            setNumber = prefs[Keys.WORKOUT_SET_NUMBER] ?: 0,
            setTotal = prefs[Keys.WORKOUT_SET_TOTAL] ?: 0,
            setsCompleted = prefs[Keys.WORKOUT_SETS_COMPLETED] ?: 0,
            weightKg = prefs[Keys.WORKOUT_SET_WEIGHT]?.let { it / 100.0 },
            reps = prefs[Keys.WORKOUT_SET_REPS],
            sessionExerciseId = prefs[Keys.WORKOUT_SESSION_EXERCISE_ID],
            activeSetId = prefs[Keys.WORKOUT_ACTIVE_SET_ID],
            exerciseSegmentsCsv = prefs[Keys.WORKOUT_EXERCISE_SEGMENTS] ?: "",
            exerciseDoneCsv = prefs[Keys.WORKOUT_EXERCISE_DONE] ?: "",
            progressSets = prefs[Keys.WORKOUT_PROGRESS_SETS] ?: 0,
            restSessionId = prefs[Keys.ACTIVE_REST_SESSION],
            restEndMs = prefs[Keys.ACTIVE_REST_END],
            restPaused = prefs[Keys.ACTIVE_REST_PAUSED] ?: false,
            restRemainingMs = prefs[Keys.ACTIVE_REST_REMAINING_MS] ?: 0L,
            restTotalSec = prefs[Keys.ACTIVE_REST_TOTAL_SEC] ?: 0,
            restSetNumber = prefs[Keys.ACTIVE_REST_SET_NUMBER] ?: 0,
            restSetTotal = prefs[Keys.ACTIVE_REST_SET_TOTAL] ?: 0,
            restReps = prefs[Keys.ACTIVE_REST_SET_REPS],
            restWeightKg = prefs[Keys.ACTIVE_REST_SET_WEIGHT]?.let { it / 100.0 },
            sessionPaused = prefs[Keys.WORKOUT_SESSION_PAUSED] ?: false,
            sessionPausedAtMs = prefs[Keys.WORKOUT_SESSION_PAUSED_AT],
            sessionPausedTotalMs = prefs[Keys.WORKOUT_SESSION_PAUSED_TOTAL] ?: 0L,
        )
    }

    suspend fun readWorkoutTimer(): WorkoutTimerSnapshot = workoutTimer.first()

    suspend fun saveActiveRest(
        sessionId: String,
        endEpochMs: Long,
        totalSec: Int = 0,
        setNumber: Int = 0,
        setTotal: Int = 0,
        reps: Int? = null,
        weightKg: Double? = null,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_REST_SESSION] = sessionId
            prefs[Keys.ACTIVE_REST_END] = endEpochMs
            prefs[Keys.ACTIVE_REST_TOTAL_SEC] = totalSec
            prefs[Keys.ACTIVE_REST_PAUSED] = false
            prefs.remove(Keys.ACTIVE_REST_REMAINING_MS)
            prefs[Keys.ACTIVE_REST_SET_NUMBER] = setNumber
            prefs[Keys.ACTIVE_REST_SET_TOTAL] = setTotal
            if (reps != null) prefs[Keys.ACTIVE_REST_SET_REPS] = reps else prefs.remove(Keys.ACTIVE_REST_SET_REPS)
            if (weightKg != null) prefs[Keys.ACTIVE_REST_SET_WEIGHT] = (weightKg * 100).toLong() else prefs.remove(Keys.ACTIVE_REST_SET_WEIGHT)
        }
    }

    suspend fun clearActiveRest() {
        context.dataStore.edit { prefs -> clearRestKeys(prefs) }
    }

    suspend fun readActiveRest(): Pair<String, Long>? {
        val prefs = context.dataStore.data.first()
        val session = prefs[Keys.ACTIVE_REST_SESSION] ?: return null
        val end = prefs[Keys.ACTIVE_REST_END] ?: return null
        return session to end
    }

    suspend fun adjustActiveRest(deltaMs: Long, nowMs: Long) {
        context.dataStore.edit { prefs ->
            val session = prefs[Keys.ACTIVE_REST_SESSION] ?: return@edit
            if (prefs[Keys.ACTIVE_REST_PAUSED] == true) {
                val remaining = ((prefs[Keys.ACTIVE_REST_REMAINING_MS] ?: 0L) + deltaMs).coerceAtLeast(0L)
                if (remaining <= 0L) {
                    clearRestKeys(prefs)
                } else {
                    prefs[Keys.ACTIVE_REST_REMAINING_MS] = remaining
                }
            } else {
                val end = prefs[Keys.ACTIVE_REST_END] ?: return@edit
                val adjusted = end + deltaMs
                if (adjusted <= nowMs) {
                    clearRestKeys(prefs)
                } else {
                    prefs[Keys.ACTIVE_REST_SESSION] = session
                    prefs[Keys.ACTIVE_REST_END] = adjusted
                }
            }
        }
    }

    suspend fun toggleWorkoutPause(nowMs: Long) {
        context.dataStore.edit { prefs ->
            val paused = prefs[Keys.WORKOUT_SESSION_PAUSED] ?: false
            if (!paused) {
                prefs[Keys.WORKOUT_SESSION_PAUSED] = true
                prefs[Keys.WORKOUT_SESSION_PAUSED_AT] = nowMs
                val restSession = prefs[Keys.ACTIVE_REST_SESSION]
                val restEnd = prefs[Keys.ACTIVE_REST_END]
                if (restSession != null && restEnd != null && restEnd > nowMs) {
                    prefs[Keys.ACTIVE_REST_REMAINING_MS] = restEnd - nowMs
                    prefs[Keys.ACTIVE_REST_PAUSED] = true
                    prefs.remove(Keys.ACTIVE_REST_END)
                }
            } else {
                val pausedAt = prefs[Keys.WORKOUT_SESSION_PAUSED_AT] ?: nowMs
                val totalPaused = (prefs[Keys.WORKOUT_SESSION_PAUSED_TOTAL] ?: 0L) + (nowMs - pausedAt).coerceAtLeast(0L)
                prefs[Keys.WORKOUT_SESSION_PAUSED] = false
                prefs.remove(Keys.WORKOUT_SESSION_PAUSED_AT)
                prefs[Keys.WORKOUT_SESSION_PAUSED_TOTAL] = totalPaused
                if (prefs[Keys.ACTIVE_REST_PAUSED] == true && prefs[Keys.ACTIVE_REST_SESSION] != null) {
                    val remaining = (prefs[Keys.ACTIVE_REST_REMAINING_MS] ?: 0L).coerceAtLeast(0L)
                    if (remaining <= 0L) {
                        clearRestKeys(prefs)
                    } else {
                        prefs[Keys.ACTIVE_REST_END] = nowMs + remaining
                        prefs[Keys.ACTIVE_REST_PAUSED] = false
                        prefs.remove(Keys.ACTIVE_REST_REMAINING_MS)
                    }
                }
            }
        }
    }

    private fun clearRestKeys(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        prefs.remove(Keys.ACTIVE_REST_SESSION)
        prefs.remove(Keys.ACTIVE_REST_END)
        prefs.remove(Keys.ACTIVE_REST_TOTAL_SEC)
        prefs.remove(Keys.ACTIVE_REST_PAUSED)
        prefs.remove(Keys.ACTIVE_REST_REMAINING_MS)
        prefs.remove(Keys.ACTIVE_REST_SET_NUMBER)
        prefs.remove(Keys.ACTIVE_REST_SET_TOTAL)
        prefs.remove(Keys.ACTIVE_REST_SET_REPS)
        prefs.remove(Keys.ACTIVE_REST_SET_WEIGHT)
    }

    private fun clearPauseKeys(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        prefs.remove(Keys.WORKOUT_SESSION_PAUSED)
        prefs.remove(Keys.WORKOUT_SESSION_PAUSED_AT)
        prefs.remove(Keys.WORKOUT_SESSION_PAUSED_TOTAL)
    }
}

data class WorkoutTimerSnapshot(
    val sessionId: String? = null,
    val sessionName: String = "",
    val sessionStartedAtMs: Long? = null,
    val exerciseName: String = "",
    val exerciseIndex: Int = 0,
    val exerciseTotal: Int = 0,
    val setNumber: Int = 0,
    val setTotal: Int = 0,
    val setsCompleted: Int = 0,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val sessionExerciseId: String? = null,
    val activeSetId: String? = null,
    val exerciseSegmentsCsv: String = "",
    val exerciseDoneCsv: String = "",
    val progressSets: Int = 0,
    val restSessionId: String? = null,
    val restEndMs: Long? = null,
    val restPaused: Boolean = false,
    val restRemainingMs: Long = 0L,
    val restTotalSec: Int = 0,
    val restSetNumber: Int = 0,
    val restSetTotal: Int = 0,
    val restReps: Int? = null,
    val restWeightKg: Double? = null,
    val sessionPaused: Boolean = false,
    val sessionPausedAtMs: Long? = null,
    val sessionPausedTotalMs: Long = 0L,
) {
    val isResting: Boolean get() = restSessionId != null && (restEndMs != null || restPaused)

    fun restRemainingMsAt(nowMs: Long): Long = when {
        restPaused -> restRemainingMs.coerceAtLeast(0L)
        restEndMs != null -> (restEndMs - nowMs).coerceAtLeast(0L)
        else -> 0L
    }

    fun elapsedMsAt(nowMs: Long): Long {
        val start = sessionStartedAtMs ?: return 0L
        val reference = if (sessionPaused) (sessionPausedAtMs ?: nowMs) else nowMs
        return (reference - start - sessionPausedTotalMs).coerceAtLeast(0L)
    }
}
