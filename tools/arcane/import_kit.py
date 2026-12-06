#!/usr/bin/env python3
"""Arcane UI Asset Kit V1 -> runtime resources of the K menu (Stage 4.17.1).

The kit delivered by the art pass lives untouched in ``ui_kits/arcane_v1/source/`` (PNGs, catalog, concepts, contact
sheets, the source atlas). The Arcane Onboarding & Elemental UI kit (visual milestone after Stage 4.18.0) lives untouched
in ``ui_kits/arcane_onboarding_v1/source/`` and goes through the same script (``build_onboarding``). This script is the
only path from them to the game:

* copies the runtime PNGs to ``assets/respectcraft/textures/gui/arcane/<category>/<name>.png`` (ids with ``_``);
* targeted cleanup, never a regeneration of the kit:
  - residual magenta chroma-key fringe on the silhouette edge of the illustrated ornaments (only edge pixels whose hue is
    magenta, so the real amethyst/violet inside the art stays), replaced by the neighbouring art colour;
  - 1 px seam softening on the tileable material swatches;
* replaces the eight prototype animation strips (all the same orbit pattern) with distinct, purpose-made 8-frame strips
  in each original's palette (``celestial_dust``, ``charge_flow``, ...); the originals stay in the source;
* fills gaps the UI needs: pedestals for Imperial Arcane and Ancient Codex (luminance remap of an existing pedestal onto
  the family's frame ramp) and extra 16x16 interface icons in the kit's style;
* writes the runtime catalog ``assets/respectcraft/arcane/catalog.json`` (sizes, nine-slice insets, anchors, fill rects,
  animation timing) read by ``ui.arcane.ArcaneCatalog`` on the client and checked by the self-test.

Themes (``assets/respectcraft/arcane/themes/*.json``) and the section map are hand-written data, not generated.

Usage: python3 tools/arcane/import_kit.py [--check]     (--check: compares pixels and the catalog, CI)
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "ui_kits" / "arcane_v1" / "source"
SRC_ONBOARDING = ROOT / "ui_kits" / "arcane_onboarding_v1" / "source"
RES = ROOT / "src" / "main" / "resources" / "assets" / "respectcraft"
OUT = RES / "textures" / "gui" / "arcane"
CATALOG_OUT = RES / "arcane" / "catalog.json"

FAMILIES = ["imperial-arcane", "celestial-observatory", "ancient-codex", "obsidian-reliquary", "alchemical-apparatus",
            "enchanted-crystal"]


def rid(name):
    return name.replace("-", "_")


# ------------------------------------------------------------------------------------------------ cleanup


def is_magenta(r, g, b):
    """Chroma-key magenta and its anti-aliased pink: red and blue both high and close, green clearly lower.
    Violet/amethyst art has blue well above red and is not touched."""
    if r < 150 or b < 140:
        return False
    if r < 0.72 * b:
        return False
    return g < 0.62 * min(r, b)


def is_chroma_strict(r, g, b):
    """Stricter test for art that is legitimately violet/purple (Crystal, Void, Gravity emblems, the birth crest): only
    true key magenta (red and blue nearly equal, green very low) counts as fringe."""
    return r >= 170 and b >= 150 and abs(r - b) <= 40 and g < 0.45 * min(r, b)


def clean_fringe(img, test=None):
    """Edge pixels with a magenta hue -> average of the opaque non-magenta neighbours (or transparent)."""
    is_magenta_ = test or is_magenta
    img = img.copy()
    w, h = img.size
    px = img.load()
    fixed = 0
    for _ in range(2):  # a fringe can be 2 px thick
        changes = []
        for y in range(h):
            for x in range(w):
                r, g, b, a = px[x, y]
                if a == 0 or not is_magenta_(r, g, b):
                    continue
                edge = False
                good = []
                for dx in (-1, 0, 1):
                    for dy in (-1, 0, 1):
                        if dx == dy == 0:
                            continue
                        nx, ny = x + dx, y + dy
                        if not (0 <= nx < w and 0 <= ny < h) or px[nx, ny][3] == 0:
                            edge = True
                            continue
                        nr, ng, nb, na = px[nx, ny]
                        if not is_magenta_(nr, ng, nb):
                            good.append((nr, ng, nb))
                if not edge:
                    continue
                if good:
                    n = len(good)
                    c = tuple(sum(p[i] for p in good) // n for i in range(3))
                    changes.append((x, y, (c[0], c[1], c[2], 255)))
                else:
                    changes.append((x, y, (0, 0, 0, 0)))
        for x, y, c in changes:
            px[x, y] = c
        fixed += len(changes)
        if not changes:
            break
    return img, fixed


def soften_seams(img):
    """Tileable swatch: blend the outer row/column 25% with the opposite side so repeats do not show a hard line."""
    img = img.copy()
    w, h = img.size
    px = img.load()
    src = img.copy().load()
    for y in range(h):
        a, b = src[0, y], src[w - 1, y]
        px[0, y] = tuple(round(a[i] * 0.75 + b[i] * 0.25) for i in range(4))
        px[w - 1, y] = tuple(round(b[i] * 0.75 + a[i] * 0.25) for i in range(4))
    src = img.copy().load()
    for x in range(w):
        a, b = src[x, 0], src[x, h - 1]
        px[x, 0] = tuple(round(a[i] * 0.75 + b[i] * 0.25) for i in range(4))
        px[x, h - 1] = tuple(round(b[i] * 0.75 + a[i] * 0.25) for i in range(4))
    return img


# ------------------------------------------------------------------------------------------------ palettes


def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def ramp_of(img, n=6):
    """Distinct opaque colours of an image ordered by luminance, reduced to n evenly spaced stops."""
    seen = {}
    for c in img.getdata():
        if c[3] > 200:
            seen[c[:3]] = seen.get(c[:3], 0) + 1
    cols = sorted(seen, key=lum)
    if not cols:
        return [(0, 0, 0)] * n
    return [cols[min(len(cols) - 1, round(i * (len(cols) - 1) / (n - 1)))] for i in range(n)]


def remap(img, ramp):
    """Luminance remap onto a ramp (keeps every shape and alpha, swaps the material)."""
    out = img.copy()
    px = out.load()
    w, h = out.size
    vals = [lum(c) for c in img.getdata() if c[3] > 0]
    lo, hi = min(vals), max(vals)
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            t = 0 if hi <= lo else (lum((r, g, b)) - lo) / (hi - lo)
            f = t * (len(ramp) - 1)
            i = min(len(ramp) - 2, int(f))
            k = f - i
            c = tuple(round(ramp[i][j] * (1 - k) + ramp[i + 1][j] * k) for j in range(3))
            px[x, y] = (*c, a)
    return out


def accent_of(img):
    """Brightest saturated colour of a strip (its signature spark colour)."""
    best, score = (255, 255, 255), -1
    for c in img.getdata():
        if c[3] < 128:
            continue
        mx, mn = max(c[:3]), min(c[:3])
        s = (mx - mn) + mx * 0.5
        if s > score:
            best, score = c[:3], s
    return best


# ------------------------------------------------------------------------------------------------ animation strips

F = 16  # frame size
N = 8   # frames per strip


def strip():
    return Image.new("RGBA", (F, F * N), (0, 0, 0, 0))


def put(img, frame, x, y, c, a=255):
    x, y = int(math.floor(x + 0.5)), int(math.floor(y + 0.5))  # round half up (round() is half-to-even)
    if 0 <= x < F and 0 <= y < F and a > 0:
        px = img.load()
        old = px[x, frame * F + y]
        if old[3] >= a:
            return
        px[x, frame * F + y] = (*c, a)


def mix(c, d, t):
    return tuple(round(c[i] * (1 - t) + d[i] * t) for i in range(3))


def anim_seal_pulse(c):
    """Seal pulse: a diamond ring born at the centre grows to the frame edge and fades (loop)."""
    img = strip()
    white = mix(c, (255, 255, 255), 0.55)
    for f in range(N):
        r = 1 + f
        a = round(255 * (1 - f / N) ** 0.8)
        for i in range(-r, r + 1):
            j = r - abs(i)
            for sx, sy in ((7.5 + i, 7.5 + j), (7.5 + i, 7.5 - j)):
                put(img, f, sx, sy, white if f < 2 else c, a)
        put(img, f, 7, 7, white, 255 if f < 2 else 160)
        put(img, f, 8, 8, white, 255 if f < 2 else 160)
    return img


def anim_orbit_spark(c):
    """Orbit spark: one bright spark on an ellipse with a 3-pixel fading tail (loop)."""
    img = strip()
    white = mix(c, (255, 255, 255), 0.6)
    for f in range(N):
        for t in range(4):
            ang = (f - t * 0.35) / N * 2 * math.pi
            x, y = 7.5 + math.cos(ang) * 6, 7.5 + math.sin(ang) * 3.2
            put(img, f, x, y, white if t == 0 else c, [255, 180, 110, 60][t])
        put(img, f, 7.5, 7.5, c, 90)
    return img


def anim_crystal_energy(c):
    """Crystal energy: a small shard whose facet glint climbs from base to tip, then a tip flare (loop)."""
    img = strip()
    white = mix(c, (255, 255, 255), 0.7)
    dark = mix(c, (20, 24, 40), 0.55)
    shape = [(7, 2), (8, 2)] + [(x, y) for y in range(3, 13) for x in range(6, 10) if not (y > 10 and x in (6, 9))]
    for f in range(N):
        for (x, y) in shape:
            put(img, f, x, y, dark if x == 6 or x == 9 else c, 230)
        glint = 12 - f * 1.4
        for (x, y) in shape:
            if abs(y - glint) < 1.0:
                px = img.load()
                px[x, f * F + y] = (*white, 255)
        if f >= 6:
            for dx, dy in ((0, -1), (-1, 0), (1, 0)):
                put(img, f, 7.5 + dx * (f - 5) * 1.5, 1.5 + dy * (f - 5), white, 200)
    return img


def anim_selection_glint(c):
    """Selection glint: one diagonal light bar sweeps across the cell, then rests (loop with a pause)."""
    img = strip()
    white = mix(c, (255, 255, 255), 0.75)
    for f in range(N):
        pos = -4 + f * 5  # leaves the frame after ~5 frames: the rest is the pause
        for y in range(F):
            for w in range(2):
                x = pos + w - y * 0.5 + 8
                put(img, f, x, y, white if w == 0 else c, 200 if w == 0 else 110)
    return img


def anim_socket_awakening(c):
    """Socket awakening (one-shot): ring segments light up clockwise, close, and end in a flare."""
    img = strip()
    white = mix(c, (255, 255, 255), 0.65)
    pts = []
    for i in range(32):
        a = i / 32 * 2 * math.pi - math.pi / 2
        pts.append((7.5 + math.cos(a) * 6.5, 7.5 + math.sin(a) * 6.5))
    for f in range(N):
        n = min(32, round((f + 1) / 6 * 32))
        for i in range(n):
            put(img, f, *pts[i], c, 220)
        if n > 0:
            put(img, f, *pts[n - 1], white, 255)
        if f >= 6:
            k = f - 5
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                for s in range(1, 2 + k):
                    put(img, f, 7.5 + dx * s, 7.5 + dy * s, white, 255 - s * 50)
            put(img, f, 7.5, 7.5, white, 255)
    return img


def anim_celestial_dust(c):
    """Celestial dust: five motes drifting up with independent twinkle (seamless loop)."""
    img = strip()
    white = mix(c, (255, 255, 255), 0.7)
    motes = [(2, 0.0, 1), (5, 0.35, 2), (9, 0.7, 1), (12, 0.15, 2), (14, 0.55, 1)]
    for f in range(N):
        for (x, ph, spd) in motes:
            y = (15 - ((f / N + ph) * 16 * spd)) % 16
            tw = 0.5 + 0.5 * math.sin((f / N + ph) * 2 * math.pi * 2)
            put(img, f, x + math.sin(f / N * 2 * math.pi + ph * 6) * 0.6, y, white if tw > 0.7 else c, round(90 + 160 * tw))
    return img


def anim_forge_resonance(c):
    """Forge resonance (one-shot): the core heats up, then two square waves ring outward."""
    img = strip()
    white = mix(c, (255, 255, 255), 0.6)
    hot = mix(c, (255, 220, 160), 0.4)
    for f in range(N):
        heat = min(1, (f + 1) / 3)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                if abs(dx) + abs(dy) <= 1:
                    put(img, f, 7.5 + dx, 7.5 + dy, mix(c, hot, heat), round(140 + 115 * heat))
        for wave, start in ((0, 2), (1, 4)):
            r = f - start + 2
            if 2 <= r <= 7:
                a = round(255 * (1 - (r - 2) / 6))
                for i in range(-r, r + 1):
                    for sx, sy in ((i, -r), (i, r), (-r, i), (r, i)):
                        put(img, f, 7.5 + sx, 7.5 + sy, white if wave == 0 else c, a)
    return img


def anim_charge_flow(c):
    """Charge flow: chevrons travelling right, tileable horizontally (progress fills, conduits; loop)."""
    img = strip()
    white = mix(c, (255, 255, 255), 0.65)
    for f in range(N):
        for k in range(2):
            x0 = (f * 2 + k * 8) % 16
            for d in range(4):
                for xx in (x0 - d, x0 - d + 16):
                    put(img, f, xx, 7.5 - d, white if d == 0 else c, 230 - d * 40)
                    put(img, f, xx, 7.5 + d, white if d == 0 else c, 230 - d * 40)
    return img


ANIMATIONS = {
    "celestial-dust": (anim_celestial_dust, True),
    "charge-flow": (anim_charge_flow, True),
    "crystal-energy": (anim_crystal_energy, True),
    "forge-resonance": (anim_forge_resonance, False),
    "orbit-spark": (anim_orbit_spark, True),
    "seal-pulse": (anim_seal_pulse, True),
    "selection-glint": (anim_selection_glint, True),
    "socket-awakening": (anim_socket_awakening, False),
}


# ------------------------------------------------------------------------------------------------ extra icons

ICON_PALETTE = {
    "o": (27, 22, 34), "d": (155, 107, 47), "g": (224, 180, 92), "G": (255, 231, 164), "v": (169, 150, 242),
    "V": (214, 205, 255), "r": (217, 89, 106), "t": (125, 196, 160), "s": (195, 199, 207),
}

# 16x16, kit style: dark outline, gold body, bright highlight; '.' = transparent
EXTRA_ICONS = {
    "equip": [
        "................", ".......oo.......", "......oGgo......", "......ogdo......", "....oooggooo....",
        "....oGggggdo....", ".....oGggdo.....", "......oGdo......", ".......oo.......", "..oooo....oooo..",
        "..ovvo....ovvo..", "..ovVooooooVvo..", "..ovvvvvvvvvvo..", "...ovvvvvvvvo...", "....oooooooo....",
        "................"],
    "unequip": [
        "................", ".......oo.......", "......oGdo......", ".....oGggdo.....", "....oGggggdo....",
        "....oooggooo....", "......ogdo......", "......oGgo......", ".......oo.......", "..oooo....oooo..",
        "..ovvo....ovvo..", "..ovVooooooVvo..", "..ovvvvvvvvvvo..", "...ovvvvvvvvo...", "....oooooooo....",
        "................"],
    "deposit": [
        "......oooo......", "......oGgo......", "......ogdo......", "....oooggooo....", ".....oGgdo......",
        "......ogo.......", ".......o........", ".oooooooooooooo.", ".oGgggggggggggo.", ".odddddddddddddo",
        ".ogggggooggggggo", ".ogggggGGggggggo", ".ogggggooggggggo", ".oddddddddddddo.", ".oooooooooooooo.",
        "................"],
    "withdraw": [
        ".......o........", "......oGo.......", ".....oGgdo......", "....oooggooo....", "......ogdo......",
        "......oGgo......", "......oooo......", ".oooooooooooooo.", ".oGgggggggggggo.", ".odddddddddddddo",
        ".ogggggooggggggo", ".ogggggGGggggggo", ".ogggggooggggggo", ".oddddddddddddo.", ".oooooooooooooo.",
        "................"],
    "sort": [
        "................", ".oooooooooooo...", ".oGggggggggdo...", ".oooooooooooo...", "................",
        ".ooooooooo......", ".oGggggggdo..o..", ".ooooooooo..oGo.", "...........oGgo.", ".oooooo...oGgdo.",
        ".oGgggdo.ooggooo", ".oooooo....ogo..", "...........ogo..", "...........ooo..", "................",
        "................"],
    "toggle": [
        "................", "................", "................", "....oooooooo....", "...oddddooooo...",
        "..odGgggoVVVvo..", "..odggggovvvvo..", "..odggggovvvvo..", "..odddddovvvvo..", "...oooooooooo...",
        "................", "................", "...o..o..o..o...", "................", "................",
        "................"],
    "passive": [
        "................", "......oooo......", "....oovvvvoo....", "...ovVvvvvvvo...", "..ovVvooooovvo..",
        "..ovvoGGggovvo..", ".ovvoGggggdovvo.", ".ovvogggggdovvo.", ".ovvoggggddovvo.", "..ovvoddddovvo..",
        "..ovvvoooovvvo..", "...ovvvvvvvvo...", "....oovvvvoo....", "......oooo......", "................",
        "................"],
    "trigger": [
        "................", ".........oo.....", "........oGo.....", ".......oGgo.....", "......oGgo......",
        ".....oGgo.......", "....oGgggooo....", "...oGggggggo....", "....oooogggo....", ".......oggo.....",
        "......oggo......", ".....oggo...o...", "....oddo...oVo..", "....ooo.....o...", "..o.............",
        ".oVo............"],
    "level": [
        "................", ".......oo.......", "......oGGo......", ".....oGggdo.....", "....oGggggdo....",
        "...oGgo..ogdo...", "..ooo.oooo.ooo..", ".....oGGGdo.....", "....oGggggdo....", "...oGgo..ogdo...",
        "..ooo......ooo..", "................", "...oooooooooo...", "...ovvvvvvvvo...", "...oooooooooo...",
        "................"],
    "unknown": [
        "................", ".....oooooo.....", "....oGggggdo....", "...oGgoooogdo...", "...oooo..ogdo...",
        ".......oogdo....", "......oGgdo.....", "......oggo......", "......oddo......", "......oooo......",
        "................", "......oooo......", "......oGgo......", "......oddo......", "......oooo......",
        "................"],
}


def draw_icon(rows):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    assert len(rows) == 16, rows
    for y, row in enumerate(rows):
        assert len(row) == 16, (row, len(row))
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = (*ICON_PALETTE[ch], 255)
    return img


# ------------------------------------------------------------------------------------------------ onboarding kit

# Arcane Onboarding & Elemental UI kit (visual milestone after Stage 4.18.0): ui_kits/arcane_onboarding_v1/source.
# Imported into the same runtime catalog: categories ``elements`` (``elements/<id>_<16|32|64>``), ``rarity``
# (``rarity/<rarity>``), ``attributes`` (``attributes/<attribute>_track|_fill``) and ``onboarding``. The kit's
# ``rarityOdds`` block is presentation metadata of the art pass and is never imported: odds always come from the server.

ELEMENT_IDS = ["fire", "water", "earth", "ice", "lightning", "crystal", "poison", "blood", "redstone", "light", "sculk",
               "wither", "ender", "shadow", "gravity", "dragon", "void", "time"]
VIOLET_ART = {"crystal", "void", "gravity", "ender", "shadow", "wither", "sculk", "time"}
ATTRIBUTES = ["strength", "agility", "vigor", "intelligence", "charisma", "luck"]
RARITIES = ["common", "uncommon", "rare", "epic", "legendary", "mythic"]

# Button skins: the two state textures have different sizes and ornaments outside the plate (stars on both, swirls
# on "selected"). Each is split into a plate (the stars erased by copying a plain column across them, so the edge bands
# tile cleanly) and up to six ornament pieces anchored to the plate's left/centre/right x top/bottom. The game maps the
# plate to the logical button rect for every state: label and hitbox never move between states.
BUTTON_PLATES = {"normal": (0, 5, 96, 37), "selected": (4, 13, 92, 35)}   # x, y, w, h in the source texture
BUTTON_STAR_COLUMNS = (42, 58)                                              # [from, to) columns erased in the plate
BUTTON_PLAIN_COLUMN = 38
BUTTON_PLATE_INSETS = {"normal": [14, 15, 14, 15], "selected": [14, 14, 14, 14]}
OV_SIDE = 22  # source px from each plate side that belong to the left/right ornament pieces


def split_button(img, state):
    px0, py0, pw, ph = BUTTON_PLATES[state]
    erased = img.copy()
    src, dst = img.load(), erased.load()
    a, b = BUTTON_STAR_COLUMNS
    for x in range(a, b):
        for y in range(py0, py0 + ph):
            dst[x, y] = src[BUTTON_PLAIN_COLUMN, y]
    plate = erased.crop((px0, py0, px0 + pw, py0 + ph))
    # ornaments = what the erased plate does not reproduce (inside the plate rect) + everything outside it
    w, h = img.size
    ov = Image.new("RGBA", img.size, (0, 0, 0, 0))
    o = ov.load()
    for y in range(h):
        for x in range(w):
            inside = px0 <= x < px0 + pw and py0 <= y < py0 + ph
            r, g, bl, al = src[x, y]
            # inside the plate only the erased star itself counts (gold/bright pixels), never the glass behind it
            star = src[x, y] != dst[x, y] and (r > 120 and r > bl + 25 or r + g + bl > 600)
            if al and (not inside or star):
                o[x, y] = src[x, y]
    pieces = {}
    cols = {"l": (0, px0 + OV_SIDE), "c": (px0 + OV_SIDE, px0 + pw - OV_SIDE), "r": (px0 + pw - OV_SIDE, w)}
    rows = {"t": (0, py0 + ph // 2), "b": (py0 + ph // 2, h)}
    for rk, (y0, y1) in rows.items():
        for ck, (x0, x1) in cols.items():
            piece = ov.crop((x0, y0, x1, y1))
            bbox = piece.getbbox()
            if not bbox:
                continue
            piece = piece.crop(bbox)
            gx, gy = x0 + bbox[0], y0 + bbox[1]
            # plate anchor point this piece follows (source px), expressed inside the piece
            ax = px0 if ck == "l" else px0 + pw if ck == "r" else px0 + pw // 2
            ay = py0 if rk == "t" else py0 + ph
            pieces[rk + ck] = (piece, [ax - gx, ay - gy])
    return plate, pieces


def build_onboarding(add, report):
    if not SRC_ONBOARDING.exists():
        return
    cat = json.loads((SRC_ONBOARDING / "ASSET-CATALOG.json").read_text(encoding="utf-8"))
    specs = {a["path"]: a for a in cat["assets"]}
    seen = 0

    def load(path):
        nonlocal seen
        img = Image.open(SRC_ONBOARDING / path).convert("RGBA")
        spec = specs.get(path)
        assert spec is not None, f"{path}: not in the onboarding catalog"
        assert img.size == (spec["width"], spec["height"]), path
        seen += 1
        return img, spec

    for size in (16, 32, 64):
        for el in ELEMENT_IDS:
            path = f"assets/elements/{size}x{size}/{el}.png"
            img, _ = load(path)
            img, n = clean_fringe(img, is_chroma_strict if el in VIOLET_ART else None)
            if n:
                report.append(f"fringe {path}: {n} px")
            add("elements", f"{el}_{size}", img, {})
    for r in RARITIES:
        path = f"assets/rarity/{r}-badge.png"
        img, spec = load(path)   # badge outlines are the rarity colour (violet/pink included): no cleanup
        ins = spec.get("nineSlice", [4, 3, 4, 3])
        add("rarity", r, img, {"nineSlice": ins, "minSize": [ins[0] + ins[2] + 2, ins[1] + ins[3] + 2]})
    for at in ATTRIBUTES:
        img, spec = load(f"assets/attributes/{at}-track.png")
        ins = spec.get("nineSlice", [3, 1, 3, 1])
        add("attributes", f"{at}_track", img, {"nineSlice": ins, "minSize": [ins[0] + ins[2] + 2, ins[1] + ins[3] + 2],
                                                "fillRect": [2, 2, img.size[0] - 4, img.size[1] - 4]})
        img, _ = load(f"assets/attributes/{at}-fill.png")
        add("attributes", f"{at}_fill", img, {})
    ornaments = {"gilded-corner": None, "header-trim": None, "portrait-frame": None, "character-pedestal": None,
                 "body-male": None, "body-female": None, "randomize": None, "back": None, "confirm": None,
                 "birth-crest": is_chroma_strict}
    anchors = {"character-pedestal": [64, 38], "header-trim": [48, 13], "birth-crest": [32, 28],
               "portrait-frame": [49, 118]}
    for name, test in ornaments.items():
        path = f"assets/onboarding/{name}.png"
        img, _ = load(path)
        img, n = clean_fringe(img, test)
        if n:
            report.append(f"fringe {path}: {n} px")
        extra = {"anchor": anchors[name]} if name in anchors else {}
        add("onboarding", name, img, extra)
    img, spec = load("assets/onboarding/panel-nine-slice.png")
    ins = spec.get("nineSlice", [8, 8, 8, 8])
    add("onboarding", "panel", img, {"nineSlice": ins, "minSize": [ins[0] + ins[2] + 2, ins[1] + ins[3] + 2]})
    for state in ("normal", "selected"):
        img, _ = load(f"assets/onboarding/button-{state}.png")
        img, n = clean_fringe(img)
        if n:
            report.append(f"fringe assets/onboarding/button-{state}.png: {n} px")
        plate, pieces = split_button(img, state)
        ins = BUTTON_PLATE_INSETS[state]
        add("onboarding", f"button_{state}", plate, {"nineSlice": ins, "minSize": [ins[0] + ins[2] + 2, ins[1] + ins[3] + 2]})
        for key, (piece, anchor) in sorted(pieces.items()):
            add("onboarding", f"button_{state}_ov_{key}", piece, {"anchor": anchor})
        report.append(f"button {state}: plate {plate.size}, ornaments {', '.join(sorted(pieces))}")
    production = [p for p in specs if p.startswith("assets/")]
    assert seen == len(production), f"onboarding kit: imported {seen} of {len(production)} production PNGs"
    report.append(f"onboarding kit: {seen} production PNGs")


# Corrected nine-slice insets of the button skins [left, top, right, bottom] (see build()).
BUTTON_INSETS = {"action": [13, 5, 13, 5], "tab": [13, 5, 13, 5], "toggle": [13, 5, 13, 5], "icon": [8, 5, 8, 5]}


# ------------------------------------------------------------------------------------------------ build


def build():
    """Returns {relative output path: Image} and the runtime catalog dict."""
    cat = json.loads((SRC / "ASSET-CATALOG.json").read_text(encoding="utf-8"))
    outputs = {}
    entries = {}
    report = []

    def add(category, name, img, spec):
        rel = f"{category}/{rid(name)}.png"
        outputs[rel] = img
        e = {"texture": f"respectcraft:textures/gui/arcane/{rel}", "width": img.size[0], "height": img.size[1]}
        for k in ("nineSlice", "minSize", "anchor", "iconAnchor", "rankAnchor", "fillRect", "modelAnchor", "textColor",
                  "worldOpacity", "screenOpacity", "animation", "state", "tileable", "center"):
            if k in spec:
                e[k] = spec[k]
        if "animation" in e:
            e["animation"] = {k: v for k, v in e["animation"].items() if k in ("frameWidth", "frameHeight", "frames", "ticksPerFrame", "loop")}
        entries[f"{category}/{rid(name)}"] = e

    for spec in cat["assets"]:
        path = spec["path"]
        if not path.startswith("assets/"):
            continue
        _, category, file = path.split("/")
        name = file[:-4]
        img = Image.open(SRC / path).convert("RGBA")
        assert img.size == (spec["width"], spec["height"]), path
        if spec.get("alpha") == "binary" or "illustrated" in name or "corner" in name:
            img, n = clean_fringe(img)
            if n:
                report.append(f"fringe {path}: {n} px")
        if category == "materials":
            img = soften_seams(img)
        if category == "buttons":
            # the kit lists 7 px insets, but the corner brackets reach 12 px in from each side: 7 px slices cut them and
            # tiling repeats their arms as stripes through the label. The real rims: 13 px sides, 5 px top/bottom.
            kind = name.split("-")[0]
            if kind in BUTTON_INSETS:
                ins = BUTTON_INSETS[kind]
                spec = dict(spec, nineSlice=ins, minSize=[ins[0] + ins[2] + 2, ins[1] + ins[3] + 2])
                report.append(f"nine-slice {path}: {BUTTON_INSETS[kind]}")
        if category == "animations":
            fn, loop = ANIMATIONS[name]
            img = fn(accent_of(img))
            spec = dict(spec)
            spec["animation"] = dict(spec["animation"], loop=loop)
        add(category, name, img, spec)

    # pedestals missing for two families: remap the celestial pedestal onto the family frame ramp
    base = Image.open(SRC / "assets/showcases/celestial-observatory-pedestal.png").convert("RGBA")
    base_spec = next(s for s in cat["assets"] if s["path"].endswith("celestial-observatory-pedestal.png"))
    for fam in ("imperial-arcane", "ancient-codex"):
        frame = Image.open(SRC / f"assets/frames/{fam}.png").convert("RGBA")
        img = remap(base, ramp_of(frame, 6))
        add("showcases", f"{fam}-pedestal", img, base_spec)
        report.append(f"generated showcases/{rid(fam)}_pedestal (remap of celestial pedestal)")

    for name, rows in EXTRA_ICONS.items():
        add("icons", name, draw_icon(rows), {"purpose": name})
    report.append(f"extra icons: {', '.join(EXTRA_ICONS)}")

    build_onboarding(add, report)

    runtime = {
        "_comment": "GENERATED by tools/arcane/import_kit.py from ui_kits/arcane_v1/source and ui_kits/arcane_onboarding_v1/source (do not edit by hand).",
        "version": 1,
        "kit": "RespectCraft Arcane UI Asset Kit V1 (" + cat.get("version", "?") + ")",
        "sprites": dict(sorted(entries.items())),
    }
    return outputs, runtime, report


def main():
    check = "--check" in sys.argv
    outputs, runtime, report = build()
    catalog_text = json.dumps(runtime, indent=2, sort_keys=False) + "\n"
    stale = []
    for rel, img in sorted(outputs.items()):
        path = OUT / rel
        if check:
            if not path.exists() or Image.open(path).convert("RGBA").tobytes() != img.tobytes() \
                    or Image.open(path).size != img.size:
                stale.append(rel)
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            img.save(path, optimize=True)
    if check:
        if not CATALOG_OUT.exists() or CATALOG_OUT.read_text(encoding="utf-8") != catalog_text:
            stale.append("arcane/catalog.json")
        expected = {OUT / rel for rel in outputs}
        extra = [p for p in OUT.rglob("*.png") if p not in expected]
        stale += [f"unexpected {p.relative_to(OUT)}" for p in extra]
        if stale:
            print("arcane kit out of date:", ", ".join(stale))
            return 1
        print(f"arcane kit up to date ({len(outputs)} textures)")
        return 0
    CATALOG_OUT.parent.mkdir(parents=True, exist_ok=True)
    CATALOG_OUT.write_text(catalog_text, encoding="utf-8")
    for line in report:
        print(line)
    print(f"wrote {len(outputs)} textures and {CATALOG_OUT.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
