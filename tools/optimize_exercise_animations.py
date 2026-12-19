#!/usr/bin/env python3
"""Quita el fondo blanco de las animaciones de ejercicios manteniendo timing y transparencia.

- Detecta el fondo blanco conectado a los bordes (flood fill) y lo hace transparente con
  suavizado de bordes.
- Conserva la duración original de cada fotograma y el tamaño de lienzo.
- Optimiza WebP animado (libwebp_anim) y GIF animado con transparencia.
"""
from __future__ import annotations

import argparse
import os
import struct
import subprocess
import sys
import tempfile
import zlib
from collections import deque
from concurrent.futures import ProcessPoolExecutor, as_completed
from pathlib import Path

import numpy as np


def write_png(path: Path, img: np.ndarray) -> None:
    h, w, _ = img.shape
    raw = b"".join(b"\x00" + img[y].tobytes() for y in range(h))

    def chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(raw, 6))
        + chunk(b"IEND", b"")
    )
    path.write_bytes(png)


def inspect_media(path: Path) -> tuple[int, int, list[float]]:
    probe = subprocess.check_output(
        [
            "ffprobe", "-v", "error", "-select_streams", "v:0",
            "-show_entries", "stream=width,height", "-of", "csv=p=0", str(path),
        ],
        text=True,
    ).strip().split(",")
    w, h = int(probe[0]), int(probe[1])
    frames = subprocess.check_output(
        [
            "ffprobe", "-v", "error", "-select_streams", "v:0",
            "-show_entries", "frame=pts_time,duration_time", "-of", "csv=p=0", str(path),
        ],
        text=True,
    ).strip().splitlines()
    durations: list[float] = []
    for line in frames:
        parts = line.strip().split(",")
        if len(parts) >= 2 and parts[1]:
            try:
                d = float(parts[1])
                if d > 0:
                    durations.append(d)
            except ValueError:
                pass
    return w, h, durations


def matte_white_background(frame: np.ndarray, threshold: int = 200) -> np.ndarray:
    h, w, _ = frame.shape
    r = frame[:, :, 0].astype(np.int16)
    g = frame[:, :, 1].astype(np.int16)
    b = frame[:, :, 2].astype(np.int16)
    mx = np.maximum(np.maximum(r, g), b)
    mn = np.minimum(np.minimum(r, g), b)
    lum = (r + g + b) // 3
    candidate = (lum >= threshold) & ((mx - mn) <= 28)

    bg = np.zeros((h, w), dtype=bool)
    dq: deque[tuple[int, int]] = deque()

    def push(y: int, x: int) -> None:
        if candidate[y, x] and not bg[y, x]:
            bg[y, x] = True
            dq.append((y, x))

    for x in range(w):
        push(0, x)
        push(h - 1, x)
    for y in range(1, h - 1):
        push(y, 0)
        push(y, w - 1)
    while dq:
        y, x = dq.popleft()
        if y > 0:
            push(y - 1, x)
        if y + 1 < h:
            push(y + 1, x)
        if x > 0:
            push(y, x - 1)
        if x + 1 < w:
            push(y, x + 1)

    alpha = np.where(bg, 0, 255).astype(np.uint8)
    out = np.dstack([frame, alpha])

    adjacent = np.zeros((h, w), dtype=bool)
    adjacent[1:, :] |= bg[:-1, :]
    adjacent[:-1, :] |= bg[1:, :]
    adjacent[:, 1:] |= bg[:, :-1]
    adjacent[:, :-1] |= bg[:, 1:]
    edge = (~bg) & adjacent & ((mx - mn) <= 40) & (lum >= 120)
    if edge.any():
        a = ((255 - lum[edge]) * 255 // (255 - 120)).clip(0, 255)
        af = a.astype(np.float32) / 255.0
        col = frame[edge].astype(np.float32)
        col = (col - 255.0 * (1 - af[:, None])) / np.maximum(af[:, None], 0.05)
        out[edge, :3] = np.clip(col, 0, 255).astype(np.uint8)
        out[edge, 3] = a.astype(np.uint8)
    return out


def decode_frames(src: Path, w: int, h: int) -> np.ndarray:
    raw = subprocess.check_output(
        ["ffmpeg", "-v", "error", "-i", str(src), "-fps_mode", "passthrough", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
    )
    frame_size = w * h * 3
    count = len(raw) // frame_size
    if count == 0:
        return np.zeros((0, h, w, 3), dtype=np.uint8)
    return np.frombuffer(raw, dtype=np.uint8)[: count * frame_size].reshape(count, h, w, 3)


def encode_animation(frames: np.ndarray, durations: list[float], dst: Path) -> None:
    with tempfile.TemporaryDirectory(prefix="pg_anim_") as td_str:
        td = Path(td_str)
        lines: list[str] = []
        for i, img in enumerate(frames):
            frame_path = td / f"f{i:04d}.png"
            write_png(frame_path, img)
            lines.append(f"file '{frame_path}'")
            if i < len(durations):
                lines.append(f"duration {max(0.02, durations[i]):.6f}")
        list_file = td / "frames.txt"
        list_file.write_text("\n".join(lines), encoding="utf-8")
        tmp_out = dst.with_suffix(dst.suffix + ".tmp")
        suffix = dst.suffix.lower()
        if suffix == ".gif":
            cmd = [
                "ffmpeg", "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", str(list_file),
                "-fps_mode", "vfr",
                "-filter_complex",
                "split[s0][s1];[s0]palettegen=reserve_transparent=1:stats_mode=diff[p];[s1][p]paletteuse=alpha_threshold=128:diff_mode=rectangle",
                "-loop", "0", "-f", "gif", str(tmp_out),
            ]
        else:
            cmd = [
                "ffmpeg", "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", str(list_file),
                "-fps_mode", "vfr", "-c:v", "libwebp_anim", "-lossless", "0", "-q:v", "85", "-loop", "0",
                "-f", "webp", str(tmp_out),
            ]
        subprocess.check_call(cmd)
        os.replace(tmp_out, dst)


def process_one(path_str: str) -> tuple[str, int, int, str]:
    path = Path(path_str)
    try:
        w, h, durations = inspect_media(path)
        if w <= 0 or h <= 0:
            return path_str, 0, path.stat().st_size, "skip"
        frames = decode_frames(path, w, h)
        if len(frames) == 0:
            return path_str, 0, path.stat().st_size, "skip"
        if len(durations) < len(frames):
            durations = durations + [0.1] * (len(frames) - len(durations))
        durations = durations[: len(frames)]
        processed = np.stack([matte_white_background(frame) for frame in frames])
        encode_animation(processed, durations, path)
        return path_str, len(processed), path.stat().st_size, "ok"
    except Exception as error:  # noqa: BLE001
        return path_str, 0, path.stat().st_size if path.exists() else 0, f"error:{error}"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("paths", nargs="*", type=Path)
    parser.add_argument("--dir", type=Path, default=Path("app/src/main/assets/exercises/videos"))
    parser.add_argument("--workers", type=int, default=max(1, min(12, (os.cpu_count() or 4) - 2)))
    args = parser.parse_args()
    files = args.paths or sorted(p for p in args.dir.iterdir() if p.suffix.lower() == ".webp")
    if not files:
        print("No hay animaciones", file=sys.stderr)
        return 1
    ok = errors = 0
    with ProcessPoolExecutor(max_workers=args.workers) as pool:
        futures = {pool.submit(process_one, str(p)): p for p in files}
        for index, future in enumerate(as_completed(futures), 1):
            name, frames, size, status = future.result()
            if status == "ok":
                ok += 1
            else:
                errors += 1
                print(f"{Path(name).name}: {status}", file=sys.stderr)
            if index % 50 == 0 or index == len(files):
                print(f"{index}/{len(files)} (ok={ok}, errores={errors})", flush=True)
    return 0 if errors == 0 else 2


if __name__ == "__main__":
    sys.exit(main())
