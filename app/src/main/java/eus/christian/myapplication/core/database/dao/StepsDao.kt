package eus.christian.myapplication.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import eus.christian.myapplication.core.database.entity.StepDayEntity
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface StepsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(day: StepDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDays(days: List<StepDayEntity>)

    @Query("SELECT * FROM step_days WHERE localDate = :date")
    suspend fun getDay(date: LocalDate): StepDayEntity?

    @Query("SELECT * FROM step_days WHERE localDate BETWEEN :from AND :to ORDER BY localDate")
    suspend fun getDaysBetween(from: LocalDate, to: LocalDate): List<StepDayEntity>

    @Query("SELECT * FROM step_days ORDER BY localDate DESC LIMIT :limit")
    fun observeRecentDays(limit: Int = 30): Flow<List<StepDayEntity>>

    @Query("SELECT COALESCE(SUM(steps), 0) FROM step_days WHERE localDate BETWEEN :from AND :to")
    suspend fun sumSteps(from: LocalDate, to: LocalDate): Int
}
