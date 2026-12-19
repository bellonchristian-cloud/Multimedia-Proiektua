package eus.christian.myapplication

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.PlanDao
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.dao.ProgressDao
import eus.christian.myapplication.core.database.dao.StepsDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.data.gymmane.GymManeImporter
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.StepSource
import eus.christian.myapplication.domain.model.StepType
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GymManeImporterTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var exerciseDao: ExerciseDao
    private lateinit var planDao: PlanDao
    private lateinit var workoutDao: WorkoutDao
    private lateinit var profileDao: ProfileDao
    private lateinit var stepsDao: StepsDao
    private lateinit var progressDao: ProgressDao
    private lateinit var importer: GymManeImporter

    private val fixedClock = object : AppClock {
        override fun now(): Instant = Instant.parse("2026-12-19T12:00:00Z")
        override fun today(zoneId: java.time.ZoneId): LocalDate = LocalDate.of(2026, 12, 19)
    }

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = AppPreferences(context)
        exerciseDao = database.exerciseDao()
        planDao = database.planDao()
        workoutDao = database.workoutDao()
        profileDao = database.profileDao()
        stepsDao = database.stepsDao()
        progressDao = database.progressDao()
        val exercises = listOf(
            "0025" to "barbell bench press",
            "0314" to "dumbbell incline bench press",
            "0155" to "cable cross-over variation",
            "0405" to "dumbbell seated shoulder press",
            "0201" to "cable pushdown",
            "0194" to "cable overhead triceps extension (rope attachment)",
            "0178" to "cable lateral raise",
            "0027" to "barbell bent over row",
            "0032" to "barbell deadlift",
            "0198" to "cable pulldown",
            "0238" to "cable straight arm pulldown",
            "0868" to "cable curl",
            "0190" to "cable one arm curl",
            "0203" to "cable rear delt row (with rope)",
            "0233" to "cable standing rear delt row (with rope)",
            "0220" to "cable shrug",
            "0095" to "barbell shrug",
            "0043" to "barbell full squat",
            "0585" to "lever leg extension",
            "0586" to "lever lying leg curl",
            "1372" to "barbell standing calf raise",
            "0175" to "cable kneeling crunch",
            "0126" to "barbell wrist curl",
            "0082" to "barbell reverse wrist curl",
        ).map { (id, name) ->
            ExerciseEntity(
                id = id,
                nameOriginal = name,
                category = "chest",
                bodyPart = "chest",
                equipment = "barbell",
                target = "pectorals",
            )
        }
        exerciseDao.upsertAll(exercises)
        importer = GymManeImporter(
            context = context,
            database = database,
            exerciseDao = exerciseDao,
            planDao = planDao,
            workoutDao = workoutDao,
            profileDao = profileDao,
            stepsDao = stepsDao,
            progressDao = progressDao,
            preferences = preferences,
            clock = fixedClock,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun importsBackupPlansSessionsProfileAndDeduplicates() = runBlocking {
        val summary = importer.importBytes(backupJson().toByteArray())

        assertEquals("JSON", summary.format)
        assertEquals(1, summary.plansCreated)
        assertEquals(2, summary.planSessionsCreated)
        assertEquals(5, summary.planExercisesCreated)
        assertEquals(17, summary.planSetsCreated)
        assertEquals(2, summary.sessionsImported)
        assertEquals(0, summary.sessionsSkipped)
        assertEquals(5, summary.setsImported)
        assertEquals(1, summary.weightLogsImported)
        assertEquals(2, summary.stepDaysImported)
        assertTrue(summary.profileUpdated)
        assertTrue(summary.unmatchedExercises.isEmpty())

        val plan = planDao.getPlan("gymmane-rotation-ppl")
        assertNotNull(plan)
        assertEquals(ScheduleType.CYCLIC_ROTATION, plan!!.scheduleType)
        assertTrue(plan.isActive)
        val sessions = planDao.getSessions(plan.id).sortedBy { it.orderIndex }
        assertEquals(listOf("Push", "Pull"), sessions.map { it.name })
        val pushExercises = planDao.getExercises(sessions.first().id)
        assertEquals(listOf("0025", "0314", "0155"), pushExercises.map { it.exerciseId })
        assertEquals(4, planDao.getSets(pushExercises.first().id).size)
        val steps = planDao.getCycleSteps(plan.id)
        assertEquals(3, steps.size)
        assertEquals(StepType.REST, steps.last().stepType)
        assertEquals(1, planDao.getCycleState(plan.id)?.nextStepIndex)

        val sessionsInDb = workoutDao.observeSessions().first()
        assertEquals(2, sessionsInDb.size)
        assertTrue(sessionsInDb.all { it.status == SessionStatus.COMPLETED && it.planId == plan.id })
        assertEquals(1960.0, workoutDao.totalVolumeKg(), 0.001)
        val benchDetail = sessionsInDb.first { it.localDate == LocalDate.of(2026, 11, 18) }.let { session ->
            workoutDao.getSessionExercises(session.id).flatMap { exercise ->
                workoutDao.getSessionSets(exercise.id).mapNotNull { workoutDao.getSetLog(it.id) }
            }
        }
        assertTrue(benchDetail.any { it.reps == 10 && it.weightKg == 60.0 && it.completed })

        val prs = progressDao.getAllPrs()
        assertTrue(prs.any { it.exerciseId == "0025" && it.type == PrType.MAX_WEIGHT && it.value == 60.0 })
        assertTrue(prs.any { it.exerciseId == "0025" && it.type == PrType.MAX_E1RM })

        val profile = profileDao.getProfile()
        assertNotNull(profile)
        assertEquals("Test", profile?.displayName)
        assertEquals(Sex.MALE, profile?.sex)
        assertEquals(LocalDate.of(2000, 1, 1), profile?.birthDate)
        assertEquals(180.0, profile?.heightCm ?: 0.0, 0.001)
        assertEquals(80.0, profileDao.getWeightHistory().single().weightKg, 0.001)
        assertEquals(5000, stepsDao.getDay(LocalDate.of(2026, 12, 18))?.steps)
        assertEquals(StepSource.SENSOR, stepsDao.getDay(LocalDate.of(2026, 12, 18))?.source)
        assertEquals(8000, preferences.stepDailyGoal.first())

        val again = importer.importBytes(backupJson().toByteArray())
        assertEquals(0, again.plansCreated)
        assertEquals(0, again.sessionsImported)
        assertEquals(2, again.sessionsSkipped)
        assertEquals(1, planDao.count())
        assertEquals(2, workoutDao.observeSessions().first().size)
        assertTrue(workoutDao.getOccurrencesForPlan(plan.id).isEmpty())
    }

    @Test
    fun importsCsvSessionsAndWarmups() = runBlocking {
        val summary = importer.importBytes(csvSample().toByteArray())

        assertEquals("CSV", summary.format)
        assertEquals(0, summary.plansCreated)
        assertEquals(2, summary.sessionsImported)
        assertEquals(5, summary.setsImported)
        assertTrue(summary.unmatchedExercises.isEmpty())

        val sessions = workoutDao.observeSessions().first().sortedBy { it.localDate }
        assertEquals(listOf(LocalDate.of(2026, 11, 18), LocalDate.of(2026, 11, 20)), sessions.map { it.localDate })
        val firstExercises = workoutDao.getSessionExercises(sessions.first().id)
        assertEquals("0405", firstExercises.single().exerciseId)
        val firstSets = workoutDao.getSessionSets(firstExercises.single().id)
        assertEquals(2, firstSets.size)
        assertTrue(firstSets[1].isWarmup)
        val secondExercises = workoutDao.getSessionExercises(sessions.last().id)
        assertEquals(setOf("0203", "0194"), secondExercises.map { it.exerciseId }.toSet())
        assertTrue(progressDao.getAllPrs().any { it.exerciseId == "0405" })

        val again = importer.importBytes(csvSample().toByteArray())
        assertEquals(0, again.sessionsImported)
        assertEquals(2, again.sessionsSkipped)
        assertEquals(2, workoutDao.observeSessions().first().size)
    }

    @Test
    fun rejectsUnsupportedFiles() = runBlocking {
        val result = runCatching { importer.importBytes("hola mundo".toByteArray()) }
        assertTrue(result.isFailure)
    }

    private fun backupJson(): String = """
        {
          "profile": {"name": "Test", "sex": "male", "born": 2000, "h": 180.0, "w": 80.0},
          "units": "kg",
          "routines": [
            {"id": "r1", "n": "Push", "g": "PPL", "ex": ["EIeI8Vf", "ns0SIbU", "0CXGHya"], "s": {"EIeI8Vf": 4, "ns0SIbU": 3}},
            {"id": "r2", "n": "Pull", "g": "PPL", "ex": ["eZyBC3j", "leg-extension"], "s": {"eZyBC3j": 3, "leg-extension": 4}}
          ],
          "weeklyPlan": {"1": "r1", "3": "r2"},
          "rotation": true,
          "rotationIds": ["r1", "r2", "rest-1"],
          "rotationNext": "r2",
          "sessions": [
            {
              "d": "2026-11-18T20:00:00", "dur": 3600, "r": "r1",
              "ex": [
                {"id": "EIeI8Vf", "n": "Barbell Bench Press", "p": "chest", "s": [{"r": 7, "w": 30.0, "k": 1}, {"r": 10, "w": 60.0}]},
                {"id": "0CXGHya", "n": "Cable Crossover", "p": "chest", "s": [{"r": 12, "w": 20.0}]}
              ]
            },
            {
              "d": "2026-11-20T18:00:00", "dur": 3000, "r": "r2",
              "ex": [
                {"id": "eZyBC3j", "n": "Barbell Bent Over Row", "p": "back", "s": [{"r": 8, "w": 80.0}]},
                {"id": "leg-extension", "n": "Leg Extension", "p": "quads", "s": [{"r": 12, "w": 40.0}]}
              ]
            }
          ],
          "bodyweight": [{"d": "2026-11-20T20:00:00", "kg": 80.0}],
          "steps": {"on": true, "goal": 8000, "days": {"2026-12-18": 5000, "2026-12-19": 6000}}
        }
    """.trimIndent()

    private fun csvSample(): String = """
        date,exercise,muscle,set,reps,weight_kg,volume_kg,est_1rm_kg,distance_km,duration_s,set_type,rpe,rir,note
        2026-11-18,Seated Dumbbell Shoulder Press,shoulders,1,10,18,180,24,,,normal,,,
        2026-11-18,Seated Dumbbell Shoulder Press,shoulders,2,8,16,128,20.27,,,warmup,,,
        2026-11-20,Face Pull,back,1,10,20,200,26.67,,,normal,,,
        2026-11-20,Face Pull,back,2,10,20,200,26.67,,,normal,,,
        2026-11-20,Cable Overhead Triceps Extension (Rope Attachment),triceps,1,10,8,80,10.67,,,normal,,,
    """.trimIndent()
}
