package eus.christian.myapplication.data.backup

import android.content.ContentValues
import android.database.Cursor
import androidx.room.withTransaction
import eus.christian.myapplication.BuildConfig
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.domain.model.AppLanguage
import eus.christian.myapplication.domain.model.CycleSettings
import eus.christian.myapplication.domain.model.ThemeMode
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

enum class BackupImportMode { REPLACE, MERGE }

data class BackupPreview(
    val schemaVersion: Int,
    val exportedAt: String?,
    val appVersion: String?,
    val tableCounts: Map<String, Int>,
    val totalRows: Int,
    val settingsIncluded: Boolean,
) {
    val nonEmptyTables: Int get() = tableCounts.values.count { it > 0 }
}

data class BackupImportResult(
    val mode: BackupImportMode,
    val tableCounts: Map<String, Int>,
    val totalRows: Int,
)

class BackupFormatException(message: String) : Exception(message)

/**
 * Exporta e importa los datos de usuario en JSON.
 *
 * El catálogo base (ejercicios, traducciones y músculos) queda fuera del backup:
 * se gestiona con el catálogo empaquetado y no se sobrescribe. Las credenciales
 * de Supabase tampoco se incluyen, y `supabaseUserId` se limpia al exportar.
 */
@Singleton
class DataBackupManager @Inject constructor(
    private val database: AppDatabase,
    private val preferences: AppPreferences,
    private val clock: AppClock,
) {
    companion object {
        const val SCHEMA_VERSION = 1
        const val APP_ID = "PumpGrid"

        /** Orden de inserción seguro respecto a las claves foráneas. */
        val TABLE_ORDER: List<String> = listOf(
            "user_profile",
            "body_weight_log",
            "plans",
            "plan_sessions",
            "plan_schedule_days",
            "plan_cycle_steps",
            "plan_cycle_state",
            "plan_exercises",
            "plan_sets",
            "cardio_templates",
            "scheduled_occurrences",
            "workout_sessions",
            "session_exercises",
            "session_sets",
            "set_logs",
            "cardio_logs",
            "recovery_calibrations",
            "calibration_events",
            "daily_checkins",
            "context_logs",
            "pr_records",
            "step_days",
            "achievement_states",
        )
        private val TABLE_SET = TABLE_ORDER.toSet()
    }

    private val json = Json { prettyPrint = true }

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val tables = linkedMapOf<String, JsonElement>()
        TABLE_ORDER.forEach { table ->
            tables[table] = exportTable(table)
        }
        val root = buildJsonObject {
            put("schemaVersion", SCHEMA_VERSION)
            put("app", APP_ID)
            put("exportedAt", clock.now().toString())
            put("appVersion", BuildConfig.VERSION_NAME)
            put("settings", exportSettings())
            put("tables", JsonObject(tables))
        }
        json.encodeToString(JsonObject.serializer(), root)
    }

    suspend fun preview(jsonText: String): BackupPreview = withContext(Dispatchers.IO) {
        val parsed = parse(jsonText)
        BackupPreview(
            schemaVersion = parsed.schemaVersion,
            exportedAt = parsed.exportedAt,
            appVersion = parsed.appVersion,
            tableCounts = parsed.rowsByTable.mapValues { it.value.size },
            totalRows = parsed.rowsByTable.values.sumOf { it.size },
            settingsIncluded = parsed.settings != null,
        )
    }

    suspend fun importJson(jsonText: String, mode: BackupImportMode = BackupImportMode.REPLACE): BackupImportResult =
        withContext(Dispatchers.IO) {
            val parsed = parse(jsonText)
            database.withTransaction {
                val db = database.openHelper.writableDatabase
                if (mode == BackupImportMode.REPLACE) {
                    TABLE_ORDER.asReversed().forEach { table ->
                        db.execSQL("DELETE FROM \"$table\"")
                    }
                }
                TABLE_ORDER.forEach { table ->
                    val columns = parsed.columnsByTable.getValue(table)
                    parsed.rowsByTable[table].orEmpty().forEach { row ->
                        val values = ContentValues()
                        row.forEach { (column, element) ->
                            if (column !in columns) return@forEach
                            if (table == "user_profile" && column == "supabaseUserId") return@forEach
                            putContentValue(values, column, element)
                        }
                        if (table == "user_profile" && "supabaseUserId" in columns) {
                            values.putNull("supabaseUserId")
                        }
                        val result = db.insert(
                            table,
                            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE,
                            values,
                        )
                        if (result == -1L) {
                            throw BackupFormatException("No se pudo importar un registro de la tabla $table")
                        }
                    }
                }
            }
            database.invalidationTracker.refreshVersionsAsync()
            parsed.settings?.let { applySettings(it) }
            val counts = parsed.rowsByTable.mapValues { it.value.size }
            BackupImportResult(
                mode = mode,
                tableCounts = counts,
                totalRows = counts.values.sum(),
            )
        }

    private fun exportTable(table: String): JsonArray {
        val db = database.openHelper.readableDatabase
        val rows = mutableListOf<JsonElement>()
        db.query("SELECT * FROM \"$table\"").use { cursor ->
            val columns = cursor.columnNames
            while (cursor.moveToNext()) {
                rows.add(
                    buildJsonObject {
                        columns.forEachIndexed { index, column ->
                            val value = cursorValue(cursor, index)
                            if (table == "user_profile" && column == "supabaseUserId") {
                                put(column, JsonNull)
                            } else {
                                put(column, value)
                            }
                        }
                    },
                )
            }
        }
        return JsonArray(rows)
    }

    private fun cursorValue(cursor: Cursor, index: Int): JsonElement = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_NULL -> JsonNull
        Cursor.FIELD_TYPE_INTEGER -> JsonPrimitive(cursor.getLong(index))
        Cursor.FIELD_TYPE_FLOAT -> JsonPrimitive(cursor.getDouble(index))
        Cursor.FIELD_TYPE_STRING -> JsonPrimitive(cursor.getString(index))
        else -> throw BackupFormatException("Tipo de dato no soportado en la exportación")
    }

    private suspend fun exportSettings(): JsonObject = buildJsonObject {
        put("themeMode", preferences.themeMode.first().name)
        put("language", preferences.language.first().name)
        put("soundEnabled", preferences.soundEnabled.first())
        put("hapticsEnabled", preferences.hapticsEnabled.first())
        put("defaultRestSec", preferences.defaultRestSec.first())
        put("defaultTargetRir", preferences.defaultTargetRir.first())
        put("restAutoStart", preferences.restAutoStart.first())
        put("checkinReminderEnabled", preferences.checkinReminderEnabled.first())
        put("workoutNotificationsEnabled", preferences.workoutNotificationsEnabled.first())
        put("sessionReminderEnabled", preferences.sessionReminderEnabled.first())
        put("sessionReminderHour", preferences.sessionReminderHour.first())
        put("checkinReminderHour", preferences.checkinReminderHour.first())
        put("stepDailyGoal", preferences.stepDailyGoal.first())
        put("stepWeeklyGoal", preferences.stepWeeklyGoal.first())
        put("autoPublicStats", preferences.autoPublicStats.first())
        put("onboardingDone", preferences.onboardingDone.first())
        val cycle = preferences.cycleSettings.first()
        put("cycleSettings", buildJsonObject {
            put("enabled", cycle.enabled)
            putNullable("lastPeriodStart", cycle.lastPeriodStart?.toString())
            put("cycleLengthDays", cycle.cycleLengthDays)
            put("periodLengthDays", cycle.periodLengthDays)
            put("pregnancy", cycle.pregnancy)
            putNullable("pregnancyStart", cycle.pregnancyStart?.toString())
        })
    }

    private suspend fun applySettings(settings: JsonObject) {
        settings.string("themeMode")
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?.let { preferences.setThemeMode(it) }
        settings.string("language")
            ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?.let { preferences.setLanguage(it) }
        settings.bool("soundEnabled")?.let { preferences.setSoundEnabled(it) }
        settings.bool("hapticsEnabled")?.let { preferences.setHapticsEnabled(it) }
        settings.int("defaultRestSec")?.let { preferences.setDefaultRestSec(it) }
        settings.int("defaultTargetRir")?.let { preferences.setDefaultTargetRir(it) }
        settings.bool("restAutoStart")?.let { preferences.setRestAutoStart(it) }
        settings.bool("checkinReminderEnabled")?.let { preferences.setCheckinReminderEnabled(it) }
        settings.bool("workoutNotificationsEnabled")?.let { preferences.setWorkoutNotificationsEnabled(it) }
        settings.bool("sessionReminderEnabled")?.let { preferences.setSessionReminderEnabled(it) }
        settings.int("sessionReminderHour")?.let { preferences.setSessionReminderHour(it) }
        settings.int("checkinReminderHour")?.let { preferences.setCheckinReminderHour(it) }
        val dailyGoal = settings.int("stepDailyGoal")
        val weeklyGoal = settings.int("stepWeeklyGoal")
        if (dailyGoal != null && weeklyGoal != null) {
            preferences.setStepGoals(dailyGoal, weeklyGoal)
        }
        settings.bool("autoPublicStats")?.let { preferences.setAutoPublicStats(it) }
        settings.bool("onboardingDone")?.let { preferences.setOnboardingDone(it) }
        val cycleJson = settings["cycleSettings"] as? JsonObject ?: return
        val current = preferences.cycleSettings.first()
        fun cycleDate(key: String, fallback: LocalDate?): LocalDate? {
            if (key !in cycleJson) return fallback
            val element = cycleJson[key]
            if (element == null || element is JsonNull) return null
            return (element as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { value ->
                runCatching { LocalDate.parse(value) }.getOrNull()
            } ?: fallback
        }
        preferences.updateCycleSettings(
            CycleSettings(
                enabled = cycleJson.bool("enabled") ?: current.enabled,
                lastPeriodStart = cycleDate("lastPeriodStart", current.lastPeriodStart),
                cycleLengthDays = cycleJson.int("cycleLengthDays") ?: current.cycleLengthDays,
                periodLengthDays = cycleJson.int("periodLengthDays") ?: current.periodLengthDays,
                pregnancy = cycleJson.bool("pregnancy") ?: current.pregnancy,
                pregnancyStart = cycleDate("pregnancyStart", current.pregnancyStart),
            ),
        )
    }

    private fun parse(jsonText: String): ParsedBackup {
        val root = runCatching { Json.parseToJsonElement(jsonText) }
            .getOrElse { throw BackupFormatException("El archivo no es un JSON válido") }
        val rootObject = root as? JsonObject
            ?: throw BackupFormatException("El backup debe ser un objeto JSON")
        val schemaVersion = (rootObject["schemaVersion"] as? JsonPrimitive)?.intOrNull
            ?: throw BackupFormatException("Falta schemaVersion en el backup")
        if (schemaVersion != SCHEMA_VERSION) {
            throw BackupFormatException("Versión de backup no soportada: $schemaVersion")
        }
        val tablesObject = rootObject["tables"] as? JsonObject
            ?: throw BackupFormatException("Falta la sección tables en el backup")
        val missingTables = TABLE_ORDER.filter { it !in tablesObject }
        if (missingTables.isNotEmpty()) {
            throw BackupFormatException("Faltan tablas en el backup: ${missingTables.joinToString(", ")}")
        }
        val unknownTables = tablesObject.keys.filter { it !in TABLE_SET }
        if (unknownTables.isNotEmpty()) {
            throw BackupFormatException("Tablas desconocidas en el backup: ${unknownTables.joinToString(", ")}")
        }

        val rowsByTable = linkedMapOf<String, List<JsonObject>>()
        val columnsByTable = linkedMapOf<String, Set<String>>()
        TABLE_ORDER.forEach { table ->
            val columns = tableColumns(table)
            columnsByTable[table] = columns
            val array = tablesObject[table] as? JsonArray
                ?: throw BackupFormatException("La tabla $table debe ser una lista")
            val rows = array.map { element ->
                val row = element as? JsonObject
                    ?: throw BackupFormatException("Fila no válida en la tabla $table")
                row.forEach { (column, value) ->
                    if (column !in columns) {
                        throw BackupFormatException("Columna desconocida en $table: $column")
                    }
                    if (value is JsonObject || value is JsonArray) {
                        throw BackupFormatException("Valor no soportado en $table.$column")
                    }
                }
                row
            }
            rowsByTable[table] = rows
        }
        validateExerciseReferences(rowsByTable)
        val settings = rootObject["settings"]?.let { element ->
            element as? JsonObject
                ?: throw BackupFormatException("La sección settings no es válida")
        }
        return ParsedBackup(
            schemaVersion = schemaVersion,
            exportedAt = rootObject.string("exportedAt"),
            appVersion = rootObject.string("appVersion"),
            rowsByTable = rowsByTable,
            columnsByTable = columnsByTable,
            settings = settings,
        )
    }

    private fun tableColumns(table: String): Set<String> {
        val columns = linkedSetOf<String>()
        val db = database.openHelper.readableDatabase
        db.query("PRAGMA table_info(\"$table\")").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                columns.add(cursor.getString(nameIndex))
            }
        }
        return columns
    }

    private fun validateExerciseReferences(rowsByTable: Map<String, List<JsonObject>>) {
        val referenced = linkedSetOf<String>()
        for (table in listOf("plan_exercises", "session_exercises", "pr_records")) {
            rowsByTable[table].orEmpty().forEach { row ->
                val value = row["exerciseId"]
                if (value != null && value !is JsonNull) {
                    val exerciseId = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                        ?: throw BackupFormatException("exerciseId no válido en $table")
                    referenced.add(exerciseId)
                }
            }
        }
        if (referenced.isEmpty()) return
        val existing = linkedSetOf<String>()
        database.openHelper.readableDatabase.query("SELECT id FROM exercises").use { cursor ->
            while (cursor.moveToNext()) existing.add(cursor.getString(0))
        }
        val missing = referenced - existing
        if (missing.isNotEmpty()) {
            throw BackupFormatException(
                "Faltan ejercicios del catálogo: ${missing.sorted().joinToString(", ")}",
            )
        }
    }

    private fun putContentValue(values: ContentValues, column: String, element: JsonElement) {
        if (element is JsonNull) {
            values.putNull(column)
            return
        }
        val primitive = element as? JsonPrimitive
            ?: throw BackupFormatException("Valor no válido en $column")
        if (primitive.isString) {
            values.put(column, primitive.content)
            return
        }
        val raw = primitive.content
        if (raw == "true" || raw == "false") {
            values.put(column, if (primitive.booleanOrNull == true) 1 else 0)
            return
        }
        primitive.longOrNull?.let { longValue ->
            values.put(column, longValue)
            return
        }
        val doubleValue = primitive.doubleOrNull
            ?: throw BackupFormatException("Número no válido en $column")
        values.put(column, doubleValue)
    }

    private data class ParsedBackup(
        val schemaVersion: Int,
        val exportedAt: String?,
        val appVersion: String?,
        val rowsByTable: Map<String, List<JsonObject>>,
        val columnsByTable: Map<String, Set<String>>,
        val settings: JsonObject?,
    )
}

private fun JsonObjectBuilder.putNullable(key: String, value: String?) {
    if (value == null) put(key, JsonNull) else put(key, value)
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.bool(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull

private fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull
