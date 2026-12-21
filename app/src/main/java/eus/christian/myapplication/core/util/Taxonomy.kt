package eus.christian.myapplication.core.util

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class TaxonomyFile(
    val categories: Map<String, String> = emptyMap(),
    val equipment: Map<String, String> = emptyMap(),
)

@Serializable
private data class MusclesFile(
    val base: List<String> = emptyList(),
    val subGroups: List<String> = emptyList(),
    val all: List<String> = emptyList(),
    val names: Map<String, Map<String, String>> = emptyMap(),
)

@Singleton
class Taxonomy @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache: Map<String, TaxonomyFile> by lazy {
        mapOf(
            "es" to loadTaxonomy("i18n/taxonomy_es.json"),
            "eu" to loadTaxonomy("i18n/taxonomy_eu.json"),
            "en" to loadTaxonomy("i18n/taxonomy_en.json"),
        )
    }
    private val muscles: MusclesFile by lazy {
        runCatching {
            context.assets.open("muscles/muscles.json").bufferedReader(Charsets.UTF_8).use { reader ->
                json.decodeFromString(MusclesFile.serializer(), reader.readText())
            }
        }.getOrDefault(MusclesFile())
    }

    private fun loadTaxonomy(path: String): TaxonomyFile =
        runCatching {
            context.assets.open(path).bufferedReader(Charsets.UTF_8).use { reader ->
                json.decodeFromString(TaxonomyFile.serializer(), reader.readText())
            }
        }.getOrDefault(TaxonomyFile())

    val allMuscleIds: List<String>
        get() = muscles.all.ifEmpty {
            listOf(
                "abs", "biceps", "calves", "chest", "deltoids", "forearm", "gluteal",
                "hamstring", "lower-back", "obliques", "quadriceps",
                "tibialis", "trapezius", "triceps", "upper-back", "rotator-cuff", "serratus",
                "rhomboids", "adductors", "neck", "hip-flexors", "upper-chest",
                "lower-chest", "inner-quad", "outer-quad", "central-quad", "upper-abs", "lower-abs",
                "front-deltoid", "rear-deltoid", "lateral-deltoid", "upper-trapezius",
                "middle-trapezius", "lower-trapezius", "gastrocnemius", "soleus",
                "semitendinosus", "semimembranosus", "biceps-femoris-long-head", "biceps-femoris-short-head",
                "biceps-long-head", "biceps-short-head", "brachialis", "coracobrachialis",
                "triceps-long-head", "triceps-lateral-head", "triceps-medial-head",
                "forearm-anterior", "forearm-posterior", "forearm-lateral",
                "gluteus-maximus", "gluteus-medius", "gluteus-minimus",
                "gracilis", "sartorius", "tensor-fasciae-latae", "levator-scapulae",
                "pectoralis-minor", "transverse-abdominis", "infraspinatus",
            )
        }

    private fun langOrEs(lang: String): String = when (lang) {
        "eu" -> "eu"
        "en" -> "en"
        else -> "es"
    }

    fun categoryLabel(key: String, lang: String): String =
        cache[langOrEs(lang)]?.categories?.get(key) ?: key

    fun equipmentLabel(key: String, lang: String): String =
        cache[langOrEs(lang)]?.equipment?.get(key) ?: key

    fun muscleLabel(muscleId: String, lang: String): String =
        muscles.names[langOrEs(lang)]?.get(muscleId) ?: muscleId

    fun targetLabel(rawTarget: String, lang: String): String = when (rawTarget.trim().lowercase()) {
        "cardiovascular system" -> when (langOrEs(lang)) {
            "eu" -> "Kardiobaskularra"
            "en" -> "Cardiovascular"
            else -> "Cardiovascular"
        }
        else -> rawTarget
    }
}
