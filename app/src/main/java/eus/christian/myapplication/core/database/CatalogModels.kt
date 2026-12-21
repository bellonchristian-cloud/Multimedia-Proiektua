package eus.christian.myapplication.core.database

import kotlinx.serialization.Serializable

@Serializable
data class CatalogFile(
    val schemaVersion: Int = 1,
    val catalogVersion: Int = 1,
    val generatedAt: String = "",
    val exercises: List<CatalogExercise> = emptyList(),
)

@Serializable
data class CatalogExercise(
    val id: String,
    val nameOriginal: String,
    val category: String,
    val bodyPart: String,
    val equipment: String,
    val target: String,
    val muscleGroup: String? = null,
    val secondaryMuscles: List<String> = emptyList(),
    val isCardio: Boolean = false,
    val isStretch: Boolean = false,
    val isIsometric: Boolean = false,
    val imageAsset: String = "",
    val gifAsset: String = "",
    val mediaId: String? = null,
    val attribution: String = "",
    val muscles: List<CatalogMuscle> = emptyList(),
    val translations: Map<String, CatalogTranslation> = emptyMap(),
)

@Serializable
data class CatalogMuscle(
    val muscleId: String,
    val role: String = "PRIMARY",
    val coefficient: Double = 1.0,
)

@Serializable
data class CatalogTranslation(
    val name: String,
    val instructions: String = "",
    val steps: List<String> = emptyList(),
    val source: String = "DATASET",
)
