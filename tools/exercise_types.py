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
# free-exercise-db kategoriako stretching ariketak, izenean "stretch" ez badute.
STRETCH_EXTRA_NAMES.update({
    "90/90 hamstring",
    "adductor",
    "adductor/groin",
    "ankle on the knee",
    "anterior tibialis-smr",
    "arm circles",
    "brachialis-smr",
    "calves-smr",
    "child's pose",
    "elbow circles",
    "elbows back",
    "foot-smr",
    "front leg raises",
    "groiners",
    "hamstring-smr",
    "hip circles (prone)",
    "iliotibial tract-smr",
    "knee across the body",
    "kneeling hip flexor",
    "latissimus dorsi-smr",
    "looking at ceiling",
    "lower back-smr",
    "lying bent leg groin",
    "lying crossover",
    "lying hamstring",
    "neck-smr",
    "one half locust",
    "one handed hang",
    "one knee to chest",
    "overhead lat",
    "peroneals-smr",
    "piriformis-smr",
    "quadriceps-smr",
    "rear leg raises",
    "reverse lunge with torso rotation",
    "rhomboids-smr",
    "scissor kick",
    "seated biceps",
    "seated front deltoid",
    "seated hamstring",
    "seated spinal twist",
    "shoulder circles",
    "shoulder raise",
    "side leg raises",
    "sit squats",
    "standing hip circles",
    "standing hip flexors",
    "standing toe touches",
    "stomach vacuum",
    "superman",
    "the straddle",
    "toe touchers",
    "torso rotation",
    "upper back-leg grab",
    "windmills",
})


def is_stretch_exercise(name_original: str, exercise_id: str | None = None) -> bool:
    """Devuelve True para estiramientos (por nombre o por excepciones curadas)."""
    name = (name_original or "").strip().lower()
    if STRETCH_NAME_PATTERN.search(name):
        return True
    if exercise_id is not None and str(exercise_id) in STRETCH_EXTRA_IDS:
        return True
    return name in STRETCH_EXTRA_NAMES
