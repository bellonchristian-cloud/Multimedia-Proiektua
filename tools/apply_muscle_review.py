#!/usr/bin/env python3
"""Aplica la revisión anatómica de músculos al catálogo y sube catalogVersion.

Uso:
    python3 tools/apply_muscle_review.py
    python3 tools/apply_muscle_review.py --dry-run

Fuente: tools/exercise_muscle_review.json (1.654 ejercicios revisados).
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from muscle_review import (  # noqa: E402
    DEFAULT_REVIEW_PATH,
    apply_review_to_catalog,
    load_review,
)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--catalog",
        type=Path,
        default=Path("app/src/main/assets/catalog/catalog.json"),
    )
    parser.add_argument("--review", type=Path, default=DEFAULT_REVIEW_PATH)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    review = load_review(args.review)
    changed, version = apply_review_to_catalog(
        catalog, review, bump_version=not args.dry_run
    )
    print(
        f"Ejercicios revisados: {len(review)}; "
        f"mapeos cambiados: {changed}; "
        f"catalogVersion -> {version}"
    )
    if not args.dry_run and changed:
        args.catalog.write_text(
            json.dumps(catalog, ensure_ascii=False, separators=(",", ":")),
            encoding="utf-8",
        )
    return 0


if __name__ == "__main__":
    sys.exit(main())
