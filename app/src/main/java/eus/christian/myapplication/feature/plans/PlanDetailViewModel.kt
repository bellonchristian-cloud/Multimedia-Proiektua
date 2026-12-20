package eus.christian.myapplication.feature.plans

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanScheduleDayEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.domain.model.SessionType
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
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlanDetailViewModel @Inject constructor(
    private val repository: PlanRepository,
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
                    PlanDetailUiState(
                        loading = false,
                        plan = plan,
                        sessions = sessionsDeferred.await(),
                        schedule = scheduleDeferred.await().associateBy { it.dayOfWeek },
                        cycleSteps = cycleStepsDeferred.await(),
                        cycleState = cycleStateDeferred.await(),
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
