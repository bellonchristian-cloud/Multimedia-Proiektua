#!/usr/bin/env python3
"""Reparte los grupos musculares del catálogo en sus subpartes anatómicas.

Convierte las referencias de `biceps`, `triceps`, `forearm`, `hamstring`,
`gluteal`, `upper-back`, `lower-back`, `rhomboids` y `rotator-cuff` de
`tools/exercise_muscle_review.json` en las subpartes concretas definidas en
`app/src/main/assets/muscles/muscles.json`:

- Bíceps braquial: cabeza larga/corta, braquial anterior y coracobraquial.
- Tríceps: cabeza larga/lateral/medial.
- Antebrazo: compartimentos anterior/posterior/lateral.
- Isquiotibiales: semitendinoso, semimembranoso y bíceps femoral largo/corto.
- Glúteo: mayor, medio y menor.
- Espalda alta: dorsal ancho y redondo mayor; redondo menor en manguito rotador.
- Romboides: mayor y menor.
- Espalda baja: erector de la columna, cuadrado lumbar, multífidos y psoas mayor.

El reparto usa patrones del nombre del ejercicio (bisagra vs. curl, extensión
sobre la cabeza vs. pushdown, flexo/extensión de muñeca, abducción, etc.),
asigna roles canónicos PRIMARY/SECONDARY/STABILIZER y conserva como máximo
`MAX_MUSCLES` entradas por ejercicio para no saturar la ficha.

Uso:
    python3 tools/split_exercise_muscles.py
    python3 tools/split_exercise_muscles.py --dry-run
    python3 tools/apply_muscle_review.py
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import unicodedata
from pathlib import Path

ROLE_RANK = {"PRIMARY": 0, "SECONDARY": 1, "STABILIZER": 2}
ROLE_COEF = {"PRIMARY": 1.0, "SECONDARY": 0.5, "STABILIZER": 0.25}
MAX_MUSCLES = 10

COARSE_GROUPS = {
    "biceps", "triceps", "forearm", "hamstring", "gluteal",
    "upper-back", "lower-back", "rhomboids", "rotator-cuff",
}
REMOVED_MUSCLES = {"feet"}


def normalize(name: str) -> str:
    text = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode().lower()
    return re.sub(r"\s+", " ", re.sub(r"[^a-z0-9]+", " ", text)).strip()


def has(name: str, *tokens: str) -> bool:
    return any(token in name for token in tokens)


def biceps_distribution(name: str) -> dict[str, float]:
    if has(name, "overhead", "behind head", "incline", "stretch"):
        long_head, coraco, brachialis = 0.42, 0.20, 0.15
    elif has(
        name, "front raise", "shoulder", "press", "pull up", "pull-up", "pullup",
        "chin up", "chin-up", "chinup", "pulldown", "lat ", "row", "front lever",
    ):
        long_head, coraco, brachialis = 0.34, 0.24, 0.12
    elif has(name, "hammer", "neutral", "reverse", "pronat", "rope"):
        long_head, coraco, brachialis = 0.35, 0.07, 0.26
    elif has(name, "concentration", "preacher", "drag", "spider"):
        long_head, coraco, brachialis = 0.28, 0.07, 0.22
    else:
        long_head, coraco, brachialis = 0.35, 0.07, 0.18
    short_head = max(1.0 - long_head - coraco - brachialis, 0.15)
    total = long_head + short_head + brachialis + coraco
    return {
        "biceps-long-head": long_head / total,
        "biceps-short-head": short_head / total,
        "brachialis": brachialis / total,
        "coracobrachialis": coraco / total,
    }


def triceps_distribution(name: str) -> dict[str, float]:
    if has(name, "overhead", "behind head", "incline", "lying", "skull", "kickback"):
        weights = (0.50, 0.27, 0.23)
    elif has(name, "dip", "bench press", "chest press", "push up", "pushup", "close grip"):
        weights = (0.26, 0.29, 0.45)
    elif has(name, "pushdown", "extension", "tricep"):
        weights = (0.23, 0.42, 0.35)
    else:
        weights = (0.35, 0.36, 0.29)
    return dict(zip(
        ("triceps-long-head", "triceps-lateral-head", "triceps-medial-head"),
        weights,
    ))


def forearm_distribution(name: str) -> dict[str, float]:
    if has(
        name, "reverse wrist", "wrist extension", "palms down", "palm down",
        "extensor", "finger extension",
    ):
        weights = (0.20, 0.60, 0.20)
    elif has(
        name, "wrist curl", "palms up", "palm up", "wrist flexion", "pronation",
        "pronat", "finger roll", "plate pinch", "gripper", "farmer", "farmers",
        "dead hang", "hang", "carry",
    ):
        weights = (0.55, 0.25, 0.20)
    elif has(
        name, "hammer", "neutral grip", "reverse curl", "reverse grip curl",
        "supination", "supinat", "radial", "brachioradialis",
    ):
        weights = (0.22, 0.20, 0.58)
    elif has(name, "curl", "chin", "pull", "row", "grip"):
        weights = (0.40, 0.25, 0.35)
    else:
        weights = (0.42, 0.33, 0.25)
    return dict(zip(
        ("forearm-anterior", "forearm-posterior", "forearm-lateral"),
        weights,
    ))


def hamstring_distribution(name: str) -> dict[str, float]:
    if has(
        name, "leg curl", "hamstring curl", "knee curl", "ball curl", "inverse curl",
        "knee flexion", "leg flexion",
    ):
        weights = (0.28, 0.27, 0.21, 0.24)
    elif has(
        name, "deadlift", "romanian", "rdl", "stiff", "good morning", "hip hinge",
        "hip extension",
    ):
        weights = (0.27, 0.29, 0.36, 0.08)
    elif has(
        name, "squat", "lunge", "leg press", "step up", "hip thrust", "glute bridge",
        "bridge", "split squat", "pistol",
    ):
        weights = (0.30, 0.30, 0.28, 0.12)
    else:
        weights = (0.28, 0.28, 0.28, 0.16)
    return dict(zip(
        (
            "semitendinosus", "semimembranosus",
            "biceps-femoris-long-head", "biceps-femoris-short-head",
        ),
        weights,
    ))


def gluteal_distribution(name: str) -> dict[str, float]:
    if has(
        name, "hip abduction", "abduction", "clamshell", "fire hydrant", "monster walk",
        "lateral band", "side step", "side lying hip", "lateral lunge", "side lunge",
        "curtsy", "hip circle",
    ):
        weights = (0.24, 0.53, 0.23)
    elif has(
        name, "hip thrust", "glute bridge", "bridge", "kickback", "hip extension",
        "pull through", "deadlift", "romanian", "rdl", "stiff leg", "good morning",
        "squat", "lunge", "step up", "leg press",
    ):
        weights = (0.66, 0.23, 0.11)
    elif has(name, "single leg", "one leg", "one-legged", "walk", "run", "sprint", "balance"):
        weights = (0.45, 0.37, 0.18)
    else:
        weights = (0.55, 0.30, 0.15)
    return dict(zip(("gluteus-maximus", "gluteus-medius", "gluteus-minimus"), weights))


def upper_back_distribution(name: str) -> dict[str, float]:
    if has(name, "pullover", "pull over"):
        teres_major = 0.45
    elif has(
        name, "close grip", "close-grip", "neutral", "parallel grip", "twin handle",
        "high row", "rear delt row", "rear deltoid row", "face pull",
    ):
        teres_major = 0.42
    elif has(name, "lat stretch", "stretch"):
        teres_major = 0.20
    else:
        teres_major = 0.30
    teres_major = min(max(teres_major, 0.15), 0.50)
    return {
        "latissimus-dorsi": 1.0 - teres_major,
        "teres-major": teres_major,
    }


def rhomboid_distribution(name: str) -> dict[str, float]:
    return {"rhomboid-major": 0.65, "rhomboid-minor": 0.35}


def rotator_cuff_distribution(name: str) -> dict[str, float]:
    return {"teres-minor": 1.0}


def lower_back_distribution(name: str) -> dict[str, float]:
    if has(
        name, "leg raise", "knee raise", "hip raise", "sit up", "sit-up", "crunch", "v up",
        "v-up", "flutter", "scissor", "mountain climber", "hanging", "pike", "sprint",
        "run", "walk", "kick", "lunge",
    ):
        weights = (0.18, 0.12, 0.20, 0.50)
    elif has(
        name, "side bend", "lateral", "side plank", "suitcase", "carry", "wood chop", "twist",
    ):
        weights = (0.25, 0.48, 0.15, 0.12)
    elif has(
        name, "plank", "bridge", "stability", "balance", "stretch", "roll", "dead bug",
        "bird dog",
    ):
        weights = (0.28, 0.18, 0.38, 0.16)
    elif has(
        name, "back extension", "hyperextension", "superman", "good morning", "deadlift",
        "romanian", "rdl", "stiff", "squat", "swing", "clean", "snatch", "row",
        "bent over", "pull",
    ):
        weights = (0.48, 0.13, 0.27, 0.12)
    else:
        weights = (0.44, 0.16, 0.26, 0.14)
    return dict(zip(
        ("erector-spinae", "quadratus-lumborum", "multifidus", "psoas-major"),
        weights,
    ))


DISTRIBUTIONS = {
    "biceps": biceps_distribution,
    "triceps": triceps_distribution,
    "forearm": forearm_distribution,
    "hamstring": hamstring_distribution,
    "gluteal": gluteal_distribution,
    "upper-back": upper_back_distribution,
    "rhomboids": rhomboid_distribution,
    "rotator-cuff": rotator_cuff_distribution,
    "lower-back": lower_back_distribution,
}


def split_muscles(muscles: list[dict], name: str, max_muscles: int = MAX_MUSCLES) -> list[dict]:
    items: list[dict] = []
    groups: dict[str, list[dict]] = {}
    normalized = normalize(name)
    for muscle in muscles:
        muscle_id = muscle["muscleId"]
        role = muscle["role"]
        if muscle_id in REMOVED_MUSCLES:
            continue
        if muscle_id not in DISTRIBUTIONS:
            items.append({
                "muscleId": muscle_id,
                "role": role,
                "coefficient": ROLE_COEF[role],
                "fixed": True,
            })
            continue
        parts = DISTRIBUTIONS[muscle_id](normalized)
        order = list(parts)
        ordered = sorted(parts.items(), key=lambda pair: (-pair[1], order.index(pair[0])))
        if role == "PRIMARY":
            selected = [pair for pair in ordered if pair[1] >= 0.12][:4]
        elif role == "SECONDARY":
            selected = [pair for pair in ordered if pair[1] >= 0.15][:3] or ordered[:1]
        else:
            selected = ordered[:1]
        max_weight = selected[0][1]
        group_items: list[dict] = []
        for part_id, weight in selected:
            if role == "PRIMARY":
                new_role = (
                    "PRIMARY" if weight >= 0.70 * max_weight
                    else "SECONDARY" if weight >= 0.35 * max_weight
                    else "STABILIZER"
                )
            elif role == "SECONDARY":
                new_role = "SECONDARY" if weight >= 0.50 * max_weight else "STABILIZER"
            else:
                new_role = "STABILIZER"
            entry = {
                "muscleId": part_id,
                "role": new_role,
                "coefficient": ROLE_COEF[new_role],
                "fixed": False,
                "group": muscle_id,
                "weight": weight,
                "ratio": weight / max_weight,
            }
            items.append(entry)
            group_items.append(entry)
        groups[muscle_id] = group_items

    while len(items) > max_muscles:
        removable = [
            item for item in items
            if not item["fixed"] and len(groups[item["group"]]) > 1
        ]
        if not removable:
            break
        victim = max(
            removable,
            key=lambda item: (ROLE_RANK[item["role"]], -item["ratio"], item["muscleId"]),
        )
        items.remove(victim)
        groups[victim["group"]].remove(victim)

    result = [
        {
            "muscleId": item["muscleId"],
            "role": item["role"],
            "coefficient": ROLE_COEF[item["role"]],
        }
        for item in items
    ]
    result.sort(key=lambda item: (ROLE_RANK[item["role"]], item["muscleId"]))
    return result


def write_review(path: Path, review: dict[str, list[dict]]) -> None:
    lines = [
        "{",
        '  "reviewVersion": 1,',
        '  "exercises": {',
    ]
    ids = list(review)
    for index, exercise_id in enumerate(ids):
        payload = json.dumps(review[exercise_id], ensure_ascii=False, separators=(",", ": "))
        comma = "," if index < len(ids) - 1 else ""
        lines.append(f'    "{exercise_id}": {payload}{comma}')
    lines.extend(["  }", "}"])
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--catalog",
        type=Path,
        default=Path("app/src/main/assets/catalog/catalog.json"),
    )
    parser.add_argument("--review", type=Path, default=Path("tools/exercise_muscle_review.json"))
    parser.add_argument("--max-muscles", type=int, default=MAX_MUSCLES)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    names = {str(item["id"]): item.get("nameOriginal", "") for item in catalog.get("exercises", [])}
    review_payload = json.loads(args.review.read_text(encoding="utf-8"))
    raw_review: dict[str, list[dict]] = review_payload["exercises"]

    updated: dict[str, list[dict]] = {}
    changed = 0
    max_seen = 0
    group_counts: dict[str, int] = {}
    for exercise_id, muscles in raw_review.items():
        name = names.get(str(exercise_id))
        if name is None:
            print(f"Ejercicio sin nombre en catálogo: {exercise_id}", file=sys.stderr)
            return 1
        new_muscles = split_muscles(muscles, name, args.max_muscles)
        if new_muscles != muscles:
            changed += 1
        updated[exercise_id] = new_muscles
        max_seen = max(max_seen, len(new_muscles))
        for muscle in new_muscles:
            group_counts[muscle["muscleId"]] = group_counts.get(muscle["muscleId"], 0) + 1

    print(
        f"Ejercicios revisados: {len(updated)}; cambiados: {changed}; "
        f"máximo músculos/ejercicio: {max_seen}"
    )
    if args.dry_run:
        return 0
    write_review(args.review, updated)
    return 0


if __name__ == "__main__":
    sys.exit(main())
