# Plan de producto y técnico — App de entrenamiento

> Documento de planificación previo a la implementación. Fecha: 2026-12-18.
> Basado en `specs app.odt` y en el estado actual del repositorio.

## 1. Visión y principios

App Android nativa (Kotlin + Jetpack Compose, Material 3) para planificar y registrar entrenamientos de fuerza y cardio, con seguimiento de recuperación muscular, progresión inteligente, hábitos (pasos, consistencia, logros) y una capa social **opcional** basada en Supabase.

Principios rectores:

1. **Offline total (salvo social)**: todos los recursos (catálogo de ejercicios, instrucciones, miniaturas, GIFs y mapa muscular) se empaquetan directamente en la app. Funciona sin cuenta y sin red. Supabase es la única parte online, es opcional y su inclusión se indica en la pantalla de licencias/créditos.
2. **Datos del usuario en el dispositivo**: Room + DataStore; exportación/importación en fases posteriores.
3. **Dominio desacoplado y testeable**: motores de recuperación, doble progresión, PR y predicción como funciones puras con reloj inyectable.
4. **Entrega por fases**: el alcance es amplio; primero un núcleo sólido de entrenamiento y después los sistemas inteligentes y sociales.
5. **Sin consejo médico**: los porcentajes de recuperación y niveles de fuerza son estimaciones de orientación; mostrar avisos y permitir ajustes.

## 2. Estado actual del repositorio

- Plantilla vacía de Android Studio: `MainActivity.kt` con "Hello Android".
- `app/build.gradle.kts`: `namespace = eus.christian.myapplication`, `minSdk = 30`, `compileSdk/targetSdk = 37`, Java 11.
- Versiones: AGP `9.5.3`, Kotlin `2.2.10`, Compose BOM `2026.02.01`, `activity-compose 1.13.0`, `lifecycle-runtime-ktx 2.11.1`.
- Sin dependencias de navegación, DI, base de datos, red ni serialización todavía.
- Git: commits iniciales; hay archivos de `.idea` modificados/sin seguimiento ajenos al plan (no tocar salvo necesidad).

## 3. Requisitos funcionales

### 3.1 Planes y calendario
- Crear planes con sesiones (plantillas) y días de descanso.
- Programación **fija** por días de la semana o **variable/rotación cíclica**: secuencia ordenada de pasos (sesión de fuerza/cardio o descanso) que avanza un paso por día con independencia del día de la semana; los descansos forman parte del ciclo.
- En rotación cíclica, saltar una ocurrencia avanza el ciclo al siguiente paso; los pasos de descanso no cuentan en consistencia.
- Opción de **saltar** una sesión/día indicando justificación (o sin ella); guardar motivo, nota y diferenciar ausencias justificadas (neutrales para consistencia y racha) de injustificadas.
- Reprogramar sesiones saltadas; estados: planificada, en curso, completada, saltada (justificada/injustificada) y reprogramada.

### 3.2 Sesiones, ejercicios y series
- Cada plan contiene sesiones y cada sesión ejercicios ordenados.
- Cada ejercicio tiene series planificadas con **peso objetivo** (opcional) y **rango de repeticiones** (`repMin`–`repMax`).
- Registro real por serie: peso, repeticiones, **RIR** (opcional, precargado con el RIR objetivo o el de la serie anterior y editable), completada/saltada, descanso entre series.
- **Cardio y pesas integrados**: sesiones de solo fuerza, solo cardio o mixtas.
- Cardio: día independiente o parte de una sesión, con km/distancia, duración, frecuencia cardiaca media opcional, intensidad con zona al lado (0–3), tipo de cardio (incluida bici estática) y notas.
- Temporizador de descanso entre series (sugerido por ejercicio/sesión y configurable por ejercicio), con avisos fiables en segundo plano mediante servicio en primer plano mientras la sesión está activa (ver 6.10).

### 3.3 Biblioteca de ejercicios y media
- Catálogo de 1.654 ejercicios con categoría, parte del cuerpo, equipo, músculo objetivo, músculos secundarios, instrucciones y GIF/miniatura **empaquetados en la app** (disponibles sin red).
- Nombres de ejercicios traducidos a **español, euskera e inglés** (conservando el nombre original en inglés como referencia); etiquetas de categorías, equipo, músculos y filtros también traducidas. **Instrucciones de los 1.654 ejercicios traducidas a español, euskera e inglés**.
- Buscador y filtros por grupo muscular, equipo y categoría; detalle con animación e instrucciones.
- Atribución visible a Gym visual y cumplimiento de licencias, con pantalla de "Licencias y créditos" mencionando la inclusión de todos los recursos (dataset, media, mapa muscular, fuentes, etc.).

### 3.4 Mapa muscular y recuperación
- Mapa corporal interactivo (front/back, hombre/mujer) con 69 músculos/unidades y subgrupos anatómicos; las subpartes sin trazado propio se recortan de las líneas existentes con cortes suaves (como el pecho), sin formas ni círculos inventados.
- Colorear músculos según recuperación/fatiga (heatmap) y mostrar qué músculos trabaja cada ejercicio.
- Recuperación que **escala según el tiempo desde la última serie** de cada músculo.
- **Check-in diario adaptativo**: mostrar porcentaje estimado de recuperación por zona, preguntar si acierta y, si no, el motivo (sueño, calorías, otros esfuerzos físicos, estrés, enfermedad, etc.); aplicar modificador contextual temporal y ajustar la calibración si el patrón se repite, o corregir la calibración directamente si no hay motivo.

### 3.5 Progreso inteligente
- **Doble progresión ajustable**: subir peso al completar el rango alto de repeticiones; configurable por ejercicio (incremento, rango, RIR objetivo, activar/desactivar, modo manual).
- **Calculadora de PR**: mejor peso, mejores repeticiones a un peso y 1RM estimado por ejercicio.
- **Predicción de repeticiones** para la siguiente sesión.
- **Rangos de nivel de fuerza** (principiante, intermedio, avanzado, etc.).
- Historial de sesiones y estadísticas por ejercicio.

### 3.6 Hábitos y gamificación
- **Contador de pasos** mediante API de Android.
- **Consistencia semanal y mensual**: sesiones completadas vs planificadas, saltos justificados/injustificados, rachas.
- **Logros** desbloqueables (primer entrenamiento, rachas, PRs, volumen, pasos, check-ins, etc.).

### 3.7 Área social opcional (Supabase)
- Habilitable/deshabilitable en ajustes; la app sigue siendo local si está desactivada.
- Usuario/contraseña, nombre, perfil y foto de perfil (Supabase Auth + Storage + Postgres).
- Alcance confirmado: autenticación email/contraseña + perfil + foto de perfil. Amigos/feed quedan fuera del alcance inicial.

## 4. Requisitos no funcionales

- **Rendimiento**: listas largas perezosas (`LazyColumn`), carga diferida de GIFs locales desde `assets/` con Coil y caché de imágenes, mapa en `Canvas` nativo, Inicio con refresco ligero, consultas Room por lotes/en paralelo y caché por idioma de filas de biblioteca.
- **Distribución**: solo **GitHub Releases** (APK firmado) y, opcionalmente, **F-Droid**. Sin Play Store: no aplican Play Asset Delivery ni los límites/formularios de Play. Para F-Droid el código debe tener licencia FLOSS, sin dependencias propietarias/Google Play Services, compilar desde las fuentes con los assets incluidos en el repo y declarar posibles anti-features (media © Gym visual, conexión opcional a Supabase); revisar también el tamaño y los assets binarios del repo.
- **Tamaño de la app**: los recursos empaquetados suman ~131 MB de media (GIFs ~123 MB + miniaturas ~8,5 MB) más el JSON compacto; optimizar (GIF→WebP animado, JSON reducido, base Room pre-poblada) y medir el APK en Fase 0.
- **Privacidad/seguridad**: datos locales por defecto; la única conexión de red es Supabase para la parte social opcional (permiso `INTERNET` documentado en privacidad); RLS en Supabase; claves de Supabase fuera de Git (`local.properties`/variables); nunca guardar contraseñas localmente.
- **Licencias y créditos**: pantalla de "Licencias y créditos" con mención explícita de todos los recursos incluidos: dataset de ejercicios (MIT), media © Gym visual (con su atribución y términos), MuscleMapJS y MuscleMap Swift (MIT), fuentes OFL y demás librerías.
- **Accesibilidad**: tamaños táctiles, contenido descripciones, contraste, unidades configurables.
- **Idiomas**: interfaz en **español, euskera e inglés**, detectando el idioma del sistema por defecto y con opción de cambiarlo dentro de la app (preferencia persistente). Recursos y datos preparados para añadir más idiomas (`values-es`, `values-eu`, `values-en`, etc.). Nombres e instrucciones de los ejercicios traducidos a es/eu/en.
- **Compatibilidad**: `minSdk 30` (Android 11+); permisos sensores en Android 10+ (`ACTIVITY_RECOGNITION`).
- **Mantenibilidad**: arquitectura por capas, convenciones consistentes, tests de dominio.

## 5. Arquitectura propuesta

### 5.1 Stack
- **UI**: Jetpack Compose + Material 3, single Activity, tema Material 3 (oscuro/AMOLED/claro).
- **Navegación**: Navigation Compose (decidido; no Navigation 3 en MVP).
- **Estado**: patrón UDF/MVVM-lite: `ViewModel` + `StateFlow<UiState>` + eventos.
- **Persistencia local**: Room (KSP) + DataStore Preferences (ajustes y flags).
- **Serialización**: kotlinx.serialization (JSON del dataset, configuración de progresión).
- **DI**: Hilt + KSP como baseline (fallback a Koin solo si el build spike de Fase 0 detecta incompatibilidad con AGP 9.5.3/Kotlin 2.2.10).
- **Async**: Coroutines + Flow.
- **Imágenes/GIF**: Coil 3 (`coil-compose` + `coil-gif`), cargando recursos locales empaquetados en `assets/`.
- **Gráficas**: Canvas propio en Compose para sparklines, anillos, heatmaps y mapa muscular (sin Vico).
- **Supabase (única parte online)**: `supabase-kt` (Auth, PostgREST, Storage; Ktor client) en feature aislado y opcional.
- **Idiomas**: locale del sistema por defecto + override en ajustes (DataStore) mediante locale por app (`AppCompatDelegate.setApplicationLocales`/API nativa); resolución `preferencia app > idioma del sistema > español`; recursos `values-es`/`values-eu`/`values-en` y traducciones de catálogo en assets.
- **Pasos**: servicio en primer plano `StepCounterService` con notificación persistente, usando `SensorManager.TYPE_STEP_COUNTER`; permisos `ACTIVITY_RECOGNITION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH` y `POST_NOTIFICATIONS` (Android 13+); tipo de servicio `health`. WorkManager solo para recordatorios/check-in diario.
- **Sesión activa/descanso**: servicio en primer plano `WorkoutTimerService` mientras hay una sesión en curso o temporizador de descanso, con notificación persistente, controles ±15 s/pausar y aviso sonoro/vibración al terminar; sin depender de alarmas exactas.
- **Testing**: JUnit + coroutines-test + Turbine, tests de Room en JVM/Android, Compose UI tests, fake clock.

> Verificar en Fase 0 versiones compatibles con AGP 9.5.3 / Kotlin 2.2.10 (especialmente Hilt/KSP, Room, Coil, Supabase-kt y navegación).

### 5.2 Estructura de paquetes (un módulo `:app` al inicio)

```
eus/christian/myapplication/
  app/            MainActivity, navegación, DI, tema raíz
  core/
    designsystem/ componentes, tokens, gráficas
    database/     Room (entidades, DAOs, migraciones)
    datastore/    preferencias y ajustes
    media/        carga de GIFs/miniaturas locales
    util/         fechas, unidades, reloj, locale, resultado
  service/        StepCounterService (pasos), WorkoutTimerService (sesión/descanso), recordatorios
  domain/
    model/        modelos de dominio
    repository/   interfaces
    engine/       RecoveryEngine, ProgressionEngine, PrCalculator,
                  RepPrediction, StrengthLevel, Consistency, Achievements
  data/
    local/        implementaciones Room, seed del catálogo
    remote/       Supabase (auth, perfil, storage, social)
    repository/   implementaciones de repositorios
  feature/
    onboarding/   perfil inicial, sexo, peso, objetivos, permisos
    home/         hoy, resumen de recuperación, pasos, racha
    plans/        lista, detalle, editor, calendario
    workout/      ejecución de sesión, registro de series, descanso, skip, cardio
    exercises/    biblioteca, filtros, detalle
    recovery/     mapa muscular, check-in diario, calibración
    progress/     PRs, niveles de fuerza, consistencia, pasos, logros
    social/       login/registro, perfil y foto (única parte online, opcional)
    settings/     unidades, notificaciones, export/import, cuenta
```

### 5.3 Modelo de datos local (Room)

| Entidad | Campos clave |
|---|---|
| `UserProfile` | id, nombre, sexo, fecha nacimiento (opcional), altura, unidades, objetivo semanal, `socialEnabled`, `supabaseUserId` |
| `BodyWeightLog` | id, fecha, pesoKg, nota (historial para niveles de fuerza/peso corporal) |
| `Exercise` | id (dataset), `nameOriginal` (en), categoría, bodyPart, equipo, target, muscleGroup, secondaryMuscles (claves en inglés), `isCardio`, `isStretch`, `isIsometric`, `imageAsset`, `gifAsset` (rutas locales en assets), attr |
| `ExerciseTranslation` | exerciseId, `lang` (es/eu/en/…), nombre, instrucciones?, pasos?, fuente (dataset/traducción) |
| `ExerciseMuscle` | exerciseId, muscleId (taxonomía MuscleMap), role (PRIMARY/SECONDARY), coeficiente |
| `Plan` | id, nombre, descripción, `scheduleType` (FIXED_WEEKDAYS / CYCLIC_ROTATION), activo (un único plan activo a la vez) |
| `PlanScheduleDay` | id, planId, `dayOfWeek` (0–6), tipo (WORKOUT/REST/CARDIO), sessionId? (solo FIXED_WEEKDAYS) |
| `PlanCycleStep` | id, planId, `orderIndex`, tipo (WORKOUT/REST/CARDIO), planSessionId?, etiqueta (solo CYCLIC_ROTATION) |
| `PlanCycleState` | planId (PK), `nextStepIndex`, `nextDate` (fecha local), `startedAt`, actualizado (solo CYCLIC_ROTATION) |
| `PlanSession` | id, planId, nombre, orden, tipo (STRENGTH/CARDIO/MIXED); cardio objetivo vía `CardioTemplate` |
| `PlanExercise` | id, sessionId, exerciseId, orden, descanso (s), configuración de progresión en columnas tipadas (`progressionEnabled`, `progressionMode`, `weightIncrementKg`, `targetRir`) |
| `PlanSet` | id, planExerciseId, índice, repMin, repMax, peso objetivo (opcional), RIR objetivo, warmup |
| `CardioTemplate` | id, planSessionId, tipo, distanciaKm?, duraciónObjetivo?, intensidad objetivo?, notas |
| `ScheduledOccurrence` | id, planId, planSessionId?, `stepType` (WORKOUT/REST/CARDIO), `plannedDate` (fecha local), estado (PLANNED/IN_PROGRESS/COMPLETED/SKIPPED_JUSTIFIED/SKIPPED_UNJUSTIFIED/RESCHEDULED/REST), motivo/nota de salto, `rescheduledToId`, `rescheduledToDate` |
| `WorkoutSession` | id, `occurrenceId?` (único), planId?, planSessionId?, fecha local, inicio, fin, estado, notas (fechas en Instant UTC) |
| `SessionExercise` | id, workoutSessionId, exerciseId, orden, notas; snapshot de nombre/objetivo/músculos |
| `SessionSet` | id, sessionExerciseId, índice, snapshot de repMin/repMax/peso objetivo/RIR objetivo/warmup, `isExtraAdded` |
| `SetLog` | id, `sessionSetId` (único), pesoKg?, reps?, RIR?, completada, `completedAt`, notas |
| `CardioLog` | id, workoutSessionId? (nulo si día suelto), fecha, tipo, distanciaKm?, duración, FC media?, intensidad, notas |
| `RecoveryCalibration` | muscleId (PK), `halfLifeHours`, `stimulusScale`, `updatedAt`, versión del modelo |
| `CalibrationEvent` | id, fecha, muscleId, tipo (CHECKIN_ACCURATE/CHECKIN_NO_REASON/CONTEXT_REPEAT/MANUAL), valores antes/después, nota (auditoría/versionado) |
| `DailyCheckin` | id, fecha, `muscleId` (único por fecha/músculo), recuperación percibida, recuperación predicha, esAcertado, motivo (SLEEP/CALORIES/OTHER_EFFORT/STRESS/ILLNESS/NO_REASON), nota |
| `ContextLog` | fecha local (PK, compartido por día), sueño adecuado?, calorías adecuadas?, esfuerzo extra?, estrés?, enfermedad?, nota |
| `PRRecord` | id, exerciseId, tipo (MAX_WEIGHT/MAX_E1RM; MAX_REPS legado ignorado), valor, peso, reps, RIR, estimado, fecha, sessionId |
| `StepDay` | fecha (PK), pasos, fuente (SENSOR), actualizado |
| `AchievementState` | achievementId (PK), desbloqueadoEn, progreso (JSON) |

Notas de diseño:
- Guardar **snapshots** desde la creación de la sesión (`SessionSet`, `SessionExercise`) para que editar el plan no altere sesiones en curso ni el historial. Los cambios de plan se versionan o solo afectan a ocurrencias futuras.
- IDs UUID/ULID para export/import y futura sincronización; fechas/horas en `Instant` UTC + fecha local calculada con la zona del usuario; pesos canónicos en kg y distancias en km (conversión solo en UI).
- `ExerciseTranslation` soporta es/eu/en y nuevos idiomas; `ExerciseMuscle`: tabla curada que mapea el dataset (`target`, `muscle_group`, `secondary_muscles`, `category`) a los músculos de MuscleMap y se ajusta con la revisión anatómica individual (`tools/exercise_muscle_review.json`) y el reparto en subpartes anatómicas (`tools/split_exercise_muscles.py`: cabezas de bíceps/tríceps, compartimentos del antebrazo, cabezas de isquios y glúteo mayor/medio/menor). Los 37 ejercicios de cardio (`target = cardiovascular system`) se marcan `isCardio`, los 141 estiramientos `isStretch` y los 25 isométricos `isIsometric` (`tools/exercise_types.py`); cardio y estiramientos no requieren músculo primario y no generan estímulo ni fatiga; el test valida que todo ejercicio de fuerza tenga al menos un músculo primario y que el mapeo cubra los 1.654. La revisión 24 usa subpartes concretas también para pecho, abdomen, cuádriceps y deltoides. La revisión 25 añade las 9 unidades del extendido (gastrocnemio, sóleo, trapecio medio, pectoral menor, transverso del abdomen, grácil, sartorio, tensor de la fascia lata y elevador de la escápula) y dejó la taxonomía en 68 músculos/unidades. La revisión 26 (`catalogVersion = 28`) añade `hip-flexors` como `SECONDARY` 0,45 en pesos muertos y sentadillas para que el estímulo llegue al músculo en el mapa. La revisión 27 (`catalogVersion = 29`) añade `tensor-fasciae-latae` como `SECONDARY` (0,40) en sentadillas, pesos muertos, zancadas, prensas y step-ups, y (0,55) en rotaciones internas de cadera. La revisión 28 (`catalogVersion = 30`) añade `infraspinatus` como subparte de la espalda alta (arriba en el mapa, con el redondo mayor abajo) y lo asigna como `PRIMARY` en rotaciones externas de hombro. La revisión 29 (`catalogVersion = 31`) lo extiende como `SECONDARY`/`STABILIZER` a los 484 ejercicios con dorsal, redondos o manguito rotador para que reciba estímulo real y color en el mapa. La revisión 30 (`catalogVersion = 32`) clasifica `one arm against wall` como estiramiento. La revisión 31 (`catalogVersion = 35`) incorpora 330 ejercicios de free-exercise-db (1.654 en total; 37 de cardio, 141 estiramientos y 25 isométricos): 80 estiramientos y 8 de cardio nuevos, se descartaron los 22 ejercicios sin imágenes del repositorio de origen, con nombres e instrucciones es/eu generados de forma asistida, músculos revisados con el mismo formato (rangos, coeficientes graduados, sin límites artificiales y con infraspinatus en espalda/manguito), tipo Isométrico propio y licencia Unlicense (https://unlicense.org/) de free-exercise-db.
- La recuperación se **deriva** de `SetLog` + calibraciones + eventos; opcionalmente cachear el estado por músculo para el mapa.
- Migraciones Room soportadas desde la v1; **seed transaccional** del catálogo desde `catalog.json` en el primer arranque (no base pre-poblada, para no acoplar el esquema al script). Esquema completo en `docs/TECH_SPEC.md §3`.

### 5.4 Sistema de diseño visual (inspiración: GymMane)

**Referencia**: [InlitX/GymMane](https://github.com/InlitX/GymMane) se usa únicamente como inspiración visual/UX. Su código es GPL-3.0 con término adicional de atribución y su arte es CC BY-SA 4.0, por lo que **no se copiará código, ilustraciones ni assets**; el estilo se recrea con implementación propia en Compose y recursos con licencia propia/OFL/MIT.

**Dirección visual**: "warm dark athletic" — interfaz oscura cálida, minimalista y editorial, con superficies mate, bordes sutiles, tipografía redondeada de gran tamaño y acentos tierra/salvia. Debe sentirse premium, limpia y enfocada en los números y el entrenamiento.

**Paleta propuesta (tokens en `core/designsystem`)**
- **Oscuro**: fondo `#0A0A0A`, superficie `#1C1C1C`, superficie elevada `#2B2B2B`, borde `#3E3E3E`, texto `#FFFFFF` / `#9A9A9A` / `#666666`.
- **AMOLED**: fondo `#000000`, superficies `#111111` / `#1E1E1E`.
- **Claro**: fondo página `#FFFEFD`, base `#F7F4F0`, superficie `#FFFFFF`, texto `#1A1713`, borde `#E0DBD5`.
- **Acción primaria**: botón píldora blanco roto con texto oscuro (en claro, invertido).
- **Acento principal (ember/terracota)**: `#D9A184` (oscuro) / `#9E4E27` (claro) y variantes `soft` con ~16 % de alfa.
- **Semánticos**: éxito/recuperación `#8FA377` (sage), info `#7FA8C9`, aviso `#E0B15A`, peligro `#E5674C`.
- **Heatmaps**: consistencia en escala cálida ámbar → naranja → crema; recuperación muscular en escala propia (fatigado terracota → intermedio ámbar → recuperado sage), siempre acompañada de leyenda y porcentaje.
- Se definen como `ColorScheme` de Material 3 + `ExtendedColors` vía `CompositionLocal` para no perder los tokens propios.

**Tipografía**
- Fuente **Nunito** (SIL OFL), incluida en `res/font` con su licencia en `assets/licenses/` y en la pantalla de créditos.
- Jerarquía: títulos display 30–40 sp bold, cifras métricas 28–36 sp bold, etiquetas de sección 11–12 sp mayúsculas con tracking ~1.2, cuerpo 14–16 sp, soporte 12–13 sp.

**Formas, espaciado y superficies**
- Tarjetas con radio 24–28 dp, fondo elevado, borde 1 dp sutil y sin sombras marcadas.
- Botones píldora (esquinas completas), chips redondeados, icon buttons circulares.
- Espaciado generoso (16–24 dp entre bloques); fondo con patrón de puntos muy sutil (opcional, desactivable en AMOLED o según rendimiento).
- Movimiento contenido: check de serie, anillo/ticks de descanso y transiciones de 150–300 ms.

**Patrones de pantalla (adaptados a nuestras features)**
- **Inicio**: cabecera con fecha grande + racha; card hero de "rutina de hoy" con ilustración muscular; tira semanal con checks y días de descanso; resumen semanal (volumen, series, PRs, anillo de progreso); cards de planes con color pastel por tipo; navegación inferior flotante en píldora con 5 destinos y botón central circular de acento para iniciar entrenamiento.
- **Entrenamiento**: cabecera con estado "en curso", cronómetro y pausa; barra segmentada por ejercicios; título grande del ejercicio; chips de músculo/equipo; línea "última vez / siguiente" con énfasis en color; panel de animación/GIF del ejercicio; temporizador de descanso con ticks y botones −15/+15; filas de series con steppers de reps y peso, selector de RIR y check verde al completar.
- **Mapa muscular**: vista frontal/trasera sobre superficie oscura, músculos base en gris y resaltado por recuperación; chips de músculos; CTA principal píldora.
- **Progreso**: tarjetas métricas de 2 columnas, sparklines, heatmap de consistencia mensual/semanal y racha con icono de llama; mapa muscular de calor; evolución de fuerza dentro de la ficha de cada ejercicio (selector de métrica, gráfica de líneas e historial con fecha, mejor serie, e1RM y Δ).
- **Biblioteca**: grid/lista con miniatura o GIF, chips de filtro y detalle con instrucciones.
- **Ajustes**: lista sobria con secciones, selector de tema (oscuro/AMOLED/claro).

**Componentes base a construir en Fase 0 (`core/designsystem`)**
`AppColors` + `AppTypography` + `AppShapes`, `EmberCard`, `PillButton`, `CircularIconButton`, `SectionLabel`, `MetricCard`, `Sparkline`, `WeekStrip`, `FloatingBottomBar`, `FilterChipRow`, `SetRow`, `RestTimer`, `ConsistencyHeatmap`, `MuscleMapCanvas`.

### 5.5 Supabase (opcional, única parte online)

- Única funcionalidad que requiere red; el resto de la app no depende de Supabase.
- Auth email/contraseña; perfil en tabla `profiles` (id = `auth.users.id`, username, display_name, avatar_url, bio, created_at).
- Storage bucket `avatars` con políticas por usuario; RLS en todas las tablas.
- Feature flag local (`socialEnabled`) + pantalla de login/registro solo accesible si se activa.
- Sincronización social nunca bloquea el funcionamiento offline; conflicto de datos local/social resuelto por `supabaseUserId` opcional.
- Claves (`SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`) vía `local.properties`/BuildConfig, nunca en Git (ver `local.properties.example`). Proyecto creado en West EU (Ireland); nunca incluir la `service_role` key ni la contraseña de la base de datos en la app.
- Permitir eliminar cuenta y datos sociales desde la app (buena práctica/GDPR) y enlazar política de privacidad.

## 6. Lógica de dominio

### 6.1 Recuperación muscular
- Cada serie efectiva genera un estímulo por músculo:
  `estímulo = base × implicación(primario/secundario) × factorEsfuerzo(RIR, reps/carga) × factorSerie`.
  Las repeticiones y la carga relativa forman parte del esfuerzo para que una serie de 3 reps y una de 20 al mismo RIR no generen la misma fatiga.
- Fatiga acumulada con decaimiento exponencial por músculo:
  `fatiga_m(t) = Σ estímulo_i · exp(-(t - t_i) / τ_m)`, con `τ_m = vidaMedia_m / ln(2)`.
- `% recuperación = 100 × (1 - min(1, fatiga_m / capacidad_m))`, acotado 0–100 %; un usuario sin datos parte de 100 %.
- Valores iniciales: vida media orientativa ~48 h (músculos grandes 72 h, pequeños 24–36 h), capacidad calibrada para que una sesión típica deje el músculo al 30–50 %. Todos los parámetros son configurables.
- El mapa colorea cada músculo según `% recuperación` con una escala continua fatigado → parcial → recuperado (el verde pleno se reserva para ~100 %) y decae automáticamente con el tiempo desde la última serie; el texto de estado es cualitativo (fatigado/parcial/recuperado), con «recuperado» solo al ≈100 %.
- El cardio tiene impacto bajo y configurable en piernas/core; no se le asigna músculo primario y no cuenta como entrenamiento de fuerza.

### 6.2 Recuperación adaptativa (check-in diario) — política híbrida confirmada
1. Se seleccionan los músculos con fatiga relevante (p. ej. recuperación < 90 % o entrenados en las últimas 72 h) y se muestra el `%` predicho; check-in rápido por zonas/músculos afectados, accesible también desde la pantalla de recuperación. Recordatorio diario local en Fase 2.
2. El usuario indica si el porcentaje coincide con su percepción y, si no, el motivo:
   - **Sueño / calorías / otros esfuerzos físicos / estrés / enfermedad**: se guarda en `ContextLog` y se aplica un **modificador contextual temporal** (más fatiga o menor velocidad de recuperación) con vigencia/decaimiento acotado. Si el mismo motivo se repite en una ventana (p. ej. ≥ 3 veces en 14 días), se ajusta ligeramente la calibración base del usuario.
   - **No hay motivo / no lo sé**: se corrige la calibración del usuario con un ajuste acotado hacia la recuperación percibida mediante media exponencial (p. ej. paso máximo ~15–25 % por actualización; vida media limitada a 24–120 h; escala de estímulo limitada a 0.6–1.5).
   - **Acierto**: refuerzo suave/mantener parámetros.
3. Cada ajuste se registra en `CalibrationEvent` (valores antes/después, tipo y fecha) para auditoría e historial; nunca se aplican cambios si la diferencia percibida/predicha es pequeña o no hay datos suficientes.
4. Aviso visible: estimación orientativa, no diagnóstico ni consejo médico.

### 6.3 Doble progresión ajustable
- Configuración por ejercicio: `repMin`, `repMax`, `rirObjetivo`, `incrementoKg`, `activa`, `modo` (auto/manual), incremento independiente para ejercicios de peso corporal (lastre/asistencia) y redondeo a incrementos disponibles por equipamiento.
- Regla base: se evalúan las series de trabajo completadas de la última sesión (ignorar warmup y series saltadas). Si todas alcanzan `repMax` con RIR ≤ objetivo → subir peso (`incrementoKg`) y reiniciar repeticiones a `repMin`; si no, mantener peso y proponer +1 repetición (hasta `repMax`).
- Si la sesión anterior fue parcial o se saltaron series, no se sube peso: se mantiene carga y se repite el objetivo.
- Autoregulación: si RIR está muy por debajo del objetivo, mantener o reducir; si está muy por encima, permitir salto de repeticiones. Si falta RIR, la decisión es conservadora (solo por repeticiones completadas).
- Peso corporal/asistido: en dominadas/fondos se progresa peso añadido o se reduce asistencia; nunca “subir kg” en la dirección incorrecta.
- Override manual siempre disponible por sesión/ejercicio; tras una pausa larga o descarga se sugiere mantener carga hasta repetir el rendimiento.

### 6.4 PR y 1RM estimado
- Calculadora manual además del registro automático: peso, reps y RIR → 1RM estimado.
- `1RM estimado = peso × (1 + (reps + RIR) / 30)` (Epley ajustado por RIR; para 1 rep usar el peso; alternativa Brzycki configurable). Válido principalmente para 1–12 reps; fuera de ese rango se muestra aviso/estimación conservadora. Si falta RIR se asume 0 de forma conservadora y se indica.
- PRs por ejercicio: peso máximo (registrando reps/RIR del logro), mejor 1RM estimado y mejores repeticiones a un peso; se actualizan al completar series (ignorar warmup) y se recalculan si se edita/borra una sesión.
- Historial y gráfica de evolución por ejercicio.

### 6.5 Predicción de siguiente sesión
- Fuente única de recomendación: combina la regla de doble progresión con el rendimiento reciente (media ponderada de las últimas sesiones del ejercicio), el RIR medio y el estado de recuperación; evita mostrar dos sugerencias contradictorias.
- Salida: carga sugerida y repeticiones objetivo por serie (con rango). Sin historial (cold start) usa los objetivos del plan; con fatiga baja de recuperación reduce la ambición de repeticiones.
- Confianza: alta (≥ 2 sesiones recientes completas con RIR), media (1 sesión o datos parciales), baja (sin historial/datos insuficientes). El usuario puede aceptar o editar la sugerencia.

### 6.6 Niveles de fuerza
- Niveles: **Principiante, Novato, Intermedio, Avanzado y Élite** (umbrales configurables y versionados), calculados por ratio `1RM estimado / peso corporal` según sexo y ejercicio patrón (sentadilla, press banca, peso muerto, press militar, dominadas, etc.).
- Requiere sexo (masculino/femenino; si es “no especificado” se oculta el estándar) y peso corporal desde `BodyWeightLog` (último registro). Si faltan, se muestra solo progreso personal.
- Mapeo curado de ejercicios/variantes a patrones; los ejercicios no reconocidos muestran solo progreso personal. Se muestra nivel por ejercicio patrón y un resumen global.
- Los umbrales incluyen fuente/cita y pruebas; se presentan como referencia orientativa, no como juicio médico.

### 6.7 Consistencia, saltos y logros
- **Semanal/mensual**: `adherencia = completadas / (planificadas transcurridas − saltos justificados)`. Los descansos no cuentan; los saltos justificados son **neutrales** (se excluyen del denominador y no rompen la racha); los injustificados cuentan como no completados. Si el denominador es 0, se muestra “sin datos”. Las reprogramadas cuentan en la nueva fecha y no penalizan la original. Las sesiones parciales no cuentan como completadas.
- **Racha**: ocurrencias planificadas consecutivas completadas o con salto justificado (neutral), ignorando descansos; un salto injustificado o una ocurrencia omitida la rompe. Se definen empates de semana con lunes como inicio y zona horaria del usuario; cambios de plan afectan solo a ocurrencias futuras.
- **Logros**: registro declarativo en código (id, evento disparador, condición, icono, descripción), evaluación idempotente tras sesión/check-in/pasos, desbloqueo local persistente en `AchievementState` (no se revocan al borrar datos salvo reset manual). Catálogo inicial en Fase 3 e UI de notificación/toast.

### 6.8 Pasos — servicio en primer plano confirmado
- `SensorManager.TYPE_STEP_COUNTER` con permiso runtime `ACTIVITY_RECOGNITION`; servicio en primer plano `StepCounterService` con notificación persistente (tipo `health`) para contar con la app cerrada. Permisos: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH`, `POST_NOTIFICATIONS` (Android 13+).
- El usuario puede activar/desactivar el seguimiento desde ajustes (con explicación de batería y notificación). Al iniciar se guarda línea base; se detecta reinicio del dispositivo (contador vuelve a 0), cambio de día/zona horaria y se guarda el bucket diario en `StepDay`. Se actualiza el resumen al volver a la app.
- Si no hay sensor, el permiso se deniega o el dispositivo lo limita, la UI lo indica y se ofrece esperar a permisos/desactivar; sin Health Connect en el alcance inicial. La pantalla muestra última actualización y estado del servicio.

### 6.9 Planes, ocurrencias y reprogramación
- **Plan fijo por días de la semana**: `PlanScheduleDay` define para cada día de la semana si toca sesión (fuerza/cardio) o descanso; las ocurrencias se generan semana a semana sobre fechas locales.
- **Plan cíclico**: `PlanCycleStep` define una secuencia ordenada (p. ej. Empuje → Descanso → Tirón → Descanso → Pierna → Descanso); `PlanCycleState` apunta al siguiente paso y fecha. Cada paso ocupa un día local: al terminar el día, un paso de descanso se marca `REST` y avanza solo; una sesión sin completar/saltar se marca `SKIPPED_UNJUSTIFIED` y avanza el ciclo; una sesión completada o saltada avanza al siguiente paso para el día siguiente.
- **Saltar**: se puede antes o después del día; guarda motivo/nota y si es justificado; estado `SKIPPED_JUSTIFIED`/`SKIPPED_UNJUSTIFIED`; en cíclico avanza el ciclo. Justificado = neutral en consistencia/racha.
- **Reprogramar**: en fijo mueve la sesión a otra fecha (ocurrencia original `RESCHEDULED` neutral y nueva ocurrencia en destino; si hay conflicto se avisa). En cíclico pospone el paso actual a la fecha destino y los días intermedios se tratan como pausa/descanso, conservando el orden del ciclo.
- **Editar plan**: los cambios afectan solo a ocurrencias futuras; las sesiones iniciadas/completadas mantienen su snapshot. Solo hay un plan activo a la vez (los demás quedan como plantillas); cambiar de plan conserva el historial. Fechas y cambios de día usan la zona horaria local del usuario; una sesión que cruza medianoche pertenece a la fecha de inicio.
- **Sesión activa**: al iniciar una ocurrencia se crea/abre el borrador persistido en Room; si el proceso muere o gira la pantalla se restaura la sesión y el temporizador.

### 6.10 Temporizador de descanso y sesión activa — servicio en primer plano confirmado
- `WorkoutTimerService` (primer plano, notificación persistente con acciones ±15 s, pausar/reanudar y finalizar) corre mientras hay una sesión activa o un descanso en curso; al terminar emite sonido/vibración y actualiza la notificación.
- El estado del descanso (inicio/fin, duración, pausa) y del cronómetro de sesión se guarda para sobrevivir cierre de app/rotación; no se usan alarmas exactas. Si el usuario deniega notificaciones, se explica la limitación y se mantiene el temporizador en primer plano cuando la app está visible.
- El RIR es opcional con sugerencia editable precargada; si el usuario lo omite se guarda `null` y las reglas de PR/progresión/recuperación usan valores conservadores.

## 7. Integración de activos

### 7.1 Dataset de ejercicios (`hasaneyldrm/exercises-dataset`)
- 1.654 ejercicios, instrucciones en 10 idiomas (incluido español), GIFs (180×180) y miniaturas (180×180).
- **Todos los recursos se empaquetan directamente en la app**; no se descargan de red. La app es 100 % offline salvo la parte social opcional (Supabase).
- **Tamaños reales del repositorio**: `data/exercises.json` 16,6 MB; `images/` 8,5 MB (1.654 JPG); `videos/` 122,8 MB (1.654 WebP, media ~95 KB). Total media ≈ 131 MB.
- **Licencia**: código/datos/estructura MIT; **media (imágenes/GIF) © Gym visual**, incluida en el repo con permiso y sujeta a sus términos. Mantener atribución `© Gym visual — https://gymvisual.com/`, incluir la mención de inclusión en la pantalla de licencias/créditos y revisar condiciones antes de distribuir la app.
- Estrategia de empaquetado:
  1. Script reproducible `tools/import_exercises.py` que procese el dataset y genere:
     - **JSON compacto** en `assets/`: campos necesarios + **traducciones completas a español y euskera** de nombres, instrucciones y pasos (original inglés conservado como referencia). Para el euskera, pipeline de traducción asistida + revisión con glosario/tabla versionada (`tools/translations/`), validado por tests de completitud (1.654 ejercicios con es y eu). Referencia de tamaño: es+en con pasos ≈ 2,5 MB; solo español ≈ 1,1 MB; gzip ≈ 0,13 MB (añadir euskera incrementa el JSON; medir y, si hace falta, gzip/asset comprimido).
     - **Glosario/tabla de traducción** de nombres de ejercicios, categorías, equipo, músculos, etiquetas e instrucciones a español y euskera, revisable y ampliable a más idiomas.
     - **Miniaturas** en `assets/exercises/images/`.
     - **GIFs** en `assets/exercises/videos/` o **WebP animado** (Android 11+ y Coil lo soportan) si el script verifica que reduce ≥ 20 % y decodifica correctamente, manteniendo calidad aceptable.
     - **Seed transaccional** a Room en el primer arranque a partir del JSON compacto (decisión cerrada; se actualiza por `catalogVersion` sin tocar datos de usuario).
  2. Mapear `image`/`gif_url` del dataset a rutas de assets y guardar `attribution` por ejercicio para mostrarlo en el detalle y en la pantalla de licencias.
  3. Medir tamaño del APK en Fase 0; al distribuirse por GitHub Releases/F-Droid no hay límite de módulo base de Play, pero conviene reducir con WebP animado si el ahorro es significativo y tener en cuenta el peso del repo para F-Droid.
  4. Cargar desde assets con Coil (sin red, sin caché remota); las listas usan placeholder/miniatura y el GIF se carga al abrir el detalle.
- **Licencias**: los datos/código son MIT; la media es © Gym visual con atribución obligatoria. La pantalla de "Licencias y créditos" mencionará explícitamente que se incluyen estos recursos y sus licencias/atribuciones, además de las fuentes y librerías usadas.

### 7.2 MuscleMapJS (`abdofallah/MuscleMapJS`)
- Es una librería TypeScript/Canvas web; **no se puede usar directamente en Android nativo**.
- Plan recomendado: **portar los datos de trazados SVG y la taxonomía de 69 músculos/unidades a Kotlin/Compose Canvas** (o generar VectorDrawables), reutilizando la lógica de heatmap, estilos, selección y locales. **Todo queda empaquetado en la app** (sin red).
- Licencia MIT; mantener créditos a MuscleMapJS y al MuscleMap Swift original en la pantalla de licencias/créditos.
- Alternativa rápida de prototipo (no recomendada para producción): WebView con el JS empaquetado; peor rendimiento/integración.
- Mapeo dataset → músculos MuscleMap en tabla curada (ver 5.3).

## 8. Pantallas principales

1. **Onboarding**: perfil (nombre, sexo, peso, altura, unidades), objetivo semanal, permisos de pasos/notificaciones, explicación de privacidad; opción de activar social más tarde.
2. **Inicio**: sesión de hoy/planificada, resumen de recuperación, pasos, racha/consistencia, accesos rápidos.
3. **Planes**: lista, detalle, editor de sesiones/ejercicios/series, programación fija por días de la semana o rotación cíclica ordenada, gestor de días saltados/reprogramados.
4. **Entrenamiento**: lista de ejercicios, registro de peso/reps/RIR por serie, temporizador de descanso, añadir serie, saltar con motivo, finalizar sesión; cardio integrado o día de cardio.
5. **Ejercicios**: búsqueda, fila con Grupo muscular (desplegable con áreas generales desplegables —Pierna delantera, Pierna trasera, Pecho, Core, Espalda, Brazo, Hombro y Cuello— y dentro los grupos musculares), Equipo y Tipo (desplegable Fuerza/Isométrico/Cardio/Estiramiento; cardio fuera del filtro de grupo muscular, isométricos con su propio tipo y filtros de grupo/equipo, y estiramientos separados de fuerza, sin estímulo ni fatiga), filtros por los mismos grupos/partes que Recuperación y énfasis con todas las partes del grupo elegido, mostrando todos los ejercicios donde la parte sea PRIMARY (y si no hay ninguno, todos los que la contengan como secundario/estabilizador con el rol indicado) ordenados de mayor a menor estímulo con porcentaje relativo al máximo del propio ejercicio (coherente con la ficha) y barra visual, detalle con GIF, instrucciones y músculos implicados como grupos musculares desplegables (sin áreas generales en la ficha, solo el grupo dominante abierto, con porcentajes relativos graduados por parte y textos Principal/Secundario/Estabilizador; los estiramientos muestran aviso sin estímulo ni fatiga), evolución de fuerza del ejercicio con selector de métrica, gráfica e historial.
6. **Recuperación**: mapa corporal interactivo con zoom/desplazamiento limitado, heatmap por recuperación, detalle por músculo, check-in diario adaptativo e historial.
7. **Progreso**: PRs/1RM, predicción siguiente sesión, nivel de fuerza, consistencia semanal/mensual, pasos, logros.
8. **Social (opcional)**: login/registro, perfil y foto.
9. **Ajustes**: unidades, idioma, notificaciones, exportar/importar datos, cuenta social, información de licencias/atribución.

## 9. Roadmap por fases

### Fase 0 — Fundaciones
- Definir nombre visible e icono provisional (el package se mantiene `eus.christian.myapplication`).
- Añadir dependencias y verificar compatibilidad con el stack actual (DI, Room/KSP, Navigation, DataStore, Serialization, Coil, WorkManager).
- Pipeline de recursos empaquetados: `tools/import_exercises.py`, JSON compacto, miniaturas, GIFs/WebP, traducciones de nombres es/eu, base Room pre-poblada y pantalla de licencias/créditos con atribuciones.
- Internacionalización base: recursos `values-es`/`values-eu`, detección del idioma del sistema y override en ajustes (DataStore + locale por app).
- Design system inicial inspirado en GymMane (sección 5.4): paleta oscura/AMOLED/clara, tipografía, formas y componentes base (`EmberCard`, `PillButton`, `FloatingBottomBar`, etc.), navegación, DI, base de datos vacía, configuración de tests y CI local.
- **Aceptación**: app compila, navega entre placeholders, tests base pasan, Room y DI operativos; recursos empaquetados cargan sin red, tamaño medido y cambio de idioma es/eu funcional.

### Fase 1 — Núcleo offline de entrenamiento
- Catálogo de ejercicios + biblioteca con búsqueda/filtros/detalle en español/euskera, con todos los metadatos, miniaturas y GIFs empaquetados localmente (sin red).
- CRUD de planes, sesiones, ejercicios y series; programación fija por días de la semana o rotación cíclica con `ScheduledOccurrence`, snapshots de sesión y reglas de skip/reprogramación (6.9).
- Ejecución de sesión: registrar peso/reps/RIR, descanso, saltar día con/sin justificación, reprogramar; persistencia de sesión en curso ante cierre/rotación.
- Registro de cardio (día suelto o dentro de sesión) con plantillas de cardio.
- Historial básico.
- **Aceptación**: usuario puede crear un plan, programarlo, entrenar con registro completo, saltar/reprogramar días y consultar historial; funciona sin red.

### Fase 2 — Recuperación, mapa muscular y check-in adaptativo
- Port de MuscleMap a Compose Canvas + mapeo dataset→músculos validado para los 1.654 ejercicios (incluidos los 37 de cardio).
- `RecoveryEngine` con decaimiento temporal, heatmap en mapa, detalle por músculo y defaults por grupo.
- Check-in diario con recordatorio local, política híbrida confirmada, registro de motivos/contexto, `CalibrationEvent` y calibración acotada persistente; tests con reloj falso.
- **Aceptación**: tras registrar series el mapa baja y se recupera con el tiempo; el check-in aplica modificador contextual o corrige calibración según las reglas y hay tests unitarios exhaustivos.

### Fase 3 — Progreso inteligente y hábitos
- Doble progresión ajustable + sugerencias de peso/reps (una única recomendación).
- Calculadora/manual + PR/1RM automáticos, predicción de siguiente sesión, niveles de fuerza con `BodyWeightLog`.
- Consistencia semanal/mensual con saltos justificados neutrales, servicio en primer plano de pasos (`StepCounterService`) y logros.
- **Aceptación**: motores de dominio testeados; pantallas de progreso muestran datos coherentes con el historial; servicio de pasos gestiona permisos, reinicio y día correctamente.

### Fase 4 — Social opcional con Supabase (única parte online)
- Configuración del proyecto Supabase, esquema SQL + RLS + bucket de avatares, documentación de setup y credenciales fuera de Git.
- Auth email/contraseña, perfil, foto, activación/desactivación desde ajustes.
- Sin amigos ni feed en el alcance inicial.
- **Aceptación**: la app sigue siendo plenamente funcional sin login; con social activado se registra, inicia sesión, edita perfil y sube foto con políticas verificadas.

### Fase 5 — Pulido y release
- Notificaciones/recordatorios de sesiones, export/import de datos, accesibilidad, revisión de traducciones es/eu, rendimiento y tamaño APK.
- Pantalla de licencias/créditos definitiva (incluye mención de inclusión de dataset, Gym visual, MuscleMapJS/MuscleMap, fuentes), builds release, pruebas en dispositivo (sensor de pasos, GIFs locales, Supabase).
- **Aceptación**: checklist de release completo y pruebas manuales/automatizadas en dispositivo.

## 10. Estrategia de pruebas

- **Unitarias (JVM)**: `RecoveryEngine` (decaimiento, acumulación, calibración, límites), `ProgressionEngine`, `PrCalculator`, `RepPrediction`, `StrengthLevel`, `ConsistencyCalculator`, generador de calendario fijo/cíclico y reprogramación, reglas de logros, mapeo de músculos, completitud de traducciones es/eu, cálculo de 1RM con RIR nulo, temporizador/servicio de sesión.
- **Integración/UI**: restauración de sesión tras muerte de proceso/rotación, temporizador de descanso en segundo plano, cambio de idioma es/eu y del sistema, persistencia de skip/reprogramación.
- **Datos**: DAOs Room con base en memoria, migraciones, seed del catálogo.
- **UI**: Compose UI tests para flujos críticos (registrar serie, saltar día, check-in, crear plan).
- **Integración**: repositorios con fakes; Supabase con proyecto de pruebas o mocks.
- **Dispositivo**: sensor de pasos, permisos, carga de GIFs locales desde `assets/` sin red, rendimiento del mapa y listas largas.
- **Herramientas**: reloj inyectable (`Clock`) para recuperación/fechas; `kotlinx-coroutines-test`.

## 11. Riesgos y mitigaciones

| Riesgo | Mitigación |
|---|---|
| Alcance muy grande | Fases con aceptación clara; MVP offline primero; social al final y opcional |
| Licencia de media Gym visual incluida en la app | Mantener atribución `© Gym visual — https://gymvisual.com/`, pantalla de licencias/créditos mencionando la inclusión, revisar términos antes de distribuir/pedir licencia propia si aplica |
| Port de MuscleMapJS | Port nativo de datos de trazados MIT empaquetados en la app; prototipo temprano en Fase 2; WebView solo como respaldo; créditos en licencias |
| Fórmula de recuperación heurística | Parámetros configurables, límites acotados, check-in híbrido con eventos auditables y avisos; tests; no presentar como consejo médico |
| Pasos en segundo plano | Servicio en primer plano `StepCounterService` (tipo `health`) con notificación persistente y permiso de notificaciones; manejar reinicio/día/sensor ausente, consumo de batería y desactivación por el usuario |
| Traducción de 1.654 nombres e instrucciones de ejercicios (es/eu) y etiquetas | Glosario/tabla de traducción versionada, pipeline asistido + revisión, tests de completitud y fallback al español/inglés solo si faltara alguna entrada |
| Servicio en primer plano (notificación permanente/batería) | Explicar beneficio al activar, permitir desactivar, notificación clara y degradar a conteo solo con app abierta si se deniega/desactiva |
| Temporizador de descanso en segundo plano | Servicio en primer plano `WorkoutTimerService` con notificación persistente, aviso sonoro/vibración, restauración de estado y sin alarmas exactas |
| Compatibilidad de librerías con AGP 9.5.3 / Kotlin 2.2.10 / SDK 37 | Validar dependencias y versiones al inicio de Fase 0 antes de construir features |
| Supabase sin configurar | App offline-first; credenciales fuera de Git; social tras flag desactivado por defecto |
| Licencia de GymMane/GPL si se copia código o arte | Usarlo solo como inspiración visual; implementación y assets propios (o con licencias MIT/OFL/CC compatibles y atribución) |
| Tamaño de la app y del repo por recursos empaquetados (~131 MB media + JSON) | JSON compacto (~1–2,5 MB), base Room pre-poblada, GIF→WebP animado si reduce tamaño, medir APK en Fase 0; distribución por GitHub Releases y F-Droid sin límites de Play, pero cuidar el tamaño del APK y del repositorio |
| Garantizar funcionamiento 100 % offline salvo social | Todos los recursos en `assets/`; prohibido descargar media de red; única dependencia online es Supabase (opcional y desactivada por defecto) |

## 12. Decisiones confirmadas (2026-12-18)

1. **Alcance y orden**: MVP offline por fases (Fases 0–3 primero); área social en Fase 4, opcional y al final.
2. **Package**: se mantiene `eus.christian.myapplication`. **Nombre visible: PumpGrid**.
3. **Niveles de fuerza**: estándares por sexo y peso corporal (ratio 1RM estimado / peso corporal por ejercicio patrón). Si faltan sexo o peso, se muestra solo el progreso personal hasta completar el perfil.
4. **Pasos**: sensor `TYPE_STEP_COUNTER` con permiso `ACTIVITY_RECOGNITION`, mediante **servicio en primer plano** con notificación persistente para contar con la app cerrada (sin Health Connect en el alcance inicial).
5. **Recursos incluidos en la app (actualizado)**: todos los recursos mencionados (JSON de ejercicios, miniaturas, GIFs y mapa muscular) se empaquetan directamente en la app y funcionan sin red. No se descargan de red. Se incluye una pantalla de licencias/créditos que menciona explícitamente su inclusión y cumple las atribuciones/licencias (dataset MIT, media © Gym visual, MuscleMapJS/MuscleMap MIT, fuentes OFL). El código de la app se licencia bajo **GPL-3.0** (`LICENSE`).
6. **Alcance social (Fase 4)**: solo autenticación email/contraseña + perfil + foto de perfil en Supabase; es la única parte online y es opcional. Sin amigos ni feed en el alcance inicial.
7. **Idiomas**: interfaz en **español y euskera**, detectando el idioma del sistema por defecto con opción de cambiarlo dentro de la app; recursos preparados para más idiomas. Nombres, etiquetas e **instrucciones de los 1.654 ejercicios traducidas a es/eu** (original en inglés conservado).
8. **Distribución y licencia**: GitHub Releases (APK firmado) y opcionalmente F-Droid; sin Play Store. **Licencia del código de la app: GPL-3.0** (`LICENSE` en la raíz); dependencias compatibles (MIT/Apache-2.0/OFL) y media de Gym visual sujeta a su propia licencia/atribución. Pendiente: README con instrucciones de compilación, notas de release y `NOTICE`/créditos de recursos de terceros.
9. **Recuperación adaptativa (política híbrida)**: motivos contextuales (sueño/calorías/esfuerzo/estrés/enfermedad) aplican modificador temporal y, si se repiten, ajustan ligeramente la calibración base; sin motivo se corrige directamente la calibración con límites; acierto mantiene parámetros.
10. **Login social**: email + contraseña con Supabase Auth; nombre de usuario visible en el perfil; perfil y foto opcionales, única parte online.
11. **Saltos justificados**: neutrales para consistencia y racha (se excluyen del denominador y no rompen la racha); saltos injustificados cuentan como no completados.
12. **Nombre visible**: se decide en Fase 0 antes de publicar; package se mantiene.
13. **Plan variable = rotación cíclica**: secuencia ordenada de pasos (sesiones/descansos) que avanza un paso por día independientemente del día de la semana. No se usa el modelo de cupo semanal flexible.
14. **Temporizador de descanso/sesión activa**: servicio en primer plano con notificación persistente mientras la sesión/descanso está activo; avisos fiables en segundo plano sin alarmas exactas.
15. **RIR**: opcional con sugerencia editable precargada; si se omite se guarda `null` y se aplican reglas conservadoras.

### Decisiones menores pendientes (no bloquean Fase 0)
- Nombre visible final de la app (se decide en Fase 0).
- Proyecto Supabase y credenciales (necesarios recién en Fase 4). Proyecto creado en West EU (Ireland) y claves locales configuradas.
- Revisión editorial de las instrucciones automáticas (`MACHINE_ASSISTED`) en euskera: los 1.324 nombres originales es/eu están revisados (`ASSISTED_REVIEWED`, con overrides curados y naturalización), los 330 nuevos de free-exercise-db son traducciones asistidas (`MACHINE_ASSISTED`) y faltan las instrucciones eu por revisión editorial.
- Recordatorios locales de sesiones: Fase 5; recordatorio diario de check-in: incluido en Fase 2.

### Estado de implementación (2026-12-18)
- **Fase 0 completada**: stack, Room v1, catálogo offline (1.654 ejercicios + 16.956 mapeos), Material 3 + Nunito, es/eu con override, servicios declarados, licencias, tests y CI local.
- **Recursos**: GIFs convertidos a WebP animado con ffmpeg cuando reduce ≥20 % y SSIM ≥0.985 (1.320 WebP + 4 GIF conservados; 56,2 MB frente a 122,8 MB); catálogo JSON 3,49 MB; APK release ~77 MB.
- **Traducciones**: 1.654 nombres es/eu (1.324 originales `ASSISTED_REVIEWED` y 330 nuevos `MACHINE_ASSISTED` desde free-exercise-db; español con overrides curados y naturalización, euskera desde el español revisado con léxico protegido) e instrucciones eu generadas de forma asistida (`MACHINE_ASSISTED`, pendientes de revisión editorial). Se añade **inglés** completo (interfaz, taxonomía y catálogo de ejercicios; 1.324 nombres/instrucciones/pasos, con `0609` completado asistidamente) y la revisión anatómica individual de músculos para los 1.654 ejercicios (`tools/exercise_muscle_review.json`).
- **Fase 1 completada**: planes fijos y cíclicos, editor de sesiones/ejercicios/series y cardio, calendario con ocurrencias/rollover/skip/reprogramación, ejecución de sesión con series peso/reps/RIR, temporizador de descanso persistido, biblioteca con filtros/detalle/GIF e historial básico. Añadida opción «Por lado (unilateral)» en series (Room v2).
- **Fase 2 completada**: port de MuscleMapJS a Compose Canvas (4 modelos, 69 músculos/unidades, heatmap, selección por toque y lista accesible), `RecoveryEngine` con decaimiento/RIR/reps/por lado/cardio/contexto, `CheckinEngine` híbrido, check-in diario con motivos/dirección/nota, calibraciones auditadas, historial y recordatorio diario con WorkManager.
- **Fase 3 completada**: doble progresión y predicción con ajuste por recuperación, PR automáticos (peso máx./1RM estimado/reps) y calculadora Epley/Brzycki, niveles de fuerza por sexo/peso corporal, consistencia semanal/mensual con calendario y racha, pasos con `StepCounterService` en primer plano y `StepBucketTracker`, logros con evaluador y catálogo de 20 logros; pantalla de Progreso ampliada.
- **Ajustes de UX**: modo oscuro automático del sistema con opción de forzar oscuro/claro/AMOLED, ajustes de temporizadores (descanso predeterminado, inicio automático y sobrescrituras específicas por ejercicio editables en sesión, en el detalle del ejercicio y en Ajustes) y de sonidos de pulsación/vibración (además de aviso sonoro/vibratorio al terminar un descanso), feedback táctil/sonoro propio en componentes (pulsación, selección, inicio y completado) y contorno fino del músculo seleccionado respetando los huecos del trazado.
- **Onboarding inicial**: al primer arranque se muestran 4 pasos (bienvenida, modelo corporal Hombre/Mujer que se usa por defecto en el mapa muscular, nombre y peso opcionales, resumen/privacidad) y se guarda el perfil local; después la app recuerda que el onboarding está completado.
- **Mapa muscular por subpartes**: sin formas superpuestas inventadas; se usan las piezas anatómicas que ya separa el dibujo (p. ej. fila inferior de abdominales para `lower-abs`, tiras interna/externa del cuádriceps, piezas del deltoides femenino) y se trazan líneas negras de división sobre el área existente cuando el músculo es una sola pieza (pecho superior/inferior, deltoides anterior/posterior, trapecio superior/medio/inferior, bíceps, tríceps, antebrazo, isquios, glúteo, espalda alta/baja, etc.). Cada subparte es seleccionable al tocar y, si no tiene fatiga propia, hereda la recuperación del músculo padre; al pulsar una pieza anatómica propia (p. ej. deltoides medio o cuádriceps central) solo se resalta esa pieza, y los padres sin pieza propia (pecho, abdominales, trapecio) resaltan sus subpartes. La ficha del músculo seleccionado muestra barras de recuperación: la del grupo general (media de sus partes) arriba y la de la parte concreta seleccionada debajo; doble toque en una parte alterna entre parte y grupo. El mapa corporal es superficial y entrenable: reutiliza las piezas y trazados existentes para las partes visibles (cabezas del bíceps con corte longitudinal siguiendo la inclinación del brazo, tríceps, antebrazo, isquios, glúteo mayor/medio, cuádriceps, sartorio, tensor, trapecio superior/medio/inferior, pectoral mayor, abdomen, gemelos, dorsal ancho, infraespinoso/redondo mayor y erector) con cortes suaves cuando hace falta, sin formas inventadas; los músculos profundos, ocultos o solo estabilizadores (`pectoralis-minor`, `transverse-abdominis`, `levator-scapulae`, `rhomboid-major`, `rhomboid-minor`, `rotator-cuff`, `teres-minor`, `brachialis`, `coracobrachialis`, `gluteus-minimus`, `multifidus`, `quadratus-lumborum` y `psoas-major`) no se dibujan como piezas propias y su superficie se reutiliza como parte del músculo superficial padre, mientras que `hip-flexors` se obtiene dividiendo la fibra superior del aductor y `serratus` recibe solo 3 costillas superiores del oblicuo (la más alta, la central y la última; la parte superior del oblicuo permanece en `obliques` junto al resto; desasignadas de `obliques`) sin dibujar sus blobs superpuestos; todos siguen en taxonomía, recuperación y listas. `head`, `hair`, `ankles` y `feet` no se dibujan porque el viewBox se recorta al cuerpo y termina en la pantorrilla/tibial, y `hands` y `knees` se dibujan en gris sin selección ni seguimiento. Los mapas de Recuperación, planes y sesiones comparten altura proporcional y recorte a su área, y admiten zoom/desplazamiento con límites; el doble toque en un área vacía restablece el zoom. En la biblioteca se puede filtrar por énfasis en una parte muscular concreta. Los pesos muertos y bisagras incluyen trapezio superior e inferior; en el peso muerto clásico el trapecio trabaja de forma secundaria. También se despliegan bíceps (cabezas larga/corta, braquial anterior y coracobraquial), tríceps (tres cabezas), antebrazo (anterior/posterior/lateral), isquiotibiales (semitendinoso, semimembranoso y bíceps femoral largo/corto), glúteo (mayor/medio/menor), espalda alta (dorsal ancho, redondo mayor y redondo menor), romboides (mayor/menor) y espalda baja (erector de la columna, cuadrado lumbar, multífidos y psoas mayor). Los mapas usan las piezas anatómicas ya existentes en el dibujo (cabezas del tríceps dorsal, piezas del antebrazo, isquios y glúteo) o líneas de división suaves sobre la silueta cuando solo hay una pieza; nunca formas superpuestas inventadas. Por defecto se asume recuperación completa de un músculo en 3 días desde una sesión; los check-ins calibran la vida media y pueden alargar el horizonte hasta el máximo fisiológico de 7 días. En el onboarding se solicita permiso de notificaciones y en Ajustes se pueden desactivar por tipo (recordatorio de check-in y notificación de sesión). Recuperación muestra solo el cuerpo del sexo elegido en el onboarding. Para mujeres se añade seguimiento opcional del ciclo menstrual/embarazo (manual o vía Health Connect) que ajusta recuperación, descanso y predicciones de rendimiento. Home integra el panel de progreso (métricas, consistencia, PRs, fuerza, pasos con objetivos diario/semanal configurables, logros e historial). Las herramientas (calculadora de 1RM y perfil de fuerza) se agrupan en un botón «Herramientas» y la pestaña de Ejercicios pasa a ser la biblioteca con filtros y detalle de ejercicio con GIF/instrucciones/pasos. Las fotos del feed se pueden ampliar a pantalla completa y respetan orientación vertical/horizontal. Ajustes incluye buscador y grupos desplegables, los botones de Social/Ajustes aparecen en todas las pantallas y los sonidos de pulsación cubren botones, chips, toggles y navegación. En el editor de ejercicios de una sesión del plan las tarjetas son desplegables, numeradas y separadas por una barra/divisor. Inicio permite cambiar de plan activo rápidamente. En Rendimiento, Sesiones está junto a Herramientas y Planes es un botón grande justo debajo de ambos; en la hoja de un día se puede añadir una sesión extra de plantilla (p. ej. Push) aunque no esté programada. El check-in diario es una ventana única con todos los grupos desplegables y subpartes anidadas: se puede ajustar un grupo entero o una parte concreta, el ajuste se aplica solo a ese grupo/parte (nunca como modificador global), lo que el usuario no cambia se da por correcto y se guarda en lote. En Recuperación la sección «Todos los músculos» es un desplegable que contiene grupos/músculos también desplegables, y el historial de check-ins es desplegable; cada check-in histórico se puede editar (Cuadra/No cuadra, dirección, motivo y nota) o eliminar con confirmación, recalculando la calibración. Los deltoides se subdividen en anterior/medio/posterior, el cuádriceps en central/interno/externo, el bíceps en cabezas larga/corta con braquial y coracobraquial, el tríceps en tres cabezas, el antebrazo en tres compartimentos, los isquiotibiales en semitendinoso/semimembranoso/bíceps femoral (largo/corto) y el glúteo en mayor/medio/menor, la espalda alta en dorsal ancho/redondo mayor/redondo menor, los romboides en mayor/menor y la espalda baja en erector de la columna/cuadrado lumbar/multífidos/psoas mayor.
- **Fase 4 (código) completada y ampliada a blog/feed**: área social opcional con Supabase-kt (Auth email/contraseña + deep link de confirmación, perfil con RLS, avatar 256 px WebP, stats públicas con entrenos/PRs/volumen total y mensual/racha que se actualizan automáticamente tras sesión con internet sin publicar, toggle para desactivarlo, feed tipo blog con publicaciones **manuales** de estado/PR/rutina/estadísticas/fotos WebP máx. 720p calidad 75, y borrado de publicaciones propias desde la app con RLS); esquema SQL/RLS en `supabase/migrations/20261219000000_social.sql` y `20261219010000_feed.sql`, función Deno y guía en `docs/SUPABASE_SETUP.md`. Desplegada `delete-account`; pendiente ejecutar la segunda migración SQL (feed) en el proyecto remoto.

## 13. Arranque de Fase 0 (siguiente paso)

Checklist detallada y criterios de aceptación en **`docs/TECH_SPEC.md §13`**. Resumen:

1. Validar dependencias/versiones y build base (Kotlin serialization, KSP, Hilt, Room, Navigation Compose, Coil 3, AppCompat, Supabase-kt, WorkManager, testing).
2. Esqueleto de paquetes, tema Material 3 + Nunito, i18n es/eu con override, navegación placeholder y declaración de servicios/canales de notificación.
3. Room v1 completo, converters, DAOs, migraciones y seed desde catálogo; Hilt y `AppClock`.
4. Scripts `tools/import_exercises.py` y `tools/import_musclemap.py`, traducciones es/eu, assets de media/licencias y medición de tamaño del APK.
5. Design system base y galería de componentes; pantalla de licencias/créditos.
6. Tests base y CI local; `./gradlew testDebugUnitTest lintDebug assembleDebug`.

## 14. Documentos de especificación

- [PLAN.md](PLAN.md): visión, requisitos, arquitectura, diseño visual, fases y decisiones.
- [DOMAIN_SPEC.md](DOMAIN_SPEC.md): reglas de negocio cerradas (calendario/ciclo, recuperación, doble progresión, PR, predicción, niveles, consistencia, logros, pasos, temporizador, i18n, export/import).
- [TECH_SPEC.md](TECH_SPEC.md): stack, esquema Room, pipeline de assets, MuscleMap, servicios/permisos, Supabase, UI/pantallas, testing/CI, release y checklist de Fase 0.
