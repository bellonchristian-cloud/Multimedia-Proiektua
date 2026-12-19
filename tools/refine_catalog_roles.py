#!/usr/bin/env python3
"""Aplica `muscle_roles.refine_roles` al catálogo ya generado y sube catalogVersion.

Útil cuando no se quiere reimportar todo el dataset (evita copiar/converir
medios) pero se han corregido roles como deltoides/tríceps en presses.
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from muscle_roles import refine_roles  # noqa: E402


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
    exercises = catalog.get("exercises", [])
    changed_exercises = 0
    role_changes = 0
    for item in exercises:
        old = item.get("muscles", [])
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
