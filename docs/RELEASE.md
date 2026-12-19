# Guía de compilación y release

## Requisitos

- JDK 25 (el proyecto usa el toolchain de Gradle 9.6 / AGP 9.5 / Kotlin 2.2.10) y Android SDK con API 37.
- Define `sdk.dir` en `local.properties`.
- Copia `local.properties.example` a `local.properties` y añade, si quieres probar el área social, `SUPABASE_URL` y `SUPABASE_PUBLISHABLE_KEY`. Nunca subas `local.properties` ni claves `service_role`.

## Compilar

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew assembleRelease
```

- APK debug: `app/build/outputs/apk/debug/app-debug.apk`.
- APK release sin firmar: `app/build/outputs/apk/release/app-release-unsigned.apk`.

## Firma para GitHub Releases / F-Droid

1. Genera un keystore propio (no lo subas al repositorio):

```bash
keytool -genkeypair -v -keystore release.keystore -alias app -keyalg RSA -keysize 4096 -validity 10000
```

2. Configura la firma en `app/build.gradle.kts` leyendo las credenciales de variables de entorno o de `local.properties` (nunca en el código).
3. Etiqueta la versión (`vX.Y.Z`), sube el APK firmado a GitHub Releases con notas de cambios. Para F-Droid el proyecto se compila desde fuentes con `LICENSE` GPL-3.0 y los assets incluidos.

## Checklist de release

- `./gradlew testDebugUnitTest lintDebug assembleRelease` sin errores.
- `versionCode` incrementado y `versionName` actualizado.
- `LICENSE`, `NOTICE.md`, `docs/PRIVACY.md`, `docs/SUPABASE_SETUP.md` y créditos actualizados.
- Si cambia Supabase: migraciones SQL y Edge Function desplegadas y probadas.
- Probar en dispositivo: modo claro/oscuro/AMOLED, es/eu/en, sesión completa, recuperación/check-in, pasos (Health Connect y sensor), social opcional (adjuntos de PR/foto y respuestas) y borrado de cuenta.
- Limpiar datos de prueba antes de publicar.
