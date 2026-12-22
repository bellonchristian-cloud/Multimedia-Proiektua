package eus.christian.myapplication

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.database.entity.SessionExerciseEntity
import eus.christian.myapplication.core.database.entity.SessionSetEntity
import eus.christian.myapplication.core.database.entity.SetLogEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.data.repository.RecoveryRepositoryImpl
import eus.christian.myapplication.domain.model.CalibrationEventType
import eus.christian.myapplication.domain.model.CheckinReason
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecoveryFlowTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: RecoveryRepositoryImpl
    private val today = LocalDate.of(2026, 12, 18)
    private val now = Instant.parse("2026-12-18T12:00:00Z")

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RecoveryRepositoryImpl(
            database,
            database.recoveryDao(),
            database.workoutDao(),
            database.exerciseDao(),
            Taxonomy(context),
            database.profileDao(),
            AppPreferences(context),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun overviewReturnsAllMusclesAndEligibleList() = runBlocking {
        val overview = repository.getOverview(now, today)
        assertEquals(69, overview.muscles.size)
        assertTrue(overview.muscles.values.all { it.recoveryPercent == 100.0 })
        assertFalse("feet" in overview.muscles)
        assertFalse("knees" in overview.muscles)
        assertFalse("ankles" in overview.muscles)
        assertTrue(
            listOf(
                "semitendinosus", "semimembranosus", "biceps-femoris-long-head",
                "biceps-femoris-short-head", "biceps-long-head", "biceps-short-head",
                "brachialis", "coracobrachialis", "triceps-long-head", "triceps-lateral-head",
                "triceps-medial-head", "forearm-anterior", "forearm-posterior", "forearm-lateral",
                "gluteus-maximus", "gluteus-medius", "gluteus-minimus",
                "latissimus-dorsi", "teres-major", "teres-minor", "infraspinatus",
                "rhomboid-major", "rhomboid-minor",
                "erector-spinae", "quadratus-lumborum", "multifidus", "psoas-major",
                "gastrocnemius", "soleus", "middle-trapezius", "pectoralis-minor",
                "transverse-abdominis", "gracilis", "sartorius", "tensor-fasciae-latae",
                "levator-scapulae",
            ).all { it in overview.muscles },
        )
    }

    @Test
    fun recoverySectionsCoverTaxonomyAndLocalizedLabels() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val taxonomy = Taxonomy(context)
        val ids = taxonomy.allMuscleIds
        assertEquals(69, ids.size)
        assertEquals(ids.size, ids.toSet().size)
        assertFalse("feet" in ids)
        assertFalse("knees" in ids)
        assertFalse("ankles" in ids)
        val sectionIds = eus.christian.myapplication.feature.recovery.muscleListSections.flatMap { it.allMuscleIds }
        assertEquals(ids.toSet(), sectionIds.toSet())
        assertEquals(sectionIds.size, sectionIds.toSet().size)
        listOf("es", "eu", "en").forEach { lang ->
            assertTrue(
                ids.all { id -> taxonomy.muscleLabel(id, lang).isNotBlank() && taxonomy.muscleLabel(id, lang) != id },
            )
        }
    }

    @Test
    fun noReasonCheckinUpdatesCalibrationAndStoresEvent() = runBlocking {
        repository.submitCheckin(
            muscleId = "chest",
            predictedRecovery = 80.0,
            perceivedRecovery = 50.0,
            isAccurate = false,
            reason = CheckinReason.NO_REASON,
            note = "me siento cansado",
            today = today,
            now = now,
        )
        val checkin = database.recoveryDao().getCheckin(today, "chest")
        assertNotNull(checkin)
        assertFalse(checkin!!.isAccurate)
        assertEquals(CheckinReason.NO_REASON, checkin.reasonCode)

        val calibration = database.recoveryDao().getCalibration("chest")
        assertNotNull(calibration)
        assertEquals(72.0 * 1.075, calibration!!.halfLifeHours, 0.001)
        assertEquals(1.03, calibration.stimulusScale, 0.001)

        val events = database.recoveryDao().getCalibrationEvents("chest")
        assertEquals(CalibrationEventType.CHECKIN_NO_REASON, events.first().eventType)
    }

    @Test
    fun reversingCheckinDampensAdjustmentToMidpoint() = runBlocking {
        repository.submitCheckin(
            muscleId = "chest",
            predictedRecovery = 80.0,
            perceivedRecovery = 50.0,
            isAccurate = false,
            reason = CheckinReason.NO_REASON,
            note = null,
            today = today,
            now = now,
        )
        val first = database.recoveryDao().getCalibration("chest")!!
        assertEquals(72.0 * 1.075, first.halfLifeHours, 0.001)
        assertEquals(1.03, first.stimulusScale, 0.001)

        val nextDay = today.plusDays(1)
        repository.submitCheckin(
            muscleId = "chest",
            predictedRecovery = 50.0,
            perceivedRecovery = 80.0,
            isAccurate = false,
            reason = CheckinReason.NO_REASON,
            note = null,
            today = nextDay,
            now = now.plusSeconds(86_400),
        )
        val second = database.recoveryDao().getCalibration("chest")!!
        val fullReverse = first.halfLifeHours * 0.925
        val midpoint = (first.halfLifeHours + fullReverse) / 2.0
        assertEquals(midpoint, second.halfLifeHours, 0.001)
        assertEquals(first.halfLifeHours * 0.9625, second.halfLifeHours, 0.001)
        assertEquals(first.stimulusScale * 0.985, second.stimulusScale, 0.001)
        assertEquals(2, database.recoveryDao().getCalibrationEvents("chest").size)
    }

    @Test
    fun contextualReasonStoresContextAndAccurateStoresEvent() = runBlocking {
        repository.submitCheckin(
            muscleId = "biceps",
            predictedRecovery = 70.0,
            perceivedRecovery = 45.0,
            isAccurate = false,
            reason = CheckinReason.SLEEP,
            note = null,
            today = today,
            now = now,
        )
        val context = database.recoveryDao().getContext(today)
        assertNotNull(context)
        assertEquals(false, context!!.sleepAdequate)
        // Con motivo explicado no se recalibra el algoritmo; solo se guarda el porcentaje del momento.
        assertNull(database.recoveryDao().getCalibration("biceps"))
        assertTrue(database.recoveryDao().getCalibrationEvents("biceps").isEmpty())

        repository.submitCheckin(
            muscleId = "abs",
            predictedRecovery = 80.0,
            perceivedRecovery = 80.0,
            isAccurate = true,
            reason = null,
            note = null,
            today = today,
            now = now,
        )
        val event = database.recoveryDao().getCalibrationEvents("abs").first()
        assertEquals(CalibrationEventType.CHECKIN_ACCURATE, event.eventType)
        val overview = repository.getOverview(now, today)
        assertTrue(overview.checkedToday.containsAll(listOf("biceps", "abs")))
        assertFalse(database.recoveryDao().getRecentCheckins(10).isEmpty())
    }

    @Test
    fun editingAndDeletingCheckinUpdatesRowAndCalibration() = runBlocking {
        repository.submitCheckin(
            muscleId = "chest",
            predictedRecovery = 80.0,
            perceivedRecovery = 50.0,
            isAccurate = false,
            reason = CheckinReason.NO_REASON,
            note = "cansado",
            today = today,
            now = now,
        )
        val checkin = database.recoveryDao().getCheckin(today, "chest")!!
        assertNotNull(database.recoveryDao().getCalibration("chest"))

        repository.updateCheckin(
            checkinId = checkin.id,
            isAccurate = true,
            perceivedRecovery = 80.0,
            reason = CheckinReason.STRESS,
            note = "editado",
            now = now.plusSeconds(60),
        )
        val accurate = database.recoveryDao().getCheckinById(checkin.id)!!
        assertTrue(accurate.isAccurate)
        assertEquals(80.0, accurate.perceivedRecovery!!, 0.001)
        assertEquals(null, accurate.reasonCode)
        assertEquals(null, accurate.note)
        assertEquals(null, database.recoveryDao().getCalibration("chest"))

        repository.updateCheckin(
            checkinId = checkin.id,
            isAccurate = false,
            perceivedRecovery = 60.0,
            reason = CheckinReason.SLEEP,
            note = "dormido",
            now = now.plusSeconds(120),
        )
        val adjusted = database.recoveryDao().getCheckinById(checkin.id)!!
        assertFalse(adjusted.isAccurate)
        assertEquals(60.0, adjusted.perceivedRecovery!!, 0.001)
        assertEquals(CheckinReason.SLEEP, adjusted.reasonCode)
        assertEquals("dormido", adjusted.note)
        assertNull(database.recoveryDao().getCalibration("chest"))

        repository.updateCheckin(
            checkinId = checkin.id,
            isAccurate = false,
            perceivedRecovery = 60.0,
            reason = CheckinReason.NO_REASON,
            note = "sin motivo",
            now = now.plusSeconds(150),
        )
        val calibrated = database.recoveryDao().getCheckinById(checkin.id)!!
        assertEquals(CheckinReason.NO_REASON, calibrated.reasonCode)
        val calibration = database.recoveryDao().getCalibration("chest")
        assertNotNull(calibration)
        assertEquals(72.0 * 1.05, calibration!!.halfLifeHours, 0.001)

        repository.deleteCheckin(checkin.id, now.plusSeconds(180))
        assertEquals(null, database.recoveryDao().getCheckinById(checkin.id))
        assertEquals(null, database.recoveryDao().getCalibration("chest"))
        val overview = repository.getOverview(now, today)
        assertFalse("chest" in overview.checkedToday)
        assertTrue(overview.recentCheckins.isEmpty())
    }

    @Test
    fun recoveryUsesMusclePartDominanceFromLoggedSets() = runBlocking {
        val exerciseDao = database.exerciseDao()
        exerciseDao.upsertAll(
            listOf(
                ExerciseEntity(
                    id = "0025",
                    nameOriginal = "barbell bench press",
                    category = "chest",
                    bodyPart = "chest",
                    equipment = "barbell",
                    target = "pectorals",
                ),
            ),
        )
        exerciseDao.upsertMuscles(
            listOf(
                ExerciseMuscleEntity("0025", "chest", ExerciseRole.PRIMARY, 1.0),
                ExerciseMuscleEntity("0025", "triceps", ExerciseRole.SECONDARY, 0.5),
                ExerciseMuscleEntity("0025", "deltoids", ExerciseRole.STABILIZER, 0.25),
            ),
        )
        val sessionId = "session-bench"
        database.workoutDao().upsertSession(
            WorkoutSessionEntity(
                id = sessionId,
                sessionName = "Bench",
                startedAt = now.minusSeconds(3600),
                finishedAt = now.minusSeconds(1800),
                status = SessionStatus.COMPLETED,
                localDate = today,
                createdAt = now.minusSeconds(3600),
                updatedAt = now.minusSeconds(1800),
            ),
        )
        database.workoutDao().upsertSessionExercises(
            listOf(
                SessionExerciseEntity(
                    id = "se-bench",
                    workoutSessionId = sessionId,
                    exerciseId = "0025",
                    nameSnapshot = "Press de banca con barra",
                    orderIndex = 0,
                ),
            ),
        )
        database.workoutDao().upsertSessionSets(
            listOf(
                SessionSetEntity(
                    id = "set-bench",
                    sessionExerciseId = "se-bench",
                    setIndex = 0,
                    repMin = 8,
                    repMax = 8,
                    targetWeightKg = 75.0,
                ),
            ),
        )
        database.workoutDao().upsertSetLogs(
            listOf(
                SetLogEntity(
                    id = "log-bench",
                    sessionSetId = "set-bench",
                    weightKg = 75.0,
                    reps = 8,
                    completed = true,
                    completedAt = now.minusSeconds(1800),
                ),
            ),
        )
        val overview = repository.getOverview(now, today)
        val chest = overview.muscles.getValue("chest")
        val upper = overview.muscles.getValue("upper-chest")
        val lower = overview.muscles.getValue("lower-chest")
        val triceps = overview.muscles.getValue("triceps")
        assertTrue(chest.recoveryPercent < 100.0)
        assertTrue(upper.recoveryPercent > lower.recoveryPercent)
        assertTrue(lower.recoveryPercent > chest.recoveryPercent)
        assertTrue(triceps.recoveryPercent > lower.recoveryPercent)

        val recentFailureSets = database.workoutDao().countCompletedFailureSetsBetween(today.minusDays(6), today)
        assertEquals(0, recentFailureSets)
        assertEquals(0, overview.recentFailureSets)

        val volumeRows = database.workoutDao().getVolumeSetRows()
        assertEquals(1, volumeRows.size)
        assertEquals("0025", volumeRows.single().exerciseId)
    }

    @Test
    fun stretchSetsDoNotProduceFatigueOrMuscleVolume() = runBlocking {
        val exerciseDao = database.exerciseDao()
        exerciseDao.upsertAll(
            listOf(
                ExerciseEntity(
                    id = "stretch-1",
                    nameOriginal = "hamstring stretch",
                    category = "upper legs",
                    bodyPart = "upper legs",
                    equipment = "body weight",
                    target = "hamstrings",
                    isStretch = true,
                ),
            ),
        )
        exerciseDao.upsertMuscles(
            listOf(
                ExerciseMuscleEntity("stretch-1", "hamstring", ExerciseRole.PRIMARY, 1.0),
                ExerciseMuscleEntity("stretch-1", "gluteal", ExerciseRole.SECONDARY, 0.5),
            ),
        )
        val sessionId = "session-stretch"
        database.workoutDao().upsertSession(
            WorkoutSessionEntity(
                id = sessionId,
                sessionName = "Estiramiento",
                startedAt = now.minusSeconds(1800),
                finishedAt = now.minusSeconds(600),
                status = SessionStatus.COMPLETED,
                localDate = today,
                createdAt = now.minusSeconds(1800),
                updatedAt = now.minusSeconds(600),
            ),
        )
        database.workoutDao().upsertSessionExercises(
            listOf(
                SessionExerciseEntity(
                    id = "se-stretch",
                    workoutSessionId = sessionId,
                    exerciseId = "stretch-1",
                    nameSnapshot = "Estiramiento",
                    orderIndex = 0,
                ),
            ),
        )
        database.workoutDao().upsertSessionSets(
            listOf(
                SessionSetEntity(
                    id = "set-stretch",
                    sessionExerciseId = "se-stretch",
                    setIndex = 0,
                    repMin = 10,
                    repMax = 10,
                ),
            ),
        )
        database.workoutDao().upsertSetLogs(
            listOf(
                SetLogEntity(
                    id = "log-stretch",
                    sessionSetId = "set-stretch",
                    weightKg = 40.0,
                    reps = 10,
                    completed = true,
                    completedAt = now.minusSeconds(600),
                ),
            ),
        )

        val overview = repository.getOverview(now, today)
        assertTrue(overview.muscles.values.all { it.recoveryPercent == 100.0 })
        assertTrue(database.recoveryDao().getRecoverySetRows(now.minusSeconds(7L * 24 * 3600).toEpochMilli()).isEmpty())
        assertTrue(database.workoutDao().getVolumeSetRows().isEmpty())
        val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
        assertTrue(database.workoutDao().getCompletedWorkingSetRows(weekStart, weekStart.plusDays(6)).isEmpty())
        assertTrue(database.workoutDao().getStrengthEvolutionRows("stretch-1").isEmpty())
    }
}
