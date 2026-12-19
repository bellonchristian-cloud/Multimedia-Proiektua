# Configuración de Supabase (área social opcional)

Proyecto actual: **West EU (Ireland)**, ref `fzmxtjygbemjetqgbayx`.

> La app funciona completamente sin Supabase. Solo la pantalla **Ajustes → Cuenta social** usa red.

## 1. Credenciales en la app (ya configuradas en local)

En `local.properties` (ignorado por Git):

```properties
SUPABASE_URL=https://<project-ref>.supabase.co
SUPABASE_PUBLISHABLE_KEY=<publishable-key>
```

- La **publishable key** es pública y se inyecta en `BuildConfig`.
- **Nunca** incluir la `service_role` key ni la contraseña de Postgres en la app ni en Git.
- Si falta alguna variable, la pantalla social se muestra como “no configurada” y el resto de la app sigue igual.

## 2. Aplicar el esquema SQL

1. Abre el proyecto en el panel de Supabase → **SQL Editor**.
2. Copia y ejecuta el contenido de [`supabase/migrations/20261219000000_social.sql`](../supabase/migrations/20261219000000_social.sql).

El script crea:

- Tabla `public.profiles` (`id`, `username` único sin distinguir mayúsculas, `display_name`, `bio`, `avatar_path`, fechas) con **RLS**: lectura para usuarios autenticados y escritura solo del propio perfil.
- Trigger `handle_new_user` que crea el perfil al registrarse con los metadatos `username` y `display_name`.
- Bucket `avatars` público en lectura, límite 2 MB y tipos JPEG/PNG/WebP; escritura/borrado solo dentro de la carpeta `{auth.uid()}/`.

### Feed/blog social (segunda migración)

Ejecuta también [`supabase/migrations/20261219010000_feed.sql`](../supabase/migrations/20261219010000_feed.sql):

- Añade `stats jsonb` a `profiles` (estadísticas públicas: entrenos, PRs, volumen total/mensual, racha). La app las actualiza automáticamente tras entrenar si hay sesión iniciada e internet y el usuario no lo ha desactivado; **no** generan publicaciones en el feed.
- Crea `public.posts` (tipos `STATUS`, `PR`, `ROUTINE`, `PHOTO`, `STATS`, `payload jsonb`, `image_path`, fechas) con RLS: lectura autenticada y escritura/borrado solo del autor.
- Crea el bucket `post_images` (lectura pública, 1 MB máximo, solo `image/webp`) con escritura/borrado restringidos a `{auth.uid()}/`.
- Las fotos de publicaciones se comprimen en el dispositivo a **máximo 720p (1280×720 o 720×1280) en WebP calidad 75** antes de subirse; los avatares a 256 px WebP.

### Respuestas del blog (tercera migración)

Ejecuta también [`supabase/migrations/20261219020000_blog_replies.sql`](../supabase/migrations/20261219020000_blog_replies.sql):

- Crea `public.post_replies` (`id`, `post_id`, `author_id`, `parent_reply_id`, `body`, `created_at`) con borrado en cascada al eliminar el post, el autor o la respuesta padre.
- RLS: lectura para usuarios autenticados y alta/borrado solo del autor de cada respuesta.
- Las menciones `@usuario` se resuelven en la app contra los perfiles cargados; no requieren tabla adicional.

Sin estas migraciones, el registro crea el usuario en Auth pero fallará la carga de perfil y el feed (las respuestas se degradan a lista vacía si falta la tercera migración).

## 3. Autenticación

En **Authentication → Providers → Email**:

- Debe estar habilitado Email.
- En desarrollo puedes desactivar **Confirm email** para probar el registro al instante; si está activo, el usuario confirma mediante el enlace del correo.
- La recuperación de contraseña envía el correo por defecto de Supabase (`resetPasswordForEmail`).

### URL Configuration (obligatorio para confirmar el correo en la app)

En **Authentication → URL Configuration**:

- **Site URL**: `eus.christian.myapplication://auth-callback`
- **Redirect URLs**: añade `eus.christian.myapplication://auth-callback` (puedes añadir también `eus.christian.myapplication://**`).

La app pasa `redirectTo = eus.christian.myapplication://auth-callback` en el registro y en la recuperación, y `MainActivity` tiene un `intent-filter` para ese esquema que llama a `handleDeeplinks` de Supabase-kt. Si la Site URL sigue en `http://localhost:3000`, el enlace del correo redirige ahí y falla con `otp_expired`/`access_denied`.

Los enlaces OTP son de un solo uso y caducan: si abres o reenvías un enlace antiguo, o un antivirus lo visita antes, verás `otp_expired`. Genera un correo nuevo después de configurar las URLs y ábrelo una sola vez en el dispositivo.

## 4. Desplegar la Edge Function de borrado de cuenta

La eliminación de cuenta usa la `service_role` únicamente en el servidor:

```bash
supabase login
supabase link --project-ref fzmxtjygbemjetqgbayx
supabase functions deploy delete-account
```

El código está en [`supabase/functions/delete-account/index.ts`](../supabase/functions/delete-account/index.ts): valida el JWT del usuario, borra `avatars/{uid}/avatar.webp` (y `avatar.jpg` heredado), borra las fotos de `post_images/{uid}/` y elimina el usuario con `auth.admin.deleteUser`. La función obtiene `SUPABASE_SERVICE_ROLE_KEY` del entorno de Supabase; no se guarda en el repositorio.

## 5. Prueba manual

1. Instalar la app y abrir **Ajustes → Cuenta social**.
2. Crear cuenta con email, contraseña (≥ 8), usuario (3–24 letras/números/_) y nombre visible.
3. Confirmar el correo si está activada la confirmación y abrir el enlace en el dispositivo.
4. Iniciar sesión, editar perfil, cambiar foto (selector del sistema; se comprime a 256 px WebP < 2 MB) y cerrar sesión.
5. Probar “¿Olvidaste tu contraseña?”.
6. Eliminar cuenta: debe desaparecer el perfil, el avatar y el usuario de Auth.

## 6. Seguridad

- La app solo guarda la sesión que gestiona `supabase-kt` en almacenamiento privado de la app; `signOut` la limpia.
- La clave pública no da acceso de escritura sin JWT válido; todas las tablas y Storage tienen RLS.
- No se envían datos de entrenamiento a Supabase; solo email (Auth), perfil y avatar.
