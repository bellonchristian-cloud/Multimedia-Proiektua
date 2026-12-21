package eus.christian.myapplication

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.CatalogSeedResult
import eus.christian.myapplication.core.database.CatalogSeeder
import eus.christian.myapplication.core.database.entity.DailyCheckinEntity
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.database.entity.RecoveryCalibrationEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionType
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogSeederTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var preferences: AppPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = AppPreferences(context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun seedsBundledCatalogAndCanQuery() = runBlocking {
        val seeder = CatalogSeeder(context, database, preferences)
        val result = seeder.ensureSeeded()

        assertTrue("Seed failed: $result", result is CatalogSeedResult.Ready)
        val ready = result as CatalogSeedResult.Ready
        assertEquals(1654, ready.exerciseCount)
        assertEquals(1654, database.exerciseDao().count())
        assertTrue(ready.translationCount >= 1654)
        assertTrue(ready.muscleMappingCount >= 1654)

        val stretch = database.exerciseDao().getById("1512")
        assertEquals(true, stretch?.isStretch)
        assertEquals(false, database.exerciseDao().getById("3645")?.isStretch)
        assertEquals(false, database.exerciseDao().getById("0025")?.isStretch)
        assertEquals(true, database.exerciseDao().getById("5406")?.isIsometric)
        assertEquals(true, database.exerciseDao().getById("3296")?.isIsometric)
        assertEquals(false, database.exerciseDao().getById("0025")?.isIsometric)

        val page = database.exerciseDao().getDisplayPage(lang = "es", limit = 10, offset = 0)
        assertEquals(10, page.size)

        val results = database.exerciseDao().search(query = "bench press", lang = "es", limit = 20)
        assertTrue(results.isNotEmpty())

        // Segunda llamada: idempotente, no vuelve a sembrar.
        val second = seeder.ensureSeeded()
        assertTrue(second is CatalogSeedResult.Ready)
        assertEquals(1654, (second as CatalogSeedResult.Ready).exerciseCount)

        // Roles revisados: press de banca con pecho inferior/superior como primarios
        // y deltoides/tríceps como sinergistas; los presses cerrados enfatizan tríceps.
        val bench = database.exerciseDao().getMuscles("0025").associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY, bench.getValue("lower-chest").role)
        assertEquals(1.0, bench.getValue("lower-chest").coefficient, 0.0001)
        assertEquals(ExerciseRole.PRIMARY, bench.getValue("upper-chest").role)
        assertEquals(ExerciseRole.SECONDARY, bench.getValue("triceps-lateral-head").role)
        assertEquals(ExerciseRole.SECONDARY, bench.getValue("triceps-medial-head").role)
        assertEquals(ExerciseRole.SECONDARY, bench.getValue("triceps-long-head").role)
        assertEquals(ExerciseRole.SECONDARY, bench.getValue("front-deltoid").role)
        assertEquals(ExerciseRole.STABILIZER, bench.getValue("rotator-cuff").role)

        val incline = database.exerciseDao().getMuscles("0047").associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY, incline.getValue("upper-chest").role)
        assertEquals(ExerciseRole.PRIMARY, incline.getValue("front-deltoid").role)
        assertEquals(ExerciseRole.SECONDARY, incline.getValue("lower-chest").role)
        assertEquals(ExerciseRole.SECONDARY, incline.getValue("triceps-lateral-head").role)
        assertEquals(ExerciseRole.SECONDARY, incline.getValue("triceps-medial-head").role)
        assertEquals(ExerciseRole.SECONDARY, incline.getValue("triceps-long-head").role)

        val closeGrip = database.exerciseDao().getMuscles("0030").associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY, closeGrip.getValue("triceps-medial-head").role)
        assertEquals(ExerciseRole.PRIMARY, closeGrip.getValue("triceps-lateral-head").role)
        assertEquals(ExerciseRole.SECONDARY, closeGrip.getValue("front-deltoid").role)
        assertEquals(ExerciseRole.SECONDARY, closeGrip.getValue("lower-chest").role)
        assertEquals(ExerciseRole.SECONDARY, closeGrip.getValue("upper-chest").role)
        assertEquals(ExerciseRole.SECONDARY, closeGrip.getValue("triceps-long-head").role)

        // Peso muerto: glúteo y erector como primarios; isquios, trapecios y cuádriceps repartidos.
        val deadlift = database.exerciseDao().getMuscles("0032").associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY, deadlift.getValue("gluteus-maximus").role)
        assertEquals(ExerciseRole.PRIMARY, deadlift.getValue("erector-spinae").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("biceps-femoris-long-head").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("outer-quad").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("inner-quad").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("central-quad").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("forearm-anterior").role)
        assertEquals(ExerciseRole.STABILIZER, deadlift.getValue("upper-abs").role)
        assertEquals(ExerciseRole.STABILIZER, deadlift.getValue("lower-abs").role)
        assertEquals(ExerciseRole.STABILIZER, deadlift.getValue("gluteus-medius").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("upper-trapezius").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("lower-trapezius").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("hip-flexors").role)
        assertEquals(ExerciseRole.SECONDARY, deadlift.getValue("tensor-fasciae-latae").role)
        assertEquals(ExerciseRole.STABILIZER, deadlift.getValue("infraspinatus").role)

        // "Cabeza" se excluye de la recuperación (no hay ejercicios); el cuello se mantiene.
        val allMuscleIds = eus.christian.myapplication.core.util.Taxonomy(context).allMuscleIds
        assertTrue("head" !in allMuscleIds)
        assertTrue("hands" !in allMuscleIds)
        assertTrue("feet" !in allMuscleIds)
        assertTrue("knees" !in allMuscleIds)
        assertTrue("ankles" !in allMuscleIds)
        assertTrue("neck" in allMuscleIds)
        assertTrue("biceps-long-head" in allMuscleIds)
        assertTrue("gluteus-minimus" in allMuscleIds)
        assertTrue("latissimus-dorsi" in allMuscleIds)
        assertTrue("infraspinatus" in allMuscleIds)
        assertTrue("rhomboid-minor" in allMuscleIds)
        assertTrue("psoas-major" in allMuscleIds)
        assertTrue("gastrocnemius" in allMuscleIds)
        assertTrue("soleus" in allMuscleIds)
        assertTrue("middle-trapezius" in allMuscleIds)
        assertTrue("pectoralis-minor" in allMuscleIds)
        assertTrue("transverse-abdominis" in allMuscleIds)
        assertTrue("gracilis" in allMuscleIds)
        assertTrue("sartorius" in allMuscleIds)
        assertTrue("tensor-fasciae-latae" in allMuscleIds)
        assertTrue("levator-scapulae" in allMuscleIds)
        assertTrue(database.exerciseDao().getMuscles("1428").none { it.muscleId == "hands" })
        assertTrue(database.exerciseDao().getMuscles("1368").none { it.muscleId == "ankles" })
        assertTrue(database.exerciseDao().getMuscles("0257").none { it.muscleId == "knees" })
    }


    @Test
    fun catalogReseedOnUpdatePreservesPlanLinksAndUpdatesCatalog() = runBlocking {
        val seeder = CatalogSeeder(context, database, preferences)
        assertTrue(seeder.ensureSeeded() is CatalogSeedResult.Ready)

        val now = Instant.parse("2026-12-18T20:00:00Z")
        val planDao = database.planDao()
        planDao.upsertPlan(
            PlanEntity(
                id = "plan-1",
                name = "Push",
                scheduleType = ScheduleType.FIXED_WEEKDAYS,
                isActive = true,
                createdAt = now,
                updatedAt = now,
            ),
        )
        planDao.upsertSession(
            PlanSessionEntity(
                id = "session-1",
                planId = "plan-1",
                name = "Push",
                orderIndex = 0,
                type = SessionType.STRENGTH,
            ),
        )
        planDao.upsertExercises(
            listOf(
                PlanExerciseEntity(
                    id = "pe-1",
                    planSessionId = "session-1",
                    exerciseId = "0025",
                    orderIndex = 0,
                ),
            ),
        )

        // Simula una actualización desde v33 con una fila retirada sin imágenes.
        database.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "5337",
                    nameOriginal = "kettlebell halo",
                    category = "shoulders",
                    bodyPart = "shoulders",
                    equipment = "kettlebell",
                    target = "delts",
                    catalogVersion = 33,
                ),
            ),
        )

        // Simula una actualización de la app: la preferencia guardada aún tiene la versión vieja.
        preferences.setCatalogVersion(0)
        val reseeded = seeder.ensureSeeded()
        assertTrue("Reseed failed: $reseeded", reseeded is CatalogSeedResult.Ready)
        assertEquals(35, (reseeded as CatalogSeedResult.Ready).catalogVersion)
        assertEquals("plan-1", planDao.getPlan("plan-1")?.id)
        assertEquals("session-1", planDao.getSession("session-1")?.id)
        assertEquals("pe-1", planDao.getExercise("pe-1")?.id)
        assertEquals("0025", planDao.getExercise("pe-1")?.exerciseId)
        assertEquals(35, database.exerciseDao().getById("0025")?.catalogVersion)
        assertTrue(database.exerciseDao().getById("5337") == null)
        assertTrue(database.exerciseDao().getMuscles("0025").any { it.muscleId == "lower-chest" })
    }

    @Test
    fun catalogReseedRunsWhenDatabaseVersionIsStaleEvenIfPreferenceMatches() = runBlocking {
        val seeder = CatalogSeeder(context, database, preferences)
        assertTrue(seeder.ensureSeeded() is CatalogSeedResult.Ready)
        assertEquals(35, preferences.catalogVersion.first())

        database.openHelper.writableDatabase.execSQL("UPDATE exercises SET catalogVersion = 26")
        assertEquals(26, database.exerciseDao().getStoredCatalogVersion())

        val reseeded = seeder.ensureSeeded()
        assertTrue("Reseed failed: $reseeded", reseeded is CatalogSeedResult.Ready)
        assertEquals(35, database.exerciseDao().getStoredCatalogVersion())
        assertEquals(35, database.exerciseDao().getById("0025")?.catalogVersion)
    }

    @Test
    fun seedingDropsLegacyKneeAndAnkleTracking() = runBlocking {
        val today = LocalDate.of(2026, 12, 18)
        val now = Instant.parse("2026-12-18T12:00:00Z")
        val recoveryDao = database.recoveryDao()
        recoveryDao.upsertCheckin(
            DailyCheckinEntity("legacy-knees", today, "knees", 100.0, null, true, null, null, now),
        )
        recoveryDao.upsertCheckin(
            DailyCheckinEntity("legacy-ankles", today, "ankles", 100.0, null, true, null, null, now),
        )
        recoveryDao.upsertCalibrations(
            listOf(
                RecoveryCalibrationEntity("knees", 36.0, 1.0, now),
                RecoveryCalibrationEntity("ankles", 36.0, 1.0, now),
            ),
        )

        val result = CatalogSeeder(context, database, preferences).ensureSeeded()
        assertTrue("Seed failed: $result", result is CatalogSeedResult.Ready)
        assertTrue(recoveryDao.getCheckinsForDate(today).isEmpty())
        assertTrue(recoveryDao.getCalibration("knees") == null)
        assertTrue(recoveryDao.getCalibration("ankles") == null)
    }

    @Test
    fun muscleMapAssetsExcludeHeadAndAreCroppedToBody() = runBlocking {
        val assets = eus.christian.myapplication.core.media.MuscleMapAssets(context)
        listOf(
            "male" to "front",
            "male" to "back",
            "female" to "front",
            "female" to "back",
        ).forEach { (gender, side) ->
            val asset = assets.load(gender, side)
            assertTrue("$gender/$side: sin head", asset.parts.none { it.slug == "head" })
            assertTrue("$gender/$side: sin hair", asset.parts.none { it.slug == "hair" })
            assertTrue("$gender/$side: conserva neck", asset.parts.any { it.slug == "neck" })
            assertTrue("$gender/$side: dibuja hands", asset.parts.any { it.slug == "hands" })
            assertTrue("$gender/$side: sin ankles", asset.parts.none { it.slug == "ankles" })
            assertTrue("$gender/$side: sin feet", asset.parts.none { it.slug == "feet" })
            assertTrue("$gender/$side: recorte superior", asset.viewBox.originY >= 200.0)
            assertTrue("$gender/$side: altura recortada", asset.viewBox.height < 1200.0)
        }
        val maleFront = assets.load("male", "front")
        assertEquals(231.0, maleFront.viewBox.originY, 0.001)
        assertEquals(1009.0, maleFront.viewBox.height, 0.001)
    }

    @Test
    fun persistsPlanAndCascadeChildren() = runBlocking {
        val now = Instant.parse("2026-12-18T20:00:00Z")
        val planDao = database.planDao()
        planDao.upsertPlan(
            PlanEntity(
                id = "plan-1",
                name = "Push Pull Legs",
                scheduleType = ScheduleType.FIXED_WEEKDAYS,
                createdAt = now,
                updatedAt = now,
            ),
        )
        assertEquals(1, planDao.count())
        planDao.deletePlan("plan-1")
        assertEquals(0, planDao.count())
    }
}
