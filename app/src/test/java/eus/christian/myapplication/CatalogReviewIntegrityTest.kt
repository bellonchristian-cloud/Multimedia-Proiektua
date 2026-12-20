package eus.christian.myapplication

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.CatalogFile
import eus.christian.myapplication.domain.model.ExerciseRole
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogReviewIntegrityTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val allowedMuscles = setOf(
        "abs", "calves", "chest", "deltoids", "knees", "obliques", "quadriceps", "tibialis",
        "trapezius", "serratus", "ankles", "adductors", "neck", "hip-flexors", "upper-chest",
        "lower-chest", "inner-quad", "outer-quad", "upper-abs", "lower-abs", "front-deltoid",
        "rear-deltoid", "upper-trapezius", "lower-trapezius", "central-quad", "lateral-deltoid",
        "semitendinosus", "semimembranosus", "biceps-femoris-long-head", "biceps-femoris-short-head",
        "biceps-long-head", "biceps-short-head", "brachialis", "coracobrachialis", "triceps-long-head",
        "triceps-lateral-head", "triceps-medial-head", "forearm-anterior", "forearm-posterior",
        "forearm-lateral", "gluteus-maximus", "gluteus-medius", "gluteus-minimus", "latissimus-dorsi",
        "teres-major", "teres-minor", "rhomboid-major", "rhomboid-minor", "erector-spinae",
        "quadratus-lumborum", "multifidus", "psoas-major",
        "biceps", "forearm", "gluteal", "hamstring", "lower-back", "rhomboids",
        "rotator-cuff", "triceps", "upper-back",
    )
    private val roleCoeff = mapOf(
        ExerciseRole.PRIMARY.name to 1.0,
        ExerciseRole.SECONDARY.name to 0.5,
        ExerciseRole.STABILIZER.name to 0.25,
    )

    @Test
    fun bundledCatalogCoversReviewedMusclesAndAllTranslations() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = context.assets.open("catalog/catalog.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val catalog = json.decodeFromString(CatalogFile.serializer(), payload)

        assertEquals(1324, catalog.exercises.size)
        assertEquals("IDs duplicados", catalog.exercises.size, catalog.exercises.map { it.id }.toSet().size)
        assertEquals(29, catalog.exercises.count { it.isCardio })
        assertTrue("catalogVersion debe incluir la revisión", catalog.catalogVersion >= 22)

        catalog.exercises.forEach { exercise ->
            setOf("es", "eu", "en").forEach { lang ->
                val translation = exercise.translations[lang]
                assertTrue("${exercise.id}: falta traducción $lang", translation != null)
                assertTrue("${exercise.id}: nombre vacío en $lang", translation!!.name.isNotBlank())
                assertTrue("${exercise.id}: sin pasos en $lang", translation.steps.isNotEmpty())
            }
            val muscles = exercise.muscles
            assertTrue("${exercise.id}: sin músculos", muscles.isNotEmpty())
            assertEquals(
                "${exercise.id}: muscleId duplicado",
                muscles.size,
                muscles.map { it.muscleId }.toSet().size,
            )
            muscles.forEach { muscle ->
                assertTrue("${exercise.id}: muscleId inválido ${muscle.muscleId}", muscle.muscleId in allowedMuscles)
                val expected = roleCoeff[muscle.role]
                assertTrue("${exercise.id}: rol inválido ${muscle.role}", expected != null)
                assertEquals("${exercise.id}/${muscle.muscleId}: coeficiente", expected!!, muscle.coefficient, 0.0001)
            }
            if (!exercise.isCardio) {
                assertTrue(
                    "${exercise.id}: ejercicio de fuerza sin PRIMARY",
                    muscles.any { it.role == ExerciseRole.PRIMARY.name },
                )
            }
            val rank = mapOf(
                ExerciseRole.PRIMARY.name to 0,
                ExerciseRole.SECONDARY.name to 1,
                ExerciseRole.STABILIZER.name to 2,
            )
            val sorted = muscles.sortedWith(compareBy({ rank.getValue(it.role) }, { it.muscleId }))
            assertEquals("${exercise.id}: músculos fuera de orden canónico", sorted, muscles)
        }

        val byId = catalog.exercises.associateBy { it.id }
        // Correcciones representativas de la revisión anatómica individual.
        val bench = byId.getValue("0025").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, bench.getValue("chest").role)
        assertEquals(ExerciseRole.SECONDARY.name, bench.getValue("triceps-lateral-head").role)
        assertEquals(ExerciseRole.SECONDARY.name, bench.getValue("triceps-medial-head").role)
        assertEquals(ExerciseRole.SECONDARY.name, bench.getValue("triceps-long-head").role)
        assertEquals(ExerciseRole.STABILIZER.name, bench.getValue("teres-minor").role)
        // Los grupos nuevos se reparten en subpartes anatómicas concretas.
        val curl = byId.getValue("0023").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, curl.getValue("biceps-long-head").role)
        assertEquals(ExerciseRole.PRIMARY.name, curl.getValue("biceps-short-head").role)
        assertEquals(ExerciseRole.SECONDARY.name, curl.getValue("brachialis").role)
        assertEquals(ExerciseRole.SECONDARY.name, curl.getValue("forearm-anterior").role)
        val deadlift = byId.getValue("0032").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, deadlift.getValue("biceps-femoris-long-head").role)
        assertEquals(ExerciseRole.PRIMARY.name, deadlift.getValue("gluteus-maximus").role)
        assertEquals(ExerciseRole.STABILIZER.name, deadlift.getValue("forearm-anterior").role)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("upper-trapezius").role)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("lower-trapezius").role)
        val romanianDeadlift = byId.getValue("0085").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.STABILIZER.name, romanianDeadlift.getValue("upper-trapezius").role)
        assertFalse(byId.getValue("0727").muscles.any { it.muscleId == "feet" })
        // Los compuestos no tienen límite artificial de músculos por ejercicio.
        val cleanAndJerk = byId.getValue("0537").muscles
        assertTrue(cleanAndJerk.size > 10)
        // Ejercicio combinado: elevación frontal + pullover deben incluir ambos motores.
        val frontRaisePullover = byId.getValue("0040").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, frontRaisePullover.getValue("front-deltoid").role)
        assertEquals(ExerciseRole.PRIMARY.name, frontRaisePullover.getValue("latissimus-dorsi").role)
        assertEquals(ExerciseRole.PRIMARY.name, frontRaisePullover.getValue("teres-major").role)
        assertEquals(ExerciseRole.SECONDARY.name, frontRaisePullover.getValue("chest").role)
        val latPulldown = byId.getValue("2330").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, latPulldown.getValue("latissimus-dorsi").role)
        assertEquals(ExerciseRole.SECONDARY.name, latPulldown.getValue("teres-major").role)
        assertEquals(ExerciseRole.SECONDARY.name, latPulldown.getValue("rhomboid-major").role)
        val sideBend = byId.getValue("0002").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, sideBend.getValue("quadratus-lumborum").role)
        assertEquals(ExerciseRole.SECONDARY.name, sideBend.getValue("erector-spinae").role)
        val externalRotation = byId.getValue("0863").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, externalRotation.getValue("teres-minor").role)
        assertEquals(ExerciseRole.PRIMARY.name, externalRotation.getValue("rotator-cuff").role)
        val reverseFly = byId.getValue("0993").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, reverseFly.getValue("rhomboid-major").role)
        assertEquals(ExerciseRole.PRIMARY.name, reverseFly.getValue("rhomboid-minor").role)
        val hipAbduction = byId.getValue("0710").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, hipAbduction.getValue("gluteus-minimus").role)
        val neckStretch = byId.getValue("1403").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, neckStretch.getValue("neck").role)
        val ankleCircles = byId.getValue("1368").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, ankleCircles.getValue("ankles").role)
        val kneeCircles = byId.getValue("0257").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, kneeCircles.getValue("knees").role)
        val sideBendObliques = byId.getValue("0407").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, sideBendObliques.getValue("obliques").role)
        val calfRaise = byId.getValue("1379").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, calfRaise.getValue("calves").role)
        assertFalse(calfRaise.containsKey("hamstring"))
        // Excepción inglesa completada al no existir instrucciones en el dataset.
        val londonBridge = byId.getValue("0609").translations.getValue("en")
        assertTrue(londonBridge.steps.isNotEmpty())
        assertEquals("MACHINE_ASSISTED", londonBridge.source)
    }
}
