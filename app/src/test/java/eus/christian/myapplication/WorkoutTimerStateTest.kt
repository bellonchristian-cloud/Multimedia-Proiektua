package eus.christian.myapplication

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.datastore.WorkoutTimerSnapshot
import kotlinx.coroutines.runBlocking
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
class WorkoutTimerStateTest {
    private lateinit var context: Context
    private lateinit var preferences: AppPreferences

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        preferences = AppPreferences(context)
        preferences.clearWorkoutSnapshot()
    }

    @After
    fun tearDown() = runBlocking {
        preferences.clearWorkoutSnapshot()
    }

    @Test
    fun activeSessionSnapshotAndRestSurviveRecreationAndPauseAdjustments() = runBlocking {
        val now = 1_000_000L
        preferences.saveWorkoutSnapshot(
            sessionId = "session-1",
            sessionName = "Push",
            sessionStartedAtMs = now - 40_000L,
            exerciseName = "Press de banca",
            exerciseIndex = 2,
            exerciseTotal = 8,
            setNumber = 1,
            setTotal = 3,
            setsCompleted = 1,
            weightKg = 90.0,
            reps = 11,
        )
        preferences.saveActiveRest(
            sessionId = "session-1",
            endEpochMs = now + 60_000L,
            totalSec = 60,
            setNumber = 1,
            setTotal = 3,
            reps = 11,
            weightKg = 90.0,
        )

        // Un proceso/servicio nuevo lee el mismo estado persistido.
        val restored = AppPreferences(context).readWorkoutTimer()
        assertEquals("session-1", restored.sessionId)
        assertEquals("Press de banca", restored.exerciseName)
        assertEquals(2, restored.exerciseIndex)
        assertEquals(11, restored.restReps)
        assertEquals(90.0, restored.restWeightKg)
        assertEquals(60_000L, restored.restRemainingMsAt(now))
        assertEquals(40_000L, restored.elapsedMsAt(now))

        preferences.adjustActiveRest(15_000L, now)
        assertEquals(now + 75_000L, preferences.readWorkoutTimer().restEndMs)

        preferences.toggleWorkoutPause(now + 5_000L)
        val paused = preferences.readWorkoutTimer()
        assertTrue(paused.sessionPaused)
        assertTrue(paused.restPaused)
        assertNull(paused.restEndMs)
        assertEquals(70_000L, paused.restRemainingMsAt(now + 20_000L))
        assertEquals(45_000L, paused.elapsedMsAt(now + 20_000L))

        preferences.toggleWorkoutPause(now + 10_000L)
        val resumed = preferences.readWorkoutTimer()
        assertFalse(resumed.sessionPaused)
        assertFalse(resumed.restPaused)
        assertEquals(now + 80_000L, resumed.restEndMs)
        assertEquals(5_000L, resumed.sessionPausedTotalMs)
        assertEquals(45_000L, resumed.elapsedMsAt(now + 10_000L))

        preferences.clearActiveRest()
        val activeOnly = preferences.readWorkoutTimer()
        assertEquals("session-1", activeOnly.sessionId)
        assertFalse(activeOnly.isResting)
        assertEquals(0L, activeOnly.restRemainingMsAt(now + 10_000L))

        preferences.clearWorkoutSnapshot()
        assertNull(preferences.readWorkoutTimer().sessionId)
    }

    @Test
    fun snapshotTimingHelpersHandleExpiredRestAndPausedSession() {
        val snapshot = WorkoutTimerSnapshot(
            sessionStartedAtMs = 10_000L,
            restEndMs = 20_000L,
            restSessionId = "session-1",
            sessionPaused = true,
            sessionPausedAtMs = 15_000L,
        )
        assertEquals(0L, snapshot.restRemainingMsAt(25_000L))
        assertEquals(5_000L, snapshot.elapsedMsAt(30_000L))
        val pausedRest = WorkoutTimerSnapshot(
            restSessionId = "session-1",
            restPaused = true,
            restRemainingMs = 12_000L,
        )
        assertTrue(pausedRest.isResting)
        assertEquals(12_000L, pausedRest.restRemainingMsAt(999_000L))
    }
}
