"""Normaliza los roles musculares del catálogo.

El dataset original (ExerciseGymGifsDB) trae un único `muscle_group` como
secundario y todos los `secondary_muscles` como estabilizadores. Eso hace que
sinergistas claros queden etiquetados solo como estabilizadores (por ejemplo,
el deltoides anterior y el tríceps en un press de banca, o el deltoides
anterior en una flexión). Estas reglas promueven esos sinergistas a SECONDARY
sin tocar el músculo primario (`target`).

Uso desde los scripts de importación y de migración del catálogo:
    from muscle_roles import refine_roles
    muscles = refine_roles(original_name, muscles)

Las reglas son heurísticas por patrón de movimiento; no sustituyen una
revisión anatómica individual de cada ejercicio.
"""
from __future__ import annotations

import re

ROLE_RANK = {"PRIMARY": 0, "SECONDARY": 1, "STABILIZER": 2}
ROLE_COEFF = {"PRIMARY": 1.0, "SECONDARY": 0.5, "STABILIZER": 0.25}

_PRESS_EXCLUDES = (
    "leg press",
    "calf press",
    "pallof",
    "svend",
    "sit-up",
    "sit up",
    "pullover",
    "french press",
    "tate press",
    "elbow press",
    "triceps press",
    "skull",
    "scapula",
    "scapular",
)

_OVERHEAD_PRESS_HINTS = (
    "shoulder press",
    "overhead press",
    "military press",
    "push press",
    "arnold press",
    "behind head",
    "behind neck",
    "bradford",
    "handstand push-up",
    "handstand push up",
    "pike push-up",
    "pike push up",
)

_HORIZONTAL_PRESS_HINTS = (
    "bench press",
    "chest press",
    "floor press",
    "hammer press",
    "lying",
    "incline",
    "decline",
    "reverse-grip press",
    "reverse grip press",
    "wide-grip press",
    "wide grip press",
)

_PULL_PATTERN = re.compile(r"\b(rows?|pulldowns?|pull-downs?|pull[- ]?ups?|chin[- ]?ups?)\b")
_PRESS_WORD = re.compile(r"\bpress(es)?\b")
_PUSHUP_WORD = re.compile(r"\bpush[- ]?ups?\b")
_DIP_WORD = re.compile(r"\bdips?\b")
_SQUAT_LUNGE_PATTERN = re.compile(
    r"\b(squats?|lunges?|split squat|step[- ]?ups?|pistol squat|hack squat|sissy squat)\b"
)
_LEG_PRESS_PATTERN = re.compile(r"\bleg press\b")
_DEADLIFT_PATTERN = re.compile(r"\bdeadlifts?\b")
_DEADLIFT_STIFF_HINTS = ("stiff leg", "straight leg", "romanian", "single leg", "rdl")


def _normalize_name(name: str) -> str:
    return re.sub(r"\s+", " ", (name or "").lower()).strip()


def _is_pull(name: str) -> bool:
    # "chest dip (on dip-pull-up cage)" es un fondo de pecho, no una dominada.
    cleaned = name.replace("dip-pull-up", "dip").replace("dip pull up", "dip")
    return bool(_PULL_PATTERN.search(cleaned))


def _press_kind(name: str) -> str | None:
    """Devuelve 'horizontal', 'overhead' o None si no es un press/push-up/dip."""
    if any(token in name for token in _PRESS_EXCLUDES):
        return None
    is_pushup = bool(_PUSHUP_WORD.search(name))
    is_dip = bool(_DIP_WORD.search(name)) and not _is_pull(name)
    has_press = bool(_PRESS_WORD.search(name))
    if not (has_press or is_pushup or is_dip):
        return None
    if any(token in name for token in _OVERHEAD_PRESS_HINTS):
        return "overhead"
    if any(token in name for token in _HORIZONTAL_PRESS_HINTS):
        return "horizontal"
    if is_pushup or is_dip:
        return "horizontal"
    # Press genérico (p. ej. "barbell clean and press" o
    # "dumbbell standing alternate hammer curl and press"): sin indicios
    # horizontales se trata como press por encima de la cabeza.
    return "overhead"


def _promote(muscle: dict, role: str = "SECONDARY") -> None:
    if ROLE_RANK.get(muscle.get("role"), 99) > ROLE_RANK[role]:
        muscle["role"] = role
        muscle["coefficient"] = ROLE_COEFF[role]


def refine_roles(name_original: str, muscles: list[dict]) -> list[dict]:
    """Aplica las reglas sobre una lista de mappings {muscleId, role, coefficient}.

    Devuelve una lista nueva ordenada por rol y `muscleId`; no modifica la
    entrada original.
    """
    name = _normalize_name(name_original)
    result = [dict(muscle) for muscle in muscles]
    by_id = {muscle["muscleId"]: muscle for muscle in result}

    press_kind = _press_kind(name)
    if press_kind == "horizontal":
        for muscle_id in ("chest", "deltoids", "triceps"):
            if muscle_id in by_id:
                _promote(by_id[muscle_id])
    elif press_kind == "overhead":
        for muscle_id in ("deltoids", "triceps"):
            if muscle_id in by_id:
                _promote(by_id[muscle_id])

    if _is_pull(name) and "biceps" in by_id:
        _promote(by_id["biceps"])

    is_lower_compound = not any(token in name for token in ("calf", "calves", "stretch"))
    if is_lower_compound and (_SQUAT_LUNGE_PATTERN.search(name) or _LEG_PRESS_PATTERN.search(name)):
        lower = ["quadriceps", "gluteal"]
        if not _LEG_PRESS_PATTERN.search(name):
            lower.append("hamstring")
        for muscle_id in lower:
            if muscle_id in by_id:
                _promote(by_id[muscle_id])

    if is_lower_compound and _DEADLIFT_PATTERN.search(name):
        for muscle_id in ("quadriceps", "gluteal", "hamstring"):
            if muscle_id in by_id:
                _promote(by_id[muscle_id])

    def ensure(muscle_id: str, role: str) -> None:
        existing = by_id.get(muscle_id)
        if existing is None:
            entry = {
                "muscleId": muscle_id,
                "role": role,
                "coefficient": ROLE_COEFF[role],
            }
            result.append(entry)
            by_id[muscle_id] = entry
        elif role == "SECONDARY":
            _promote(existing)

    if is_lower_compound and _SQUAT_LUNGE_PATTERN.search(name):
        # Combinaciones (curl + lunge, squat + row, etc.) a veces omiten algún
        # motor principal de la pierna; añadirlo evita que el detalle diga que
        # solo trabajan brazos o espalda.
        ensure("quadriceps", "SECONDARY")
        ensure("gluteal", "SECONDARY")
        hamstring_role = (
            "STABILIZER" if any(token in name for token in ("sissy", "potty")) else "SECONDARY"
        )
        ensure("hamstring", hamstring_role)

    if is_lower_compound and _DEADLIFT_PATTERN.search(name):
        # El peso muerto convencional implica cuádriceps como sinergista; en
        # variantes de pierna rígida/rumano el cuádriceps queda estabilizador.
        # Core, espalda baja y antebrazo (agarre) acompañan como estabilizadores.
        is_stiff = any(token in name for token in _DEADLIFT_STIFF_HINTS)
        ensure("quadriceps", "STABILIZER" if is_stiff else "SECONDARY")
        ensure("lower-back", "STABILIZER")
        ensure("abs", "STABILIZER")
        ensure("forearm", "STABILIZER")

    # Asegurar coeficientes canónicos si el rol cambió o venía de un import
    # con valores no estándar.
    for muscle in result:
        role = muscle.get("role", "STABILIZER")
        if role in ROLE_COEFF:
            muscle["coefficient"] = ROLE_COEFF[role]

    return sorted(result, key=lambda m: (ROLE_RANK.get(m["role"], 99), m["muscleId"]))
