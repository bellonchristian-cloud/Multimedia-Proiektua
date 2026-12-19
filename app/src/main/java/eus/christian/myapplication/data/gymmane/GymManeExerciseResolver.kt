package eus.christian.myapplication.data.gymmane

import eus.christian.myapplication.core.database.dao.ExerciseBasic
import eus.christian.myapplication.core.util.TextNormalizer

internal class GymManeExerciseResolver(
    exercises: List<ExerciseBasic>,
    private val gymManeNames: Map<String, String>,
) {
    private val catalogById: Map<String, String> = exercises.associate { it.id to it.nameOriginal }
    private val catalogByNormalized: Map<String, String> = buildMap {
        exercises.forEach { item ->
            val key = TextNormalizer.normalize(item.nameOriginal)
            if (key.isNotBlank()) put(key, item.id)
        }
    }

    // Nombres de GymMane que no coinciden literalmente con el catálogo de la app.
    private val aliases: Map<String, String> = mapOf(
        "barbell bench press" to "0025",
        "dumbbell incline bench press" to "0314",
        "cable crossover" to "0155",
        "seated dumbbell shoulder press" to "0405",
        "cable pushdown" to "0201",
        "cable overhead triceps extension rope attachment" to "0194",
        "cable lateral raise" to "0178",
        "barbell bent over row" to "0027",
        "barbell deadlift" to "0032",
        "wide grip lat pulldown" to "0198",
        "straight arm pulldown" to "0238",
        "cable curl" to "0868",
        "single arm cable curl" to "0190",
        "face pull" to "0203",
        "ring face pull" to "0233",
        "cable shrug" to "0220",
        "barbell shrug" to "0095",
        "barbell full squat" to "0043",
        "leg extension" to "0585",
        "lying leg curl" to "0586",
        "barbell standing calf raise" to "1372",
        "cable kneeling crunch" to "0175",
        "barbell wrist curl" to "0126",
        "barbell reverse wrist curl" to "0082",
    ).mapKeys { TextNormalizer.normalize(it.key) }

    fun catalogName(id: String): String? = catalogById[id]

    fun resolveName(name: String?): String? {
        val key = name?.let { TextNormalizer.normalize(it) }.orEmpty()
        if (key.isBlank()) return null
        val candidate = aliases[key] ?: catalogByNormalized[key] ?: return null
        return candidate.takeIf { catalogById.containsKey(it) }
    }

    /** Devuelve (idCatálogo, nombreOriginalCatálogo) a partir del id/nombre de GymMane. */
    fun resolve(id: String?, name: String?): Pair<String, String>? {
        resolveName(name)?.let { catalogId ->
            return catalogId to (catalogById[catalogId] ?: name.orEmpty())
        }
        val mappedName = id?.let { gymManeNames[it] }
        resolveName(mappedName)?.let { catalogId ->
            return catalogId to (catalogById[catalogId] ?: mappedName.orEmpty())
        }
        return null
    }
}
