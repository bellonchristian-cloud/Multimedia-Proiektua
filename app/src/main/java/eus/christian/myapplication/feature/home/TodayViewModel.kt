package eus.christian.myapplication.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.domain.engine.CalendarDayMark
import eus.christian.myapplication.domain.engine.ConsistencyEngine
import eus.christian.myapplication.domain.engine.OccurrenceInput
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.SkipReason
import eus.christian.myapplication.domain.repository.PlanRepository
import eus.christian.myapplication.domain.repository.WorkoutRepository
import eus.christian.myapplication.service.SessionReminderWorker
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeWeekDay(
    val date: LocalDate,
    val mark: CalendarDayMark,
    val isToday: Boolean,
    val isFuture: Boolean,
)

data class TodayUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val occurrences: List<ScheduledOccurrenceEntity> = emptyList(),
    val activeSession: WorkoutSessionEntity? = null,
    val activePlan: PlanEntity? = null,
    val availablePlans: List<PlanEntity> = emptyList(),
    val sessionNames: Map<String, String> = emptyMap(),
    val sessionExerciseCounts: Map<String, Int> = emptyMap(),
    val sessionSetCounts: Map<String, Int> = emptyMap(),
    val completedSessions: List<WorkoutSessionEntity> = emptyList(),
    val weekStart: LocalDate = LocalDate.now(),
    val weekDays: List<HomeWeekDay> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val planRepository: PlanRepository,
    private val workoutRepository: WorkoutRepository,
    private val clock: AppClock,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {
    private val refresh = MutableStateFlow(0)

    val state: StateFlow<TodayUiState> = combine(
        refresh,
        workoutRepository.observeSessions(),
        planRepository.observePlans(),
    ) { _, _, plans -> plans }.mapLatest { plans ->
        val today = clock.today()
        val activePlan = plans.firstOrNull { it.isActive }
        val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val weekEnd = weekStart.plusDays(6)
        coroutineScope {
            val summariesDeferred = async {
                activePlan?.let { planRepository.getSessionSummaries(it.id) }.orEmpty()
            }
            val ensureDeferred = async {
                runCatching { workoutRepository.ensureSchedule(today) }
            }
            val activeSessionDeferred = async { workoutRepository.getActiveSession() }
            val completedDeferred = async { workoutRepository.getCompletedSessionsForDate(today) }
            ensureDeferred.await()
            val weekOccurrencesDeferred = async {
                activePlan?.let {
                    workoutRepository.getOccurrencesForPlanBetween(it.id, weekStart, weekEnd)
                }.orEmpty()
            }
            val summaries = summariesDeferred.await()
            val weekOccurrences = weekOccurrencesDeferred.await()
            val weekInputs = weekOccurrences.map {
                OccurrenceInput(it.plannedDate, it.status, it.stepType)
            }
            val occurrences = weekOccurrences.filter { it.plannedDate == today }
            val weekDays = (0L..6L).map { offset ->
                val date = weekStart.plusDays(offset)
                HomeWeekDay(
                    date = date,
                    mark = ConsistencyEngine.dayMark(weekInputs, date),
                    isToday = date == today,
                    isFuture = date.isAfter(today),
                )
            }
            TodayUiState(
                loading = false,
                today = today,
                occurrences = occurrences,
                activeSession = activeSessionDeferred.await(),
                activePlan = activePlan,
                availablePlans = plans.filter { it.archivedAt == null },
                sessionNames = summaries.associate { it.id to it.name },
                sessionExerciseCounts = summaries.associate { it.id to it.exerciseCount },
                sessionSetCounts = summaries.associate { it.id to it.setCount },
                completedSessions = completedDeferred.await(),
                weekStart = weekStart,
                weekDays = weekDays,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    fun refresh() {
        refresh.value++
    }

    fun setActivePlan(planId: String) {
        viewModelScope.launch {
            planRepository.setActivePlan(planId)
            SessionReminderWorker.cancelNotification(context)
            refresh()
        }
    }

    fun startSession(occurrenceId: String, onStarted: (String) -> Unit) {
        viewModelScope.launch {
            val id = workoutRepository.startOrResumeSession(occurrenceId, clock.today())
            if (id != null) {
                SessionReminderWorker.cancelNotification(context)
                refresh()
                onStarted(id)
            }
        }
    }

    fun repeatSession(sourceSessionId: String, onStarted: () -> Unit) {
        viewModelScope.launch {
            val id = workoutRepository.startRepeatSession(sourceSessionId, clock.today())
            if (id != null) {
                SessionReminderWorker.cancelNotification(context)
                refresh()
                onStarted()
            }
        }
    }

    fun skipOccurrence(occurrenceId: String, justified: Boolean, reason: SkipReason?, note: String?) {
        viewModelScope.launch {
            workoutRepository.skipOccurrence(
                occurrenceId = occurrenceId,
                justified = justified,
                reason = reason,
                note = note,
                today = clock.today(),
                now = clock.now(),
            )
            SessionReminderWorker.cancelNotification(context)
            refresh()
        }
    }

    fun skipToNextSession(occurrenceId: String) {
        viewModelScope.launch {
            workoutRepository.skipToNextSession(
                occurrenceId = occurrenceId,
                today = clock.today(),
                now = clock.now(),
            )
            SessionReminderWorker.cancelNotification(context)
            refresh()
        }
    }

    fun unjustifyOccurrence(occurrenceId: String) {
        viewModelScope.launch {
            workoutRepository.unjustifyOccurrence(
                occurrenceId = occurrenceId,
                today = clock.today(),
                now = clock.now(),
            )
            refresh()
        }
    }

    fun rescheduleOccurrence(occurrenceId: String, targetDate: LocalDate) {
        viewModelScope.launch {
            workoutRepository.rescheduleOccurrence(occurrenceId, targetDate, clock.now())
            SessionReminderWorker.cancelNotification(context)
            refresh()
        }
    }

    fun logStandaloneCardio(
        type: CardioType,
        distanceKm: Double?,
        durationSec: Int,
        avgHeartRateBpm: Int?,
        intensity: Intensity,
        notes: String?,
    ) {
        viewModelScope.launch {
            workoutRepository.logCardio(
                workoutSessionId = null,
                type = type,
                distanceKm = distanceKm,
                durationSec = durationSec,
                avgHeartRateBpm = avgHeartRateBpm,
                intensity = intensity,
                notes = notes,
                now = clock.now(),
                today = clock.today(),
            )
            refresh()
        }
    }
}
