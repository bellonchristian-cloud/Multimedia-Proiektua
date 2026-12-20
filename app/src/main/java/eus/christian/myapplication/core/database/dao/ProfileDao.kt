package eus.christian.myapplication.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import eus.christian.myapplication.core.database.entity.BodyWeightLogEntity
import eus.christian.myapplication.core.database.entity.UserProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM user_profile LIMIT 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile LIMIT 1")
    suspend fun getProfile(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBodyWeight(log: BodyWeightLogEntity)

    @Query("SELECT * FROM body_weight_log ORDER BY measuredAt DESC LIMIT 1")
    fun observeLatestWeight(): Flow<BodyWeightLogEntity?>

    @Query("SELECT * FROM body_weight_log ORDER BY measuredAt DESC LIMIT 1")
    suspend fun getLatestWeight(): BodyWeightLogEntity?

    @Query("SELECT * FROM body_weight_log ORDER BY measuredAt DESC")
    suspend fun getWeightHistory(): List<BodyWeightLogEntity>
}
