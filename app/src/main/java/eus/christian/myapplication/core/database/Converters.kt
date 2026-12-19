package eus.christian.myapplication.core.database

import androidx.room.TypeConverter
import eus.christian.myapplication.domain.model.AppLanguage
import eus.christian.myapplication.domain.model.CalibrationEventType
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.CheckinReason
import eus.christian.myapplication.domain.model.ExerciseRole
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
import eus.christian.myapplication.domain.model.ThemeMode
import eus.christian.myapplication.domain.model.TranslationSource
import eus.christian.myapplication.domain.model.UnitSystem
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class Converters {

    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun instantToLong(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun longToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun localDateToString(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun stringToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun stringListToJson(value: List<String>?): String? =
        value?.let { json.encodeToString(ListSerializer(String.serializer()), it) }

    @TypeConverter
    fun jsonToStringList(value: String?): List<String>? =
        value?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrDefault(emptyList())
        }

    @TypeConverter fun sexToString(v: Sex?): String? = v?.name
    @TypeConverter fun stringToSex(v: String?): Sex? = v?.let { runCatching { Sex.valueOf(it) }.getOrNull() }

    @TypeConverter fun unitSystemToString(v: UnitSystem?): String? = v?.name
    @TypeConverter fun stringToUnitSystem(v: String?): UnitSystem? = v?.let { runCatching { UnitSystem.valueOf(it) }.getOrNull() }

    @TypeConverter fun scheduleTypeToString(v: ScheduleType?): String? = v?.name
    @TypeConverter fun stringToScheduleType(v: String?): ScheduleType? = v?.let { runCatching { ScheduleType.valueOf(it) }.getOrNull() }

    @TypeConverter fun stepTypeToString(v: StepType?): String? = v?.name
    @TypeConverter fun stringToStepType(v: String?): StepType? = v?.let { runCatching { StepType.valueOf(it) }.getOrNull() }

    @TypeConverter fun sessionTypeToString(v: SessionType?): String? = v?.name
    @TypeConverter fun stringToSessionType(v: String?): SessionType? = v?.let { runCatching { SessionType.valueOf(it) }.getOrNull() }

    @TypeConverter fun progressionModeToString(v: ProgressionMode?): String? = v?.name
    @TypeConverter fun stringToProgressionMode(v: String?): ProgressionMode? = v?.let { runCatching { ProgressionMode.valueOf(it) }.getOrNull() }

    @TypeConverter fun occurrenceStatusToString(v: OccurrenceStatus?): String? = v?.name
    @TypeConverter fun stringToOccurrenceStatus(v: String?): OccurrenceStatus? = v?.let { runCatching { OccurrenceStatus.valueOf(it) }.getOrNull() }

    @TypeConverter fun skipReasonToString(v: SkipReason?): String? = v?.name
    @TypeConverter fun stringToSkipReason(v: String?): SkipReason? = v?.let { runCatching { SkipReason.valueOf(it) }.getOrNull() }

    @TypeConverter fun sessionStatusToString(v: SessionStatus?): String? = v?.name
    @TypeConverter fun stringToSessionStatus(v: String?): SessionStatus? = v?.let { runCatching { SessionStatus.valueOf(it) }.getOrNull() }

    @TypeConverter fun setTypeToString(v: SetType?): String? = v?.name
    @TypeConverter fun stringToSetType(v: String?): SetType? = v?.let { runCatching { SetType.valueOf(it) }.getOrNull() }

    @TypeConverter fun cardioTypeToString(v: CardioType?): String? = v?.name
    @TypeConverter fun stringToCardioType(v: String?): CardioType? = v?.let { runCatching { CardioType.valueOf(it) }.getOrNull() }

    @TypeConverter fun intensityToString(v: Intensity?): String? = v?.name
    @TypeConverter fun stringToIntensity(v: String?): Intensity? = v?.let { runCatching { Intensity.valueOf(it) }.getOrNull() }

    @TypeConverter fun exerciseRoleToString(v: ExerciseRole?): String? = v?.name
    @TypeConverter fun stringToExerciseRole(v: String?): ExerciseRole? = v?.let { runCatching { ExerciseRole.valueOf(it) }.getOrNull() }

    @TypeConverter fun translationSourceToString(v: TranslationSource?): String? = v?.name
    @TypeConverter fun stringToTranslationSource(v: String?): TranslationSource? = v?.let { runCatching { TranslationSource.valueOf(it) }.getOrNull() }

    @TypeConverter fun checkinReasonToString(v: CheckinReason?): String? = v?.name
    @TypeConverter fun stringToCheckinReason(v: String?): CheckinReason? = v?.let { runCatching { CheckinReason.valueOf(it) }.getOrNull() }

    @TypeConverter fun calibrationEventTypeToString(v: CalibrationEventType?): String? = v?.name
    @TypeConverter fun stringToCalibrationEventType(v: String?): CalibrationEventType? = v?.let { runCatching { CalibrationEventType.valueOf(it) }.getOrNull() }

    @TypeConverter fun prTypeToString(v: PrType?): String? = v?.name
    @TypeConverter fun stringToPrType(v: String?): PrType? = v?.let { runCatching { PrType.valueOf(it) }.getOrNull() }

    @TypeConverter fun stepSourceToString(v: StepSource?): String? = v?.name
    @TypeConverter fun stringToStepSource(v: String?): StepSource? = v?.let { runCatching { StepSource.valueOf(it) }.getOrNull() }

    @TypeConverter fun themeModeToString(v: ThemeMode?): String? = v?.name
    @TypeConverter fun stringToThemeMode(v: String?): ThemeMode? = v?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }

    @TypeConverter fun appLanguageToString(v: AppLanguage?): String? = v?.name
    @TypeConverter fun stringToAppLanguage(v: String?): AppLanguage? = v?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
}
