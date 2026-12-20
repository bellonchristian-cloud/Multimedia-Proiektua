package eus.christian.myapplication.feature.progress

import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.domain.model.SessionSetData
import eus.christian.myapplication.domain.model.SetType
import java.time.LocalDate

data class HistorySetEdit(
    val setId: String,
    val weightKg: Double?,
    val reps: Int?,
    val rir: Int?,
    val completed: Boolean,
    val setType: SetType = SetType.EFFECTIVE,
    val restSec: Int? = null,
    val repsRight: Int? = null,
)

data class DayHistoryExercise(
    val sessionExerciseId: String,
    val exerciseId: String,
    val displayName: String,
    val sets: List<SessionSetData>,
    val isBodyWeight: Boolean = false,
)

data class DayHistorySession(
    val session: WorkoutSessionEntity,
    val exercises: List<DayHistoryExercise>,
    val volumeKg: Double,
    val completedSets: Int,
    val durationMinutes: Int,
)

data class DayHistoryDetail(
    val date: LocalDate,
    val sessions: List<DayHistorySession>,
    val exerciseCount: Int,
    val setsCount: Int,
    val volumeKg: Double,
    val durationMinutes: Int,
)
