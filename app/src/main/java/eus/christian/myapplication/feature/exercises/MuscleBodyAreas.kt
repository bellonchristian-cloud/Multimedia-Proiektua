package eus.christian.myapplication.feature.exercises

import eus.christian.myapplication.R
import eus.christian.myapplication.feature.recovery.muscleSectionByMuscle

enum class MuscleBodyArea(val id: String, val labelRes: Int) {
    CHEST("chest", R.string.muscle_area_chest),
    BACK("back", R.string.muscle_area_back),
    SHOULDERS("shoulders", R.string.muscle_area_shoulders),
    ARMS("arms", R.string.muscle_area_arms),
    CORE("core", R.string.muscle_area_core),
    LEGS("legs", R.string.muscle_area_legs),
    NECK("neck", R.string.muscle_area_neck),
    OTHER("other", R.string.muscle_area_other),
}

data class ExerciseMuscleAreaUi(
    val area: MuscleBodyArea,
    val groups: List<ExerciseMuscleGroupUi>,
)

private val areaByMuscleGroup: Map<String, MuscleBodyArea> = mapOf(
    // Pecho
    "chest" to MuscleBodyArea.CHEST,
    "pectoralis-minor" to MuscleBodyArea.CHEST,
    "serratus" to MuscleBodyArea.CHEST,
    // Espalda
    "upper-back" to MuscleBodyArea.BACK,
    "infraspinatus" to MuscleBodyArea.BACK,
    "lower-back" to MuscleBodyArea.BACK,
    "trapezius" to MuscleBodyArea.BACK,
    "rhomboids" to MuscleBodyArea.BACK,
    // Hombros
    "deltoids" to MuscleBodyArea.SHOULDERS,
    "rotator-cuff" to MuscleBodyArea.SHOULDERS,
    // Brazos
    "biceps" to MuscleBodyArea.ARMS,
    "triceps" to MuscleBodyArea.ARMS,
    "forearm" to MuscleBodyArea.ARMS,
    // Core
    "abs" to MuscleBodyArea.CORE,
    "obliques" to MuscleBodyArea.CORE,
    "hip-flexors" to MuscleBodyArea.CORE,
    "transverse-abdominis" to MuscleBodyArea.CORE,
    // Piernas y glúteos
    "quadriceps" to MuscleBodyArea.LEGS,
    "hamstring" to MuscleBodyArea.LEGS,
    "gluteal" to MuscleBodyArea.LEGS,
    "adductors" to MuscleBodyArea.LEGS,
    "gracilis" to MuscleBodyArea.LEGS,
    "sartorius" to MuscleBodyArea.LEGS,
    "tensor-fasciae-latae" to MuscleBodyArea.LEGS,
    "calves" to MuscleBodyArea.LEGS,
    "tibialis" to MuscleBodyArea.LEGS,
    // Cuello
    "neck" to MuscleBodyArea.NECK,
    "levator-scapulae" to MuscleBodyArea.NECK,
)

fun bodyAreaFor(muscleId: String): MuscleBodyArea =
    areaByMuscleGroup[muscleId]
        ?: muscleSectionByMuscle[muscleId]?.let { areaByMuscleGroup[it] }
        ?: MuscleBodyArea.OTHER

/**
 * Agrupa los grupos musculares del ejercicio por área corporal conservando el
 * orden de dominancia de entrada (primero el área con el grupo más dominante).
 */
fun groupMuscleAreas(groups: List<ExerciseMuscleGroupUi>): List<ExerciseMuscleAreaUi> {
    val byArea = LinkedHashMap<MuscleBodyArea, MutableList<ExerciseMuscleGroupUi>>()
    groups.forEach { group ->
        byArea.getOrPut(bodyAreaFor(group.groupId)) { mutableListOf() }.add(group)
    }
    return byArea.map { (area, items) -> ExerciseMuscleAreaUi(area = area, groups = items) }
}
