package eus.christian.myapplication

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.data.repository.PlanRepositoryImpl
import eus.christian.myapplication.data.repository.WorkoutRepositoryImpl
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.SkipReason
import eus.christian.myapplication.domain.model.StepType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeClock(var instant: Instant, private val zone: ZoneId = ZoneId.of("UTC")) : AppClock {
    override fun now(): Instant = instant
    override fun today(zoneId: ZoneId): LocalDate = instant.atZone(zone).toLocalDate()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutFlowTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var clock: FakeClock
    private lateinit var plans: PlanRepositoryImpl
    private lateinit var workouts: WorkoutRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        clock = FakeClock(Instant.parse("2026-12-18T10:00:00Z"))
        plans = PlanRepositoryImpl(database, database.planDao(), database.workoutDao(), clock)
        workouts = WorkoutRepositoryImpl(database, database.planDao(), database.workoutDao(), database.exerciseDao(), clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seedExercise() {
        database.exerciseDao().upsertAll(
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

    @Test
    fun fixedPlanRunSessionAndCompleteOccurrence() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        val planExerciseId = plans.addExerciseToSession(sessionId, "ex1")
        val planSets = plans.getPlanSets(planExerciseId)
        plans.updateSet(planSets.first().copy(isPerSide = true))
        // Viernes = día 5
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)

        val today = clock.today()
        val occurrences = workouts.ensureSchedule(today)
        assertEquals(1, occurrences.size)
        assertEquals(OccurrenceStatus.PLANNED, occurrences.single().status)

        val sessionRunId = workouts.startOrResumeSession(occurrences.single().id, today)
        assertNotNull(sessionRunId)
        val detail = workouts.getSessionDetail(sessionRunId!!)
        assertNotNull(detail)
        assertEquals(1, detail!!.exercises.size)
        assertEquals(true, detail.exercises.single().sets.first().set.isPerSide)
        val firstSet = detail.exercises.single().sets.first().set
        workouts.logSet(firstSet.id, 60.0, 8, 2, completed = true, now = clock.now())

        val afterLog = workouts.getSessionDetail(sessionRunId)!!
        assertEquals(60.0, afterLog.exercises.single().sets.first().log?.weightKg)
        assertEquals(true, afterLog.exercises.single().sets.first().log?.completed)
        val prs = database.progressDao().getPrsForExercise("ex1")
        assertTrue(prs.any { it.type == PrType.MAX_WEIGHT && it.value == 60.0 })
        assertTrue(prs.any { it.type == PrType.MAX_E1RM && it.value > 60.0 })
        assertTrue(prs.any { it.type == PrType.MAX_REPS && it.value == 8.0 })

        workouts.finishSession(sessionRunId, today, clock.now())
        assertNull(workouts.getActiveSession())
        val updatedOccurrence = database.workoutDao().getOccurrence(occurrences.single().id)
        assertEquals(OccurrenceStatus.COMPLETED, updatedOccurrence?.status)
        val sessions = database.workoutDao().observeSessions()
        // Verificar estado completado en la sesión
        val sessionEntity = database.workoutDao().getSessionById(sessionRunId)
        assertEquals(SessionStatus.COMPLETED, sessionEntity?.status)

        val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val completedSets = database.workoutDao().getCompletedWorkingSetRows(weekStart, weekStart.plusDays(6))
        assertEquals(1, completedSets.size)
        assertEquals("ex1", completedSets.single().exerciseId)
        assertEquals(true, completedSets.single().isPerSide)
    }

    @Test
    fun skipJustifiedAndCyclicRotationAdvancesToRest() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Ciclo", null, ScheduleType.CYCLIC_ROTATION)
        val sessionId = plans.addSession(planId, "Empuje", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        plans.addCycleStep(planId, StepType.WORKOUT, sessionId, null)
        plans.addCycleStep(planId, StepType.REST, null, "Descanso")
        plans.setActivePlan(planId)

        val day0 = clock.today()
        val todayOccurrences = workouts.ensureSchedule(day0)
        assertEquals(1, todayOccurrences.size)
        assertEquals(StepType.WORKOUT, todayOccurrences.single().stepType)

        workouts.skipOccurrence(
            occurrenceId = todayOccurrences.single().id,
            justified = true,
            reason = SkipReason.LACK_OF_TIME,
            note = "Trabajo",
            today = day0,
            now = clock.now(),
        )
        val skipped = database.workoutDao().getOccurrence(todayOccurrences.single().id)
        assertEquals(OccurrenceStatus.SKIPPED_JUSTIFIED, skipped?.status)
        val state = plans.getCycleState(planId)
        assertEquals(1, state?.nextStepIndex)
        assertEquals(day0.plusDays(1), state?.nextDate)

        // Avanza al día siguiente: debe tocar descanso
        clock.instant = Instant.parse("2026-12-19T10:00:00Z")
        val day1Occurrences = workouts.ensureSchedule(day0.plusDays(1))
        assertEquals(1, day1Occurrences.size)
        assertEquals(StepType.REST, day1Occurrences.single().stepType)
        assertEquals(OccurrenceStatus.REST, day1Occurrences.single().status)
    }

    @Test
    fun rescheduleFixedPlanCreatesNewOccurrenceAndMarksOriginal() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()

        val newId = workouts.rescheduleOccurrence(occurrence.id, today.plusDays(1), clock.now())
        assertNotNull(newId)
        val original = database.workoutDao().getOccurrence(occurrence.id)
        assertEquals(OccurrenceStatus.RESCHEDULED, original?.status)
        assertEquals(newId, original?.rescheduledToId)
        val created = database.workoutDao().getOccurrence(newId!!)
        assertEquals(today.plusDays(1), created?.plannedDate)
        assertEquals(OccurrenceStatus.PLANNED, created?.status)
        assertTrue(true)
    }
}
