#!/usr/bin/env python3
"""Gehitu free-exercise-db katalogora falta diren ariketak.

Tresna honek `yuhonas/free-exercise-db` biltegiko JSON fitxategiak katalogo
egungoarekin alderatzen ditu, izen normalizatuen eta aldaera ezagunen bidez
bikoizturik ez daudenak hautatzen ditu, eta gainerakoak `catalog.json`
fitxategian eta multimedia-aktiboetan gehitzen ditu. Lehendik dauden
ariketen IDak, media eta datuak ez dira aldatzen.

Erabilera:
    python3 tools/import_free_exercise_db.py --repo /tmp/opencode/free-exercise-db
    python3 tools/import_free_exercise_db.py --repo ... --dry-run
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import unicodedata
from concurrent.futures import ProcessPoolExecutor, ThreadPoolExecutor, as_completed
from pathlib import Path
from typing import Any

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from muscle_review import ALLOWED_MUSCLE_IDS, canonicalize_muscles, validate_muscles  # noqa: E402
from optimize_exercise_animations import encode_animation, write_png  # noqa: E402
from split_exercise_muscles import DISTRIBUTIONS, normalize as split_normalize  # noqa: E402
from translate_catalog import translate_batch  # noqa: E402

# ---------------------------------------------------------------- normalizazioa

STOP_WORDS = {
    "the", "a", "an", "with", "on", "to", "of", "for", "from", "in", "at", "and",
    "or", "your", "you", "v", "version", "using", "via", "into", "against", "around",
}
SYNONYMS = {
    "leverage": "lever", "machines": "machine", "bands": "band",
    "kettlebells": "kettlebell", "dumbbells": "dumbbell", "barbells": "barbell",
    "cables": "cable", "abdominals": "ab", "abdominal": "ab", "abs": "ab",
    "biceps": "bicep", "triceps": "tricep", "forearms": "forearm", "calves": "calf",
    "quads": "quad", "quadriceps": "quad", "hamstrings": "hamstring",
    "glutes": "glute", "shoulders": "shoulder", "traps": "trap", "hips": "hip",
    "knees": "knee", "toes": "toe", "arms": "arm", "legs": "leg", "hands": "hand",
    "wrists": "wrist", "fingers": "finger", "thighs": "thigh", "ankles": "ankle",
    "lying": "lie", "seated": "sit", "standing": "stand", "hanging": "hang",
    "bent": "bend", "kneeling": "kneel", "alternating": "alternate",
    "single": "one", "double": "two", "both": "two", "pullups": "pullup",
    "pushups": "pushup", "stepups": "stepup", "situps": "situp",
    "extensions": "extension", "curls": "curl", "raises": "raise",
    "presses": "press", "flies": "fly", "flyes": "fly", "rows": "row",
    "squats": "squat", "deadlifts": "deadlift", "lunges": "lunge",
    "shrugs": "shrug", "dips": "dip", "crunches": "crunch",
    "stretches": "stretch", "twists": "twist", "throws": "throw",
    "slams": "slam", "jumps": "jump", "hops": "hop", "runs": "run",
    "sprints": "sprint", "ups": "up",
}


def name_tokens(name: str) -> tuple[str, ...]:
    """Izena token normalizatuen multzo bihurtzen du (bikoiztuak detektatzeko)."""
    text = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode().lower()
    text = text.replace("’", "'")
    text = re.sub(r"\bsmith\s+machine\b", "smith", text)
    text = re.sub(r"\be-?z[\s-]*(curl\s+)?bar\b", "ez barbell", text)
    text = re.sub(r"\bv\s*\.?\s*(\d+)\b", " ", text)
    text = re.sub(r"[^a-z0-9]+", " ", text)
    tokens = []
    for word in text.split():
        if not word or word in STOP_WORDS or re.fullmatch(r"v\d+", word) or word.isdigit():
            continue
        word = SYNONYMS.get(word, word)
        if word.endswith("ies") and len(word) > 4:
            word = word[:-3] + "y"
        elif word.endswith("es") and word[:-2].endswith(("ch", "sh", "x", "z")) and len(word) > 3:
            word = word[:-2]
        elif word.endswith("s") and not word.endswith("ss") and len(word) > 1:
            word = word[:-1]
        word = SYNONYMS.get(word, word)
        tokens.append(word)
    return tuple(sorted(set(tokens)))


# Katalogoan jada beste izen batekin dauden ariketak (ez dira berriro gehitzen).
# Zerrenda eskuz berrikusia: izen desberdina baina mugimendu/ekipamendu bera.
DUPLICATE_FREE_IDS = set("""
Rope_Jumping Elliptical_Trainer Bicycling_Stationary Step_Mill Stairmaster
Walking_Treadmill Running_Outdoor
Overhead_Squat Olympic_Squat
Catch_and_Overhead_Throw Chest_Push_multiple_response Chest_Push_single_response
Chest_Push_from_3_point_stance Chest_Push_with_Run_Release Drop_Push
Isometric_Chest_Squeezes Overhead_Slam Scissors_Jump Star_Jump Supine_Chest_Throw
Band_Good_Morning_Pull_Through Bench_Press_-_Powerlifting Good_Morning Kneeling_Squat
Pin_Presses Rack_Pulls Seated_Good_Mornings Sumo_Deadlift
Ab_Crunch_Machine Ab_Roller Alternate_Incline_Dumbbell_Curl Alternating_Deltoid_Raise
Alternating_Floor_Press Alternating_Hang_Clean Alternating_Renegade_Row Anti-Gravity_Press
Around_The_Worlds Back_Flyes_-_With_Bands Barbell_Ab_Rollout
Barbell_Bench_Press_-_Medium_Grip Barbell_Curls_Lying_Against_An_Incline
Barbell_Incline_Bench_Press_-_Medium_Grip Barbell_Rollout_from_Bench
Barbell_Shoulder_Press Barbell_Squat Barbell_Step_Ups Bench_Dips
Bent_Over_Dumbbell_Rear_Delt_Raise_With_Head_On_Bench Bent_Over_Low-Pulley_Side_Lateral
Bent_Over_One-Arm_Long_Bar_Row Bent_Over_Two-Dumbbell_Row Bent_Press
Bent-Arm_Dumbbell_Pullover Body_Tricep_Press Bodyweight_Walking_Lunge
Bottoms-Up_Clean_From_The_Hang_Position Bradford_Rocky_Presses Butt_Lift_Bridge Butterfly
Cable_Chest_Press Cable_Crossover Cable_Crunch Cable_Hammer_Curls_-_Rope_Attachment
Cable_Internal_Rotation Cable_One_Arm_Tricep_Extension
Cable_Rope_Overhead_Triceps_Extension Cable_Russian_Twists Calf_Press
Calf_Press_On_The_Leg_Press_Machine Calf_Raise_On_A_Dumbbell Calf_Raises_-_With_Bands
Chair_Lower_Back_Stretch Chair_Squat Chest_Stretch_on_Stability_Ball Clean_and_Press
Close-Grip_EZ-Bar_Press Concentration_Curls Cross_Body_Hammer_Curl Crunches Cuban_Press
Decline_Close-Grip_Bench_To_Skull_Crusher Decline_Oblique_Crunch Decline_Smith_Press
Dip_Machine Drag_Curl Dumbbell_One-Arm_Triceps_Extension Dumbbell_Shoulder_Press
Dumbbell_Step_Ups Dumbbell_Tricep_Extension_-Pronated_Grip Dynamic_Chest_Stretch
EZ-Bar_Skullcrusher Elevated_Cable_Rows Exercise_Ball_Crunch Exercise_Ball_Pull-In
External_Rotation External_Rotation_with_Cable Farmers_Walk Flat_Bench_Cable_Flyes
Flexor_Incline_Dumbbell_Curls Freehand_Jump_Squat Front_Incline_Dumbbell_Raise
Front_Raise_And_Pullover Front_Squat_Clean_Grip Front_Squats_With_Two_Kettlebells
Front_Two-Dumbbell_Raise Full_Range-Of-Motion_Lat_Pulldown Goblet_Squat Gorilla_Chin_Crunch
Hack_Squat Hammer_Curls Hammer_Grip_Incline_DB_Bench_Press Handstand_Push-Ups
Hip_Extension_with_Bands Hug_A_Ball Hug_Knees_To_Chest Hyperextensions_Back_Extensions
Incline_Barbell_Triceps_Extension Incline_Cable_Chest_Press Incline_Cable_Flye
Incline_Dumbbell_Bench_With_Palms_Facing_In Incline_Dumbbell_Flyes_-_With_A_Twist
Incline_Dumbbell_Press Incline_Hammer_Curls Incline_Inner_Biceps_Curl
Incline_Push-Up_Medium Iron_Cross Iron_Crosses_stretch Isometric_Chest_Squeezes JM_Press
Jefferson_Squats Knee_Circles Kneeling_High_Pulley_Row
Kneeling_Single-Arm_High_Pulley_Row Landmine_180s Leg_Extensions Leg_Press
Leverage_Iso_Row Low_Cable_Crossover Lunge_Pass_Through Lunge_Sprint Lying_Cable_Curl
Lying_Cambered_Barbell_Row Lying_Close-Grip_Bar_Curl_On_High_Pulley
Lying_Close-Grip_Barbell_Triceps_Extension_Behind_The_Head
Lying_Close-Grip_Barbell_Triceps_Press_To_Chin Lying_Glute Lying_High_Bench_Barbell_Curl
Lying_Leg_Curls Lying_Machine_Squat Lying_One-Arm_Lateral_Raise Lying_Prone_Quadriceps
Lying_Rear_Delt_Raise Lying_T-Bar_Row Lying_Triceps_Press Machine_Bench_Press
Machine_Bicep_Curl Machine_Preacher_Curls Machine_Shoulder_Military_Press
Machine_Triceps_Extension Mixed_Grip_Chin Narrow_Stance_Squats Neck_Press
On_Your_Side_Quad_Stretch One-Arm_Dumbbell_Row One-Arm_Flat_Bench_Dumbbell_Flye
One-Arm_High-Pulley_Cable_Side_Bends One-Arm_Incline_Lateral_Raise One-Arm_Side_Deadlift
One-Arm_Side_Laterals One-Legged_Cable_Kickback One_Arm_Floor_Press One_Arm_Lat_Pulldown
One_Arm_Pronated_Dumbbell_Triceps_Extension
One_Arm_Supinated_Dumbbell_Triceps_Extension Overhead_Triceps
Palms-Down_Dumbbell_Wrist_Curl_Over_A_Bench Palms-Down_Wrist_Curl_Over_A_Bench
Palms-Up_Dumbbell_Wrist_Curl_Over_A_Bench Parallel_Bar_Dip Plyo_Kettlebell_Pushups
Preacher_Hammer_Dumbbell_Curl Press_Sit-Up Pull_Through Pullups Push-Up_Wide
Push-Ups_-_Close_Triceps_Position Push-Ups_With_Feet_Elevated Pushups
Pushups_Close_and_Wide_Hand_Positions Pyramid Rack_Pulls Reverse_Flyes
Reverse_Flyes_With_External_Rotation Reverse_Grip_Bent-Over_Rows
Reverse_Grip_Triceps_Pushdown Reverse_Hyperextension Reverse_Machine_Flyes
Reverse_Triceps_Bench_Press Rocking_Standing_Calf_Raise Rocky_Pull-Ups_Pulldowns
Romanian_Deadlift Rope_Crunch Rope_Straight-Arm_Pulldown Runners_Stretch
Seated_Barbell_Military_Press Seated_Bent-Over_One-Arm_Dumbbell_Triceps_Extension
Seated_Bent-Over_Two-Arm_Dumbbell_Triceps_Extension Seated_Cable_Shoulder_Press
Seated_Calf_Raise Seated_Calf_Stretch Seated_Dumbbell_Palms-Down_Wrist_Curl
Seated_Dumbbell_Press Seated_Flat_Bench_Leg_Pull-In Seated_Glute Seated_Good_Mornings
Seated_Leg_Curl Seated_One-Arm_Dumbbell_Palms-Down_Wrist_Curl
Seated_One-Arm_Dumbbell_Palms-Up_Wrist_Curl Seated_One-arm_Cable_Pulley_Rows
Seated_Palm-Up_Barbell_Wrist_Curl Seated_Palms-Down_Barbell_Wrist_Curl
Seated_Side_Lateral_Raise Seated_Triceps_Press
Seated_Two-Arm_Palms-Up_Low-Pulley_Wrist_Curl See-Saw_Press_Alternating_Side_Press
Side_Lateral_Raise Side_Laterals_to_Front_Raise Side_Wrist_Pull Single_Dumbbell_Raise
Smith_Machine_Behind_the_Back_Shrug Smith_Machine_Decline_Press
Smith_Machine_Overhead_Shoulder_Press Speed_Squats Spider_Curl Split_Squat_with_Dumbbells
Standing_Alternating_Dumbbell_Press Standing_Barbell_Press_Behind_Neck
Standing_Biceps_Cable_Curl Standing_Bradford_Press Standing_Calf_Raises
Standing_Concentration_Curl Standing_Dumbbell_Press
Standing_Dumbbell_Straight-Arm_Front_Delt_Raise_Above_Head
Standing_Dumbbell_Upright_Row Standing_Gastrocnemius_Calf_Stretch
Standing_Hamstring_and_Calf_Stretch Standing_Inner-Biceps_Curl Standing_Leg_Curl
Standing_Low-Pulley_Deltoid_Raise Standing_Low-Pulley_One-Arm_Triceps_Extension
Standing_Olympic_Plate_Hand_Squeeze Standing_One-Arm_Cable_Curl
Standing_One-Arm_Dumbbell_Triceps_Extension
Standing_Palms-Up_Barbell_Behind_The_Back_Wrist_Curl Standing_Rope_Crunch
Standing_Towel_Triceps_Extension Stiff-Legged_Barbell_Deadlift
Stiff-Legged_Dumbbell_Deadlift Straight-Arm_Pulldown Straight_Bar_Bench_Mid_Rows
Suspended_Fallout Svend_Press T-Bar_Row_with_Handle Tate_Press Thigh_Abductor
Thigh_Adductor Tricep_Dumbbell_Kickback Triceps_Overhead_Extension_with_Rope
Triceps_Pushdown Triceps_Pushdown_-_Rope_Attachment Triceps_Pushdown_-_V-Bar_Attachment
Two-Arm_Dumbbell_Preacher_Curl Two-Arm_Kettlebell_Jerk V-Bar_Pulldown
Weighted_Ball_Hyperextension Weighted_Ball_Side_Bend Weighted_Jump_Squat
Weighted_Pull_Ups Weighted_Sit-Ups_-_With_Bands Wide-Grip_Barbell_Bench_Press
Wide-Grip_Decline_Barbell_Bench_Press Wide-Grip_Pulldown_Behind_The_Neck
Wide_Stance_Barbell_Squat Worlds_Greatest_Stretch Wrist_Roller Zercher_Squats
Zottman_Curl Zottman_Preacher_Curl
All_Fours_Quad_Stretch
""".split())

# ------------------------------------------------ katalogorako eremu-mapak

PRIMARY_BODY_PART = {
    "abdominals": "waist", "abductors": "upper legs", "adductors": "upper legs",
    "glutes": "upper legs", "hamstrings": "upper legs", "quadriceps": "upper legs",
    "calves": "lower legs", "chest": "chest", "biceps": "upper arms",
    "triceps": "upper arms", "forearms": "lower arms", "lats": "back",
    "middle back": "back", "lower back": "back", "traps": "back", "neck": "neck",
    "shoulders": "shoulders",
}
TARGET_MAP = {
    "abdominals": "abs", "abductors": "abductors", "adductors": "adductors",
    "biceps": "biceps", "calves": "calves", "chest": "pectorals",
    "forearms": "forearms", "glutes": "glutes", "hamstrings": "hamstrings",
    "lats": "lats", "lower back": "spine", "middle back": "upper back",
    "neck": "levator scapulae", "quadriceps": "quads", "shoulders": "delts",
    "traps": "traps", "triceps": "triceps",
}
MUSCLE_GROUP_MAP = {
    "abdominals": "abdominals", "abductors": "abductors", "adductors": "adductors",
    "biceps": "biceps", "calves": "calves", "chest": "chest",
    "forearms": "forearms", "glutes": "glutes", "hamstrings": "hamstrings",
    "lats": "lats", "lower back": "lower back", "middle back": "upper back",
    "neck": "neck", "quadriceps": "quadriceps", "shoulders": "shoulders",
    "traps": "trapezius", "triceps": "triceps",
}
EQUIPMENT_MAP = {
    "body only": "body weight", "barbell": "barbell", "dumbbell": "dumbbell",
    "cable": "cable", "machine": "leverage machine", "kettlebells": "kettlebell",
    "bands": "band", "medicine ball": "medicine ball",
    "exercise ball": "stability ball", "e-z curl bar": "ez barbell",
    "foam roll": "roller",
}
FREE_ATTRIBUTION = "free-exercise-db (yuhonas) — https://github.com/yuhonas/free-exercise-db"

BASE_MUSCLE_MAP = {
    "abdominals": ["abs"], "abductors": ["gluteal"], "adductors": ["adductors"],
    "biceps": ["biceps"], "calves": ["calves"], "chest": ["chest"],
    "forearms": ["forearm"], "glutes": ["gluteal"], "hamstrings": ["hamstring"],
    "lats": ["upper-back"], "lower back": ["lower-back"], "middle back": ["upper-back"],
    "neck": ["neck"], "quadriceps": ["quadriceps"], "shoulders": ["deltoids"],
    "traps": ["trapezius"], "triceps": ["triceps"],
}
ROLE_RANK = {"PRIMARY": 0, "SECONDARY": 1, "STABILIZER": 2}


def map_equipment(item: dict[str, Any]) -> str:
    equipment = str(item.get("equipment") or "body only")
    if equipment != "other":
        if equipment == "machine":
            name = str(item.get("name", "")).lower()
            if name in ("fan bike", "recumbent bike"):
                return "stationary bike"
            return "leverage machine"
        return EQUIPMENT_MAP.get(equipment, "body weight")
    name = str(item.get("name", "")).lower()
    if "sledgehammer" in name:
        return "hammer"
    if "band" in name:
        return "band"
    if "sled" in name or "prowler" in name:
        return "sled machine"
    if "rope" in name:
        return "rope"
    if "tire" in name:
        return "tire"
    weighted_hints = (
        "atlas", "axle", "keg", "sandbag", "log lift", "yoke", "circus", "conan",
        "rickshaw", "power stairs", "crucifix", "drag", "car deadlift", "plate",
        "weighted", "svend", "ab roller", "wheel", "trap bar", "chain", "harness",
    )
    if any(token in name for token in weighted_hints):
        return "weighted"
    return "body weight"


def map_body_part(item: dict[str, Any]) -> str:
    if item.get("category") == "cardio":
        return "cardio"
    primaries = item.get("primaryMuscles") or []
    for muscle in primaries:
        if muscle in PRIMARY_BODY_PART:
            return PRIMARY_BODY_PART[muscle]
    return "waist"


def map_target(item: dict[str, Any]) -> str:
    if item.get("category") == "cardio":
        return "cardiovascular system"
    primaries = item.get("primaryMuscles") or []
    for muscle in primaries:
        if muscle in TARGET_MAP:
            return TARGET_MAP[muscle]
    return "abs"


def map_secondary(item: dict[str, Any]) -> list[str]:
    result = []
    for muscle in item.get("secondaryMuscles") or []:
        mapped = MUSCLE_GROUP_MAP.get(muscle)
        if mapped and mapped not in result:
            result.append(mapped)
    return result


def map_muscle_group(item: dict[str, Any]) -> str:
    for muscle in item.get("secondaryMuscles") or []:
        if muscle in MUSCLE_GROUP_MAP:
            return MUSCLE_GROUP_MAP[muscle]
    for muscle in item.get("primaryMuscles") or []:
        if muscle in MUSCLE_GROUP_MAP:
            return MUSCLE_GROUP_MAP[muscle]
    return "abdominals"


# ------------------------------------------------------------ muskulu-eredua

COARSE_PARENT: dict[str, str] = {}
SUBPART_GROUPS = {
    "chest": ["upper-chest", "lower-chest"],
    "abs": ["upper-abs", "lower-abs"],
    "quadriceps": ["central-quad", "inner-quad", "outer-quad"],
    "deltoids": ["front-deltoid", "lateral-deltoid", "rear-deltoid"],
    "trapezius": ["upper-trapezius", "middle-trapezius", "lower-trapezius"],
    "calves": ["gastrocnemius", "soleus"],
    "biceps": ["biceps-long-head", "biceps-short-head", "brachialis", "coracobrachialis"],
    "triceps": ["triceps-long-head", "triceps-lateral-head", "triceps-medial-head"],
    "forearm": ["forearm-anterior", "forearm-posterior", "forearm-lateral"],
    "hamstring": ["semitendinosus", "semimembranosus", "biceps-femoris-long-head", "biceps-femoris-short-head"],
    "gluteal": ["gluteus-maximus", "gluteus-medius", "gluteus-minimus"],
    "upper-back": ["latissimus-dorsi", "teres-major", "teres-minor", "infraspinatus"],
    "rhomboids": ["rhomboid-major", "rhomboid-minor"],
    "lower-back": ["erector-spinae", "quadratus-lumborum", "multifidus", "psoas-major"],
}
for _group, _parts in SUBPART_GROUPS.items():
    for _part in _parts:
        COARSE_PARENT[_part] = _group


def has(name: str, *tokens: str) -> bool:
    return any(token in name for token in tokens)


def expand_parts(coarse: str, name: str) -> dict[str, float]:
    lower = name.lower()
    if coarse in DISTRIBUTIONS:
        return dict(DISTRIBUTIONS[coarse](split_normalize(name)))
    if coarse == "chest":
        if has(lower, "decline"):
            upper, lower_w = 0.28, 0.72
        elif has(lower, "incline"):
            upper, lower_w = 0.72, 0.28
        elif has(lower, "fly", "crossover", "cross over"):
            upper, lower_w = 0.42, 0.58
        elif has(lower, "push-up", "push up", "pushup", "dip"):
            upper, lower_w = 0.38, 0.62
        else:
            upper, lower_w = 0.35, 0.65
        return {"upper-chest": upper, "lower-chest": lower_w}
    if coarse == "deltoids":
        if has(lower, "rear", "reverse fly", "face pull", "posterior") or (
            has(lower, "reverse") and not has(lower, "bench", "press", "grip", "incline", "decline")
        ):
            return {"front-deltoid": 0.10, "lateral-deltoid": 0.15, "rear-deltoid": 0.75}
        if has(lower, "lateral raise", "side raise", "side lateral", "scaption", "abduction"):
            return {"front-deltoid": 0.15, "lateral-deltoid": 0.75, "rear-deltoid": 0.10}
        if has(lower, "front raise", "front delt"):
            return {"front-deltoid": 0.75, "lateral-deltoid": 0.20, "rear-deltoid": 0.05}
        if has(lower, "upright row"):
            return {"front-deltoid": 0.30, "lateral-deltoid": 0.55, "rear-deltoid": 0.15}
        if has(lower, "overhead", "military press", "shoulder press", "push press",
               "behind head", "behind neck", "bradford", "arnold", "handstand", "pike"):
            return {"front-deltoid": 0.45, "lateral-deltoid": 0.47, "rear-deltoid": 0.08}
        if has(lower, "row", "pulldown", "pull-up", "pullup", "chin-up", "chinup"):
            return {"front-deltoid": 0.15, "lateral-deltoid": 0.25, "rear-deltoid": 0.60}
        if has(lower, "bench", "chest press", "push-up", "push up", "pushup", "dip", "floor press"):
            return {"front-deltoid": 0.65, "lateral-deltoid": 0.25, "rear-deltoid": 0.10}
        return {"front-deltoid": 0.40, "lateral-deltoid": 0.40, "rear-deltoid": 0.20}
    if coarse == "quadriceps":
        return {"central-quad": 0.45, "inner-quad": 0.25, "outer-quad": 0.30}
    if coarse == "abs":
        if has(lower, "reverse crunch", "leg raise", "knee raise", "leg tuck", "hanging"):
            return {"upper-abs": 0.35, "lower-abs": 0.65}
        return {"upper-abs": 0.55, "lower-abs": 0.45}
    if coarse == "calves":
        if has(lower, "seated"):
            return {"gastrocnemius": 0.40, "soleus": 0.60}
        return {"gastrocnemius": 0.65, "soleus": 0.35}
    if coarse == "trapezius":
        if has(lower, "shrug"):
            return {"upper-trapezius": 0.75, "middle-trapezius": 0.18, "lower-trapezius": 0.07}
        if has(lower, "row", "pulldown", "pull-up", "pullup", "chin-up", "chinup"):
            return {"upper-trapezius": 0.25, "middle-trapezius": 0.40, "lower-trapezius": 0.35}
        if has(lower, "overhead", "press", "raise"):
            return {"upper-trapezius": 0.55, "middle-trapezius": 0.30, "lower-trapezius": 0.15}
        return {"upper-trapezius": 0.40, "middle-trapezius": 0.35, "lower-trapezius": 0.25}
    return {coarse: 1.0}


def _add_part(role_map: dict[str, str], scores: dict[str, float], mid: str, role: str, score: float = 0.5) -> None:
    if mid not in ALLOWED_MUSCLE_IDS:
        return
    old = role_map.get(mid)
    if old is None or ROLE_RANK[role] < ROLE_RANK[old]:
        role_map[mid] = role
        scores[mid] = score
    elif role_map[mid] == role:
        scores[mid] = max(scores.get(mid, 0.0), score)


def _expand_parent(role_map: dict[str, str], scores: dict[str, float], coarse: str, parent_role: str, name: str) -> None:
    if coarse == "adductors":
        _add_part(role_map, scores, "adductors", parent_role, 1.0)
        gracilis_role = "SECONDARY" if parent_role == "PRIMARY" else "STABILIZER"
        _add_part(role_map, scores, "gracilis", gracilis_role, 0.35)
        return
    if coarse == "neck":
        _add_part(role_map, scores, "neck", parent_role, 1.0)
        _add_part(role_map, scores, "upper-trapezius", "SECONDARY" if parent_role == "PRIMARY" else "STABILIZER", 0.35)
        _add_part(role_map, scores, "levator-scapulae", "STABILIZER", 0.15)
        return
    weights = expand_parts(coarse, name)
    items = sorted(weights.items(), key=lambda pair: (-pair[1], pair[0]))
    if len(items) == 1:
        _add_part(role_map, scores, items[0][0], parent_role, items[0][1])
        return
    top = items[0][1]
    for index, (part, weight) in enumerate(items):
        ratio = weight / top
        if parent_role == "PRIMARY":
            if ratio >= 0.50 and index < 4:
                role = "PRIMARY"
            elif ratio >= 0.35:
                role = "SECONDARY"
            else:
                role = "STABILIZER"
        elif parent_role == "SECONDARY":
            role = "SECONDARY" if ratio >= 0.55 else "STABILIZER"
        else:
            role = "STABILIZER"
        _add_part(role_map, scores, part, role, weight)


def _normalize_muscles(role_map: dict[str, str], scores: dict[str, float]) -> list[dict[str, Any]]:
    result: dict[str, dict[str, Any]] = {}

    def coarse(mid: str) -> str:
        return COARSE_PARENT.get(mid, mid)

    for role in ("PRIMARY", "SECONDARY", "STABILIZER"):
        entries = [(mid, scores.get(mid, 0.5)) for mid, current in role_map.items() if current == role]
        if not entries:
            continue
        groups: dict[str, list[tuple[str, float]]] = {}
        for mid, weight in entries:
            groups.setdefault(coarse(mid), []).append((mid, weight))
        ordered = sorted(groups.items(), key=lambda pair: (-max(w for _, w in pair[1]), pair[0]))
        for group_index, (_group, items) in enumerate(ordered):
            items = sorted(items, key=lambda pair: (-pair[1], pair[0]))
            count = len(items)
            if role == "PRIMARY":
                starts = [1.0, 0.95, 0.90, 0.85, 0.80, 0.75, 0.70]
                start = starts[min(group_index, len(starts) - 1)]
                if group_index > 0 and start >= 1.0:
                    start = 1.0 - 0.05 * min(group_index, 5)
                start = max(start, 0.70 + 0.05 * (count - 1))
                start = min(start, 1.0)
                if group_index == 0:
                    start = 1.0
                if start - 0.05 * (count - 1) < 0.70:
                    start = min(1.0, 0.70 + 0.05 * (count - 1))
                values = [round(start - 0.05 * i, 2) for i in range(count)]
                if group_index == 0:
                    values[0] = 1.0
            elif role == "SECONDARY":
                starts = [0.60, 0.55, 0.50, 0.45, 0.40, 0.35, 0.30]
                start = starts[min(group_index, len(starts) - 1)]
                start = max(start, 0.30 + 0.05 * (count - 1))
                start = min(start, 0.65)
                values = [round(start - 0.05 * i, 2) for i in range(count)]
            else:
                starts = [0.25, 0.20, 0.15, 0.10]
                start = starts[min(group_index, len(starts) - 1)]
                start = max(start, 0.10 + 0.05 * (count - 1))
                start = min(start, 0.30)
                values = [round(start - 0.05 * i, 2) for i in range(count)]
            for (mid, _weight), coefficient in zip(items, values):
                result[mid] = {"muscleId": mid, "role": role, "coefficient": coefficient}
    return canonicalize_muscles(list(result.values()))


def build_muscles(item: dict[str, Any]) -> list[dict[str, Any]]:
    name = str(item.get("name", ""))
    lower = name.lower()
    category = item.get("category")
    is_stretch = category == "stretching"
    is_cardio = category == "cardio"
    is_force = not is_stretch and not is_cardio
    primary_raw = list(item.get("primaryMuscles") or [])
    secondary_raw = list(item.get("secondaryMuscles") or [])
    external_rotation = "external rotation" in lower and not is_stretch
    internal_rotation = "internal rotation" in lower and not is_stretch
    base_roles: dict[str, str] = {}
    for muscle in primary_raw:
        for base in BASE_MUSCLE_MAP.get(muscle, []):
            if base not in base_roles or ROLE_RANK["PRIMARY"] < ROLE_RANK[base_roles[base]]:
                base_roles[base] = "PRIMARY"
    for muscle in secondary_raw:
        for base in BASE_MUSCLE_MAP.get(muscle, []):
            base_roles.setdefault(base, "SECONDARY")
    if external_rotation or internal_rotation:
        base_roles["deltoids"] = "SECONDARY"
        base_roles["rotator-cuff"] = "PRIMARY"
    role_map: dict[str, str] = {}
    scores: dict[str, float] = {}
    for coarse, role in base_roles.items():
        _expand_parent(role_map, scores, coarse, role, name)
    if external_rotation:
        _add_part(role_map, scores, "infraspinatus", "PRIMARY", 1.0)
        _add_part(role_map, scores, "teres-minor", "PRIMARY", 0.9)
        _add_part(role_map, scores, "rotator-cuff", "PRIMARY", 0.85)
    if internal_rotation:
        _add_part(role_map, scores, "rotator-cuff", "PRIMARY", 1.0)
    if not is_stretch and any(
        part in role_map for part in ("latissimus-dorsi", "teres-major", "teres-minor", "rotator-cuff")
    ):
        _add_part(role_map, scores, "infraspinatus", "STABILIZER", 0.20)
    if not is_stretch and any(
        key in lower for key in ("row", "pulldown", "pull down", "pullup", "pull-up", "chin-up", "chinup")
    ) or "middle back" in primary_raw or "middle back" in secondary_raw:
        _add_part(role_map, scores, "rhomboid-major", "SECONDARY", 0.45)
        _add_part(role_map, scores, "rhomboid-minor", "SECONDARY", 0.35)
    if "abs" in base_roles or "abdominals" in primary_raw or "abdominals" in secondary_raw:
        _add_part(role_map, scores, "transverse-abdominis", "STABILIZER", 0.20)
        if any(key in lower for key in ("leg raise", "knee raise", "sit-up", "sit up", "leg tuck", "hanging", "mountain climber")):
            _add_part(role_map, scores, "hip-flexors", "SECONDARY" if not is_stretch else "STABILIZER", 0.40)
    if any(key in lower for key in ("push-up", "push up", "pushup", "press", "plank", "crunch", "rollout", "fly", "crossover", "dip")):
        _add_part(role_map, scores, "serratus", "STABILIZER", 0.15)
    if is_force:
        if any(key in lower for key in ("deadlift", "squat", "lunge", "leg press", "step up", "step-up")):
            _add_part(role_map, scores, "tensor-fasciae-latae", "SECONDARY", 0.40)
        if "deadlift" in lower or "squat" in lower:
            _add_part(role_map, scores, "hip-flexors", "SECONDARY", 0.45)
    if "tibialis" in lower:
        _add_part(role_map, scores, "tibialis", "PRIMARY" if is_stretch else "SECONDARY", 0.5)
    if not any(role == "PRIMARY" for role in role_map.values()):
        fallback = None
        for muscle in primary_raw:
            for base in BASE_MUSCLE_MAP.get(muscle, []):
                weights = expand_parts(base, name)
                fallback = sorted(weights.items(), key=lambda pair: -pair[1])[0][0]
                break
            if fallback:
                break
        if fallback is None:
            fallback = "upper-abs" if "abs" in lower else "central-quad"
        _add_part(role_map, scores, fallback, "PRIMARY", 1.0)
    return _normalize_muscles(role_map, scores)


# --------------------------------------------------------------- itzulpenak

def load_json(path: Path, default: Any) -> Any:
    if not path.exists():
        return default
    return json.loads(path.read_text(encoding="utf-8"))


def save_json(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")
    tmp.replace(path)


def chunk_texts(items: list[tuple[str, str]], max_chars: int = 4000, max_items: int = 20) -> list[list[tuple[str, str]]]:
    batches: list[list[tuple[str, str]]] = []
    current: list[tuple[str, str]] = []
    chars = 0
    for key, text in items:
        cost = len(text.encode("utf-8")) + 12
        if current and (len(current) >= max_items or chars + cost > max_chars):
            batches.append(current)
            current = []
            chars = 0
        current.append((key, text))
        chars += cost
    if current:
        batches.append(current)
    return batches


def translate_pairs(pairs: list[tuple[str, str]], sl: str, tl: str, workers: int = 3) -> dict[str, str]:
    if not pairs:
        return {}
    batches = chunk_texts(pairs)
    result: dict[str, str] = {}
    done = 0
    with ThreadPoolExecutor(max_workers=workers) as executor:
        futures = {
            executor.submit(translate_batch, [text for _, text in batch], sl, tl): batch
            for batch in batches
        }
        for future in as_completed(futures):
            batch = futures[future]
            try:
                translated = future.result()
            except Exception as error:  # noqa: BLE001
                print(f"  itzulpen-lotea huts egin du ({len(batch)}): {error}", flush=True)
                translated = []
                for _key, text in batch:
                    try:
                        translated.append(translate_batch([text], sl, tl)[0])
                    except Exception:  # noqa: BLE001
                        translated.append(text)
            for (key, _source), value in zip(batch, translated):
                result[key] = value
            done += len(batch)
            if done % 200 < len(batch) or done == len(pairs):
                print(f"  {sl}->{tl}: {done}/{len(pairs)}", flush=True)
    return result


def ensure_translations(
    new_items: list[tuple[str, dict[str, Any]]],
    translations_dir: Path,
    *,
    translate: bool = True,
    workers: int = 3,
) -> None:
    names_es_path = translations_dir / "exercise_names_es.json"
    names_eu_path = translations_dir / "exercise_names_eu.json"
    names_en_path = translations_dir / "exercise_names_en.json"
    instr_es_path = translations_dir / "exercise_instructions_es.json"
    instr_eu_path = translations_dir / "exercise_instructions_eu.json"
    instr_en_path = translations_dir / "exercise_instructions_en.json"
    names_es = load_json(names_es_path, {})
    names_eu = load_json(names_eu_path, {})
    names_en = load_json(names_en_path, {})
    instr_es = load_json(instr_es_path, {})
    instr_eu = load_json(instr_eu_path, {})
    instr_en = load_json(instr_en_path, {})

    side_jackknife_steps = [
        "Lie on your side with your legs straight and your lower arm flat on the floor.",
        "Place your upper hand behind your head and keep your body in a straight line.",
        "Engage your abs and lift your upper torso and legs toward each other.",
        "Pause briefly, then lower back down with control.",
        "Repeat for the desired number of repetitions, then switch sides.",
    ]

    # Ingelesa: free-exercise-db datu-baseko izena eta pausoak.
    for exercise_id, item in new_items:
        if exercise_id not in names_en or not names_en[exercise_id]:
            names_en[exercise_id] = str(item.get("name", assignment_name(item)))
        steps = [str(step).strip() for step in (item.get("instructions") or []) if str(step).strip()]
        source = "DATASET"
        if not steps:
            steps = list(side_jackknife_steps)
            source = "MACHINE_ASSISTED"
        if exercise_id not in instr_en or not instr_en[exercise_id].get("steps"):
            instr_en[exercise_id] = {
                "instructions": " ".join(steps),
                "steps": steps,
                "source": source,
            }

    # Gaztelania: izenak eta pausoak ingelesetik.
    pending_names_es: list[tuple[str, str]] = []
    for exercise_id, item in new_items:
        if exercise_id not in names_es or not names_es[exercise_id]:
            pending_names_es.append((f"name:{exercise_id}", names_en[exercise_id]))
    if translate and pending_names_es:
        translated = translate_pairs(pending_names_es, "en", "es", workers)
        for key, value in translated.items():
            names_es[key.split(":", 1)[1]] = value
    else:
        for key, value in pending_names_es:
            names_es[key.split(":", 1)[1]] = value

    pending_steps_es: list[tuple[str, str]] = []
    for exercise_id, _item in new_items:
        if exercise_id not in instr_es or not instr_es[exercise_id].get("steps"):
            for index, step in enumerate(instr_en[exercise_id]["steps"]):
                pending_steps_es.append((f"{exercise_id}#{index}", step))
    if translate and pending_steps_es:
        translated = translate_pairs(pending_steps_es, "en", "es", workers)
    else:
        translated = {key: value for key, value in pending_steps_es}
    for exercise_id, _item in new_items:
        if exercise_id not in instr_es or not instr_es[exercise_id].get("steps"):
            steps = [translated.get(f"{exercise_id}#{i}", step) for i, step in enumerate(instr_en[exercise_id]["steps"])]
            instr_es[exercise_id] = {
                "instructions": " ".join(steps),
                "steps": steps,
                "source": "MACHINE_ASSISTED" if translate else "FALLBACK",
            }

    # Euskara: gaztelaniatik.
    pending_names_eu: list[tuple[str, str]] = []
    for exercise_id, _item in new_items:
        if exercise_id not in names_eu or not names_eu[exercise_id]:
            pending_names_eu.append((f"name:{exercise_id}", names_es.get(exercise_id, names_en[exercise_id])))
    if translate and pending_names_eu:
        translated = translate_pairs(pending_names_eu, "es", "eu", workers)
        for key, value in translated.items():
            names_eu[key.split(":", 1)[1]] = value
    else:
        for key, value in pending_names_eu:
            names_eu[key.split(":", 1)[1]] = value

    pending_steps_eu: list[tuple[str, str]] = []
    for exercise_id, _item in new_items:
        if exercise_id not in instr_eu or not instr_eu[exercise_id].get("steps"):
            for index, step in enumerate(instr_es[exercise_id]["steps"]):
                pending_steps_eu.append((f"{exercise_id}#{index}", step))
    if translate and pending_steps_eu:
        translated = translate_pairs(pending_steps_eu, "es", "eu", workers)
    else:
        translated = {key: value for key, value in pending_steps_eu}
    for exercise_id, _item in new_items:
        if exercise_id not in instr_eu or not instr_eu[exercise_id].get("steps"):
            steps = [translated.get(f"{exercise_id}#{i}", step) for i, step in enumerate(instr_es[exercise_id]["steps"])]
            instr_eu[exercise_id] = {
                "instructions": " ".join(steps),
                "steps": steps,
                "source": "MACHINE_ASSISTED" if translate else "FALLBACK",
            }

    save_json(names_es_path, names_es)
    save_json(names_eu_path, names_eu)
    save_json(names_en_path, names_en)
    save_json(instr_es_path, instr_es)
    save_json(instr_eu_path, instr_eu)
    save_json(instr_en_path, instr_en)


def assignment_name(item: dict[str, Any]) -> str:
    return str(item.get("name", item.get("id", "")))


# ------------------------------------------------------------------- media

def probe_dimensions(path: Path) -> tuple[int, int]:
    info = subprocess.check_output([
        "ffprobe", "-v", "error", "-select_streams", "v:0",
        "-show_entries", "stream=width,height", "-of", "csv=p=0", str(path),
    ], text=True).strip()
    width, height = info.split(",")[:2]
    return int(width), int(height)


def target_dimensions(width: int, height: int, max_side: int = 360) -> tuple[int, int]:
    """Proporzio originala gordetzen du, alde luzeena 360 px izan arte."""
    if width >= height:
        out_w = max_side
        out_h = max(2, int(round(max_side * height / width / 2)) * 2)
    else:
        out_h = max_side
        out_w = max(2, int(round(max_side * width / height / 2)) * 2)
    return out_w, out_h


def thumbnail_dimensions(width: int, height: int) -> tuple[int, int]:
    return max(2, int(round(width / 2 / 2)) * 2), max(2, int(round(height / 2 / 2)) * 2)


def decode_resized(path: Path, width: int, height: int) -> np.ndarray:
    raw = subprocess.check_output([
        "ffmpeg", "-v", "error", "-i", str(path),
        "-vf", f"scale={width}:{height}:flags=lanczos",
        "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-",
    ])
    return np.frombuffer(raw, dtype=np.uint8).reshape(height, width, 3)


def blend_frames(a: np.ndarray, b: np.ndarray, t: float) -> np.ndarray:
    return np.clip(a.astype(np.float32) * (1.0 - t) + b.astype(np.float32) * t, 0, 255).astype(np.uint8)


def zoom_frame(image: np.ndarray, factor: float) -> np.ndarray:
    """Escala ligeramente alrededor del centro (para pares de imágenes idénticos)."""
    if abs(factor - 1.0) < 1e-6:
        return image
    height, width = image.shape[:2]
    y_coords = np.clip((np.arange(height, dtype=np.float32) - (height - 1) / 2.0) / factor + (height - 1) / 2.0, 0, height - 1)
    x_coords = np.clip((np.arange(width, dtype=np.float32) - (width - 1) / 2.0) / factor + (width - 1) / 2.0, 0, width - 1)
    x0 = np.floor(x_coords).astype(np.int32)
    x1 = np.minimum(x0 + 1, width - 1)
    wx = (x_coords - x0).astype(np.float32)[None, :, None]
    y0 = np.floor(y_coords).astype(np.int32)
    y1 = np.minimum(y0 + 1, height - 1)
    wy = (y_coords - y0).astype(np.float32)[:, None, None]
    top = image[y0[:, None], x0[None, :], :].astype(np.float32) * (1 - wx) + image[y0[:, None], x1[None, :], :].astype(np.float32) * wx
    bottom = image[y1[:, None], x0[None, :], :].astype(np.float32) * (1 - wx) + image[y1[:, None], x1[None, :], :].astype(np.float32) * wx
    out = top * (1 - wy) + bottom * wy
    return np.clip(out, 0, 255).astype(np.uint8)


def convert_media(job: tuple[str, str, str, str]) -> tuple[str, str, int, int]:
    src0_str, src1_str, webp_str, jpg_str = job
    try:
        src0 = Path(src0_str)
        src1 = Path(src1_str)
        webp = Path(webp_str)
        jpg = Path(jpg_str)
        src_width, src_height = probe_dimensions(src0)
        out_w, out_h = target_dimensions(src_width, src_height)
        a = decode_resized(src0, out_w, out_h)
        b = decode_resized(src1, out_w, out_h)
        if np.array_equal(a, b):
            # Brachialis-SMR, seated floor hamstring eta the straddle: bi JPGak berdinak dira;
            # WebP animatua lortzeko zoom arin eta leun bat eransten dugu.
            factors = [1.0, 1.005, 1.010, 1.015, 1.020, 1.025, 1.030, 1.024, 1.018, 1.012, 1.006, 1.002]
            frames = [zoom_frame(a, factor) for factor in factors]
            durations = [1.0] + [0.1] * 5 + [1.0] + [0.1] * 5
        else:
            # Bi poseak argi eta garbi erakusteko pausa luzeak eta trantsizio laburrak
            # (ghosting nabarmena saihesteko).
            frames = [
                a,
                blend_frames(a, b, 0.25), blend_frames(a, b, 0.5), blend_frames(a, b, 0.75),
                b,
                blend_frames(b, a, 0.25), blend_frames(b, a, 0.5), blend_frames(b, a, 0.75),
            ]
            durations = [1.0, 0.05, 0.05, 0.05, 1.0, 0.05, 0.05, 0.05]
        rgba = np.stack([np.dstack([frame, np.full((out_h, out_w), 255, dtype=np.uint8)]) for frame in frames])
        encode_animation(rgba, durations, webp)
        thumb_w, thumb_h = thumbnail_dimensions(out_w, out_h)
        subprocess.check_call([
            "ffmpeg", "-y", "-loglevel", "error", "-i", str(src0),
            "-vf", f"scale={thumb_w}:{thumb_h}:flags=lanczos",
            "-frames:v", "1", "-q:v", "2", str(jpg),
        ])
        return webp_str, "ok", webp.stat().st_size, jpg.stat().st_size
    except Exception as error:  # noqa: BLE001
        return webp_str, f"error:{error}", 0, 0


def make_media_id(free_id: str, used: set[str]) -> str:
    alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    salt = 0
    while True:
        digest = hashlib.sha256(f"{free_id}:{salt}".encode("utf-8")).digest()
        value = int.from_bytes(digest[:8], "big")
        chars = []
        for _ in range(7):
            value, remainder = divmod(value, len(alphabet))
            chars.append(alphabet[remainder])
        candidate = "".join(chars)
        if candidate not in used:
            used.add(candidate)
            return candidate
        salt += 1


# ---------------------------------------------------------------- katalogoa

def find_new_items(free_items: list[dict[str, Any]], catalog_exercises: list[dict[str, Any]]) -> list[dict[str, Any]]:
    existing_tokens = {name_tokens(str(item.get("nameOriginal", ""))) for item in catalog_exercises}
    result = []
    for item in free_items:
        free_id = str(item.get("id", ""))
        if free_id in DUPLICATE_FREE_IDS:
            continue
        # Irudirik gabeko ariketak ez dira gehitzen (ezin dira animazio bihurtu eta baztertu ziren).
        if not item.get("images"):
            continue
        if name_tokens(str(item.get("name", ""))) in existing_tokens:
            continue
        result.append(item)
    return sorted(result, key=lambda item: str(item.get("id", "")).lower())


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", type=Path, default=Path("/tmp/opencode/free-exercise-db"))
    parser.add_argument("--catalog", type=Path, default=Path("app/src/main/assets/catalog/catalog.json"))
    parser.add_argument("--assets", type=Path, default=Path("app/src/main/assets"))
    parser.add_argument("--review", type=Path, default=Path("tools/exercise_muscle_review.json"))
    parser.add_argument("--translations-dir", type=Path, default=Path("tools/translations"))
    parser.add_argument("--workers", type=int, default=max(1, min(12, (os.cpu_count() or 4) - 2)))
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--skip-media", action="store_true")
    parser.add_argument("--skip-translations", action="store_true")
    args = parser.parse_args()

    free_items = [json.loads(path.read_text(encoding="utf-8")) for path in sorted((args.repo / "exercises").glob("*.json"))]
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    existing_exercises = catalog.get("exercises", [])
    new_items = find_new_items(free_items, existing_exercises)
    print(f"free-exercise-db: {len(free_items)} ariketa; berriak: {len(new_items)}; lehendik daudenak/bikoiztuak: {len(free_items) - len(new_items)}")
    if not new_items:
        print("Ez dago ariketa berririk.", flush=True)
        return 0

    max_id = max((int(item["id"]) for item in existing_exercises), default=0)
    used_media = {str(item.get("mediaId")) for item in existing_exercises if item.get("mediaId")}
    pairs: list[tuple[str, dict[str, Any]]] = []
    media_jobs: list[tuple[str, str, str, str]] = []
    media_index: dict[str, tuple[str, str]] = {}
    for index, item in enumerate(new_items, start=1):
        exercise_id = f"{max_id + index:04d}"
        pairs.append((exercise_id, item))
        images = item.get("images") or []
        if images and not args.skip_media:
            media_id = make_media_id(str(item["id"]), used_media)
            stem = f"{exercise_id}-{media_id}"
            src0 = args.repo / "exercises" / str(images[0])
            src1 = args.repo / "exercises" / str(images[1] if len(images) > 1 else images[0])
            webp = args.assets / "exercises" / "videos" / f"{stem}.webp"
            jpg = args.assets / "exercises" / "images" / f"{stem}.jpg"
            media_jobs.append((str(src0), str(src1), str(webp), str(jpg)))
            media_index[exercise_id] = (f"exercises/videos/{stem}.webp", f"exercises/images/{stem}.jpg", media_id)
        elif images:
            # --skip-media: asignar mediaId para que el catálogo sea consistente en pruebas secas
            media_id = make_media_id(str(item["id"]), used_media)
            media_index[exercise_id] = ("", "", media_id)

    muscles_by_id = {}
    for exercise_id, item in pairs:
        muscles = build_muscles(item)
        errors = validate_muscles(muscles, exercise_id, is_cardio=item.get("category") == "cardio")
        if errors:
            raise SystemExit("Muskulu-akatsak:\n" + "\n".join(errors[:20]))
        if item.get("category") not in ("cardio", "stretching") and not any(m["role"] == "PRIMARY" for m in muscles):
            raise SystemExit(f"{exercise_id}: indar-ariketarik PRIMARY gabe")
        muscles_by_id[exercise_id] = muscles
        print(f"  {exercise_id} <- {item['name']} ({item['category']}, {map_body_part(item)}, {map_equipment(item)})")

    if args.dry_run:
        print("Dry-run: ez da ezer idatzi.")
        return 0

    # Itzulpen-fitxategiak eguneratu (sareko itzulpena behar izan daiteke lehen aldian).
    if not args.skip_translations:
        print("Itzulpenak prestatzen...", flush=True)
        ensure_translations(pairs, args.translations_dir, translate=True)
    names_es = load_json(args.translations_dir / "exercise_names_es.json", {})
    names_eu = load_json(args.translations_dir / "exercise_names_eu.json", {})
    names_en = load_json(args.translations_dir / "exercise_names_en.json", {})
    instr_es = load_json(args.translations_dir / "exercise_instructions_es.json", {})
    instr_eu = load_json(args.translations_dir / "exercise_instructions_eu.json", {})
    instr_en = load_json(args.translations_dir / "exercise_instructions_en.json", {})

    # Multimedia.
    if media_jobs and not args.skip_media:
        print(f"Multimedia bihurtzen: {len(media_jobs)} ariketa...", flush=True)
        (args.assets / "exercises" / "videos").mkdir(parents=True, exist_ok=True)
        (args.assets / "exercises" / "images").mkdir(parents=True, exist_ok=True)
        ok = errors = 0
        with ProcessPoolExecutor(max_workers=args.workers) as pool:
            futures = [pool.submit(convert_media, job) for job in media_jobs]
            for index, future in enumerate(as_completed(futures), 1):
                name, status, webp_size, jpg_size = future.result()
                if status == "ok":
                    ok += 1
                else:
                    errors += 1
                    print(f"  ERROR {Path(name).name}: {status}", file=sys.stderr)
                if index % 25 == 0 or index == len(futures):
                    print(f"  {index}/{len(futures)} (ok={ok}, errores={errors})", flush=True)
        if errors:
            return 2

    # Licentzia-fitxategiak.
    licenses_dir = args.assets / "licenses"
    licenses_dir.mkdir(parents=True, exist_ok=True)
    license_source = args.repo / "LICENSE"
    if license_source.exists():
        shutil.copy2(license_source, licenses_dir / "FreeExerciseDB-LICENSE.txt")
    notice_path = licenses_dir / "FreeExerciseDB-NOTICE.md"
    if not notice_path.exists():
        notice_path.write_text(
            "# free-exercise-db Attribution & License\n\n"
            "The additional exercises added to this app come from "
            "[`yuhonas/free-exercise-db`](https://github.com/yuhonas/free-exercise-db).\n\n"
            "- **Exercise data (JSON):** released under **The Unlicense** "
            "(see `FreeExerciseDB-LICENSE.txt`).\n"
            "- **Exercise images:** originally sourced from an upstream project; the "
            "repository README warns that their copyright ownership should not be assumed "
            "to be public domain and asks users to review copyright before commercial or "
            "public-facing use. They are included with attribution to `free-exercise-db`; "
            "verify their rights and obtain any required permission before publicly "
            "distributing this build.\n\n"
            "Attribution shown for the added exercises: "
            "`free-exercise-db (yuhonas) — https://github.com/yuhonas/free-exercise-db`\n",
            encoding="utf-8",
        )

    # Katalogo-arrastoak gehitu.
    new_catalog_entries = []
    for exercise_id, item in pairs:
        body_part = map_body_part(item)
        equipment = map_equipment(item)
        is_cardio = item.get("category") == "cardio"
        is_stretch = item.get("category") == "stretching"
        gif_asset, image_asset, media_id = media_index.get(exercise_id, ("", "", None))
        en_steps = instr_en.get(exercise_id, {}).get("steps") or [str(s).strip() for s in item.get("instructions") or [] if str(s).strip()]
        es_steps = instr_es.get(exercise_id, {}).get("steps") or en_steps
        eu_steps = instr_eu.get(exercise_id, {}).get("steps") or es_steps
        entry = {
            "id": exercise_id,
            "nameOriginal": str(item.get("name", "")).lower(),
            "category": body_part,
            "bodyPart": body_part,
            "equipment": equipment,
            "target": map_target(item),
            "muscleGroup": map_muscle_group(item),
            "secondaryMuscles": map_secondary(item),
            "isCardio": is_cardio,
            "isStretch": is_stretch,
            "imageAsset": image_asset,
            "gifAsset": gif_asset,
            "mediaId": media_id,
            "attribution": FREE_ATTRIBUTION,
            "muscles": muscles_by_id[exercise_id],
            "translations": {
                "es": {
                    "name": names_es.get(exercise_id) or names_en.get(exercise_id) or str(item.get("name", "")),
                    "steps": es_steps,
                    "source": instr_es.get(exercise_id, {}).get("source", "MACHINE_ASSISTED"),
                },
                "eu": {
                    "name": names_eu.get(exercise_id) or names_es.get(exercise_id) or str(item.get("name", "")),
                    "steps": eu_steps,
                    "source": instr_eu.get(exercise_id, {}).get("source", "MACHINE_ASSISTED"),
                },
                "en": {
                    "name": names_en.get(exercise_id) or str(item.get("name", "")),
                    "steps": en_steps,
                    "source": instr_en.get(exercise_id, {}).get("source", "DATASET"),
                },
            },
        }
        new_catalog_entries.append(entry)

    existing_exercises.extend(new_catalog_entries)
    existing_exercises.sort(key=lambda item: int(item["id"]))
    catalog["exercises"] = existing_exercises
    catalog["catalogVersion"] = int(catalog.get("catalogVersion", 1)) + 1
    catalog["generatedAt"] = __import__("datetime").datetime.now(__import__("datetime").timezone.utc).isoformat()
    args.catalog.write_text(json.dumps(catalog, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

    review_payload = json.loads(args.review.read_text(encoding="utf-8"))
    review_payload["exercises"].update(muscles_by_id)
    lines = ["{", '  "reviewVersion": 1,', '  "exercises": {']
    ids = list(review_payload["exercises"])
    for index, exercise_id in enumerate(ids):
        payload = json.dumps(review_payload["exercises"][exercise_id], ensure_ascii=False, separators=(",", ": "))
        comma = "," if index < len(ids) - 1 else ""
        lines.append(f'    "{exercise_id}": {payload}{comma}')
    lines.extend(["  }", "}"])
    args.review.write_text("\n".join(lines) + "\n", encoding="utf-8")

    print(f"Gehituta: {len(new_catalog_entries)} ariketa; guztira: {len(existing_exercises)}; catalogVersion -> {catalog['catalogVersion']}", flush=True)
    print(f"Estiramenduak: {sum(1 for e in existing_exercises if e.get('isStretch'))}; cardio: {sum(1 for e in existing_exercises if e.get('isCardio'))}", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
