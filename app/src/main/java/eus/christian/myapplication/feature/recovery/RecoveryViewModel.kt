package eus.christian.myapplication.feature.recovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.entity.DailyCheckinEntity
import eus.christian.myapplication.core.media.MuscleBodyAsset
import eus.christian.myapplication.core.media.MuscleMapAssets
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.CheckinDirection
import eus.christian.myapplication.domain.model.CheckinReason
import eus.christian.myapplication.domain.model.CheckinSubmission
import eus.christian.myapplication.domain.model.MuscleRecovery
import eus.christian.myapplication.domain.model.RecoveryOverview
import eus.christian.myapplication.domain.repository.RecoveryRepository
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal const val DEFAULT_CHECKIN_STEP = 20.0

internal fun adjustedRecovery(base: Double, direction: CheckinDirection): Double = when (direction) {
    CheckinDirection.LESS_RECOVERED -> (base - DEFAULT_CHECKIN_STEP).coerceIn(0.0, 100.0)
    CheckinDirection.MORE_RECOVERED -> (base + DEFAULT_CHECKIN_STEP).coerceIn(0.0, 100.0)
}

data class CheckinEntryState(
    val muscle: MuscleRecovery,
    val adjusted: Boolean = false,
    val direction: CheckinDirection = CheckinDirection.LESS_RECOVERED,
    val perceivedPercent: Int? = null,
    val reason: CheckinReason = CheckinReason.NO_REASON,
    val note: String = "",
) {
    val perceivedRecovery: Double
        get() = if (!adjusted) {
            muscle.recoveryPercent
        } else {
            perceivedPercent?.toDouble()?.coerceIn(0.0, 100.0)
                ?: adjustedRecovery(muscle.recoveryPercent, direction)
        }

    val isAccurate: Boolean get() = !adjusted
}

data class CheckinGroupState(
    val groupId: String,
    val adjusted: Boolean = false,
    val direction: CheckinDirection = CheckinDirection.LESS_RECOVERED,
    val perceivedPercent: Int? = null,
    val reason: CheckinReason = CheckinReason.NO_REASON,
    val note: String = "",
)

internal fun CheckinGroupState.effectivePerceivedPercent(baseAvg: Double): Double =
    perceivedPercent?.toDouble()?.coerceIn(0.0, 100.0)
        ?: adjustedRecovery(baseAvg, direction)

data class CheckinDialogState(
    val entries: List<CheckinEntryState> = emptyList(),
    val groups: List<CheckinGroupState> = emptyList(),
    val focusMuscleId: String? = null,
)

data class CheckinEditState(
    val checkin: DailyCheckinEntity,
    val isAccurate: Boolean,
    val direction: CheckinDirection = CheckinDirection.LESS_RECOVERED,
    val perceivedPercent: Int? = null,
    val reason: CheckinReason = CheckinReason.NO_REASON,
    val note: String = "",
) {
    val perceivedRecovery: Double
        get() = if (isAccurate) {
            checkin.predictedRecovery
        } else {
            perceivedPercent?.toDouble()?.coerceIn(0.0, 100.0)
                ?: adjustedRecovery(checkin.predictedRecovery, direction)
        }
}

data class RecoveryUiState(
    val loading: Boolean = true,
    val overview: RecoveryOverview? = null,
    val bodyAsset: MuscleBodyAsset? = null,
    val gender: String = "male",
    val side: String = "front",
    val selectedMuscleId: String? = null,
    val checkin: CheckinDialogState? = null,
    val editingCheckin: CheckinEditState? = null,
    val checkinSaving: Boolean = false,
    val historySaving: Boolean = false,
)

@HiltViewModel
class RecoveryViewModel @Inject constructor(
    private val repository: RecoveryRepository,
    private val muscleMapAssets: MuscleMapAssets,
    private val taxonomy: Taxonomy,
    private val profileDao: ProfileDao,
    private val clock: AppClock,
) : ViewModel() {
    private val _state = MutableStateFlow(RecoveryUiState())
    val state: StateFlow<RecoveryUiState> = _state.asStateFlow()

    val allMuscleIds: List<String> get() = taxonomy.allMuscleIds

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val now = clock.now()
            val today = clock.today()
            val current = _state.value
            coroutineScope {
                val overviewDeferred = async { repository.getOverview(now, today) }
                val profileDeferred = async { profileDao.getProfile() }
                val effectiveGender = if (profileDeferred.await()?.sex == Sex.FEMALE) "female" else "male"
                val assetDeferred = async { muscleMapAssets.load(effectiveGender, current.side) }
                val overview = overviewDeferred.await()
                val asset = assetDeferred.await()
                _state.update {
                    it.copy(
                        loading = false,
                        overview = overview,
                        gender = effectiveGender,
                        bodyAsset = asset,
                        selectedMuscleId = it.selectedMuscleId ?: overview.muscles.keys.firstOrNull(),
                    )
                }
            }
        }
    }

    fun muscleLabel(muscleId: String, lang: String): String = taxonomy.muscleLabel(muscleId, lang)

    fun selectSide(side: String) {
        if (_state.value.side == side) return
        _state.update { it.copy(side = side) }
        loadAsset()
    }

    private fun loadAsset() {
        viewModelScope.launch {
            val current = _state.value
            val asset = muscleMapAssets.load(current.gender, current.side)
            _state.update { it.copy(bodyAsset = asset) }
        }
    }

    fun selectMuscle(muscleId: String) {
        if (muscleId in taxonomy.allMuscleIds) {
            _state.update { it.copy(selectedMuscleId = muscleId) }
        }
    }

    fun startCheckin() {
        openCheckin(focusMuscleId = null)
    }

    fun startCheckinForSelected() {
        openCheckin(focusMuscleId = _state.value.selectedMuscleId)
    }

    private fun openCheckin(focusMuscleId: String?) {
        val overview = _state.value.overview ?: return
        val entries = muscleListSections.flatMap { section ->
            section.allMuscleIds.mapNotNull { id ->
                overview.muscles[id]?.let { CheckinEntryState(it) }
            }
        }
        if (entries.isEmpty()) return
        val groups = muscleListSections.map { CheckinGroupState(groupId = it.id) }
        _state.update {
            it.copy(
                checkin = CheckinDialogState(
                    entries = entries,
                    groups = groups,
                    focusMuscleId = focusMuscleId,
                ),
            )
        }
    }

    fun dismissCheckin() {
        if (_state.value.checkinSaving) return
        _state.update { it.copy(checkin = null) }
    }

    private fun updateEntry(muscleId: String, transform: (CheckinEntryState) -> CheckinEntryState) {
        _state.update { state ->
            val dialog = state.checkin ?: return@update state
            state.copy(
                checkin = dialog.copy(
                    entries = dialog.entries.map { entry ->
                        if (entry.muscle.muscleId == muscleId) transform(entry) else entry
                    },
                ),
            )
        }
    }

    private fun updateGroup(groupId: String, transform: (CheckinGroupState) -> CheckinGroupState) {
        _state.update { state ->
            val dialog = state.checkin ?: return@update state
            state.copy(
                checkin = dialog.copy(
                    groups = dialog.groups.map { group ->
                        if (group.groupId == groupId) transform(group) else group
                    },
                ),
            )
        }
    }

    fun setGroupAdjusted(groupId: String, adjusted: Boolean) {
        updateGroup(groupId) { group ->
            if (adjusted) group.copy(adjusted = true) else CheckinGroupState(group.groupId)
        }
    }

    fun setGroupDirection(groupId: String, direction: CheckinDirection) {
        updateGroup(groupId) { it.copy(direction = direction, perceivedPercent = null) }
    }

    fun setGroupPerceivedPercent(groupId: String, percent: Int) {
        val dialog = _state.value.checkin ?: return
        val baseAvg = groupBaseAverage(dialog, groupId)
        val normalized = percent.coerceIn(0, 100)
        updateGroup(groupId) { group ->
            group.copy(
                perceivedPercent = normalized,
                direction = if (normalized.toDouble() >= baseAvg) {
                    CheckinDirection.MORE_RECOVERED
                } else {
                    CheckinDirection.LESS_RECOVERED
                },
            )
        }
    }

    fun setGroupReason(groupId: String, reason: CheckinReason) {
        updateGroup(groupId) { it.copy(reason = reason) }
    }

    fun setGroupNote(groupId: String, note: String) {
        updateGroup(groupId) { it.copy(note = note) }
    }

    fun setCheckinAdjusted(muscleId: String, adjusted: Boolean) {
        val dialog = _state.value.checkin
        val group = dialog?.groups?.firstOrNull { it.groupId == muscleSectionByMuscle[muscleId] }
        updateEntry(muscleId) { entry ->
            if (adjusted) {
                if (group?.adjusted == true && !entry.adjusted) {
                    entry.copy(
                        adjusted = true,
                        direction = group.direction,
                        reason = group.reason,
                        note = group.note,
                    )
                } else {
                    entry.copy(adjusted = true)
                }
            } else {
                CheckinEntryState(entry.muscle)
            }
        }
    }

    fun setCheckinDirection(muscleId: String, direction: CheckinDirection) {
        updateEntry(muscleId) { it.copy(direction = direction, perceivedPercent = null) }
    }

    fun setCheckinPerceivedPercent(muscleId: String, percent: Int) {
        val normalized = percent.coerceIn(0, 100)
        updateEntry(muscleId) { entry ->
            entry.copy(
                perceivedPercent = normalized,
                direction = if (normalized.toDouble() >= entry.muscle.recoveryPercent) {
                    CheckinDirection.MORE_RECOVERED
                } else {
                    CheckinDirection.LESS_RECOVERED
                },
            )
        }
    }

    fun setCheckinReason(muscleId: String, reason: CheckinReason) {
        updateEntry(muscleId) { it.copy(reason = reason) }
    }

    fun setCheckinNote(muscleId: String, note: String) {
        updateEntry(muscleId) { it.copy(note = note) }
    }

    fun startEditCheckin(checkin: DailyCheckinEntity) {
        val perceived = checkin.perceivedRecovery ?: checkin.predictedRecovery
        val direction = if (perceived >= checkin.predictedRecovery) {
            CheckinDirection.MORE_RECOVERED
        } else {
            CheckinDirection.LESS_RECOVERED
        }
        _state.update {
            it.copy(
                editingCheckin = CheckinEditState(
                    checkin = checkin,
                    isAccurate = checkin.isAccurate,
                    direction = direction,
                    perceivedPercent = if (checkin.isAccurate) {
                        null
                    } else {
                        perceived.roundToInt().coerceIn(0, 100)
                    },
                    reason = checkin.reasonCode ?: CheckinReason.NO_REASON,
                    note = checkin.note.orEmpty(),
                ),
            )
        }
    }

    fun dismissEditCheckin() {
        if (_state.value.historySaving) return
        _state.update { it.copy(editingCheckin = null) }
    }

    private fun updateEdit(transform: (CheckinEditState) -> CheckinEditState) {
        _state.update { state ->
            val edit = state.editingCheckin ?: return@update state
            state.copy(editingCheckin = transform(edit))
        }
    }

    fun setEditAccurate(accurate: Boolean) {
        updateEdit { it.copy(isAccurate = accurate) }
    }

    fun setEditDirection(direction: CheckinDirection) {
        updateEdit { it.copy(direction = direction, perceivedPercent = null) }
    }

    fun setEditPerceivedPercent(percent: Int) {
        val normalized = percent.coerceIn(0, 100)
        updateEdit { edit ->
            edit.copy(
                perceivedPercent = normalized,
                direction = if (normalized.toDouble() >= edit.checkin.predictedRecovery) {
                    CheckinDirection.MORE_RECOVERED
                } else {
                    CheckinDirection.LESS_RECOVERED
                },
            )
        }
    }

    fun setEditReason(reason: CheckinReason) {
        updateEdit { it.copy(reason = reason) }
    }

    fun setEditNote(note: String) {
        updateEdit { it.copy(note = note) }
    }

    fun confirmEditCheckin() {
        val edit = _state.value.editingCheckin ?: return
        if (_state.value.historySaving) return
        _state.update { it.copy(historySaving = true) }
        viewModelScope.launch {
            val now = clock.now()
            val today = clock.today()
            val perceived = if (edit.isAccurate) {
                edit.checkin.predictedRecovery
            } else {
                edit.perceivedRecovery
            }
            val reason = if (edit.isAccurate) null else edit.reason
            val note = if (edit.isAccurate) null else edit.note
            runCatching {
                repository.updateCheckin(
                    checkinId = edit.checkin.id,
                    isAccurate = edit.isAccurate,
                    perceivedRecovery = perceived,
                    reason = reason,
                    note = note,
                    now = now,
                )
            }
            val overview = repository.getOverview(now, today)
            _state.update {
                it.copy(
                    overview = overview,
                    editingCheckin = null,
                    historySaving = false,
                )
            }
        }
    }

    fun deleteCheckin(checkinId: String) {
        if (_state.value.historySaving) return
        _state.update { it.copy(historySaving = true) }
        viewModelScope.launch {
            val now = clock.now()
            val today = clock.today()
            runCatching { repository.deleteCheckin(checkinId, now) }
            val overview = repository.getOverview(now, today)
            _state.update {
                it.copy(
                    overview = overview,
                    historySaving = false,
                )
            }
        }
    }

    private fun groupBaseAverage(dialog: CheckinDialogState, groupId: String): Double {
        val entries = dialog.entries.filter { muscleSectionByMuscle[it.muscle.muscleId] == groupId }
        return if (entries.isEmpty()) 100.0 else entries.sumOf { it.muscle.recoveryPercent } / entries.size
    }

    fun confirmCheckin() {
        val dialog = _state.value.checkin ?: return
        if (_state.value.checkinSaving) return
        _state.update { it.copy(checkinSaving = true) }
        viewModelScope.launch {
            val now = clock.now()
            val today = clock.today()
            val groupsById = dialog.groups.associateBy { it.groupId }
            val groupBaseByGroup = dialog.groups.associate { group ->
                group.groupId to groupBaseAverage(dialog, group.groupId)
            }
            val submissions = dialog.entries.map { entry ->
                val groupId = muscleSectionByMuscle[entry.muscle.muscleId]
                val group = groupId?.let { groupsById[it] }
                val adjustedByGroup = !entry.adjusted && group?.adjusted == true
                val adjusted = entry.adjusted || adjustedByGroup
                val reason = if (entry.adjusted) entry.reason else group?.reason ?: entry.reason
                val note = if (entry.adjusted) entry.note else group?.note ?: entry.note
                val perceived = when {
                    !adjusted -> entry.muscle.recoveryPercent
                    entry.adjusted -> entry.perceivedRecovery
                    group != null -> {
                        val baseAvg = groupBaseByGroup.getValue(group.groupId)
                        val groupDelta = group.effectivePerceivedPercent(baseAvg) - baseAvg
                        (entry.muscle.recoveryPercent + groupDelta).coerceIn(0.0, 100.0)
                    }
                    else -> entry.muscle.recoveryPercent
                }
                CheckinSubmission(
                    muscleId = entry.muscle.muscleId,
                    predictedRecovery = entry.muscle.recoveryPercent,
                    perceivedRecovery = perceived,
                    isAccurate = !adjusted,
                    reason = if (adjusted) reason else null,
                    note = if (adjusted) note else null,
                )
            }
            runCatching { repository.submitCheckins(submissions, today, now) }
            val overview = repository.getOverview(now, today)
            _state.update {
                it.copy(
                    overview = overview,
                    checkin = null,
                    checkinSaving = false,
                )
            }
        }
    }
}
