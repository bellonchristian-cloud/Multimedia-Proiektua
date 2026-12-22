# Especificación técnica — App de entrenamiento

> Documento de cierre del planteamiento (2026-12-18). Complementa a `docs/PLAN.md` y `docs/DOMAIN_SPEC.md`.
> Las versiones exactas de librerías se fijan en `gradle/libs.versions.toml` en el primer paso de Fase 0 validando compatibilidad con AGP 9.5.3 / Kotlin 2.2.10 / compileSdk 37.

## 1. Stack y decisiones técnicas cerradas

| Área | Decisión |
|---|---|
| Lenguaje/UI | Kotlin 2.2.10, Jetpack Compose + Material 3, single Activity (`AppCompatActivity` para per-app locales) |
| SDK | `minSdk 30`, `compileSdk`/`targetSdk 37`, Java 11 target; edge-to-edge obligatorio |
| Navegación | **Navigation Compose** (no Navigation 3 en MVP), graph nested + bottom bar custom flotante |
| DI | **Hilt + KSP** como baseline; si el build spike de Fase 0 falla por incompatibilidad, fallback documentado a Koin |
| Persistencia | **Room + KSP** (UUID en texto, `LocalDate` ISO, `Instant` millis, converters de enums), **DataStore Preferences** |
| Datos remotos | **Supabase-kt** (`auth-kt`, `postgrest-kt`, `storage-kt`) + **Ktor OkHttp**; aislado en feature `social`, opcional |
| Serialización | `kotlinx.serialization` JSON (catálogo, export/import, configs) |
| Imágenes | **Coil 3** (`coil-compose`, `coil-gif`) para GIF/WebP animado y miniaturas locales desde `assets/` |
| Gráficas | **Canvas propio** en Compose (sparkline, anillo, heatmap, mapa muscular); sin Vico |
| Locales | **AppCompat** + `AppCompatDelegate.setApplicationLocales` + `locales_config.xml` (es/eu/en, sistema + override) |
| Background | `WorkManager` (recordatorios/rollover diario) + 2 servicios en primer plano (`StepCounterService`, `WorkoutTimerService`) |
| Iconos | Material Icons Extended (Apache-2.0) + iconos vectoriales propios si faltan |
| Tipografía | **Nunito** (SIL OFL), incluida en `res/font` con su licencia |
| Testing | JUnit4, `kotlinx-coroutines-test`, Turbine, fakes; Room en memoria; **Compose UI con Robolectric** para flujos de pantalla en JVM/CI y smoke instrumental con `createComposeRule` |
| Distribución | GitHub Releases (APK firmado) + opcional F-Droid; sin Play Store; **GPL-3.0** |

No se usan: Health Connect, Google Play Services, Firebase, Vico, Navigation 3, Hilt alternatives en producción salvo fallback.

## 2. Estructura de paquetes final

```
eus/christian/myapplication/
  app/
    App.kt, MainActivity.kt
    navigation/ (AppNavHost, Routes, BottomBar)
    di/ (DatabaseModule, RepositoryModule, ServiceModule, NetworkModule)
  core/
    designsystem/ (theme, colors, typography, shapes, components, charts)
    database/ (AppDatabase, Converters, entities/, daos/)
    datastore/ (AppPreferences)
    media/ (CatalogInfo, MuscleMapAssets, CoilSetup)
    notifications/ (NotificationChannels, ReminderScheduler)
    util/ (AppClock, LocaleUtils, UnitConverter, TextNormalizer, DateRanges)
  service/
    StepCounterService.kt
    WorkoutTimerService.kt
    DailyRolloverWorker.kt
    CheckinReminderWorker.kt
  domain/
    model/ (modelos y enums de dominio)
    repository/ (interfaces)
    engine/ (RecoveryEngine, ProgressionEngine, PrCalculator, RepPrediction,
             StrengthLevelEngine, ConsistencyEngine, AchievementEngine,
             ScheduleEngine, CheckinEngine, CardioRecoveryImpact)
  data/
    local/ (implementaciones Room, CatalogSeeder)
    remote/ (SupabaseAuthDataSource, SupabaseProfileDataSource, SupabaseStorageDataSource)
    repository/ (implementaciones)
  feature/
    onboarding/ home/ plans/ workout/ exercises/ recovery/
    progress/ settings/ social/ licenses/
```

## 3. Esquema Room (v7)

> **v2**: añade `isPerSide` a `plan_sets` y `session_sets` mediante `MIGRATION_1_2` (`ALTER TABLE ... ADD COLUMN isPerSide INTEGER NOT NULL DEFAULT 0`). **v6**: añade `isStretch` a `exercises` (`MIGRATION_5_6`, `ALTER TABLE exercises ADD COLUMN isStretch INTEGER NOT NULL DEFAULT 0`) y el catálogo pasa a `catalogVersion = 24` con 60 estiramientos. **v7**: añade `isIsometric` a `exercises` (`MIGRATION_6_7`, `ALTER TABLE exercises ADD COLUMN isIsometric INTEGER NOT NULL DEFAULT 0`) y el catálogo pasa a `catalogVersion = 35` con 1.654 ejercicios (141 estiramientos, 25 isométricos). Esquemas exportados en `app/schemas/` (1.json–7.json).

Convenciones: PK `TEXT` UUID salvo indicación; enums como `TEXT` (nombre); listas pequeñas como JSON `TEXT` vía converter; FKs con índices; `onDelete` indicado. Todo cambio futuro requiere migración y test.

| Tabla | Columnas | FKs / índices |
|---|---|---|
| `UserProfile` | `id` PK, `displayName`, `sex` (MALE/FEMALE/UNSPECIFIED), `birthDate?`, `heightCm?`, `units` (METRIC/IMPERIAL), `socialEnabled`, `supabaseUserId?`, `createdAt`, `updatedAt` | fila única lógica |
| `BodyWeightLog` | `id` PK, `measuredAt` Instant, `localDate` LocalDate, `weightKg`, `note?` | idx `localDate` |
| `Exercise` | `id` PK (dataset), `nameOriginal`, `category`, `bodyPart`, `equipment`, `target`, `muscleGroup?`, `secondaryMusclesJson`, `isCardio`, `isStretch`, `isIsometric`, `imageAsset`, `gifAsset`, `mediaId?`, `attribution`, `catalogVersion` | idx `category`, `bodyPart`, `equipment`, `isCardio`; `ExerciseType` derivado: STRENGTH/ISOMETRIC/CARDIO/STRETCH |
| `ExerciseTranslation` | PK(`exerciseId`,`lang`), `name`, `searchName` (normalizado), `instructions`, `instructionStepsJson`, `source` | FK `exerciseId`→`Exercise` CASCADE; idx `exerciseId` |
| `ExerciseMuscle` | PK(`exerciseId`,`muscleId`), `role` (PRIMARY/SECONDARY/STABILIZER), `coefficient` | FKs cascade/restrict; idx `muscleId` |
| `Plan` | `id` PK, `name`, `description?`, `scheduleType` (FIXED_WEEKDAYS/CYCLIC_ROTATION), `isActive`, `archivedAt?`, `createdAt`, `updatedAt` | repo garantiza un solo `isActive` |
| `PlanScheduleDay` | `id` PK, `planId`, `dayOfWeek` 1–7, `stepType` (WORKOUT/REST/CARDIO), `planSessionId?` | FK `planId` CASCADE, `planSessionId` CASCADE; unique(`planId`,`dayOfWeek`) |
| `PlanCycleStep` | `id` PK, `planId`, `orderIndex`, `stepType`, `planSessionId?`, `label?` | FK `planId` CASCADE; unique(`planId`,`orderIndex`) |
| `PlanCycleState` | `planId` PK, `nextStepIndex`, `nextDate`, `startedAt`, `updatedAt` | FK `planId` CASCADE |
| `PlanSession` | `id` PK, `planId`, `name`, `orderIndex`, `type` (STRENGTH/CARDIO/MIXED), `notes?` | FK `planId` CASCADE |
| `PlanExercise` | `id` PK, `planSessionId`, `exerciseId`, `orderIndex`, `restSec`, `targetRir?`, `progressionEnabled`, `progressionMode` (AUTO/MANUAL), `weightIncrementKg?` | FK `planSessionId` CASCADE, `exerciseId` RESTRICT |
| `PlanSet` | `id` PK, `planExerciseId`, `setIndex`, `repMin`, `repMax`, `targetWeightKg?`, `targetRir?`, `isWarmup`, `isPerSide` (unilateral, default 0) | FK `planExerciseId` CASCADE |
| `CardioTemplate` | `id` PK, `planSessionId`, `cardioType`, `targetDistanceKm?`, `targetDurationSec?`, `targetIntensity?`, `notes?` | FK `planSessionId` CASCADE |
| `ScheduledOccurrence` | `id` PK, `planId`, `planSessionId?`, `stepType`, `plannedDate`, `status` (PLANNED/IN_PROGRESS/COMPLETED/SKIPPED_JUSTIFIED/SKIPPED_UNJUSTIFIED/RESCHEDULED/REST), `skipReason?`, `skipNote?`, `rescheduledToId?`, `rescheduledToDate?`, `createdAt`, `updatedAt` | FK `planId` RESTRICT, `planSessionId?` SET_NULL; idx(`planId`,`plannedDate`), `plannedDate`, `status` |
| `WorkoutSession` | `id` PK, `occurrenceId?` unique, `planId?`, `planSessionId?`, `sessionName`, `startedAt?`, `finishedAt?`, `status` (IN_PROGRESS/COMPLETED/DISCARDED), `notes?`, `localDate`, `createdAt`, `updatedAt` | FKs `occurrenceId` SET_NULL, `planId` SET_NULL, `planSessionId` SET_NULL; idx `localDate` |
| `SessionExercise` | `id` PK, `workoutSessionId`, `exerciseId`, `nameSnapshot`, `orderIndex`, `notes?` | FK session CASCADE, exercise RESTRICT |
| `SessionSet` | `id` PK, `sessionExerciseId`, `setIndex`, `repMin`, `repMax`, `targetWeightKg?`, `targetRir?`, `isWarmup`, `isExtraAdded`, `isPerSide` (snapshot) | FK sessionExercise CASCADE |
| `SetLog` | `id` PK, `sessionSetId` unique, `weightKg?`, `reps?`, `repsRight?`, `rir?`, `completed`, `completedAt?`, `notes?` | FK sessionSet CASCADE; idx `sessionSetId` |
| `CardioLog` | `id` PK, `workoutSessionId?`, `performedAt`, `localDate`, `type`, `distanceKm?`, `durationSec`, `avgHeartRateBpm?`, `intensity`, `notes?` | FK session CASCADE; idx `localDate` |
| `RecoveryCalibration` | `muscleId` PK, `halfLifeHours`, `stimulusScale`, `updatedAt`, `modelVersion` | — |
| `CalibrationEvent` | `id` PK, `createdAt`, `muscleId`, `eventType` (INIT/CHECKIN_ACCURATE/CHECKIN_NO_REASON/CHECKIN_CONTEXT_REPEAT/MANUAL), `checkinId?`, `predictedRecovery?`, `perceivedRecovery?`, `halfLifeBefore?`, `halfLifeAfter?`, `stimulusScaleBefore?`, `stimulusScaleAfter?`, `note?` | idx `muscleId`, `createdAt` |
| `DailyCheckin` | `id` PK, `localDate`, `muscleId`, `predictedRecovery`, `perceivedRecovery?`, `isAccurate`, `reasonCode?` (SLEEP/CALORIES/OTHER_EFFORT/STRESS/ILLNESS/NO_REASON), `note?`, `createdAt` | unique(`localDate`,`muscleId`); idx `localDate` |
| `ContextLog` | `localDate` PK, `sleepAdequate?`, `caloriesAdequate?`, `extraEffort?`, `stress?`, `illness?`, `note?`, `createdAt`, `updatedAt` | compartido por día |
| `PRRecord` | `id` PK, `exerciseId`, `type` (MAX_WEIGHT/MAX_E1RM; MAX_REPS legado ignorado), `value`, `weightKg`, `reps`, `rir?`, `estimated`, `achievedAt`, `localDate`, `workoutSessionId?`, `setLogId?` | FKs SET_NULL; idx(`exerciseId`,`type`,`achievedAt`) |
| `StepDay` | `localDate` PK, `steps`, `source` (SENSOR/HEALTH_CONNECT), `updatedAt` | — |
| `AchievementState` | `achievementId` PK, `unlockedAt?`, `seenAt?`, `progressJson?` | — |

- Relación `ScheduledOccurrence` ↔ `WorkoutSession`: la sesión apunta a la ocurrencia (`occurrenceId` único); al actualizar estado se hace en transacción.
- DAOs por agregado (`ExerciseDao`, `PlanDao`, `WorkoutDao`, `RecoveryDao`, `ProgressDao`, `StepsDao`, `AchievementDao`, `ProfileDao`), queries con `Flow` y transacciones en repositorios.
- Migraciones: `exportSchema = true`, esquemas en `app/schemas/`, tests de migración; v1 inicial sin datos de usuario al instalar.

## 4. Catálogo, assets y pipeline de importación

### 4.1 Scripts
- `tools/import_exercises.py`:
  1. Lee `data/exercises.json` de un checkout/descarga del repo fijado a un commit (hash guardado en `catalogVersion`).
  2. Valida 1.324 ejercicios del dataset base, campos y ausencia de duplicados (el catálogo final suma 330 de free-exercise-db hasta 1.654).
  3. Aplica el mapeo base de músculos (`DOMAIN_SPEC §4.3`) a `ExerciseMuscle` y lo sustituye por la revisión anatómica individual de `tools/exercise_muscle_review.json`; marca `isCardio` para los 37 de `cardiovascular system`, `isStretch` para los 141 estiramientos y `isIsometric` para los 25 isométricos (`tools/exercise_types.py`); falla si falta revisión para un ejercicio o si un ejercicio de fuerza queda sin músculo primario. Los estiramientos no generan estímulo ni fatiga (excluidos de recuperación, volumen muscular, series efectivas, evolución de fuerza y PRs).
  4. Aplica traducciones es/eu/en de nombres, etiquetas e instrucciones/pasos desde `tools/translations/` (JSON por idioma); falla si falta alguna entrada (`--allow-fallback` solo para desarrollo).
  5. Copia miniaturas a `app/src/main/assets/exercises/images/` y GIFs a `app/src/main/assets/exercises/videos/`; opcional `--webp`: convierte GIF→WebP animado y lo usa solo si reduce ≥ 20 % y decodifica correctamente (informe de tamaños).
  6. Genera `app/src/main/assets/catalog/catalog.json` (versión, ejercicios, traducciones, músculos, atribución/licencias) y un resumen de tamaño; `catalogVersion` incrementa con cada importación.
  7. Copia textos de licencia/atribución a `app/src/main/assets/licenses/`.
- `tools/import_free_exercise_db.py`: compara `yuhonas/free-exercise-db` con el catálogo empaquetado, descarta duplicados por nombre normalizado y una lista curada de equivalencias, añade los 330 ejercicios nuevos con IDs 5202–5553, revisión muscular, traducciones es/eu/en (Google/asistido, con fallback) y convierte los dos JPG de cada ejercicio en WebP animado con su proporción original y hasta 360 px de lado mayor (pausa de 1 s en cada pose y transición breve de 0,05 s; 8 fotogramas, o 12 con zoom suave cuando los dos JPG son idénticos) y miniatura JPG de hasta 180 px; se descartan los 22 ejercicios sin imágenes del origen. No toca los 1.324 ejercicios existentes. Incluye `FreeExerciseDB-LICENSE.txt` y `FreeExerciseDB-NOTICE.md` en `assets/licenses/` (licencia Unlicense — https://unlicense.org/).
- `tools/import_musclemap.py`: lee `src/data/*-paths.ts` y `src/core/muscles.ts` de MuscleMapJS (commit fijado), genera `app/src/main/assets/muscles/{male_front,male_back,female_front,female_back}.json` y `muscles.json` (68 ids, jerarquía, nombres es/eu/en) + créditos MIT.
- `tools/muscle_roles.py`: reglas heurísticas base por patrón de movimiento que distinguen estabilizadores de sinergistas secundarios; se usan como respaldo en `import_exercises.py` e `import_gymgifsdb.py` cuando falta una entrada en la revisión.
- `tools/exercise_muscle_review.json`: revisión anatómica curada de los 1.654 ejercicios (roles y coeficientes finales); revisión 22: auditoría exhaustiva en 6 lotes con 752 mapeos corregidos, usando IDs concretos por parte, `rotator-cuff`/`teres-minor` como unidades propias y cobertura verificada por test de todos los grupos/partes de Recuperación con al menos un ejercicio de énfasis primario. `tools/muscle_review.py` la carga/valida y `tools/apply_muscle_review.py` la aplica a un `catalog.json` existente subiendo `catalogVersion` (se usó para pasar a la versión 14; la compactación del catálogo lo llevó a la versión 15, la segunda revisión profunda a la 16, el reparto anatómico de bíceps/tríceps/antebrazo/isquios/glúteo a la 17, el de espalda alta/baja, romboides y manguito rotador a la 18 y la regeneración sin tope de músculos por ejercicio a la 19 y la revisión de trapecio en pesos muertos/bisagras a la 20 y el trapecio secundario del peso muerto clásico a la 21 y la auditoría exhaustiva de cobertura anatómica a la 22 la graduación de coeficientes por músculo/parte a la 23 con 9 lotes, coeficientes 0,70–1,00/0,30–0,65/0,10–0,30 en múltiplos de 0,05, diferenciación de cabezas por grupo y sin bloques planos por rol y la separación de estiramientos a la 24, la retirada de rodillas y tobillos como músculos de seguimiento a la 25 y la revisión anatómica externa revisada y normalizada a la 26 con 968 ejercicios actualizados y subpartes concretas en todos los grupos, y la ampliación a 68 unidades con las 9 unidades del extendido a la 27 y la incorporación de `hip-flexors` como sinergista en pesos muertos y sentadillas a la 28 y la incorporación de `tensor-fasciae-latae` en sentadillas, pesos muertos, zancadas, prensas, step-ups y rotaciones internas a la 29 la ampliación a 69 unidades con `infraspinatus` en espalda alta a la 30, su extensión a los ejercicios de espalda alta/manguito a la 31 y la clasificación de `one arm against wall` como estiramiento a la 32 y la incorporación de 330 ejercicios de free-exercise-db a la 34 y el tipo Isométrico con 25 ejercicios a la 35). `tools/exercise_types.py` clasifica los estiramientos por nombre y excepciones curadas. `tools/split_exercise_muscles.py` transforma la revisión de grupos genéricos a subpartes concretas (patrón por nombre, sin tope de músculos por ejercicio) y `import_exercises.py` / `import_gymgifsdb.py` aplican esta revisión para que futuras reimportaciones no la pisen.
- `tools/refine_catalog_roles.py`: aplica la revisión curada (o las heurísticas si faltase una entrada) a un `catalog.json` ya generado sin reimportar medios y sube `catalogVersion` si hay cambios.
- `tools/translations/`: `taxonomy_{es,eu,en}.json`, `exercise_names_{es,eu,en}.json`, `exercise_instructions_{es,eu,en}.json`, `exercise_names_es_base.json` con revisión; `tools/review_exercise_names.py` aplica overrides curados y naturalización conservando paréntesis/variantes; test/script de completitud.
- `tools/import` se ejecuta manualmente en desarrollo y sus salidas se commitean al repo (F-Droid construye sin red).

### 4.2 Seed
- **Decisión**: seed transaccional desde `catalog.json` en primer arranque (no base Room pre-poblada para no acoplar esquema al script).
- Pantalla de carga inicial la primera vez; inserción en una transacción (1654 ejercicios + traducciones + mapeos); flag `catalogVersion` en DataStore contrastado también con `MIN(catalogVersion)` de Room, de modo que una actualización de APK vuelve a sembrar aunque la preferencia esté desfasada o mantenida; las filas de `exercises` se actualizan con `UPDATE` y se insertan las nuevas con `INSERT IGNORE` (nunca `REPLACE`) para preservar las claves foráneas `RESTRICT` de planes/sesiones y el historial/PRs del usuario sin reinstalar.
- Las rutas de assets de imagen/GIF se guardan en `Exercise`; Coil carga `asset://`/`file:///android_asset/...` con placeholder de miniatura y GIF solo en detalle.

### 4.3 Búsqueda y filtros
- **Biblioteca**: al cargar el catálogo por idioma se precalcula `normalizedSearchText` (NFD sin diacríticos, minúsculas) para cada fila; teclear solo normaliza la consulta una vez y hace `contains` de sus términos sobre textos ya normalizados, sin repetir `Normalizer` por fila ni duplicar el filtrado por tecla. La carga inicial de filas se construye en `Dispatchers.Default` por bloques en paralelo y se cachea por idioma durante el proceso.
- **Selectores de ejercicio** (entreno y editor de sesión): `searchExercises` normaliza la consulta y usa `getDisplayPage` si está vacía o `ExerciseDao.search` (`LIKE` sobre `nameOriginal`/`searchName`) con debounce y cancelación del trabajo anterior para evitar resultados fuera de orden y consultas redundantes.
- `searchName` normalizado por idioma en el seed; filtros por `bodyPart`, `equipment`, `muscleId` (join `ExerciseMuscle`), tipo (fuerza/isométrico/cardio/estiramiento) y `isStretch`. Con 1.654 filas no se necesita FTS.

## 5. Mapa muscular (port de MuscleMapJS)

- Parsear `assets/muscles/*.json` una vez con `kotlinx.serialization`; construir `Path` con `PathParser` de Compose; dibujar en `Canvas` con transformación de viewBox. Los assets excluyen `head` y `hair` y recortan el viewBox al cuerpo (cuello incluido) para escalar tronco y piernas aprovechando el espacio que ocupaba la cabeza; `import_musclemap.py` mantiene el recorte.
- Modelos hombre/mujer, frente/dorso, 69 músculos/unidades con subgrupos; estilos y colores propios (tema de la app, sin copiar assets de GymMane). `head`/`hair`, `ankles` y `feet` no se dibujan (el viewBox se recorta al cuerpo y termina en la pantorrilla/tibial); `hands` y `knees` se dibujan como piezas neutras en gris sin selección ni seguimiento, y tampoco aparecen en taxonomía, lista o check-in. El mapa representa solo la capa superficial entrenable: se usan los trazados existentes y cortes suaves sobre piezas ya dibujadas (como el pecho), sin geometría inventada ni círculos; se derivan o recortan las partes visibles de pecho, abdomen, deltoides, cuádriceps/sartorio/tensor, trapecio, gemelos, bíceps (corte longitudinal de arriba abajo siguiendo el eje angulado del brazo), tríceps, antebrazo, isquios, glúteo mayor/medio, dorsal ancho/infraespinoso/redondo mayor y erector de la columna, y `obliques`, `neck`, `gracilis` y `tibialis` usan sus trazados existentes; `hip-flexors` se obtiene partiendo la fibra superior del aductor y `serratus` recibe solo 3 costillas superiores del oblicuo (la más alta, la central y la última; la parte superior del oblicuo permanece en `obliques` junto al resto, desasignándolas de `obliques`), omitiendo sus blobs superpuestos. Los músculos profundos, ocultos o estabilizadores (`MAP_HIDDEN_MUSCLE_IDS`: `pectoralis-minor`, `transverse-abdominis`, `levator-scapulae`, `rhomboid-major`, `rhomboid-minor`, `rotator-cuff`, `teres-minor`, `brachialis`, `coracobrachialis`, `gluteus-minimus`, `multifidus`, `quadratus-lumborum` y `psoas-major`) no se dibujan como piezas propias, aunque siguen en taxonomía, listas, ejercicios y recuperación; su superficie se reutiliza como parte del músculo superficial padre. Cada pieza dibujada conserva su propio color/estímulo y selección.
- Interacción: `pointerInput` + hit-test por path/bounding box, selección de músculo, tooltip/leyenda; estado de recuperación por músculo (color interpolado fatigado→parcial→recuperado + patrón/leyenda para accesibilidad daltónica). Zoom con dos dedos (1×–4×) y desplazamiento con un dedo con límites; el dibujo se recorta a los límites del propio mapa (`clipRect`) y todos los mapas comparten la misma altura proporcional (`muscleMapHeight`, máximo 680 dp) para que el zoom/desplazamiento no invada controles adyacentes; el doble toque en un área vacía restablece zoom y desplazamiento.
- **Accesibilidad**: además del Canvas, lista textual de músculos con % y botones; `contentDescription` resumen; área táctil mínima.
- Selector de músculo para biblioteca: resalta músculos primarios (y secundarios con opacidad); leyenda de qué músculos trabaja el ejercicio.

## 6. Servicios, permisos y notificaciones

### 6.1 Manifest y permisos
- `INTERNET`: solo Supabase (social opcional); documentado en privacidad.
- `ACTIVITY_RECOGNITION`: pasos (runtime).
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH`: `StepCounterService` (`android:foregroundServiceType="health"`).
- `FOREGROUND_SERVICE_SPECIAL_USE`: `WorkoutTimerService` (`foregroundServiceType="specialUse"` con propiedad `PROPERTY_SPECIAL_USE_FGS_SUBTYPE = "workout session and rest timer"`; no requiere permiso de actividad física).
- `POST_NOTIFICATIONS`: runtime Android 13+.
- `VIBRATE`, `WAKE_LOCK` (normal): avisos y temporizador fiable durante descanso.
- Sin `BOOT_COMPLETED`, sin alarmas exactas, sin ubicación/cámara/almacenamiento (foto vía Photo Picker).

### 6.2 Pasos (`HealthConnectManager` + `StepCounterService`)
- **Health Connect (estilo GymMane)**: si `HealthConnectClient` está disponible se usa como fuente principal. Se pide `android.permission.health.READ_STEPS` con `PermissionController`; `ProgressViewModel.refreshSteps()` se ejecuta al refrescar/volver a la app y lee hasta 30 días con `AggregateGroupByPeriodRequest(StepsRecord.COUNT_TOTAL, Period.ofDays(1))`, guardando cada día en `StepDay` con `StepSource.HEALTH_CONNECT`. La activación se pregunta por primera vez en onboarding (se puede omitir) y el interruptor para activar/desactivar vive en Ajustes (`StepsSettingsCard`); Inicio solo muestra las métricas y permite editar objetivos.
- **Sensor fallback**: si Health Connect no está disponible se mantiene `StepCounterService` (`foregroundServiceType="health"`): escucha `TYPE_STEP_COUNTER`, línea base persistida, actualiza `StepDay` (`SENSOR`) y detecta reinicio/cambio de día; `START_STICKY`; al detener el usuario se para.
- Permisos: `android.permission.health.READ_STEPS`, `android.permission.health.READ_MENSTRUATION` (ciclo), `ACTIVITY_RECOGNITION` (fallback), `POST_NOTIFICATIONS`; la actividad de rationale y el alias `ViewPermissionUsageActivity` explican ambos usos de Health Connect.
- Si el permiso se revoca/sensor ausente, notifica estado y detiene; al abrir la app informa; no inicia nada en background sin consentimiento.
- Tras reinicio del dispositivo el servicio no arranca solo; se reanuda al abrir la app si está activado (aviso).

### 6.3 `WorkoutTimerService`
- Mientras haya sesión `IN_PROGRESS` o descanso: notificación persistente canal `workout_timer` con cronómetro/estado y acciones ±15 s, pausar/reanudar, finalizar/omitir descanso; `START_STICKY`; sincronizado con estado persistido.
- Durante el descanso activo adquiere `PARTIAL_WAKE_LOCK` de corta duración y lo libera al pausar/terminar; al llegar a 0 usa canal/sonido de aviso + vibración (configurable en ajustes: sonido on/off, vibración on/off).
- Estado en Room/DataStore: `restStartedAt`, `restEndsAt`, `pausedAt`, `restDurationSec`, `sessionStartedAt`; si el proceso se mata, al reabrir se recalcula por tiempo real y se restaura.
- Si `POST_NOTIFICATIONS` denegado: aviso en UI y aviso en primer plano; la sesión sigue funcionando.

### 6.4 Recordatorios y rollover
- `DailyRolloverWorker` (WorkManager periódico + al abrir app): materializa ocurrencias y estados vencidos según `DOMAIN_SPEC §2.3`; idempotente.
- `CheckinReminderWorker`: recordatorio local diario a la hora configurada (por defecto 20:00) si hay músculos fatigados o check-in pendiente; usa notificación canal `checkin_reminder`; WorkManager periódico con ventana flexible; hora editable en ajustes. Notificaciones de logros/avisos por canal `general`.
- `SessionReminderWorker`: recordatorio local diario a la hora configurada (por defecto 18:00) si hay sesión `PLANNED` de fuerza/cardio del plan activo y no hay sesión en curso; canal `session_reminder`; WorkManager periódico (`SessionReminderScheduler`, política UPDATE) con hora editable en Ajustes → Notificaciones; si no hay sesión pendiente o el usuario salta/reprograma/inicia/termina la sesión, se cancela la notificación. Requiere `POST_NOTIFICATIONS` y degrada silenciosamente si falta el permiso.

## 7. Localización

- `values/` = español (default/fallback), `values-eu/` = euskera, `values-en/` = inglés; `res/xml/locales_config.xml` con `es`, `eu` y `en`; `android:localeConfig` en manifest.
- Preferencia en DataStore (`system`/`es`/`eu`/`en`, `AppLanguage`); aplicar con `AppCompatDelegate.setApplicationLocales` y recrear; al arrancar resolver `system` con locale del dispositivo.
- `app_name`, textos, plurals, content descriptions y fechas traducidas; taxonomía (`i18n/taxonomy_{es,eu,en}.json`), nombres de músculos (`muscles.json` con `names.es/eu/en`) y nombres/instrucciones de ejercicios desde assets (`ExerciseTranslation` con `es`/`eu`/`en`).
- Fallback runtime: `lang` → `es` → `nameOriginal`; tests de scan de recursos para claves faltantes es/eu/en.

## 8. Supabase (social opcional)

- **Proyecto**: creado en West EU (Ireland); credenciales en `local.properties` (`SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`) → BuildConfig (sin commit; ver `local.properties.example`); si faltan, la sección social se desactiva con mensaje. La contraseña de Postgres/`service_role` no se usa en la app (solo migraciones/Edge Function en servidor).
- **Auth**: email + contraseña (confirmación/recuperación y callback con deep link `eus.christian.myapplication://auth-callback`; password mínimo 8; sesión persistente con almacenamiento seguro de tokens de supabase-kt; sign-out limpia sesión local). Nombre visible en perfil. Solo se usa Email como proveedor en Supabase (ver `SUPABASE_SETUP.md`); el inicio de sesión con Google se descartó para no depender de Google Cloud.
- **Tablas**:
  - `profiles(id uuid PK references auth.users on delete cascade, username text unique (lower), display_name text not null, bio text, avatar_path text, created_at timestamptz, updated_at timestamptz)`.
  - Trigger `handle_new_user` crea perfil al registrarse; validación username `^[a-zA-Z0-9_]{3,24}$`.
- **RLS**: `profiles`: SELECT para `authenticated` (solo columnas públicas vía vista o tabla), INSERT/UPDATE/DELETE solo `id = auth.uid()`. Bucket `avatars` público en lectura; escritura/borrado solo en carpeta `{auth.uid()}/...` y límite 2 MB, tipos jpg/png/webp. `storage.objects` policies equivalentes.
- **Blog/feed y respuestas**: `public.posts` (`STATUS/PR/ROUTINE/PHOTO/STATS`, RLS lectura autenticada y escritura/borrado del autor) y `public.post_replies` (`post_id`, `author_id`, `parent_reply_id`, `body`, `created_at`, RLS lectura autenticada y alta/borrado del autor; cascada al borrar post/autor/respuesta padre). La app carga perfiles y respuestas con el feed, muestra menciones `@usuario` resaltadas y clicables, ofrece sugerencias al escribir `@`, y permite responder al post o a otra respuesta (con `@usuario` precargado) y eliminar respuestas propias.
- **Foto**: Photo Picker → comprimir/redimensionar a 256×256 WebP → subir a `avatars/{uid}/avatar.webp`; caché local por URL/versión; si falla red, mantener foto actual y reintentar.
- **Eliminación de cuenta**: Edge Function `delete-account` (Deno, verificada con JWT del usuario) borra avatar y `auth.admin.deleteUser`; la app ofrece borrado con confirmación y limpia datos sociales locales. Política de privacidad enlazada en ajustes y README.
- **No online fuera de social**: ningún pedido de red en el resto de features.

## 9. Navegación, pantallas y estados

### 9.1 Estructura
- `MainActivity` → `AppNavHost`: `OnboardingGraph` (si no completado) y `MainGraph`.
- **Bottom bar flotante** con: Inicio, Rendimiento, botón central "Entrenar" (muestra una cuenta atrás de 5 s con botones Saltar/Salir antes de abrir la sesión y luego inicia/continúa la ocurrencia de hoy), Recuperación, Ejercicios. El texto PumpGrid de la top bar navega a Inicio; avatar/ajustes al lado; planes y herramientas se abren como botones desde Rendimiento (Planes ya no es pestaña), y biblioteca accesible como pestaña Ejercicios/desde Inicio.
- Rutas: `onboarding`, `main/{tab}`, `workout/{occurrenceId}` (pantalla completa sin bottom bar), `plan/{planId}`, `plan/{planId}/session/{sessionId}`, `exercise/picker`, `exercise/{exerciseId}`, `checkin`, `settings`, `licenses`, `social`, `export_import` (Fase 5).
- Back: sesión activa pide confirmación (minimizar/descartar); predictive back soportado por Navigation.

- **Catálogo en inglés**: `tools/translations/exercise_names_en.json`, `exercise_instructions_en.json` y `taxonomy_en.json` añaden el idioma `en` al catálogo (los 1.654 ejercicios con nombre, instrucciones y pasos en inglés; la entrada `0609 London Bridge` se completó asistidamente al faltar en el dataset; `ExerciseTranslation` soporta es/eu/en) y `Taxonomy` carga `taxonomy_en.json` y nombres musculares en inglés.

### 9.2 Flujos concretos
- **Onboarding** (skippable en permisos/social): idioma detectado editable → perfil (nombre, sexo, peso, altura opcional, unidades) → pregunta única para activar el conteo de pasos (si se omite, queda disponible en Ajustes) → crear/configurar plan (o "lo haré luego") → permisos (pasos con explicación de servicio, notificaciones) → privacidad/offline + social opcional. Marca `onboardingDone`.
- **Inicio**: cabecera con fecha y píldora de racha; card de ocurrencia de hoy (planificada/en curso/completada/descanso/saltada) con acción principal, resumen de ejercicios/series y acceso al día; tira semanal con estado por día y apertura de la hoja del día; accesos a cardio/biblioteca; sección de **Pasos** (métricas y edición de objetivos; activar/desactivar en Ajustes) y después el **calendario general de consistencia** (adherencia semanal/mensual, navegación de meses con flechas, deslizamiento horizontal o selector de mes/año al pulsar la cabecera, estadísticas del mes, detalle/edición del día y días pintados por estado —completado en verde, justificado en amarillo e injustificado en rojo— como en GymMane).
- **Planes**: pantalla accesible desde el botón grande «Planes» justo debajo de Sesiones y Herramientas (y desde Inicio cuando no hay plan activo), con cabecera de vuelta; lista (activo/plantillas/archivados), crear plan (nombre, tipo fijo/cíclico), editor de días/ciclo con reordenación, editor de sesión (ejercicios ordenados en tarjetas desplegables, numeradas y separadas por divisor, reordenables manteniendo pulsado o arrastrando el asa con desplazamiento automático e indicador de inserción y persistencia en `plan_exercises.orderIndex`, series con reps min/max, peso objetivo, RIR opcional vacío = heredado del ejercicio/ficha/predeterminado, descanso predeterminado o temporizador específico por ejercicio con presets, progresión), plantillas cardio, activar/archivar, calendario de ocurrencias con acciones saltar/reprogramar.
- **Entrenamiento**: rediseñado estilo GymMane (además, `HistoryDaySheet` + `ProgressViewModel` permiten abrir el detalle de un día desde el calendario/historial, editar sus series/ejercicios, eliminar una sesión guardada con confirmación (`deleteCompletedSession`, borra PRs de esa sesión, reabre la ocurrencia y restaura la rotación cíclica si era de hoy) y repetir una sesión el mismo día con `startRepeatSession`): cabecera (estado, cronómetro, pausar/reanudar), barra segmentada de ejercicios, ejercicio actual con grupo muscular, GIF, última marca/siguiente objetivo y cambiar ejercicio; filas de series con steppers de reps/peso (en ejercicios de peso corporal el campo es lastre y la carga efectiva suma el peso corporal del perfil) y RIR visible junto a ellos (sin RIR explícito se usa el RIR específico del ejercicio en la ficha o, si no, el RIR predeterminado de Ajustes, 2 por defecto), RIR general para todas las series, filas por lado con `Reps I`/`Reps D` separados, check y hoja de opciones (tipo de serie, RIR, descanso por serie, nota, borrar); temporizador de descanso con barra segmentada ±15 s/omitir; hoja «Este entreno» con lista de ejercicios, reordenar con flechas, quitar, sesión ligera, comparación con la última sesión, añadir ejercicio (buscador de catálogo) y cardio; barra inferior fija «Serie hecha»/«Siguiente ejercicio»; finalizar/descartar. Esquema Room v7 con migraciones `MIGRATION_2_3` (`workout_sessions.isLight`, `session_sets.setType`, `session_sets.restSec`), `MIGRATION_3_4` (`set_logs.repsRight` para repeticiones izquierda/derecha de series por lado), `MIGRATION_4_5` (índices `set_logs.completedAt`, `workout_sessions(status, localDate)` y `cardio_logs.performedAt`) `MIGRATION_5_6` (`exercises.isStretch`) y `MIGRATION_6_7` (`exercises.isIsometric`).
- **Biblioteca**: búsqueda, fila con desplegables de Grupo muscular (agrupado en áreas generales desplegables —Pierna delantera, Pierna trasera, Pecho, Core, Espalda, Brazo, Hombro y Cuello— con los grupos musculares concretos dentro de cada área), Equipo y Tipo (**Fuerza/Isométrico/Cardio/Estiramiento**, `LibraryUiState.exerciseType`; 141 estiramientos separados de fuerza y sin estímulo/fatiga; 25 isométricos con su propio tipo, filtros de grupo/equipo y sin énfasis; cardio fuera del filtro de grupo muscular y del énfasis, con el grupo deshabilitado; en Estiramiento se mantiene el filtro de grupo muscular y se oculta el énfasis), filtros en Fuerza (grupo muscular con las mismas secciones de Recuperación `muscleListSections`, equipo del modo activo, énfasis con todas las partes estructurales del grupo seleccionado o todas si no hay grupo, mostrando todos los ejercicios donde la parte es PRIMARY —no solo el máximo de su grupo—; si no hay ninguno en el conjunto filtrado, muestra todos los que la contienen como SECONDARY/STABILIZER ordenados igual y etiquetando el rol en la fila, con aviso de fallback; ordenados de mayor a menor estímulo con porcentaje relativo al máximo del propio ejercicio (el mismo que muestra la ficha) y barra visual por fila y aviso de orden, limpiando selecciones incompatibles), filtro de equipo en Cardio/Estiramiento; lista con miniatura, detalle con GIF animado, instrucciones es/eu/en, músculos implicados como grupos musculares desplegables directamente (sin áreas generales en la ficha; solo el grupo dominante abierto de base, con porcentajes por parte y textos Principal/Secundario/Estabilizador; en estiramientos no se muestran porcentajes ni evolución y se avisa de que no generan estímulo ni fatiga), evolución de fuerza del ejercicio con selector de métrica (peso máximo, 1RM estimado, volumen y reps máximas), gráfica de líneas con puntos tocables que muestran la fecha y estadísticas de esa sesión (métrica, mejor serie, e1RM, volumen y series) e historial de sesiones (fecha, mejor serie y e1RM con Δ), temporizador específico del ejercicio editable, RIR específico del ejercicio editable (0–10, con opción de volver al predeterminado), equipo, atribución; picker multi-selección para añadir a sesión.
- **Recuperación**: mapa front/back hombre/mujer con leyenda, zoom con dos dedos (1×–4×) y desplazamiento con un dedo dentro de límites, toque en músculo → hoja con %, última carga, ejercicios que lo trabajan; botón check-in diario; el check-in y la edición histórica incluyen un deslizador de recuperación percibida 0–100 % (grupos, músculos y edición) que fija `perceivedRecovery` y avisos dinámicos: «No cuadra» sin motivo recalibra, «No cuadra» con motivo explica la diferencia sin recalibrar (solo guarda ese porcentaje) y «Cuadra» no cambia nada; `CheckinEngine.shouldCalibrate` filtra qué check-ins calibran (solo `NO_REASON`), `directCalibration` aplica el error con umbral de 1 punto y amortigua a la mitad (`REVERSAL_DAMPING = 0.5`) cuando la dirección invierte el último ajuste efectivo del músculo para tender al punto medio, tanto al registrar como al recalcular por edición/borrado; la sección «Todos los músculos» es un desplegable que contiene grupos/músculos desplegables y el historial de check-ins es un desplegable agrupado por día (cada día desplegable, el más reciente abierto al abrir el historial); cada check-in histórico se puede editar o eliminar con confirmación (`updateCheckin`/`deleteCheckin`, recalculando calibración); aviso médico. La hoja del día permite añadir una sesión extra desde una plantilla de plan no programada (`addSessionTemplateForDate`) con ejercicios y series sin logs, muestra el cardio registrado de ese día y permite desplegar por sesión un mapa muscular de estímulo total (color y valor al tocar, `MuscleStimulusCard`/`MuscleStimulusEngine`) con la misma altura proporcional, recorte y gestos que el mapa de Recuperación (incluido doble toque en área vacía para restablecer el zoom); el detalle del plan muestra el mapa agregado de sus sesiones. El detalle del día permite descartar sesiones en curso y el diálogo de finalizar ofrece «Finalizar sin guardar» (equivale a descartar y borra PRs).
- **Check-in**: diálogo con todos los grupos desplegables y subpartes anidadas; hasta 3 músculos fatigados; predicho %; por defecto **Cuadra** (chip seleccionado) y solo se cambia a **No cuadra** si el usuario lo toca; motivos + nota; fecha/hora; opción "todo recuperado".
- **Rendimiento** (sustituye a la antigua pestaña Planes): tarjetas métricas + sparklines con acción: **Sesiones** abre la lista de sesiones (cada una lleva al detalle del día), **PRs** abre la lista de récords y **Racha** vuelve al calendario de Inicio; botones Herramientas y Planes; series efectivas semanales, PRs por ejercicio y calculadora 1RM manual; nivel de fuerza (por patrón y global); cardio registrado agrupado por día. Se quitaron las secciones de volumen por parte muscular y logros. El selector de mes/año del calendario usa selección provisional y botón Aceptar. En Rendimiento la acción **Sesiones** está junto a **Herramientas** y **Planes** es un botón grande justo debajo de ambos; la lista de sesiones excluye las sesiones de series sueltas (sin ocurrencia, plan ni sesión de plan), que siguen visibles/editable en el detalle del día. Inicio permite cambiar de plan activo con un selector rápido. El calendario y las métricas de pasos viven en Inicio (su activación se gestiona en Ajustes); el historial de sesiones como lista se eliminó porque el calendario de consistencia ya abre el detalle de cada día y los días se marcan en el propio calendario por estado (verde completado, amarillo justificado, rojo injustificado).
- **Ajustes**: perfil y peso corporal (historial), idioma (sistema/es/eu/en), tema (sistema/oscuro/claro/AMOLED), unidades kg/lb, entrenamiento (RIR predeterminado 0–10, 2 inicial, guardado en DataStore como `defaultTargetRir`, y RIR específico por ejercicio editable en la ficha y guardado en `exerciseRirOverrides`; ambos se aplican con prioridad RIR explícito del plan > ficha > predeterminado a ejercicios/series sin RIR explícito en plan, sesión, historial, progresión y series sueltas), temporizadores (descanso predeterminado 0–1800 s, inicio automático y lista desplegable de temporizadores específicos por ejercicio distintos del base, editables), notificaciones (check-in hora, sonido/vibración), pasos (interruptor para activar/desactivar, estado y permiso), plan activo, importación desde GymMane (.zip/JSON/CSV), exportación e importación de backup JSON, cuenta social, privacidad, licencias/créditos, versión.
- **Social**: activar; registro/login con email y contraseña; verificación/recuperación; **perfil como botón con la foto** que al pulsarlo abre la información del perfil (nombre, usuario, bio, estadísticas, cambiar foto, editar perfil, estadísticas automáticas, cerrar sesión, eliminar cuenta); blog de la comunidad con compositor de mensaje libre al que se pueden **adjuntar PR y foto** antes de publicar (el PR se añade al mensaje con su nota/pie y la foto se muestra con el texto; también se pueden publicar sólo texto, sólo PR o sólo foto), botones de rutina/estadísticas con nota, menciones `@usuario` con sugerencias y resaltado clicable, respuestas a publicaciones y a respuestas (hilo similar a grupo), eliminación de respuestas propias y de publicaciones propias; cerrar sesión; eliminar cuenta.
- **Licencias y créditos**: app GPL-3.0 + enlace al código fuente; dataset MIT; media © Gym visual con mención de inclusión; MuscleMapJS/MuscleMap MIT; Nunito OFL; librerías usadas.

### 9.3 Estados y calidad
- Componentes comunes: `LoadingState`, `EmptyState` (con acción), `ErrorState` (reintentar), `OfflineNotice` (solo social), skeletons en listas.
- Todos los flujos funcionan offline salvo login/subida de foto; nunca bloquear la app por Supabase.
- Accesibilidad: mínimo 48 dp táctil, `contentDescription` en iconos, contraste AA en ambos temas, TalkBack alternativo al mapa, escalado de fuente, no depender solo del color.
- Edge-to-edge con `WindowInsets`/Scaffold; teclado/IME en editores; rotación/redimensionado restaura estado; pantallas grandes sin romper (contenido con ancho máximo razonable).

## 10. Diseño visual (implementación)

- Tema: `AppColors` + `ExtendedColors` (PLAN §5.4), `AppTypography` con Nunito (OFL) y `AppShapes`; modo por defecto **seguir sistema**, opciones oscuro/AMOLED/claro en ajustes.
- Componentes base en Fase 0: `EmberCard`, `PillButton`, `CircularIconButton`, `SectionLabel`, `MetricCard`, `Sparkline`, `WeekStrip`, `FloatingBottomBar`, `FilterChipRow`, `SetRow`, `RestTimer`, `ConsistencyHeatmap`, `MuscleMapCanvas`, `AchievementBadge`.
- Inspiración GymMane solo visual/UX; interoperabilidad de importación mediante mapa de IDs/nombres de ejercicios (sin copiar código ni arte; ver NOTICE y `licenses_gymmane_*`).

## 11. Export/import y privacidad local

- Formato JSON con `schemaVersion` (1), `exportedAt`, `appVersion`, `settings` y 23 tablas de usuario; `DataBackupManager` valida esquema/columnas/ejercicios y aplica `REPLACE` o `MERGE` en transacción atómica con confirmación previa (`DOMAIN_SPEC §13`). Exportación e importación desde Ajustes vía `DataBackupViewModel` y `ActivityResultContracts`.
- Importador de GymMane (`GymManeImporter`): acepta el backup `.zip`/`gymmane.json` y el CSV de series; importa perfil (si faltan datos), pesos, pasos, planes/rutinas (fijas o rotación cíclica), sesiones históricas con series, logs y PRs; deduplica sesiones ya existentes y reporta ejercicios sin equivalencia.
- `backup_rules.xml`/`data_extraction_rules.xml`: excluir Room DB, DataStore y tokens de Supabase del backup automático; exportación manual disponible. Sin analytics/crash reporting externos.
- Política de privacidad en `docs/PRIVACY.md` (Fase 4/5) y pantalla in-app; enlaza también desde F-Droid metadata.

## 12. Testing y CI

### 12.1 Tests obligatorios
- **Dominio (JVM)**: todos los motores de `DOMAIN_SPEC`: recuperación (decaimiento, RIR, reps, secundarios, contexto, calibración y límites), progresión (subida/mantenimiento/parcial/RIR ausente/peso corporal/asistido), PR/1RM (Epley/Brzycki, RIR nulo, >12 reps), predicción (cold start/confianza/recuperación), niveles (umbrales/sexo no especificado/sin peso), consistencia (justificados neutrales, denominador 0, reprogramadas, rachas), logros, calendario fijo/cíclico/rollover/skip/reschedule, cardio, pasos, normalización búsqueda, fallback i18n.
- **Datos**: DAOs en memoria/instrumentados, transacciones de ocurrencia/sesión, migración v1, seed de catálogo (conteos 1654, traducciones completas, mapping válido), export/import round-trip.
- **UI (Compose + Robolectric)**: `ComposeWorkoutUiTest` cubre inicio de sesión planificada y registro de serie; `ComposeRecoveryUiTest` cubre selección en el mapa, cambio frontal/espalda y check-in; `ComposePlanUiTest` cubre creación de plan, saltar ocurrencia y reprogramar; `ComposeAppearanceUiTest` cubre tema/colores y cadenas es/eu/en con cambio de preferencia de idioma. Los tests usan Room en memoria, ViewModels reales inyectados y `waitUntilIdle` para drenar el looper principal de Robolectric.
- **Instrumental**: `ComposeInstrumentedSmokeTest` verifica el render de Compose con recursos localizados en dispositivo/emulador (`./gradlew connectedDebugAndroidTest`).
- **Servicios/dispositivo**: pruebas instrumentadas/manuales de `StepCounterService` (permiso, día, reinicio), `WorkoutTimerService` (segundo plano, muerte de proceso, notificación), cambio de tema/idioma, rendimiento mapa/listas, tamaño APK.
- **CI**: GitHub Actions en push/PR ejecuta `./gradlew testDebugUnitTest lintDebug assembleDebug` (incluye las pruebas Compose+Robolectric) y compila los tests instrumentados con `:app:compileDebugAndroidTestKotlin`; la ejecución en emulador queda disponible con `connectedDebugAndroidTest`. Sin Play.

### 12.2 Optimizaciones de rendimiento (2026-12-19)
- **Catálogo compacto**: `catalog.json` omite `instructions` redundante en las 3 traducciones porque es exactamente `steps.joinToString(" ")`; `ExerciseDetailScreen` usa los pasos y `CatalogSeeder` solo guarda un texto de respaldo cuando no hay pasos. Reduce el asset de 4,59 a 2,86 MB (−38 %), acelera el parseo ~12-13 % y el seed ~20 % (medido en JVM/Robolectric; actualmente `catalogVersion = 35` tras la auditoría anatómica exhaustiva con cobertura completa de grupos y partes, la graduación de coeficientes por músculo/parte, la separación de 141 estiramientos, la revisión anatómica externa normalizada, la ampliación a 69 unidades con `infraspinatus` y su extensión a los ejercicios de espalda/manguito, la inclusión de flexores de cadera en pesos muertos y sentadillas, la de tensor de la fascia lata en patrones de pierna y rotaciones internas y la incorporación de 330 ejercicios de free-exercise-db con 80 estiramientos y 8 de cardio nuevos, más el tipo propio Isométrico para 25 ejercicios, catálogo final de 1.654 ejercicios).
- **Sesiones y datos**: `getSessionDetail` carga ejercicios, series+logs (JOIN con `LEFT JOIN`) y traducciones en bloque; las ediciones de `set_logs` y ocurrencias existentes usan `UPDATE` en vez de `REPLACE` (protege `pr_records.setLogId` y FKs); `ensureSchedule` carga la ventana de ocurrencias de una vez y escribe por lotes, también en planes cíclicos; se añadieron índices Room v5 para `completedAt`, `(status, localDate)` y `performedAt`; los pasos Health Connect se sincronizan con un único `upsertDays`.
- **Servicios y motores**: arranque de `WorkoutTimerService` sin `runBlocking` en main; ticker de sesión a 1 s con guard de refresco y limpieza única del descanso; caché de estímulos por ejercicio en recuperación y normalización única del nombre en `MuscleActivationEngine`; `RecoveryEngine` precalcula cardio y mapa inverso de grupos; canales de notificación creados una sola vez por proceso.
- **Compose/UI**: `drafts` de series aislados por fila, picker de ejercicios en `LazyColumn` con debounce de 250 ms, estados de Ajustes recolectados solo en su destino, placeholders de miniaturas, caché concurrente de assets y `remember` en el esquema de color; `HomeScreen` evita refrescos duplicados al primer resume y `ProgressViewModel` cancela refrescos solapados y ejecuta el cálculo en `Dispatchers.Default`.

- **Fase de optimización de carga (2026-12-20)**: Inicio usa `ProgressViewModel.refreshOverview()` (solo consistencia, calendario y pasos; sin PRs, logros, volumen, series efectivas ni sugerencias) y `TodayViewModel` resuelve nombres y recuentos de ejercicios/series con una consulta de resumen (`PlanDao.getSessionSummaries`), deriva el plan activo de `observePlans` y solapa `ensureSchedule` con lecturas independientes. `WorkoutRepository` crea sesiones y repite sesiones históricas con inserciones por lotes y paraleliza detalle de sesión, volumen y metadatos; `RecoveryRepository`, `AchievementEvaluator`, ficha de ejercicio, editor de sesión, detalle de plan y metadatos de entreno paralelizan consultas Room; Ajustes pide solo los nombres de los ejercicios con sobrescritura de temporizador y crea el ViewModel de pasos al desplegar su grupo. `CatalogSeeder` valida los recuentos en una única consulta y reutiliza el serializador de listas al sembrar, la biblioteca cachea por idioma las filas normalizadas/precalculadas, `ExerciseNameFormatter` reutiliza su regex y Coil configura caché de memoria del 25 % (15 % en RAM baja). En una segunda pasada, Rendimiento carga en bloque nombres, ejercicios y músculos de todos los conjuntos/planes, la creación de sesiones lanza en paralelo las consultas de series/ejercicios/traducciones, las fechas de Inicio y el rótulo mensual se memorizan en Compose. En una tercera pasada, Inicio difiere los observadores de cardio/logros hasta abrir Rendimiento, la biblioteca evita la subconsulta por fila al derivar el músculo primario de los músculos ya cargados, la ficha del ejercicio solapa la carga del ejercicio con sus traducciones/músculos/evolución, la sesión activa solapa `ensureSchedule` con su búsqueda, y Social paraleliza opciones locales y comparte rutinas con consultas por lotes. Sin cambios de esquema ni de datos.

### 12.3 Checklist de release
- `./gradlew clean testDebugUnitTest lintDebug assembleRelease` sin errores; APK firmado; versión incrementada; tag `vX.Y.Z` y release notes en GitHub.
- `LICENSE`, `NOTICE`, `README` con build reproducible, `assets/licenses` y pantalla de licencias revisada; metadatos F-Droid (descripción/imágenes/cambios) si se publica allí.
- Pruebas manuales: offline completo, GIFs locales, mapa, servicios, Supabase con cuenta de prueba y borrado de cuenta.

## 13. Fase 0 — tareas concretas de arranque

1. Validar dependencias/versiones en catálogo e implementar build base (Kotlin serialization, KSP, Hilt/Room/Navigation/Coil/AppCompat/Supabase-kt/WorkManager) con `./gradlew testDebugUnitTest assembleDebug`.
2. Crear `App`, `MainActivity` (`AppCompatActivity`, edge-to-edge), tema Material 3 con tokens y Nunito, navegación con destinos placeholder, i18n es/eu + selector de idioma y DataStore.
3. Modelo Room v1 completo (entidades, converters, DAOs principales, schemas, seed desde catálogo), Hilt modules, `AppClock` inyectable.
4. Pipeline de assets: `tools/import_exercises.py`, `tools/import_musclemap.py`, glosario/traducciones es/eu, generación de `catalog.json`, miniaturas, GIFs/WebP y assets de licencias; medir tamaño APK y tiempo de seed.
5. Design system base y galería de componentes; pantalla de licencias/créditos; esqueleto de servicios/manifest/permisos y canales de notificación (sin lógica completa todavía).
6. Tests base de dominio/DAO/CI; documentación `NOTICE`/README actualizada.
7. **Aceptación Fase 0**: build debug/release sin errores, tests y lint en verde, idioma es/eu conmutable, catálogo carga offline desde assets y se siembra en Room, tamaño medido, navegación entre placeholders y servicios declarados en manifest.

## 14. Estado de cierre del planteamiento

- Producto, dominio, datos, assets, servicios, Supabase, UI, idiomas, pruebas, licencias y distribución están definidos en `PLAN.md`, `DOMAIN_SPEC.md` y `TECH_SPEC.md`.
- Pendientes **no bloqueantes** de desarrollo: nombre visible final (antes de publicar), proyecto/credenciales Supabase (Fase 4), revisión editorial de instrucciones en euskera (los nombres es/eu ya están revisados), crear `PRIVACY.md`/metadatos F-Droid en fases finales.
