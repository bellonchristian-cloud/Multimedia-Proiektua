package eus.christian.myapplication.app.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.MIGRATION_1_2
import eus.christian.myapplication.core.database.MIGRATION_2_3
import eus.christian.myapplication.core.database.MIGRATION_3_4
import eus.christian.myapplication.core.database.MIGRATION_4_5
import eus.christian.myapplication.core.database.MIGRATION_5_6
import eus.christian.myapplication.core.database.MIGRATION_6_7
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.PlanDao
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.dao.ProgressDao
import eus.christian.myapplication.core.database.dao.RecoveryDao
import eus.christian.myapplication.core.database.dao.StepsDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.core.util.SystemAppClock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "workout.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
            .build()

    @Provides fun provideExerciseDao(db: AppDatabase): ExerciseDao = db.exerciseDao()
    @Provides fun providePlanDao(db: AppDatabase): PlanDao = db.planDao()
    @Provides fun provideWorkoutDao(db: AppDatabase): WorkoutDao = db.workoutDao()
    @Provides fun provideRecoveryDao(db: AppDatabase): RecoveryDao = db.recoveryDao()
    @Provides fun provideProgressDao(db: AppDatabase): ProgressDao = db.progressDao()
    @Provides fun provideProfileDao(db: AppDatabase): ProfileDao = db.profileDao()
    @Provides fun provideStepsDao(db: AppDatabase): StepsDao = db.stepsDao()

    @Provides
    @Singleton
    fun provideAppClock(): AppClock = SystemAppClock()
}
