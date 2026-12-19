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
- Biblioteca con búsqueda sin tildes en español/euskera e inglés, tarjetas con nombre traducido y original como subtítulo, y detalle con pasos de instrucciones.
- Área social con inicio de sesión por email o Google (OAuth por deep link) e importación local de planes, sesiones, PRs, peso y pasos desde backups/CSV de GymMane.
- Nombres de ejercicios es/eu revisados (`ASSISTED_REVIEWED`); instrucciones en euskera generadas de forma asistida (`MACHINE_ASSISTED`), pendientes de revisión editorial.

## Compilación rápida

```bash
cp local.properties.example local.properties   # añade sdk.dir y, opcionalmente, Supabase
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Para firmar y publicar en GitHub Releases/F-Droid consulta [docs/RELEASE.md](docs/RELEASE.md).

## Licencia

Código licenciado bajo GNU General Public License v3.0. Consulta [LICENSE](LICENSE). Los recursos de terceros mantienen sus propias licencias y atribuciones (ver [NOTICE.md](NOTICE.md)).
