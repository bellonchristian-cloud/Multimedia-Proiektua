package eus.christian.myapplication.feature.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.repository.PlanRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PlansViewModel @Inject constructor(
    private val repository: PlanRepository,
) : ViewModel() {
    val plans: StateFlow<List<PlanEntity>> = repository.observePlans().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun createPlan(name: String, description: String?, type: ScheduleType, onCreated: (String) -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createPlan(name, description, type)
            onCreated(id)
        }
    }

    fun setActive(planId: String) {
        viewModelScope.launch { repository.setActivePlan(planId) }
    }

    fun deletePlan(planId: String) {
        viewModelScope.launch { repository.deletePlan(planId) }
    }
}
