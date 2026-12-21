package eus.christian.myapplication

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.entity.BodyWeightLogEntity
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.data.repository.PlanRepositoryImpl
import eus.christian.myapplication.data.repository.WorkoutRepositoryImpl
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.SkipReason
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.model.SetType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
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
    private lateinit var preferences: AppPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        clock = FakeClock(Instant.parse("2026-12-18T10:00:00Z"))
        preferences = AppPreferences(context)
        plans = PlanRepositoryImpl(database, database.planDao(), database.workoutDao(), clock, preferences)
        workouts = WorkoutRepositoryImpl(
            database,
            database.planDao(),
            database.workoutDao(),
            database.exerciseDao(),
            clock,
            preferences,
            context,
        )
        runBlocking {
            preferences.setDefaultTargetRir(2)
            preferences.exerciseRirOverrides.first().keys.forEach { preferences.removeExerciseRirOverride(it) }
        }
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
        assertTrue(prs.none { it.type == PrType.MAX_REPS })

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
    fun skipSessionInCyclicRotationMovesToNextSessionSameDay() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Ciclo", null, ScheduleType.CYCLIC_ROTATION)
        val session1 = plans.addSession(planId, "Sesión 1", SessionType.STRENGTH)
        val session2 = plans.addSession(planId, "Sesión 2", SessionType.STRENGTH)
        val session3 = plans.addSession(planId, "Sesión 3", SessionType.STRENGTH)
        plans.addCycleStep(planId, StepType.WORKOUT, session1, null)
        plans.addCycleStep(planId, StepType.WORKOUT, session2, null)
        plans.addCycleStep(planId, StepType.WORKOUT, session3, null)
        plans.setActivePlan(planId)
        val today = clock.today()
        val first = workouts.ensureSchedule(today).single()

        workouts.skipToNextSession(first.id, today, clock.now())

        val nextPlanned = workouts.getTodayOccurrences(today)
            .single { it.status == OccurrenceStatus.PLANNED }
        assertEquals(session2, nextPlanned.planSessionId)
        assertEquals(today, nextPlanned.plannedDate)
        assertEquals(OccurrenceStatus.RESCHEDULED, database.workoutDao().getOccurrence(first.id)?.status)
        val stateAfterFirstSkip = plans.getCycleState(planId)
        assertEquals(1, stateAfterFirstSkip?.nextStepIndex)
        assertEquals(today, stateAfterFirstSkip?.nextDate)

        workouts.skipToNextSession(nextPlanned.id, today, clock.now())

        val thirdPlanned = workouts.getTodayOccurrences(today)
            .single { it.status == OccurrenceStatus.PLANNED }
        assertEquals(session3, thirdPlanned.planSessionId)
        assertEquals(OccurrenceStatus.RESCHEDULED, database.workoutDao().getOccurrence(nextPlanned.id)?.status)
        val stateAfterSecondSkip = plans.getCycleState(planId)
        assertEquals(2, stateAfterSecondSkip?.nextStepIndex)
        assertEquals(today, stateAfterSecondSkip?.nextDate)
    }

    @Test
    fun defaultRestSettingAppliesToNewPlanExercises() = runBlocking {
        preferences.setDefaultRestSec(90)
        seedExercise()
        val planId = plans.createPlan("Fuerza", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Sesión", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        assertEquals(90, plans.getPlanExercises(sessionId).single().restSec)
    }

    @Test
    fun exerciseRestOverrideAppliesToNewPlanExercises() = runBlocking {
        preferences.setDefaultRestSec(120)
        preferences.setExerciseRestOverride("ex1", 75)
        seedExercise()
        val planId = plans.createPlan("Fuerza", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Sesión", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        assertEquals(75, plans.getPlanExercises(sessionId).single().restSec)
        preferences.setExerciseRestOverride("ex1", 120)
        assertEquals(null, preferences.exerciseRestOverrides.first()["ex1"])
    }

    @Test
    fun planSessionSummariesAndLatestWeightUseBatchedQueries() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Resumen", null, ScheduleType.FIXED_WEEKDAYS)
        val firstSession = plans.addSession(planId, "Fuerza", SessionType.STRENGTH)
        plans.addExerciseToSession(firstSession, "ex1")
        val secondSession = plans.addSession(planId, "Vacía", SessionType.STRENGTH)

        val summaries = plans.getSessionSummaries(planId)
        assertEquals(listOf("Fuerza", "Vacía"), summaries.map { it.name })
        assertEquals(1, summaries.first { it.id == firstSession }.exerciseCount)
        assertEquals(3, summaries.first { it.id == firstSession }.setCount)
        assertEquals(0, summaries.first { it.id == secondSession }.exerciseCount)
        assertEquals(0, summaries.first { it.id == secondSession }.setCount)

        val now = clock.now()
        database.profileDao().insertBodyWeight(
            BodyWeightLogEntity("w1", now, clock.today(), 70.0),
        )
        database.profileDao().insertBodyWeight(
            BodyWeightLogEntity("w2", now.plusSeconds(60), clock.today(), 71.5),
        )
        assertEquals(71.5, database.profileDao().getLatestWeight()?.weightKg)
    }

    @Test
    fun addSessionTemplateToDayCreatesCompletedExtraSession() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Push Pull", null, ScheduleType.CYCLIC_ROTATION)
        val sessionId = plans.addSession(planId, "Push", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        val date = clock.today()
        val created = workouts.addSessionTemplateForDate(date, sessionId)
        assertNotNull(created)
        val detail = workouts.getSessionDetail(created!!)
        assertNotNull(detail)
        assertEquals("Push", detail!!.session.sessionName)
        assertEquals(null, detail.session.occurrenceId)
        assertEquals(SessionStatus.COMPLETED, detail.session.status)
        assertEquals(1, detail.exercises.size)
        assertEquals(3, detail.exercises.single().sets.size)
        assertTrue(detail.exercises.single().sets.all { it.log == null })
        assertTrue(workouts.getCompletedSessionsForDate(date).any { it.id == created })
    }

    @Test
    fun skipSessionInCyclicRotationLandsOnRestAndCanSkipRest() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Ciclo", null, ScheduleType.CYCLIC_ROTATION)
        val session1 = plans.addSession(planId, "Sesión 1", SessionType.STRENGTH)
        val session2 = plans.addSession(planId, "Sesión 2", SessionType.STRENGTH)
        plans.addCycleStep(planId, StepType.WORKOUT, session1, null)
        plans.addCycleStep(planId, StepType.REST, null, "Descanso")
        plans.addCycleStep(planId, StepType.WORKOUT, session2, null)
        plans.setActivePlan(planId)
        val today = clock.today()
        val first = workouts.ensureSchedule(today).single()

        workouts.skipToNextSession(first.id, today, clock.now())

        val rest = workouts.getTodayOccurrences(today).single { it.status == OccurrenceStatus.REST }
        assertEquals(StepType.REST, rest.stepType)
        assertEquals(OccurrenceStatus.RESCHEDULED, database.workoutDao().getOccurrence(first.id)?.status)
        assertEquals(1, plans.getCycleState(planId)?.nextStepIndex)

        workouts.skipToNextSession(rest.id, today, clock.now())

        val nextPlanned = workouts.getTodayOccurrences(today)
            .single { it.status == OccurrenceStatus.PLANNED }
        assertEquals(session2, nextPlanned.planSessionId)
        assertEquals(OccurrenceStatus.RESCHEDULED, database.workoutDao().getOccurrence(rest.id)?.status)
        assertEquals(2, plans.getCycleState(planId)?.nextStepIndex)
    }

    @Test
    fun cyclicRotationKeepsPendingSessionAcrossDaysWithoutSkippingIt() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Ciclo", null, ScheduleType.CYCLIC_ROTATION)
        val session1 = plans.addSession(planId, "Sesión 1", SessionType.STRENGTH)
        val session2 = plans.addSession(planId, "Sesión 2", SessionType.STRENGTH)
        plans.addCycleStep(planId, StepType.WORKOUT, session1, null)
        plans.addCycleStep(planId, StepType.WORKOUT, session2, null)
        plans.setActivePlan(planId)
        val day0 = clock.today()
        val first = workouts.ensureSchedule(day0).single()
        assertEquals(session1, first.planSessionId)
        assertEquals(OccurrenceStatus.PLANNED, first.status)

        clock.instant = Instant.parse("2026-12-19T10:00:00Z")
        val day1 = clock.today()

        val carried = workouts.ensureSchedule(day1).single()

        assertEquals(session1, carried.planSessionId)
        assertEquals(OccurrenceStatus.PLANNED, carried.status)
        assertEquals(day1, carried.plannedDate)
        assertEquals(0, plans.getCycleState(planId)?.nextStepIndex)
        assertEquals(day1, plans.getCycleState(planId)?.nextDate)
        assertTrue(database.workoutDao().getOccurrencesForPlanDate(planId, day0).isEmpty())
    }

    @Test
    fun unjustifySkippedCyclicOccurrenceRestoresPlannedAndCycleState() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Ciclo", null, ScheduleType.CYCLIC_ROTATION)
        val session1 = plans.addSession(planId, "Sesión 1", SessionType.STRENGTH)
        val session2 = plans.addSession(planId, "Sesión 2", SessionType.STRENGTH)
        plans.addCycleStep(planId, StepType.WORKOUT, session1, null)
        plans.addCycleStep(planId, StepType.WORKOUT, session2, null)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()

        workouts.skipOccurrence(
            occurrenceId = occurrence.id,
            justified = true,
            reason = SkipReason.LACK_OF_TIME,
            note = "Trabajo",
            today = today,
            now = clock.now(),
        )
        assertEquals(OccurrenceStatus.SKIPPED_JUSTIFIED, database.workoutDao().getOccurrence(occurrence.id)?.status)
        assertEquals(1, plans.getCycleState(planId)?.nextStepIndex)
        assertEquals(today.plusDays(1), plans.getCycleState(planId)?.nextDate)

        workouts.unjustifyOccurrence(occurrence.id, today, clock.now())

        val restored = database.workoutDao().getOccurrence(occurrence.id)
        assertEquals(OccurrenceStatus.PLANNED, restored?.status)
        assertEquals(null, restored?.skipReason)
        assertEquals(null, restored?.skipNote)
        val state = plans.getCycleState(planId)
        assertEquals(0, state?.nextStepIndex)
        assertEquals(today, state?.nextDate)
        assertNotNull(workouts.startOrResumeSession(occurrence.id, today))
    }

    @Test
    fun sessionOverhaulRenamesReorderSwapAndLightSession() = runBlocking {
        seedExercise()
        database.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "ex2",
                    nameOriginal = "barbell row",
                    category = "back",
                    bodyPart = "back",
                    equipment = "barbell",
                    target = "lats",
                ),
            ),
        )
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val sessionRunId = workouts.startOrResumeSession(occurrence.id, today)!!
        val detail = workouts.getSessionDetail(sessionRunId)!!
        val firstExercise = detail.exercises.single()
        val firstSet = firstExercise.sets.first().set

        workouts.logSet(firstSet.id, 60.0, 8, 2, completed = true, now = clock.now(), notes = "Agarre firme")
        workouts.updateSetType(firstSet.id, SetType.WARMUP, restSec = 90)
        var updated = workouts.getSessionDetail(sessionRunId)!!
        val warmupSet = updated.exercises.single().sets.first()
        assertEquals(SetType.WARMUP, warmupSet.set.setType)
        assertEquals(true, warmupSet.set.isWarmup)
        assertEquals(90, warmupSet.set.restSec)
        assertEquals("Agarre firme", warmupSet.log?.notes)

        workouts.updateSetType(firstSet.id, SetType.FAILURE, restSec = null)
        updated = workouts.getSessionDetail(sessionRunId)!!
        assertFalse(updated.exercises.single().sets.first().set.isWarmup)
        assertEquals(SetType.FAILURE, updated.exercises.single().sets.first().set.setType)

        val addedId = workouts.addExerciseToSession(sessionRunId, "ex2")!!
        updated = workouts.getSessionDetail(sessionRunId)!!
        assertEquals(2, updated.exercises.size)
        assertEquals("barbell row", updated.exercises.first { it.exercise.id == addedId }.displayName)
        assertEquals(3, updated.exercises.first { it.exercise.id == addedId }.sets.size)

        val exerciseIds = updated.exercises.map { it.exercise.id }
        workouts.updateExerciseOrder(sessionRunId, exerciseIds.reversed())
        assertEquals(exerciseIds.reversed(), workouts.getSessionDetail(sessionRunId)!!.exercises.map { it.exercise.id })

        val addedSessionExercise = updated.exercises.first { it.exercise.id == addedId }
        val addedSetId = addedSessionExercise.sets.first().set.id
        workouts.logSet(addedSetId, 50.0, 10, 1, completed = true, now = clock.now())
        assertNotNull(database.workoutDao().getSetLog(addedSetId))
        assertTrue(workouts.swapSessionExercise(addedSessionExercise.exercise.id, "ex1"))
        val swapped = workouts.getSessionDetail(sessionRunId)!!.exercises.first { it.exercise.id == addedSessionExercise.exercise.id }
        assertEquals("ex1", swapped.exercise.exerciseId)
        assertTrue(swapped.sets.all { it.log == null })
        assertTrue(database.progressDao().getPrsForExercise("ex2").isEmpty())

        workouts.setSessionLight(sessionRunId, true, clock.now())
        assertTrue(workouts.getSessionDetail(sessionRunId)!!.session.isLight)

        val comparisons = workouts.searchExercises("row", "es", 10)
        assertTrue(comparisons.any { it.id == "ex2" })
        val choice = workouts.getExerciseChoice("ex2", "es")
        assertEquals("barbell row", choice?.name)
        workouts.finishSession(sessionRunId, clock.today(), clock.now())
        val history = workouts.getLastExercisePerformance("ex1")
        assertTrue(history.isNotEmpty())
    }

    @Test
    fun volumeComparisonUsesPreviousCompletedSessionOfSamePlanSession() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        val planExerciseId = plans.addExerciseToSession(sessionId, "ex1")
        plans.updateSet(
            plans.getPlanSets(planExerciseId).first().copy(repMin = 8, repMax = 8, targetWeightKg = 60.0),
        )
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setScheduleDay(planId, 6, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)

        val friday = clock.today()
        val fridayOccurrence = workouts.ensureSchedule(friday).single()
        val fridayRun = workouts.startOrResumeSession(fridayOccurrence.id, friday)!!
        val fridaySet = workouts.getSessionDetail(fridayRun)!!.exercises.single().sets.first().set
        workouts.logSet(fridaySet.id, 60.0, 8, 2, completed = true, now = clock.now())
        workouts.finishSession(fridayRun, friday, clock.now())

        clock.instant = clock.instant.plusSeconds(24 * 3600)
        val saturday = clock.today()
        val saturdayOccurrence = workouts.ensureSchedule(saturday).single()
        val saturdayRun = workouts.startOrResumeSession(saturdayOccurrence.id, saturday)!!
        val saturdaySet = workouts.getSessionDetail(saturdayRun)!!.exercises.single().sets.first().set
        workouts.logSet(saturdaySet.id, 70.0, 8, 2, completed = true, now = clock.now())
        val comparison = workouts.getSessionVolumeComparison(saturdayRun)
        assertEquals(560.0, comparison.currentKg, 0.001)
        assertEquals(480.0, comparison.previousKg!!, 0.001)
        assertEquals(friday, comparison.previousDate)
    }


    @Test
    fun repeatSessionSameDayAndEditCompletedSetWithoutNewPr() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val firstRun = workouts.startOrResumeSession(occurrence.id, today)!!
        val firstDetail = workouts.getSessionDetail(firstRun)!!
        val firstSetId = firstDetail.exercises.single().sets.first().set.id
        workouts.logSet(firstSetId, 60.0, 8, 2, completed = true, now = clock.now())
        workouts.finishSession(firstRun, today, clock.now())
        val firstLogId = database.workoutDao().getSetLog(firstSetId)?.id
        val prBeforeEdit = database.progressDao().getPrsForExercise("ex1")
            .single { it.type == PrType.MAX_WEIGHT }
        assertEquals(firstLogId, prBeforeEdit.setLogId)

        val completed = workouts.getCompletedSessionsForDate(today)
        assertEquals(1, completed.size)
        val repeatId = workouts.startRepeatSession(completed.single().id, today)!!
        val repeated = workouts.getSessionDetail(repeatId)!!
        assertEquals(SessionStatus.IN_PROGRESS, repeated.session.status)
        assertEquals(today, repeated.session.localDate)
        assertEquals(sessionId, repeated.session.planSessionId)
        assertEquals(1, repeated.exercises.size)
        assertEquals(3, repeated.exercises.single().sets.size)
        assertTrue(repeated.exercises.single().sets.all { it.log == null })
        assertTrue(workouts.getTodayOccurrences(today).any { it.planSessionId == sessionId })

        // Editar una serie terminada no debe crear nuevos PRs.
        workouts.logSet(firstSetId, 65.0, 10, 1, completed = true, now = clock.now(), recordPr = false)
        val editedLog = database.workoutDao().getSetLog(firstSetId)
        assertEquals(65.0, editedLog?.weightKg)
        assertEquals(10, editedLog?.reps)
        val prsAfterEdit = database.progressDao().getPrsForExercise("ex1")
        val maxWeightPr = prsAfterEdit
            .filter { it.type == PrType.MAX_WEIGHT }
            .maxOfOrNull { it.value }
        assertEquals(60.0, maxWeightPr)
        val prAfterEdit = prsAfterEdit.single { it.type == PrType.MAX_WEIGHT }
        assertEquals(prBeforeEdit.id, prAfterEdit.id)
        assertEquals(firstLogId, prAfterEdit.setLogId)

        // La sesión repetida se puede completar como una segunda sesión del mismo día.
        val repeatedSet = repeated.exercises.single().sets.first().set
        workouts.logSet(repeatedSet.id, 55.0, 10, 2, completed = true, now = clock.now())
        workouts.finishSession(repeatId, today, clock.now())
        assertEquals(2, workouts.getCompletedSessionsForDate(today).size)
    }

    @Test
    fun deleteCompletedSessionRemovesSessionPrsAndReopensOccurrence() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val runId = workouts.startOrResumeSession(occurrence.id, today)!!
        val setId = workouts.getSessionDetail(runId)!!.exercises.single().sets.first().set.id
        workouts.logSet(setId, 60.0, 8, 2, completed = true, now = clock.now())
        workouts.finishSession(runId, today, clock.now())
        assertEquals(OccurrenceStatus.COMPLETED, database.workoutDao().getOccurrence(occurrence.id)?.status)
        assertTrue(database.progressDao().getPrsForExercise("ex1").isNotEmpty())

        workouts.deleteCompletedSession(runId, clock.now())

        assertNull(workouts.getSessionDetail(runId))
        assertTrue(workouts.getCompletedSessionsForDate(today).isEmpty())
        assertTrue(database.progressDao().getPrsForExercise("ex1").isEmpty())
        assertEquals(OccurrenceStatus.PLANNED, database.workoutDao().getOccurrence(occurrence.id)?.status)
    }

    @Test
    fun deletingTodaySessionRestoresCyclicRotationStep() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Ciclo", null, ScheduleType.CYCLIC_ROTATION)
        val sessionId = plans.addSession(planId, "Empuje", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        plans.addCycleStep(planId, StepType.WORKOUT, sessionId, null)
        plans.addCycleStep(planId, StepType.REST, null, "Descanso")
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val runId = workouts.startOrResumeSession(occurrence.id, today)!!
        workouts.finishSession(runId, today, clock.now())
        val advanced = plans.getCycleState(planId)
        assertEquals(1, advanced?.nextStepIndex)
        assertEquals(today.plusDays(1), advanced?.nextDate)

        workouts.deleteCompletedSession(runId, clock.now())

        val restored = plans.getCycleState(planId)
        assertEquals(0, restored?.nextStepIndex)
        assertEquals(today, restored?.nextDate)
        val reopened = database.workoutDao().getOccurrence(occurrence.id)
        assertEquals(OccurrenceStatus.PLANNED, reopened?.status)
    }

    @Test
    fun perSideRepsPersistLeftAndRightSeparatelyAndSumVolume() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        val planExerciseId = plans.addExerciseToSession(sessionId, "ex1")
        plans.updateSet(plans.getPlanSets(planExerciseId).first().copy(isPerSide = true))
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val runId = workouts.startOrResumeSession(occurrence.id, today)!!
        val setId = workouts.getSessionDetail(runId)!!.exercises.single().sets.first().set.id

        workouts.logSet(
            setId = setId,
            weightKg = 60.0,
            reps = 8,
            rir = 2,
            completed = true,
            now = clock.now(),
            repsRight = 10,
        )

        val log = database.workoutDao().getSetLog(setId)
        assertEquals(8, log?.reps)
        assertEquals(10, log?.repsRight)
        assertEquals(60.0 * 18.0, workouts.getSessionVolumeComparison(runId).currentKg, 0.001)
        workouts.finishSession(runId, today, clock.now())
        val last = workouts.getLastExercisePerformance("ex1").single()
        assertEquals(8, last.reps)
        assertEquals(10, last.repsRight)
    }

    @Test
    fun bodyWeightExerciseUsesProfileWeightAsBaseAndEnteredWeightAsAddedLoad() = runBlocking {
        seedExercise()
        database.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "bw1",
                    nameOriginal = "pull-up",
                    category = "back",
                    bodyPart = "back",
                    equipment = "body weight",
                    target = "lats",
                ),
            ),
        )
        database.profileDao().insertBodyWeight(
            BodyWeightLogEntity(
                id = "w1",
                measuredAt = clock.now(),
                localDate = clock.today(),
                weightKg = 80.0,
            ),
        )
        val planId = plans.createPlan("Pull", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Tirón", SessionType.STRENGTH)
        val planExerciseId = plans.addExerciseToSession(sessionId, "bw1")
        plans.updateSet(
            plans.getPlanSets(planExerciseId).first().copy(repMin = 10, repMax = 10, targetWeightKg = 5.0),
        )
        plans.setScheduleDay(planId, clock.today().dayOfWeek.value, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val runId = workouts.startOrResumeSession(occurrence.id, today)!!
        val setId = workouts.getSessionDetail(runId)!!.exercises.single().sets.first().set.id

        workouts.logSet(setId, 5.0, 10, 2, completed = true, now = clock.now())

        assertEquals(5.0, database.workoutDao().getSetLog(setId)?.weightKg)
        val prs = database.progressDao().getPrsForExercise("bw1")
        val maxWeight = prs.first { it.type == PrType.MAX_WEIGHT }
        assertEquals(85.0, maxWeight.value, 0.001)
        assertEquals(85.0, maxWeight.weightKg, 0.001)
        assertTrue(prs.none { it.type == PrType.MAX_REPS })
        assertEquals(850.0, database.workoutDao().totalVolumeKg(), 0.001)
        assertEquals(850.0, database.workoutDao().volumeKgForSession(runId), 0.001)

        workouts.finishSession(runId, today, clock.now())
        assertEquals(850.0, database.workoutDao().volumeKgBetween(today, today), 0.001)
        val volumeRow = database.workoutDao().getVolumeSetRows().single()
        assertEquals("body weight", volumeRow.equipment)
        assertEquals(850.0, workouts.getSessionVolumeComparison(runId).currentKg, 0.001)
    }

    @Test
    fun looseSetsOnPastDayCreateSingleSessionAndCleanUpWhenEmpty() = runBlocking {
        seedExercise()
        val date = LocalDate.of(2026, 12, 10)
        val future = clock.today().plusDays(1)
        assertNull(workouts.addLooseExercise(future, "ex1", "Series sueltas"))

        val firstExerciseId = workouts.addLooseExercise(date, "ex1", "Series sueltas")
        assertNotNull(firstExerciseId)
        val sessions = workouts.getCompletedSessionsForDate(date)
        assertEquals(1, sessions.size)
        assertEquals("Series sueltas", sessions.single().sessionName)
        val detail = workouts.getSessionDetail(sessions.single().id)!!
        val firstSet = detail.exercises.single().sets.single()
        assertEquals(true, firstSet.log?.completed)
        val completedAt = firstSet.log?.completedAt
        assertNotNull(completedAt)
        assertEquals(date, completedAt!!.atZone(ZoneId.systemDefault()).toLocalDate())

        val secondSetExerciseId = workouts.addLooseExercise(date, "ex1", "Series sueltas")
        assertEquals(firstExerciseId, secondSetExerciseId)
        assertEquals(1, workouts.getCompletedSessionsForDate(date).size)
        val withTwoSets = workouts.getSessionDetail(sessions.single().id)!!
        assertEquals(2, withTwoSets.exercises.single().sets.size)

        database.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "ex2",
                    nameOriginal = "barbell row",
                    category = "back",
                    bodyPart = "back",
                    equipment = "barbell",
                    target = "lats",
                ),
            ),
        )
        val rowExerciseId = workouts.addLooseExercise(date, "ex2", "Series sueltas")
        assertNotNull(rowExerciseId)
        val withTwoExercises = workouts.getSessionDetail(sessions.single().id)!!
        assertEquals(2, withTwoExercises.exercises.size)
        assertEquals(1, workouts.getCompletedSessionsForDate(date).size)

        workouts.removeSessionExercise(rowExerciseId!!)
        assertEquals(1, workouts.getSessionDetail(sessions.single().id)!!.exercises.size)
        workouts.removeSessionExercise(firstExerciseId!!)
        assertTrue(workouts.getCompletedSessionsForDate(date).isEmpty())
        assertNull(workouts.getSessionDetail(sessions.single().id))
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

    @Test
    fun cardioLogAllowsStationaryBikeAndOptionalHeartRate() = runBlocking {
        val id = workouts.logCardio(
            workoutSessionId = null,
            type = CardioType.STATIONARY_BIKE,
            distanceKm = 12.5,
            durationSec = 1800,
            avgHeartRateBpm = null,
            intensity = Intensity.MODERATE,
            notes = "Bici en casa",
            now = clock.now(),
            today = clock.today(),
        )
        val log = database.workoutDao().getCardioForDate(clock.today()).single()
        assertEquals(id, log.id)
        assertEquals(CardioType.STATIONARY_BIKE, log.type)
        assertEquals(12.5, log.distanceKm!!, 0.001)
        assertEquals(null, log.avgHeartRateBpm)
        assertEquals(Intensity.MODERATE, log.intensity)
        assertEquals("Bici en casa", log.notes)
    }

    @Test
    fun discardSessionWithoutSavingRemovesLogsAndRestoresOccurrence() = runBlocking {
        seedExercise()
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val runId = workouts.startOrResumeSession(occurrence.id, today)!!
        val setId = workouts.getSessionDetail(runId)!!.exercises.single().sets.first().set.id
        workouts.logSet(setId, 60.0, 8, 2, completed = true, now = clock.now())
        assertTrue(database.progressDao().getPrsForExercise("ex1").isNotEmpty())

        workouts.discardSession(runId, occurrence.id, clock.now())

        assertNull(workouts.getSessionDetail(runId))
        assertTrue(database.progressDao().getPrsForExercise("ex1").isEmpty())
        assertEquals(OccurrenceStatus.PLANNED, database.workoutDao().getOccurrence(occurrence.id)?.status)
        assertTrue(workouts.getCompletedSessionsForDate(today).isEmpty())
    }

    @Test
    fun stretchSetsDoNotCreatePrs() = runBlocking {
        database.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "st1",
                    nameOriginal = "hamstring stretch",
                    category = "upper legs",
                    bodyPart = "upper legs",
                    equipment = "body weight",
                    target = "hamstrings",
                    isStretch = true,
                ),
            ),
        )
        val planId = plans.createPlan("Stretch", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Estiramiento", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "st1")
        plans.setScheduleDay(planId, 5, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val runId = workouts.startOrResumeSession(occurrence.id, today)!!
        val setId = workouts.getSessionDetail(runId)!!.exercises.single().sets.first().set.id

        workouts.logSet(setId, 50.0, 12, 2, completed = true, now = clock.now())

        assertTrue(database.progressDao().getPrsForExercise("st1").isEmpty())
        assertTrue(database.workoutDao().getVolumeSetRows().isEmpty())
        workouts.finishSession(runId, today, clock.now())
    }

    @Test
    fun unspecifiedRirUsesDefaultSettingInPlanAndStartedSession() = runBlocking {
        seedExercise()
        database.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "ex2",
                    nameOriginal = "barbell row",
                    category = "back",
                    bodyPart = "back",
                    equipment = "barbell",
                    target = "lats",
                ),
                ExerciseEntity(
                    id = "ex3",
                    nameOriginal = "barbell curl",
                    category = "arms",
                    bodyPart = "arms",
                    equipment = "barbell",
                    target = "biceps",
                ),
            ),
        )
        preferences.setDefaultTargetRir(4)

        val planId = plans.createPlan("RIR", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        val planExerciseId = plans.addExerciseToSession(sessionId, "ex1")
        val planExercise = plans.getPlanExercises(sessionId).single()
        assertNull(planExercise.targetRir)
        assertTrue(plans.getPlanSets(planExerciseId).all { it.targetRir == null })

        // Un RIR explícito en la serie sigue teniendo prioridad sobre el predeterminado.
        val explicitExerciseId = plans.addExerciseToSession(sessionId, "ex2")
        plans.updateSet(plans.getPlanSets(explicitExerciseId).first().copy(targetRir = 1))

        plans.setScheduleDay(planId, clock.today().dayOfWeek.value, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val runId = workouts.startOrResumeSession(occurrence.id, today)!!
        val detail = workouts.getSessionDetail(runId)!!
        val defaultExercise = detail.exercises.first { it.exercise.exerciseId == "ex1" }
        assertTrue(defaultExercise.sets.all { it.set.targetRir == 4 })
        val explicitExercise = detail.exercises.first { it.exercise.exerciseId == "ex2" }
        assertEquals(1, explicitExercise.sets.first().set.targetRir)
        assertTrue(explicitExercise.sets.drop(1).all { it.set.targetRir == 4 })

        workouts.addExtraSet(defaultExercise.exercise.id)
        val withExtra = workouts.getSessionDetail(runId)!!
            .exercises.first { it.exercise.exerciseId == "ex1" }
        assertTrue(withExtra.sets.all { it.set.targetRir == 4 })

        val addedExerciseId = workouts.addExerciseToSession(runId, "ex3")!!
        val addedExercise = workouts.getSessionDetail(runId)!!
            .exercises.first { it.exercise.id == addedExerciseId }
        assertTrue(addedExercise.sets.all { it.set.targetRir == 4 })

        // Las series sueltas creadas en el historial también parten del RIR predeterminado.
        val looseDate = LocalDate.of(2026, 12, 10)
        val looseExerciseId = workouts.addLooseExercise(looseDate, "ex1", "Series sueltas")
        assertNotNull(looseExerciseId)
        val looseSession = workouts.getCompletedSessionsForDate(looseDate).single()
        val looseSet = workouts.getSessionDetail(looseSession.id)!!.exercises.single().sets.single()
        assertEquals(4, looseSet.set.targetRir)
        assertEquals(4, looseSet.log?.rir)

        // El valor se limita al rango RIR 0–10.
        preferences.setDefaultTargetRir(99)
        assertEquals(10, preferences.defaultTargetRir.first())
    }


    @Test
    fun exerciseSpecificRirFromDetailSheetAppliesWhenPlanDoesNotSpecifyIt() = runBlocking {
        seedExercise()
        database.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "ex2",
                    nameOriginal = "barbell row",
                    category = "back",
                    bodyPart = "back",
                    equipment = "barbell",
                    target = "lats",
                ),
            ),
        )
        preferences.setDefaultTargetRir(4)
        preferences.setExerciseRirOverride("ex1", 1)
        preferences.setExerciseRirOverride("ex2", 3)
        assertEquals(1, preferences.effectiveTargetRir("ex1"))
        assertEquals(3, preferences.effectiveTargetRir("ex2"))

        val planId = plans.createPlan("RIR ficha", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        val ex1PlanId = plans.addExerciseToSession(sessionId, "ex1")
        val ex2PlanId = plans.addExerciseToSession(sessionId, "ex2")
        // El RIR explícito del plan (ejercicio y serie) tiene prioridad sobre la ficha.
        val ex2PlanExercise = plans.getPlanExercises(sessionId).first { it.id == ex2PlanId }
        plans.updatePlanExercise(ex2PlanExercise.copy(targetRir = 5))
        val ex2FirstSet = plans.getPlanSets(ex2PlanId).first()
        plans.updateSet(ex2FirstSet.copy(targetRir = 6))
        assertNull(plans.getPlanExercises(sessionId).first { it.id == ex1PlanId }.targetRir)

        plans.setScheduleDay(planId, clock.today().dayOfWeek.value, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
        val today = clock.today()
        val occurrence = workouts.ensureSchedule(today).single()
        val runId = workouts.startOrResumeSession(occurrence.id, today)!!
        val detail = workouts.getSessionDetail(runId)!!
        val ex1 = detail.exercises.first { it.exercise.exerciseId == "ex1" }
        assertTrue(ex1.sets.all { it.set.targetRir == 1 })
        val ex2 = detail.exercises.first { it.exercise.exerciseId == "ex2" }
        assertEquals(6, ex2.sets.first().set.targetRir)
        assertTrue(ex2.sets.drop(1).all { it.set.targetRir == 5 })

        // Un RIR de ficha igual al predeterminado no crea sobrescritura.
        preferences.setExerciseRirOverride("ex1", 4)
        assertNull(preferences.exerciseRirOverrides.first()["ex1"])
        assertEquals(4, preferences.effectiveTargetRir("ex1"))
    }

}
