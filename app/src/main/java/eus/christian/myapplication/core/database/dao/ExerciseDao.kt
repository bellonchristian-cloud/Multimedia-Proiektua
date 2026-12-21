package eus.christian.myapplication.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.database.entity.ExerciseTranslationEntity

data class ExerciseDisplayRow(
    @Embedded val exercise: ExerciseEntity,
    val displayName: String?,
    val primaryMuscleId: String? = null,
)

data class ExerciseBasic(
    val id: String,
    val nameOriginal: String,
)

data class CatalogCounts(
    val exerciseCount: Int,
    val translationCount: Int,
    val muscleMappingCount: Int,
)

data class ExerciseNameRow(
    val exerciseId: String,
    val name: String,
)

@Dao
interface ExerciseDao {
    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM exercise_translations WHERE lang = :lang")
    suspend fun translationCount(lang: String): Int

    @Query("SELECT COUNT(*) FROM exercise_muscles")
    suspend fun muscleMappingCount(): Int

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<ExerciseEntity>

    @Query(
        """
        SELECT e.id AS exerciseId,
               COALESCE(
                   (SELECT t.name FROM exercise_translations t
                    WHERE t.exerciseId = e.id AND t.lang = :lang LIMIT 1),
                   (SELECT t.name FROM exercise_translations t
                    WHERE t.exerciseId = e.id AND t.lang = 'es' LIMIT 1),
                   e.nameOriginal
               ) AS name
        FROM exercises e
        WHERE e.id IN (:exerciseIds)
        """,
    )
    suspend fun getLocalizedNames(exerciseIds: List<String>, lang: String): List<ExerciseNameRow>

    @Query(
        """
        SELECT COALESCE(
            (SELECT t.name FROM exercise_translations t
             WHERE t.exerciseId = e.id AND t.lang = :lang LIMIT 1),
            (SELECT t.name FROM exercise_translations t
             WHERE t.exerciseId = e.id AND t.lang = 'es' LIMIT 1),
            e.nameOriginal
        )
        FROM exercises e
        WHERE e.id = :exerciseId
        """,
    )
    suspend fun getLocalizedName(exerciseId: String, lang: String): String?

    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM exercises) AS exerciseCount,
            (SELECT COUNT(*) FROM exercise_translations WHERE lang = :lang) AS translationCount,
            (SELECT COUNT(*) FROM exercise_muscles) AS muscleMappingCount
        """,
    )
    suspend fun getCatalogCounts(lang: String): CatalogCounts

    @Query("SELECT id, nameOriginal FROM exercises")
    suspend fun getAllBasic(): List<ExerciseBasic>

    @Query(
        """
        SELECT e.*, t.name AS displayName,
               (SELECT em.muscleId FROM exercise_muscles em
                WHERE em.exerciseId = e.id AND em.role = 'PRIMARY'
                ORDER BY em.muscleId LIMIT 1) AS primaryMuscleId
        FROM exercises e
        LEFT JOIN exercise_translations t ON t.exerciseId = e.id AND t.lang = :lang
        ORDER BY COALESCE(t.name, e.nameOriginal)
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getDisplayPage(lang: String, limit: Int, offset: Int): List<ExerciseDisplayRow>

    @Query(
        """
        SELECT e.*, t.name AS displayName, NULL AS primaryMuscleId
        FROM exercises e
        LEFT JOIN exercise_translations t ON t.exerciseId = e.id AND t.lang = :lang
        ORDER BY COALESCE(t.name, e.nameOriginal)
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getLibraryPage(lang: String, limit: Int, offset: Int): List<ExerciseDisplayRow>

    @Query(
        """
        SELECT e.*, t.name AS displayName,
               (SELECT em.muscleId FROM exercise_muscles em
                WHERE em.exerciseId = e.id AND em.role = 'PRIMARY'
                ORDER BY em.muscleId LIMIT 1) AS primaryMuscleId
        FROM exercises e
        LEFT JOIN exercise_translations t ON t.exerciseId = e.id AND t.lang = :lang
        WHERE :query = ''
           OR e.nameOriginal LIKE '%' || :query || '%' COLLATE NOCASE
           OR t.searchName LIKE '%' || :query || '%'
        ORDER BY COALESCE(t.name, e.nameOriginal)
        LIMIT :limit
        """,
    )
    suspend fun search(query: String, lang: String, limit: Int): List<ExerciseDisplayRow>

    @Query("SELECT * FROM exercise_translations WHERE exerciseId = :exerciseId")
    suspend fun getTranslations(exerciseId: String): List<ExerciseTranslationEntity>

    @Query("SELECT * FROM exercise_translations WHERE exerciseId IN (:exerciseIds)")
    suspend fun getTranslationsFor(exerciseIds: List<String>): List<ExerciseTranslationEntity>

    @Query("SELECT * FROM exercise_muscles WHERE exerciseId = :exerciseId")
    suspend fun getMuscles(exerciseId: String): List<ExerciseMuscleEntity>

    @Query("SELECT * FROM exercise_muscles WHERE exerciseId IN (:exerciseIds)")
    suspend fun getMusclesForExercises(exerciseIds: List<String>): List<ExerciseMuscleEntity>

    @Query("SELECT * FROM exercise_muscles")
    suspend fun getAllMuscles(): List<ExerciseMuscleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(exercises: List<ExerciseEntity>)

    @Update
    suspend fun updateAll(exercises: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(exercises: List<ExerciseEntity>)

    @Query("SELECT COALESCE(MIN(catalogVersion), 0) FROM exercises")
    suspend fun getStoredCatalogVersion(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTranslations(translations: List<ExerciseTranslationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMuscles(muscles: List<ExerciseMuscleEntity>)

    @Query("DELETE FROM exercise_muscles")
    suspend fun deleteAllMuscles()

    @Query(
        """
        DELETE FROM exercises
        WHERE id IN (
            '5209', '5211', '5243', '5290', '5316', '5317', '5318', '5334',
            '5337', '5338', '5340', '5344', '5443', '5445', '5459', '5464',
            '5510', '5533', '5534', '5535', '5536', '5547'
        )
          AND id NOT IN (SELECT exerciseId FROM plan_exercises)
          AND id NOT IN (SELECT exerciseId FROM session_exercises)
        """,
    )
    suspend fun deleteRetiredNoMediaExercises()
}
