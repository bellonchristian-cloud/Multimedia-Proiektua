# Avisos de terceros y atribuciones

El código de esta aplicación se distribuye bajo **GNU GPL v3.0** (ver `LICENSE`).
Los siguientes recursos incluidos en la app mantienen sus propias licencias y atribuciones; los textos completos están en `app/src/main/assets/licenses/` y se muestran en la pantalla **Ajustes → Licencias y créditos**.

## Exercises Dataset

- Repositorio: https://github.com/hasaneyldrm/exercises-dataset
- Datos, estructura e instrucciones: licencia **MIT**.
- **Media (imágenes y GIFs 360×360): ExerciseGymGifsDB (https://github.com/JahelCuadrado/ExerciseGymGifsDB) y © Gym visual — https://gymvisual.com/ cuando corresponda**.
  Los GIFs se importan del repositorio ExerciseGymGifsDB (que incluye su propio descargo de responsabilidad; los derechos pertenecen a sus autores originales), se empaquetan localmente y se muestran en la pantalla de licencias/créditos.

## free-exercise-db

- Repositorio: https://github.com/yuhonas/free-exercise-db
- Datos, instrucciones y metadatos: **Unlicense** (dominio público); el proyecto indica que proceden de una adaptación de `wrkout/exercises.json`.
- Aporta **330 ejercicios nuevos** (catálogo total: **1.654**; 141 estiramientos y 37 de cardio), todos con animación y miniatura. Sus imágenes (dos JPG por ejercicio, convertidas a WebP animado con la proporción original y hasta 360 px de lado mayor y miniaturas de hasta 180 px; se descartaron los 22 ejercicios sin imágenes del origen) provienen de un proyecto upstream y **el propio repositorio advierte de que su titularidad no debe darse por pública**; se incluyen con atribución a `free-exercise-db (yuhonas)` y deben revisarse antes de distribuir la app públicamente. Texto de licencia y aviso en `app/src/main/assets/licenses/FreeExerciseDB-LICENSE.txt` y `FreeExerciseDB-NOTICE.md`.

## Mapa muscular

- **MuscleMapJS** de Abdofallah: licencia **MIT** — https://github.com/abdofallah/MuscleMapJS
- Derivado de **MuscleMap SwiftUI SDK** de Melih Çolpan: licencia **MIT** — https://github.com/melihcolpan/MuscleMap
- Los datos de trazados y la taxonomía de 36 músculos se han portado y empaquetado localmente en la app.

## Tipografía

- **Nunito**, Nunito Project Authors: **SIL Open Font License 1.1** (texto en `app/src/main/assets/licenses/Nunito-OFL.txt`).

## Inspiración visual e interoperabilidad con GymMane

- **GymMane** de InlitX (código GPL-3.0; arte CC BY-SA 4.0): https://github.com/InlitX/GymMane
- Se usa como inspiración visual/UX, sin copiar código ni arte de ese proyecto.
- Para permitir la importación de backups `.zip`/`gymmane.json` y CSV se incluye `app/src/main/assets/import/gymmane_exercises.json`, un mapa de identificadores y nombres de ejercicios de referencia derivado del catálogo de GymMane, usado únicamente para emparejar sus ejercicios con el catálogo local.

## Librerías

Jetpack Compose, Material 3, Room, Hilt/Dagger, Navigation Compose, DataStore, WorkManager, Coil, Kotlinx Serialization/Coroutines, Supabase-kt, Ktor y AppCompat mantienen sus licencias respectivas (Apache-2.0/MIT); sus avisos pueden consultarse en sus repositorios.
