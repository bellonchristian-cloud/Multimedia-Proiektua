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
    MuscleListSection("upper-back"),
    MuscleListSection("lower-back"),
    MuscleListSection("trapezius", listOf("upper-trapezius", "lower-trapezius")),
    MuscleListSection("rhomboids"),
    MuscleListSection("rotator-cuff"),
    MuscleListSection("serratus"),
    MuscleListSection("deltoids", listOf("front-deltoid", "lateral-deltoid", "rear-deltoid")),
    MuscleListSection("biceps"),
    MuscleListSection("triceps"),
    MuscleListSection("forearm"),
    MuscleListSection("abs", listOf("upper-abs", "lower-abs")),
    MuscleListSection("obliques"),
    MuscleListSection("hip-flexors"),
    MuscleListSection("quadriceps", listOf("central-quad", "inner-quad", "outer-quad")),
    MuscleListSection("hamstring"),
    MuscleListSection("gluteal"),
    MuscleListSection("adductors"),
    MuscleListSection("calves"),
    MuscleListSection("tibialis"),
    MuscleListSection("feet"),
    MuscleListSection("ankles"),
    MuscleListSection("knees"),
    MuscleListSection("neck"),
)

val muscleSectionByMuscle: Map<String, String> =
    muscleListSections.flatMap { section -> section.allMuscleIds.map { it to section.id } }.toMap()
