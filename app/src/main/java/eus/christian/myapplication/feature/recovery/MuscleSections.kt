package eus.christian.myapplication.feature.recovery

data class MuscleListSection(
    val id: String,
    val partIds: List<String> = emptyList(),
) {
    val hasParts: Boolean get() = partIds.isNotEmpty()
    val allMuscleIds: List<String> get() = listOf(id) + partIds
}

val muscleListSections = listOf(
    MuscleListSection("chest", listOf("upper-chest", "lower-chest")),
    MuscleListSection("upper-back", listOf("latissimus-dorsi", "teres-major")),
    MuscleListSection(
        "lower-back",
        listOf("erector-spinae", "quadratus-lumborum", "multifidus", "psoas-major"),
    ),
    MuscleListSection("trapezius", listOf("upper-trapezius", "lower-trapezius")),
    MuscleListSection("rhomboids", listOf("rhomboid-major", "rhomboid-minor")),
    MuscleListSection("rotator-cuff", listOf("teres-minor")),
    MuscleListSection("serratus"),
    MuscleListSection("deltoids", listOf("front-deltoid", "lateral-deltoid", "rear-deltoid")),
    MuscleListSection(
        "biceps",
        listOf("biceps-long-head", "biceps-short-head", "brachialis", "coracobrachialis"),
    ),
    MuscleListSection("triceps", listOf("triceps-long-head", "triceps-lateral-head", "triceps-medial-head")),
    MuscleListSection("forearm", listOf("forearm-anterior", "forearm-posterior", "forearm-lateral")),
    MuscleListSection("abs", listOf("upper-abs", "lower-abs")),
    MuscleListSection("obliques"),
    MuscleListSection("hip-flexors"),
    MuscleListSection("quadriceps", listOf("central-quad", "inner-quad", "outer-quad")),
    MuscleListSection(
        "hamstring",
        listOf(
            "semitendinosus", "semimembranosus",
            "biceps-femoris-long-head", "biceps-femoris-short-head",
        ),
    ),
    MuscleListSection("gluteal", listOf("gluteus-maximus", "gluteus-medius", "gluteus-minimus")),
    MuscleListSection("adductors"),
    MuscleListSection("calves"),
    MuscleListSection("tibialis"),
    MuscleListSection("ankles"),
    MuscleListSection("knees"),
    MuscleListSection("neck"),
)

val muscleSectionByMuscle: Map<String, String> =
    muscleListSections.flatMap { section -> section.allMuscleIds.map { it to section.id } }.toMap()
