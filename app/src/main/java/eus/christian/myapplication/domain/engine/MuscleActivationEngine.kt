package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.util.TextNormalizer
import eus.christian.myapplication.domain.model.ExerciseRole

data class ExerciseActivationContext(
    val nameOriginal: String,
    val target: String = "",
    val muscleGroup: String? = null,
    val equipment: String = "",
    val category: String = "",
    val bodyPart: String = "",
)

data class MusclePartActivation(
    val muscleId: String,
    val coarseMuscleId: String,
    val role: ExerciseRole,
    val stimulus: Double,
)

data class MuscleStimulus(
    val muscleId: String,
    val implication: Double,
)

/**
 * Distribuye el estímulo de un ejercicio entre las partes de cada grupo muscular.
 *
 * - El estímulo total de cada músculo se reparte entre sus partes (suma = 1).
 * - Los músculos secundarios y estabilizadores reciben menos estímulo que un ejercicio
 *   que los trabaja como primarios (p. ej. tríceps en press de banca vs. extensión de tríceps).
 * - Los patrones (inclinado, declinado, elevación lateral, extensión de piernas, etc.)
 *   desplazan la dominancia hacia una parte concreta.
 */
object MuscleActivationEngine {
    val SUBPART_GROUPS: Map<String, List<String>> = mapOf(
        "chest" to listOf("upper-chest", "lower-chest"),
        "abs" to listOf("upper-abs", "lower-abs"),
        "quadriceps" to listOf("central-quad", "inner-quad", "outer-quad"),
        "deltoids" to listOf("front-deltoid", "lateral-deltoid", "rear-deltoid"),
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

    val SUBPART_PARENT: Map<String, String> = SUBPART_GROUPS.flatMap { (parent, parts) ->
        parts.map { it to parent }
    }.toMap()

    /**
     * Grupos que mezclan entradas de grupo completo con una única subparte regional:
     * una sola subparte representa al grupo y debe repartirse con su patrón anatómico.
     */
    private val REGIONAL_PATTERN_GROUPS = setOf("chest", "abs", "quadriceps")

    private const val SECONDARY_SCALE = 0.7
    private const val STABILIZER_SCALE = 0.5

    private fun normalize(value: String): String = TextNormalizer.normalize(value)

    private fun containsAny(text: String, vararg tokens: String): Boolean =
        tokens.any { text.contains(it) }

    private fun baseStimulus(role: ExerciseRole, coefficient: Double): Double {
        val safeCoefficient = coefficient.coerceIn(0.0, 1.0)
        val roleScale = when (role) {
            ExerciseRole.PRIMARY -> 1.0
            ExerciseRole.SECONDARY -> SECONDARY_SCALE
            ExerciseRole.STABILIZER -> STABILIZER_SCALE
        }
        return safeCoefficient * roleScale
    }

    private fun isSquatPattern(name: String): Boolean =
        !containsAny(name, "calf", "calves", "stretch") &&
            containsAny(name, "squat", "lunge", "leg press", "step up", "split squat", "pistol")

    private fun isDeadliftPattern(name: String): Boolean =
        containsAny(name, "deadlift", "romanian", "rdl")

    private fun isStiffLegDeadlift(name: String): Boolean =
        containsAny(name, "stiff leg", "straight leg", "romanian", "single leg", "rdl")

    private fun isHingePattern(name: String): Boolean =
        isDeadliftPattern(name) || containsAny(name, "hip thrust", "glute bridge", "good morning")

    private fun patternMultiplier(
        name: String,
        coarseMuscleId: String,
        role: ExerciseRole,
    ): Double {
        return when (coarseMuscleId) {
            "deltoids" -> when {
                containsAny(name, "incline", "inclined", "inclinad") -> 1.2
                containsAny(name, "decline", "declined", "declinad") -> 0.65
                containsAny(name, "bench press", "chest press", "push up", "pushup") -> 0.85
                else -> 1.0
            }
            "triceps" -> when {
                containsAny(name, "bench press", "chest press") -> 0.9
                containsAny(name, "push up", "pushup") -> 0.85
                else -> 1.0
            }
            "quadriceps" -> when {
                role == ExerciseRole.SECONDARY && isSquatPattern(name) -> 2.0
                role == ExerciseRole.SECONDARY && isDeadliftPattern(name) && !isStiffLegDeadlift(name) -> 1.8
                else -> 1.0
            }
            "gluteal" -> when {
                role == ExerciseRole.SECONDARY && (isSquatPattern(name) || isHingePattern(name)) -> 1.8
                else -> 1.0
            }
            "hamstring" -> when {
                role == ExerciseRole.SECONDARY && isSquatPattern(name) -> 1.4
                role == ExerciseRole.SECONDARY && isHingePattern(name) -> 1.8
                else -> 1.0
            }
            else -> 1.0
        }
    }

    private fun distribution(name: String, coarseMuscleId: String): Map<String, Double> {
        val parts = SUBPART_GROUPS[coarseMuscleId] ?: return mapOf(coarseMuscleId to 1.0)
        return when (coarseMuscleId) {
            "chest" -> chestDistribution(name)
            "deltoids" -> deltoidDistribution(name)
            "quadriceps" -> quadricepsDistribution(name)
            "abs" -> absDistribution(name)
            "trapezius" -> trapeziusDistribution(name)
            "calves" -> calvesDistribution(name)
            "biceps" -> bicepsDistribution(name)
            "triceps" -> tricepsDistribution(name)
            "forearm" -> forearmDistribution(name)
            "hamstring" -> hamstringDistribution(name)
            "gluteal" -> glutealDistribution(name)
            "upper-back" -> upperBackDistribution(name)
            "rhomboids" -> rhomboidDistribution(name)
            "lower-back" -> lowerBackDistribution(name)
            else -> parts.associateWith { 1.0 / parts.size }
        }
    }

    private fun chestDistribution(name: String): Map<String, Double> {
        val upperShare = when {
            containsAny(name, "upper chest", "upper-chest") -> 0.78
            containsAny(name, "incline", "inclined", "inclinad") -> 0.72
            containsAny(name, "decline", "declined", "declinad") -> 0.22
            containsAny(name, "dip") -> 0.32
            containsAny(name, "fly", "apertura", "crossover", "cross over") -> 0.42
            containsAny(name, "push up", "pushup") -> 0.38
            else -> 0.32
        }.coerceIn(0.15, 0.85)
        return mapOf(
            "upper-chest" to upperShare,
            "lower-chest" to 1.0 - upperShare,
        )
    }

    private fun deltoidDistribution(name: String): Map<String, Double> {
        val weights = when {
            containsAny(name, "rear", "face pull", "posterior") ||
                containsAny(name, "reverse fly", "reverse pec", "reverse row") ||
                (name.contains("reverse") && !containsAny(name, "bench", "press", "grip", "incline", "decline")) ->
                Triple(0.10, 0.15, 0.75)
            containsAny(name, "lateral raise", "side raise", "side delt") -> Triple(0.10, 0.80, 0.10)
            containsAny(name, "front raise") -> Triple(0.75, 0.20, 0.05)
            containsAny(name, "upright row") -> Triple(0.30, 0.55, 0.15)
            containsAny(
                name, "overhead", "military press", "shoulder press", "push press", "arnold",
                "behind head", "behind neck", "bradford", "handstand", "pike",
            ) -> Triple(0.45, 0.47, 0.08)
            containsAny(name, "row", "pulldown", "pull up", "pullup", "chin up") ->
                Triple(0.15, 0.25, 0.60)
            containsAny(
                name, "bench", "chest press", "push up", "pushup", "dip", "floor press",
                "hammer press", "reverse grip press", "wide grip press",
            ) || (containsAny(name, "incline", "decline") && containsAny(name, "press", "push", "fly")) ->
                Triple(0.70, 0.22, 0.08)
            containsAny(name, "fly", "crossover", "cross over", "pec deck") -> Triple(0.65, 0.25, 0.10)
            else -> Triple(0.45, 0.35, 0.20)
        }
        return mapOf(
            "front-deltoid" to weights.first,
            "lateral-deltoid" to weights.second,
            "rear-deltoid" to weights.third,
        )
    }

    private fun quadricepsDistribution(name: String): Map<String, Double> {
        val weights = when {
            containsAny(name, "leg extension", "extension de piernas") ->
                Triple(0.40, 0.35, 0.25)
            containsAny(name, "narrow", "close stance", "estrech") ->
                Triple(0.38, 0.20, 0.42)
            containsAny(name, "sumo", "wide stance", "ancho") ->
                Triple(0.38, 0.38, 0.24)
            containsAny(name, "sissy", "hack", "front squat", "split squat", "lunge", "pistol") ->
                Triple(0.40, 0.32, 0.28)
            else -> Triple(0.40, 0.25, 0.35)
        }
        return mapOf(
            "central-quad" to weights.first,
            "inner-quad" to weights.second,
            "outer-quad" to weights.third,
        )
    }

    private fun absDistribution(name: String): Map<String, Double> {
        val upperShare = when {
            containsAny(name, "leg raise", "knee raise", "reverse crunch", "v up", "v-up", "toes to bar", "hip raise", "hanging", "flutter", "scissor", "bicycle") -> 0.38
            containsAny(name, "crunch", "sit up", "sit-up", "curl up", "curl-up") -> 0.65
            containsAny(name, "plank", "rollout", "ab wheel", "hollow", "dead bug") -> 0.50
            else -> 0.55
        }
        return mapOf(
            "upper-abs" to upperShare,
            "lower-abs" to 1.0 - upperShare,
        )
    }

    private fun trapeziusDistribution(name: String): Map<String, Double> {
        val weights = when {
            containsAny(name, "shrug") -> Triple(0.60, 0.30, 0.10)
            containsAny(
                name, "row", "rear delt", "reverse fly", "face pull", "pulldown",
                "pull up", "pull-up", "lat ",
            ) -> Triple(0.20, 0.45, 0.35)
            containsAny(name, "overhead", "press", "raise") -> Triple(0.50, 0.30, 0.20)
            else -> Triple(0.40, 0.35, 0.25)
        }
        return mapOf(
            "upper-trapezius" to weights.first,
            "middle-trapezius" to weights.second,
            "lower-trapezius" to weights.third,
        )
    }

    /**
     * Gemelos: el gastrocnemio (biarticular) domina en extensión de rodilla
     * (de pie, saltos, carrera) y el sóleo en flexión de rodilla (sentado).
     */
    private fun calvesDistribution(name: String): Map<String, Double> {
        val soleusShare = when {
            containsAny(name, "seated", "sentad", "sentado") &&
                containsAny(name, "calf", "calves") -> 0.65
            containsAny(
                name, "standing", "donkey", "leg press", "squat", "jump", "run",
                "sprint", "walk", "step", "hike", "stair",
            ) -> 0.35
            else -> 0.45
        }
        return mapOf(
            "gastrocnemius" to 1.0 - soleusShare,
            "soleus" to soleusShare,
        )
    }

    /**
     * Bíceps braquial (cabeza larga y corta) y vecinos del compartimento anterior:
     * el braquial empuja en flexiones neutras/pronadas y el coracobraquial acompaña
     * la flexión/aducción del hombro en dominadas y tracciones.
     */
    private fun bicepsDistribution(name: String): Map<String, Double> {
        val (longHead, coraco, brachialis) = when {
            containsAny(name, "overhead", "behind head", "incline", "stretch") ->
                Triple(0.42, 0.20, 0.15)
            containsAny(
                name, "front raise", "shoulder", "press", "pull up", "pull-up", "pullup",
                "chin up", "chin-up", "chinup", "pulldown", "lat ", "row", "front lever",
            ) -> Triple(0.34, 0.24, 0.12)
            containsAny(name, "hammer", "neutral", "reverse", "pronat", "rope") ->
                Triple(0.35, 0.07, 0.26)
            containsAny(name, "concentration", "preacher", "drag", "spider") ->
                Triple(0.28, 0.07, 0.22)
            else -> Triple(0.35, 0.07, 0.18)
        }
        val shortHead = (1.0 - longHead - coraco - brachialis).coerceAtLeast(0.15)
        val total = longHead + shortHead + brachialis + coraco
        return mapOf(
            "biceps-long-head" to longHead / total,
            "biceps-short-head" to shortHead / total,
            "brachialis" to brachialis / total,
            "coracobrachialis" to coraco / total,
        )
    }

    /**
     * Tríceps: la cabeza larga cruza el hombro y gana protagonismo por encima de la
     * cabeza; la lateral destaca en extensiones/pushdowns y la medial sostiene casi
     * cualquier extensión de codo, especialmente dips y presses.
     */
    private fun tricepsDistribution(name: String): Map<String, Double> {
        val weights = when {
            containsAny(name, "overhead", "behind head", "incline", "lying", "skull", "kickback") ->
                Triple(0.50, 0.27, 0.23)
            containsAny(name, "dip", "bench press", "chest press", "push up", "pushup", "close grip") ->
                Triple(0.26, 0.29, 0.45)
            containsAny(name, "pushdown", "extension", "tricep") ->
                Triple(0.23, 0.42, 0.35)
            else -> Triple(0.35, 0.36, 0.29)
        }
        return mapOf(
            "triceps-long-head" to weights.first,
            "triceps-lateral-head" to weights.second,
            "triceps-medial-head" to weights.third,
        )
    }

    /**
     * Antebrazo por compartimentos: anterior (flexores/pronación), posterior
     * (extensores) y lateral (braquiorradial/supinación).
     */
    private fun forearmDistribution(name: String): Map<String, Double> {
        val weights = when {
            containsAny(
                name, "reverse wrist", "wrist extension", "palms down", "palm down",
                "extensor", "finger extension",
            ) -> Triple(0.20, 0.60, 0.20)
            containsAny(
                name, "wrist curl", "palms up", "palm up", "wrist flexion", "pronation", "pronat",
                "finger roll", "plate pinch", "gripper", "farmer", "farmers", "dead hang", "hang",
                "carry",
            ) -> Triple(0.55, 0.25, 0.20)
            containsAny(
                name, "hammer", "neutral grip", "reverse curl", "reverse grip curl", "supination",
                "supinat", "radial", "brachioradialis",
            ) -> Triple(0.22, 0.20, 0.58)
            containsAny(name, "curl", "chin", "pull", "row", "grip") -> Triple(0.40, 0.25, 0.35)
            else -> Triple(0.42, 0.33, 0.25)
        }
        return mapOf(
            "forearm-anterior" to weights.first,
            "forearm-posterior" to weights.second,
            "forearm-lateral" to weights.third,
        )
    }

    /**
     * Isquiotibiales: en bisagra/empuje de cadera dominan las cabezas biarticulares
     * (sobre todo la larga del bíceps femoral); en flexión de rodilla aislada la
     * corta del bíceps femoral y los mediales tienen más peso.
     */
    private fun hamstringDistribution(name: String): Map<String, Double> {
        val weights = when {
            containsAny(
                name, "leg curl", "hamstring curl", "knee curl", "ball curl", "inverse curl",
                "hamstring", "knee flexion", "leg flexion",
            ) -> listOf(0.28, 0.27, 0.21, 0.24)
            containsAny(
                name, "deadlift", "romanian", "rdl", "stiff", "good morning", "hip hinge",
                "hip extension",
            ) -> listOf(0.27, 0.29, 0.36, 0.08)
            containsAny(
                name, "squat", "lunge", "leg press", "step up", "hip thrust", "glute bridge",
                "bridge", "split squat", "pistol",
            ) -> listOf(0.30, 0.30, 0.28, 0.12)
            else -> listOf(0.28, 0.28, 0.28, 0.16)
        }
        return mapOf(
            "semitendinosus" to weights[0],
            "semimembranosus" to weights[1],
            "biceps-femoris-long-head" to weights[2],
            "biceps-femoris-short-head" to weights[3],
        )
    }

    /**
     * Glúteo: el mayor manda en extensión de cadera con carga; medio y menor
     * estabilizan la pelvis y aportan abducción/rotación en gestos laterales y unipodales.
     */
    private fun glutealDistribution(name: String): Map<String, Double> {
        val weights = when {
            containsAny(
                name, "hip abduction", "abduction", "clamshell", "fire hydrant", "monster walk",
                "lateral band", "side step", "side lying hip", "lateral lunge", "side lunge",
                "curtsy", "hip circle",
            ) -> Triple(0.24, 0.53, 0.23)
            containsAny(
                name, "hip thrust", "glute bridge", "bridge", "kickback", "hip extension",
                "pull through", "deadlift", "romanian", "rdl", "stiff leg", "good morning",
                "squat", "lunge", "step up", "leg press",
            ) -> Triple(0.66, 0.23, 0.11)
            containsAny(name, "single leg", "one leg", "one-legged", "walk", "run", "sprint", "balance") ->
                Triple(0.45, 0.37, 0.18)
            else -> Triple(0.55, 0.30, 0.15)
        }
        return mapOf(
            "gluteus-maximus" to weights.first,
            "gluteus-medius" to weights.second,
            "gluteus-minimus" to weights.third,
        )
    }

    /** Espalda alta: dorsal ancho dominante; redondo mayor, infraespinoso y redondo menor acompañan según el patrón. */
    private fun upperBackDistribution(name: String): Map<String, Double> {
        val (teresMajor, teresMinor, infraspinatus) = when {
            containsAny(name, "pullover", "pull over") -> Triple(0.42, 0.08, 0.10)
            containsAny(
                name, "close grip", "close-grip", "neutral", "parallel grip", "twin handle",
                "high row", "rear delt row", "rear deltoid row", "face pull",
            ) -> Triple(0.35, 0.10, 0.12)
            containsAny(name, "lat stretch", "stretch") -> Triple(0.18, 0.10, 0.08)
            else -> Triple(0.27, 0.07, 0.10)
        }
        return mapOf(
            "latissimus-dorsi" to 1.0 - teresMajor - teresMinor - infraspinatus,
            "teres-major" to teresMajor,
            "teres-minor" to teresMinor,
            "infraspinatus" to infraspinatus,
        )
    }

    /** Romboides: el mayor aporta la mayor parte de la retracción escapular y el menor acompaña arriba. */
    private fun rhomboidDistribution(name: String): Map<String, Double> = mapOf(
        "rhomboid-major" to 0.65,
        "rhomboid-minor" to 0.35,
    )

    /**
     * Espalda baja y profundos: erector de la columna en extensión/estabilización con carga,
     * cuadrado lumbar en inclinación lateral y estabilidad pélvica, multífidos en control
     * segmentario y psoas mayor en patrones de flexión de cadera y core.
     */
    private fun lowerBackDistribution(name: String): Map<String, Double> {
        val weights = when {
            containsAny(
                name, "leg raise", "knee raise", "hip raise", "sit up", "sit-up", "crunch", "v up",
                "v-up", "flutter", "scissor", "mountain climber", "hanging", "pike", "sprint",
                "run", "walk", "kick", "lunge",
            ) -> listOf(0.18, 0.12, 0.20, 0.50)
            containsAny(
                name, "side bend", "lateral", "side plank", "suitcase", "carry", "wood chop", "twist",
            ) -> listOf(0.25, 0.48, 0.15, 0.12)
            containsAny(
                name, "plank", "bridge", "stability", "balance", "stretch", "roll", "dead bug",
                "bird dog",
            ) -> listOf(0.28, 0.18, 0.38, 0.16)
            containsAny(
                name, "back extension", "hyperextension", "superman", "good morning", "deadlift",
                "romanian", "rdl", "stiff", "squat", "swing", "clean", "snatch", "row",
                "bent over", "pull",
            ) -> listOf(0.48, 0.13, 0.27, 0.12)
            else -> listOf(0.44, 0.16, 0.26, 0.14)
        }
        return mapOf(
            "erector-spinae" to weights[0],
            "quadratus-lumborum" to weights[1],
            "multifidus" to weights[2],
            "psoas-major" to weights[3],
        )
    }

    /** Partes musculares (hojas) con su estímulo efectivo para el ejercicio. */
    fun parts(
        context: ExerciseActivationContext,
        muscles: List<ExerciseMuscleEntity>,
    ): List<MusclePartActivation> {
        val byId = muscles.associateBy { it.muscleId }
        val normalizedName = normalize(context.nameOriginal)
        val presentGroups = byId.keys.filter { it in SUBPART_GROUPS }.toSet()
        val result = mutableListOf<MusclePartActivation>()
        byId.values.forEach { muscle ->
            val id = muscle.muscleId
            when {
                id in SUBPART_GROUPS -> {
                    val base = baseStimulus(muscle.role, muscle.coefficient) *
                        patternMultiplier(normalizedName, id, muscle.role)
                    if (base <= 0.0) return@forEach
                    distribution(normalizedName, id).forEach { (partId, share) ->
                        result.add(
                            MusclePartActivation(
                                muscleId = partId,
                                coarseMuscleId = id,
                                role = muscle.role,
                                stimulus = base * share,
                            ),
                        )
                    }
                }
                id in SUBPART_PARENT -> {
                    val parent = SUBPART_PARENT.getValue(id)
                    if (parent in presentGroups) return@forEach
                    val base = baseStimulus(muscle.role, muscle.coefficient) *
                        patternMultiplier(normalizedName, parent, muscle.role)
                    if (base > 0.0) {
                        // Grupos regionales que el catálogo a veces representa con su ID
                        // grueso y otras con una sola subparte (p. ej. upper-chest en press
                        // inclinado, lower-abs en elevación de piernas o central-quad como
                        // estabilizador): si solo aparece una subparte, se reparte con el
                        // mismo patrón anatómico que el grupo (72/28 en inclinado, 62/38 en
                        // elevación de piernas, 40/25/35 en cuádriceps, etc.).
                        val regionalLeafParts = if (parent in REGIONAL_PATTERN_GROUPS) {
                            SUBPART_GROUPS[parent].orEmpty().filter { it in byId.keys }
                        } else {
                            emptyList()
                        }
                        if (regionalLeafParts.size == 1) {
                            distribution(normalizedName, parent).forEach { (partId, share) ->
                                result.add(
                                    MusclePartActivation(
                                        muscleId = partId,
                                        coarseMuscleId = parent,
                                        role = muscle.role,
                                        stimulus = base * share,
                                    ),
                                )
                            }
                        } else {
                            result.add(
                                MusclePartActivation(
                                    muscleId = id,
                                    coarseMuscleId = parent,
                                    role = muscle.role,
                                    stimulus = base,
                                ),
                            )
                        }
                    }
                }
                else -> {
                    val base = baseStimulus(muscle.role, muscle.coefficient) *
                        patternMultiplier(normalizedName, id, muscle.role)
                    if (base > 0.0) {
                        result.add(
                            MusclePartActivation(
                                muscleId = id,
                                coarseMuscleId = id,
                                role = muscle.role,
                                stimulus = base,
                            ),
                        )
                    }
                }
            }
        }
        return result
            .groupBy { it.muscleId }
            .map { (id, items) ->
                val first = items.maxBy { it.stimulus }
                first.copy(
                    stimulus = items.sumOf { it.stimulus },
                    role = items.maxBy { rolePriority(it.role) }.role,
                )
            }
            .sortedByDescending { it.stimulus }
    }

    /**
     * Variante para la ficha del ejercicio: si el catálogo usa un grupo grueso
     * (`chest`, `quadriceps`, `abs`, `deltoids`), [parts] reparte el estímulo total
     * entre sus partes para recuperación/volumen. Para mostrar porcentajes por
     * parte coherentes con los grupos ya desglosados, se reescala cada grupo
     * grueso de modo que su parte dominante conserve el estímulo del grupo.
     */
    fun displayParts(
        context: ExerciseActivationContext,
        muscles: List<ExerciseMuscleEntity>,
    ): List<MusclePartActivation> {
        val activations = parts(context, muscles)
        val coarseGroups = muscles.map { it.muscleId }.filter { it in SUBPART_GROUPS }.toSet()
        if (coarseGroups.isEmpty()) return activations
        val factors = activations
            .filter { it.coarseMuscleId in coarseGroups }
            .groupBy { it.coarseMuscleId }
            .mapValues { (_, group) ->
                val maxStimulus = group.maxOf { it.stimulus }
                val total = group.sumOf { it.stimulus }
                if (maxStimulus > 0.0) total / maxStimulus else 1.0
            }
        return activations
            .map { part ->
                val factor = factors[part.coarseMuscleId]
                if (factor == null) part else part.copy(stimulus = part.stimulus * factor)
            }
            .sortedByDescending { it.stimulus }
    }

    private fun rolePriority(role: ExerciseRole): Int = when (role) {
        ExerciseRole.PRIMARY -> 3
        ExerciseRole.SECONDARY -> 2
        ExerciseRole.STABILIZER -> 1
    }

    /**
     * Estímulos que consume el motor de recuperación: incluye las partes y, para los grupos
     * con subpartes, una entrada del grupo completo para el estado agregado.
     */
    fun recoveryStimuli(
        context: ExerciseActivationContext,
        muscles: List<ExerciseMuscleEntity>,
    ): List<MuscleStimulus> {
        val activations = parts(context, muscles)
        if (activations.isEmpty()) return emptyList()
        val result = linkedMapOf<String, Double>()
        activations.groupBy { it.coarseMuscleId }.forEach { (coarseId, items) ->
            if (coarseId in SUBPART_GROUPS) {
                result[coarseId] = (result[coarseId] ?: 0.0) + items.sumOf { it.stimulus }
            }
            items.forEach { part ->
                result[part.muscleId] = (result[part.muscleId] ?: 0.0) + part.stimulus
            }
        }
        return result.map { (muscleId, implication) -> MuscleStimulus(muscleId, implication) }
    }

    /** Participación de cada parte muscular en el volumen de un ejercicio (suma de estímulos). */
    fun volumeShares(
        context: ExerciseActivationContext,
        muscles: List<ExerciseMuscleEntity>,
    ): Map<String, Double> =
        parts(context, muscles).associate { it.muscleId to it.stimulus }
}

/** Agrega volumen efectivo por parte muscular a partir de las series completadas. */
object MuscleVolumeEngine {
    data class VolumeSet(
        val exerciseId: String,
        val weightKg: Double?,
        val reps: Int?,
        val isPerSide: Boolean,
    )

    fun aggregate(
        sets: List<VolumeSet>,
        sharesByExercise: Map<String, Map<String, Double>>,
    ): Map<String, Double> {
        val result = mutableMapOf<String, Double>()
        sets.forEach { set ->
            val weight = set.weightKg ?: return@forEach
            val reps = set.reps ?: return@forEach
            if (weight <= 0.0 || reps <= 0) return@forEach
            val volume = weight * reps * if (set.isPerSide) 2.0 else 1.0
            sharesByExercise[set.exerciseId].orEmpty().forEach { (partId, share) ->
                if (share > 0.0) {
                    result[partId] = (result[partId] ?: 0.0) + volume * share
                }
            }
        }
        return result
    }
}
