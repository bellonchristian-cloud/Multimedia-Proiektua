#!/usr/bin/env python3
"""Traducción asistida del catálogo (es/eu) con reintentos y caché incremental.

Genera:
    tools/translations/exercise_names_es.json
    tools/translations/exercise_names_eu.json
    tools/translations/exercise_instructions_eu.json

Es una traducción automática inicial (marcada como MACHINE_ASSISTED). Requiere revisión humana
antes de considerar el contenido definitivo.
"""
from __future__ import annotations

import argparse
import json
import re
import time
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

ENDPOINT = "https://clients5.google.com/translate_a/t"


def translate_batch(texts: list[str], sl: str, tl: str, retries: int = 6) -> list[str]:
    params = [("client", "dict-chrome-ex"), ("sl", sl), ("tl", tl)]
    params += [("q", t) for t in texts]
    url = ENDPOINT + "?" + urllib.parse.urlencode(params)
    headers = {"User-Agent": "Mozilla/5.0"}
    last_error: Exception | None = None
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers=headers)
            raw = urllib.request.urlopen(req, timeout=45).read().decode("utf-8")
            data = json.loads(raw)
            if isinstance(data, str):
                data = [data]
            if isinstance(data, list) and len(data) == len(texts):
                result = []
                for item in data:
                    if isinstance(item, list):
                        item = "".join(str(x[0]) if isinstance(x, list) else str(x) for x in item)
                    result.append(str(item))
                return result
            if len(texts) == 1 and isinstance(data, list) and len(data) == 1:
                return [str(data[0])]
            raise ValueError(f"Respuesta inesperada ({len(data) if hasattr(data, '__len__') else '?'} vs {len(texts)}): {str(data)[:120]}")
        except Exception as error:  # noqa: BLE001
            last_error = error
            time.sleep(min(2 ** attempt, 20))
    raise RuntimeError(f"Traducción fallida: {last_error}")


def chunk_by_length(items: list[tuple[str, str]], max_chars: int = 4500, max_items: int = 20) -> list[list[tuple[str, str]]]:
    batches: list[list[tuple[str, str]]] = []
    current: list[tuple[str, str]] = []
    current_chars = 0
    for item in items:
        cost = len(urllib.parse.quote(item[1])) + 12
        if current and (len(current) >= max_items or current_chars + cost > max_chars):
            batches.append(current)
            current = []
            current_chars = 0
        current.append(item)
        current_chars += cost
    if current:
        batches.append(current)
    return batches


def load_existing(path: Path, default):
    if path.exists():
        try:
            return json.loads(path.read_text(encoding="utf-8"))
        except Exception:
            return default
    return default


def save_json(path: Path, data) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")
    tmp.replace(path)


def run_translation(
    items: list[tuple[str, str]],
    sl: str,
    tl: str,
    out_path: Path,
    workers: int = 3,
    batch_size: int = 20,
) -> dict[str, str]:
    existing: dict[str, str] = load_existing(out_path, {})
    pending = [(key, text) for key, text in items if key not in existing or not existing[key]]
    print(f"{out_path.name}: {len(existing)} existentes, {len(pending)} pendientes ({sl}->{tl})", flush=True)
    if not pending:
        return existing
    batches = chunk_by_length(pending, max_items=batch_size)
    done = 0
    with ThreadPoolExecutor(max_workers=workers) as executor:
        future_map = {
            executor.submit(translate_batch, [t for _, t in batch], sl, tl): batch
            for batch in batches
        }
        for future in as_completed(future_map):
            batch = future_map[future]
            try:
                translated = future.result()
            except Exception as error:  # noqa: BLE001
                print(f"  lote fallido ({len(batch)}): {error}; reintentando individualmente", flush=True)
                translated = []
                for key, text in batch:
                    try:
                        translated.append(translate_batch([text], sl, tl)[0])
                    except Exception as inner:  # noqa: BLE001
                        print(f"    fallo {key}: {inner}", flush=True)
                        translated.append(text)
            for (key, _), value in zip(batch, translated):
                existing[key] = value
            done += len(batch)
            if done % 100 < batch_size or done == len(pending):
                save_json(out_path, existing)
                print(f"  {out_path.name}: {done}/{len(pending)}", flush=True)
    save_json(out_path, existing)
    return existing


OVERRIDES_ES = {
    "0652": "dominadas",
    "0025": "press de banca con barra",
    "0043": "sentadilla completa con barra",
    "0032": "peso muerto con barra",
    "0091": "press militar sentado con barra",
}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--metadata-json", type=Path, default=Path("/tmp/opencode/exercises.json"))
    parser.add_argument("--translations-dir", type=Path, default=Path("tools/translations"))
    parser.add_argument("--workers", type=int, default=3)
    parser.add_argument("--only", choices=["names_es", "names_eu", "instructions_eu"], default=None)
    args = parser.parse_args()

    raw = json.loads(args.metadata_json.read_text(encoding="utf-8"))
    td = args.translations_dir
    names_es_path = td / "exercise_names_es.json"
    names_eu_path = td / "exercise_names_eu.json"
    instr_eu_path = td / "exercise_instructions_eu.json"

    if args.only in (None, "names_es"):
        items = [(str(x["id"]), x["name"]) for x in raw]
        existing = load_existing(names_es_path, {})
        items = [(k, OVERRIDES_ES.get(k, t)) for k, t in items]
        existing.update({k: v for k, v in OVERRIDES_ES.items() if k in {str(x["id"]) for x in raw}})
        save_json(names_es_path, existing)
        run_translation(items, "en", "es", names_es_path, workers=args.workers, batch_size=25)

    if args.only in (None, "names_eu"):
        es_names = load_existing(names_es_path, {})
        items = [(str(x["id"]), es_names.get(str(x["id"]), x["name"])) for x in raw]
        run_translation(items, "es", "eu", names_eu_path, workers=args.workers, batch_size=25)

    if args.only in (None, "instructions_eu"):
        existing_instr = load_existing(instr_eu_path, {})
        items = [(str(x["id"]), (x.get("instructions") or {}).get("es", "")) for x in raw]
        # Si ya existe una entrada con instructions, se reutiliza.
        pending_pairs = []
        for key, text in items:
            if key in existing_instr and isinstance(existing_instr[key], dict) and existing_instr[key].get("instructions"):
                continue
            pending_pairs.append((key, text))
        flat_path = td / ".instructions_eu_flat.json"
        flat = run_translation(pending_pairs, "es", "eu", flat_path, workers=args.workers, batch_size=3)
        result = {}
        for key, original in items:
            translated = flat.get(key, original)
            steps = [s.strip() for s in re.split(r"(?<=[.!?])\s+", translated) if s.strip()]
            source = "MACHINE_ASSISTED" if key in flat and flat[key] != original else "FALLBACK"
            result[key] = {"instructions": translated, "steps": steps, "source": source}
        save_json(instr_eu_path, result)
        print(f"{instr_eu_path.name}: {len(result)} entradas", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
