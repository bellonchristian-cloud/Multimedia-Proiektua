package eus.christian.myapplication.feature.exercises

import eus.christian.myapplication.R

/** Áreas generales para agrupar los grupos musculares del filtro de biblioteca. */
enum class LibraryMuscleArea(val id: String, val labelRes: Int) {
    FRONT_LEG("front-leg", R.string.library_area_front_leg),
    REAR_LEG("rear-leg", R.string.library_area_rear_leg),
    CHEST("chest", R.string.library_area_chest),
    CORE("core", R.string.library_area_core),
    BACK("back", R.string.library_area_back),
    ARM("arm", R.string.library_area_arm),
    SHOULDER("shoulder", R.string.library_area_shoulder),
    NECK("neck", R.string.library_area_neck),
}

data class LibraryMuscleAreaGroup(
    val area: LibraryMuscleArea,
    val groupIds: List<String>,
)

val libraryMuscleAreaGroups: List<LibraryMuscleAreaGroup> = listOf(
    LibraryMuscleAreaGroup(
        LibraryMuscleArea.FRONT_LEG,
        listOf("quadriceps", "sartorius", "tensor-fasciae-latae", "adductors", "gracilis", "tibialis"),
    ),
    LibraryMuscleAreaGroup(
        LibraryMuscleArea.REAR_LEG,
        listOf("hamstring", "gluteal", "calves"),
    ),
    LibraryMuscleAreaGroup(
        LibraryMuscleArea.CHEST,
        listOf("chest"),
    ),
    LibraryMuscleAreaGroup(
        LibraryMuscleArea.CORE,
        listOf("abs", "obliques", "serratus", "hip-flexors"),
    ),
    LibraryMuscleAreaGroup(
        LibraryMuscleArea.BACK,
        listOf("upper-back", "lower-back", "trapezius", "rhomboids"),
    ),
    LibraryMuscleAreaGroup(
        LibraryMuscleArea.ARM,
        listOf("biceps", "triceps", "forearm"),
    ),
    LibraryMuscleAreaGroup(
        LibraryMuscleArea.SHOULDER,
        listOf("deltoids", "rotator-cuff"),
    ),
    LibraryMuscleAreaGroup(
        LibraryMuscleArea.NECK,
        listOf("neck", "levator-scapulae"),
    ),
)

val libraryMuscleAreaByGroup: Map<String, LibraryMuscleArea> =
    libraryMuscleAreaGroups.flatMap { group ->
        group.groupIds.map { it to group.area }
    }.toMap()

fun libraryMuscleAreaFor(muscleGroupId: String): LibraryMuscleArea? =
    libraryMuscleAreaByGroup[muscleGroupId]
