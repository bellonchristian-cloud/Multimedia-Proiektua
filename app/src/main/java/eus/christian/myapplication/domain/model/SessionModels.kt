package eus.christian.myapplication.domain.model

import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.SessionExerciseEntity
import eus.christian.myapplication.core.database.entity.SessionSetEntity
import eus.christian.myapplication.core.database.entity.SetLogEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity

data class SessionSetData(
    val set: SessionSetEntity,
    val log: SetLogEntity?,
)

data class SessionExerciseData(
    val exercise: SessionExerciseEntity,
    val displayName: String,
    val sets: List<SessionSetData>,
)

data class SessionDetail(
    val session: WorkoutSessionEntity,
    val exercises: List<SessionExerciseData>,
    val cardioLogs: List<CardioLogEntity>,
)

data class CompletionStats(
    val setsCompleted: Int,
    val totalReps: Int,
    val volumeKg: Double,
)
