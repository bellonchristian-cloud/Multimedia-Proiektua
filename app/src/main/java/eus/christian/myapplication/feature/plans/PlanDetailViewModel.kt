package eus.christian.myapplication.feature.plans

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanScheduleDayEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.domain.engine.MuscleStimulusEngine
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.repository.PlanRepository
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlanDetailUiState(
    val loading: Boolean = true,
    val plan: PlanEntity? = null,
    val sessions: List<PlanSessionEntity> = emptyList(),
    val schedule: Map<Int, PlanScheduleDayEntity> = emptyMap(),
    val cycleSteps: List<PlanCycleStepEntity> = emptyList(),
    val cycleState: PlanCycleStateEntity? = null,
    val muscleStimulus: Map<String, Double> = emptyMap(),
    val gender: String = "male",
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlanDetailViewModel @Inject constructor(
    private val repository: PlanRepository,
    private val exerciseDao: ExerciseDao,
    private val profileDao: ProfileDao,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val planId: String = savedStateHandle.get<String>("planId").orEmpty()
    private val refresh = MutableStateFlow(0)

    val state: StateFlow<PlanDetailUiState> = combine(repository.observePlan(planId), refresh) { plan, _ -> plan }
        .mapLatest { plan ->
            if (plan == null) {
                PlanDetailUiState(loading = false)
            } else {
                coroutineScope {
                    val sessionsDeferred = async { repository.getSessions(planId) }
                    val scheduleDeferred = async { repository.getScheduleDays(planId) }
                    val cycleStepsDeferred = async { repository.getCycleSteps(planId) }
                    val cycleStateDeferred = async { repository.getCycleState(planId) }
                    val profileDeferred = async { runCatching { profileDao.getProfile() }.getOrNull() }
                    val sessions = sessionsDeferred.await()
                    val planExercises = sessions.flatMap { session ->
                        repository.getPlanExercises(session.id)
                    }
                    val exerciseIds = planExercises.map { it.exerciseId }.distinct()
                    val setsByExercise = if (planExercises.isEmpty()) {
                        emptyMap()
                    } else {
                        repository.getPlanSetsForExercises(planExercises.map { it.id })
                            .groupBy { it.planExerciseId }
                    }
                    val exercisesById = if (exerciseIds.isEmpty()) {
                        emptyMap()
                    } else {
                        exerciseDao.getByIds(exerciseIds).associateBy { it.id }
                    }
                    val musclesByExercise = if (exerciseIds.isEmpty()) {
                        emptyMap()
                    } else {
                        exerciseDao.getMusclesForExercises(exerciseIds).groupBy { it.exerciseId }
                    }
                    val muscleStimulus = mutableMapOf<String, Double>()
                    planExercises.forEach { planExercise ->
                        val exercise = exercisesById[planExercise.exerciseId] ?: return@forEach
                        val workingSets = setsByExercise[planExercise.id].orEmpty().count { !it.isWarmup }
                        MuscleStimulusEngine.addExercise(
                            target = muscleStimulus,
                            exercise = exercise,
                            muscles = musclesByExercise[planExercise.exerciseId].orEmpty(),
                            workingSets = workingSets,
                        )
                    }
                    PlanDetailUiState(
                        loading = false,
                        plan = plan,
                        sessions = sessions,
                        schedule = scheduleDeferred.await().associateBy { it.dayOfWeek },
                        cycleSteps = cycleStepsDeferred.await(),
                        cycleState = cycleStateDeferred.await(),
                        muscleStimulus = muscleStimulus,
                        gender = if (profileDeferred.await()?.sex == Sex.FEMALE) "female" else "male",
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanDetailUiState())

    private fun reload() {
        refresh.value++
    }

    fun setScheduleDay(dayOfWeek: Int, stepType: StepType, sessionId: String?) {
        viewModelScope.launch {
            repository.setScheduleDay(planId, dayOfWeek, stepType, sessionId)
            reload()
        }
    }

    fun addCycleStep(stepType: StepType, sessionId: String?, label: String?) {
        viewModelScope.launch {
            repository.addCycleStep(planId, stepType, sessionId, label)
            reload()
        }
    }

    fun removeCycleStep(stepId: String) {
        viewModelScope.launch {
            repository.removeCycleStep(planId, stepId)
            reload()
        }
    }

    fun addSession(name: String, type: SessionType) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addSession(planId, name, type)
            reload()
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            reload()
        }
    }

    fun activate() {
        viewModelScope.launch {
            repository.setActivePlan(planId)
            reload()
        }
    }

    fun deletePlan(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deletePlan(planId)
            onDone()
        }
    }

    fun updatePlanName(name: String, description: String?) {
        val plan = state.value.plan ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.updatePlan(plan.copy(name = name.trim(), description = description?.trim()?.takeIf { it.isNotEmpty() }))
            reload()
        }
    }
}
