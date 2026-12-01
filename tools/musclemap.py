"""Single source of truth for the muscle map artwork.

Every path here is drawn for this project. Nothing is traced from, or derived from, any other
product's artwork or any copyrighted anatomical plate; the figure is a sculpted schematic.

The same definitions produce the preview SVG (for reviewing the style) and the Android
VectorDrawable XML (what the app ships), so the two can never drift.

Canvas: 100 x 240, figure centred on x = 50.
"""

import re

VIEW_W, VIEW_H = 100.0, 240.0


def _mirror_x(path_data):
    """Reflects absolute path coordinates horizontally around x = VIEW_W / 2."""
    tokens = re.findall(r"[A-Za-z]|-?\d+(?:\.\d+)?", path_data)
    out = []
    i = 0
    while i < len(tokens):
        cmd = tokens[i]
        out.append(cmd)
        i += 1
        if cmd in ("Z", "z"):
            continue
        arity = 2 if cmd in ("M", "L") else (4 if cmd == "Q" else 6)
        while i < len(tokens) and not tokens[i].isalpha():
            for p in range(0, arity, 2):
                x = VIEW_W - float(tokens[i + p])
                y = float(tokens[i + p + 1])
                out.append(f"{x:g}")
                out.append(f"{y:g}")
            i += arity
    return " ".join(out)


# --------------------------------------------------------------------------- unified silhouette

# Head meets top of neck cleanly along y = 27.6 with zero corner pinch.
HEAD_PATH = (
    "M50 6.5 "
    "C44.2 6.5 40.6 10.6 40.6 16.6 "
    "C40.6 22.4 44 26.8 50 27.8 "
    "C56 26.8 59.4 22.4 59.4 16.6 "
    "C59.4 10.6 55.8 6.5 50 6.5 Z"
)

# Left half of the athletic body (neck -> traps -> delts -> arms -> torso -> legs -> feet -> pelvis).
_BODY_LEFT = (
    # Jaw base to smooth athletic neck & trapezius slope
    "M50 27.8 "
    "C47.8 27.8 46.2 27.1 45.6 26.7 "
    "C45.8 30.6 44.2 33.4 39.2 35.4 "
    "C33.4 37.6 25.8 39.6 23.2 46.8 "
    # Outer shoulder & upper arm to elbow
    "C21.2 53.2 20.6 63 19 74 "
    # Outer forearm to wrist & relaxed fingers
    "C17.4 83 15 94 13.6 103.5 "
    "C12.4 108.5 11.6 113.8 13.2 116 "
    "C14.8 117.4 16.8 114.6 17.6 108 "
    "L18.6 103 "
    # Inner forearm & upper arm up to armpit
    "C20 94 22.8 83 25 74 "
    "C27 65.8 28.4 59.8 29.2 56.5 "
    # V-taper lats/ribcage to athletic waist & iliac hip
    "C31.4 64.5 34.4 74.5 34.2 84.5 "
    "C34 92 31.8 97.5 31.6 104.5 "
    # Outer thigh sweep, subtle knee contour, sculpted calf & slim ankle
    "C31.4 118.5 32.4 136 34.8 152.5 "
    "C35.8 158.5 33.4 167 34 176.5 "
    "C34.6 187.5 36.8 200 37.6 212 "
    # Clean athletic foot profile (no oversized flare)
    "C37.8 217.5 35 222.8 35.2 226.4 "
    "C35.4 228.8 38.4 229.4 41 228 "
    # Inner foot, ankle, smooth calf taper & inner knee
    "C42 227 42.2 220.5 41.8 212 "
    "C41.6 200 44.2 187 44 174.5 "
    "C43.8 164.5 43.2 158.5 43.4 152.5 "
    # Inner thigh up to pelvic arch
    "C43.8 139.5 46.2 124.5 48 115.8 "
    "C48.6 114.2 49.4 113.8 50 113.8"
)

BODY_LEFT_HALF = _BODY_LEFT + " L50 27.8 Z"
BODY_RIGHT_HALF = _mirror_x(BODY_LEFT_HALF)

SILHOUETTE_PATHS = [HEAD_PATH, BODY_LEFT_HALF, BODY_RIGHT_HALF]
BODY_OUTLINES = [HEAD_PATH, _BODY_LEFT, _mirror_x(_BODY_LEFT)]

FRONT_HINT = [
    # Clavicles + sternal notch
    "M31.5 39.2 C38 40.4 45 41.2 48.8 41.8",
    "M68.5 39.2 C62 40.4 55 41.2 51.2 41.8",
    # Sternum / linea alba
    "M50 43.2 L50 96",
    # Subtle lower chest contours
    "M33.2 64.2 C38.8 66.8 45 66.8 48.8 64.2",
    "M66.8 64.2 C61.2 66.8 55 66.8 51.2 64.2",
    # Kneecap arcs
    "M36.8 153 C38.5 151.6 41.2 151.6 42.4 153",
    "M63.2 153 C61.5 151.6 58.8 151.6 57.6 153",
]

BACK_HINT = [
    # Spine centerline
    "M50 32.5 L50 96",
    # Scapular spines
    "M33.5 44.5 C37 49 41 53.5 42.6 59",
    "M66.5 44.5 C63 49 59 53.5 57.4 59",
    # Gluteal folds
    "M36 109.5 C40.5 112.5 45.5 112.5 48.8 110.2",
    "M64 109.5 C59.5 112.5 54.5 112.5 51.2 110.2",
    # Popliteal knee creases & Achilles cues
    "M36 154 C38.2 155.4 40.6 155.4 42.6 154",
    "M64 154 C61.8 155.4 59.4 155.4 57.4 154",
    "M39.8 193 L39.8 210",
    "M60.2 193 L60.2 210",
]

# --------------------------------------------------------------------------- 38 muscle subgroups

REGIONS = {
    # ---------------------------------------------------------------- chest (front, bilateral)
    "chest.upper": ("front", [
        "M49 42.4 C42 42.4 35.4 43.2 31 45 C30.4 46.8 31 48.6 32.4 49.4 "
        "C37.6 48 43.2 47.4 49 47.4 Z"
    ], True),
    "chest.middle": ("front", [
        "M49 48.4 C43 48.4 36.6 49.2 31.8 50.6 C30.8 53.4 31 56.2 32.4 58.4 "
        "C37.8 59.4 43.4 59.6 49 58.4 Z"
    ], True),
    "chest.lower": ("front", [
        "M48.8 59.4 C43.4 60.4 37.8 60.4 32.8 59.4 C33.6 62.2 35.6 64.6 39.2 65.6 "
        "C43.2 66.4 47.2 65.6 48.8 63.6 Z"
    ], True),

    # ---------------------------------------------------------------- back
    "back.upper_traps": ("back", [
        "M46.2 31.8 C44.6 34.4 41.2 36.4 35 38.4 C31.4 39.6 29.2 41 28.6 42.6 "
        "C34.2 42.2 41.2 43 49 45.2 L49 32.6 Z"
    ], True),
    "back.mid_lower_traps": ("back", [
        "M49 46 C44.6 45 41.4 46 39.6 49.2 C41 56 44 65 49 74.5 Z"
    ], True),
    "back.rhomboids": ("back", [
        "M48.8 45.8 C44.4 45.4 40 46 37.6 47.4 C37.2 51.2 38.4 54.6 40.4 57.6 "
        "C43.4 57.2 46.2 56.4 48.8 55.2 Z"
    ], True),
    "back.teres_major": ("back", [
        "M30.4 52.8 C33.4 52.4 36.6 54.2 38.6 58 C37.8 60.6 35.6 62.2 32.4 62.6 "
        "C30.8 59.4 30 56.2 30.4 52.8 Z"
    ], True),
    "back.lats": ("back", [
        "M30.4 58 C32.6 56.6 36.2 58.2 39.2 61.8 C42.8 66.2 45.6 74 47.6 84.5 "
        "C43 85.4 38.8 84 35.6 80.2 C33.4 73.2 31.4 65.4 30.4 58 Z"
    ], True),

    # ---------------------------------------------------------------- shoulders
    "shoulders.front_delt": ("front", [
        "M28.2 39.4 C31.4 39.4 33.4 41.6 33.6 45.4 C33.6 49.4 31.6 52.8 28.4 54.6 "
        "C26 52.8 24.8 49 25 44.6 C25.2 41.4 26.4 39.6 28.2 39.4 Z"
    ], True),
    "shoulders.side_delt": ("front", [
        "M26 41.2 C27.8 41.6 28.8 44 28.6 47.8 C28.2 52 26.6 56 23.4 58.6 "
        "C21.8 55.4 21.8 50.6 23 45.8 C23.8 42.8 24.8 41 26 41.2 Z"
    ], True),
    "shoulders.rear_delt": ("back", [
        "M27.8 39.6 C31 39.8 33 42 33.2 45.8 C33.2 49.6 31.4 52.8 28.2 54.4 "
        "C25.6 52.4 24.6 48.8 24.8 44.6 C25 41.4 26.2 39.8 27.8 39.6 Z"
    ], True),
    "shoulders.rotator_cuff": ("back", [
        "M32.2 45.8 C35.4 45.4 38.8 46.8 40.6 49.8 C40 53 38 55.2 34.4 56 "
        "C32.4 53.2 31.6 49.6 32.2 45.8 Z"
    ], True),

    # ---------------------------------------------------------------- arms: biceps (front)
    "biceps.long_head": ("front", [
        "M22.4 54.4 C24.4 54 25.8 55.8 25.6 59.4 C25.2 64.4 24.2 68.8 22.6 72.4 "
        "C20.6 71.4 19.8 68.2 20.2 63.2 C20.6 58.6 21.4 55 22.4 54.4 Z"
    ], True),
    "biceps.short_head": ("front", [
        "M25.6 55 C27.6 55.2 28.6 57.2 28.2 60.8 C27.4 65.4 26.2 69.2 24.2 72.2 "
        "C22.8 70.8 23 67 23.8 62.4 C24.4 58.4 25 55.8 25.6 55 Z"
    ], True),
    "biceps.brachialis": ("front", [
        "M21.2 65.6 C23.4 65.8 25 67.8 24.6 71.4 C24 74 22.4 75.6 20.4 75.8 "
        "C19.4 73.4 19.8 69.2 21.2 65.6 Z"
    ], True),

    # ---------------------------------------------------------------- arms: triceps (back)
    "triceps.long_head": ("back", [
        "M25.8 52.8 C27.8 53.2 28.8 55.8 28.4 59.8 C27.6 64.8 26.4 68.8 24.4 71.6 "
        "C22.8 70 23 66 23.8 61.2 C24.4 56.6 25 53.6 25.8 52.8 Z"
    ], True),
    "triceps.lateral_head": ("back", [
        "M22.4 53.6 C24.4 53.4 25.6 55.4 25.2 59 C24.6 63.4 23.6 67 21.6 69.8 "
        "C20 68.2 19.8 64.6 20.4 59.8 C20.8 56.2 21.6 54 22.4 53.6 Z"
    ], True),
    "triceps.medial_head": ("back", [
        "M22.4 65 C24.6 65.2 26 67.2 25.4 71 C24.8 73.6 23.2 75 21.2 75 "
        "C20.2 72.4 20.8 68.4 22.4 65 Z"
    ], True),

    # ---------------------------------------------------------------- forearms
    "forearms.brachioradialis": ("front", [
        "M20.2 73.4 C22.2 73.8 23.4 76.2 22.6 80.4 C21.8 84.8 20.2 88.6 18.2 91 "
        "C16.8 89 17.2 84.6 18.2 79.8 C18.8 76 19.4 73.8 20.2 73.4 Z"
    ], True),
    "forearms.flexors": ("front", [
        "M21.4 75.8 C23.6 76.2 24.4 78.8 23.4 83.6 C22 89.8 19.8 95.8 17.6 100.8 "
        "C15.8 100.4 15.4 97.6 16.4 92.6 C17.6 86.6 19.6 80 21.4 75.8 Z"
    ], True),
    "forearms.extensors": ("back", [
        "M20.6 75.2 C22.8 75.6 23.8 78 22.8 83 C21.4 89.4 19.4 95.4 17.4 100.6 "
        "C15.6 100.2 15.2 97.2 16.2 92 C17.4 86 19 79.4 20.6 75.2 Z"
    ], True),

    # ---------------------------------------------------------------- abdomen (front)
    "abs.rectus": ("front", [
        "M44.6 68 C46.4 67.2 48.2 67.6 49 69 L49 75.2 C47.6 76 45.6 75.8 44.2 74.4 Z",
        "M44.2 76.6 C46 76 48 76.2 49 77.4 L49 84.4 C47.6 85.2 45.4 85 44 83.6 Z",
        "M44.2 85.8 C46 85.2 48 85.4 49 86.8 L49 95.8 C47.4 96.8 45.6 96.2 44.4 94 Z",
    ], True),
    "abs.obliques": ("front", [
        "M35.2 69.8 C37.8 70.6 40.4 72.8 42.6 76 C43 82.6 43 89.8 42.6 97.2 "
        "C39 96 36.2 92.8 34.8 87.8 C34.8 81.4 35 75.4 35.2 69.8 Z"
    ], True),
    "abs.transverse": ("front", [
        "M37.4 89.2 C41.6 90.6 45.8 91.2 50 91.2 C54.2 91.2 58.4 90.6 62.6 89.2 "
        "C63.4 93.2 62.8 97.4 61 101.2 C57.2 102.6 53.6 103.2 50 103.2 "
        "C46.4 103.2 42.8 102.6 39 101.2 C37.2 97.4 36.6 93.2 37.4 89.2 Z"
    ], False),

    # ---------------------------------------------------------------- lower back
    "lower_back.erectors": ("back", [
        "M44.6 69.2 C46.6 69 48.2 69.8 49 71.6 L49 95.4 "
        "C47 96.4 45.2 95.8 44 93.8 C43.8 85.4 44 77 44.6 69.2 Z"
    ], True),

    # ---------------------------------------------------------------- glutes (back)
    "glutes.minimus": ("back", [
        "M33.6 89.8 C36.4 89.2 39.2 90 41.4 92.2 C40.8 94.6 39.2 96.2 36.6 96.8 "
        "C34.4 96 33.2 93.6 33.6 89.8 Z"
    ], True),
    "glutes.medius": ("back", [
        "M32.6 93.4 C36.4 93 40.6 94.4 45 97.2 C44.6 99.8 42.8 101.4 39.8 102 "
        "C36.4 101.2 33.6 98.6 32.6 93.4 Z"
    ], True),
    "glutes.maximus": ("back", [
        "M32.8 98.4 C36.6 97.4 42.4 97.6 48.6 99.4 C49.2 104 48.6 108.4 46.2 111.6 "
        "C42 113.2 37.2 112.4 33.6 109 C32.2 105.6 32.2 102 32.8 98.4 Z"
    ], True),

    # ---------------------------------------------------------------- quadriceps (front)
    "quads.vastus_lateralis": ("front", [
        "M32.6 114 C34.8 113.6 36.8 115.4 37.4 119.6 C38.2 128 38.2 137 37.4 146.4 "
        "C36 148.6 34.4 148 33.6 145 C32.4 135 32 124.4 32.6 114 Z"
    ], True),
    "quads.rectus_femoris": ("front", [
        "M38 112.6 C40 112.2 41.8 114 42.2 118.2 C42.8 126.8 42.6 136.2 41.4 147 "
        "C39.8 149 38.2 148.6 37.6 145.8 C37 135 37.2 123.6 38 112.6 Z"
    ], True),
    "quads.vastus_intermedius": ("front", [
        "M36.2 124.8 C38.4 124.2 40.6 125.4 41.4 128.2 C41.8 134.8 41.2 141.6 39.8 147.6 "
        "C38 148.6 36.2 147.4 35.6 144 C35.2 137.4 35.4 130.8 36.2 124.8 Z"
    ], True),
    "quads.vastus_medialis": ("front", [
        "M42 133.8 C43.8 134 44.8 136.6 44.4 141.2 C44 145.8 42.6 149.6 40.6 151.6 "
        "C39 150.4 38.8 147 39.6 142.4 C40.2 137.4 41 134.4 42 133.8 Z"
    ], True),

    # ---------------------------------------------------------------- adductors (front)
    "adductors.longus_brevis": ("front", [
        "M42.8 112.8 C45 112.8 46.8 114 47.4 116.4 C46.8 121.8 45.4 126.6 43.4 130 "
        "C42.2 128.4 42 122.6 42.8 112.8 Z"
    ], True),
    "adductors.magnus": ("front", [
        "M43 114.6 C45.2 114.6 47 115.8 47.2 118.4 C46.4 126.8 44.6 135 42.2 142.4 "
        "C41 140.4 41.2 131 43 114.6 Z"
    ], True),

    # ---------------------------------------------------------------- hamstrings (back)
    "hamstrings.biceps_femoris": ("back", [
        "M33.4 114.8 C35.8 114.4 37.8 116 38.4 120 C39.2 128.4 39.2 137.8 38.2 148.2 "
        "C36.8 150.2 35 149.6 34.2 146.6 C33 136.4 32.8 125.4 33.4 114.8 Z"
    ], True),
    "hamstrings.semis": ("back", [
        "M39 114.8 C41.2 114.4 43.4 116 44 119.6 C44.2 128 43.4 137.6 41.8 148.4 "
        "C40.2 150.2 38.8 149.4 38.2 146.2 C37.8 136 38.2 125.2 39 114.8 Z"
    ], True),

    # ---------------------------------------------------------------- calves (back)
    "calves.gastrocnemius": ("back", [
        "M36.6 158.6 C39.4 158 41.8 159.6 43 164 C44 169.8 43.6 176.8 41.8 183.6 "
        "C40.2 187 38 187.2 36.2 183.6 C34.6 177.2 34.8 169 36.6 158.6 Z"
    ], True),
    "calves.soleus": ("back", [
        "M36.8 180.6 C38.6 180 40.4 180.6 41.8 183 C42.2 190 41.8 197.6 40.8 205 "
        "C39.6 206.4 38.2 206.2 37.2 204.4 C36.2 197.2 36 189 36.8 180.6 Z"
    ], True),
}

GROUP_SIDE = {
    "chest": "front", "back": "back", "shoulders": "front", "biceps": "front", "triceps": "back",
    "forearms": "front", "quads": "front", "hamstrings": "back", "glutes": "back",
    "adductors": "front", "calves": "back", "abs": "front", "lower_back": "back",
}


def group_region(group_code):
    """Every path of every subgroup of this group, on the group's own side."""
    side = GROUP_SIDE[group_code]
    paths, paired = [], []
    for code, (region_side, region_paths, is_paired) in sorted(REGIONS.items()):
        if code.split(".")[0] != group_code:
            continue
        for path in region_paths:
            paths.append(path)
            paired.append(is_paired)
    return side, paths, paired
