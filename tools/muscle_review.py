"""Carga, valida y aplica la revisión anatómica curada de músculos del catálogo.

`tools/exercise_muscle_review.json` contiene la revisión individual de los
1.324 ejercicios (primarios, sinergistas y estabilizadores) con coeficientes
graduados por músculo/parte dentro de rangos por rol (múltiplos de 0,05):
PRIMARY 0,70–1,00 (al menos uno a 1,00 si hay primarios), SECONDARY 0,30–0,65
y STABILIZER 0,10–0,30. Los importadores y `tools/apply_muscle_review.py` la
aplican para que una reimportación del dataset no pierda la revisión.
"""
from __future__ import annotations

import json
from pathlib import Path
from typing import Any

ROLE_COEFF = {"PRIMARY": 1.0, "SECONDARY": 0.5, "STABILIZER": 0.25}
ROLE_COEFF_RANGES = {
    "PRIMARY": (0.70, 1.00),
    "SECONDARY": (0.30, 0.65),
    "STABILIZER": (0.10, 0.30),
}
COEFF_STEP = 0.05
ROLE_RANK = {"PRIMARY": 0, "SECONDARY": 1, "STABILIZER": 2}
DEFAULT_REVIEW_PATH = Path(__file__).resolve().with_name("exercise_muscle_review.json")

# Taxonomía de 69 músculos/unidades de MuscleMap (assets/muscles/muscles.json).
# `feet`, `knees` y `ankles` quedan fuera del seguimiento; las guías `biceps`,
# `triceps`… solo se usan como respaldo de importación, ya que la revisión ya
# apunta a sus subpartes.
ALLOWED_MUSCLE_IDS = {
    "abs", "biceps", "calves", "chest", "deltoids", "forearm", "gluteal", "hamstring",
    "lower-back", "obliques", "quadriceps", "tibialis", "trapezius", "triceps", "upper-back",
    "rotator-cuff", "serratus", "rhomboids", "adductors", "neck", "hip-flexors",
    "upper-chest", "lower-chest", "inner-quad", "outer-quad", "upper-abs", "lower-abs",
    "front-deltoid", "rear-deltoid", "upper-trapezius", "middle-trapezius", "lower-trapezius",
    "central-quad", "lateral-deltoid", "semitendinosus", "semimembranosus",
    "biceps-femoris-long-head", "biceps-femoris-short-head", "biceps-long-head",
    "biceps-short-head", "brachialis", "coracobrachialis", "triceps-long-head",
    "triceps-lateral-head", "triceps-medial-head", "forearm-anterior", "forearm-posterior",
    "forearm-lateral", "gluteus-maximus", "gluteus-medius", "gluteus-minimus",
    "latissimus-dorsi", "teres-major", "teres-minor", "infraspinatus", "rhomboid-major", "rhomboid-minor",
    "erector-spinae", "quadratus-lumborum", "multifidus", "psoas-major",
    "gastrocnemius", "soleus", "pectoralis-minor", "transverse-abdominis", "gracilis",
    "sartorius", "tensor-fasciae-latae", "levator-scapulae",
}


class MuscleReviewError(ValueError):
    pass


def canonicalize_muscles(muscles: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """Devuelve una copia ordenada por rol y muscleId, conservando el coeficiente gradual."""
    result = []
    for muscle in muscles:
        role = muscle["role"]
        coefficient = float(muscle.get("coefficient", ROLE_COEFF[role]))
        result.append({
            "muscleId": muscle["muscleId"],
            "role": role,
            "coefficient": round(coefficient, 2),
        })
    return sorted(result, key=lambda m: (ROLE_RANK[m["role"]], m["muscleId"]))


def validate_muscles(
    muscles: list[dict[str, Any]],
    exercise_id: str,
    *,
    is_cardio: bool | None = None,
    allowed_muscle_ids: set[str] | None = None,
) -> list[str]:
    """Valida una lista de músculos; devuelve los errores encontrados."""
    allowed = allowed_muscle_ids or ALLOWED_MUSCLE_IDS
    errors: list[str] = []
    if not isinstance(muscles, list) or not muscles:
        return [f"{exercise_id}: lista de músculos vacía o inválida"]
    seen: set[str] = set()
    has_primary = False
    for muscle in muscles:
        if not isinstance(muscle, dict):
            errors.append(f"{exercise_id}: músculo no es objeto")
            continue
        if set(muscle) != {"muscleId", "role", "coefficient"}:
            errors.append(f"{exercise_id}: claves inesperadas {sorted(muscle)}")
            continue
        muscle_id = muscle["muscleId"]
        role = muscle["role"]
        coefficient = muscle["coefficient"]
        if muscle_id not in allowed:
            errors.append(f"{exercise_id}: muscleId no permitido {muscle_id!r}")
        if muscle_id in seen:
            errors.append(f"{exercise_id}: muscleId duplicado {muscle_id!r}")
        seen.add(muscle_id)
        if role not in ROLE_COEFF:
            errors.append(f"{exercise_id}: rol inválido {role!r}")
            continue
        if role == "PRIMARY":
            has_primary = True
        try:
            numeric = float(coefficient)
        except (TypeError, ValueError):
            errors.append(f"{exercise_id}: coeficiente no numérico {coefficient!r}")
            continue
        low, high = ROLE_COEFF_RANGES[role]
        if numeric < low - 1e-9 or numeric > high + 1e-9:
            errors.append(
                f"{exercise_id}: coeficiente {coefficient} fuera de rango "
                f"[{low:.2f}, {high:.2f}] para {role}"
            )
        steps = numeric / COEFF_STEP
        if abs(steps - round(steps)) > 1e-6:
            errors.append(
                f"{exercise_id}: coeficiente {coefficient} no es múltiplo de {COEFF_STEP}"
            )
    if has_primary and not any(
        isinstance(muscle, dict)
        and muscle.get("role") == "PRIMARY"
        and isinstance(muscle.get("coefficient"), (int, float))
        and abs(float(muscle["coefficient"]) - 1.0) < 1e-9
        for muscle in muscles
    ):
        errors.append(f"{exercise_id}: sin PRIMARY con coeficiente 1.00")
    if is_cardio is False and not has_primary:
        errors.append(f"{exercise_id}: ejercicio de fuerza sin músculo PRIMARY")
    return errors


def load_review(path: Path = DEFAULT_REVIEW_PATH) -> dict[str, list[dict[str, Any]]]:
    data = json.loads(path.read_text(encoding="utf-8"))
    if data.get("reviewVersion") != 1:
        raise MuscleReviewError(f"reviewVersion no soportada en {path}")
    raw = data.get("exercises")
    if not isinstance(raw, dict) or not raw:
        raise MuscleReviewError(f"Revisión sin ejercicios en {path}")
    review: dict[str, list[dict[str, Any]]] = {}
    errors: list[str] = []
    for exercise_id, muscles in raw.items():
        errors.extend(validate_muscles(muscles, str(exercise_id)))
        if not errors:
            review[str(exercise_id)] = canonicalize_muscles(muscles)
    if errors:
        raise MuscleReviewError("Revisión inválida:\n" + "\n".join(errors[:20]))
    return review


def reviewed_muscles(
    review: dict[str, list[dict[str, Any]]],
    exercise_id: str,
    *,
    is_cardio: bool | None = None,
) -> list[dict[str, Any]] | None:
    muscles = review.get(exercise_id)
    if muscles is None:
        return None
    errors = validate_muscles(muscles, exercise_id, is_cardio=is_cardio)
    if errors:
        raise MuscleReviewError("\n".join(errors))
    return canonicalize_muscles(muscles)


def apply_review_to_catalog(
    catalog: dict[str, Any],
    review: dict[str, list[dict[str, Any]]],
    *,
    bump_version: bool = True,
) -> tuple[int, int]:
    """Aplica la revisión al catálogo; devuelve (ejercicios cambiados, versión)."""
    exercises = catalog.get("exercises", [])
    catalog_ids = [str(item["id"]) for item in exercises]
    if len(catalog_ids) != len(set(catalog_ids)):
        raise MuscleReviewError("El catálogo tiene IDs de ejercicio duplicados")
    review_ids = set(review)
    missing = sorted(review_ids - set(catalog_ids))
    unreviewed = sorted(set(catalog_ids) - review_ids)
    if missing or unreviewed:
        raise MuscleReviewError(
            f"Revisión y catálogo no coinciden: faltan en catálogo {missing[:10]}, "
            f"sin revisar {unreviewed[:10]}"
        )
    errors: list[str] = []
    changed = 0
    for item in exercises:
        exercise_id = str(item["id"])
        muscles = review[exercise_id]
        errors.extend(
            validate_muscles(muscles, exercise_id, is_cardio=bool(item.get("isCardio")))
        )
        if item.get("muscles") != muscles:
            item["muscles"] = [dict(m) for m in muscles]
            changed += 1
    if errors:
        raise MuscleReviewError(
            "Revisión incompatible con el catálogo:\n" + "\n".join(errors[:20])
        )
    version = int(catalog.get("catalogVersion", 1))
    if changed and bump_version:
        version += 1
        catalog["catalogVersion"] = version
    return changed, version
