package eus.christian.myapplication.data.gymmane

import kotlinx.serialization.Serializable

@Serializable
internal data class GymManeBackup(
    val profile: GymManeProfile? = null,
    val units: String? = null,
    val routines: List<GymManeRoutine> = emptyList(),
    val weeklyPlan: Map<String, String> = emptyMap(),
    val rotation: Boolean = false,
    val rotationIds: List<String> = emptyList(),
    val rotationNext: String? = null,
    val sessions: List<GymManeSession> = emptyList(),
    val bodyweight: List<GymManeBodyWeight> = emptyList(),
    val steps: GymManeSteps? = null,
)

@Serializable
internal data class GymManeProfile(
    val name: String? = null,
    val sex: String? = null,
    val age: Int? = null,
    val born: Int? = null,
    val h: Double? = null,
    val w: Double? = null,
)

@Serializable
internal data class GymManeRoutine(
    val id: String = "",
    val n: String = "",
    val ex: List<String> = emptyList(),
    val s: Map<String, Int> = emptyMap(),
    val g: String? = null,
    val k: Int? = null,
    val c: List<String> = emptyList(),
)

@Serializable
internal data class GymManeSession(
    val d: String? = null,
    val dur: Int? = null,
    val ex: List<GymManeSessionExercise> = emptyList(),
    val r: String? = null,
    val n: String? = null,
)

@Serializable
internal data class GymManeSessionExercise(
    val id: String? = null,
    val n: String? = null,
    val p: String? = null,
    val s: List<GymManeSet> = emptyList(),
)

@Serializable
internal data class GymManeSet(
    val r: Int? = null,
    val w: Double? = null,
    val k: Int? = null,
    val rl: Int? = null,
    val rr: Int? = null,
    val note: String? = null,
)

@Serializable
internal data class GymManeBodyWeight(
    val d: String? = null,
    val kg: Double? = null,
    val w: Double? = null,
)

@Serializable
internal data class GymManeSteps(
    val on: Boolean? = null,
    val goal: Int? = null,
    val days: Map<String, Int> = emptyMap(),
)
