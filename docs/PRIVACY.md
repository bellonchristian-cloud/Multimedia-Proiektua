# Política de privacidad

Última actualización: 2026-12-19.

## Resumen

La aplicación funciona **offline por defecto**. Tus datos de entrenamiento (perfil local, planes, sesiones, series, cardio, recuperación, PRs, pasos y logros) se guardan únicamente en tu dispositivo. No usamos analíticas, publicidad ni rastreadores.

## Datos guardados en el dispositivo

- Perfil local (nombre, sexo, peso, altura, unidades).
- Planes, sesiones, series, cardio y peso corporal.
- Calibraciones de recuperación, check-ins y contexto declarado (sueño, calorías, esfuerzo, estrés, enfermedad).
- PRs, consistencia, pasos diarios (`TYPE_STEP_COUNTER`) y logros.
- Ajustes de la app (tema, idioma, sonido, vibración, notificaciones).

Esta información no sale del dispositivo salvo que exportes una copia manualmente.

## Área social opcional (Supabase)

Solo si decides crear una cuenta en **Ajustes → Cuenta social** se envían a Supabase (proyecto en la UE, región West EU — Ireland):

- Email y contraseña (gestionados por Supabase Auth; la contraseña no se guarda en la app).
- Nombre de usuario, nombre visible, biografía opcional, foto de perfil y un resumen de estadísticas públicas (entrenamientos, PRs, volumen total y del mes, racha). Estas estadísticas se actualizan automáticamente tras una sesión cuando hay internet y tienes sesión iniciada (puedes desactivarlo en la pantalla social); **no crean publicaciones** en el feed.
- Publicaciones que crees **manualmente** (estados, PRs, rutinas, estadísticas) y fotos de publicaciones. Las fotos se comprimen en el dispositivo a máximo 720p en WebP calidad 75 antes de subirlas a un bucket de lectura pública en Supabase Storage; los avatares a 256 px WebP.
- Puedes eliminar tus propias publicaciones desde la app (se borran de la base de datos y su foto); las políticas RLS impiden borrar publicaciones de otros.
- Las publicaciones y estadísticas públicas son visibles para otros usuarios autenticados del área social, y las fotos son accesibles mediante URL pública.

No se envían automáticamente datos de entrenamiento, recuperación, pasos ni check-ins a Supabase: solo se publica lo que tú elijas compartir. Puedes cerrar sesión o eliminar tu cuenta y tus datos sociales desde la propia app; la eliminación borra el perfil, el avatar, las fotos de publicaciones, las publicaciones (en cascada) y el usuario de Auth.

## Permisos

- **Actividad física (`ACTIVITY_RECOGNITION`)**: contar pasos con el sensor del dispositivo (opcional).
- **Notificaciones (`POST_NOTIFICATIONS`)**: recordatorios de check-in, temporizador de descanso y avisos.
- **Servicio en primer plano (`FOREGROUND_SERVICE`, `HEALTH`, `SPECIAL_USE`)**: mantener el conteo de pasos y el temporizador de sesión/descanso con una notificación visible; puedes detenerlos desde la app.
- **Internet (`INTERNET`)**: solo para el área social opcional (Supabase).
- **Vibración/WAKE_LOCK**: avisos hápticos y temporizador de descanso.

No solicitamos ubicación, cámara, contactos ni acceso a archivos: la foto se elige con el selector del sistema.

## Conservación y control

- Los datos locales permanecen en tu dispositivo hasta que borres los datos de la app o la desinstales.
- Los datos sociales se conservan mientras tengas cuenta y se eliminan al borrarla.
- El backup automático de Android está configurado para excluir los datos sensibles de la app.

## Contacto

Para dudas sobre privacidad, abre un issue en el repositorio del proyecto en GitHub.


## Salud femenina y Health Connect (opcional)
- Si eres mujer puedes activar de forma opcional el seguimiento del ciclo menstrual o embarazo con datos introducidos manualmente en la app.
- También puedes conectar voluntariamente **Health Connect** para que PumpGrid lea únicamente los registros de menstruación que autorices (permiso `READ_MENSTRUATION`) y pueda estimar la última regla y la duración media del ciclo.
- Los datos del ciclo se guardan solo en tu dispositivo, no se envían a Supabase ni a terceros, y puedes desactivarlos en cualquier momento desde Ajustes.
- Los ajustes de recuperación, descanso y predicciones son orientativos y no sustituyen el consejo de un profesional sanitario.
