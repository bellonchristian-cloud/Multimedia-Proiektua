package eus.christian.myapplication.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import eus.christian.myapplication.core.database.entity.AchievementStateEntity
import eus.christian.myapplication.core.database.entity.PrRecordEntity
import eus.christian.myapplication.domain.model.PrType
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPr(record: PrRecordEntity)

    @Query("SELECT * FROM pr_records WHERE exerciseId = :exerciseId ORDER BY achievedAt DESC")
    suspend fun getPrsForExercise(exerciseId: String): List<PrRecordEntity>

    @Query("SELECT * FROM pr_records WHERE type = :type ORDER BY value DESC")
    suspend fun getTopPrs(type: PrType): List<PrRecordEntity>

    @Query("SELECT * FROM pr_records ORDER BY achievedAt DESC")
    fun observeAllPrs(): Flow<List<PrRecordEntity>>

    @Query("SELECT COUNT(*) FROM pr_records WHERE type != 'MAX_REPS'")
    suspend fun countPrs(): Int

    @Query("SELECT * FROM pr_records ORDER BY achievedAt DESC")
    suspend fun getAllPrs(): List<PrRecordEntity>

    @Query("DELETE FROM pr_records WHERE workoutSessionId = :sessionId")
    suspend fun deletePrRecordsForSession(sessionId: String)

    @Query("DELETE FROM pr_records WHERE setLogId = :setLogId")
    suspend fun deletePrRecordsForSetLog(setLogId: String)

    @Query("DELETE FROM pr_records WHERE setLogId IN (SELECT id FROM set_logs WHERE sessionSetId = :sessionSetId)")
    suspend fun deletePrRecordsForSessionSet(sessionSetId: String)

    @Query("DELETE FROM pr_records WHERE setLogId IN (SELECT l.id FROM set_logs l INNER JOIN session_sets s ON s.id = l.sessionSetId WHERE s.sessionExerciseId = :sessionExerciseId)")
    suspend fun deletePrRecordsForSessionExercise(sessionExerciseId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAchievement(state: AchievementStateEntity)

    @Query("SELECT * FROM achievement_states")
    fun observeAchievements(): Flow<List<AchievementStateEntity>>

    @Query("SELECT * FROM achievement_states")
    suspend fun getAchievements(): List<AchievementStateEntity>

    @Query("SELECT * FROM achievement_states WHERE achievementId = :id")
    suspend fun getAchievement(id: String): AchievementStateEntity?
}
