package eus.christian.myapplication

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.CatalogFile
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.domain.engine.ExerciseActivationContext
import eus.christian.myapplication.domain.engine.MuscleActivationEngine
import eus.christian.myapplication.domain.model.ExerciseRole
import kotlin.math.roundToInt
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
        "abs", "calves", "chest", "deltoids", "obliques", "quadriceps", "tibialis",
        "trapezius", "serratus", "adductors", "neck", "hip-flexors", "upper-chest",
        "lower-chest", "inner-quad", "outer-quad", "upper-abs", "lower-abs", "front-deltoid",
        "rear-deltoid", "upper-trapezius", "lower-trapezius", "central-quad", "lateral-deltoid",
        "semitendinosus", "semimembranosus", "biceps-femoris-long-head", "biceps-femoris-short-head",
        "biceps-long-head", "biceps-short-head", "brachialis", "coracobrachialis", "triceps-long-head",
        "triceps-lateral-head", "triceps-medial-head", "forearm-anterior", "forearm-posterior",
        "forearm-lateral", "gluteus-maximus", "gluteus-medius", "gluteus-minimus", "latissimus-dorsi",
        "teres-major", "teres-minor", "infraspinatus", "rhomboid-major", "rhomboid-minor", "erector-spinae",
        "quadratus-lumborum", "multifidus", "psoas-major",
        "biceps", "forearm", "gluteal", "hamstring", "lower-back", "rhomboids",
        "rotator-cuff", "triceps", "upper-back",
        "gastrocnemius", "soleus", "middle-trapezius", "pectoralis-minor",
        "transverse-abdominis", "gracilis", "sartorius", "tensor-fasciae-latae",
        "levator-scapulae",
    )
    private val roleCoeffRange = mapOf(
        ExerciseRole.PRIMARY.name to 0.70..1.00,
        ExerciseRole.SECONDARY.name to 0.30..0.65,
        ExerciseRole.STABILIZER.name to 0.10..0.30,
    )

    @Test
    fun bundledCatalogCoversReviewedMusclesAndAllTranslations() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = context.assets.open("catalog/catalog.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val catalog = json.decodeFromString(CatalogFile.serializer(), payload)

        assertEquals(1654, catalog.exercises.size)
        assertEquals("IDs duplicados", catalog.exercises.size, catalog.exercises.map { it.id }.toSet().size)
        assertEquals(37, catalog.exercises.count { it.isCardio })
        assertEquals(141, catalog.exercises.count { it.isStretch })
        assertTrue("Un ejercicio no puede ser cardio y estiramiento", catalog.exercises.none { it.isCardio && it.isStretch })
        assertTrue("catalogVersion debe incluir la revisión", catalog.catalogVersion >= 35)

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
                assertTrue(
                    "${exercise.id}: músculo retirado ${muscle.muscleId}",
                    muscle.muscleId != "knees" && muscle.muscleId != "ankles",
                )
                assertTrue("${exercise.id}: muscleId inválido ${muscle.muscleId}", muscle.muscleId in allowedMuscles)
                val range = roleCoeffRange[muscle.role]
                assertTrue("${exercise.id}: rol inválido ${muscle.role}", range != null)
                assertTrue(
                    "${exercise.id}/${muscle.muscleId}: coeficiente ${muscle.coefficient} fuera de $range",
                    muscle.coefficient in range!!,
                )
                val fifthSteps = muscle.coefficient * 20.0
                assertEquals(
                    "${exercise.id}/${muscle.muscleId}: coeficiente debe ser múltiplo de 0,05",
                    fifthSteps.roundToInt().toDouble(),
                    fifthSteps,
                    0.0001,
                )
            }
            if (!exercise.isCardio && !exercise.isStretch) {
                assertTrue(
                    "${exercise.id}: ejercicio de fuerza sin PRIMARY",
                    muscles.any { it.role == ExerciseRole.PRIMARY.name },
                )
            }
            val primaries = muscles.filter { it.role == ExerciseRole.PRIMARY.name }
            if (primaries.isNotEmpty()) {
                assertEquals(
                    "${exercise.id}: debe haber un PRIMARY dominante a 1,00",
                    1.0,
                    primaries.maxOf { it.coefficient },
                    0.0001,
                )
            }
            muscles.groupBy { it.role }.forEach { (role, entries) ->
                if (entries.size >= 2) {
                    assertTrue(
                        "${exercise.id}: todos los $role tienen el mismo coeficiente",
                        entries.map { it.coefficient }.toSet().size > 1,
                    )
                }
            }
            muscles.groupBy { coarseGroup(it.muscleId) to it.role }.forEach { (key, entries) ->
                if (entries.size >= 2) {
                    assertEquals(
                        "${exercise.id}: coeficientes repetidos en ${key.first}/${key.second}",
                        entries.size,
                        entries.map { it.coefficient }.toSet().size,
                    )
                }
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
        assertTrue(byId.getValue("1512").isStretch)
        assertTrue(byId.getValue("0016").isStretch)
        assertTrue(byId.getValue("1355").isStretch)
        assertTrue(byId.getValue("1494").isStretch)
        assertTrue(byId.getValue("2203").isStretch)
        assertFalse(byId.getValue("3645").isStretch)
        assertFalse(byId.getValue("0025").isStretch)
        // free-exercise-db-etik gehitutako ariketak.
        assertEquals(330, catalog.exercises.count { it.id.toInt() >= 5202 })
        assertEquals(25, catalog.exercises.count { it.isIsometric })
        assertTrue(catalog.exercises.none { it.isIsometric && (it.isCardio || it.isStretch) })
        assertTrue(byId.getValue("5406").isIsometric) // plank
        assertTrue(byId.getValue("3296").isIsometric) // front lever
        assertTrue(byId.getValue("0020").isIsometric) // balance board
        assertTrue(byId.getValue("0025").isIsometric.not()) // barbell bench press
        assertTrue(byId.getValue("1512").isIsometric.not()) // all fours squad stretch
        assertTrue(byId.getValue("5202").isStretch) // 90/90 hamstring
        assertTrue(byId.getValue("5466").isStretch.not()) // side jackknife (strength)
        assertTrue(byId.getValue("5448").isStretch) // scissor kick (stretching)
        assertTrue(byId.getValue("5289").isCardio.not()) // face pull
        assertTrue(byId.getValue("5444").isCardio) // rowing, stationary
        assertEquals("hammer", byId.getValue("5490").equipment) // sledgehammer swings
        assertEquals("band", byId.getValue("5449").equipment) // seated band hamstring curl
        assertEquals("weighted", byId.getValue("5255").equipment) // chain press
        assertTrue(byId.getValue("5289").muscles.any { it.muscleId == "rear-deltoid" && it.role == ExerciseRole.PRIMARY.name })
        // Irudirik gabeko 22 ariketak baztertu ziren; gainerako free-exercise-db ariketek media dute.
        assertFalse(byId.containsKey("5337")) // kettlebell halo
        assertFalse(byId.containsKey("5536")) // swimming, freestyle
        catalog.exercises
            .filter { it.id.toInt() >= 5202 }
            .forEach { exercise ->
                assertTrue("${exercise.id}: falta GIF/WebP", exercise.gifAsset.isNotBlank())
                assertTrue("${exercise.id}: falta miniatura", exercise.imageAsset.isNotBlank())
            }
        // Correcciones representativas de la revisión anatómica individual.
        val bench = byId.getValue("0025").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, bench.getValue("lower-chest").role)
        assertEquals(ExerciseRole.PRIMARY.name, bench.getValue("upper-chest").role)
        assertEquals(1.0, bench.getValue("lower-chest").coefficient, 0.0001)
        assertEquals(ExerciseRole.SECONDARY.name, bench.getValue("front-deltoid").role)
        assertEquals(ExerciseRole.SECONDARY.name, bench.getValue("triceps-lateral-head").role)
        assertEquals(ExerciseRole.SECONDARY.name, bench.getValue("triceps-medial-head").role)
        assertEquals(ExerciseRole.SECONDARY.name, bench.getValue("triceps-long-head").role)
        assertEquals(ExerciseRole.STABILIZER.name, bench.getValue("rotator-cuff").role)
        assertFalse("0025: el pecho ya no usa el ID genérico", bench.containsKey("chest"))
        val benchTriceps = listOf(
            "triceps-lateral-head", "triceps-medial-head", "triceps-long-head",
        ).map { bench.getValue(it).coefficient }
        assertEquals(3, benchTriceps.toSet().size)
        val bodyUpTriceps = byId.getValue("0137").muscles.filter {
            it.muscleId in listOf(
                "triceps-long-head", "triceps-lateral-head", "triceps-medial-head",
            )
        }
        assertEquals(3, bodyUpTriceps.map { it.coefficient }.toSet().size)
        assertEquals(1, bodyUpTriceps.count { it.coefficient == 1.0 })
        // Los grupos nuevos se reparten en subpartes anatómicas concretas.
        val curl = byId.getValue("0023").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, curl.getValue("biceps-long-head").role)
        assertEquals(ExerciseRole.PRIMARY.name, curl.getValue("biceps-short-head").role)
        assertEquals(ExerciseRole.PRIMARY.name, curl.getValue("brachialis").role)
        assertEquals(ExerciseRole.SECONDARY.name, curl.getValue("forearm-anterior").role)
        assertEquals(ExerciseRole.SECONDARY.name, curl.getValue("forearm-lateral").role)
        val deadlift = byId.getValue("0032").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, deadlift.getValue("gluteus-maximus").role)
        assertEquals(ExerciseRole.PRIMARY.name, deadlift.getValue("erector-spinae").role)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("biceps-femoris-long-head").role)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("forearm-anterior").role)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("outer-quad").role)
        assertEquals(ExerciseRole.STABILIZER.name, deadlift.getValue("upper-abs").role)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("upper-trapezius").role)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("lower-trapezius").role)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("hip-flexors").role)
        assertEquals(0.45, deadlift.getValue("hip-flexors").coefficient, 0.0001)
        assertEquals(ExerciseRole.SECONDARY.name, deadlift.getValue("tensor-fasciae-latae").role)
        assertEquals(0.4, deadlift.getValue("tensor-fasciae-latae").coefficient, 0.0001)
        assertEquals(ExerciseRole.STABILIZER.name, deadlift.getValue("infraspinatus").role)
        val fullSquat = byId.getValue("0043").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.SECONDARY.name, fullSquat.getValue("hip-flexors").role)
        assertEquals(ExerciseRole.SECONDARY.name, fullSquat.getValue("tensor-fasciae-latae").role)
        assertEquals(ExerciseRole.SECONDARY.name, byId.getValue("1410").muscles.associateBy { it.muscleId }.getValue("tensor-fasciae-latae").role)
        assertEquals(ExerciseRole.SECONDARY.name, byId.getValue("0739").muscles.associateBy { it.muscleId }.getValue("tensor-fasciae-latae").role)
        val hipRotation = byId.getValue("0984").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.SECONDARY.name, hipRotation.getValue("tensor-fasciae-latae").role)
        assertEquals(0.55, hipRotation.getValue("tensor-fasciae-latae").coefficient, 0.0001)
        // Todos los pesos muertos y sentadillas de fuerza incluyen flexores de cadera
        // (salvo la elevación de gemelos sentada, que no es un patrón de sentadilla).
        catalog.exercises
            .filter { !it.isCardio && !it.isStretch && it.id != "1385" }
            .filter {
                val name = it.nameOriginal.lowercase()
                "deadlift" in name || "squat" in name
            }
            .forEach { exercise ->
                assertTrue(
                    "${exercise.id}: peso muerto/sentadilla sin flexores de cadera",
                    exercise.muscles.any { it.muscleId == "hip-flexors" },
                )
                assertTrue(
                    "${exercise.id}: peso muerto/sentadilla sin tensor de la fascia lata",
                    exercise.muscles.any { it.muscleId == "tensor-fasciae-latae" },
                )
            }
        // Sentadillas, pesos muertos, zancadas, prensas y step-ups incluyen TFL como sinergista.
        catalog.exercises
            .filter { !it.isCardio && !it.isStretch }
            .filter {
                val name = it.nameOriginal.lowercase()
                listOf("squat", "deadlift", "lunge", "leg press", "step up").any { key -> key in name } &&
                    "calf press" !in name && "calf raise" !in name
            }
            .forEach { exercise ->
                assertTrue(
                    "${exercise.id}: patrón de pierna sin tensor de la fascia lata",
                    exercise.muscles.any { it.muscleId == "tensor-fasciae-latae" },
                )
            }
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
        assertEquals(ExerciseRole.SECONDARY.name, frontRaisePullover.getValue("lower-chest").role)
        assertEquals(ExerciseRole.SECONDARY.name, frontRaisePullover.getValue("upper-chest").role)
        val latPulldown = byId.getValue("2330").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, latPulldown.getValue("latissimus-dorsi").role)
        assertEquals(ExerciseRole.SECONDARY.name, latPulldown.getValue("teres-major").role)
        assertEquals(ExerciseRole.SECONDARY.name, latPulldown.getValue("rhomboid-major").role)
        val sideBend = byId.getValue("0002").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, sideBend.getValue("obliques").role)
        assertEquals(ExerciseRole.PRIMARY.name, sideBend.getValue("quadratus-lumborum").role)
        assertEquals(ExerciseRole.SECONDARY.name, sideBend.getValue("erector-spinae").role)
        val externalRotation = byId.getValue("0863").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, externalRotation.getValue("teres-minor").role)
        assertEquals(ExerciseRole.PRIMARY.name, externalRotation.getValue("infraspinatus").role)
        assertEquals(ExerciseRole.PRIMARY.name, externalRotation.getValue("rotator-cuff").role)
        val reverseFly = byId.getValue("0993").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, reverseFly.getValue("rear-deltoid").role)
        assertEquals(ExerciseRole.PRIMARY.name, reverseFly.getValue("rhomboid-major").role)
        assertEquals(ExerciseRole.PRIMARY.name, reverseFly.getValue("rhomboid-minor").role)
        assertTrue(reverseFly.getValue("rhomboid-minor").coefficient >= reverseFly.getValue("rhomboid-major").coefficient)
        val hipAbduction = byId.getValue("0710").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, hipAbduction.getValue("gluteus-minimus").role)
        // Correcciones de la auditoría externa: agarres neutro/invertido y sentadilla cossack.
        val neutralBench = byId.getValue("0352").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, neutralBench.getValue("lower-chest").role)
        assertEquals(ExerciseRole.PRIMARY.name, neutralBench.getValue("upper-chest").role)
        val reverseGripPress = byId.getValue("0048").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, reverseGripPress.getValue("upper-chest").role)
        val palmsInIncline = byId.getValue("1623").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, palmsInIncline.getValue("upper-chest").role)
        val cossack = byId.getValue("3643").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, cossack.getValue("adductors").role)
        val neckStretch = byId.getValue("1403").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, neckStretch.getValue("neck").role)
        val ankleCircles = byId.getValue("1368").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, ankleCircles.getValue("gastrocnemius").role)
        assertEquals(ExerciseRole.PRIMARY.name, ankleCircles.getValue("soleus").role)
        assertFalse(ankleCircles.containsKey("calves"))
        assertFalse(ankleCircles.containsKey("ankles"))
        val kneeCircles = byId.getValue("0257").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, kneeCircles.getValue("calves").role)
        assertFalse(kneeCircles.containsKey("knees"))
        val peronealsStretch = byId.getValue("1388").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, peronealsStretch.getValue("calves").role)
        assertFalse(peronealsStretch.containsKey("ankles"))
        val balanceBoard = byId.getValue("0020").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, balanceBoard.getValue("gluteus-medius").role)
        assertEquals(1.0, balanceBoard.getValue("gluteus-medius").coefficient, 0.0001)
        assertEquals(ExerciseRole.SECONDARY.name, balanceBoard.getValue("gastrocnemius").role)
        assertEquals(ExerciseRole.SECONDARY.name, balanceBoard.getValue("soleus").role)
        assertFalse(balanceBoard.containsKey("calves"))
        assertFalse(balanceBoard.containsKey("ankles"))
        assertFalse(balanceBoard.containsKey("knees"))
        val sideBendObliques = byId.getValue("0407").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, sideBendObliques.getValue("obliques").role)
        val calfRaise = byId.getValue("1379").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, calfRaise.getValue("soleus").role)
        assertEquals(ExerciseRole.SECONDARY.name, calfRaise.getValue("gastrocnemius").role)
        assertFalse(calfRaise.containsKey("calves"))
        assertFalse(calfRaise.containsKey("hamstring"))
        // Unidades ampliadas del extendido: cada una tiene énfasis primario representativo.
        val row = byId.getValue("0027").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, row.getValue("middle-trapezius").role)
        val rollout = byId.getValue("0084").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, rollout.getValue("transverse-abdominis").role)
        val scapulaPushUp = byId.getValue("3021").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, scapulaPushUp.getValue("pectoralis-minor").role)
        val hipAdduction = byId.getValue("0168").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, hipAdduction.getValue("gracilis").role)
        val hangingLegRaise = byId.getValue("0472").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, hangingLegRaise.getValue("sartorius").role)
        val sideAbduction = byId.getValue("0710").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, sideAbduction.getValue("tensor-fasciae-latae").role)
        val shrug = byId.getValue("0095").muscles.associateBy { it.muscleId }
        assertEquals(ExerciseRole.PRIMARY.name, shrug.getValue("levator-scapulae").role)
        // Infraspinatus acompaña a los ejercicios de espalda alta/manguito rotador.
        catalog.exercises
            .filter { !it.isStretch }
            .filter { exercise ->
                val ids = exercise.muscles.map { it.muscleId }
                ids.any { it in setOf("latissimus-dorsi", "teres-major", "teres-minor", "rotator-cuff") }
            }
            .forEach { exercise ->
                assertTrue(
                    "${exercise.id}: espalda alta/manguito sin infraspinatus",
                    exercise.muscles.any { it.muscleId == "infraspinatus" },
                )
            }
        // Excepción inglesa completada al no existir instrucciones en el dataset.
        val londonBridge = byId.getValue("0609").translations.getValue("en")
        assertTrue(londonBridge.steps.isNotEmpty())
        assertEquals("MACHINE_ASSISTED", londonBridge.source)
    }

    @Test
    fun allExercisesKeepDetailAndEffectiveSetSharesConsistent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = context.assets.open("catalog/catalog.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val catalog = json.decodeFromString(CatalogFile.serializer(), payload)
        catalog.exercises.forEach { exercise ->
            val muscles = exercise.muscles.map {
                ExerciseMuscleEntity(
                    exerciseId = exercise.id,
                    muscleId = it.muscleId,
                    role = ExerciseRole.valueOf(it.role),
                    coefficient = it.coefficient,
                )
            }
            val activationContext = ExerciseActivationContext(
                nameOriginal = exercise.nameOriginal,
                target = exercise.target,
                muscleGroup = exercise.muscleGroup,
                equipment = exercise.equipment,
                category = exercise.category,
                bodyPart = exercise.bodyPart,
            )
            val raw = MuscleActivationEngine.parts(activationContext, muscles)
            val display = MuscleActivationEngine.displayParts(activationContext, muscles)
            assertEquals(exercise.id + ": partes distintas en ficha y motor", raw.map { it.muscleId }.toSet(), display.map { it.muscleId }.toSet())
            val displayById = display.associateBy { it.muscleId }
            raw.groupBy { it.coarseMuscleId }.forEach { (group, rawGroup) ->
                val ratios = rawGroup.map { part ->
                    displayById.getValue(part.muscleId).stimulus / part.stimulus
                }
                ratios.forEach { ratio ->
                    assertEquals(
                        "${exercise.id}/$group: la ficha y las series efectivas deben usar el mismo reparto",
                        ratios.first(),
                        ratio,
                        0.0001,
                    )
                }
            }
            val ids = muscles.map { it.muscleId }.toSet()
            val regional = mapOf(
                "chest" to listOf("upper-chest", "lower-chest"),
                "abs" to listOf("upper-abs", "lower-abs"),
                "quadriceps" to listOf("central-quad", "inner-quad", "outer-quad"),
            )
            regional.forEach { (group, parts) ->
                if (group !in ids && ids.count { it in parts } == 1) {
                    val missing = parts.filter { it !in raw.map { part -> part.muscleId } }
                    assertTrue(
                        "${exercise.id}/$group: una sola subparte debe repartirse como el grupo (${missing.joinToString()})",
                        missing.isEmpty(),
                    )
                }
            }
        }
    }

    private fun coarseGroup(muscleId: String): String = when (muscleId) {
        in MuscleActivationEngine.SUBPART_GROUPS -> muscleId
        else -> MuscleActivationEngine.SUBPART_PARENT[muscleId] ?: muscleId
    }
}
