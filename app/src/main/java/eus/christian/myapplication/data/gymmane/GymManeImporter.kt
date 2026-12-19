package eus.christian.myapplication.data.gymmane

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.PlanDao
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.dao.ProgressDao
import eus.christian.myapplication.core.database.dao.StepsDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.database.entity.BodyWeightLogEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanScheduleDayEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import eus.christian.myapplication.core.database.entity.PrRecordEntity
import eus.christian.myapplication.core.database.entity.SessionExerciseEntity
import eus.christian.myapplication.core.database.entity.SessionSetEntity
import eus.christian.myapplication.core.database.entity.SetLogEntity
import eus.christian.myapplication.core.database.entity.StepDayEntity
import eus.christian.myapplication.core.database.entity.UserProfileEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.domain.engine.PrCalculator
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.ProgressionMode
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.StepSource
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.model.UnitSystem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.round
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class GymManeImportSummary(
    val format: String,
    val plansCreated: Int = 0,
    val planSessionsCreated: Int = 0,
    val planExercisesCreated: Int = 0,
    val planSetsCreated: Int = 0,
    val sessionsImported: Int = 0,
    val sessionsSkipped: Int = 0,
    val setsImported: Int = 0,
    val weightLogsImported: Int = 0,
    val stepDaysImported: Int = 0,
    val profileUpdated: Boolean = false,
    val unmatchedExercises: List<String> = emptyList(),
)

@Singleton
class GymManeImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val exerciseDao: ExerciseDao,
    private val planDao: PlanDao,
    private val workoutDao: WorkoutDao,
    private val profileDao: ProfileDao,
    private val stepsDao: StepsDao,
    private val progressDao: ProgressDao,
    private val preferences: AppPreferences,
    private val clock: AppClock,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun importFromUri(uri: Uri): GymManeImportSummary = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes()
        } ?: error("No se pudo abrir el archivo")
        if (bytes.isEmpty()) error("El archivo está vacío")
        if (bytes.size > MAX_IMPORT_BYTES) error("El archivo es demasiado grande para importarlo")
        importBytes(bytes)
    }

    suspend fun importBytes(bytes: ByteArray): GymManeImportSummary = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) error("El archivo está vacío")
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            val jsonText = readGymManeJsonFromZip(bytes)
            importBackup(json.decodeFromString(GymManeBackup.serializer(), jsonText), "ZIP")
        } else {
            val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            val trimmed = text.trimStart()
            when {
                trimmed.startsWith("{") ->
                    importBackup(json.decodeFromString(GymManeBackup.serializer(), text), "JSON")
                trimmed.contains("date", ignoreCase = true) &&
                    trimmed.contains("exercise", ignoreCase = true) &&
                    trimmed.contains("reps", ignoreCase = true) -> importCsv(text)
                else -> error("Formato no reconocido. Usa el backup .zip de GymMane, gymmane.json o su CSV.")
            }
        }
    }

    private fun readGymManeJsonFromZip(bytes: ByteArray): String {
        var fallback: String? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.substringAfterLast('/').lowercase(Locale.ROOT)
                    if (name == "gymmane.json") return readZipEntry(zip)
                    if (name.endsWith(".json") && fallback == null) fallback = readZipEntry(zip)
                }
                entry = zip.nextEntry
            }
        }
        return fallback ?: error("El ZIP no contiene gymmane.json")
    }

    private fun readZipEntry(zip: ZipInputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = zip.read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private suspend fun loadGymManeNames(backup: GymManeBackup?): Map<String, String> {
        val names = mutableMapOf<String, String>()
        runCatching {
            context.assets.open("import/gymmane_exercises.json").bufferedReader(Charsets.UTF_8).use { reader ->
                json.decodeFromString<Map<String, String>>(reader.readText())
            }
        }.getOrNull()?.let { names.putAll(it) }
        backup?.sessions?.forEach { session ->
            session.ex.forEach { exercise ->
                val id = exercise.id?.takeIf { it.isNotBlank() }
                val name = exercise.n?.takeIf { it.isNotBlank() }
                if (id != null && name != null) names[id] = name
            }
        }
        return names
    }

    private suspend fun importBackup(backup: GymManeBackup, format: String): GymManeImportSummary {
        val factor = if (backup.units?.lowercase(Locale.ROOT) in setOf("lb", "lbs", "pound", "pounds")) LB_PER_KG else 1.0
        val names = loadGymManeNames(backup)
        val resolver = GymManeExerciseResolver(exerciseDao.getAllBasic(), names)
        val now = clock.now()
        val today = clock.today()
        val unmatched = mutableSetOf<String>()
        val counters = PlanCounters()
        val routineRefs = mutableMapOf<String, Pair<String, String>>()

        val profileUpdated = importProfile(backup.profile, backup.units, factor, now)
        val weightCount = importWeightLogs(backup, factor, now)
        val stepsCount = importSteps(backup, now)
        importPlans(backup, names, resolver, now, today, counters, routineRefs, unmatched)
        val importedSessions = buildBackupSessions(backup, names, factor)
        val sessionResult = importSessions(importedSessions, resolver, routineRefs, unmatched)

        if (backup.steps?.days?.isNotEmpty() == true) {
            runCatching { preferences.setStepsTrackingEnabled(true) }
        }
        runCatching { eus.christian.myapplication.data.AchievementEvaluator.evaluate(database, now, today) }
        return GymManeImportSummary(
            format = format,
            plansCreated = counters.plans,
            planSessionsCreated = counters.sessions,
            planExercisesCreated = counters.exercises,
            planSetsCreated = counters.sets,
            sessionsImported = sessionResult.imported,
            sessionsSkipped = sessionResult.skipped,
            setsImported = sessionResult.sets,
            weightLogsImported = weightCount,
            stepDaysImported = stepsCount,
            profileUpdated = profileUpdated,
            unmatchedExercises = unmatched.sorted(),
        )
    }

    private suspend fun importProfile(profile: GymManeProfile?, units: String?, factor: Double, now: Instant): Boolean {
        if (profile == null) return false
        val existing = profileDao.getProfile()
        val sex = when (profile.sex?.trim()?.lowercase(Locale.ROOT)) {
            "male", "m", "hombre", "gizonezkoa" -> Sex.MALE
            "female", "f", "mujer", "emakumezkoa" -> Sex.FEMALE
            else -> existing?.sex ?: Sex.UNSPECIFIED
        }
        val birthDate = profile.born?.let { runCatching { LocalDate.of(it, 1, 1) }.getOrNull() }
        val height = profile.h?.takeIf { it > 50.0 && it < 260.0 }
        val name = profile.name?.trim()?.takeIf { it.isNotEmpty() }
        val base = existing ?: UserProfileEntity(
            id = "local",
            displayName = "",
            createdAt = now,
            updatedAt = now,
        )
        val unitSystem = when (units?.trim()?.lowercase(Locale.ROOT)) {
            "lb", "lbs", "pound", "pounds" -> UnitSystem.IMPERIAL
            "kg", "kgs", "metric" -> UnitSystem.METRIC
            else -> base.units
        }
        val updated = base.copy(
            displayName = base.displayName.ifBlank { name ?: "Atleta" },
            sex = if (base.sex == Sex.UNSPECIFIED) sex else base.sex,
            birthDate = base.birthDate ?: birthDate,
            heightCm = base.heightCm ?: height,
            units = unitSystem,
            updatedAt = now,
        )
        if (updated != base) {
            profileDao.upsertProfile(updated)
            return true
        }
        return false
    }

    private suspend fun importWeightLogs(backup: GymManeBackup, factor: Double, now: Instant): Int {
        var count = 0
        backup.bodyweight.forEachIndexed { index, entry ->
            val date = parseDate(entry.d)?.first ?: return@forEachIndexed
            val weight = ((entry.kg ?: entry.w) ?: return@forEachIndexed) * factor
            if (weight !in 20.0..400.0) return@forEachIndexed
            val measuredAt = parseDate(entry.d)?.second ?: date.atStartOfDay(ZoneId.systemDefault()).toInstant()
            val id = "gymmane-bw-${date}-$index"
            profileDao.insertBodyWeight(
                BodyWeightLogEntity(
                    id = id,
                    measuredAt = measuredAt,
                    localDate = date,
                    weightKg = round2(weight),
                    note = "Importado de GymMane",
                ),
            )
            count++
        }
        return count
    }

    private suspend fun importSteps(backup: GymManeBackup, now: Instant): Int {
        val steps = backup.steps ?: return 0
        var count = 0
        steps.days.forEach { (dateText, value) ->
            val date = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return@forEach
            if (value < 0) return@forEach
            stepsDao.upsertDay(
                StepDayEntity(
                    localDate = date,
                    steps = value,
                    source = StepSource.SENSOR,
                    updatedAt = now,
                ),
            )
            count++
        }
        steps.on?.let { enabled -> runCatching { preferences.setStepsTrackingEnabled(enabled) } }
        steps.goal?.takeIf { it > 0 }?.let { goal ->
            runCatching { preferences.setStepGoals(goal, goal * 7) }
        }
        return count
    }

    private data class PlanCounters(
        var plans: Int = 0,
        var sessions: Int = 0,
        var exercises: Int = 0,
        var sets: Int = 0,
    )

    private data class MappedRoutineExercise(
        val gymManeId: String,
        val catalogId: String,
        val catalogName: String,
        val sets: Int,
    )

    private suspend fun importPlans(
        backup: GymManeBackup,
        names: Map<String, String>,
        resolver: GymManeExerciseResolver,
        now: Instant,
        today: LocalDate,
        counters: PlanCounters,
        routineRefs: MutableMap<String, Pair<String, String>>,
        unmatched: MutableSet<String>,
    ) {
        val routines = backup.routines.filter { it.id.isNotBlank() && it.n.isNotBlank() }
        if (routines.isEmpty()) return
        var activeAssigned = planDao.getActivePlan() != null
        val rotationRoutineIds = backup.rotationIds.filter { id -> routines.any { it.id == id } }
        if (backup.rotation && rotationRoutineIds.isNotEmpty()) {
            val name = routines.mapNotNull { it.g?.trim()?.takeIf(String::isNotEmpty) }.distinct()
                .joinToString(" · ").ifBlank { "GymMane" }
            val activated = createCyclicPlan(
                name = name,
                routines = routines,
                rotationIds = backup.rotationIds,
                rotationNext = backup.rotationNext,
                names = names,
                resolver = resolver,
                now = now,
                today = today,
                activate = !activeAssigned,
                counters = counters,
                routineRefs = routineRefs,
                unmatched = unmatched,
            )
            if (activated) activeAssigned = true
        } else {
            routines.groupBy { it.g?.trim()?.takeIf(String::isNotEmpty) ?: "GymMane" }
                .forEach { (groupName, groupRoutines) ->
                    val activated = createFixedPlan(
                        groupName = groupName,
                        routines = groupRoutines,
                        weeklyPlan = backup.weeklyPlan,
                        names = names,
                        resolver = resolver,
                        now = now,
                        today = today,
                        activate = !activeAssigned,
                        counters = counters,
                        routineRefs = routineRefs,
                        unmatched = unmatched,
                    )
                    if (activated) activeAssigned = true
                }
        }
    }

    private suspend fun createCyclicPlan(
        name: String,
        routines: List<GymManeRoutine>,
        rotationIds: List<String>,
        rotationNext: String?,
        names: Map<String, String>,
        resolver: GymManeExerciseResolver,
        now: Instant,
        today: LocalDate,
        activate: Boolean,
        counters: PlanCounters,
        routineRefs: MutableMap<String, Pair<String, String>>,
        unmatched: MutableSet<String>,
    ): Boolean {
        val planId = "gymmane-rotation-${slug(name)}"
        if (planDao.getPlan(planId) != null) {
            linkExistingPlanSessions(planId, routines, routineRefs)
            return false
        }
        database.withTransaction {
            planDao.upsertPlan(
                PlanEntity(
                    id = planId,
                    name = name,
                    description = "Importado de GymMane",
                    scheduleType = ScheduleType.CYCLIC_ROTATION,
                    isActive = activate,
                    activeSince = if (activate) today else null,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            counters.plans++
            routines.forEachIndexed { index, routine ->
                insertPlanSession(planId, routine, index, names, resolver, counters, routineRefs, unmatched)
            }
            val sourceSteps = rotationIds.ifEmpty { routines.map { it.id } }
            val steps = mutableListOf<PlanCycleStepEntity>()
            var nextIndex = 0
            sourceSteps.forEach { id ->
                val stepOrder = steps.size
                if (id.startsWith("rest", ignoreCase = true)) {
                    steps.add(
                        PlanCycleStepEntity(
                            id = UUID.randomUUID().toString(),
                            planId = planId,
                            orderIndex = stepOrder,
                            stepType = StepType.REST,
                            planSessionId = null,
                            label = "Descanso",
                        ),
                    )
                    if (id == rotationNext) nextIndex = stepOrder
                } else {
                    val ref = routineRefs[id]
                    if (ref != null && ref.first == planId) {
                        steps.add(
                            PlanCycleStepEntity(
                                id = UUID.randomUUID().toString(),
                                planId = planId,
                                orderIndex = stepOrder,
                                stepType = StepType.WORKOUT,
                                planSessionId = ref.second,
                            ),
                        )
                        if (id == rotationNext) nextIndex = stepOrder
                    }
                }
            }
            if (steps.isNotEmpty()) {
                planDao.upsertCycleSteps(steps)
                val next = if (rotationNext != null && sourceSteps.any { it == rotationNext }) nextIndex else 0
                planDao.upsertCycleState(
                    PlanCycleStateEntity(
                        planId = planId,
                        nextStepIndex = next.coerceIn(0, steps.lastIndex),
                        nextDate = today,
                        startedAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }
        return activate
    }

    private suspend fun createFixedPlan(
        groupName: String,
        routines: List<GymManeRoutine>,
        weeklyPlan: Map<String, String>,
        names: Map<String, String>,
        resolver: GymManeExerciseResolver,
        now: Instant,
        today: LocalDate,
        activate: Boolean,
        counters: PlanCounters,
        routineRefs: MutableMap<String, Pair<String, String>>,
        unmatched: MutableSet<String>,
    ): Boolean {
        val planId = "gymmane-fixed-${slug(groupName)}"
        if (planDao.getPlan(planId) != null) {
            linkExistingPlanSessions(planId, routines, routineRefs)
            return false
        }
        database.withTransaction {
            planDao.upsertPlan(
                PlanEntity(
                    id = planId,
                    name = groupName,
                    description = "Importado de GymMane",
                    scheduleType = ScheduleType.FIXED_WEEKDAYS,
                    isActive = activate,
                    activeSince = if (activate) today else null,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            counters.plans++
            routines.forEachIndexed { index, routine ->
                insertPlanSession(planId, routine, index, names, resolver, counters, routineRefs, unmatched)
            }
            val days = (1..7).map { day ->
                val routineId = weeklyPlan.entries.firstOrNull { (key, value) ->
                    key.toIntOrNull() == day && routines.any { it.id == value }
                }?.value
                val ref = routineId?.let { routineRefs[it] }
                if (ref != null && ref.first == planId) {
                    PlanScheduleDayEntity(
                        id = UUID.randomUUID().toString(),
                        planId = planId,
                        dayOfWeek = day,
                        stepType = StepType.WORKOUT,
                        planSessionId = ref.second,
                    )
                } else {
                    PlanScheduleDayEntity(
                        id = UUID.randomUUID().toString(),
                        planId = planId,
                        dayOfWeek = day,
                        stepType = StepType.REST,
                        planSessionId = null,
                    )
                }
            }
            planDao.upsertScheduleDays(days)
        }
        return activate
    }

    private suspend fun linkExistingPlanSessions(
        planId: String,
        routines: List<GymManeRoutine>,
        routineRefs: MutableMap<String, Pair<String, String>>,
    ) {
        val existingSessions = planDao.getSessions(planId)
        routines.forEach { routine ->
            existingSessions.firstOrNull { it.name == routine.n }?.let { session ->
                routineRefs[routine.id] = planId to session.id
            }
        }
    }

    private suspend fun insertPlanSession(
        planId: String,
        routine: GymManeRoutine,
        orderIndex: Int,
        names: Map<String, String>,
        resolver: GymManeExerciseResolver,
        counters: PlanCounters,
        routineRefs: MutableMap<String, Pair<String, String>>,
        unmatched: MutableSet<String>,
    ) {
        val mapped = mutableListOf<MappedRoutineExercise>()
        routine.ex.forEach { gymManeId ->
            val sourceName = names[gymManeId] ?: gymManeId
            val resolved = resolver.resolve(gymManeId, names[gymManeId])
            if (resolved == null) {
                unmatched.add(sourceName)
            } else {
                mapped.add(
                    MappedRoutineExercise(
                        gymManeId = gymManeId,
                        catalogId = resolved.first,
                        catalogName = resolved.second,
                        sets = (routine.s[gymManeId] ?: 3).coerceIn(1, 10),
                    ),
                )
            }
        }
        if (mapped.isEmpty()) return
        val sessionId = UUID.randomUUID().toString()
        planDao.upsertSession(
            PlanSessionEntity(
                id = sessionId,
                planId = planId,
                name = routine.n.trim(),
                orderIndex = orderIndex,
                type = SessionType.STRENGTH,
                notes = "Importado de GymMane",
            ),
        )
        counters.sessions++
        routineRefs[routine.id] = planId to sessionId
        mapped.forEachIndexed { exIndex, mappedEx ->
            val planExerciseId = UUID.randomUUID().toString()
            planDao.upsertExercises(
                listOf(
                    PlanExerciseEntity(
                        id = planExerciseId,
                        planSessionId = sessionId,
                        exerciseId = mappedEx.catalogId,
                        orderIndex = exIndex,
                        restSec = 120,
                        targetRir = 2,
                        progressionEnabled = true,
                        progressionMode = ProgressionMode.AUTO,
                        weightIncrementKg = null,
                    ),
                ),
            )
            val sets = (0 until mappedEx.sets).map { setIndex ->
                PlanSetEntity(
                    id = UUID.randomUUID().toString(),
                    planExerciseId = planExerciseId,
                    setIndex = setIndex,
                    repMin = 8,
                    repMax = 12,
                    targetWeightKg = null,
                    targetRir = 2,
                    isWarmup = false,
                    isPerSide = false,
                )
            }
            planDao.upsertSets(sets)
            counters.exercises++
            counters.sets += sets.size
        }
    }

    private data class ImportSet(
        val reps: Int,
        val weightKg: Double,
        val warmup: Boolean,
        val perSide: Boolean,
        val note: String?,
        val repsRight: Int? = null,
    )

    private data class ImportExercise(
        val gymManeId: String?,
        val name: String,
        val sets: List<ImportSet>,
    )

    private data class ImportSession(
        val localDate: LocalDate,
        val startedAt: Instant,
        val durationSec: Int,
        val routineId: String?,
        val sessionName: String,
        val exercises: List<ImportExercise>,
    )

    private data class MappedExercise(
        val exerciseId: String,
        val exerciseName: String,
        val sets: List<ImportSet>,
    )

    private data class SessionImportResult(
        val imported: Int,
        val skipped: Int,
        val sets: Int,
    )

    private fun buildBackupSessions(
        backup: GymManeBackup,
        names: Map<String, String>,
        factor: Double,
    ): List<ImportSession> {
        val routineNames = backup.routines.associate { it.id to it.n }
        return backup.sessions.mapNotNull { session ->
            val parsed = parseDate(session.d) ?: return@mapNotNull null
            val (localDate, startedAt) = parsed
            val exercises = session.ex.mapNotNull { ex ->
                val name = ex.n?.takeIf { it.isNotBlank() }
                    ?: ex.id?.let { names[it] }
                    ?: return@mapNotNull null
                val sets = ex.s.mapNotNull { set ->
                    val sided = set.rl != null || set.rr != null
                    val left = set.rl ?: set.r ?: set.rr ?: return@mapNotNull null
                    val right = set.rr ?: set.rl ?: set.r ?: left
                    if (left <= 0 || right <= 0) return@mapNotNull null
                    ImportSet(
                        reps = left,
                        weightKg = round2((set.w ?: 0.0) * factor),
                        warmup = set.k == 1,
                        perSide = sided,
                        note = set.note?.trim()?.takeIf { it.isNotEmpty() },
                        repsRight = if (sided) right else null,
                    )
                }
                if (sets.isEmpty()) null else ImportExercise(ex.id, name, sets)
            }
            if (exercises.isEmpty()) return@mapNotNull null
            ImportSession(
                localDate = localDate,
                startedAt = startedAt,
                durationSec = (session.dur ?: 0).coerceAtLeast(0),
                routineId = session.r,
                sessionName = session.n?.takeIf { it.isNotBlank() }
                    ?: session.r?.let { routineNames[it] }
                    ?: "GymMane",
                exercises = exercises,
            )
        }
    }

    private suspend fun importCsv(text: String): GymManeImportSummary {
        val sessions = parseCsvSessions(text)
        if (sessions.isEmpty()) error("El CSV no contiene series válidas")
        val names = loadGymManeNames(null)
        val resolver = GymManeExerciseResolver(exerciseDao.getAllBasic(), names)
        val unmatched = mutableSetOf<String>()
        val result = importSessions(sessions, resolver, emptyMap(), unmatched)
        runCatching { eus.christian.myapplication.data.AchievementEvaluator.evaluate(database, clock.now(), clock.today()) }
        return GymManeImportSummary(
            format = "CSV",
            sessionsImported = result.imported,
            sessionsSkipped = result.skipped,
            setsImported = result.sets,
            unmatchedExercises = unmatched.sorted(),
        )
    }

    private fun parseCsvSessions(text: String): List<ImportSession> {
        val rawRows = parseCsv(text)
        if (rawRows.size < 2) return emptyList()
        val header = rawRows.first().mapIndexed { index, value ->
            (if (index == 0) value.removePrefix("\uFEFF") else value).trim().lowercase(Locale.ROOT)
        }
        fun column(vararg names: String): Int? =
            names.firstNotNullOfOrNull { name -> header.indexOf(name).takeIf { it >= 0 } }

        val dateIndex = column("date", "fecha") ?: error("Falta la columna date en el CSV")
        val exerciseIndex = column("exercise", "ejercicio") ?: error("Falta la columna exercise en el CSV")
        val repsIndex = column("reps", "repeticiones") ?: error("Falta la columna reps en el CSV")
        val weightIndex = column("weight_kg", "peso_kg", "weight")
        val setIndex = column("set", "serie")
        val typeIndex = column("set_type", "tipo")
        val noteIndex = column("note", "nota")
        val durationIndex = column("duration_s", "duracion_s")

        data class CsvRow(val date: LocalDate, val exercise: String, val setOrder: Int, val set: ImportSet, val durationSec: Int?)

        val grouped = LinkedHashMap<LocalDate, LinkedHashMap<String, MutableList<Pair<Int, ImportSet>>>>()
        val durations = mutableMapOf<LocalDate, Int>()
        rawRows.drop(1).forEach { row ->
            fun value(index: Int?): String = index?.let { row.getOrNull(it)?.trim().orEmpty() }.orEmpty()
            val date = runCatching { LocalDate.parse(value(dateIndex).take(10)) }.getOrNull() ?: return@forEach
            val exercise = value(exerciseIndex).takeIf { it.isNotBlank() } ?: return@forEach
            val reps = value(repsIndex).toIntOrNull() ?: return@forEach
            if (reps <= 0) return@forEach
            val weight = parseDouble(value(weightIndex)) ?: 0.0
            if (weight < 0.0) return@forEach
            val type = value(typeIndex).lowercase(Locale.ROOT)
            val warmup = type.contains("warmup") || type.contains("calentamiento")
            val note = value(noteIndex).takeIf { it.isNotEmpty() }
            val setOrder = if (setIndex != null) value(setIndex).toIntOrNull() ?: Int.MAX_VALUE else Int.MAX_VALUE
            val parsedDuration = value(durationIndex).toIntOrNull()?.takeIf { it > 0 }
            if (parsedDuration != null) {
                durations[date] = maxOf(durations[date] ?: 0, parsedDuration)
            }
            val set = ImportSet(reps, round2(weight), warmup, perSide = false, note = note)
            grouped.getOrPut(date) { LinkedHashMap() }
                .getOrPut(exercise) { mutableListOf() }
                .add(setOrder to set)
        }

        return grouped.map { (date, exercisesByName) ->
            val exercises = exercisesByName.map { (name, setsWithOrder) ->
                ImportExercise(
                    gymManeId = null,
                    name = name,
                    sets = setsWithOrder.sortedBy { it.first }.map { it.second },
                )
            }
            ImportSession(
                localDate = date,
                startedAt = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                durationSec = durations[date] ?: 0,
                routineId = null,
                sessionName = "GymMane",
                exercises = exercises,
            )
        }.sortedBy { it.localDate }
    }

    private fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<MutableList<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row.add(field.toString())
                        field.clear()
                    }
                    '\r' -> Unit
                    '\n' -> {
                        row.add(field.toString())
                        field.clear()
                        if (row.any { it.isNotBlank() }) rows.add(row)
                        row = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }

    private suspend fun importSessions(
        sessions: List<ImportSession>,
        resolver: GymManeExerciseResolver,
        routineRefs: Map<String, Pair<String, String>>,
        unmatched: MutableSet<String>,
    ): SessionImportResult {
        var imported = 0
        var skipped = 0
        var totalSets = 0
        val signaturesByDate = mutableMapOf<LocalDate, MutableSet<String>>()
        val prCache: MutableMap<String, MutableList<PrRecordEntity>> =
            progressDao.getAllPrs().groupBy { it.exerciseId }
                .mapValues { it.value.toMutableList() }
                .toMutableMap()
        sessions.sortedWith(compareBy({ it.localDate }, { it.startedAt })).forEach { session ->
            val mappedExercises = mutableListOf<MappedExercise>()
            session.exercises.forEach { exercise ->
                val resolved = resolver.resolve(exercise.gymManeId, exercise.name)
                if (resolved == null) {
                    unmatched.add(exercise.name)
                    return@forEach
                }
                if (exercise.sets.isNotEmpty()) {
                    mappedExercises.add(
                        MappedExercise(
                            exerciseId = resolved.first,
                            exerciseName = resolved.second,
                            sets = exercise.sets,
                        ),
                    )
                }
            }
            if (mappedExercises.isEmpty()) {
                skipped++
                return@forEach
            }
            val signatures = signaturesByDate.getOrPut(session.localDate) {
                existingSignatures(session.localDate)
            }
            val signature = buildSignature(session.localDate, mappedExercises)
            if (signature in signatures) {
                skipped++
                return@forEach
            }
            val sessionSets = insertImportedSession(session, mappedExercises, routineRefs, prCache)
            signatures.add(signature)
            imported++
            totalSets += sessionSets
        }
        return SessionImportResult(imported = imported, skipped = skipped, sets = totalSets)
    }

    private suspend fun insertImportedSession(
        session: ImportSession,
        mappedExercises: List<MappedExercise>,
        routineRefs: Map<String, Pair<String, String>>,
        prCache: MutableMap<String, MutableList<PrRecordEntity>>,
    ): Int {
        var setCount = 0
        val ref = session.routineId?.let { routineRefs[it] }
        val sessionId = UUID.randomUUID().toString()
        val duration = session.durationSec.coerceAtLeast(0)
        val finishedAt = session.startedAt.plusSeconds(duration.toLong())
        database.withTransaction {
            workoutDao.upsertSession(
                WorkoutSessionEntity(
                    id = sessionId,
                    occurrenceId = null,
                    planId = ref?.first,
                    planSessionId = ref?.second,
                    sessionName = session.sessionName.takeIf { it.isNotBlank() } ?: "GymMane",
                    startedAt = session.startedAt,
                    finishedAt = finishedAt,
                    status = SessionStatus.COMPLETED,
                    notes = "Importado de GymMane",
                    localDate = session.localDate,
                    createdAt = session.startedAt,
                    updatedAt = finishedAt,
                ),
            )
            mappedExercises.forEachIndexed { exIndex, exercise ->
                val sessionExerciseId = UUID.randomUUID().toString()
                workoutDao.upsertSessionExercises(
                    listOf(
                        SessionExerciseEntity(
                            id = sessionExerciseId,
                            workoutSessionId = sessionId,
                            exerciseId = exercise.exerciseId,
                            nameSnapshot = exercise.exerciseName,
                            orderIndex = exIndex,
                            restSec = 120,
                        ),
                    ),
                )
                exercise.sets.forEachIndexed { setIndex, set ->
                    val sessionSetId = UUID.randomUUID().toString()
                    workoutDao.upsertSessionSets(
                        listOf(
                            SessionSetEntity(
                                id = sessionSetId,
                                sessionExerciseId = sessionExerciseId,
                                setIndex = setIndex,
                                repMin = set.reps,
                                repMax = set.reps,
                                targetWeightKg = set.weightKg,
                                targetRir = null,
                                isWarmup = set.warmup,
                                isExtraAdded = false,
                                isPerSide = set.perSide,
                            ),
                        ),
                    )
                    val logId = UUID.randomUUID().toString()
                    workoutDao.upsertSetLogs(
                        listOf(
                            SetLogEntity(
                                id = logId,
                                sessionSetId = sessionSetId,
                                weightKg = set.weightKg,
                                reps = set.reps,
                                repsRight = set.repsRight,
                                rir = null,
                                completed = true,
                                completedAt = finishedAt,
                                notes = set.note,
                            ),
                        ),
                    )
                    setCount++
                    if (!set.warmup) {
                        val effectiveReps = if (set.perSide) {
                            minOf(set.reps, set.repsRight ?: set.reps)
                        } else {
                            set.reps
                        }
                        recordImportedPr(
                            exerciseId = exercise.exerciseId,
                            weightKg = set.weightKg,
                            reps = effectiveReps,
                            achievedAt = finishedAt,
                            localDate = session.localDate,
                            sessionId = sessionId,
                            setLogId = logId,
                            prCache = prCache,
                        )
                    }
                }
            }
        }
        return setCount
    }

    private suspend fun recordImportedPr(
        exerciseId: String,
        weightKg: Double,
        reps: Int,
        achievedAt: Instant,
        localDate: LocalDate,
        sessionId: String,
        setLogId: String,
        prCache: MutableMap<String, MutableList<PrRecordEntity>>,
    ) {
        if (weightKg <= 0.0 || reps <= 0) return
        val existing = prCache.getOrPut(exerciseId) { mutableListOf() }
        suspend fun insert(type: PrType, value: Double, estimated: Boolean) {
            val record = PrRecordEntity(
                id = UUID.randomUUID().toString(),
                exerciseId = exerciseId,
                type = type,
                value = value,
                weightKg = weightKg,
                reps = reps,
                rir = null,
                estimated = estimated,
                achievedAt = achievedAt,
                localDate = localDate,
                workoutSessionId = sessionId,
                setLogId = setLogId,
            )
            progressDao.insertPr(record)
            existing.add(record)
        }
        val maxWeight = existing.filter { it.type == PrType.MAX_WEIGHT }.maxOfOrNull { it.value } ?: 0.0
        if (weightKg > maxWeight) insert(PrType.MAX_WEIGHT, weightKg, estimated = false)
        val e1rm = PrCalculator.estimatedOneRepMax(weightKg, reps, null)
        if (e1rm != null) {
            val maxE1rm = existing.filter { it.type == PrType.MAX_E1RM }.maxOfOrNull { it.value } ?: 0.0
            if (e1rm > maxE1rm) insert(PrType.MAX_E1RM, e1rm, estimated = true)
        }
        val maxReps = existing
            .filter { it.type == PrType.MAX_REPS && abs(it.weightKg - weightKg) < 0.01 }
            .maxOfOrNull { it.value } ?: 0.0
        if (reps > maxReps) insert(PrType.MAX_REPS, reps.toDouble(), estimated = false)
    }

    private suspend fun existingSignatures(date: LocalDate): MutableSet<String> {
        val result = mutableSetOf<String>()
        workoutDao.getCompletedSessionsForDate(date).forEach { session ->
            val grouped = sortedMapOf<String, MutableList<String>>()
            workoutDao.getSessionExercises(session.id).forEach { exercise ->
                val sets = workoutDao.getSessionSets(exercise.id).mapNotNull { set ->
                    val log = workoutDao.getSetLog(set.id)
                    if (log?.completed != true) return@mapNotNull null
                    val reps = log.reps ?: set.repMin
                    val weight = log.weightKg ?: set.targetWeightKg ?: 0.0
                    "${round2(weight)}:$reps:${if (set.isWarmup) 1 else 0}"
                }
                grouped.getOrPut(exercise.exerciseId) { mutableListOf() }.addAll(sets)
            }
            val signature = date.toString() + "|" + grouped.entries.joinToString(";") { (id, sets) ->
                "$id=${sets.sorted().joinToString(",")}"
            }
            result.add(signature)
        }
        return result
    }

    private fun buildSignature(date: LocalDate, exercises: List<MappedExercise>): String {
        val grouped = exercises.groupBy { it.exerciseId }.toSortedMap()
        return date.toString() + "|" + grouped.entries.joinToString(";") { (id, list) ->
            val sets = list.flatMap { it.sets }
                .map { "${round2(it.weightKg)}:${it.reps}:${if (it.warmup) 1 else 0}" }
                .sorted()
            "$id=${sets.joinToString(",")}"
        }
    }

    private fun parseDate(value: String?): Pair<LocalDate, Instant>? {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val date = runCatching { LocalDate.parse(raw.take(10)) }.getOrNull() ?: return null
        val instant = runCatching { Instant.parse(raw) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(raw).atZone(ZoneId.systemDefault()).toInstant() }.getOrNull()
            ?: date.atStartOfDay(ZoneId.systemDefault()).toInstant()
        return date to instant
    }

    private fun parseDouble(value: String): Double? {
        val text = value.trim()
        if (text.isEmpty()) return null
        return text.replace(',', '.').toDoubleOrNull()
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0

    private fun slug(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .ifEmpty { "gymmane" }

    companion object {
        private const val LB_PER_KG = 0.45359237
        private const val MAX_IMPORT_BYTES = 50 * 1024 * 1024
    }
}
