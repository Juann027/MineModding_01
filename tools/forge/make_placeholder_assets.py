#!/usr/bin/env python3
"""Arcane Forge (Etapa 4.18.2): gera os assets PLACEHOLDER da bancada fisica.

Nada aqui e arte final: modelo de cubos simples, textura chapada com ruido, animacoes basicas por fase e o manifesto de
ancoras de efeito. O modelo final do dono substitui os arquivos listados em OUTPUTS sem mudar codigo (clips =
animation.arcane_forge.<fase>, ancoras = arcane_forge/anchors.json). Quando a arte final chegar, apague este gerador
(e a linha dele no CI) em vez de editar os arquivos gerados.

Uso: python3 tools/forge/make_placeholder_assets.py [--check]
"""
import json
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/respectcraft"
TW, TH = 128, 64

# cubos: nome do osso, origem, tamanho, uv (box uv), cor base, brilha?
CUBES = [
    ("base", [-8, 0, -8], [16, 6, 16], [0, 0], (52, 44, 66), False),
    ("column", [-4, 6, -4], [8, 12, 8], [0, 22], (122, 92, 52), False),
    ("table", [-7, 18, -6], [14, 4, 12], [0, 42], (168, 132, 70), False),
    ("core_float", [-2, 25, -2], [4, 4, 4], [64, 0], (196, 160, 255), True),
    ("orbit_ring", [-5, 26.5, -5], [10, 1, 10], [64, 8], (150, 120, 230), True),
    ("ground_sigil", [-6, 6.05, -6], [12, 0, 12], [64, 20], (110, 90, 200), True),
]

# ancoras: osso vazio + ponto de repouso (pixels de modelo; o manifesto guarda em blocos)
ANCHORS = {
    "fx_core": [0, 27, 0],
    "fx_ingredient_origin": [0, 23, -5],
    "fx_orbit_center": [0, 27, 0],
    "fx_convergence": [0, 28, 0],
    "fx_impact": [0, 22, 0],
    "fx_result": [0, 31, 0],
    "fx_ground_sigil": [0, 0, 0],
}

PIVOTS = {"core_float": [0, 27, 0], "orbit_ring": [0, 27, 0], "ground_sigil": [0, 6, 0]}

PHASES = ["dormant", "idle", "interact", "preparing", "resonating", "fusing", "revealing", "completed", "cancelled"]


def geo():
    bones = [{"name": "root", "pivot": [0, 0, 0]}]
    for name, origin, size, uv, _c, _g in CUBES:
        bones.append({"name": name, "parent": "root", "pivot": PIVOTS.get(name, [0, 0, 0]),
                      "cubes": [{"origin": origin, "size": size, "uv": uv}]})
    for name, pivot in ANCHORS.items():
        bones.append({"name": name, "parent": "root", "pivot": pivot})
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {"identifier": "geometry.arcane_forge", "texture_width": TW, "texture_height": TH,
                            "visible_bounds_width": 2, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1.5, 0]},
            "bones": bones,
        }],
    }


def kf(points):
    return {f"{t:g}": v for t, v in points}


def animations():
    a = {}

    def clip(name, length, loop, bones):
        entry = {"animation_length": length, "bones": bones}
        if loop:
            entry["loop"] = True
        a[f"animation.arcane_forge.{name}"] = entry

    clip("dormant", 4.0, True, {
        "core_float": {"position": [0, -2, 0], "scale": [0.7, 0.7, 0.7]},
        "orbit_ring": {"rotation": kf([(0, [0, 0, 0]), (4, [0, 90, 0])])},
    })
    clip("idle", 4.0, True, {
        "core_float": {"position": kf([(0, [0, 0, 0]), (2, [0, 1, 0]), (4, [0, 0, 0])]),
                       "rotation": kf([(0, [0, 0, 0]), (4, [0, 360, 0])])},
        "orbit_ring": {"rotation": kf([(0, [0, 0, 0]), (4, [0, -360, 0])])},
    })
    clip("interact", 1.0, False, {
        "core_float": {"scale": kf([(0, [1, 1, 1]), (0.5, [1.3, 1.3, 1.3]), (1, [1, 1, 1])])},
    })
    clip("preparing", 1.5, False, {
        "core_float": {"position": kf([(0, [0, 0, 0]), (1.5, [0, 2, 0])])},
        "orbit_ring": {"scale": kf([(0, [1, 1, 1]), (1.5, [1.3, 1, 1.3])]),
                       "rotation": kf([(0, [0, 0, 0]), (1.5, [0, -270, 0])])},
    })
    clip("resonating", 2.0, True, {
        "core_float": {"position": kf([(0, [0, 2, 0]), (1, [0, 2.6, 0]), (2, [0, 2, 0])]),
                       "rotation": kf([(0, [0, 0, 0]), (2, [0, 720, 0])])},
        "orbit_ring": {"scale": [1.3, 1, 1.3], "rotation": kf([(0, [0, 0, 0]), (2, [0, -720, 0])])},
        "ground_sigil": {"rotation": kf([(0, [0, 0, 0]), (2, [0, 90, 0])])},
    })
    clip("fusing", 2.0, False, {
        "core_float": {"position": [0, 2, 0], "scale": kf([(0, [1, 1, 1]), (2, [0.4, 0.4, 0.4])]),
                       "rotation": kf([(0, [0, 0, 0]), (2, [0, 1080, 0])])},
        "orbit_ring": {"scale": kf([(0, [1.3, 1, 1.3]), (2, [0.6, 1, 0.6])]),
                       "rotation": kf([(0, [0, 0, 0]), (2, [0, -1080, 0])])},
    })
    clip("revealing", 2.0, False, {
        "core_float": {"position": kf([(0, [0, 2, 0]), (2, [0, 4, 0])]),
                       "scale": kf([(0, [0.4, 0.4, 0.4]), (1.2, [1.5, 1.5, 1.5]), (2, [1.4, 1.4, 1.4])])},
        "orbit_ring": {"scale": kf([(0, [0.6, 1, 0.6]), (2, [1.4, 1, 1.4])])},
    })
    clip("completed", 1.5, False, {
        "core_float": {"position": kf([(0, [0, 4, 0]), (1.5, [0, 0, 0])]),
                       "scale": kf([(0, [1.4, 1.4, 1.4]), (1.5, [1, 1, 1])])},
        "orbit_ring": {"scale": kf([(0, [1.4, 1, 1.4]), (1.5, [1, 1, 1])])},
    })
    clip("cancelled", 1.0, False, {
        "core_float": {"position": kf([(0, [0, 0, 0]), (0.3, [0, -2, 0]), (1, [0, 0, 0])]),
                       "scale": kf([(0, [1, 1, 1]), (0.3, [0.8, 0.8, 0.8]), (1, [1, 1, 1])])},
    })
    assert sorted(n.split(".")[-1] for n in a) == sorted(PHASES)
    return {"format_version": "1.8.0", "animations": a}


def box_regions(uv, size):
    """Retangulos (x, y, w, h) da box UV de um cubo."""
    u, v = uv
    w, h, d = (int(round(s)) for s in size)
    return [(u + d, v, w, d), (u + d + w, v, w, d),  # cima, baixo
            (u, v + d, d, h), (u + d, v + d, w, h), (u + d + w, v + d, d, h), (u + 2 * d + w, v + d, w, h)]


def texture(glow):
    px = [[(0, 0, 0, 0)] * TW for _ in range(TH)]
    for idx, (name, _o, size, uv, color, glows) in enumerate(CUBES):
        if glow and not glows:
            continue
        for (x0, y0, w, h) in box_regions(uv, size):
            for y in range(y0, y0 + max(h, 1)):
                for x in range(x0, x0 + w):
                    if 0 <= x < TW and 0 <= y < TH:
                        n = ((x * 7349 + y * 1597 + idx * 31) % 23) - 11  # ruido fixo (deterministico)
                        edge = x in (x0, x0 + w - 1) or y in (y0, y0 + max(h, 1) - 1)
                        k = 0.75 if edge else 1.0
                        r, g, b = (max(0, min(255, int(c * k) + n)) for c in color)
                        px[y][x] = (r, g, b, 255)
    return png(px)


def png(px):
    raw = b"".join(b"\x00" + b"".join(struct.pack("4B", *p) for p in row) for row in px)

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", TW, TH, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def anchors():
    return {
        "_comment": "Etapa 4.18.2: ancoras de efeito da Arcane Forge para a cinematica da 4.18.3 (PLACEHOLDER, gerado por "
                    "tools/forge/make_placeholder_assets.py). bone = osso vazio do modelo; offset = ponto de repouso em blocos "
                    "a partir do centro do chao da metade de baixo, frente para o norte. O modelo final pode mudar bone/offset aqui.",
        "anchors": {name: {"bone": name, "offset": [round(p[0] / 16, 4), round(p[1] / 16, 4), round(p[2] / 16, 4)]}
                    for name, p in ANCHORS.items()},
    }


def blockstate():
    return {"variants": {f"facing={f},half={h}": {"model": "respectcraft:block/arcane_forge"}
                         for f in ("north", "south", "east", "west") for h in ("lower", "upper")}}


def item_model():
    return {
        "parent": "builtin/entity",
        "gui_light": "side",
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, -4.5, 0], "scale": [0.36, 0.36, 0.36]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, -4, 0], "scale": [0.4, 0.4, 0.4]},
            "ground": {"translation": [0, 2, 0], "scale": [0.2, 0.2, 0.2]},
            "head": {"translation": [0, 10, 0], "scale": [0.5, 0.5, 0.5]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 1.5], "scale": [0.25, 0.25, 0.25]},
            "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 1.5], "scale": [0.25, 0.25, 0.25]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.25, 0.25, 0.25]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.25, 0.25, 0.25]},
        },
    }


def dump(obj):
    return (json.dumps(obj, indent=2, ensure_ascii=False) + "\n").encode()


OUTPUTS = {
    "geo/block/arcane_forge.geo.json": lambda: dump(geo()),
    "animations/block/arcane_forge.animation.json": lambda: dump(animations()),
    "textures/block/arcane_forge.png": lambda: texture(False),
    "textures/block/arcane_forge_glowmask.png": lambda: texture(True),
    "arcane_forge/anchors.json": lambda: dump(anchors()),
    "blockstates/arcane_forge.json": lambda: dump(blockstate()),
    "models/block/arcane_forge.json": lambda: dump({"textures": {"particle": "respectcraft:block/arcane_forge"}}),
    "models/item/arcane_forge.json": lambda: dump(item_model()),
}


def main():
    check = "--check" in sys.argv[1:]
    stale = []
    for rel, make in OUTPUTS.items():
        path = ASSETS / rel
        data = make()
        if check:
            if not path.exists() or path.read_bytes() != data:
                stale.append(rel)
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    if check:
        if stale:
            print("Arcane Forge placeholder assets out of date (run tools/forge/make_placeholder_assets.py):", *stale, sep="\n  ")
            return 1
        print(f"Arcane Forge placeholder assets OK ({len(OUTPUTS)} files)")
        return 0
    print(f"Arcane Forge placeholder assets written ({len(OUTPUTS)} files)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
