package eus.christian.myapplication.feature.recovery

import eus.christian.myapplication.R

data class MuscleListSection(
    val id: String,
    val titleRes: Int,
    val muscleIds: List<String>,
)

val muscleListSections = listOf(
    MuscleListSection(
        id = "chest",
        titleRes = R.string.recovery_group_chest,
        muscleIds = listOf("chest", "upper-chest", "lower-chest"),
    ),
    MuscleListSection(
        id = "back",
        titleRes = R.string.recovery_group_back,
        muscleIds = listOf(
            "upper-back", "lower-back", "trapezius", "upper-trapezius", "lower-trapezius",
            "rhomboids", "rotator-cuff", "serratus",
        ),
    ),
    MuscleListSection(
        id = "shoulders",
        titleRes = R.string.recovery_group_shoulders,
        muscleIds = listOf("deltoids", "front-deltoid", "lateral-deltoid", "rear-deltoid"),
    ),
    MuscleListSection(
        id = "arms",
        titleRes = R.string.recovery_group_arms,
        muscleIds = listOf("biceps", "triceps", "forearm", "hands"),
    ),
    MuscleListSection(
        id = "core",
        titleRes = R.string.recovery_group_core,
        muscleIds = listOf("abs", "upper-abs", "lower-abs", "obliques", "hip-flexors"),
    ),
    MuscleListSection(
        id = "legs",
        titleRes = R.string.recovery_group_legs,
        muscleIds = listOf(
            "quadriceps", "central-quad", "inner-quad", "outer-quad", "hamstring", "gluteal",
            "adductors", "calves", "tibialis", "ankles", "feet", "knees",
        ),
    ),
    MuscleListSection(
        id = "neck",
        titleRes = R.string.recovery_group_neck,
        muscleIds = listOf("neck"),
    ),
)

val muscleSectionByMuscle: Map<String, String> =
    muscleListSections.flatMap { section -> section.muscleIds.map { it to section.id } }.toMap()
