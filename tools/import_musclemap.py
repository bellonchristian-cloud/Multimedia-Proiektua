#!/usr/bin/env python3
"""Porta los datos de trazados y taxonomía de MuscleMapJS a assets JSON para Compose Canvas.

Uso:
    python3 tools/import_musclemap.py --repo /tmp/opencode/MuscleMapJS

Salida:
    app/src/main/assets/muscles/{male_front,male_back,female_front,female_back}.json
    app/src/main/assets/muscles/muscles.json
    app/src/main/assets/licenses/MuscleMapJS-LICENSE.txt
    app/src/main/assets/licenses/MuscleMapJS-LICENSES.md
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
import sys
from pathlib import Path

BASE_MUSCLES = [
    "abs", "biceps", "calves", "chest", "deltoids", "feet", "forearm",
    "gluteal", "hamstring", "hands", "knees", "lower-back",
    "obliques", "quadriceps", "tibialis", "trapezius", "triceps",
    "upper-back", "rotator-cuff", "serratus", "rhomboids",
]
SUB_GROUP_MUSCLES = [
    "ankles", "adductors", "neck", "hip-flexors", "upper-chest",
    "lower-chest", "inner-quad", "outer-quad", "upper-abs", "lower-abs",
    "front-deltoid", "rear-deltoid", "upper-trapezius", "lower-trapezius",
]
# Recorte del cuerpo sin cabeza ni pelo: el mapa escala el tronco y las piernas
# para aprovechar el espacio que ocupaba la cabeza (origen/ventana por asset).
VIEW_BOXES = {
    "male-front": {"originX": 44, "originY": 231, "width": 640, "height": 1118},
    "male-back": {"originX": 764, "originY": 209, "width": 639, "height": 1142},
    "female-front": {"originX": 0, "originY": 242, "width": 643, "height": 1195},
    "female-back": {"originX": 819, "originY": 210, "width": 648, "height": 1228},
}
EXCLUDED_PARTS = {"head", "hair"}
FILES = {
    "male_front": "male-front-paths.ts",
    "male_back": "male-back-paths.ts",
    "female_front": "female-front-paths.ts",
    "female_back": "female-back-paths.ts",
}

MUSCLE_NAMES_ES = {
    "abs": "Abdominales", "biceps": "Bíceps", "calves": "Gemelos", "chest": "Pectorales",
    "deltoids": "Deltoides", "feet": "Pies", "forearm": "Antebrazos", "gluteal": "Glúteos",
    "hamstring": "Isquiotibiales", "hands": "Manos", "knees": "Rodillas",
    "lower-back": "Espalda baja", "obliques": "Oblicuos", "quadriceps": "Cuádriceps",
    "tibialis": "Tibial anterior", "trapezius": "Trapecio", "triceps": "Tríceps",
    "upper-back": "Espalda alta", "rotator-cuff": "Manguito rotador", "serratus": "Serrato",
    "rhomboids": "Romboides", "ankles": "Tobillos", "adductors": "Aductores", "neck": "Cuello",
    "hip-flexors": "Flexores de cadera", "upper-chest": "Pecho superior",
    "lower-chest": "Pecho inferior", "inner-quad": "Cuádriceps interno",
    "outer-quad": "Cuádriceps externo", "upper-abs": "Abdominales superiores",
    "lower-abs": "Abdominales inferiores", "front-deltoid": "Deltoides anterior",
    "rear-deltoid": "Deltoides posterior", "upper-trapezius": "Trapecio superior",
    "lower-trapezius": "Trapecio inferior",
}
MUSCLE_NAMES_EU = {
    "abs": "Sabelaldekoak", "biceps": "Bizepea", "calves": "Zangarra", "chest": "Bularra",
    "deltoids": "Deltoidea", "feet": "Oinak", "forearm": "Aurrebesoa", "gluteal": "Gluteoak",
    "hamstring": "Isquiotibialak", "hands": "Eskuak", "knees": "Belaunak",
    "lower-back": "Bizkar-behea", "obliques": "Oblikuak", "quadriceps": "Koadrizepsak",
    "tibialis": "Tibial aurrekoa", "trapezius": "Trapezioa", "triceps": "Trizepsak",
    "upper-back": "Bizkar-gainekoa", "rotator-cuff": "Rotadore-mahuka", "serratus": "Serratua",
    "rhomboids": "Erronboideak", "ankles": "Orpoak", "adductors": "Adduktoreak", "neck": "Lepoa",
    "hip-flexors": "Aldaka-flexoreak", "upper-chest": "Bular-gainekoa",
    "lower-chest": "Bular-behekoa", "inner-quad": "Barne-koadrizepsa",
    "outer-quad": "Kanpo-koadrizepsa", "upper-abs": "Sabelaldeko goikoak",
    "lower-abs": "Sabelaldeko behekoak", "front-deltoid": "Aurreko deltoidea",
    "rear-deltoid": "Atzeko deltoidea", "upper-trapezius": "Goiko trapezioa",
    "lower-trapezius": "Beheko trapezioa",
}


def parse_paths_ts(text: str) -> list[dict]:
    # Cada entrada tiene slug/common/left/right con arrays de strings.
    parts = []
    for match in re.finditer(r"\{\s*slug:\s*'([^']+)',(.*?)\n\s*\},", text, re.S):
        slug = match.group(1)
        body = match.group(2)

        def extract_array(field: str) -> list[str]:
            m = re.search(rf"{field}:\s*\[(.*?)\]", body, re.S)
            if not m:
                return []
            return re.findall(r"'([^']*)'", m.group(1))

        parts.append({
            "slug": slug,
            "common": extract_array("common"),
            "left": extract_array("left"),
            "right": extract_array("right"),
        })
    return parts


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", type=Path, default=Path("/tmp/opencode/MuscleMapJS"))
    parser.add_argument("--output", type=Path, default=Path("app/src/main/assets"))
    args = parser.parse_args()

    data_dir = args.repo / "src" / "data"
    out_dir = args.output / "muscles"
    out_dir.mkdir(parents=True, exist_ok=True)
    for key, filename in FILES.items():
        source = data_dir / filename
        if not source.exists():
            print(f"Falta {source}", file=sys.stderr)
            return 1
        paths = [
            part
            for part in parse_paths_ts(source.read_text(encoding="utf-8"))
            if part["slug"] not in EXCLUDED_PARTS
        ]
        body_key = key.replace("_", "-")
        payload = {
            "viewBox": VIEW_BOXES[body_key],
            "parts": paths,
        }
        (out_dir / f"{key}.json").write_text(
            json.dumps(payload, ensure_ascii=False, separators=(",", ":")),
            encoding="utf-8",
        )
        print(f"{key}: {len(paths)} partes")

    all_muscles = BASE_MUSCLES + SUB_GROUP_MUSCLES
    muscles = {
        "base": BASE_MUSCLES,
        "subGroups": SUB_GROUP_MUSCLES,
        "names": {
            "es": MUSCLE_NAMES_ES,
            "eu": MUSCLE_NAMES_EU,
        },
        "all": all_muscles,
    }
    (out_dir / "muscles.json").write_text(
        json.dumps(muscles, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8",
    )

    licenses_dir = args.output / "licenses"
    licenses_dir.mkdir(parents=True, exist_ok=True)
    for src_name, dst_name in (("LICENSE", "MuscleMapJS-LICENSE.txt"), ("LICENSES.md", "MuscleMapJS-LICENSES.md")):
        source = args.repo / src_name
        if source.exists():
            shutil.copy2(source, licenses_dir / dst_name)
    print(f"Músculos: {len(all_muscles)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
