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

# `hands` y `knees` se dibujan en el mapa como piezas neutras, sin seguimiento ni
# selección; `head`/`hair`, `ankles` y `feet` se excluyen del dibujo y del viewBox
# (por debajo de los gemelos no hay músculos que mostrar).
BASE_MUSCLES = [
    "abs", "biceps", "calves", "chest", "deltoids", "forearm",
    "gluteal", "hamstring", "lower-back",
    "obliques", "quadriceps", "tibialis", "trapezius", "triceps",
    "upper-back", "rotator-cuff", "serratus", "rhomboids",
]
SUB_GROUP_MUSCLES = [
    "adductors", "gracilis", "neck", "levator-scapulae", "hip-flexors",
    "sartorius", "tensor-fasciae-latae",
    "upper-chest", "lower-chest", "pectoralis-minor",
    "inner-quad", "outer-quad", "upper-abs", "lower-abs", "transverse-abdominis",
    "front-deltoid", "rear-deltoid", "upper-trapezius", "middle-trapezius", "lower-trapezius",
    "central-quad", "lateral-deltoid", "gastrocnemius", "soleus",
    # Isquiotibiales
    "semitendinosus", "semimembranosus", "biceps-femoris-long-head", "biceps-femoris-short-head",
    # Bíceps braquial y compartimento anterior del brazo
    "biceps-long-head", "biceps-short-head", "brachialis", "coracobrachialis",
    # Tríceps
    "triceps-long-head", "triceps-lateral-head", "triceps-medial-head",
    # Antebrazo
    "forearm-anterior", "forearm-posterior", "forearm-lateral",
    # Glúteo
    "gluteus-maximus", "gluteus-medius", "gluteus-minimus",
    # Espalda alta y romboides
    "latissimus-dorsi", "teres-major", "teres-minor", "infraspinatus",
    "rhomboid-major", "rhomboid-minor",
    # Espalda baja y profundos del core
    "erector-spinae", "quadratus-lumborum", "multifidus", "psoas-major",
]
# Recorte del cuerpo sin cabeza ni pelo: el mapa escala el tronco y las piernas
# para aprovechar el espacio que ocupaba la cabeza (origen/ventana por asset).
VIEW_BOXES = {
    "male-front": {"originX": 44, "originY": 231, "width": 640, "height": 1009},
    "male-back": {"originX": 764, "originY": 209, "width": 639, "height": 1089},
    "female-front": {"originX": 0, "originY": 242, "width": 643, "height": 1063},
    "female-back": {"originX": 819, "originY": 210, "width": 648, "height": 1161},
}
EXCLUDED_PARTS = {"head", "hair", "ankles", "feet"}
FILES = {
    "male_front": "male-front-paths.ts",
    "male_back": "male-back-paths.ts",
    "female_front": "female-front-paths.ts",
    "female_back": "female-back-paths.ts",
}

MUSCLE_NAMES_ES = {
    "abs": "Abdominales", "biceps": "Bíceps", "calves": "Gemelos", "chest": "Pectorales",
    "deltoids": "Deltoides", "forearm": "Antebrazos", "gluteal": "Glúteos",
    "hamstring": "Isquiotibiales",
    "lower-back": "Espalda baja", "obliques": "Oblicuos", "quadriceps": "Cuádriceps",
    "tibialis": "Tibial anterior", "trapezius": "Trapecio", "triceps": "Tríceps",
    "upper-back": "Espalda alta", "rotator-cuff": "Manguito rotador", "serratus": "Serrato",
    "rhomboids": "Romboides", "adductors": "Aductores", "gracilis": "Grácil",
    "neck": "Cuello", "levator-scapulae": "Elevador de la escápula",
    "hip-flexors": "Flexores de cadera", "sartorius": "Sartorio",
    "tensor-fasciae-latae": "Tensor de la fascia lata",
    "upper-chest": "Pecho superior",
    "lower-chest": "Pecho inferior", "pectoralis-minor": "Pectoral menor",
    "inner-quad": "Cuádriceps interno",
    "outer-quad": "Cuádriceps externo", "central-quad": "Cuádriceps central",
    "upper-abs": "Abdominales superiores", "lower-abs": "Abdominales inferiores",
    "transverse-abdominis": "Transverso del abdomen",
    "front-deltoid": "Deltoides anterior", "rear-deltoid": "Deltoides posterior",
    "lateral-deltoid": "Deltoides medio", "upper-trapezius": "Trapecio superior",
    "middle-trapezius": "Trapecio medio", "lower-trapezius": "Trapecio inferior",
    "gastrocnemius": "Gastrocnemio", "soleus": "Sóleo",
    "semitendinosus": "Semitendinoso", "semimembranosus": "Semimembranoso",
    "biceps-femoris-long-head": "Bíceps femoral (cabeza larga)",
    "biceps-femoris-short-head": "Bíceps femoral (cabeza corta)",
    "biceps-long-head": "Bíceps braquial (cabeza larga)",
    "biceps-short-head": "Bíceps braquial (cabeza corta)",
    "brachialis": "Braquial anterior", "coracobrachialis": "Coracobraquial",
    "triceps-long-head": "Tríceps (cabeza larga)",
    "triceps-lateral-head": "Tríceps (cabeza lateral)",
    "triceps-medial-head": "Tríceps (cabeza medial)",
    "forearm-anterior": "Antebrazo anterior (flexores)",
    "forearm-posterior": "Antebrazo posterior (extensores)",
    "forearm-lateral": "Antebrazo lateral (braquiorradial)",
    "gluteus-maximus": "Glúteo mayor", "gluteus-medius": "Glúteo medio",
    "gluteus-minimus": "Glúteo menor",
    "latissimus-dorsi": "Dorsal ancho", "teres-major": "Redondo mayor",
    "teres-minor": "Redondo menor", "infraspinatus": "Infraespinoso", "rhomboid-major": "Romboides mayor",
    "rhomboid-minor": "Romboides menor", "erector-spinae": "Erector de la columna",
    "quadratus-lumborum": "Cuadrado lumbar", "multifidus": "Multífidos",
    "psoas-major": "Psoas mayor",
    # Etiqueta heredada para ejercicios del catálogo; las piezas neutras no están en la taxonomía.
    "feet": "Pies",
}
MUSCLE_NAMES_EU = {
    "abs": "Sabelaldekoak", "biceps": "Bizepea", "calves": "Zangarra", "chest": "Bularra",
    "deltoids": "Deltoidea", "forearm": "Aurrebesoa", "gluteal": "Gluteoak",
    "hamstring": "Isquiotibialak",
    "lower-back": "Bizkar-behea", "obliques": "Oblikuak", "quadriceps": "Koadrizepsak",
    "tibialis": "Tibial aurrekoa", "trapezius": "Trapezioa", "triceps": "Trizepsak",
    "upper-back": "Bizkar-gainekoa", "rotator-cuff": "Rotadore-mahuka", "serratus": "Serratua",
    "rhomboids": "Erronboideak", "adductors": "Adduktoreak", "gracilis": "Grazila",
    "neck": "Lepoa", "levator-scapulae": "Omoplato-altxatzailea",
    "hip-flexors": "Aldaka-flexoreak", "sartorius": "Sartorioa",
    "tensor-fasciae-latae": "Fascia latako tentsorea",
    "upper-chest": "Bular-gainekoa",
    "lower-chest": "Bular-behekoa", "pectoralis-minor": "Pektoral txikia",
    "inner-quad": "Barne-koadrizepsa",
    "outer-quad": "Kanpo-koadrizepsa", "central-quad": "Erdiko koadrizepsa",
    "upper-abs": "Sabelaldeko goikoak", "lower-abs": "Sabelaldeko behekoak",
    "transverse-abdominis": "Sabelaldeko zeharkakoa",
    "front-deltoid": "Aurreko deltoidea", "rear-deltoid": "Atzeko deltoidea",
    "lateral-deltoid": "Erdiko deltoidea", "upper-trapezius": "Goiko trapezioa",
    "middle-trapezius": "Erdiko trapezioa", "lower-trapezius": "Beheko trapezioa",
    "gastrocnemius": "Gastroknemioa", "soleus": "Soleoa",
    "semitendinosus": "Semitendinosoa", "semimembranosus": "Semimembranosoa",
    "biceps-femoris-long-head": "Bizeps femorala (buru luzea)",
    "biceps-femoris-short-head": "Bizeps femorala (buru laburra)",
    "biceps-long-head": "Bizeps brakiala (buru luzea)",
    "biceps-short-head": "Bizeps brakiala (buru laburra)",
    "brachialis": "Brakial aurrekoa", "coracobrachialis": "Korakobrakiala",
    "triceps-long-head": "Trizepsa (buru luzea)",
    "triceps-lateral-head": "Trizepsa (buru albokoa)",
    "triceps-medial-head": "Trizepsa (buru barnekoa)",
    "forearm-anterior": "Aurrebeso aurrekoa (flexoreak)",
    "forearm-posterior": "Aurrebeso atzekoa (luzitzaileak)",
    "forearm-lateral": "Aurrebeso albokoa (brakiorradiala)",
    "gluteus-maximus": "Gluteo nagusia", "gluteus-medius": "Gluteo ertaina",
    "gluteus-minimus": "Gluteo txikia",
    "latissimus-dorsi": "Dortsal handia", "teres-major": "Teres nagusia",
    "teres-minor": "Teres txikia", "infraspinatus": "Infraespinosoa", "rhomboid-major": "Erronboide nagusia",
    "rhomboid-minor": "Erronboide txikia", "erector-spinae": "Bizkarrezur-erektoresak",
    "quadratus-lumborum": "Gerri-kuadratua", "multifidus": "Multifidoak",
    "psoas-major": "Psoas nagusia",
    "feet": "Oinak",
}
MUSCLE_NAMES_EN = {
    "abs": "Abs", "biceps": "Biceps", "calves": "Calves", "chest": "Chest",
    "deltoids": "Deltoids", "forearm": "Forearms", "gluteal": "Glutes",
    "hamstring": "Hamstrings", "lower-back": "Lower back",
    "obliques": "Obliques", "quadriceps": "Quadriceps", "tibialis": "Tibialis",
    "trapezius": "Trapezius", "triceps": "Triceps", "upper-back": "Upper back",
    "rotator-cuff": "Rotator cuff", "serratus": "Serratus", "rhomboids": "Rhomboids",
    "adductors": "Adductors", "gracilis": "Gracilis",
    "neck": "Neck", "levator-scapulae": "Levator scapulae",
    "hip-flexors": "Hip flexors", "sartorius": "Sartorius",
    "tensor-fasciae-latae": "Tensor fasciae latae",
    "upper-chest": "Upper chest", "lower-chest": "Lower chest",
    "pectoralis-minor": "Pectoralis minor",
    "inner-quad": "Inner quad", "outer-quad": "Outer quad", "central-quad": "Central quad",
    "upper-abs": "Upper abs", "lower-abs": "Lower abs",
    "transverse-abdominis": "Transverse abdominis",
    "front-deltoid": "Front deltoids",
    "rear-deltoid": "Rear deltoids", "lateral-deltoid": "Lateral deltoids",
    "upper-trapezius": "Upper trapezius", "middle-trapezius": "Middle trapezius",
    "lower-trapezius": "Lower trapezius",
    "gastrocnemius": "Gastrocnemius", "soleus": "Soleus",
    "semitendinosus": "Semitendinosus", "semimembranosus": "Semimembranosus",
    "biceps-femoris-long-head": "Biceps femoris (long head)",
    "biceps-femoris-short-head": "Biceps femoris (short head)",
    "biceps-long-head": "Biceps brachii (long head)",
    "biceps-short-head": "Biceps brachii (short head)",
    "brachialis": "Brachialis", "coracobrachialis": "Coracobrachialis",
    "triceps-long-head": "Triceps (long head)",
    "triceps-lateral-head": "Triceps (lateral head)",
    "triceps-medial-head": "Triceps (medial head)",
    "forearm-anterior": "Forearm anterior (flexors)",
    "forearm-posterior": "Forearm posterior (extensors)",
    "forearm-lateral": "Forearm lateral (brachioradialis)",
    "gluteus-maximus": "Gluteus maximus", "gluteus-medius": "Gluteus medius",
    "gluteus-minimus": "Gluteus minimus",
    "latissimus-dorsi": "Latissimus dorsi", "teres-major": "Teres major",
    "teres-minor": "Teres minor", "infraspinatus": "Infraspinatus", "rhomboid-major": "Rhomboid major",
    "rhomboid-minor": "Rhomboid minor", "erector-spinae": "Erector spinae",
    "quadratus-lumborum": "Quadratus lumborum", "multifidus": "Multifidus",
    "psoas-major": "Psoas major",
    "feet": "Feet",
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
            "en": MUSCLE_NAMES_EN,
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
