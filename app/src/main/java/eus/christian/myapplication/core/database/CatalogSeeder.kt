package eus.christian.myapplication.core.database

import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.database.entity.ExerciseTranslationEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.TextNormalizer
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.TranslationSource
import java.io.BufferedReader
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

sealed interface CatalogSeedResult {
    data class Ready(
        val exerciseCount: Int,
        val translationCount: Int,
        val muscleMappingCount: Int,
        val catalogVersion: Int,
    ) : CatalogSeedResult

    data class Error(val message: String) : CatalogSeedResult
}

@Singleton
class CatalogSeeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val preferences: AppPreferences,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val stringListSerializer = ListSerializer(String.serializer())

    private val catalogVersionRegex = Regex("\"catalogVersion\"\\s*:\\s*(\\d+)")

    private fun readBundledCatalogVersion(): Int = runCatching {
        context.assets.open("catalog/catalog.json").bufferedReader(Charsets.UTF_8).use { reader ->
            val header = CharArray(4096)
            val count = reader.read(header)
            if (count <= 0) return@use 1
            catalogVersionRegex.find(String(header, 0, count))?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
        }
    }.getOrDefault(1)

    suspend fun ensureSeeded(): CatalogSeedResult = withContext(Dispatchers.IO) {
        runCatching {
            val storedVersion = preferences.catalogVersion.first()
            val dao = database.exerciseDao()
            val counts = dao.getCatalogCounts("es")
            val bundledVersion = readBundledCatalogVersion()
            val databaseVersion = if (counts.exerciseCount > 0) dao.getStoredCatalogVersion() else 0
            if (
                counts.exerciseCount > 0 &&
                storedVersion >= bundledVersion &&
                databaseVersion >= bundledVersion
            ) {
                return@runCatching CatalogSeedResult.Ready(
                    exerciseCount = counts.exerciseCount,
                    translationCount = counts.translationCount,
                    muscleMappingCount = counts.muscleMappingCount,
                    catalogVersion = maxOf(storedVersion, databaseVersion),
                )
            }

            val catalog = readCatalog()
            val exercises = catalog.exercises.map { item ->
                ExerciseEntity(
                    id = item.id,
                    nameOriginal = item.nameOriginal,
                    category = item.category,
                    bodyPart = item.bodyPart,
                    equipment = item.equipment,
                    target = item.target,
                    muscleGroup = item.muscleGroup,
                    secondaryMusclesJson = json.encodeToString(
                        stringListSerializer,
                        item.secondaryMuscles,
                    ),
                    isCardio = item.isCardio,
                    isStretch = item.isStretch,
                    isIsometric = item.isIsometric,
                    imageAsset = item.imageAsset,
                    gifAsset = item.gifAsset,
                    mediaId = item.mediaId,
                    attribution = item.attribution,
                    catalogVersion = catalog.catalogVersion,
                )
            }
            val translations = catalog.exercises.flatMap { item ->
                item.translations.map { (lang, translation) ->
                    ExerciseTranslationEntity(
                        exerciseId = item.id,
                        lang = lang,
                        name = translation.name,
                        searchName = TextNormalizer.normalize(translation.name),
                        instructions = if (translation.steps.isEmpty()) translation.instructions else "",
                        instructionStepsJson = json.encodeToString(
                            stringListSerializer,
                            translation.steps,
                        ),
                        source = runCatching { TranslationSource.valueOf(translation.source) }
                            .getOrDefault(TranslationSource.FALLBACK),
                    )
                }
            }
            val muscles = catalog.exercises.flatMap { item ->
                item.muscles.map { mapping ->
                    ExerciseMuscleEntity(
                        exerciseId = item.id,
                        muscleId = mapping.muscleId,
                        role = runCatching { ExerciseRole.valueOf(mapping.role) }
                            .getOrDefault(ExerciseRole.SECONDARY),
                        coefficient = mapping.coefficient,
                    )
                }
            }

            database.withTransaction {
                // UPDATE + INSERT IGNORE en lugar de REPLACE: REPLACE borraría la fila de
                // `exercises` y violaría las FK RESTRICT de planes/sesiones (o cascadearía PRs).
                dao.updateAll(exercises)
                dao.insertMissing(exercises)
                // Katalogotik kendutako irudirik gabeko ariketak garbitu (plans/sessionetan erabiliak ez badira).
                dao.deleteRetiredNoMediaExercises()
                translations.chunked(500).forEach { dao.upsertTranslations(it) }
                dao.deleteAllMuscles()
                muscles.chunked(500).forEach { dao.upsertMuscles(it) }
                database.recoveryDao().deleteRetiredCheckins()
                database.recoveryDao().deleteRetiredCalibrations()
                database.recoveryDao().deleteRetiredCalibrationEvents()
            }
            preferences.setCatalogVersion(catalog.catalogVersion)

            CatalogSeedResult.Ready(
                exerciseCount = exercises.size,
                translationCount = translations.size,
                muscleMappingCount = muscles.size,
                catalogVersion = catalog.catalogVersion,
            )
        }.getOrElse { error ->
            CatalogSeedResult.Error(error.message ?: "No se pudo cargar el catálogo")
        }
    }

    private fun readCatalog(): CatalogFile {
        val stream = context.assets.open("catalog/catalog.json")
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            json.decodeFromString(CatalogFile.serializer(), reader.readText())
        }
    }
}
