# PumpGrid

PumpGrid — aplicación Android de entrenamiento (fuerza y cardio) con planificación, recuperación muscular y progreso. Kotlin + Jetpack Compose + Material 3; funciona offline salvo el área social opcional con Supabase.

## Documentación

- [docs/PLAN.md](docs/PLAN.md): producto, requisitos, arquitectura, diseño visual, fases y estado.
- [docs/DOMAIN_SPEC.md](docs/DOMAIN_SPEC.md): reglas de dominio, fórmulas y parámetros.
- [docs/TECH_SPEC.md](docs/TECH_SPEC.md): especificación técnica, esquema de datos, servicios, UI y testing.
- [docs/SUPABASE_SETUP.md](docs/SUPABASE_SETUP.md): configuración del área social y Edge Function de borrado de cuenta.
- [docs/PRIVACY.md](docs/PRIVACY.md): política de privacidad.
- [docs/RELEASE.md](docs/RELEASE.md): compilación, firma y checklist de release.
- [docs/RESEARCH_NOTES.md](docs/RESEARCH_NOTES.md): notas de evidencia científica (RIR, proximidad al fallo, volumen, recuperación y fatiga).
- [NOTICE.md](NOTICE.md): atribuciones de terceros.

## Estado

- Fases 0–4 implementadas: fundaciones, núcleo offline (planes, sesiones, series, cardio, biblioteca), recuperación/mapa muscular/check-in, progreso (doble progresión, PR, predicción, niveles, consistencia, pasos, logros) y área social opcional con Supabase.
- Interfaz y catálogo de ejercicios (nombres, etiquetas e instrucciones) en español, euskera e inglés (selector en Ajustes).
- Biblioteca con búsqueda sin tildes en español/euskera/inglés, tarjetas con nombre traducido y original como subtítulo, y detalle con pasos de instrucciones en los tres idiomas.
- Área social opcional con inicio de sesión por email y contraseña: blog con texto libre, adjuntos de PR y foto, menciones `@usuario` y respuestas. Importación local de planes, sesiones, PRs, peso y pasos desde backups/CSV de GymMane.
- Pasos diarios con Health Connect (`READ_STEPS`, últimos 30 días agrupados por día) y sensor en primer plano como alternativa si Health Connect no está disponible en el dispositivo.
- Catálogo de 1.654 ejercicios: los 1.324 originales de exercises-dataset más 330 añadidos desde free-exercise-db (80 estiramientos y 8 de cardio nuevos, todos con animación y miniatura), con **25 isométricos** en su propio tipo (`Isométrico` / `Isometrikoa` / `Isometric`). Músculos primarios, secundarios y estabilizadores revisados individualmente para los 1.654 ejercicios (`tools/exercise_muscle_review.json`). Nombres de ejercicios es/eu de los 1.324 originales revisados (`ASSISTED_REVIEWED`); los 330 nuevos y las instrucciones en euskera generados de forma asistida (`MACHINE_ASSISTED`), pendientes de revisión editorial. Licencia de free-exercise-db (Unlicense — https://unlicense.org/) y avisos en [NOTICE.md](NOTICE.md).

## Compilación rápida

```bash
cp local.properties.example local.properties   # añade sdk.dir y, opcionalmente, Supabase
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Para firmar y publicar en GitHub Releases/F-Droid consulta [docs/RELEASE.md](docs/RELEASE.md).

## Licencia

Código licenciado bajo GNU General Public License v3.0. Consulta [LICENSE](LICENSE). Los recursos de terceros mantienen sus propias licencias y atribuciones (ver [NOTICE.md](NOTICE.md)).
