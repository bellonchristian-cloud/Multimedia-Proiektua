package eus.christian.myapplication.feature.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.ExerciseDisplayRow
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.core.util.TextNormalizer
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ExerciseRowUi(
    val row: ExerciseDisplayRow,
    val categoryLabel: String,
    val equipmentLabel: String,
    val targetLabel: String = "",
    val searchText: String = "",
    val normalizedSearchText: String = "",
)

data class LibraryUiState(
    val loading: Boolean = true,
    val lang: String = "es",
    val query: String = "",
    val bodyPartFilter: String? = null,
    val equipmentFilter: String? = null,
    val bodyParts: List<String> = emptyList(),
    val equipments: List<String> = emptyList(),
    val bodyPartLabels: Map<String, String> = emptyMap(),
    val equipmentLabels: Map<String, String> = emptyMap(),
    val totalCount: Int = 0,
    val rows: List<ExerciseRowUi> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val exerciseDao: ExerciseDao,
    private val taxonomy: Taxonomy,
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()
    private var allRows: List<ExerciseRowUi> = emptyList()
    private var loadJob: Job? = null

    fun load(lang: String, query: String) {
        val normalizedLang = when (lang) {
            "eu" -> "eu"
            "en" -> "en"
            else -> "es"
        }
        val current = _state.value
        if (current.lang == normalizedLang && allRows.isNotEmpty() && current.totalCount > 0) {
            _state.value = current.copy(query = query)
            applyFilters()
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = LibraryUiState(loading = true, lang = normalizedLang, query = query)
            runCatching {
                exerciseDao.getDisplayPage(lang = normalizedLang, limit = 2000, offset = 0)
            }.onSuccess { data ->
                val rows = withContext(Dispatchers.Default) {
                    val lang = _state.value.lang
                    data.map { row ->
                        val display = ExerciseNameFormatter.withoutVariant(row.displayName ?: row.exercise.nameOriginal)
                        val searchText = display + " " +
                            ExerciseNameFormatter.withoutVariant(row.exercise.nameOriginal)
                        ExerciseRowUi(
                            row = row,
                            categoryLabel = taxonomy.categoryLabel(row.exercise.category, lang),
                            equipmentLabel = taxonomy.equipmentLabel(row.exercise.equipment, lang),
                            targetLabel = row.primaryMuscleId?.let { taxonomy.muscleLabel(it, lang) }
                                ?: taxonomy.targetLabel(row.exercise.target, lang),
                            searchText = searchText,
                            normalizedSearchText = TextNormalizer.normalize(searchText),
                        )
                    }
                }
                allRows = rows
                _state.value = _state.value.copy(
                    loading = false,
                    totalCount = data.size,
                    bodyParts = data.map { it.exercise.bodyPart }.distinct().sorted(),
                    equipments = data.map { it.exercise.equipment }.distinct().sorted(),
                    bodyPartLabels = data.map { it.exercise.bodyPart }.distinct()
                        .associateWith { taxonomy.categoryLabel(it, _state.value.lang) },
                    equipmentLabels = data.map { it.exercise.equipment }.distinct()
                        .associateWith { taxonomy.equipmentLabel(it, _state.value.lang) },
                    error = null,
                )
                applyFilters()
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    loading = false,
                    rows = emptyList(),
                    error = error.message ?: "Error",
                )
            }
        }
    }

    fun setQuery(query: String) {
        _state.value = _state.value.copy(query = query)
        applyFilters()
    }

    fun toggleBodyPart(bodyPart: String) {
        val current = _state.value.bodyPartFilter
        setBodyPartFilter(if (current == bodyPart) null else bodyPart)
    }

    fun toggleEquipment(equipment: String) {
        val current = _state.value.equipmentFilter
        setEquipmentFilter(if (current == equipment) null else equipment)
    }

    fun setBodyPartFilter(bodyPart: String?) {
        _state.value = _state.value.copy(bodyPartFilter = bodyPart)
        applyFilters()
    }

    fun setEquipmentFilter(equipment: String?) {
        _state.value = _state.value.copy(equipmentFilter = equipment)
        applyFilters()
    }

    private fun applyFilters() {
        val current = _state.value
        val bodyPartFilter = current.bodyPartFilter
        val equipmentFilter = current.equipmentFilter
        val query = TextNormalizer.normalize(current.query)
        val terms = if (query.isBlank()) emptyList() else query.split(' ').filter { it.isNotEmpty() }
        val noFilters = bodyPartFilter == null && equipmentFilter == null
        val filtered = when {
            terms.isEmpty() && noFilters -> allRows
            terms.isEmpty() -> allRows.filter { row ->
                (bodyPartFilter == null || row.row.exercise.bodyPart == bodyPartFilter) &&
                    (equipmentFilter == null || row.row.exercise.equipment == equipmentFilter)
            }
            else -> allRows.filter { row ->
                (bodyPartFilter == null || row.row.exercise.bodyPart == bodyPartFilter) &&
                    (equipmentFilter == null || row.row.exercise.equipment == equipmentFilter) &&
                    terms.all { term -> row.normalizedSearchText.contains(term) }
            }
        }
        _state.value = current.copy(rows = filtered, loading = false, error = null)
    }
}
