package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.core.database.entity.ContextLogEntity
import eus.christian.myapplication.core.database.entity.RecoveryCalibrationEntity
import eus.christian.myapplication.domain.model.CardioRecoveryInput
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.MuscleRecovery
import eus.christian.myapplication.domain.model.RecoverySetInput
import eus.christian.myapplication.domain.model.RecoveryStatus
import java.time.Duration
import java.time.Instant
import kotlin.math.exp
import kotlin.math.ln

object RecoveryEngine {
    const val BASE_STIMULUS = 5.0
    const val CAPACITY = 100.0
    const val MODEL_VERSION = 1
    const val DEFAULT_RECOVERY_HOURS = 3.0 * 24.0
    const val MAX_FATIGUE_HOURS = 7.0 * 24.0
    const val PARTIAL_THRESHOLD = 60.0
    const val FAILURE_SETS_WARNING_THRESHOLD = 3
    /**
     * Solo se etiqueta como "Recuperado" al estar prácticamente al 100 %
     * (el porcentaje mostrado se redondea a entero). Un 90 % sigue siendo
     * recuperación parcial: aún queda fatiga residual.
     */
    const val RECOVERED_THRESHOLD = 99.5

    private val LARGE_MUSCLES = setOf("chest", "upper-back", "quadriceps", "hamstring", "gluteal", "lower-back")
    private val SMALL_MUSCLES = setOf(
        "calves", "gastrocnemius", "soleus", "tibialis", "neck", "levator-scapulae",
        "adductors", "gracilis",
    )

    /** Subgrupos que heredan visualmente la recuperación del músculo padre si no tienen fatiga propia. */
    /** Miembros que forman cada grupo muscular mostrado en el mapa. */
    private val GROUP_MEMBERS = mapOf(
        "chest" to listOf("upper-chest", "lower-chest", "pectoralis-minor"),
        "abs" to listOf("upper-abs", "lower-abs", "transverse-abdominis"),
        "quadriceps" to listOf("central-quad", "inner-quad", "outer-quad"),
        "deltoids" to listOf("lateral-deltoid", "front-deltoid", "rear-deltoid"),
        "trapezius" to listOf("upper-trapezius", "middle-trapezius", "lower-trapezius"),
        "calves" to listOf("gastrocnemius", "soleus"),
        "biceps" to listOf(
            "biceps-long-head", "biceps-short-head", "brachialis", "coracobrachialis",
        ),
        "triceps" to listOf("triceps-long-head", "triceps-lateral-head", "triceps-medial-head"),
        "forearm" to listOf("forearm-anterior", "forearm-posterior", "forearm-lateral"),
        "hamstring" to listOf(
            "semitendinosus", "semimembranosus",
            "biceps-femoris-long-head", "biceps-femoris-short-head",
        ),
        "gluteal" to listOf("gluteus-maximus", "gluteus-medius", "gluteus-minimus"),
        "upper-back" to listOf("latissimus-dorsi", "teres-major", "teres-minor", "infraspinatus"),
        "rhomboids" to listOf("rhomboid-major", "rhomboid-minor"),
        "lower-back" to listOf(
            "erector-spinae", "quadratus-lumborum", "multifidus", "psoas-major",
        ),
    )

    private val SUBGROUP_PARENT = mapOf(
        "upper-chest" to "chest",
        "lower-chest" to "chest",
        "pectoralis-minor" to "chest",
        "central-quad" to "quadriceps",
        "inner-quad" to "quadriceps",
        "outer-quad" to "quadriceps",
        "hip-flexors" to "quadriceps",
        "upper-abs" to "abs",
        "lower-abs" to "abs",
        "transverse-abdominis" to "abs",
        "front-deltoid" to "deltoids",
        "rear-deltoid" to "deltoids",
        "lateral-deltoid" to "deltoids",
        "upper-trapezius" to "trapezius",
        "middle-trapezius" to "trapezius",
        "lower-trapezius" to "trapezius",
        "gastrocnemius" to "calves",
        "soleus" to "calves",
        "serratus" to "obliques",
        "adductors" to "hamstring",
        "biceps-long-head" to "biceps",
        "biceps-short-head" to "biceps",
        "brachialis" to "biceps",
        "coracobrachialis" to "biceps",
        "triceps-long-head" to "triceps",
        "triceps-lateral-head" to "triceps",
        "triceps-medial-head" to "triceps",
        "forearm-anterior" to "forearm",
        "forearm-posterior" to "forearm",
        "forearm-lateral" to "forearm",
        "semitendinosus" to "hamstring",
        "semimembranosus" to "hamstring",
        "biceps-femoris-long-head" to "hamstring",
        "biceps-femoris-short-head" to "hamstring",
        "gluteus-maximus" to "gluteal",
        "gluteus-medius" to "gluteal",
        "gluteus-minimus" to "gluteal",
        "latissimus-dorsi" to "upper-back",
        "teres-major" to "upper-back",
        "teres-minor" to "upper-back",
        "infraspinatus" to "upper-back",
        "rhomboid-major" to "rhomboids",
        "rhomboid-minor" to "rhomboids",
        "erector-spinae" to "lower-back",
        "quadratus-lumborum" to "lower-back",
        "multifidus" to "lower-back",
        "psoas-major" to "lower-back",
    )

    private val MUSCLE_TO_GROUP: Map<String, String> = buildMap {
        GROUP_MEMBERS.forEach { (group, members) ->
            members.forEach { member -> put(member, group) }
        }
    }

    /** Devuelve el grupo al que pertenece un músculo o subparte, si existe. */
    fun groupIdFor(muscleId: String): String? =
        if (GROUP_MEMBERS.containsKey(muscleId)) muscleId else MUSCLE_TO_GROUP[muscleId]

    /** Estado cualitativo derivado del porcentaje; no se marca recuperado en 90 %. */
    fun recoveryStatus(recoveryPercent: Double): RecoveryStatus = when {
        recoveryPercent >= RECOVERED_THRESHOLD -> RecoveryStatus.RECOVERED
        recoveryPercent >= PARTIAL_THRESHOLD -> RecoveryStatus.PARTIAL
        else -> RecoveryStatus.FATIGUED
    }

    /** Recuperación general del grupo: media de las recuperaciones de sus partes presentes. */
    fun groupRecovery(states: Map<String, MuscleRecovery>, groupId: String): MuscleRecovery? {
        val members = GROUP_MEMBERS[groupId] ?: return states[groupId]
        val present = members.mapNotNull { states[it] }
        if (present.isEmpty()) return states[groupId]
        val averageRecovery = present.map { it.recoveryPercent }.average()
        val status = recoveryStatus(averageRecovery)
        return MuscleRecovery(
            muscleId = groupId,
            recoveryPercent = averageRecovery,
            fatigue = present.map { it.fatigue }.average(),
            status = status,
            lastTrainedAt = present.mapNotNull { it.lastTrainedAt }.maxOrNull(),
        )
    }

    fun defaultHalfLife(muscleId: String): Double = when (muscleId) {
        in LARGE_MUSCLES -> 72.0
        in SMALL_MUSCLES -> 36.0
        else -> 48.0
    }

    fun rirFactor(rir: Int?): Double = when {
        rir == null -> 1.0
        rir <= 0 -> 1.45
        rir == 1 -> 1.30
        rir == 2 -> 1.18
        rir == 3 -> 1.07
        rir == 4 -> 1.0
        else -> 0.90
    }

    fun repFactor(reps: Int?): Double {
        if (reps == null || reps <= 0) return 1.0
        return 1.0 + (reps - 8).coerceIn(-4, 16) * 0.016
    }

    /**
     * Ajuste extra para cargas bajas con series cerca del fallo: las series largas
     * (más repeticiones) a RIR bajo acumulan más fatiga metabólica y recuperan más lento.
     * La carga relativa se aproxima con reps+RIR (Epley); si no hay RIR, no se aplica.
     */
    fun loadEffortFactor(reps: Int?, effectiveRir: Int?): Double {
        if (reps == null || reps <= 0 || effectiveRir == null) return 1.0
        val rir = effectiveRir.coerceIn(0, 10)
        val repsToFailure = (reps + rir).coerceAtLeast(1)
        val estimatedRelativeLoad = 1.0 / (1.0 + repsToFailure / 30.0)
        val lowLoad = ((0.72 - estimatedRelativeLoad) / 0.20).coerceIn(0.0, 1.0)
        val nearFailure = ((2.5 - rir) / 2.5).coerceIn(0.0, 1.0)
        return 1.0 + 0.16 * lowLoad * nearFailure
    }

    fun contextMultiplier(context: ContextLogEntity?): Double {
        if (context == null) return 1.0
        var multiplier = 1.0
        if (context.sleepAdequate == false) multiplier *= 0.75
        if (context.caloriesAdequate == false) multiplier *= 0.80
        if (context.extraEffort == true) multiplier *= 0.85
        if (context.stress == true) multiplier *= 0.85
        if (context.illness == true) multiplier *= 0.70
        return multiplier.coerceAtLeast(0.50)
    }

    fun cardioIntensityFactor(intensity: Intensity): Double = when (intensity) {
        Intensity.LOW -> 0.5
        Intensity.MODERATE -> 1.0
        Intensity.HIGH -> 1.5
        Intensity.MAX -> 2.0
    }

    fun cardioDistribution(type: CardioType): Map<String, Double> = when (type) {
        CardioType.RUNNING, CardioType.WALKING, CardioType.STAIR_STEPPER, CardioType.HIIT -> mapOf(
            "quadriceps" to 0.35,
            "calves" to 0.25,
            "gluteal" to 0.20,
            "hamstring" to 0.15,
            "abs" to 0.05,
        )
        CardioType.CYCLING, CardioType.STATIONARY_BIKE, CardioType.ELLIPTICAL -> mapOf(
            "quadriceps" to 0.40,
            "gluteal" to 0.20,
            "hamstring" to 0.15,
            "calves" to 0.15,
            "abs" to 0.10,
        )
        CardioType.SWIMMING, CardioType.ROWING -> mapOf(
            "upper-back" to 0.25,
            "triceps" to 0.15,
            "abs" to 0.15,
            "quadriceps" to 0.15,
            "gluteal" to 0.15,
            "hamstring" to 0.15,
        )
        CardioType.OTHER -> mapOf(
            "quadriceps" to 0.40,
            "gluteal" to 0.30,
            "abs" to 0.30,
        )
    }

    fun computeMuscleRecovery(
        now: Instant,
        muscleIds: List<String>,
        sets: List<RecoverySetInput>,
        cardio: List<CardioRecoveryInput>,
        calibrations: Map<String, RecoveryCalibrationEntity>,
        context: ContextLogEntity?,
        cycleFatigueMultiplier: Double = 1.0,
    ): Map<String, MuscleRecovery> {
        val contextMultiplier = contextMultiplier(context)
        val cycleFactor = cycleFatigueMultiplier.coerceIn(0.75, 1.35)
        val setsByMuscle = sets.groupBy { it.muscleId }
        val preparedCardio = cardio.map { entry ->
            Triple(
                entry,
                cardioDistribution(entry.type),
                Duration.between(entry.performedAt, now).toMillis() / 3_600_000.0,
            )
        }

        return muscleIds.associateWith { muscleId ->
            val parentId = SUBGROUP_PARENT[muscleId]
            val ownCalibration = calibrations[muscleId]
            val parentCalibration = parentId?.let { calibrations[it] }
            val referenceId = if (ownCalibration != null) muscleId else (parentId ?: muscleId)
            val baseHalfLife = defaultHalfLife(referenceId)
            val calibration = ownCalibration ?: parentCalibration
            val halfLife = (calibration?.halfLifeHours ?: baseHalfLife).coerceIn(24.0, 120.0)
            val stimulusScale = (calibration?.stimulusScale ?: 1.0).coerceIn(0.6, 1.5)
            // Multiplicador contextual sobre la velocidad de decaimiento: <1 ralentiza la recuperación.
            val tauHours = (halfLife / ln(2.0)) / contextMultiplier
            // Por defecto una sesión se recupera del todo en 3 días; los check-ins calibran la
            // duración (proporcional a la vida media) con el límite fisiológico de 7 días.
            val horizonHours = (DEFAULT_RECOVERY_HOURS * (halfLife / baseHalfLife))
                .coerceIn(24.0, MAX_FATIGUE_HOURS)
            var fatigue = 0.0
            var lastTrainedAt: Instant? = null

            // Si la parte recibe estímulo directo (reparto por dominancia), se usa solo ese estímulo;
            // si no, hereda el del músculo padre para conservar compatibilidad con datos agregados.
            val ownSets = setsByMuscle[muscleId].orEmpty()
            val parentSets = parentId?.let { setsByMuscle[it].orEmpty() }.orEmpty()
            val effectiveSets = when {
                parentId == null -> ownSets
                ownSets.isNotEmpty() -> ownSets
                parentSets.isNotEmpty() -> parentSets
                else -> emptyList()
            }
            effectiveSets.forEach { input ->
                val hours = Duration.between(input.completedAt, now).toMillis() / 3_600_000.0
                if (hours < 0 || hours >= horizonHours) return@forEach
                val effectiveRir = input.rir ?: input.targetRir
                val stimulus = BASE_STIMULUS *
                    input.implication *
                    rirFactor(effectiveRir) *
                    repFactor(input.reps) *
                    loadEffortFactor(input.reps, effectiveRir) *
                    (if (input.isWarmup) 0.2 else 1.0) *
                    (if (input.isPerSide) 2.0 else 1.0) *
                    stimulusScale
                val fadeOut = ((horizonHours - hours) / 24.0).coerceIn(0.0, 1.0)
                fatigue += stimulus * cycleFactor * exp(-hours / tauHours) * fadeOut
                if (lastTrainedAt == null || input.completedAt.isAfter(lastTrainedAt)) {
                    lastTrainedAt = input.completedAt
                }
            }

            preparedCardio.forEach { (entry, distribution, hours) ->
                val ownShare = distribution[muscleId] ?: 0.0
                val share = if (ownShare > 0.0) {
                    ownShare
                } else if (parentId != null) {
                    val parentShare = distribution[parentId] ?: 0.0
                    if (parentShare > 0.0) {
                        parentShare / (GROUP_MEMBERS[parentId]?.size ?: 1)
                    } else {
                        0.0
                    }
                } else {
                    0.0
                }
                if (share > 0.0) {
                    if (hours >= 0 && hours < horizonHours) {
                        val stimulus = 2.0 * cardioIntensityFactor(entry.intensity) * share * stimulusScale
                        val fadeOut = ((horizonHours - hours) / 24.0).coerceIn(0.0, 1.0)
                        fatigue += stimulus * cycleFactor * exp(-hours / tauHours) * fadeOut
                        if (lastTrainedAt == null || entry.performedAt.isAfter(lastTrainedAt)) {
                            lastTrainedAt = entry.performedAt
                        }
                    }
                }
            }

            val recovery = (100.0 * (1.0 - (fatigue / CAPACITY).coerceIn(0.0, 1.0))).coerceIn(0.0, 100.0)
            MuscleRecovery(
                muscleId = muscleId,
                recoveryPercent = recovery,
                fatigue = fatigue,
                status = recoveryStatus(recovery),
                lastTrainedAt = lastTrainedAt,
            )
        }
    }

    fun selectCheckinMuscles(
        states: Collection<MuscleRecovery>,
        now: Instant,
        exclude: Set<String> = emptySet(),
        limit: Int = 3,
    ): List<MuscleRecovery> {
        return states
            .asSequence()
            .filter { it.muscleId !in exclude }
            .filter { state ->
                val trainedRecently = state.lastTrainedAt?.let {
                    Duration.between(it, now).toHours() < 72
                } == true
                state.recoveryPercent < 90.0 || trainedRecently
            }
            .sortedBy { it.recoveryPercent }
            .take(limit)
            .toList()
    }
}
