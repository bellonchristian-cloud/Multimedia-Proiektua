package eus.christian.myapplication.feature.recovery

import eus.christian.myapplication.domain.model.MuscleRecovery

/**
 * Equivalencias visuales para músculos nuevos sin trazado propio en MuscleMap.
 *
 * Reutilizan una zona ya dibujada del mapa (sin inventar geometría): el estímulo
 * de la unidad nueva se suma a esa zona y su recuperación se combina tomando la
 * más fatigada, de modo que el mapa sigue mostrando la fatiga real sin diluir la
 * del músculo principal.
 */
object MuscleMapZones {
    val zoneByMuscle: Map<String, String> = mapOf(
        // Nuevas unidades del extendido sin trazado propio.
        "pectoralis-minor" to "upper-chest",
        "transverse-abdominis" to "lower-abs",
        "gracilis" to "adductors",
        "sartorius" to "inner-quad",
        "tensor-fasciae-latae" to "outer-quad",
        "levator-scapulae" to "upper-trapezius",
        // Unidades históricas que no tenían trazado propio en el mapa.
        "brachialis" to "biceps-long-head",
        "coracobrachialis" to "biceps-short-head",
        "rhomboid-major" to "lower-trapezius",
        "rhomboid-minor" to "middle-trapezius",
        "rotator-cuff" to "teres-minor",
        "gluteus-minimus" to "gluteus-medius",
        "multifidus" to "erector-spinae",
        "psoas-major" to "quadratus-lumborum",
    )

    private val musclesByZone: Map<String, List<String>> =
        zoneByMuscle.entries.groupBy({ it.value }, { it.key })

    fun zoneFor(muscleId: String): String = zoneByMuscle[muscleId] ?: muscleId

    fun musclesInZone(zone: String): List<String> = musclesByZone[zone].orEmpty()

    /** Suma el estímulo de las unidades mapeadas a la zona visual existente. */
    fun mergeStimulus(values: Map<String, Double>): Map<String, Double> {
        if (values.isEmpty()) return emptyMap()
        val result = values.toMutableMap()
        zoneByMuscle.forEach { (muscleId, zone) ->
            val value = result.remove(muscleId) ?: return@forEach
            if (value != 0.0) {
                result[zone] = (result[zone] ?: 0.0) + value
            }
        }
        return result
    }

    /**
     * Recuperación visual de una zona: incluye las unidades mapeadas a ella y
     * conserva la peor recuperación para no ocultar fatiga nueva.
     */
    fun mergedRecovery(zone: String, recovery: Map<String, MuscleRecovery>): MuscleRecovery? {
        val states = (listOf(zone) + musclesInZone(zone)).mapNotNull { recovery[it] }
        if (states.isEmpty()) return recovery[zone]
        val worst = states.minByOrNull { it.recoveryPercent } ?: return recovery[zone]
        return worst.copy(
            muscleId = zone,
            lastTrainedAt = states.mapNotNull { it.lastTrainedAt }.maxOrNull(),
        )
    }
}
