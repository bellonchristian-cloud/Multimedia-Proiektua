#!/usr/bin/env python3
"""Revisa y normaliza los nombres de ejercicios del catálogo.

Español:
- Parte de una instantánea de los nombres en español de ExerciseGymGifsDB
  (`exercise_names_es_base.json`), ya normalizada.
- Aplica overrides redactados manualmente (`exercise_name_overrides_es.py`).
- Reordena y da formato natural a las listas separadas por comas del dataset.
- Conserva paréntesis y números del nombre original, pero elimina las marcas
  de variante (v. 2 / v. 3) porque no forman parte del nombre visible.
- Corrige concordancia y términos residuales en inglés.

Euskera:
- Toma el mapa revisado `exercise_names_eu.json` (traducido desde los nombres
  españoles finales) y normaliza espaciado, mayúsculas y puntuación final.

El script solo incrementa `catalogVersion` cuando cambia algún nombre, para que
la app vuelva a sembrar el catálogo.
"""
from __future__ import annotations

import argparse
import json
import re
from pathlib import Path

from exercise_name_overrides_es import OVERRIDES_ES

ROOT = Path(__file__).resolve().parent.parent
VARIANT_PATTERN = re.compile(r"(?i)\s*\(?\bv\.?\s*\d+\b\)?")


def strip_variant(value: str) -> str:
    cleaned = VARIANT_PATTERN.sub(" ", value)
    return re.sub(r"\s+", " ", cleaned).strip()

# --- Naturalización de listas del dataset (p. ej. "Press con barra, tumbado, ...") ---

def split_top(text: str) -> list[str]:
    parts: list[str] = []
    depth = 0
    cur = ""
    for ch in text:
        if ch == "(":
            depth += 1
        elif ch == ")":
            depth = max(0, depth - 1)
        if ch == "," and depth == 0:
            parts.append(cur.strip())
            cur = ""
        else:
            cur += ch
    parts.append(cur.strip())
    return [p for p in parts if p]


def split_main_equipment(main: str) -> tuple[str, str]:
    pattern = re.compile(
        r"((?:\s+(?:con|en|sobre)\s+)(?:una |un |dos )?"
        r"(?:barra Z|barra|mancuernas?|pesa rusa|kettlebell|banda elástica|banda|"
        r"balón medicinal|botella|toalla|correa|peso corporal|polea|máquina Smith|"
        r"máquina|banco(?: (?:inclinado|declinado|plano))?|fitball|bosu|el suelo|"
        r"suelo|cajón|barras? paralelas?|pared|trineo|escaleras?)\b.*)$"
    )
    match = pattern.search(main)
    if match and match.start() > 0:
        return main[:match.start()].strip(), main[match.start():].strip()
    return main.strip(), ""


def parse_tail(seg: str) -> dict[str, list[str]]:
    out: dict[str, list[str]] = {
        "P": [], "E": [], "L": [], "G": [], "A": [], "D": [], "M": [], "X": [], "U": []
    }
    s = seg.strip()
    if s.startswith("y "):
        s = s[2:].strip()
    while s:
        s2 = re.sub(r"^y\s+", "", s).strip()
        if not s2:
            break
        m = re.match(
            r"^(de pie|sentad[oa]|tumbad[oa](?:\s+(?:de lado|boca arriba|boca abajo))?|"
            r"de rodillas|en cuclillas|inclinad[oa]|colgad[oa]|suspendid[oa])\b\s*(.*)$", s2)
        if m:
            out["P"].append(m.group(1)); s = m.group(2); continue
        m = re.match(r"^(alternad[oa]|doble|individual)\b\s*(.*)$", s2)
        if m:
            out["A"].append(m.group(1)); s = m.group(2); continue
        m = re.match(r"^(a (?:una|dos) (?:mano|manos|pierna|piernas)|a una o dos piernas)\b\s*(.*)$", s2)
        if m:
            out["L"].append(m.group(1)); s = m.group(2); continue
        m = re.match(r"^(?:con )?agarre (invertido|cerrado|ancho|estrecho|neutro|mixto|paralelo|prono|supino)\b\s*(.*)$", s2)
        if m:
            out["G"].append("agarre " + m.group(1)); s = m.group(2); continue
        m = re.match(
            r"^((?:en|sobre) (?:fitball|bosu|banco(?: (?:inclinado|declinado|plano))?|"
            r"el suelo|suelo|pared|cajón|barras? paralelas?|postura de cigüeña|rango completo|"
            r"banco plano|banco|step))\b\s*(.*)$", s2)
        if m:
            out["X"].append(m.group(1)); s = m.group(2); continue
        m = re.match(r"^(tras la nuca|sobre la cabeza|bajo en el suelo|en el suelo|en pared|en banco)\b\s*(.*)$", s2)
        if m:
            out["X"].append(m.group(1)); s = m.group(2); continue
        m = re.match(r"^(con pierna recta)\b\s*(.*)$", s2)
        if m:
            out["D"].append("a pierna recta"); s = m.group(2); continue
        m = re.match(
            r"^(con (?:giro|peso(?: frontal)?|espalda recta|brazo (?:recto|doblado)|"
            r"brazos (?:extendidos|doblados)|manos detrás de la cabeza|rodillas flexionadas|"
            r"palmas? hacia (?:arriba|abajo|dentro)|muñeca neutra|apoyo(?: en step)?|correas|"
            r"balanceo pierna|curl de bíceps|alcance sobre la cabeza|doble agarre con paralelo|"
            r"pierna elevada|inclinación lateral|flexión de cadera))\b\s*(.*)$", s2)
        if m:
            out["M"].append(m.group(1)); s = m.group(2); continue
        m = re.match(r"^(giro|peso(?: frontal)?|apoyo|correas)\b\s*(.*)$", s2)
        if m:
            out["M"].append("con " + m.group(1)); s = m.group(2); continue
        m = re.match(
            r"^(espalda|banco|pierna|pecho|suelo|bíceps|tríceps|hombro|cadera|pulgar|gateo|"
            r"sprint|sentadilla|rana|jefferson|pullover|skull-crusher|bicep-curl|biceps-curl|"
            r"plio|jump|equilibrio|isquiotibial|velocidad|codo|alto|ancho|estrecho|frontal|"
            r"lateral|posterior|superior|interno|inferior|externo|brazos pecho|espalda cabeza|"
            r"banco cadera|rodilla toque|potencia punto|externa? pierna patada|"
            r"interna? pierna patada|inferior brazos|respuesta simple|t|arrastrado)\b\s*(.*)$", s2)
        if m:
            out["U"].append(m.group(1)); s = m.group(2); continue
        m = re.match(r"^(de bíceps|de tríceps|de hombros|de cadera|en carrera)\b\s*(.*)$", s2)
        if m:
            out["U"].append(m.group(1)); s = m.group(2); continue
        m = re.match(r"^(con mancuerna|con barra|con banda|con cuerda|con peso)\b\s*(.*)$", s2)
        if m:
            out["E"].append(m.group(1)); s = m.group(2); continue
        out["U"].append(s2)
        s = ""
    return out


def naturalize(text: str) -> str:
    parts = split_top(text)
    if len(parts) == 1:
        return text
    variant = ""
    m = re.search(r"\s*\((v\.\s*\d+)\)\s*$", parts[-1])
    if m:
        variant = " (" + m.group(1) + ")"
        parts[-1] = parts[-1][:m.start()].strip()
        if not parts[-1]:
            parts = parts[:-1]
    main = parts[0]
    M, E = split_main_equipment(main)
    comp: dict[str, list[str]] = {
        "P": [], "E": [E] if E else [], "L": [], "G": [], "A": [],
        "D": [], "M": [], "X": [], "U": []
    }
    for seg in parts[1:]:
        parsed = parse_tail(seg)
        for k, values in parsed.items():
            comp[k].extend(values)
    xlist = [x for x in comp["X"] if x.startswith(("en banco", "sobre banco"))]
    if xlist:
        x = xlist[0]
        if M.strip().lower() == "press":
            if "declinado" in x:
                M = "Press de banca declinado"
            elif "inclinado" in x:
                M = "Press de banca inclinado"
            else:
                M = "Press de banca"
            comp["X"].remove(x)
        elif M.lower().startswith("press de banca") and "plano" not in x:
            if "declinado" in x:
                M = "Press de banca declinado"
            elif "inclinado" in x:
                M = "Press de banca inclinado"
            comp["X"].remove(x)
    s = M
    if comp["P"]:
        s += " " + " ".join(comp["P"])
    if comp["A"]:
        s += " " + " ".join(comp["A"])
    if comp["D"]:
        s += " " + " ".join(comp["D"])
    if comp["E"]:
        s += " " + " ".join(comp["E"])
    if comp["L"]:
        s += " " + " ".join(comp["L"])
    post: list[str] = list(comp["G"])
    for mod in comp["M"]:
        post.append(mod[4:] if mod.startswith("con ") else mod)
    if post:
        if comp["E"] and comp["E"][0].startswith("con "):
            s += " y " + " y ".join(post)
        else:
            s += " con " + " y ".join(post)
    if comp["U"]:
        s += " " + " ".join(comp["U"])
    if comp["X"]:
        s += " " + " ".join(comp["X"])
    s = re.sub(r"\s+", " ", s).strip(" ,")
    return s + variant


# --- Correcciones finales de concordancia y terminología ---

POST_REPLACEMENTS: list[tuple[str, str]] = [
    (r"\bStep-up\b", "Subida al cajón"),
    (r"\bV-up\b", "Abdominal en V"),
    (r"\bY-raise\b", "Elevación en Y"),
    (r"\bT-raise\b", "Elevación en T"),
    (r"\bbiceps?-curl\b", "curl de bíceps"),
    (r"\bplio\b", "pliométrica"),
    (r"\bPress de gemelo\b", "Elevación de talones"),
    (r"\bCadera rotación interna\b", "Rotación interna de cadera"),
    (r"\bCadera rotación externa\b", "Rotación externa de cadera"),
    (r"\bHombro rotación interna\b", "Rotación interna de hombro"),
    (r"\bHombro rotación externa\b", "Rotación externa de hombro"),
    (r"\bElevación de talones invertido\b", "Elevación de talones invertida"),
    (r"\bElevaciones de talones invertido\b", "Elevaciones de talones invertidas"),
    (r"\bApertura inclinado\b", "Apertura inclinada"),
    (r"\bApertura declinado\b", "Apertura declinada"),
    (r"\bApertura de pecho declinado\b", "Apertura de pecho declinada"),
    (r"\bExtensión de tríceps inclinado\b", "Extensión de tríceps inclinada"),
    (r"\bExtensión de tríceps declinado\b", "Extensión de tríceps declinada"),
    (r"\bExtensión inclinado\b", "Extensión inclinada"),
    (r"\bFlexión inclinado\b", "Flexión inclinada"),
    (r"\bCurl femoral tumbada\b", "Curl femoral tumbado"),
    (r"\bCurl femoral sentada\b", "Curl femoral sentado"),
    (r"\bAducción de cadera sentada\b", "Aducción de cadera sentado"),
    (r"\bAbducción de cadera sentada\b", "Abducción de cadera sentado"),
    (r"\bApertura inversa sentada\b", "Apertura inversa sentado"),
    (r"\bApertura invertida sentada\b", "Apertura inversa sentado"),
    (r"\bsentada en máquina\b", "sentado en máquina"),
    (r"\bsentada con\b", "sentado con"),
    (r"\btumbada en máquina\b", "tumbado en máquina"),
    (r"^Fondo (?!arriba\b)", "Fondos "),
    (r"^Fondo de tríceps\b", "Fondos de tríceps"),
    (r"\bPress declinado con barra y agarre ancho\b", "Press de banca declinado con barra y agarre ancho"),
    (r"\bPress inclinado con barra y agarre invertido\b", "Press de banca inclinado con barra y agarre invertido"),
    (r"Extensión de tríceps alternado en polea", "Extensión de tríceps alternada en polea"),
    (r"en polea (a una mano )?en fitball", r"en polea \1sobre fitball"),
    (r"en polea en banco", "en polea sobre banco"),
    (r"\bPress declinado martillo\b", "Press martillo declinado"),
    (r"\bPress inclinado martillo\b", "Press martillo inclinado"),
    (r"\bcon mancuerna a una mano en fitball\b", "con mancuerna a una mano sobre fitball"),
    (r"\bcon mancuerna en fitball\b", "con mancuerna sobre fitball"),
    (r"\bcon barra Z en fitball\b", "con barra Z sobre fitball"),
    (r"\bPress militar de pie en máquina Smith tras la nuca\b",
     "Press militar tras la nuca de pie en máquina Smith"),
    (r"\bPress militar sentado con barra tras la nuca\b",
     "Press militar tras la nuca sentado con barra"),
]


def reviewed_spanish(original: str, base_name: str) -> str:
    key = original.strip().lower()
    if key in OVERRIDES_ES:
        value = OVERRIDES_ES[key]
    else:
        value = naturalize(base_name)
    for pattern, replacement in POST_REPLACEMENTS:
        value = re.sub(pattern, replacement, value)
    value = strip_variant(value)
    value = re.sub(r"\s+", " ", value).strip(" ,.")
    if value:
        value = value[0].upper() + value[1:]
    return value


def normalize_basque(name: str) -> str:
    value = strip_variant(re.sub(r"\s+", " ", name))
    value = value.strip(" ,").rstrip(".")
    if value:
        value = value[0].upper() + value[1:]
    return value


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--catalog", type=Path, default=ROOT / "app/src/main/assets/catalog/catalog.json")
    parser.add_argument("--translations-dir", type=Path, default=ROOT / "tools/translations")
    parser.add_argument("--base-file", type=Path, default=None,
                        help="Instantánea de nombres españoles base (por defecto exercise_names_es_base.json)")
    args = parser.parse_args()

    translations_dir: Path = args.translations_dir
    base_path = args.base_file or translations_dir / "exercise_names_es_base.json"
    base_names: dict[str, str] = json.loads(base_path.read_text(encoding="utf-8"))
    eu_store_path = translations_dir / "exercise_names_eu.json"
    eu_store: dict[str, str] = (
        json.loads(eu_store_path.read_text(encoding="utf-8")) if eu_store_path.exists() else {}
    )

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    es_names: dict[str, str] = {}
    eu_names: dict[str, str] = {}
    changed = False
    for item in catalog["exercises"]:
        exercise_id = item["id"]
        original = item["nameOriginal"]
        translations = item.setdefault("translations", {})
        es = translations.setdefault("es", {})
        eu = translations.setdefault("eu", {})

        old_es = es.get("name")
        new_es = reviewed_spanish(original, base_names[exercise_id])
        es["name"] = new_es
        es["source"] = "ASSISTED_REVIEWED"
        es_names[exercise_id] = new_es

        old_eu = eu.get("name")
        eu_source_name = eu_store.get(exercise_id) or old_eu or original
        new_eu = normalize_basque(eu_source_name)
        eu["name"] = new_eu
        eu["source"] = "ASSISTED_REVIEWED"
        eu_names[exercise_id] = new_eu

        if old_es != new_es or old_eu != new_eu:
            changed = True

    old_version = int(catalog.get("catalogVersion", 1))
    if changed:
        catalog["catalogVersion"] = old_version + 1
    else:
        catalog["catalogVersion"] = old_version

    args.catalog.write_text(
        json.dumps(catalog, ensure_ascii=False, separators=(",", ":")), encoding="utf-8"
    )
    translations_dir.mkdir(parents=True, exist_ok=True)
    (translations_dir / "exercise_names_es.json").write_text(
        json.dumps(es_names, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    eu_store_path.write_text(
        json.dumps(eu_names, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    print(
        f"Nombres revisados: {len(es_names)} (es) / {len(eu_names)} (eu); "
        f"catalogVersion {old_version} -> {catalog['catalogVersion']}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
