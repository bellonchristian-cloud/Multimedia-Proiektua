# Traducciones del catálogo

Archivos esperados por `tools/import_exercises.py` y `tools/review_exercise_names.py`:

- `exercise_names_es.json`: mapa `{ "<id ejercicio>": "<nombre en español revisado>" }`.
- `exercise_names_eu.json`: mapa `{ "<id ejercicio>": "<nombre en euskera>" }`.
- `exercise_instructions_eu.json`: mapa `{ "<id ejercicio>": { "instructions": "...", "steps": ["...", "..."] } }`.
- `exercise_names_es_base.json`: instantánea normalizada de los nombres españoles de ExerciseGymGifsDB usada como base de la revisión.

Las instrucciones en español se toman directamente de `data/exercises.json` (`instructions.es` / `instruction_steps.es`).
Si falta una entrada en español o euskera, el pipeline genera fallback al nombre original o al texto español; el runtime también aplica `idioma actual -> es -> original`.

## Estado actual

- `exercise_names_es.json`: 1.324 nombres revisados manualmente/asistidamente. Se aplican overrides curados (`tools/exercise_name_overrides_es.py`) y una naturalización de las listas del dataset que conserva paréntesis, variantes `(v. 2)`/`(v. 3)` y números.
- `exercise_names_eu.json`: 1.324 nombres en euskera generados desde los nombres españoles revisados con un léxico protegido de términos de gimnasio; paréntesis y variantes se conservan.
- `exercise_instructions_eu.json`: 1.324 instrucciones generadas con traducción asistida (pasos derivados por frases).

Para regenerar los nombres revisados en el catálogo:

```bash
python3 tools/review_exercise_names.py
```

El script solo incrementa `catalogVersion` cuando cambia algún nombre. Si se reimportan GIFs con `tools/import_gymgifsdb.py`, este conserva los nombres españoles revisados.

Las instrucciones en euskera siguen marcadas como `MACHINE_ASSISTED` y pueden regenerarse con:

```bash
python3 tools/translate_catalog.py --metadata-json /tmp/opencode/exercises.json --translations-dir tools/translations
```
