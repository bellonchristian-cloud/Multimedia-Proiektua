#!/usr/bin/env python3
"""Genera el catálogo empaquetado y los assets de ejercicios para la app.

Uso típico:
    python3 tools/import_exercises.py --dataset ../exercises-dataset
    python3 tools/import_exercises.py --metadata-json /tmp/exercises.json

Salida:
    app/src/main/assets/catalog/catalog.json
    app/src/main/assets/exercises/images/*.jpg
    app/src/main/assets/exercises/videos/*.gif  (o .webp con --webp si ahorra >=20%)
    app/src/main/assets/licenses/... (si el dataset tiene LICENSE/NOTICE)
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

from muscle_roles import refine_roles
from muscle_review import load_review, reviewed_muscles
from exercise_types import is_isometric_exercise, is_stretch_exercise

MUSCLE_MAP: dict[str, list[str]] = {
    "abs": ["abs"],
    "abdominals": ["abs"],
    "core": ["abs"],
    "lower abs": ["lower-abs"],
    "obliques": ["obliques"],
    "serratus anterior": ["serratus"],
    "pectorals": ["chest"],
    "chest": ["chest"],
    "upper chest": ["upper-chest"],
    "biceps": ["biceps"],
    "triceps": ["triceps"],
    "brachialis": ["forearm"],
    "forearms": ["forearm"],
    "grip muscles": ["forearm"],
    "wrist extensors": ["forearm"],
    "wrist flexors": ["forearm"],
    "wrists": ["forearm"],
    "hands": ["forearm"],
    "delts": ["deltoids"],
    "deltoids": ["deltoids"],
    "shoulders": ["deltoids"],
    "rear deltoids": ["rear-deltoid"],
    "traps": ["trapezius"],
    "trapezius": ["trapezius"],
    "levator scapulae": ["upper-trapezius"],
    "rhomboids": ["rhomboids"],
    "lats": ["upper-back"],
    "latissimus dorsi": ["upper-back"],
    "upper back": ["upper-back"],
    "back": ["upper-back"],
    "spine": ["lower-back"],
    "lower back": ["lower-back"],
    "rotator cuff": ["rotator-cuff"],
    "glutes": ["gluteal"],
    "abductors": ["gluteal"],
    "hamstrings": ["hamstring"],
    "quads": ["quadriceps"],
    "quadriceps": ["quadriceps"],
    "adductors": ["adductors"],
    "inner thighs": ["adductors"],
    "groin": ["adductors"],
    "hip flexors": ["hip-flexors"],
    "calves": ["calves"],
    "soleus": ["calves"],
    "shins": ["tibialis"],
    "sternocleidomastoid": ["neck"],
    "neck": ["neck"],
    "ankles": [],
    "ankle stabilizers": [],
    "feet": ["feet"],
    "cardiovascular system": [],
}

TRANSLATION_FILES = {
    "es": "exercise_names_es.json",
    "eu": "exercise_names_eu.json",
    "en": "exercise_names_en.json",
}
INSTRUCTION_FILES = {
    "eu": "exercise_instructions_eu.json",
    "en": "exercise_instructions_en.json",
}


def load_json(path: Path, default):
    if not path.exists():
        return default
    with path.open("r", encoding="utf-8") as handle:
        return json.load(handle)


def map_muscles(item: dict) -> tuple[list[dict], list[str]]:
    is_cardio = item.get("body_part") == "cardio" or item.get("target") == "cardiovascular system"
    result: dict[str, dict] = {}
    unmapped: list[str] = []

    def add(raw_key: str | None, role: str, coefficient: float):
        if not raw_key:
            return
        key = raw_key.strip().lower()
        if key not in MUSCLE_MAP:
            unmapped.append(key)
            return
        for muscle_id in MUSCLE_MAP[key]:
            rank = {"PRIMARY": 0, "SECONDARY": 1, "STABILIZER": 2}
            existing = result.get(muscle_id)
            if existing is None or rank[role] < rank[existing["role"]]:
                result[muscle_id] = {
                    "muscleId": muscle_id,
                    "role": role,
                    "coefficient": coefficient,
                }

    add(item.get("target"), "PRIMARY", 1.0)
    add(item.get("muscle_group"), "SECONDARY", 0.5)
    for muscle in item.get("secondary_muscles", []) or []:
        add(muscle, "STABILIZER", 0.25)
    if not any(m["role"] == "SECONDARY" for m in result.values()):
        stabilizers = [m for m in result.values() if m["role"] == "STABILIZER"]
        if stabilizers:
            stabilizers[0]["role"] = "SECONDARY"
            stabilizers[0]["coefficient"] = 0.5
    rank = {"PRIMARY": 0, "SECONDARY": 1, "STABILIZER": 2}
    pre = [result[mid] for mid in sorted(result, key=lambda mid: (rank[result[mid]["role"]], mid))]
    return refine_roles(item.get("name", ""), pre), unmapped


def build_translations(
    item: dict,
    names_by_lang: dict[str, dict[str, str]],
    instructions_by_lang: dict[str, dict[str, dict]],
) -> dict[str, dict]:
    translations: dict[str, dict] = {}
    original = item.get("name", item["id"])

    # Español: instrucciones del dataset; nombre traducido si existe, si no fallback al original.
    es_name = names_by_lang.get("es", {}).get(item["id"])
    es_instructions = (item.get("instructions") or {}).get("es", "")
    es_steps = (item.get("instruction_steps") or {}).get("es", [])
    translations["es"] = {
        "name": es_name or original,
        "steps": es_steps,
        "source": "MACHINE_ASSISTED" if es_name else "FALLBACK",
    }

    # Euskera: solo si existe traducción de nombre/instrucciones; si no, fallback runtime a es.
    eu_name = names_by_lang.get("eu", {}).get(item["id"])
    eu_override = instructions_by_lang.get("eu", {}).get(item["id"])
    eu_instructions = eu_override.get("instructions") if isinstance(eu_override, dict) else None
    eu_steps = eu_override.get("steps", []) if isinstance(eu_override, dict) else []
    if eu_name or eu_instructions:
        eu_source = eu_override.get("source") if isinstance(eu_override, dict) else None
        translations["eu"] = {
            "name": eu_name or original,
            "steps": eu_steps or es_steps,
            "source": eu_source or ("MACHINE_ASSISTED" if eu_name and eu_instructions else "FALLBACK"),
        }

    # English: name/instructions from dataset or English translation files.
    en_name = names_by_lang.get("en", {}).get(item["id"])
    en_override = instructions_by_lang.get("en", {}).get(item["id"])
    en_instructions = en_override.get("instructions") if isinstance(en_override, dict) else None
    en_steps = en_override.get("steps", []) if isinstance(en_override, dict) else []
    if not en_instructions:
        en_instructions = (item.get("instructions") or {}).get("en", "")
        en_steps = (item.get("instruction_steps") or {}).get("en", []) or en_steps
    en_source = en_override.get("source") if isinstance(en_override, dict) else None
    if not en_source:
        en_source = "DATASET" if (en_name or en_instructions) else "FALLBACK"
    translations["en"] = {
        "name": en_name or original,
        "steps": en_steps,
        "source": en_source,
    }
    return translations


def maybe_convert_webp(source: Path, destination_dir: Path) -> tuple[Path, int, bool]:
    """Convierte GIF a WebP animado con ffmpeg solo si reduce >= 20% y mantiene SSIM >= 0.985.

    Si ffmpeg no está disponible o la comprobación de calidad/tamaño falla, se conserva el GIF.
    Devuelve (ruta final, tamaño, convertido).
    """
    gif_size = source.stat().st_size
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        return source, gif_size, False
    target = destination_dir / (source.stem + ".webp")
    try:
        result = subprocess.run(
            [
                ffmpeg, "-y", "-loglevel", "error", "-i", str(source),
                "-c:v", "libwebp_anim", "-lossless", "0", "-q:v", "85", "-loop", "0",
                str(target),
            ],
            capture_output=True,
            text=True,
            timeout=30,
        )
        if result.returncode != 0 or not target.exists():
            target.unlink(missing_ok=True)
            return source, gif_size, False
        webp_size = target.stat().st_size
        if webp_size > gif_size * 0.8:
            target.unlink(missing_ok=True)
            return source, gif_size, False
        quality = subprocess.run(
            [
                ffmpeg, "-hide_banner", "-i", str(source), "-i", str(target),
                "-lavfi", "[0:v][1:v]ssim", "-f", "null", "-",
            ],
            capture_output=True,
            text=True,
            timeout=30,
        )
        match = re.search(r"All:([0-9.]+)", quality.stderr)
        if not match or float(match.group(1)) < 0.985:
            target.unlink(missing_ok=True)
            return source, gif_size, False
        return target, webp_size, True
    except Exception:
        target.unlink(missing_ok=True)
        return source, gif_size, False


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dataset", type=Path, default=Path("/tmp/opencode/exercises-dataset"))
    parser.add_argument("--metadata-json", type=Path, default=None)
    parser.add_argument("--translations-dir", type=Path, default=Path("tools/translations"))
    parser.add_argument("--output", type=Path, default=Path("app/src/main/assets"))
    parser.add_argument("--catalog-version", type=int, default=1)
    parser.add_argument("--no-media", action="store_true")
    parser.add_argument("--webp", action="store_true")
    parser.add_argument("--allow-missing-translations", action="store_true")
    args = parser.parse_args()

    metadata_path = args.metadata_json or (args.dataset / "data" / "exercises.json")
    if not metadata_path.exists():
        print(f"No existe {metadata_path}", file=sys.stderr)
        return 1
    raw = json.loads(metadata_path.read_text(encoding="utf-8"))
    if not isinstance(raw, list) or len(raw) == 0:
        print("Dataset vacío o inválido", file=sys.stderr)
        return 1

    muscle_review = load_review()

    names_by_lang = {
        lang: load_json(args.translations_dir / filename, {})
        for lang, filename in TRANSLATION_FILES.items()
    }
    instructions_by_lang = {
        lang: load_json(args.translations_dir / filename, {})
        for lang, filename in INSTRUCTION_FILES.items()
    }

    media_root = args.metadata_json.parent if args.metadata_json else args.dataset
    media_enabled = not args.no_media
    images_src = media_root / "images"
    videos_src = media_root / "videos"
    images_dst = args.output / "exercises" / "images"
    videos_dst = args.output / "exercises" / "videos"
    images_dst.mkdir(parents=True, exist_ok=True)
    videos_dst.mkdir(parents=True, exist_ok=True)
    if media_enabled:
        for folder in (images_dst, videos_dst):
            for old_file in folder.iterdir():
                if old_file.is_file():
                    old_file.unlink()
    catalog_dir = args.output / "catalog"
    catalog_dir.mkdir(parents=True, exist_ok=True)

    exercises = []
    all_unmapped: set[str] = set()
    total_image_bytes = 0
    total_video_bytes = 0
    copied_images = 0
    copied_videos = 0
    webp_used = 0

    for item in raw:
        exercise_id = str(item["id"])
        muscles, unmapped = map_muscles(item)
        all_unmapped.update(unmapped)
        is_cardio = item.get("body_part") == "cardio" or item.get("target") == "cardiovascular system"
        is_stretch = is_stretch_exercise(item.get("name", ""), exercise_id)
        is_isometric = not is_stretch and is_isometric_exercise(item.get("name", ""), exercise_id)
        reviewed = reviewed_muscles(muscle_review, exercise_id, is_cardio=is_cardio)
        if reviewed is None:
            print(f"Falta revisión muscular para {exercise_id}", file=sys.stderr)
            return 1
        muscles = reviewed
        if not is_cardio and not any(m["role"] == "PRIMARY" for m in muscles):
            print(f"Ejercicio de fuerza sin músculo primario: {exercise_id} {item.get('name')}", file=sys.stderr)
            return 1

        image_rel = item.get("image", "")
        gif_rel = item.get("gif_url", "")
        image_name = Path(image_rel).name if image_rel else ""
        video_name = Path(gif_rel).name if gif_rel else ""

        if media_enabled:
            src_image = media_root / image_rel
            if src_image.exists() and image_name:
                shutil.copy2(src_image, images_dst / image_name)
                total_image_bytes += (images_dst / image_name).stat().st_size
                copied_images += 1
            src_video = media_root / gif_rel
            if src_video.exists() and video_name:
                if args.webp:
                    final_video, size, converted = maybe_convert_webp(src_video, videos_dst)
                    if converted:
                        webp_used += 1
                    else:
                        shutil.copy2(src_video, videos_dst / video_name)
                        final_video = videos_dst / video_name
                        size = final_video.stat().st_size
                else:
                    final_video = videos_dst / video_name
                    shutil.copy2(src_video, final_video)
                    size = final_video.stat().st_size
                video_name = final_video.name
                total_video_bytes += size
                copied_videos += 1

        translations = build_translations(item, names_by_lang, instructions_by_lang)
        exercises.append({
            "id": exercise_id,
            "nameOriginal": item.get("name", ""),
            "category": item.get("category", ""),
            "bodyPart": item.get("body_part", ""),
            "equipment": item.get("equipment", ""),
            "target": item.get("target", ""),
            "muscleGroup": item.get("muscle_group"),
            "secondaryMuscles": item.get("secondary_muscles", []) or [],
            "isCardio": is_cardio,
            "isStretch": is_stretch,
            "isIsometric": is_isometric,
            "imageAsset": f"exercises/images/{image_name}" if image_name else "",
            "gifAsset": f"exercises/videos/{video_name}" if video_name else "",
            "mediaId": item.get("media_id"),
            "attribution": item.get("attribution", ""),
            "muscles": muscles,
            "translations": translations,
        })

    if all_unmapped:
        print(f"Claves de músculo sin mapear: {sorted(all_unmapped)}", file=sys.stderr)
        return 1

    # Licencias del dataset si están disponibles.
    i18n_dir = args.output / "i18n"
    i18n_dir.mkdir(parents=True, exist_ok=True)
    for tax_name in ("taxonomy_es.json", "taxonomy_eu.json", "taxonomy_en.json"):
        tax_source = args.translations_dir / tax_name
        if tax_source.exists():
            shutil.copy2(tax_source, i18n_dir / tax_name)

    licenses_dir = args.output / "licenses"
    licenses_dir.mkdir(parents=True, exist_ok=True)
    for name in ("LICENSE", "NOTICE.md"):
        source = media_root / name
        if source.exists():
            target_name = "ExercisesDataset-LICENSE.txt" if name == "LICENSE" else "ExercisesDataset-NOTICE.md"
            shutil.copy2(source, licenses_dir / target_name)

    catalog = {
        "schemaVersion": 1,
        "catalogVersion": args.catalog_version,
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "exercises": exercises,
    }
    payload = json.dumps(catalog, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    # AGP descomprime automáticamente assets .gz al empaquetar; usamos JSON plano
    # y dejamos que el empaquetado del APK lo comprima.
    catalog_path = catalog_dir / "catalog.json"
    catalog_path.write_bytes(payload)

    es_names = sum(1 for e in exercises if e["translations"]["es"]["name"] != e["nameOriginal"])
    eu_count = sum(1 for e in exercises if "eu" in e["translations"])
    print(f"Ejercicios: {len(exercises)}")
    print(f"Traducciones es con nombre traducido: {es_names}/{len(exercises)}")
    print(f"Traducciones eu presentes: {eu_count}/{len(exercises)}")
    print(f"Catálogo: {catalog_path} ({len(payload) / 1024 / 1024:.2f} MB json)")
    if media_enabled:
        print(f"Imágenes copiadas: {copied_images} ({total_image_bytes / 1024 / 1024:.2f} MB)")
        print(f"Vídeos copiados: {copied_videos} ({total_video_bytes / 1024 / 1024:.2f} MB, webp: {webp_used})")
    else:
        print("Media: omitida (--no-media)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
