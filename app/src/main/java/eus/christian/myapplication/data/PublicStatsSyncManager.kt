package eus.christian.myapplication.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.dao.ProgressDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.data.remote.PublicStats
import eus.christian.myapplication.domain.engine.ConsistencyEngine
import eus.christian.myapplication.domain.engine.OccurrenceInput
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.repository.SocialRepository
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Actualiza las estadísticas públicas del perfil (racha, volumen del mes, etc.) tras una sesión
 * cuando hay internet y el usuario está autenticado. Nunca crea publicaciones en el feed.
 */
@Singleton
class PublicStatsSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val workoutDao: WorkoutDao,
    private val progressDao: ProgressDao,
    private val preferences: AppPreferences,
    private val socialRepository: SocialRepository,
    private val clock: AppClock,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun triggerSessionFinishedSync() {
        scope.launch { onSessionFinished() }
    }

    suspend fun computeLocalStats(): PublicStats {
        val today = clock.today()
        val month = YearMonth.from(today)
        val occurrences = workoutDao.getOccurrencesBetween(LocalDate.of(2000, 1, 1), today)
        val inputs = occurrences.map { OccurrenceInput(it.plannedDate, it.status, it.stepType) }
        return PublicStats(
            workouts = workoutDao.countSessionsWithStatus(SessionStatus.COMPLETED),
            prs = progressDao.countPrs(),
            volumeKg = workoutDao.totalVolumeKg(),
            monthlyVolumeKg = workoutDao.volumeKgBetween(month.atDay(1), month.atEndOfMonth()),
            monthlyWorkouts = workoutDao.countCompletedSessionsBetween(month.atDay(1), month.atEndOfMonth()),
            streak = ConsistencyEngine.streak(inputs, today),
            updatedAt = Instant.now().toString(),
        )
    }

    fun hasInternet(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun onSessionFinished() {
        preferences.setPublicStatsSyncPending(true)
        syncIfPossible()
    }

    suspend fun syncIfPossible(): Boolean {
        if (!preferences.autoPublicStats.first()) return false
        if (!preferences.publicStatsSyncPending.first()) return false
        if (!hasInternet()) return false
        val stats = computeLocalStats()
        val ok = runCatching { socialRepository.updatePublicStatsIfSignedIn(stats) }.getOrDefault(false)
        if (ok) preferences.setPublicStatsSyncPending(false)
        return ok
    }

    suspend fun syncNow(stats: PublicStats): Boolean {
        val ok = runCatching { socialRepository.updatePublicStatsIfSignedIn(stats) }.getOrDefault(false)
        if (ok) preferences.setPublicStatsSyncPending(false)
        return ok
    }

    suspend fun clearPending() {
        preferences.setPublicStatsSyncPending(false)
    }
}
