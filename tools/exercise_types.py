"""Clasificación de tipos de ejercicio del catálogo (fuerza, cardio y estiramiento)."""
from __future__ import annotations

import re

STRETCH_NAME_PATTERN = re.compile(r"\bstretch(?:es|ing)?\b", re.IGNORECASE)

# Ejercicios de estiramiento cuyo nombre original no contiene la palabra "stretch".
STRETCH_EXTRA_IDS = {"0016", "1355", "1494", "2203", "2209"}
STRETCH_EXTRA_NAMES = {
    "assisted prone hamstring",
    "butterfly yoga pose",
    "one arm against wall",
    "roller seated shoulder flexor depresor retractor",
    "roller seated single leg shoulder flexor depresor retractor",
}


def is_stretch_exercise(name_original: str, exercise_id: str | None = None) -> bool:
    """Devuelve True para estiramientos (por nombre o por excepciones curadas)."""
    name = (name_original or "").strip().lower()
    if STRETCH_NAME_PATTERN.search(name):
        return True
    if exercise_id is not None and str(exercise_id) in STRETCH_EXTRA_IDS:
        return True
    return name in STRETCH_EXTRA_NAMES
