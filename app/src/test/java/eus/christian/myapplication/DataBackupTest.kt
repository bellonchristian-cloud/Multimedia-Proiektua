package eus.christian.myapplication

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.entity.AchievementStateEntity
import eus.christian.myapplication.core.database.entity.BodyWeightLogEntity
import eus.christian.myapplication.core.database.entity.CalibrationEventEntity
import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.CardioTemplateEntity
import eus.christian.myapplication.core.database.entity.ContextLogEntity
import eus.christian.myapplication.core.database.entity.DailyCheckinEntity
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanScheduleDayEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import eus.christian.myapplication.core.database.entity.PrRecordEntity
import eus.christian.myapplication.core.database.entity.RecoveryCalibrationEntity
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.SessionExerciseEntity
import eus.christian.myapplication.core.database.entity.SessionSetEntity
import eus.christian.myapplication.core.database.entity.SetLogEntity
import eus.christian.myapplication.core.database.entity.StepDayEntity
import eus.christian.myapplication.core.database.entity.UserProfileEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.data.backup.BackupFormatException
import eus.christian.myapplication.data.backup.BackupImportMode
import eus.christian.myapplication.data.backup.DataBackupManager
import eus.christian.myapplication.domain.model.AppLanguage
import eus.christian.myapplication.domain.model.CalibrationEventType
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.CheckinReason
import eus.christian.myapplication.domain.model.CycleSettings
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.ProgressionMode
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.StepSource
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.model.ThemeMode
import eus.christian.myapplication.domain.model.UnitSystem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataBackupTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var secondDatabase: AppDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var manager: DataBackupManager
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 19)
    private val clock = object : AppClock {
        override fun now(): Instant = now
        override fun today(zoneId: ZoneId): LocalDate = today
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        secondDatabase = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = AppPreferences(context)
        runBlocking { resetPreferences() }
        manager = DataBackupManager(database, preferences, clock)
    }

    @After
    fun tearDown() {
        database.close()
        secondDatabase.close()
    }

    private suspend fun resetPreferences() {
        preferences.setThemeMode(ThemeMode.SYSTEM)
        preferences.setLanguage(AppLanguage.SYSTEM)
        preferences.setSoundEnabled(true)
        preferences.setHapticsEnabled(true)
        preferences.setDefaultRestSec(120)
        preferences.setDefaultTargetRir(2)
        preferences.setRestAutoStart(true)
        preferences.setCheckinReminderEnabled(true)
        preferences.setWorkoutNotificationsEnabled(true)
        preferences.setSessionReminderEnabled(true)
        preferences.setSessionReminderHour(18)
        preferences.setCheckinReminderHour(20)
        preferences.setStepGoals(10_000, 70_000)
        preferences.setAutoPublicStats(true)
        preferences.setOnboardingDone(false)
        preferences.updateCycleSettings(CycleSettings())
    }

    private suspend fun seedCatalog(db: AppDatabase) {
        db.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "ex1",
                    nameOriginal = "barbell bench press",
                    category = "chest",
                    bodyPart = "chest",
                    equipment = "barbell",
                    target = "pectorals",
                    attribution = "© Gym visual — https://gymvisual.com/",
                ),
            ),
        )
    }

    private suspend fun seedAllUserData(db: AppDatabase) {
        db.profileDao().upsertProfile(
            UserProfileEntity(
                id = "local",
                displayName = "Ane",
                sex = Sex.FEMALE,
                birthDate = LocalDate.of(1995, 5, 4),
                heightCm = 168.0,
                units = UnitSystem.METRIC,
                socialEnabled = true,
                supabaseUserId = "secret-supabase-user",
                createdAt = now,
                updatedAt = now,
            ),
        )
        db.profileDao().insertBodyWeight(
            BodyWeightLogEntity(
                id = "w1",
                measuredAt = now,
                localDate = today,
                weightKg = 62.0,
                note = "lehengo pisua",
            ),
        )
        db.planDao().upsertPlan(
            PlanEntity(
                id = "plan1",
                name = "Push Pull Legs",
                description = "Ziklikoa",
                scheduleType = ScheduleType.CYCLIC_ROTATION,
                isActive = true,
                activeSince = today,
                createdAt = now,
                updatedAt = now,
            ),
        )
        db.planDao().upsertSession(
            PlanSessionEntity(
                id = "ps1",
                planId = "plan1",
                name = "Push",
                orderIndex = 0,
                type = SessionType.MIXED,
                notes = "nota",
            ),
        )
        db.planDao().upsertScheduleDays(
            listOf(
                PlanScheduleDayEntity(
                    id = "sd1",
                    planId = "plan1",
                    dayOfWeek = 5,
                    stepType = StepType.WORKOUT,
                    planSessionId = "ps1",
                ),
            ),
        )
        db.planDao().upsertCycleSteps(
            listOf(
                PlanCycleStepEntity(
                    id = "cs1",
                    planId = "plan1",
                    orderIndex = 0,
                    stepType = StepType.WORKOUT,
                    planSessionId = "ps1",
                    label = "Push",
                ),
            ),
        )
        db.planDao().upsertCycleState(
            PlanCycleStateEntity(
                planId = "plan1",
                nextStepIndex = 1,
                nextDate = today.plusDays(1),
                startedAt = now,
                updatedAt = now,
            ),
        )
        db.planDao().upsertExercises(
            listOf(
                PlanExerciseEntity(
                    id = "pe1",
                    planSessionId = "ps1",
                    exerciseId = "ex1",
                    orderIndex = 0,
                    restSec = 150,
                    targetRir = 2,
                    progressionEnabled = true,
                    progressionMode = ProgressionMode.AUTO,
                    weightIncrementKg = 2.5,
                ),
            ),
        )
        db.planDao().upsertSets(
            listOf(
                PlanSetEntity(
                    id = "pset1",
                    planExerciseId = "pe1",
                    setIndex = 0,
                    repMin = 8,
                    repMax = 10,
                    targetWeightKg = 70.0,
                    targetRir = 2,
                    isPerSide = true,
                ),
            ),
        )
        db.planDao().upsertCardioTemplates(
            listOf(
                CardioTemplateEntity(
                    id = "ct1",
                    planSessionId = "ps1",
                    cardioType = CardioType.RUNNING,
                    targetDistanceKm = 5.0,
                    targetDurationSec = 1800,
                    targetIntensity = Intensity.MODERATE,
                    notes = "cardio nota",
                ),
            ),
        )
        db.workoutDao().upsertOccurrence(
            ScheduledOccurrenceEntity(
                id = "occ1",
                planId = "plan1",
                planSessionId = "ps1",
                stepType = StepType.WORKOUT,
                plannedDate = today,
                status = OccurrenceStatus.COMPLETED,
                createdAt = now,
                updatedAt = now,
            ),
        )
        db.workoutDao().upsertSession(
            WorkoutSessionEntity(
                id = "ws1",
                occurrenceId = "occ1",
                planId = "plan1",
                planSessionId = "ps1",
                sessionName = "Push",
                startedAt = now,
                finishedAt = now.plusSeconds(1800),
                status = SessionStatus.COMPLETED,
                notes = "saio ona",
                localDate = today,
                createdAt = now,
                updatedAt = now,
            ),
        )
        db.workoutDao().upsertSessionExercises(
            listOf(
                SessionExerciseEntity(
                    id = "se1",
                    workoutSessionId = "ws1",
                    exerciseId = "ex1",
                    nameSnapshot = "Press banca",
                    orderIndex = 0,
                    restSec = 150,
                ),
            ),
        )
        db.workoutDao().upsertSessionSets(
            listOf(
                SessionSetEntity(
                    id = "sset1",
                    sessionExerciseId = "se1",
                    setIndex = 0,
                    repMin = 8,
                    repMax = 10,
                    targetWeightKg = 70.0,
                    targetRir = 2,
                    isPerSide = true,
                ),
            ),
        )
        db.workoutDao().upsertSetLogs(
            listOf(
                SetLogEntity(
                    id = "log1",
                    sessionSetId = "sset1",
                    weightKg = 70.0,
                    reps = 9,
                    rir = 2,
                    completed = true,
                    completedAt = now.plusSeconds(600),
                    notes = "ona",
                ),
            ),
        )
        db.workoutDao().upsertCardioLog(
            CardioLogEntity(
                id = "cl1",
                workoutSessionId = "ws1",
                performedAt = now.plusSeconds(1900),
                localDate = today,
                type = CardioType.RUNNING,
                distanceKm = 5.0,
                durationSec = 1800,
                avgHeartRateBpm = 140,
                intensity = Intensity.MODERATE,
                notes = "lasai",
            ),
        )
        db.recoveryDao().upsertCalibrations(
            listOf(
                RecoveryCalibrationEntity(
                    muscleId = "chest",
                    halfLifeHours = 60.0,
                    stimulusScale = 1.1,
                    updatedAt = now,
                    modelVersion = 1,
                ),
            ),
        )
        db.recoveryDao().upsertCheckin(
            DailyCheckinEntity(
                id = "chk1",
                localDate = today,
                muscleId = "chest",
                predictedRecovery = 70.0,
                perceivedRecovery = 50.0,
                isAccurate = false,
                reasonCode = CheckinReason.NO_REASON,
                note = "nekatuta",
                createdAt = now,
            ),
        )
        db.recoveryDao().insertCalibrationEvent(
            CalibrationEventEntity(
                id = "ce1",
                createdAt = now,
                muscleId = "chest",
                eventType = CalibrationEventType.CHECKIN_NO_REASON,
                checkinId = "chk1",
                predictedRecovery = 70.0,
                perceivedRecovery = 50.0,
                halfLifeBefore = 48.0,
                halfLifeAfter = 60.0,
                stimulusScaleBefore = 1.0,
                stimulusScaleAfter = 1.1,
                note = "doikuntza",
            ),
        )
        db.recoveryDao().upsertContext(
            ContextLogEntity(
                localDate = today,
                sleepAdequate = false,
                caloriesAdequate = true,
                extraEffort = false,
                stress = false,
                illness = false,
                note = "lo gutxi",
                createdAt = now,
                updatedAt = now,
            ),
        )
        db.progressDao().insertPr(
            PrRecordEntity(
                id = "pr1",
                exerciseId = "ex1",
                type = PrType.MAX_WEIGHT,
                value = 70.0,
                weightKg = 70.0,
                reps = 9,
                rir = 2,
                estimated = false,
                achievedAt = now,
                localDate = today,
                workoutSessionId = "ws1",
                setLogId = "log1",
            ),
        )
        db.stepsDao().upsertDay(
            StepDayEntity(
                localDate = today,
                steps = 8500,
                source = StepSource.SENSOR,
                updatedAt = now,
            ),
        )
        db.progressDao().upsertAchievement(
            AchievementStateEntity(
                achievementId = "first_workout",
                unlockedAt = now,
                seenAt = null,
                progressJson = "{}",
            ),
        )
    }

    private suspend fun seedPreferences() {
        preferences.setThemeMode(ThemeMode.DARK)
        preferences.setLanguage(AppLanguage.BASQUE)
        preferences.setSoundEnabled(false)
        preferences.setHapticsEnabled(false)
        preferences.setCheckinReminderEnabled(false)
        preferences.setDefaultTargetRir(3)
        preferences.setWorkoutNotificationsEnabled(false)
        preferences.setSessionReminderEnabled(false)
        preferences.setSessionReminderHour(17)
        preferences.setCheckinReminderHour(21)
        preferences.setStepGoals(8_000, 56_000)
        preferences.setAutoPublicStats(false)
        preferences.setOnboardingDone(true)
        preferences.updateCycleSettings(
            CycleSettings(
                enabled = true,
                lastPeriodStart = LocalDate.of(2026, 12, 10),
                cycleLengthDays = 30,
                periodLengthDays = 6,
                pregnancy = false,
                pregnancyStart = null,
            ),
        )
    }

    @Test
    fun exportsAllUserDataAndRestoresItWithReplace() = runBlocking {
        seedCatalog(database)
        seedAllUserData(database)
        seedPreferences()

        val exported = manager.exportJson()
        assertFalse(exported.contains("secret-supabase-user"))
        val exportedRoot = Json.parseToJsonElement(exported).jsonObject
        assertEquals(1, exportedRoot["schemaVersion"]!!.jsonPrimitive.content.toInt())
        assertEquals("PumpGrid", exportedRoot["app"]!!.jsonPrimitive.content)
        val exportedTables = exportedRoot["tables"]!!.jsonObject
        assertEquals(DataBackupManager.TABLE_ORDER.size, exportedTables.size)
        assertFalse(exportedTables.containsKey("exercises"))
        assertTrue(exportedTables["plans"]!!.toString().contains("Push Pull Legs"))

        val preview = manager.preview(exported)
        assertEquals(DataBackupManager.SCHEMA_VERSION, preview.schemaVersion)
        assertEquals(1, preview.tableCounts.getValue("plans"))
        assertEquals(1, preview.tableCounts.getValue("set_logs"))
        assertTrue(preview.nonEmptyTables >= 20)
        assertTrue(preview.settingsIncluded)

        resetPreferences()
        seedCatalog(secondDatabase)
        val secondManager = DataBackupManager(secondDatabase, preferences, clock)
        val result = secondManager.importJson(exported, BackupImportMode.REPLACE)
        assertEquals(DataBackupManager.TABLE_ORDER.size, result.tableCounts.size)
        assertTrue(result.totalRows > 20)

        // Todo el contenido de tablas de usuario coincide; el catálogo sigue intacto.
        val restoredRoot = Json.parseToJsonElement(secondManager.exportJson()).jsonObject
        assertEquals(exportedTables, restoredRoot["tables"]!!.jsonObject)
        assertEquals(1, secondDatabase.exerciseDao().count())
        assertNull(secondDatabase.profileDao().getProfile()!!.supabaseUserId)
        assertEquals("Ane", secondDatabase.profileDao().getProfile()!!.displayName)
        assertEquals(1, secondDatabase.workoutDao().getVolumeSetRows().size)

        assertEquals(ThemeMode.DARK, preferences.themeMode.first())
        assertEquals(AppLanguage.BASQUE, preferences.language.first())
        assertFalse(preferences.soundEnabled.first())
        assertFalse(preferences.hapticsEnabled.first())
        assertFalse(preferences.checkinReminderEnabled.first())
        assertFalse(preferences.workoutNotificationsEnabled.first())
        assertFalse(preferences.sessionReminderEnabled.first())
        assertEquals(17, preferences.sessionReminderHour.first())
        assertEquals(21, preferences.checkinReminderHour.first())
        assertEquals(3, preferences.defaultTargetRir.first())
        assertEquals(8_000, preferences.stepDailyGoal.first())
        assertEquals(56_000, preferences.stepWeeklyGoal.first())
        assertFalse(preferences.autoPublicStats.first())
        assertTrue(preferences.onboardingDone.first())
        val cycle = preferences.cycleSettings.first()
        assertTrue(cycle.enabled)
        assertEquals(LocalDate.of(2026, 12, 10), cycle.lastPeriodStart)
        assertEquals(30, cycle.cycleLengthDays)
        assertEquals(6, cycle.periodLengthDays)
    }

    @Test
    fun mergeAddsRowsWithoutDeletingExistingData() = runBlocking {
        seedCatalog(database)
        seedAllUserData(database)
        seedPreferences()
        val exported = manager.exportJson()

        val otherDay = today.minusDays(1)
        seedCatalog(secondDatabase)
        secondDatabase.stepsDao().upsertDay(
            StepDayEntity(
                localDate = otherDay,
                steps = 1234,
                source = StepSource.SENSOR,
                updatedAt = now,
            ),
        )
        val secondManager = DataBackupManager(secondDatabase, preferences, clock)
        secondManager.importJson(exported, BackupImportMode.MERGE)

        val days = secondDatabase.stepsDao().getDaysBetween(today.minusDays(2), today)
        assertEquals(2, days.size)
        assertEquals(1234, days.first { it.localDate == otherDay }.steps)
        assertEquals(8500, days.first { it.localDate == today }.steps)
    }

    @Test
    fun rejectsInvalidOrUnsupportedBackupWithoutTouchingData() = runBlocking {
        seedCatalog(secondDatabase)
        seedCatalog(database)
        seedAllUserData(database)
        val exported = manager.exportJson()
        val invalid = exported.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")

        val error = runCatching {
            DataBackupManager(secondDatabase, preferences, clock).importJson(invalid)
        }.exceptionOrNull()
        assertTrue(error is BackupFormatException)
        assertEquals(0, secondDatabase.profileDao().getProfile()?.let { 1 } ?: 0)
        assertTrue(
            runCatching { manager.preview("no-es-json") }.exceptionOrNull() is BackupFormatException,
        )
        assertTrue(
            runCatching { manager.preview(exported.replace("\"ex1\"", "\"missing-exercise\"")) }
                .exceptionOrNull() is BackupFormatException,
        )
    }
}
