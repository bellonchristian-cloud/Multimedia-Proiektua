# Especificación de dominio — App de entrenamiento

> Documento de cierre del planteamiento (2026-12-18). Complementa a `docs/PLAN.md`.
> Todas las fórmulas, umbrales y tablas son **valores iniciales configurables y versionados**; los cambios se harán en archivos de configuración con tests, no dispersos por el código.

## 1. Convenciones generales

- **IDs**: UUID v4 en texto (generados en la app). Estables para export/import y futura sincronización.
- **Fechas/hora**: `Instant` en UTC para timestamps (almacenado como millis), `LocalDate` (zona horaria del usuario en el momento del evento) para días, semanas, meses, ocurrencias y check-in. Una sesión que cruza medianoche pertenece a la fecha local de inicio. Cambios de zona horaria afectan solo a ocurrencias futuras.
- **Unidades internas**: peso en kg (`Double`, redondeo 0,01), distancia en km, duración en segundos, altura en cm. La UI convierte a lb/mi si el usuario lo elige.
- **Semana**: empieza en lunes (ISO-8601, días 1–7). Mes = mes natural local.
- **Validaciones**: RIR 0–10 (nullable), reps 1–1000, peso 0–1000 kg, FC media opcional 30–240 lpm, distancia 0–1000 km, duración 1–86 400 s, descanso 0–1800 s, incremento de peso ≥ 0.
- **Redondeo de UI**: recuperación en % entero (0–100); 1RM/Predicción a 0,1 kg; volumen a 1 kg (o toneladas).

## 2. Planes, calendario y ocurrencias

### 2.1 Tipos de plan
- Solo puede haber **un plan activo** a la vez; los demás son plantillas/archivados.
- **FIXED_WEEKDAYS**: `PlanScheduleDay` asigna cada día de la semana (1–7) a `WORKOUT` (fuerza/cardio) o `REST`. Se repite semanalmente.
- **CYCLIC_ROTATION**: `PlanCycleStep` define una secuencia ordenada de pasos `WORKOUT`/`REST`/`CARDIO`. Cada paso ocupa **un día local**; el ciclo avanza independientemente del día de la semana. `PlanCycleState` guarda `nextStepIndex` y `nextDate`.
- Ejemplo cíclico: `[Empuje, Descanso, Tirón, Descanso, Pierna, Descanso]`.

### 2.2 Estados de `ScheduledOccurrence`
`PLANNED` → `IN_PROGRESS` → `COMPLETED`
`PLANNED` → `SKIPPED_JUSTIFIED` | `SKIPPED_UNJUSTIFIED`
`PLANNED` → `RESCHEDULED`
Cualquier ocurrencia `REST` se marca `REST` (no es sesión).
- Una ocurrencia `COMPLETED` queda ligada a un `WorkoutSession` (estado `COMPLETED`) con snapshot de sesión/ejercicios/series.
- Una ocurrencia `IN_PROGRESS` bloquea el avance del ciclo hasta que la sesión se complete o se descarte; si cruza medianoche sigue siendo la ocurrencia de su fecha de inicio.

### 2.3 Generación y rollover
- Las ocurrencias de los días transcurridos se materializan al abrir la app o con el worker diario de WorkManager (`DailyRolloverWorker`).
- **FIXED_WEEKDAYS**: se genera una ocurrencia por cada fecha local transcurrida desde la activación. Un `WORKOUT`/`CARDIO` pasado sin sesión se marca `SKIPPED_UNJUSTIFIED`; un `REST` se marca `REST`.
- **CYCLIC_ROTATION** (rotación por puntero, alineada con GymMane): para cada día transcurrido desde `PlanCycleState.nextDate`:
  - Si el paso es `REST`: se materializa `REST` y avanza `nextStepIndex` y `nextDate += 1 día` (los días de descanso pasan solos).
  - Si es `WORKOUT`/`CARDIO` y no hay sesión iniciada: la sesión pendiente **no se marca injustificada ni avanza**; se traslada a la fecha de hoy conservando `nextStepIndex` y espera hasta que el usuario la complete o la salte. Si no existía ocurrencia de días anteriores se crea la de hoy. Los días pasados sin sesión en rotación no penalizan.
  - Si hay sesión `IN_PROGRESS`: no avanza hasta que termine/descarte. Al completar o saltar todo el día, el siguiente paso se fecha en `max(hoy, occurrence.plannedDate + 1 día)`.
- En planes cíclicos, la opción **saltar a la siguiente** marca la ocurrencia actual como `RESCHEDULED` (neutral) y agenda para el mismo día el siguiente paso del ciclo (avanzando `nextStepIndex` sin cambiar `nextDate`); si el siguiente paso es `REST`, hoy queda como descanso y se ofrece **Saltar descanso** para avanzar al siguiente paso. La opción **saltar todo el día** mantiene el salto con justificación/injustificación y agenda el siguiente paso para el día siguiente (`max(hoy, plannedDate + 1 día)`).
- `DailyRolloverWorker` es idempotente y se ejecuta al abrir la app y una vez al día; no se usa para notificaciones exactas.

### 2.4 Saltar y reprogramar
- **Saltar**: disponible antes o después del día (mientras la ocurrencia esté `PLANNED`/vencida). En planes de días fijos el diálogo ofrece "Saltar con justificación" (motivo obligatorio: `ILLNESS`, `FATIGUE`, `WORK_TRAVEL`, `LACK_OF_TIME`, `MOTIVATION`, `OTHER` + nota opcional) o "Saltar sin justificación". En planes cíclicos el diálogo permite además **saltar a la siguiente** del ciclo del mismo día, o elegir **saltar todo el día** con la justificación/no justificación habitual. Guarda timestamp.
- **Justificado** (`SKIPPED_JUSTIFIED`): neutral para consistencia y racha. Si el usuario puede finalmente hacer la sesión el mismo día, desde Inicio puede **desjustificarla**: la ocurrencia vuelve a `PLANNED`, se limpian motivo/nota y, en planes cíclicos, se restauran `nextStepIndex` y `nextDate` para poder completarla sin desajustar el ciclo.
- **Injustificado** (`SKIPPED_UNJUSTIFIED`): cuenta como no completado y rompe racha.
- **Reprogramar**:
  - Fijo: la ocurrencia original pasa a `RESCHEDULED` (neutral) y se crea una nueva ocurrencia `PLANNED` para la misma sesión en la fecha destino. Si en destino ya hay otra sesión, aviso de conflicto (se permite; el usuario decide).
  - Cíclico: se pospone el paso actual: `nextStepIndex` no cambia, `nextDate = fechaDestino`, la ocurrencia actual se marca `RESCHEDULED` y los días intermedios se consideran pausa (no generan ocurrencias ni penalizan). Conserva el orden del ciclo.
- No se puede reprogramar en el pasado ni a más de 90 días.

### 2.5 Edición y borrado
- Editar un plan afecta solo a ocurrencias futuras (`PLANNED`); las `IN_PROGRESS`/históricas tienen snapshot y no cambian.
- Cambiar `scheduleType` exige confirmación (reinicia `PlanCycleState` o `PlanScheduleDay` y conserva historial).
- No se borra un plan/sesión con historial: se archiva (`archivedAt`).

## 3. Sesiones, series, RIR y cardio

### 3.1 Series y RIR
- Al iniciar una ocurrencia se crea `WorkoutSession` con `SessionExercise` y `SessionSet` (copia de `PlanExercise`/`PlanSet`). Añadir serie durante la sesión crea un `SessionSet` nuevo.
- Cada `SessionSet` tiene una `SetLog` 1:1 con: `weightKg?`, `reps?`, `repsRight?` (repeticiones del lado derecho en series por lado), `rir?`, `completed`, `completedAt?`.
- **RIR opcional con sugerencia editable**: se precarga `PlanSet.targetRir`; si falta, `PlanExercise.targetRir`; si falta, el RIR específico del ejercicio configurado en la ficha (`exerciseRirOverrides`); y si no existe, el RIR predeterminado de Ajustes (`defaultTargetRir`, 2 inicial, 0–10 configurable). Al iniciar una sesión las series sin RIR explícito reciben ese valor efectivo, y un RIR explícito siempre tiene prioridad. En la sesión activa el RIR aparece junto a reps y peso en cada fila (celda tocable), y existe un **RIR general** que aplica el mismo valor a todas las series pendientes y a los logs ya existentes (`applyRirToAllLogs`, sin nuevos PRs). `null` en datos antiguos se resuelve con el valor efectivo en la UI y las reglas usan valores conservadores (ver 6–8).
- **Tipo de serie (`setType`)**: `EFFECTIVE` (por defecto), `WARMUP`, `DROP`, `FAILURE`, `REST_PAUSE`, `CLUSTER`. Solo `WARMUP` se excluye de volumen/PR/progresión (`isWarmup = true`); el resto cuenta como trabajo efectivo. Cada serie admite nota (`SetLog.notes`) y descanso propio (`SessionSet.restSec`; si es `null` usa el del ejercicio). Cada ejercicio del plan tiene su `restSec` específico, editable con presets o segundos (0 = sin temporizador, máx. 1800 s); al añadir un ejercicio nuevo se usa el descanso predeterminado de Ajustes. Los tipos y notas se editan desde la hoja de opciones de la serie.
- **Sesión ligera (`isLight`)**: se guarda en historial y estadísticas, pero no altera la progresión de próximos objetivos.
- **Ejercicios de peso corporal (`equipment = body weight`)**: el peso introducido en plan, sesión e historial representa el **lastre** y la carga efectiva para volumen, PRs, comparaciones y vista muscular es `peso corporal (último registro del perfil) + lastre`. Sin peso corporal configurado la base es 0. En la UI el campo se etiqueta como «Lastre (kg)» y se muestra el peso corporal base; el log conserva el lastre introducido.
- **Flujo de sesión activa estilo GymMane**: cabecera con estado, cronómetro y pausa; barra segmentada de ejercicios; ejercicio actual con grupo muscular, cambiar ejercicio, media, última marca y siguiente objetivo; filas de series con steppers de reps/peso y finalización (pulsar de nuevo el tick desmarca la serie como no completada); temporizador de descanso con barra segmentada, ±15 s y omitir; reordenar/añadir/quitar ejercicios; comparación de volumen con la última sesión completada del mismo `planSessionId`; finalizar/descartar.
- Series unilaterales (`isPerSide`, opción "Por lado" al crear/editar una serie): como en GymMane, cada serie registra **repeticiones izquierda y derecha por separado** (`SetLog.reps` = lado izquierdo, `SetLog.repsRight` = lado derecho). En la sesión activa las filas por lado muestran dos steppers (`Reps I`/`Reps D`) y el peso; ambos lados se inicializan iguales y se editan de forma independiente. El volumen y el estímulo de recuperación usan la suma/medias de ambos lados (`reps + repsRight`, con compatibilidad hacia atrás: si `repsRight` es `null` se asume `reps × 2`); los PR usan el lado conservador (mínimo). El flag se guarda en `PlanSet` y se copia al snapshot `SessionSet` al iniciar la sesión; las series extra heredan el flag de la última serie.
- Completar sesión: pasa a `COMPLETED` aunque falten series (sesión parcial: cuenta para historial/volumen, no para adherencia como completada en 10). "Descartar sesión" o "Finalizar sin guardar" la elimina/abandona sin contar y borra también sus PRs. Antes de iniciar una sesión desde el botón central de la barra inferior se muestra una cuenta atrás de 5 s con opciones Saltar y Salir.

### 3.2 Cardio
- **Registro** `CardioLog` (suelto o dentro de sesión): `type`, `distanceKm?`, `durationSec`, `avgHeartRateBpm?`, `intensity`, `notes?`, fecha/hora.
- **Tipos**: `RUNNING`, `WALKING`, `CYCLING`, `STATIONARY_BIKE` (bici estática), `SWIMMING`, `ROWING`, `ELLIPTICAL`, `STAIR_STEPPER`, `HIIT`, `OTHER`.
- **Intensidad**: `LOW`, `MODERATE`, `HIGH`, `MAX` (etiquetas con zona al lado: suave · zona 0, moderada · zona 1, alta · zona 2, máxima · zona 3; mismas zonas en las tarjetas y plantillas).
- **Frecuencia cardiaca media**: entrada manual opcional (etiquetada como opcional; en blanco se guarda `null`); no hay integración Bluetooth/Health Connect en el alcance inicial.
- **Cardio por día**: los registros de cardio se muestran agrupados por fecha en Rendimiento y en la hoja del detalle de cada día (tipo, duración, distancia, FC media opcional, intensidad con zona y notas).
- **Plantilla de cardio** dentro de un plan (`CardioTemplate`): tipo, distancia objetivo, duración objetivo, intensidad objetivo y notas. Una sesión `CARDIO` o `MIXED` puede tener plantillas de cardio además de ejercicios de fuerza.
- En una sesión mixta se pueden registrar uno o varios `CardioLog` ligados a la sesión.
- **Efectos**: cuenta para consistencia si está planificado en una ocurrencia; logros de cardio; no afecta PR/progresión de fuerza; impacto bajo en recuperación (sección 4.4).

### 3.3 Recordatorio de sesión planificada
- Ajustes locales: `sessionReminderEnabled` (activo por defecto) y `sessionReminderHour` (18:00 por defecto; 0–23 configurable).
- `SessionReminderWorker` (WorkManager periódico cada 24 h, hora local): llama a `ensureSchedule(today)` y consulta las ocurrencias de hoy del plan activo; notifica solo si hay alguna `PLANNED` de tipo `WORKOUT`/`CARDIO` y no hay sesión activa. En días de descanso, saltados, completados o con sesión en curso no notifica y limpia una notificación anterior.
- `SessionReminderScheduler` actualiza/cancela el trabajo periódico al cambiar el ajuste o la hora, y se reprograma en `App.onCreate`; al iniciar, saltar, reprogramar o terminar una sesión se cancela la notificación vigente. Canal `session_reminder`, permiso `POST_NOTIFICATIONS`; textos es/eu/en.

### 3.4 Fondo, persistencia y notificación de sesión
- El estado del temporizador activo se persiste en `DataStore` (`WorkoutTimerSnapshot`): sesión, ejercicio/índice, serie actual, peso/reps, descanso restante, pausa y tiempo pausado acumulado. La UI (`WorkoutViewModel`) y el servicio leen el mismo flujo, por lo que al salir y volver a la app (o si el proceso muere) se restaura cronómetro y descanso.
- `WorkoutTimerService` es un servicio en primer plano (`specialUse`) que mantiene viva la sesión en segundo plano y actualiza una notificación persistente con nombre de app/progreso, ejercicio, estado (en curso/descansando/en pausa), **cronómetro grande** (`notification_workout_timer`, tarjeta y medalla del cronómetro con colores/tema de la app: oscuro, AMOLED o claro), progreso de series en Android 16+ replica GymMane con `Notification.ProgressStyle` (título del ejercicio, subtexto X/Y, estado/serie/peso, insignia grande de cronómetro, segmentos por ejercicio con tracker y acciones `+15 s`/`Saltar descanso`/`Serie hecha`/`Pausar/Reanudar`); en versiones anteriores usa la tarjeta compacta personalizada. Al pulsar la notificación se abre directamente la pantalla de la sesión activa (`EXTRA_OPEN_WORKOUT` → ruta `workout`). Las acciones modifican el estado persistido; pausar congela cronómetro y descanso, reanudar los continúa.
- Al terminar o descartar la sesión se limpia el snapshot, el descanso y se detiene el servicio.
- La sesión pausada se reanuda automáticamente al añadir una serie o marcar una serie como hecha.
- **Repetir sesión el mismo día**: desde Inicio (tarjeta de rutina completada) o desde el detalle de un día, «Entrenar otra vez» crea una nueva ocurrencia `IN_PROGRESS` para la misma sesión del plan en la fecha actual (o clona la sesión si es histórica/standalone) y copia ejercicios/series/descansos como una sesión nueva. Pueden coexistir varias sesiones completadas el mismo día.
- **Editar sesión terminada**: al pulsar un día del calendario de consistencia o una tarjeta del historial se abre la hoja del día con estadísticas (ejercicios, series, volumen, tiempo), sesiones y ejercicios; al pulsar un ejercicio se editan peso/reps/RIR por serie (steppers o tocando el valor para teclear), se cambia el tipo de serie (`EFFECTIVE/WARMUP/DROP/FAILURE/REST_PAUSE/CLUSTER`), se marca hecha/sin hacer, se añaden o borran series y se puede quitar el ejercicio. El día permite **añadir una sesión extra** a partir de cualquier sesión de plan (p. ej. Push) aunque no esté programada ese día: se crea una sesión completada independiente (sin ocurrencia) con sus ejercicios y series listas para editar/registrar. También se pueden añadir **series sueltas** (sesión independiente «Series sueltas»): se muestran y editan en el detalle del día, pero al no ser sesiones planeadas no aparecen en la lista de sesiones de Rendimiento. Las ediciones usan `updateSetType` + `logSet(..., recordPr = false)` para no generar PRs nuevos ni mover fechas de logros.
- **Organización Inicio/Rendimiento**: Inicio muestra el día de hoy, la tira semanal, un **selector rápido de plan activo** (cambia de plan sin salir de Inicio), accesos rápidos, **Pasos** y después el **calendario general de consistencia** (con navegación de meses, estadísticas y detalle/edición del día); el selector de mes/año usa selección provisional y botón Aceptar. El resto de estadísticas —cardio registrado agrupado por día, series efectivas, PRs y fuerza— viven en la pantalla **Rendimiento**, que ocupa la antigua pestaña Planes. Se eliminaron las secciones de volumen por parte muscular y logros. **Sesiones** está junto a **Herramientas**; **Planes** es un botón grande de ancho completo justo debajo de Sesiones y Herramientas (y también se abre desde la tarjeta de Inicio si no hay plan activo), con cabecera de vuelta. La lista de historial de sesiones se eliminó porque el calendario ya abre el detalle de cada día. El texto PumpGrid de la barra superior vuelve a Inicio; el botón central de entrenar muestra una cuenta atrás de 5 s con Saltar/Salir antes de abrir la sesión.
- **Biblioteca y detalle de ejercicio**: la biblioteca muestra en la misma fila los desplegables **Grupo muscular**, **Equipo** y **Tipo** (**Fuerza / Isométrico / Cardio / Estiramiento**; en euskera *Indarra / Isometrikoa / Kardioa / Luzaketa* y en inglés *Strength / Isometric / Cardio / Stretch*). Los estiramientos (`isStretch = true`, 141 ejercicios) ya no se mezclan con Fuerza y no generan estímulo muscular, fatiga, volumen muscular, series efectivas, evolución de fuerza ni PRs. En Cardio el desplegable de grupo muscular queda deshabilitado y se muestran solo ejercicios de cardio con filtro de equipo; en Estiramiento se muestran solo estiramientos y el filtro de grupo muscular sigue disponible para acotar por zona estirada, sin filtro de énfasis. En Isométrico (`isIsometric = true`, 25 ejercicios: planchas, puentes laterales, levers, planches, handstand, flag, L-sit, V-sit, pinzas y contracciones estáticas) se muestran solo los ejercicios isométricos, con filtros de grupo muscular y equipo, sin filtro de énfasis; conservan músculos, recuperación y evolución de fuerza como la fuerza. El desplegable de **Grupo muscular** organiza los grupos en **áreas generales desplegables** (Pierna delantera, Pierna trasera, Pecho, Core, Espalda, Brazo, Hombro y Cuello) y dentro de cada una los grupos musculares concretos; al expandir un área se muestran sus grupos y al elegir uno se aplica el filtro. En Fuerza se muestran además el filtro de **énfasis en parte muscular**, usando los mismos grupos y partes que Recuperación (`muscleListSections`/`muscleSectionByMuscle`). El filtro de grupo muestra ejercicios que implican músculos de ese grupo; el de **énfasis** ofrece todas las partes de Recuperación del grupo seleccionado (o todas las partes si no hay grupo) y muestra **todos los ejercicios donde esa parte es `PRIMARY`**, no solo donde es la parte más alta de su grupo; nunca incluye ejercicios donde el músculo solo sea `SECONDARY` o `STABILIZER` salvo que no haya ningún ejercicio donde esa parte sea `PRIMARY` en el conjunto filtrado: en ese caso se muestran todos los ejercicios que la contienen como `SECONDARY` o `STABILIZER`, ordenados igual de mayor a menor estímulo y señalando el rol en cada fila (secundario/estabilizador) con un aviso específico. Los resultados se ordenan de mayor a menor estímulo absoluto de esa parte y cada fila muestra un indicador visual (porcentaje relativo al máximo del propio ejercicio, igual que en la ficha, y barra de longitud proporcional a ese porcentaje), además de un aviso de orden, para que cuanto más arriba esté un ejercicio más estímulo represente; al cambiar de tipo o grupo se limpia una selección incompatible. En la ficha de un ejercicio de fuerza los músculos se muestran como **grupos musculares desplegables** (con el grupo nombrado aunque solo se use una parte, porcentajes por parte y los textos de rol **Principal/Secundario/Estabilizador** junto a cada grupo y parte, abriendo por defecto solo el grupo dominante), sin áreas generales dentro de la ficha; las áreas generales (Pierna delantera, Pierna trasera, Pecho, Core, Espalda, Brazo, Hombro y Cuello) se usan solo para agrupar el desplegable **Grupo muscular** de la biblioteca; en un estiramiento la ficha indica que no genera estímulo ni fatiga y no muestra porcentajes musculares ni evolución de fuerza. La ficha de fuerza incluye la **evolución de fuerza del propio ejercicio** estilo Flex: selector de métrica (peso máximo, 1RM estimado, volumen y reps máximas), gráfica de líneas por sesión con puntos tocables (al tocar un punto se muestra la fecha, la métrica, la mejor serie, e1RM, volumen y número de series de esa sesión) e historial de sesiones (fecha, mejor serie y e1RM con Δ frente a la mejor marca anterior). En la hoja del detalle de un día cada sesión permite desplegar un **mapa muscular** con el estímulo total por parte (series efectivas ponderadas, escala de color y valor al tocar un músculo); el detalle del plan muestra el mismo mapa agregado de sus sesiones. El mapa muscular (Recuperación, planes y sesiones, con la misma proporción de alto y recortado a su área para no invadir cabeceras ni leyendas) admite zoom con dos dedos (1×–4×) y desplazamiento con un dedo cuando está ampliado, con límites para no salir de la vista ni dejar el cuerpo fuera de encuadre; el toque simple y doble mantiene la selección de músculo/grupo y el doble toque en un área vacía restablece el zoom y el encuadre iniciales. En el editor de sesión del plan los ejercicios son desplegables, van numerados y separados por una barra/divisor; se pueden reordenar manteniendo pulsado un ejercicio o arrastrando su asa (con desplazamiento automático cerca de los bordes e indicador de inserción) y el orden se persiste en `plan_exercises.orderIndex`; el temporizador específico y el RIR específico del ejercicio se ajustan dentro del ejercicio y en la ficha (con vuelta al predeterminado).
- **Eliminar sesión guardada**: desde la hoja del día, el icono de papelera de cada sesión pide confirmación y borra la sesión `COMPLETED` con sus series, logs, cardio ligado y PRs obtenidos en esa sesión (`workoutSessionId`), sin tocar el plan. Si la sesión venía de una ocurrencia `COMPLETED`, esta vuelve a `PLANNED`; si era una ocurrencia cíclica de hoy, se restaura el paso/fecha de la rotación para poder repetirla sin saltarse días. Las sesiones en curso se descartan desde la pantalla de entrenamiento.
- **Inicio estilo GymMane**: cabecera con fecha y racha; tarjeta de hoy con estado, resumen de ejercicios/series de la sesión, acción principal y acceso al día cuando ya está hecha; en días de descanso de un plan cíclico incluye **Saltar descanso** para avanzar al siguiente paso del ciclo; tira semanal de lunes a domingo con estado por día (hecha en verde, justificada en amarillo, injustificada en rojo, descanso, planificada, hoy con anillo) y toque para abrir la hoja del día.
- **Calendario de consistencia estilo GymMane**: navegación de mes anterior/siguiente con flechas o deslizando horizontalmente (sin pasar del mes actual), o tocando la cabecera de mes/año para abrir un selector con desplegable de año y rejilla de meses; estadísticas del mes seleccionado (sesiones con delta respecto al mes anterior, tiempo, series y volumen), cabecera de días, celdas circulares por estado con anillo de hoy y días futuros atenuados; los días futuros no abren hoja; los días con alguna sesión completada se pintan en verde, los justificados en amarillo y los injustificados en rojo, y al tocarlos se abre la hoja del día.

### 3.5 Serie eraginkorrak astean
- Ventana semanal local de lunes a domingo; se cuentan solo sesiones `COMPLETED`, series de trabajo (`isWarmup = 0`) y logs `completed = 1`; una serie `isPerSide` multiplica por 2.
- `MuscleEffectiveSetEngine` usa las mismas participaciones de `MuscleActivationEngine.parts`: las partes `PRIMARY` suman serie directa y las `SECONDARY`/`STABILIZER` serie indirecta ponderada (p. ej. 1 serie de press de banca: 1,0 serie directa repartida 0,32/0,68 entre pecho superior/inferior, 0,315 indirecta para tríceps y ~0,30 para deltoides). El panel de Progreso muestra los totales por parte y la referencia orientativa 12–20 series por grupo/semana, sin presentarla como límite rígido.

### 3.6 Área social (opcional)
- Perfil propio accesible como botón con la foto (muestra información y acciones de cuenta).
- Blog de comunidad: cada publicación admite mensaje de texto personalizado, menciones `@usuario` (resaltadas y clicables; sugerencias al escribir) y adjuntos de PR, rutina, estadísticas o foto; el compositor principal permite adjuntar PR y/o foto y publicarlos junto al mensaje. Las publicaciones y respuestas se guardan en Supabase (`posts`, `post_replies`), con respuestas anidadas similares a un grupo y borrado propio.

## 4. Recuperación muscular

### 4.1 Estímulo por serie
Para cada serie de trabajo completada:

```
estímulo_m = base * implicacion_m * rirFactor * repFactor * setFactor * sideFactor * stimulusScale_m
```

- `base = 5.0` puntos de fatiga.
- `implicacion_m`: primario = `1.0`, secundario = `0.5` (si un músculo aparece en ambos, se usa el máximo).
- `rirFactor` (RIR ausente → usar `rirObjetivo` de la serie; si también falta → `1.0`):

| RIR | Factor |
|---|---|
| 0 | 1.35 |
| 1 | 1.25 |
| 2 | 1.15 |
| 3 | 1.05 |
| 4 | 1.00 |
| ≥ 5 | 0.90 |

- `repFactor = 1.0 + clamp(reps - 8, -4, 12) * 0.015` (reps 8 → 1.0; 4 → 0.94; 20 → 1.18).
- `setFactor`: trabajo = `1.0`; calentamiento = `0.2`.
- `sideFactor`: bilateral = `1.0`; serie por lado (`isPerSide`) = `2.0` (se ejecuta en ambas extremidades).
- `stimulusScale_m` inicial = `1.0` (límites 0.6–1.5).

### 4.2 Fatiga y recuperación
- Factores de esfuerzo de la serie: `rirFactor` (RIR 0 → 1,45; 1 → 1,30; 2 → 1,18; 3 → 1,07; 4 → 1,0; ≥5 → 0,90; ausente con objetivo → usar objetivo; ambos ausentes → 1,0), `repFactor = 1 + clamp(reps − 8, −4, 16) × 0,016` y `loadEffortFactor`: penaliza cargas bajas con series cerca del fallo estimando la carga relativa con `reps + RIR` (Epley); factor máximo +16 %, nulo con RIR ≥ 2,5 o sin RIR.
- Si en los últimos 7 días hay **≥ 3 series de trabajo completadas con RIR 0**, Recuperación muestra un aviso de series al fallo y recomienda dejar 1–3 RIR o bajar volumen/intensidad; la fatiga de cada serie RIR 0 ya es más alta en el cálculo.
- **RPE/discomfort opcional**: valorado como mejora futura; de momento la señal de esfuerzo se cubre con RIR por serie y el check-in contextual de recuperación (no se añade campo/migración nueva en esta iteración).
- Fatiga acumulada con decaimiento exponencial por músculo:

```
fatiga_m(t) = Σ estímulo_i * exp(-(t - t_i) / τ_m),  τ_m = halfLifeHours_m / ln(2)
recuperación_m(t) = 100 * (1 - min(1, fatiga_m(t) / 100))
```

- Capacidad = 100 puntos; usuario sin datos = 100 %. Se redondea a entero en UI.
- **Vida media inicial por músculo** (horas, límites 24–120 al calibrar):

| Grupo | Músculos | Half-life |
|---|---|---|
| Grande | chest, upper-back, quadriceps, hamstring, gluteal, lower-back | 72 h |
| Medio | deltoids, biceps, triceps, trapezius, rhomboids, abs, obliques, serratus, forearm, rotator-cuff, hip-flexors, sartorius, tensor-fasciae-latae | 48 h |
| Pequeño | calves, gastrocnemius, soleus, tibialis, neck, levator-scapulae, adductors, gracilis, subgrupos | 36 h |

- El estado se recalcula desde `SetLog` + `RecoveryCalibration` + `ContextLog`; se puede cachear el último valor por músculo. Los ejercicios de tipo **Estiramiento** (`isStretch = true`) se excluyen de la recuperación (estimulan 0 y no generan fatiga) y de los cálculos de volumen/series efectivas; en la biblioteca se separan de Fuerza en el desplegable Tipo. Los **isométricos** (`isIsometric = true`) sí generan estímulo y fatiga como la fuerza. La cabeza (`head`), las manos (`hands`), los pies (`feet`), las rodillas (`knees`) y los tobillos (`ankles`) no tienen ejercicios propios como músculo de seguimiento y quedan excluidos de la taxonomía de recuperación, check-in y lista; `neck` (cuello) se mantiene. Las piezas `hands` y `knees` siguen dibujándose en el mapa como partes neutras en gris, sin selección ni seguimiento; `ankles` y `feet` quedan fuera del mapa y el viewBox se recorta por debajo de gemelos/tibial anterior para no ocupar espacio vacío. El mapa representa solo la capa superficial y entrenable: las unidades visibles se dibujan con sus propios trazados existentes o con cortes suaves sobre piezas ya dibujadas (como el pecho), sin inventar formas ni círculos; `gastrocnemius`/`soleus` se derivan de gemelos, `upper-chest`/`lower-chest` del pectoral mayor, `upper-abs`/`lower-abs` del recto abdominal, los deltoides, cuádriceps, bíceps (dividido longitudinalmente de arriba abajo siguiendo la inclinación del brazo), tríceps, antebrazo, isquiotibiales, glúteo mayor/medio, trapecio superior/medio/inferior, dorsal ancho, infraespinoso/redondo mayor (infraespinoso arriba y redondo mayor abajo) y erector de la columna se recortan o reutilizan de las piezas existentes, y `gracilis`, `sartorius`, `tensor-fasciae-latae`, `obliques`, `neck` y `tibialis` usan sus trazados existentes; `hip-flexors` se obtiene dividiendo la fibra superior del aductor y `serratus` recibe exclusivamente 3 costillas superiores del oblicuo (la más alta, la central y la última; la parte superior del oblicuo permanece en `obliques` junto al resto, desasignando esas 3 costillas de `obliques`), sin dibujar sus blobs superpuestos. Los músculos profundos, ocultos o estabilizadores (`pectoralis-minor`, `transverse-abdominis`, `levator-scapulae`, `rhomboid-major`, `rhomboid-minor`, `rotator-cuff`, `teres-minor`, `brachialis`, `coracobrachialis`, `gluteus-minimus`, `multifidus`, `quadratus-lumborum` y `psoas-major`) no se dibujan como piezas propias: siguen en la taxonomía, listas, ejercicios y recuperación, y su superficie se reutiliza como parte del músculo superficial padre. Cada pieza dibujada conserva su propio color/estímulo y selección. En el mapa tampoco se dibujan `head`, `hair`, `ankles` ni `feet`: el viewBox se recorta al cuerpo y termina en la pantorrilla/tibial para escalar el resto y ocupar el espacio liberado. La taxonomía activa tiene 69 músculos/unidades: además de los grupos históricos, se dividen isquiotibiales (semitendinoso, semimembranoso y bíceps femoral con cabeza larga/corta), bíceps braquial y compartimento anterior del brazo (cabeza larga/corta, braquial anterior y coracobraquial), tríceps (cabeza larga/lateral/medial), antebrazo (compartimentos anterior/posterior/lateral), glúteo (mayor/medio/menor), espalda alta (dorsal ancho, redondo mayor, redondo menor e infraespinoso), romboides (mayor/menor) y espalda baja (erector de la columna, cuadrado lumbar, multífidos y psoas mayor), y se añaden gastrocnemio y sóleo en gemelos, trapecio medio, pectoral menor, transverso del abdomen, grácil, sartorio, tensor de la fascia lata y elevador de la escápula; `MuscleActivationEngine` reparte el estímulo del músculo grueso del catálogo entre esas subpartes según el patrón del ejercicio; si un ejercicio de pecho, abdomen o cuádriceps declara una sola subparte (`upper-chest`/`lower-chest`, `upper-abs`/`lower-abs`, `central-quad`/`inner-quad`/`outer-quad`), se reparte también con el patrón de su grupo (p. ej. 72/28 en press inclinado, 38/62 en elevación de piernas, 40/25/35 en cuádriceps) para que ficha, series efectivas, volumen y recuperación no asignen todo el estímulo a una sola parte; además, `ExerciseMuscle.coefficient` gradúa la dominancia dentro de cada rol (0,70–1,00 primarios, 0,30–0,65 secundarios, 0,10–0,30 estabilizadores) para que los porcentajes relativos de la ficha no sean planos. Umbrales cualitativos: recuperación < 60 % = "fatigado"; 60–<99,5 % = "parcial" (un 90 % sigue siendo parcial, no recuperado); ≥ 99,5 % (se muestra 100 %) = "recuperado". El mapa, puntos y barras usan una escala de color continua fatigado → parcial → recuperado (`RecoveryVisuals`), con transición acelerada en la segunda mitad para que el verde pleno no aparezca antes de ~100 %.

### 4.3 Mapa dataset → músculos de MuscleMap

Se construye en el pipeline de importación (`tools/import_exercises.py`) una tabla `ExerciseMuscle`:

- **Target (primario, coef. 1.0)**, `muscle_group` (secundario, coef. 0.5) y `secondary_muscles` (estabilizador, coef. 0.25), usando este mapeo normalizado. Después `tools/muscle_roles.py` revisa los roles por patrón de movimiento y promueve a `SECONDARY` (coef. 0.5) sinergistas claros que el dataset dejaba como `STABILIZER` (p. ej., deltoides anterior y tríceps en press de banca/empujes, bíceps en tracciones, isquiotibiales en sentadillas/zancadas y cuádriceps en peso muerto). El mapeo base de claves es el de la tabla siguiente (antes de la revisión individual).
- **Revisión anatómica individual (versiones 22–25)**: los 1.654 ejercicios se revisaron en profundidad con una auditoría exhaustiva por lotes (cabezas específicas cuando procede: `upper-chest`/`lower-chest`, `front-deltoid`/`lateral-deltoid`/`rear-deltoid`, `upper-trapezius`/`lower-trapezius`, `central-quad`/`inner-quad`/`outer-quad`, etc.), prestando especial atención a ejercicios combinados/multi-acción (p. ej. `barbell front raise and pullover` incluye `front-deltoid`, `latissimus-dorsi` y `teres-major` como PRIMARY) y resolviendo las dudas anatómicas con las instrucciones del catálogo; sus asignaciones finales viven en `tools/exercise_muscle_review.json`. La revisión 22 (752 mapeos corregidos) garantiza que **cada uno de los 25 grupos y todas sus partes visibles de Recuperación tengan al menos un ejercicio con énfasis primario** (incluidos `rhomboid-major`/`rhomboid-minor`, `rotator-cuff`, `gluteus-minimus` y `neck`) y concreta cuádriceps, abdomen, pecho, deltoides y estabilizadores escapulares/articulares cuando el ejercicio lo justifica. `tools/split_exercise_muscles.py` reparte los grupos `biceps`, `triceps`, `forearm`, `hamstring`, `gluteal`, `upper-back`, `lower-back` y `rhomboids` en subpartes anatómicas (cabezas del bíceps/tríceps, compartimentos del antebrazo, cabezas de los isquios, glúteo mayor/medio/menor, dorsal ancho/redondo mayor/menor, romboides mayor/menor y erector/cuadrado lumbar/multífidos/psoas) según el patrón del ejercicio, mientras `rotator-cuff` y `teres-minor` se conservan como IDs concretos, con roles canónicos, sin límite artificial de músculos por ejercicio (los movimientos compuestos como clean and jerk pueden superar 10) y sin `feet`, `knees` ni `ankles`; `tools/apply_muscle_review.py` aplica la revisión al catálogo y `tools/import_exercises.py` / `tools/import_gymgifsdb.py` la preservan al reimportar. Cada ejercicio de fuerza tiene ≥ 1 `PRIMARY`, sin `muscleId` duplicados ni IDs fuera de la taxonomía de 69 unidades. La revisión 23 (9 lotes por zona corporal) sustituyó los coeficientes planos 1.0/0.5/0.25 por coeficientes graduados por músculo/parte y por ejercicio (múltiplos de 0,05): PRIMARY 0,70–1,00 con al menos un 1,00 por ejercicio, SECONDARY 0,30–0,65 y STABILIZER 0,10–0,30; dentro de un mismo grupo y rol las cabezas/partes tienen coeficientes distintos y no hay bloques planos por rol, de modo que la ficha muestra porcentajes relativos realistas (p. ej., cabezas del tríceps diferenciadas en lugar de todas al 100 %). El catálogo ya apunta directamente a las subpartes y el motor de activación conserva el reparto por patrón como respaldo para grupos antiguos. La revisión 24 (auditoría externa revisada y normalizada, catálogo v26) actualizó 968 ejercicios: usa de forma sistemática subpartes concretas —incluidos pecho, abdomen, cuádriceps y deltoides en lugar de sus IDs genéricos—, añade sinergistas como deltoides posterior, serrato, manguito rotador, coracobraquial y compartimentos del antebrazo según el movimiento, y mantiene las invariantes de rangos, coeficientes distintos por grupo/rol, PRIMARY 1,00 y cobertura; en los presses de banca con agarre neutro/invertido y en la sentadilla cossack se conservan pecho y aductores como primarios. La revisión 25 (versión extendida adaptada, catálogo v27) incorpora las 9 unidades nuevas del extendido —gastrocnemio, sóleo, trapecio medio, pectoral menor, transverso del abdomen, grácil, sartorio, tensor de la fascia lata y elevador de la escápula— manteniendo las equivalencias de gemelos, trapecio, pecho y abdomen en sus secciones; se promovieron a PRIMARY ejercicios representativos de las nuevas unidades sin primario (rollout abdominal, flexión escapular, aducción de cadera, elevación de piernas, abducción de cadera y encogimiento de hombros) para mantener la cobertura completa de las 69 unidades. La revisión 26 (catálogo v28) añade `hip-flexors` como sinergista (`SECONDARY` 0,45) en los 95 ejercicios de fuerza de peso muerto y sentadilla que aún no lo tenían (salvo la elevación de gemelos sentada, que no es un patrón de sentadilla) para que reciban estímulo en el mapa y la recuperación. La revisión 27 (catálogo v29) añade `tensor-fasciae-latae` como sinergista (`SECONDARY` 0,40) en sentadillas, pesos muertos, zancadas, prensas de piernas y step-ups, y (`SECONDARY` 0,55) en las rotaciones internas de cadera con banda, manteniéndolo en las abducciones directas. La revisión 28 (catálogo v30) añade `infraspinatus` como subparte de espalda alta (parte superior del antiguo redondo mayor en el mapa; la inferior queda como redondo mayor) y lo asigna como PRIMARY en las rotaciones externas de hombro. La revisión 29 (catálogo v31) lo incorpora como SECONDARY/STABILIZER en los 484 ejercicios de fuerza/cardio con dorsal, redondo mayor/menor o manguito rotador que aún no lo tenían, para que reciba estímulo real y se coloree en el mapa. La revisión 30 (catálogo v32) clasifica `one arm against wall` (`1355`) como estiramiento (`isStretch`). La revisión 31 (catálogo v35) incorpora 330 ejercicios de free-exercise-db (1.654 en total; 37 cardio, 141 estiramientos y 25 isométricos) con revisión de músculos generada con los mismos rangos, unicidad por grupo/rol, PRIMARY 1,00, sin `feet`/`knees`/`ankles` y con infraspinatus en los ejercicios de espalda alta/manguito; se descartaron los 22 ejercicios sin imágenes del origen. Revisiones adicionales (versiones 20–21): los pesos muertos y bisagras (peso muerto convencional, rumano, piernas rígidas, sumo, trap bar, landmine, buenos días, etc.) incluyen `upper-trapezius` y `lower-trapezius`; en el peso muerto clásico (`0032`) el trapecio trabaja de forma secundaria (`SECONDARY`), mientras que en el resto de variantes de bisagra se mantiene como estabilizador.

| Clave dataset | Músculo(s) MuscleMap |
|---|---|
| abs, abdominals, core | abs |
| lower abs | lower-abs |
| obliques | obliques |
| serratus anterior | serratus |
| pectorals, chest | chest |
| upper chest | upper-chest |
| biceps | biceps |
| triceps | triceps |
| forearms, grip muscles, wrist extensors, wrist flexors, wrists | forearm |
| delts, deltoids, shoulders | deltoids |
| rear deltoids | rear-deltoid |
| traps, trapezius | trapezius |
| levator scapulae | upper-trapezius |
| rhomboids | rhomboids |
| lats, latissimus dorsi, upper back, back | upper-back |
| spine, lower back | lower-back |
| rotator cuff | rotator-cuff |
| glutes, abductors | gluteal |
| hamstrings | hamstring |
| quads, quadriceps | quadriceps |
| adductors, inner thighs, groin | adductors |
| hip flexors | hip-flexors |
| calves, soleus | calves |
| shins | tibialis |
| sternocleidomastoid, neck | neck |
| ankles, ankle stabilizers | (descartado en la revisión; ya no se dibuja en el mapa y el viewBox termina en la pantorrilla) |
| feet | (descartado en la revisión; ya no se dibuja en el mapa y el viewBox termina en la pantorrilla) |
| hands | forearm (la pieza `hands` solo se dibuja, sin seguimiento) |
| cardiovascular system | (ninguno: `isCardio = true`) |

- Los 37 ejercicios con `target = cardiovascular system` se marcan `isCardio` y los 141 estiramientos `isStretch` (por nombre `stretch`/`stretching` y excepciones curadas en `tools/exercise_types.py`, sin solaparse con cardio); ninguno de los dos necesita músculo primario aunque el catálogo conserva sus músculos como metadatos. El tipo de ejercicio se deriva como `ExerciseType.STRENGTH / ISOMETRIC / CARDIO / STRETCH` (prioridad: cardio, estiramiento, isométrico, fuerza). Los estiramientos quedan excluidos de `RecoveryDao.getRecoverySetRows`, `WorkoutDao.getVolumeSetRows`, `WorkoutDao.getCompletedWorkingSetRows`, `WorkoutDao.getStrengthEvolutionRows`, los PRs y las sugerencias de Rendimiento (por lo que no producen cansancio ni estímulo); aun así se pueden registrar en una sesión sin afectar a la recuperación. Test de completitud: todo ejercicio de fuerza tiene ≥ 1 primario; todos los valores del dataset están cubiertos por la tabla.
- **Cardio** (`CardioLog`): impacto bajo configurable. Por defecto `cardioStimulus = 2.0 * intensityFactor` (LOW 0.5, MODERATE 1.0, HIGH 1.5, MAX 2.0), repartido según tipo en piernas/core (p. ej. running: quadriceps 0.35, calves 0.25, gluteal 0.20, hamstring 0.15, abs 0.05; cycling: quadriceps 0.40, gluteal 0.20, hamstring 0.15, calves 0.15, abs 0.10; natación/remo: reparto en upper-back/triceps/abs + piernas). Tabla en configuración versionada.

### 4.4 Modificadores contextuales (híbrido)

`ContextLog` diario (booleans/notas): `sleepAdequate`, `caloriesAdequate`, `extraEffort`, `stress`, `illness`, `note`.

Multiplicadores por defecto sobre la **velocidad de decaimiento** durante 24 h desde el registro (se aplican al calcular la recuperación de ese día; no cambian datos históricos):

| Contexto | Multiplicador |
|---|---|
| Falta de sueño | 0.75 |
| Falta de calorías | 0.80 |
| Otros esfuerzos físicos | 0.85 |
| Estrés | 0.85 |
| Enfermedad | 0.70 |

Si se acumulan varios, se multiplican con suelo `0.50`. El multiplicador escala la velocidad de decaimiento: `τ_efectivo = τ_m / contexto` (un valor menor ralentiza la recuperación).

### 4.5 Check-in diario y adaptación (política híbrida)

1. **Selección**: músculos con recuperación < 90 % o entrenados en las últimas 72 h, ordenados de menor a mayor recuperación, máximo 3 tarjetas por día (más opción de ver todos). Si no hay ninguno, mensaje "todo recuperado" y check-in opcional.
2. **Pregunta**: se muestra `%` predicho; usuario responde "Cuadra" o "No cuadra". Si no cuadra: dirección rápida (menos/más recuperado, ±20 por defecto), **deslizador de recuperación percibida 0–100 %** para afinar el porcentaje (en grupos, músculos y edición histórica), motivo (`SLEEP`, `CALORIES`, `OTHER_EFFORT`, `STRESS`, `ILLNESS`, `NO_REASON`) + nota opcional; se registra `DailyCheckin` (único por fecha/músculo). La interfaz avisa: «Cuadra» no modifica el algoritmo; «No cuadra» **sin motivo** lo recalibra con el porcentaje percibido; «No cuadra» **con motivo** explica la diferencia y no recalibra, solo guarda el porcentaje de ese check-in.
3. **Reglas**:
   - **Acierto (por defecto)**: el control de cada grupo/músculo aparece marcado en «Cuadra»; sin cambio de parámetros se guarda el check-in como acierto. Solo si el usuario cambia a «No cuadra» se ajusta la percepción y se piden dirección/motivo/nota.
   - **Motivo contextual (`SLEEP`, `CALORIES`, `OTHER_EFFORT`, `STRESS`, `ILLNESS`)**: se guarda `ContextLog` (compartido por día) como contexto que explica la diferencia; **no recalibra** `halfLifeHours` ni `stimulusScale` y los cálculos se mantienen igual. Solo se guarda el porcentaje percibido de ese momento en `DailyCheckin` (y queda visible en el historial). La UI lo avisa dinámicamente junto a los motivos («Con motivo: explica la diferencia; el algoritmo no cambia y solo se guarda este porcentaje») y en la cabecera («Motivo (si lo eliges, el algoritmo no cambia)»).
   - **Sin motivo (`NO_REASON`)**: es el único caso de «No cuadra» que recalibra; corrección directa acotada hacia la recuperación percibida usando el porcentaje exacto (del deslizador o ±20 por defecto según la dirección). La UI avisa «Sin motivo: el porcentaje percibido recalibra el algoritmo del músculo»:
     ```
     error = clamp((predicha - percibida) / 100, -0.5, 0.5)
     si la dirección del error invierte la del último ajuste efectivo del músculo:
         error = error * 0.5             # amortiguación 0,5: busca el punto medio
     factor = 1 + error * 0.25            # paso máximo ±12,5 %
     halfLifeHours = clamp(halfLifeHours * factor, 24, 120)
     stimulusScale = clamp(stimulusScale * (1 + error * 0.10), 0.6, 1.5)
     ```
     Se registra `CalibrationEvent(CHECKIN_NO_REASON)` con valores antes/después. Si un día el ajuste sube y al siguiente el usuario indica lo contrario, el segundo paso no deshace el primero por igual: se aplica a la mitad, tendiendo al punto medio entre ambos. El recálculo por edición/borrado reproduce la secuencia en orden con la misma amortiguación.
   - Si `|predicha - percibida| < 1` punto no se aplica ajuste directo.
4. **Historial y edición**: en Recuperación todos los grupos/músculos son desplegables (con sus subpartes dentro; en el check-in las subpartes también se despliegan de forma anidada) y el historial de check-ins es un desplegable agrupado por día (cada día se despliega con su recuento; el día más reciente se abre al mostrar el historial). Cada check-in del historial se puede **editar** (Cuadra/No cuadra, dirección, porcentaje percibido con deslizador, motivo y nota) o **eliminar** con confirmación; ambas acciones recalculan la calibración del músculo desde sus check-ins restantes (con la amortiguación de inversiones) y limpian el evento de calibración asociado.
5. **Recordatorio**: notificación local diaria a la hora configurada (por defecto 20:00), permiso `POST_NOTIFICATIONS`; si no hay permiso, banner en Inicio/Recuperación. Fase 2.

## 5. Doble progresión ajustable

### 5.1 Configuración por `PlanExercise`
- `progressionEnabled` (default true), `progressionMode` (`AUTO`/`MANUAL`), `targetRir?` (vacío = RIR específico de la ficha o predeterminado de Ajustes, 2 inicial), `weightIncrementKg?`, `restSec` (default 120).
- Rangos por `PlanSet`: `repMin`, `repMax`, `targetWeightKg?`, `targetRir?` (vacío = hereda del ejercicio, de la ficha o del RIR predeterminado), `isWarmup`.
- La progresión evalúa el rango de la **primera serie de trabajo** del ejercicio.
- Incrementos por defecto según equipo (editables): barra/barra Z/barra olímpica/trap/smith 2,5 kg; mancuerna/kettlebell 2,0 kg; cable/máquina 2,5 kg; peso corporal 0 kg (progresa a reps; lastre editable 1,25–2,5 kg); asistido: reducir asistencia en 2,5–5 kg.

### 5.2 Algoritmo
1. Tomar la última sesión **completada** con ese ejercicio.
2. Series de trabajo completadas: ignorar warmup y series no completadas/saltadas.
3. Si la sesión fue parcial (faltan series planificadas) → mantener carga y objetivo; no subir peso.
4. Si todas las series de trabajo completadas tienen `reps >= repMax`:
   - Con `RIR ≤ targetRir` (o RIR ausente → tratar como `targetRir` neutro) → **subir peso** en `weightIncrementKg` (redondeado al incremento disponible) y reiniciar objetivo a `repMin`.
   - Si `RIR < targetRir - 1` (mucho más difícil de lo esperado) → mantener carga y no forzar subida.
   - Si `RIR > targetRir + 1` (sobró mucho) → permitir subir reps +2 o mantener; sigue siendo sugerencia editable.
5. Si no todas alcanzan `repMax` → mantener carga y proponer `min(repMax, reps + 1)` para cada serie (o el mínimo común si varían).
6. Ejercicios de peso corporal: si `weightIncrementKg = 0`, no inventar kg; mantener reps hasta `repMax` y sugerir al usuario cambiar lastre/objetivo. Asistidos: si progresa, reducir asistencia.
7. Override manual por sesión/ejercicio siempre permitido; tras pausa > 14 días se sugiere mantener carga (no aumentar) hasta repetir rendimiento.

## 6. PR y calculadora de 1RM

- **Calculadora manual** en Progreso: inputs peso (kg), reps (1–1000), RIR (0–10 opcional), fórmula (`Epley` por defecto / `Brzycki`); salida 1RM estimado + aviso si reps > 12 o RIR ausente.
- **Epley ajustado**: `1RM = peso * (1 + (reps + rir) / 30)`; 1 rep → `1RM = peso`; RIR ausente → `rir = 0` (conservador, indicado en UI).
- **Brzycki** (alternativa configurable): `1RM = peso * 36 / (37 - reps)` (solo 1–12 reps).
- Solo se calcula e1RM para **1–12 reps**; fuera de rango se muestra "estimación no fiable" y no se registra PR de e1RM (sí peso máximo/reps).
- **PRs automáticos** (ignorar warmup, series no completadas, ejercicios de cardio y estiramientos):
  - `MAX_WEIGHT`: mayor `weightKg` completado (guarda reps/RIR del logro).
  - `MAX_E1RM`: mayor 1RM estimado.
  - No se crean PRs de repeticiones (`MAX_REPS` queda solo por compatibilidad de datos/backups antiguos y se ignora al listar y contar).
- Al editar/borrar una sesión se recalculan los PRs afectados; `PRRecord` conserva el logro histórico si no hay borrado.
- Peso corporal/dominadas: para volumen, PRs y niveles de fuerza se usa la carga total (peso corporal + lastre; en asistido peso corporal − asistencia).

## 7. Predicción de siguiente sesión

- Recomendación única (no mostrar otra contradictoria): carga sugerida = la de 5.2; repeticiones objetivo por serie:
  - Si toca subir peso → `repMin` (rango `repMin..repMin+1`).
  - Si no → `min(repMax, últimaReps + 1)`; rango ±1 acotado a `[repMin, repMax]`.
  - Si la recuperación del músculo primario es < 60 % → mantener repeticiones de la última sesión (no sugerir +1) y mostrar aviso; < 40 % → sugerir sesión ligera/descanso.
- **Confianza**: `ALTA` si ≥ 2 sesiones recientes completas del ejercicio con RIR en las últimas 4 semanas; `MEDIA` si 1 sesión o faltan RIR; `BAJA` si no hay historial (se usan objetivos del plan).
- El usuario puede aceptar o editar la sugerencia antes de la sesión.

## 8. Niveles de fuerza

- **Niveles**: `BEGINNER` (Principiante), `NOVICE` (Novato), `INTERMEDIATE` (Intermedio), `ADVANCED` (Avanzado), `ELITE` (Élite).
- Requiere sexo (`MALE`/`FEMALE`; `UNSPECIFIED` oculta estándares) y último registro de `BodyWeightLog`; si faltan, mostrar solo progreso personal.
- Ejercicio patrón → ratio `1RM estimado / peso corporal`. Umbrales iniciales (inicio de cada nivel superior; ratio mínimo):

| Patrón | Masculino (Novato/Intermedio/Avanzado/Élite) | Femenino (Novato/Intermedio/Avanzado/Élite) |
|---|---|---|
| Press banca | 0,75 / 1,00 / 1,50 / 2,00 | 0,40 / 0,60 / 0,90 / 1,25 |
| Sentadilla | 0,75 / 1,00 / 1,50 / 2,25 | 0,50 / 0,75 / 1,15 / 1,60 |
| Peso muerto | 1,00 / 1,25 / 1,75 / 2,50 | 0,65 / 0,90 / 1,30 / 1,75 |
| Press militar | 0,45 / 0,60 / 0,80 / 1,00 | 0,30 / 0,40 / 0,55 / 0,70 |
| Dominadas (carga total/peso corporal) | 1,00 / 1,10 / 1,25 / 1,45 | 1,00 / 1,08 / 1,20 / 1,35 |

- Mapeo inicial de ejercicios patrón (IDs dataset): `0025` bench press, `0043` full squat, `0032` deadlift, `0091` seated overhead press, `0652` pull-up; `0289` dumbbell bench press puede mapearse a bench press. Ampliable por configuración versionada.
- Fuente: umbrales orientativos inspirados en tablas públicas de estándares de fuerza por ratio corporal; se guardan con versión y aviso de que son orientativos, no consejo médico.
- Se muestra nivel por ejercicio patrón y un resumen global (p. ej. mediana de niveles disponibles).

## 9. Consistencia, rachas y logros

### 9.1 Fórmulas
- **Semanal/mensual**: periodo local (semana lunes-domingo / mes natural).
  - `planificadasTranscurridas`: ocurrencias `WORKOUT`/`CARDIO` con `plannedDate <= hoy` en el periodo, excluyendo `RESCHEDULED`.
  - `completadas`: ocurrencias `COMPLETED` en su fecha (las reprogramadas cuentan en su nueva fecha).
  - `justificadas`: `SKIPPED_JUSTIFIED` (neutrales).
  - `adherencia = completadas / (planificadasTranscurridas - justificadas)`; si denominador = 0 → "sin datos" (no 0 %).
  - `injustificadas` (incluye vencidas `SKIPPED_UNJUSTIFIED`) se muestran aparte y cuentan como no completadas.
- **Racha**: número de ocurrencias planificadas consecutivas (ignorando `REST`) completadas o justificadas, terminando en la última ocurrencia transcurrida; una injustificada/omitida la rompe. Las futuras no cuentan.
- Sin plan activo o sin ocurrencias transcurridas → sin datos.

### 9.2 Catálogo inicial de logros
Definiciones declarativas en código/assets con claves i18n (`achievement_<id>_title/desc`), icono y evento; idempotentes; no se revocan salvo reset manual.

| ID | Condición |
|---|---|
| `first_plan` | Crear/activar el primer plan |
| `first_workout` | Primera sesión completada |
| `workouts_10` / `workouts_50` / `workouts_100` | 10 / 50 / 100 sesiones completadas |
| `streak_3` / `streak_12` | Racha de 3 / 12 ocurrencias |
| `perfect_week` | Semana con ≥ 2 planificadas y adherencia 100 % |
| `consistent_month` | Mes con ≥ 4 planificadas y adherencia ≥ 80 % |
| `first_pr` | Primer PR registrado |
| `pr_10` | 10 PRs registrados |
| `volume_10t` / `volume_100t` | 10 000 / 100 000 kg de volumen total |
| `first_checkin` / `checkin_7` / `checkin_30` | 1 / 7 / 30 check-ins diarios |
| `steps_10k` | ≥ 10 000 pasos en un día |
| `steps_week_70k` | ≥ 70 000 pasos en una semana local |
| `first_cardio` | Primer `CardioLog` |
| `cardio_50km` | 50 km acumulados de cardio |

## 10. Pasos (servicio en primer plano)

- **Pasos estilo GymMane (Health Connect)**: en dispositivos con Health Connect disponible se solicita `android.permission.health.READ_STEPS` mediante `PermissionController`; al activar o volver a la app se leen los pasos diarios de los últimos 30 días con `StepsRecord.COUNT_TOTAL` agrupados por día (`aggregateGroupByPeriod`) y se guardan en `StepDay` con origen `HEALTH_CONNECT` (solo se actualizan días con datos > 0). No requiere servicio en primer plano. En dispositivos sin Health Connect se mantiene el sensor `TYPE_STEP_COUNTER` + `StepCounterService` (FGS tipo `health`) con línea base y actualización diaria (`SENSOR`).
- Detecta reinicio del dispositivo (valor del sensor < último valor o reinicio de línea base) sin perder el día iniciado.
- Usuario activa/desactiva el servicio explícitamente: se pregunta por primera vez en onboarding (se puede omitir) y el interruptor queda siempre disponible en Ajustes; Inicio solo muestra hoy/semana y objetivos (nunca se inicia sin consentimiento); permisos `ACTIVITY_RECOGNITION`, `FOREGROUND_SERVICE_HEALTH`, `POST_NOTIFICATIONS`. Si se deniega, se explica y se ofrece conteo solo con app abierta o desactivar.
- No hay `BOOT_COMPLETED`: tras reiniciar, el servicio se inicia al abrir la app si el usuario lo tenía activado (se muestra aviso).
- Sin sensor: mensaje explicativo y logros de pasos no disponibles; no bloquea nada.
- La UI muestra pasos de hoy, semana, último día y estado del servicio/última actualización.

## 11. Temporizador de descanso y sesión activa

- `WorkoutTimerService` (FGS, notificación persistente con acciones −15 s, +15 s, pausar/reanudar y finalizar): activo mientras hay sesión `IN_PROGRESS` o descanso en curso.
- Al completar una serie con descanso configurado, inicia automáticamente la cuenta atrás (se puede pausar/omitir/ajustar); al llegar a 0 suena/vibra (canal de notificación de alarma/aviso) y actualiza notificación.
- **Ajustes de entrenamiento y RIR por ejercicio**: Ajustes incluye grupo «Entrenamiento» con el RIR predeterminado (0–10, 2 inicial), aplicado a ejercicios y series sin RIR especificado en plan, sesión activa, historial, sugerencias de progresión y series sueltas. En la ficha de cada ejercicio se puede definir un RIR específico (0–10) o volver al predeterminado; se guarda en `exerciseRirOverrides` y tiene prioridad sobre el predeterminado, mientras que un RIR explícito del plan (ejercicio o serie) sigue teniendo prioridad sobre la ficha. En el editor de plan, dejar vacío el RIR mantiene la herencia.
- **Ajustes de temporizadores**: Ajustes incluye grupo «Temporizadores» con el descanso predeterminado (0–1800 s, aplicado a ejercicios nuevos), el interruptor de inicio automático al completar serie y una lista desplegable con los temporizadores específicos por ejercicio que difieren del predeterminado, con opción de ajustarlos. Si el inicio automático está desactivado, la cuenta atrás no arranca sola y puede iniciarse manualmente desde la sesión. El temporizador específico del ejercicio es una sobrescritura global por ejercicio editable al ir al ejercicio en sesión, desde la vista detalle del ejercicio y desde los ajustes del ejercicio del plan; prevalece sobre el predeterminado y se aplica a sesiones nuevas.
- Estado exacto persistido (`restStartedAt`, `restEndsAt`, `pausedAt`, `restDurationSec`) para restaurar tras muerte de proceso/rotación; el estado se recalcula por tiempo real.
- Si se deniega `POST_NOTIFICATIONS`: la sesión funciona, pero el temporizador solo avisa con la app en primer plano; aviso claro en UI.
- Guardar borrador de sesión en Room en cada cambio; al reabrir la app se restaura la sesión y el descanso.

## 12. Idioma, traducciones y búsqueda

- **Locales soportados**: `es` (por defecto/fallback), `eu`, `en`. Detección: preferencia guardada en DataStore (`system`/`es`/`eu`/`en`) > locale del sistema (si es `eu`, `en` o `es`) > `es`.
- **Cambio en app**: `AppCompatDelegate.setApplicationLocales` (backport per-app locales) + recrear actividad/Compose.
- **Texto de UI**: recursos Android `values/` (español por defecto), `values-eu/` (euskera) y `values-en/` (inglés); preferencia `AppLanguage` (sistema/es/eu/en), `locales_config.xml` con los tres idiomas y fechas/números con el locale activo.
- **Catálogo**: nombres, etiquetas de taxonomía y pasos en `ExerciseTranslation` (`es`/`eu`/`en`) con el original inglés como referencia; el catálogo empaquetado omite el campo `instructions` duplicado y lo deriva de `steps` (el runtime mantiene el campo como respaldo si faltasen pasos); pipeline garantiza los 1.654 ejercicios en los tres idiomas.
- **Fallback runtime**: locale actual → `es` → original inglés (solo si faltara una traducción).
- **Búsqueda**: normaliza minúsculas y diacríticos (`Normalizer.NFD`, eliminar marcas) sobre nombre traducido + original + etiquetas; filtros por grupo muscular/equipo/categoría; 1654 elementos permiten consulta SQL ligera (no se requiere FTS).

## 13. Export/import y datos de usuario

- **Export** (Fase 5, implementado): archivo JSON con `schemaVersion` (1), `app` (`PumpGrid`), `exportedAt`, `appVersion`, `settings` (tema, idioma, sonido/vibración, notificaciones, metas de pasos, ciclo, onboarding...) y `tables` con las 23 tablas de usuario en orden seguro de claves foráneas (perfil, peso corporal, planes, ocurrencias, sesiones, series, cardio, calibraciones/eventos, check-ins/contexto, PRs, pasos, logros). No exporta catálogo base, tokens ni `supabaseUserId` (se guarda como `null`).
- **Import** (`DataBackupManager`): valida JSON, versión, tablas/columnas y referencias a ejercicios del catálogo; muestra resumen y pide confirmación. `REPLACE` borra las tablas de usuario y restaura todo en una transacción atómica; `MERGE` inserta/actualiza por ID sin borrar el resto. Un error no deja cambios a medias ni sobrescribe sin confirmación. Los ajustes se aplican tras confirmar la transacción y se refresca la invalidación de Room.
- **Backup del sistema**: desactivar copia automática de datos sensibles/tokens en `backup_rules.xml`/`data_extraction_rules.xml` (decisión de privacidad); el usuario puede exportar manualmente.
