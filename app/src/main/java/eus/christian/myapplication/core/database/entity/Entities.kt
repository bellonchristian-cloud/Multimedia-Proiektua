package eus.christian.myapplication.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import eus.christian.myapplication.domain.model.CalibrationEventType
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.CheckinReason
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.ExerciseType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.ProgressionMode
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.SkipReason
import eus.christian.myapplication.domain.model.StepSource
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.model.TranslationSource
import eus.christian.myapplication.domain.model.UnitSystem
import java.time.Instant
import java.time.LocalDate

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val sex: Sex = Sex.UNSPECIFIED,
    val birthDate: LocalDate? = null,
    val heightCm: Double? = null,
    val units: UnitSystem = UnitSystem.METRIC,
    val socialEnabled: Boolean = false,
    val supabaseUserId: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Entity(tableName = "body_weight_log", indices = [Index("localDate")])
data class BodyWeightLogEntity(
    @PrimaryKey val id: String,
    val measuredAt: Instant,
    val localDate: LocalDate,
    val weightKg: Double,
    val note: String? = null,
)

@Entity(
    tableName = "exercises",
    indices = [Index("category"), Index("bodyPart"), Index("equipment"), Index("isCardio")],
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val nameOriginal: String,
    val category: String,
    val bodyPart: String,
    val equipment: String,
    val target: String,
    val muscleGroup: String? = null,
    val secondaryMusclesJson: String = "[]",
    val isCardio: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isStretch: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isIsometric: Boolean = false,
    val imageAsset: String = "",
    val gifAsset: String = "",
    val mediaId: String? = null,
    val attribution: String = "",
    val catalogVersion: Int = 1,
)

val ExerciseEntity.exerciseType: ExerciseType
    get() = when {
        isCardio -> ExerciseType.CARDIO
        isStretch -> ExerciseType.STRETCH
        isIsometric -> ExerciseType.ISOMETRIC
        else -> ExerciseType.STRENGTH
    }

@Entity(
    tableName = "exercise_translations",
    primaryKeys = ["exerciseId", "lang"],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exerciseId")],
)
data class ExerciseTranslationEntity(
    val exerciseId: String,
    val lang: String,
    val name: String,
    val searchName: String,
    val instructions: String,
    val instructionStepsJson: String = "[]",
    val source: TranslationSource = TranslationSource.DATASET,
)

@Entity(
    tableName = "exercise_muscles",
    primaryKeys = ["exerciseId", "muscleId"],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("muscleId")],
)
data class ExerciseMuscleEntity(
    val exerciseId: String,
    val muscleId: String,
    val role: ExerciseRole,
    val coefficient: Double,
)

@Entity(tableName = "plans")
data class PlanEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String? = null,
    val scheduleType: ScheduleType,
    val isActive: Boolean = false,
    val activeSince: LocalDate? = null,
    val archivedAt: Instant? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Entity(
    tableName = "plan_schedule_days",
    foreignKeys = [
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["planId", "dayOfWeek"], unique = true), Index("planSessionId")],
)
data class PlanScheduleDayEntity(
    @PrimaryKey val id: String,
    val planId: String,
    val dayOfWeek: Int,
    val stepType: StepType,
    val planSessionId: String? = null,
)

@Entity(
    tableName = "plan_sessions",
    foreignKeys = [
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("planId")],
)
data class PlanSessionEntity(
    @PrimaryKey val id: String,
    val planId: String,
    val name: String,
    val orderIndex: Int,
    val type: SessionType,
    val notes: String? = null,
)

@Entity(
    tableName = "plan_cycle_steps",
    foreignKeys = [
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PlanSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["planSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["planId", "orderIndex"], unique = true), Index("planSessionId")],
)
data class PlanCycleStepEntity(
    @PrimaryKey val id: String,
    val planId: String,
    val orderIndex: Int,
    val stepType: StepType,
    val planSessionId: String? = null,
    val label: String? = null,
)

@Entity(
    tableName = "plan_cycle_state",
    foreignKeys = [
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlanCycleStateEntity(
    @PrimaryKey val planId: String,
    val nextStepIndex: Int,
    val nextDate: LocalDate,
    val startedAt: Instant,
    val updatedAt: Instant,
)

@Entity(
    tableName = "plan_exercises",
    foreignKeys = [
        ForeignKey(
            entity = PlanSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["planSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("planSessionId"), Index("exerciseId")],
)
data class PlanExerciseEntity(
    @PrimaryKey val id: String,
    val planSessionId: String,
    val exerciseId: String,
    val orderIndex: Int,
    val restSec: Int = 120,
    val targetRir: Int? = null,
    val progressionEnabled: Boolean = true,
    val progressionMode: ProgressionMode = ProgressionMode.AUTO,
    val weightIncrementKg: Double? = null,
)

@Entity(
    tableName = "plan_sets",
    foreignKeys = [
        ForeignKey(
            entity = PlanExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["planExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("planExerciseId")],
)
data class PlanSetEntity(
    @PrimaryKey val id: String,
    val planExerciseId: String,
    val setIndex: Int,
    val repMin: Int,
    val repMax: Int,
    val targetWeightKg: Double? = null,
    val targetRir: Int? = null,
    val isWarmup: Boolean = false,
    val isPerSide: Boolean = false,
)

@Entity(
    tableName = "cardio_templates",
    foreignKeys = [
        ForeignKey(
            entity = PlanSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["planSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("planSessionId")],
)
data class CardioTemplateEntity(
    @PrimaryKey val id: String,
    val planSessionId: String,
    val cardioType: CardioType,
    val targetDistanceKm: Double? = null,
    val targetDurationSec: Int? = null,
    val targetIntensity: Intensity? = null,
    val notes: String? = null,
)

@Entity(
    tableName = "scheduled_occurrences",
    foreignKeys = [
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = PlanSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["planSessionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["planId", "plannedDate"]), Index("plannedDate"), Index("status"), Index("planSessionId")],
)
data class ScheduledOccurrenceEntity(
    @PrimaryKey val id: String,
    val planId: String,
    val planSessionId: String? = null,
    val stepType: StepType,
    val plannedDate: LocalDate,
    val status: OccurrenceStatus,
    val skipReason: SkipReason? = null,
    val skipNote: String? = null,
    val rescheduledToId: String? = null,
    val rescheduledToDate: LocalDate? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = ScheduledOccurrenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["occurrenceId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = PlanSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["planSessionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["occurrenceId"], unique = true), Index("localDate"), Index("planId"), Index("planSessionId"), Index(value = ["status", "localDate"])],
)
data class WorkoutSessionEntity(
    @PrimaryKey val id: String,
    val occurrenceId: String? = null,
    val planId: String? = null,
    val planSessionId: String? = null,
    val sessionName: String,
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
    val status: SessionStatus = SessionStatus.IN_PROGRESS,
    val isLight: Boolean = false,
    val notes: String? = null,
    val localDate: LocalDate,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Entity(
    tableName = "session_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("workoutSessionId"), Index("exerciseId")],
)
data class SessionExerciseEntity(
    @PrimaryKey val id: String,
    val workoutSessionId: String,
    val exerciseId: String,
    val nameSnapshot: String,
    val orderIndex: Int,
    val restSec: Int = 120,
    val notes: String? = null,
)

@Entity(
    tableName = "session_sets",
    foreignKeys = [
        ForeignKey(
            entity = SessionExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionExerciseId")],
)
data class SessionSetEntity(
    @PrimaryKey val id: String,
    val sessionExerciseId: String,
    val setIndex: Int,
    val repMin: Int,
    val repMax: Int,
    val targetWeightKg: Double? = null,
    val targetRir: Int? = null,
    val isWarmup: Boolean = false,
    val isExtraAdded: Boolean = false,
    val isPerSide: Boolean = false,
    val setType: SetType = SetType.EFFECTIVE,
    val restSec: Int? = null,
)

@Entity(
    tableName = "set_logs",
    foreignKeys = [
        ForeignKey(
            entity = SessionSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionSetId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["sessionSetId"], unique = true), Index("completedAt")],
)
data class SetLogEntity(
    @PrimaryKey val id: String,
    val sessionSetId: String,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val rir: Int? = null,
    val completed: Boolean = false,
    val completedAt: Instant? = null,
    val notes: String? = null,
    val repsRight: Int? = null,
)

@Entity(
    tableName = "cardio_logs",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("workoutSessionId"), Index("localDate"), Index("performedAt")],
)
data class CardioLogEntity(
    @PrimaryKey val id: String,
    val workoutSessionId: String? = null,
    val performedAt: Instant,
    val localDate: LocalDate,
    val type: CardioType,
    val distanceKm: Double? = null,
    val durationSec: Int,
    val avgHeartRateBpm: Int? = null,
    val intensity: Intensity,
    val notes: String? = null,
)

@Entity(tableName = "recovery_calibrations")
data class RecoveryCalibrationEntity(
    @PrimaryKey val muscleId: String,
    val halfLifeHours: Double,
    val stimulusScale: Double = 1.0,
    val updatedAt: Instant,
    val modelVersion: Int = 1,
)

@Entity(tableName = "calibration_events", indices = [Index("muscleId"), Index("createdAt")])
data class CalibrationEventEntity(
    @PrimaryKey val id: String,
    val createdAt: Instant,
    val muscleId: String,
    val eventType: CalibrationEventType,
    val checkinId: String? = null,
    val predictedRecovery: Double? = null,
    val perceivedRecovery: Double? = null,
    val halfLifeBefore: Double? = null,
    val halfLifeAfter: Double? = null,
    val stimulusScaleBefore: Double? = null,
    val stimulusScaleAfter: Double? = null,
    val note: String? = null,
)

@Entity(
    tableName = "daily_checkins",
    indices = [Index(value = ["localDate", "muscleId"], unique = true), Index("localDate")],
)
data class DailyCheckinEntity(
    @PrimaryKey val id: String,
    val localDate: LocalDate,
    val muscleId: String,
    val predictedRecovery: Double,
    val perceivedRecovery: Double? = null,
    val isAccurate: Boolean,
    val reasonCode: CheckinReason? = null,
    val note: String? = null,
    val createdAt: Instant,
)

@Entity(tableName = "context_logs")
data class ContextLogEntity(
    @PrimaryKey val localDate: LocalDate,
    val sleepAdequate: Boolean? = null,
    val caloriesAdequate: Boolean? = null,
    val extraEffort: Boolean? = null,
    val stress: Boolean? = null,
    val illness: Boolean? = null,
    val note: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Entity(
    tableName = "pr_records",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutSessionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = SetLogEntity::class,
            parentColumns = ["id"],
            childColumns = ["setLogId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("exerciseId"), Index("workoutSessionId"), Index("setLogId")],
)
data class PrRecordEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val type: PrType,
    val value: Double,
    val weightKg: Double,
    val reps: Int,
    val rir: Int? = null,
    val estimated: Boolean = false,
    val achievedAt: Instant,
    val localDate: LocalDate,
    val workoutSessionId: String? = null,
    val setLogId: String? = null,
)

@Entity(tableName = "step_days")
data class StepDayEntity(
    @PrimaryKey val localDate: LocalDate,
    val steps: Int,
    val source: StepSource = StepSource.SENSOR,
    val updatedAt: Instant,
)

@Entity(tableName = "achievement_states")
data class AchievementStateEntity(
    @PrimaryKey val achievementId: String,
    val unlockedAt: Instant? = null,
    val seenAt: Instant? = null,
    val progressJson: String? = null,
)
