#!/usr/bin/env python3
"""Aplica la revisión curada de músculos (o refine_roles como respaldo) y sube catalogVersion.

Útil cuando no se quiere reimportar todo el dataset (evita copiar/convertir
medios). Si un ejercicio está en `tools/exercise_muscle_review.json`, se aplica
esa revisión anatómica y no se pisa con las heurísticas.
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from muscle_roles import refine_roles  # noqa: E402
from muscle_review import load_review, reviewed_muscles  # noqa: E402
from exercise_types import is_isometric_exercise, is_stretch_exercise  # noqa: E402


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--catalog",
        type=Path,
        default=Path("app/src/main/assets/catalog/catalog.json"),
    )
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    review = load_review()
    exercises = catalog.get("exercises", [])
    changed_exercises = 0
    role_changes = 0
    for item in exercises:
        item.setdefault(
            "isStretch",
            is_stretch_exercise(str(item.get("nameOriginal", "")), str(item.get("id", ""))),
        )
        item.setdefault(
            "isIsometric",
            not item["isStretch"]
            and is_isometric_exercise(str(item.get("nameOriginal", "")), str(item.get("id", ""))),
        )
        old = item.get("muscles", [])
        new = reviewed_muscles(
            review, str(item.get("id")), is_cardio=bool(item.get("isCardio"))
        )
        if new is None:
            new = refine_roles(item.get("nameOriginal", ""), old)
        if new != old:
            old_roles = {m["muscleId"]: m["role"] for m in old}
            new_roles = {m["muscleId"]: m["role"] for m in new}
            role_changes += sum(
                1 for muscle_id, role in new_roles.items()
                if old_roles.get(muscle_id) != role
            )
            changed_exercises += 1
            item["muscles"] = new

    if changed_exercises:
        catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1

    print(
        f"Ejercicios con cambios: {changed_exercises}; "
        f"roles cambiados: {role_changes}; "
        f"catalogVersion -> {catalog.get('catalogVersion')}"
    )
    if not args.dry_run and changed_exercises:
        args.catalog.write_text(
            json.dumps(catalog, ensure_ascii=False, separators=(",", ":")),
            encoding="utf-8",
        )
    return 0


if __name__ == "__main__":
    sys.exit(main())
