package eus.christian.myapplication.data.repository

import androidx.room.withTransaction
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.dao.RecoveryDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.database.entity.CalibrationEventEntity
import eus.christian.myapplication.core.database.entity.DailyCheckinEntity
import eus.christian.myapplication.core.database.entity.RecoveryCalibrationEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.data.AchievementEvaluator
import eus.christian.myapplication.domain.engine.CheckinEngine
import eus.christian.myapplication.domain.engine.CycleEngine
import eus.christian.myapplication.domain.engine.ExerciseActivationContext
import eus.christian.myapplication.domain.engine.MuscleActivationEngine
import eus.christian.myapplication.domain.engine.MuscleStimulus
import eus.christian.myapplication.domain.engine.RecoveryEngine
import eus.christian.myapplication.domain.model.CalibrationEventType
import eus.christian.myapplication.domain.model.CardioRecoveryInput
import eus.christian.myapplication.domain.model.CheckinReason
import eus.christian.myapplication.domain.model.CheckinSubmission
import eus.christian.myapplication.domain.model.RecoveryOverview
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.RecoverySetInput
import eus.christian.myapplication.domain.repository.RecoveryRepository
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@Singleton
class RecoveryRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val recoveryDao: RecoveryDao,
    private val workoutDao: WorkoutDao,
    private val exerciseDao: ExerciseDao,
    private val taxonomy: Taxonomy,
    private val profileDao: ProfileDao,
    private val preferences: AppPreferences,
) : RecoveryRepository {
    private val stimuliCache = ConcurrentHashMap<String, List<MuscleStimulus>>()

    private suspend fun stimuliFor(exerciseId: String): List<MuscleStimulus> {
        stimuliCache[exerciseId]?.let { return it }
        val exercise = exerciseDao.getById(exerciseId) ?: return emptyList()
        if (exercise.isStretch) {
            stimuliCache[exerciseId] = emptyList()
            return emptyList()
        }
        val computed = MuscleActivationEngine.recoveryStimuli(
            ExerciseActivationContext(
                nameOriginal = exercise.nameOriginal,
                target = exercise.target,
                muscleGroup = exercise.muscleGroup,
                equipment = exercise.equipment,
                category = exercise.category,
                bodyPart = exercise.bodyPart,
            ),
            exerciseDao.getMuscles(exerciseId),
        )
        return stimuliCache.putIfAbsent(exerciseId, computed) ?: computed
    }

    override suspend fun getOverview(now: Instant, today: LocalDate): RecoveryOverview = coroutineScope {
        // La fatiga tiene un máximo fisiológico de 7 días; no hace falta cargar histórico anterior.
        val sinceMillis = now.minus(7, ChronoUnit.DAYS).toEpochMilli()
        val calibrationsDeferred = async {
            recoveryDao.getAllCalibrations().associateBy { it.muscleId }
        }
        val rawRowsDeferred = async {
            recoveryDao.getRecoverySetRows(sinceMillis).filter { it.completedAt != null }
        }
        val cardioDeferred = async {
            workoutDao.getCardioSince(sinceMillis).map {
                CardioRecoveryInput(performedAt = it.performedAt, type = it.type, intensity = it.intensity)
            }
        }
        val profileDeferred = async { profileDao.getProfile() }
        val checkedDeferred = async {
            recoveryDao.getCheckinsForDate(today)
                .map { it.muscleId }
                .filter { it in taxonomy.allMuscleIds }
                .toSet()
        }
        val recentDeferred = async { recoveryDao.getRecentCheckins(15) }
        val failureDeferred = async {
            workoutDao.countCompletedFailureSetsBetween(today.minusDays(6), today)
        }

        val rawRows = rawRowsDeferred.await()
        val stimuliByExercise = rawRows.map { it.exerciseId }.distinct().map { exerciseId ->
            async { exerciseId to stimuliFor(exerciseId) }
        }.awaitAll().toMap()
        val sets = rawRows.flatMap { row ->
            val completedAt = row.completedAt ?: return@flatMap emptyList()
            val leftReps = row.reps
            val rightReps = row.repsRight ?: leftReps
            val effectiveReps = if (row.isPerSide && leftReps != null && rightReps != null) {
                (leftReps + rightReps + 1) / 2
            } else {
                leftReps
            }
            stimuliByExercise[row.exerciseId].orEmpty().map { stimulus ->
                RecoverySetInput(
                    completedAt = completedAt,
                    reps = effectiveReps,
                    rir = row.rir,
                    targetRir = row.targetRir,
                    isWarmup = row.isWarmup,
                    isPerSide = row.isPerSide,
                    muscleId = stimulus.muscleId,
                    implication = stimulus.implication,
                )
            }
        }
        val profile = profileDeferred.await()
        val cycleMultiplier = if (profile?.sex == Sex.FEMALE) {
            val cycleSettings = preferences.cycleSettings.first()
            CycleEngine.evaluate(cycleSettings, today).impact.fatigueMultiplier
        } else {
            1.0
        }
        val calibrations = calibrationsDeferred.await()
        val cardio = cardioDeferred.await()
        val states = withContext(Dispatchers.Default) {
            // Los ajustes de check-in se aplican solo al músculo/grupo ajustado (calibración propia),
            // no como modificador general para todos los músculos.
            RecoveryEngine.computeMuscleRecovery(
                now = now,
                muscleIds = taxonomy.allMuscleIds,
                sets = sets,
                cardio = cardio,
                calibrations = calibrations,
                context = null,
                cycleFatigueMultiplier = cycleMultiplier,
            )
        }
        val checked = checkedDeferred.await()
        val eligible = if (checked.size >= 3) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                RecoveryEngine.selectCheckinMuscles(
                    states = states.values,
                    now = now,
                    exclude = checked,
                    limit = 3 - checked.size,
                )
            }
        }
        RecoveryOverview(
            muscles = states,
            eligibleForCheckin = eligible,
            checkedToday = checked,
            recentCheckins = recentDeferred.await(),
            recentFailureSets = failureDeferred.await(),
        )
    }

    override suspend fun submitCheckin(
        muscleId: String,
        predictedRecovery: Double,
        perceivedRecovery: Double?,
        isAccurate: Boolean,
        reason: CheckinReason?,
        note: String?,
        today: LocalDate,
        now: Instant,
    ) {
        submitCheckins(
            entries = listOf(
                CheckinSubmission(
                    muscleId = muscleId,
                    predictedRecovery = predictedRecovery,
                    perceivedRecovery = perceivedRecovery,
                    isAccurate = isAccurate,
                    reason = reason,
                    note = note,
                ),
            ),
            today = today,
            now = now,
        )
    }

    override suspend fun submitCheckins(
        entries: List<CheckinSubmission>,
        today: LocalDate,
        now: Instant,
    ) {
        if (entries.isEmpty()) return
        database.withTransaction {
            entries.forEach { entry ->
                processCheckin(entry, today, now)
            }
        }
        AchievementEvaluator.evaluate(database, now, today)
    }

    override suspend fun updateCheckin(
        checkinId: String,
        isAccurate: Boolean,
        perceivedRecovery: Double?,
        reason: CheckinReason?,
        note: String?,
        now: Instant,
    ) {
        database.withTransaction {
            val existing = recoveryDao.getCheckinById(checkinId) ?: return@withTransaction
            val normalizedReason = if (isAccurate) null else (reason ?: CheckinReason.NO_REASON)
            val updated = existing.copy(
                perceivedRecovery = if (isAccurate) existing.predictedRecovery else perceivedRecovery,
                isAccurate = isAccurate,
                reasonCode = normalizedReason,
                note = if (isAccurate) null else note?.trim()?.takeIf { it.isNotEmpty() },
            )
            recoveryDao.deleteCalibrationEventsForCheckin(checkinId)
            recoveryDao.upsertCheckin(updated)
            recomputeCalibration(existing.muscleId, now)
        }
    }

    override suspend fun deleteCheckin(checkinId: String, now: Instant) {
        database.withTransaction {
            val existing = recoveryDao.getCheckinById(checkinId) ?: return@withTransaction
            recoveryDao.deleteCalibrationEventsForCheckin(checkinId)
            recoveryDao.deleteCheckinById(checkinId)
            recomputeCalibration(existing.muscleId, now)
        }
    }

    /** Recalcula la calibración del músculo desde sus check-ins restantes. */
    private suspend fun recomputeCalibration(muscleId: String, now: Instant) {
        val checkins = recoveryDao.getCheckinsForMuscle(muscleId)
        var halfLife = RecoveryEngine.defaultHalfLife(muscleId)
        var stimulusScale = 1.0
        var hasAdjustment = false
        var previousDirection = 0
        checkins.forEach { checkin ->
            if (CheckinEngine.shouldCalibrate(checkin.isAccurate, checkin.reasonCode)) {
                val perceived = checkin.perceivedRecovery ?: return@forEach
                val direction = CheckinEngine.errorDirection(checkin.predictedRecovery, perceived)
                val update = CheckinEngine.directCalibration(
                    currentHalfLife = halfLife,
                    currentStimulusScale = stimulusScale,
                    predictedRecovery = checkin.predictedRecovery,
                    perceivedRecovery = perceived,
                    previousErrorDirection = previousDirection,
                )
                halfLife = update.halfLifeAfter
                stimulusScale = update.stimulusScaleAfter
                if (update.changed) hasAdjustment = true
                if (direction != 0) previousDirection = direction
            }
        }
        if (hasAdjustment) {
            recoveryDao.upsertCalibrations(
                listOf(
                    RecoveryCalibrationEntity(
                        muscleId = muscleId,
                        halfLifeHours = halfLife,
                        stimulusScale = stimulusScale,
                        updatedAt = now,
                        modelVersion = RecoveryEngine.MODEL_VERSION,
                    ),
                ),
            )
        } else {
            recoveryDao.deleteCalibration(muscleId)
        }
    }

    private suspend fun processCheckin(
        entry: CheckinSubmission,
        today: LocalDate,
        now: Instant,
    ) {
        val muscleId = entry.muscleId
        val predictedRecovery = entry.predictedRecovery
        val perceivedRecovery = entry.perceivedRecovery
        val isAccurate = entry.isAccurate
        val reason = entry.reason
        val note = entry.note
        val normalizedReason = if (isAccurate) null else (reason ?: CheckinReason.NO_REASON)
        if (normalizedReason != null && normalizedReason != CheckinReason.NO_REASON) {
            val merged = CheckinEngine.mergeContext(
                existing = recoveryDao.getContext(today),
                reason = normalizedReason,
                today = today,
                now = now,
            )
            if (merged.updated && merged.context != null) {
                recoveryDao.upsertContext(merged.context)
            }
        }
        val checkinId = UUID.randomUUID().toString()
        val checkin = DailyCheckinEntity(
            id = checkinId,
            localDate = today,
            muscleId = muscleId,
            predictedRecovery = predictedRecovery,
            perceivedRecovery = perceivedRecovery,
            isAccurate = isAccurate,
            reasonCode = normalizedReason,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = now,
        )
        recoveryDao.upsertCheckin(checkin)

        val calibration = recoveryDao.getCalibration(muscleId)
        val currentHalfLife = calibration?.halfLifeHours ?: RecoveryEngine.defaultHalfLife(muscleId)
        val currentScale = calibration?.stimulusScale ?: 1.0
        val previousDirection = CheckinEngine.lastErrorDirection(
            recoveryDao.getCheckinsForMuscle(muscleId).filter { it.id != checkinId },
        )

        if (isAccurate) {
            recoveryDao.insertCalibrationEvent(
                CalibrationEventEntity(
                    id = UUID.randomUUID().toString(),
                    createdAt = now,
                    muscleId = muscleId,
                    eventType = CalibrationEventType.CHECKIN_ACCURATE,
                    checkinId = checkinId,
                    predictedRecovery = predictedRecovery,
                    perceivedRecovery = perceivedRecovery ?: predictedRecovery,
                    halfLifeBefore = currentHalfLife,
                    halfLifeAfter = currentHalfLife,
                    stimulusScaleBefore = currentScale,
                    stimulusScaleAfter = currentScale,
                ),
            )
        } else if (perceivedRecovery != null && CheckinEngine.shouldCalibrate(isAccurate, normalizedReason)) {
            // El ajuste se aplica solo a este músculo (y, si viene de grupo, a sus partes),
            // nunca como contexto global para el resto del cuerpo. Si hay motivo contextual,
            // explica la diferencia y no recalibra: solo se guarda el porcentaje del momento.
            val update = CheckinEngine.directCalibration(
                currentHalfLife = currentHalfLife,
                currentStimulusScale = currentScale,
                predictedRecovery = predictedRecovery,
                perceivedRecovery = perceivedRecovery,
                previousErrorDirection = previousDirection,
            )
            if (update.changed) {
                recoveryDao.upsertCalibrations(
                    listOf(
                        RecoveryCalibrationEntity(
                            muscleId = muscleId,
                            halfLifeHours = update.halfLifeAfter,
                            stimulusScale = update.stimulusScaleAfter,
                            updatedAt = now,
                            modelVersion = RecoveryEngine.MODEL_VERSION,
                        ),
                    ),
                )
            }
            val auditNote = note?.trim()?.takeIf { it.isNotEmpty() }
            recoveryDao.insertCalibrationEvent(
                CalibrationEventEntity(
                    id = UUID.randomUUID().toString(),
                    createdAt = now,
                    muscleId = muscleId,
                    eventType = CalibrationEventType.CHECKIN_NO_REASON,
                    checkinId = checkinId,
                    predictedRecovery = predictedRecovery,
                    perceivedRecovery = perceivedRecovery,
                    halfLifeBefore = update.halfLifeBefore,
                    halfLifeAfter = update.halfLifeAfter,
                    stimulusScaleBefore = update.stimulusScaleBefore,
                    stimulusScaleAfter = update.stimulusScaleAfter,
                    note = auditNote,
                ),
            )
        }
    }
}
