package eus.christian.myapplication.domain.model

enum class Sex { MALE, FEMALE, UNSPECIFIED }

enum class UnitSystem { METRIC, IMPERIAL }

enum class ScheduleType { FIXED_WEEKDAYS, CYCLIC_ROTATION }

enum class StepType { WORKOUT, REST, CARDIO }

enum class SessionType { STRENGTH, CARDIO, MIXED }

enum class ExerciseType { STRENGTH, ISOMETRIC, CARDIO, STRETCH }

enum class ProgressionMode { AUTO, MANUAL }

enum class OccurrenceStatus {
    PLANNED,
    IN_PROGRESS,
    COMPLETED,
    SKIPPED_JUSTIFIED,
    SKIPPED_UNJUSTIFIED,
    RESCHEDULED,
    REST,
}

enum class SkipReason { ILLNESS, FATIGUE, WORK_TRAVEL, LACK_OF_TIME, MOTIVATION, OTHER }

enum class SessionStatus { IN_PROGRESS, COMPLETED, DISCARDED }

enum class SetType { EFFECTIVE, WARMUP, DROP, FAILURE, REST_PAUSE, CLUSTER }

enum class CardioType {
    RUNNING,
    WALKING,
    CYCLING,
    STATIONARY_BIKE,
    SWIMMING,
    ROWING,
    ELLIPTICAL,
    STAIR_STEPPER,
    HIIT,
    OTHER,
}

enum class Intensity { LOW, MODERATE, HIGH, MAX }

enum class ExerciseRole { PRIMARY, SECONDARY, STABILIZER }

enum class TranslationSource { DATASET, MACHINE_ASSISTED, MANUAL, ASSISTED_REVIEWED, FALLBACK }

enum class CheckinReason { SLEEP, CALORIES, OTHER_EFFORT, STRESS, ILLNESS, NO_REASON }

enum class CalibrationEventType {
    INIT,
    CHECKIN_ACCURATE,
    CHECKIN_NO_REASON,
    CHECKIN_CONTEXT_REPEAT,
    MANUAL,
}

enum class PrType { MAX_WEIGHT, MAX_E1RM, MAX_REPS }

enum class StepSource { SENSOR, HEALTH_CONNECT }

enum class ThemeMode { SYSTEM, DARK, LIGHT, AMOLED }

enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    SPANISH("es"),
    BASQUE("eu"),
    ENGLISH("en"),
}
