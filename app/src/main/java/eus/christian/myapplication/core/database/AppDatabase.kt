package eus.christian.myapplication.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.PlanDao
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.dao.ProgressDao
import eus.christian.myapplication.core.database.dao.RecoveryDao
import eus.christian.myapplication.core.database.dao.StepsDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.database.entity.AchievementStateEntity
import eus.christian.myapplication.core.database.entity.BodyWeightLogEntity
import eus.christian.myapplication.core.database.entity.CalibrationEventEntity
import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.CardioTemplateEntity
import eus.christian.myapplication.core.database.entity.ContextLogEntity
import eus.christian.myapplication.core.database.entity.DailyCheckinEntity
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.database.entity.ExerciseTranslationEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanScheduleDayEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import eus.christian.myapplication.core.database.entity.PrRecordEntity
import eus.christian.myapplication.core.database.entity.RecoveryCalibrationEntity
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.SessionExerciseEntity
import eus.christian.myapplication.core.database.entity.SessionSetEntity
import eus.christian.myapplication.core.database.entity.SetLogEntity
import eus.christian.myapplication.core.database.entity.StepDayEntity
import eus.christian.myapplication.core.database.entity.UserProfileEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity

@Database(
    entities = [
        UserProfileEntity::class,
        BodyWeightLogEntity::class,
        ExerciseEntity::class,
        ExerciseTranslationEntity::class,
        ExerciseMuscleEntity::class,
        PlanEntity::class,
        PlanScheduleDayEntity::class,
        PlanCycleStepEntity::class,
        PlanCycleStateEntity::class,
        PlanSessionEntity::class,
        PlanExerciseEntity::class,
        PlanSetEntity::class,
        CardioTemplateEntity::class,
        ScheduledOccurrenceEntity::class,
        WorkoutSessionEntity::class,
        SessionExerciseEntity::class,
        SessionSetEntity::class,
        SetLogEntity::class,
        CardioLogEntity::class,
        RecoveryCalibrationEntity::class,
        CalibrationEventEntity::class,
        DailyCheckinEntity::class,
        ContextLogEntity::class,
        PrRecordEntity::class,
        StepDayEntity::class,
        AchievementStateEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun planDao(): PlanDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun recoveryDao(): RecoveryDao
    abstract fun progressDao(): ProgressDao
    abstract fun profileDao(): ProfileDao
    abstract fun stepsDao(): StepsDao
}
