#!/usr/bin/env python3
"""Sustituye las animaciones locales por los GIFs 360x360 de ExerciseGymGifsDB.

- Empareja los ejercicios del catálogo con el repositorio por nombre original normalizado.
- Convierte cada GIF a WebP animado manteniendo el fondo blanco original y el timing.
- Conserva los nombres en español revisados (no los sobrescribe con la API del
  repositorio) y reclasifica músculos en PRIMARY / SECONDARY / STABILIZER.
- Incrementa catalogVersion para que la app vuelva a sembrar el catálogo.
- Tras importar GIFs, ejecutar `tools/review_exercise_names.py` si se actualiza
  la revisión de nombres.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import unicodedata
from concurrent.futures import ProcessPoolExecutor, as_completed
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from import_exercises import MUSCLE_MAP  # noqa: E402
from muscle_roles import ROLE_COEFF, refine_roles  # noqa: E402


def normalize_name(value: str) -> str:
    text = unicodedata.normalize("NFKD", value).encode("ascii", "ignore").decode().lower()
    text = re.sub(r"\bv\s*\.?\s*(\d+)\b", r"v\1", text)
    return re.sub(r"[^a-z0-9]+", " ", text).strip()


def map_raw_muscle(raw: str | None) -> list[str]:
    if not raw:
        return []
    key = raw.strip().lower()
    return list(MUSCLE_MAP.get(key, []))


def compute_muscles(item: dict) -> list[dict]:
    primary: list[str] = []
    for raw in [item.get("target")]:
        for muscle_id in map_raw_muscle(raw):
            if muscle_id not in primary:
                primary.append(muscle_id)

    secondary: list[str] = []
    for raw in [item.get("muscleGroup")]:
        for muscle_id in map_raw_muscle(raw):
            if muscle_id not in primary and muscle_id not in secondary:
                secondary.append(muscle_id)

    stabilizer: list[str] = []
    for raw in item.get("secondaryMuscles") or []:
        for muscle_id in map_raw_muscle(raw):
            if muscle_id not in primary and muscle_id not in secondary and muscle_id not in stabilizer:
                stabilizer.append(muscle_id)

    if not secondary and stabilizer:
        secondary.append(stabilizer.pop(0))

    result = []
    for role, ids in (("PRIMARY", primary), ("SECONDARY", secondary), ("STABILIZER", stabilizer)):
        for muscle_id in sorted(ids):
            result.append({
                "muscleId": muscle_id,
                "role": role,
                "coefficient": ROLE_COEFF[role],
            })
    return refine_roles(item.get("nameOriginal", ""), result)


def convert(job: tuple[str, str, str]) -> tuple[str, str]:
    src_str, dst_str, quality = job
    src = Path(src_str)
    dst = Path(dst_str)
    try:
        tmp = dst.with_suffix(dst.suffix + ".tmp")
        cmd = [
            "ffmpeg", "-y", "-loglevel", "error",
            "-i", str(src),
            "-c:v", "libwebp_anim", "-lossless", "0", "-q:v", quality, "-loop", "0",
            "-f", "webp", str(tmp),
        ]
        subprocess.check_call(cmd)
        os.replace(tmp, dst)
        return dst_str, "ok"
    except Exception as error:  # noqa: BLE001
        return dst_str, f"error:{error}"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", type=Path, default=Path("/tmp/opencode/ExerciseGymGifsDB"))
    parser.add_argument("--catalog", type=Path, default=Path("app/src/main/assets/catalog/catalog.json"))
    parser.add_argument("--assets", type=Path, default=Path("app/src/main/assets"))
    parser.add_argument("--backup-dir", type=Path, default=Path("/tmp/opencode/videos_backup"))
    parser.add_argument("--quality", default="85")
    parser.add_argument("--workers", type=int, default=max(1, min(12, (os.cpu_count() or 4) - 2)))
    args = parser.parse_args()

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    exercises = catalog["exercises"]
    repo_en = json.loads((args.repo / "api/en/exercises.json").read_text(encoding="utf-8"))["exercises"]
    repo_es = {
        item["id"]: item
        for item in json.loads((args.repo / "api/es/exercises.json").read_text(encoding="utf-8"))["exercises"]
    }
    by_name: dict[str, dict] = {}
    for item in repo_en:
        by_name[normalize_name(item["name"])] = item

    videos_dir = args.assets / "exercises" / "videos"
    videos_dir.mkdir(parents=True, exist_ok=True)
    translations_path = Path("tools/translations/exercise_names_es.json")
    es_names = json.loads(translations_path.read_text(encoding="utf-8")) if translations_path.exists() else {}

    jobs: list[tuple[str, str, str]] = []
    matched = 0
    missing: list[str] = []
    for item in exercises:
        repo_item = by_name.get(normalize_name(item["nameOriginal"]))
        gif_asset = item.get("gifAsset") or ""
        stem = Path(gif_asset).stem if gif_asset else f"{item['id']}-{item.get('mediaId') or 'clip'}"
        dst = videos_dir / f"{stem}.webp"
        if repo_item is None:
            missing.append(item["nameOriginal"])
            old = args.backup_dir / f"{stem}.webp"
            if old.exists() and not dst.exists():
                shutil.copy2(old, dst)
            elif old.exists():
                shutil.copy2(old, dst)
            continue
        src = args.repo / repo_item["file"]
        if not src.exists():
            missing.append(item["nameOriginal"])
            continue
        matched += 1
        jobs.append((str(src), str(dst), args.quality))
        item["gifAsset"] = f"exercises/videos/{stem}.webp"
        es_item = repo_es.get(repo_item["id"])
        if es_item and es_item.get("name"):
            # Conservar los nombres revisados (tools/review_exercise_names.py); el nombre
            # del repositorio solo se usa como respaldo si no hay revisión previa.
            translated = item.get("translations", {}).get("es", {}).get("name")
            reviewed_name = es_names.get(item["id"]) or translated or es_item["name"]
            es_name = reviewed_name.strip()
            item.setdefault("translations", {}).setdefault("es", {})["name"] = es_name
            es_names[item["id"]] = es_name
        item["muscles"] = compute_muscles(item)

    print(f"Emparejados: {matched}/{len(exercises)}; sin GIF en repo: {len(missing)} {missing[:5]}", flush=True)
    ok = errors = 0
    with ProcessPoolExecutor(max_workers=args.workers) as pool:
        futures = [pool.submit(convert, job) for job in jobs]
        for index, future in enumerate(as_completed(futures), 1):
            _, status = future.result()
            if status == "ok":
                ok += 1
            else:
                errors += 1
                print(status, file=sys.stderr)
            if index % 100 == 0 or index == len(futures):
                print(f"{index}/{len(futures)} convertidos (ok={ok}, errores={errors})", flush=True)

    # Borrar antiguos .gif si ya no están referenciados
    referenced = {Path(item.get("gifAsset") or "").name for item in exercises}
    for old_gif in videos_dir.glob("*.gif"):
        if old_gif.name not in referenced:
            old_gif.unlink(missing_ok=True)
    for tmp in videos_dir.glob("*.tmp"):
        tmp.unlink(missing_ok=True)

    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    args.catalog.write_text(json.dumps(catalog, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    translations_path.write_text(json.dumps(es_names, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"catalogVersion -> {catalog['catalogVersion']}", flush=True)
    return 0 if errors == 0 else 2


if __name__ == "__main__":
    sys.exit(main())
