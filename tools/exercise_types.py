"""Clasificación de tipos de ejercicio del catálogo (fuerza, isométrico, cardio y estiramiento)."""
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


# Ejercicios isométricos (contracción estática, sin rango de movimiento):
# planchas, puentes laterales, levers, planches, cargas estáticas y pinzas.
# Se excluyen los paseos/carretillas cargadas (farmers walk, yoke, rickshaw, Conan's wheel),
# que son desplazamientos, y los estiramientos (tienen su propio tipo).
ISOMETRIC_IDS = {
    "0020", "0500", "0705", "0854", "1297", "2135",
    "3296", "3297", "3298", "3299", "3300", "3301", "3302", "3303",
    "3419", "3420", "3544", "3665",
    "5271", "5280", "5328", "5329", "5406", "5407", "5418",
}
ISOMETRIC_NAMES = {
    "balance board",
    "isometric wipers",
    "side bridge v. 2",
    "weighted standing hand squeeze",
    "isometric chest squeeze",
    "weighted front plank",
    "front lever",
    "back lever",
    "straddle planche",
    "full planche",
    "lean planche",
    "frog planche",
    "handstand",
    "flag",
    "l-sit on floor",
    "v-sit on floor",
    "bodyweight incline side plank",
    "power point plank",
    "crucifix",
    "downward facing balance",
    "isometric neck exercise - front and back",
    "isometric neck exercise - sides",
    "plank",
    "plate pinch",
    "prone manual hamstring",
}


def is_isometric_exercise(name_original: str, exercise_id: str | None = None) -> bool:
    """Devuelve True para ejercicios isométricos (por ID o por nombre curado)."""
    if exercise_id is not None and str(exercise_id) in ISOMETRIC_IDS:
        return True
    return (name_original or "").strip().lower() in ISOMETRIC_NAMES
