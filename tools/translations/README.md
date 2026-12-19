# Traducciones del catálogo

Archivos esperados por `tools/import_exercises.py` y `tools/review_exercise_names.py`:

- `exercise_names_es.json`: mapa `{ "<id ejercicio>": "<nombre en español revisado>" }`.
- `exercise_names_eu.json`: mapa `{ "<id ejercicio>": "<nombre en euskera>" }`.
- `exercise_names_en.json`: mapa `{ "<id ejercicio>": "<nombre en inglés>" }`.
- `exercise_instructions_eu.json`: mapa `{ "<id ejercicio>": { "instructions": "...", "steps": ["...", "..."], "source": "..." } }`.
- `exercise_instructions_en.json`: mapa con las instrucciones y pasos en inglés (`1.324` entradas; `DATASET` salvo la entrada completada asistidamente `0609`).
- `taxonomy_es.json`, `taxonomy_eu.json`, `taxonomy_en.json`: etiquetas de categorías y equipamiento en los tres idiomas.
- `exercise_names_es_base.json`: instantánea normalizada de los nombres españoles de ExerciseGymGifsDB usada como base de la revisión.

Los archivos de traducción conservan `instructions` y `steps`; al generar `catalog.json` solo se persisten `steps` (el texto `instructions` es su concatenación con espacios y se reconstruye en runtime cuando hace falta). Las instrucciones en español se toman directamente de `data/exercises.json` (`instructions.es` / `instruction_steps.es`).
Las instrucciones en inglés parten del dataset/archivo `exercise_instructions_en.json`; si falta una entrada en español, euskera o inglés, el pipeline genera fallback al nombre/texto original o español; el runtime también aplica `idioma actual -> es -> original`.

## Estado actual

- `exercise_names_es.json`: 1.324 nombres revisados manualmente/asistidamente. Se aplican overrides curados (`tools/exercise_name_overrides_es.py`) y una naturalización de las listas del dataset que conserva paréntesis, variantes `(v. 2)`/`(v. 3)` y números.
- `exercise_names_eu.json`: 1.324 nombres en euskera generados desde los nombres españoles revisados con un léxico protegido de términos de gimnasio; paréntesis y variantes se conservan.
- `exercise_names_en.json`: 1.324 nombres en inglés; la entrada `0609` se completó como `London Bridge`.
- `exercise_instructions_eu.json`: 1.324 instrucciones generadas con traducción asistida (pasos derivados por frases).
- `exercise_instructions_en.json`: 1.324 instrucciones y pasos en inglés; todas proceden del dataset (`DATASET`) salvo la entrada `0609` (`london bridge`), completada con traducción asistida (`MACHINE_ASSISTED`) al no traer instrucciones el dataset.

Para regenerar los nombres revisados en el catálogo:

```bash
python3 tools/review_exercise_names.py
```

El script solo incrementa `catalogVersion` cuando cambia algún nombre. Si se reimportan GIFs con `tools/import_gymgifsdb.py`, este conserva los nombres españoles revisados.

Las instrucciones en euskera y la entrada inglesa `0609` marcadas como `MACHINE_ASSISTED` pueden regenerarse/actualizarse con:

```bash
python3 tools/translate_catalog.py --metadata-json /tmp/opencode/exercises.json --translations-dir tools/translations
```
