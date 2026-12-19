package eus.christian.myapplication.app.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import eus.christian.myapplication.data.repository.PlanRepositoryImpl
import eus.christian.myapplication.data.repository.RecoveryRepositoryImpl
import eus.christian.myapplication.data.repository.SupabaseSocialRepository
import eus.christian.myapplication.data.repository.WorkoutRepositoryImpl
import eus.christian.myapplication.domain.repository.PlanRepository
import eus.christian.myapplication.domain.repository.RecoveryRepository
import eus.christian.myapplication.domain.repository.SocialRepository
import eus.christian.myapplication.domain.repository.WorkoutRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindPlanRepository(impl: PlanRepositoryImpl): PlanRepository

    @Binds
    @Singleton
    abstract fun bindWorkoutRepository(impl: WorkoutRepositoryImpl): WorkoutRepository

    @Binds
    @Singleton
    abstract fun bindRecoveryRepository(impl: RecoveryRepositoryImpl): RecoveryRepository

    @Binds
    @Singleton
    abstract fun bindSocialRepository(impl: SupabaseSocialRepository): SocialRepository
}
