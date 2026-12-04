#!/usr/bin/env python3
"""Gerador dos assets ORIGINAIS das reliquias de desenvolvimento (Etapa 4.14).

Gera, de forma deterministica (mesma entrada = mesmos bytes):
  - modelos GeckoLib  assets/respectcraft/geo/relic/<relic>.geo.json
  - texturas do modelo assets/respectcraft/textures/relic/<relic>.png      (base: metal neutro + gema cinza)
                       assets/respectcraft/textures/relic/<relic>_tint.png (mascara: so a gema, tingida pela cor da copia)
                       assets/respectcraft/textures/relic/<relic>_glow.png (emissivo: brilho da gema, tingido)
  - icones do item     assets/respectcraft/textures/item/relic/<icon>_frame.png + <icon>_gem.png (camada 1 = tingida)
  - modelos do item    assets/respectcraft/models/item/relic*.json (override respectcraft:relic_icon)
  - icone da secao K   assets/respectcraft/textures/item/skilltree/reliquia.png

Nada aqui e copiado de outro projeto: as formas sao cubos simples desenhados para estes prototipos. O tingimento por
copia NUNCA gera PNG por copia: a mascara e branca e o renderer a multiplica pela cor da semente cosmetica.

Protecao: generated_manifest.json guarda o hash do que este script gravou por ultimo; arquivo com hash diferente foi
editado a mao e nao e sobrescrito sem --force (copia em .backup/). Uso:
  python3 tools/relic/make_relic_assets.py            # grava
  python3 tools/relic/make_relic_assets.py --check    # so confere (CI): sai 1 se algo estiver desatualizado
"""
import argparse
import hashlib
import io
import json
import math
import shutil
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/respectcraft"
MANIFEST = Path(__file__).resolve().parent / "generated_manifest.json"

GEM_BASE = (140, 140, 150, 255)
METAL = (186, 190, 198)
DARK = (58, 62, 72)


# ----------------------------------------------------------------------------------------------- modelos

class Model:
    def __init__(self, name, tw=32, th=32):
        self.name, self.tw, self.th = name, tw, th
        self.cubes = []  # (dict do cubo, material, retangulo uv)

    def cube(self, origin, size, uv, material, rotation=None, pivot=None, inflate=None):
        c = {"origin": [round(v, 4) for v in origin], "size": [round(v, 4) for v in size], "uv": list(uv)}
        if rotation:
            c["pivot"] = [round(v, 4) for v in (pivot or [0, 0, 0])]
            c["rotation"] = [round(v, 4) for v in rotation]
        if inflate:
            c["inflate"] = inflate
        w, h, d = size
        rect = (uv[0], uv[1], math.ceil(2 * (w + d)), math.ceil(d + h))
        self.cubes.append((c, material, rect))
        return self

    def geo(self):
        return {
            "format_version": "1.12.0",
            "minecraft:geometry": [{
                "description": {
                    "identifier": "geometry.respectcraft.relic." + self.name,
                    "texture_width": self.tw, "texture_height": self.th,
                    "visible_bounds_width": 2, "visible_bounds_height": 2, "visible_bounds_offset": [0, 0.5, 0]},
                "bones": [{"name": "root", "pivot": [0, 0, 0], "cubes": [c for c, _, _ in self.cubes]}]
            }]
        }


def prism():
    m = Model("resonance_prism", 32, 48)
    # nucleo alto e a casca girada 45 graus: cristal de oito faces
    m.cube([-1, -4, -1], [2, 8, 2], [0, 0], "gem")
    m.cube([-1.5, -2.5, -1.5], [3, 5, 3], [0, 10], "gem", rotation=[0, 45, 0])
    m.cube([-0.5, 4, -0.5], [1, 1.5, 1], [12, 0], "gem")
    m.cube([-0.5, -5.5, -0.5], [1, 1.5, 1], [16, 0], "gem")
    # anel metalico em volta, levemente inclinado
    m.cube([-4, -0.5, -4], [8, 1, 0.75], [0, 20], "metal", rotation=[12, 0, 0])
    m.cube([-4, -0.5, 3.25], [8, 1, 0.75], [0, 23], "metal", rotation=[12, 0, 0])
    m.cube([-4, -0.5, -3.25], [0.75, 1, 6.5], [0, 26], "metal", rotation=[12, 0, 0])
    m.cube([3.25, -0.5, -3.25], [0.75, 1, 6.5], [16, 26], "metal", rotation=[12, 0, 0])
    return m


def aegis():
    m = Model("kinetic_aegis")
    # disco (frente = -Z), gema saliente na frente, aro e corrente subindo ao pescoco
    m.cube([-2, -2, -0.25], [4, 4, 0.75], [0, 0], "metal")
    m.cube([-2.5, -1, -0.15], [5, 2, 0.6], [0, 6], "metal")
    m.cube([-1, -2.5, -0.15], [2, 5, 0.6], [16, 0], "metal")
    m.cube([-1, -1, -0.9], [2, 2, 0.75], [0, 10], "gem")
    m.cube([-0.5, -0.5, -1.3], [1, 1, 0.5], [10, 10], "gem")
    m.cube([-0.25, 2.5, -0.1], [0.5, 0.75, 0.4], [16, 8], "dark")
    m.cube([-1.6, 2.8, -0.1], [0.4, 3.2, 0.4], [0, 16], "dark", rotation=[0, 0, -22], pivot=[-1.4, 2.8, 0])
    m.cube([1.2, 2.8, -0.1], [0.4, 3.2, 0.4], [4, 16], "dark", rotation=[0, 0, 22], pivot=[1.4, 2.8, 0])
    return m


def band():
    m = Model("stride_band")
    # anel em volta de um membro 4x4 (centro no ancora), placa e gema na frente
    m.cube([-2.5, -1, -2.5], [5, 2, 0.5], [0, 0], "metal")
    m.cube([-2.5, -1, 2.0], [5, 2, 0.5], [0, 4], "metal")
    m.cube([-2.5, -1, -2.0], [0.5, 2, 4], [0, 8], "metal")
    m.cube([2.0, -1, -2.0], [0.5, 2, 4], [10, 8], "metal")
    m.cube([-1.25, -1.25, -2.9], [2.5, 2.5, 0.4], [0, 16], "dark")
    m.cube([-0.75, -0.75, -3.2], [1.5, 1.5, 0.5], [12, 16], "gem")
    return m


MODELS = [prism(), aegis(), band()]


def paint_model(m):
    base = Image.new("RGBA", (m.tw, m.th), (0, 0, 0, 0))
    tint = Image.new("RGBA", (m.tw, m.th), (0, 0, 0, 0))
    glow = Image.new("RGBA", (m.tw, m.th), (0, 0, 0, 0))
    for _, material, (u, v, w, h) in m.cubes:
        for y in range(v, min(m.th, v + h)):
            for x in range(u, min(m.tw, u + w)):
                fx = (x - u + 0.5) / max(1, w)
                fy = (y - v + 0.5) / max(1, h)
                if material == "gem":
                    # facetas: faixas diagonais claras/escuras, centro mais brilhante
                    facet = 0.82 + 0.18 * math.cos((fx * 3.0 + fy * 2.0) * math.pi)
                    k = int(255 * min(1.0, facet))
                    base.putpixel((x, y), GEM_BASE)
                    tint.putpixel((x, y), (k, k, k, 238))
                    centre = 1.0 - min(1.0, math.hypot(fx - 0.5, fy - 0.5) * 2.2)
                    if centre > 0.05:
                        glow.putpixel((x, y), (255, 255, 255, int(40 + 150 * centre)))
                else:
                    col = METAL if material == "metal" else DARK
                    shade = 0.78 + 0.22 * (1.0 - fy) + (0.12 if (x + y) % 5 == 0 else 0.0)
                    base.putpixel((x, y), tuple(min(255, int(c * shade)) for c in col) + (255,))
    return base, tint, glow


# ----------------------------------------------------------------------------------------------- item

def icon_images(kind):
    frame = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    gem = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    f, g = ImageDraw.Draw(frame), ImageDraw.Draw(gem)
    metal, dark = METAL + (255,), DARK + (255,)
    if kind == "prism":
        f.ellipse([2, 6, 13, 11], outline=metal)
        g.polygon([(8, 1), (11, 6), (8, 14), (5, 6)], fill=(220, 220, 220, 255))
        g.line([(8, 1), (8, 14)], fill=(255, 255, 255, 255))
        g.line([(5, 6), (11, 6)], fill=(170, 170, 170, 255))
    elif kind == "aegis":
        f.line([(4, 1), (7, 5)], fill=dark)
        f.line([(11, 1), (8, 5)], fill=dark)
        f.ellipse([3, 5, 12, 14], fill=metal, outline=dark)
        g.ellipse([6, 8, 9, 11], fill=(235, 235, 235, 255))
        g.point((7, 9), fill=(255, 255, 255, 255))
    elif kind == "band":
        f.ellipse([2, 4, 13, 12], outline=metal, width=2)
        f.rectangle([6, 9, 9, 12], fill=dark)
        g.rectangle([7, 10, 8, 11], fill=(235, 235, 235, 255))
    else:
        f.ellipse([4, 4, 11, 11], fill=dark, outline=metal)
        g.polygon([(8, 5), (10, 8), (8, 11), (6, 8)], fill=(230, 230, 230, 255))
    return frame, gem


ICONS = [("relic", "socket", None), ("relic_prism", "prism", 1), ("relic_aegis", "aegis", 2), ("relic_band", "band", 3)]


def item_models():
    out = {}
    for name, kind, _ in ICONS:
        out[f"models/item/{name}.json"] = {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"respectcraft:item/relic/{kind}_frame", "layer1": f"respectcraft:item/relic/{kind}_gem"}}
    out["models/item/relic.json"]["overrides"] = [
        {"predicate": {"respectcraft:relic_icon": idx}, "model": f"respectcraft:item/{name}"} for name, _, idx in ICONS if idx]
    return out


def section_icon():
    s = 128
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cx = s // 2
    top, mid, bot = (cx, 10), 46, (cx, 118)
    left, right = (24, mid), (s - 24, mid)
    il, ir = (44, mid), (s - 44, mid)
    d.polygon([top, right, bot, left], fill=(64, 170, 220, 255), outline=(220, 250, 255, 255))
    d.polygon([top, ir, (cx, mid)], fill=(160, 235, 255, 255))
    d.polygon([top, il, (cx, mid)], fill=(110, 205, 245, 255))
    d.polygon([left, il, bot], fill=(40, 120, 180, 255))
    d.polygon([right, ir, bot], fill=(30, 95, 150, 255))
    d.polygon([il, ir, bot], fill=(80, 185, 235, 255))
    d.line([left, right], fill=(230, 252, 255, 255), width=3)
    d.ellipse([cx - 52, 92, cx + 52, 124], outline=(214, 196, 140, 255), width=5)
    return img


# ----------------------------------------------------------------------------------------------- saida

def png_bytes(img):
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=False)
    return buf.getvalue()


def json_bytes(obj):
    return (json.dumps(obj, indent=2) + "\n").encode("utf-8")


def outputs():
    files = {}
    for m in MODELS:
        files[f"geo/relic/{m.name}.geo.json"] = json_bytes(m.geo())
        base, tint, glow = paint_model(m)
        files[f"textures/relic/{m.name}.png"] = png_bytes(base)
        files[f"textures/relic/{m.name}_tint.png"] = png_bytes(tint)
        files[f"textures/relic/{m.name}_glow.png"] = png_bytes(glow)
    for _, kind, _ in ICONS:
        frame, gem = icon_images(kind)
        files[f"textures/item/relic/{kind}_frame.png"] = png_bytes(frame)
        files[f"textures/item/relic/{kind}_gem.png"] = png_bytes(gem)
    for path, obj in item_models().items():
        files[path] = json_bytes(obj)
    files["textures/item/skilltree/reliquia.png"] = png_bytes(section_icon())
    return files


def sha(data):
    return hashlib.sha256(data).hexdigest()


def same(rel, current, data):
    """PNG compara pixels (o zlib de outra versao do Pillow muda os bytes, nao a imagem); o resto, bytes."""
    if current is None:
        return False
    if current == data:
        return True
    if rel.endswith(".png"):
        a, b = Image.open(io.BytesIO(current)), Image.open(io.BytesIO(data))
        return a.size == b.size and a.convert("RGBA").tobytes() == b.convert("RGBA").tobytes()
    return False


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="so confere; sai 1 se algo estiver diferente")
    ap.add_argument("--force", action="store_true", help="sobrescreve arquivos editados a mao (com copia em .backup/)")
    args = ap.parse_args()
    files = outputs()
    manifest = json.loads(MANIFEST.read_text()) if MANIFEST.exists() else {}
    stale, edited = [], []
    for rel, data in files.items():
        p = ASSETS / rel
        current = p.read_bytes() if p.exists() else None
        if same(rel, current, data):
            continue
        stale.append(rel)
        if current is not None and manifest.get(rel) != sha(current):
            edited.append(rel)
    if args.check:
        for rel in stale:
            print(f"desatualizado: {rel}")
        print("relic assets: OK" if not stale else f"relic assets: {len(stale)} arquivo(s) desatualizado(s)")
        return 1 if stale else 0
    if edited and not args.force:
        for rel in edited:
            print(f"recusado (editado fora do gerador): {rel}")
        print("use --force para sobrescrever (copia em tools/relic/.backup/)")
        return 1
    for rel in stale:
        p = ASSETS / rel
        if rel in edited:
            bk = Path(__file__).resolve().parent / ".backup" / rel
            bk.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(p, bk)
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_bytes(files[rel])
        print(f"gravado: {rel}")
    MANIFEST.write_text(json.dumps({rel: sha(data) for rel, data in sorted(files.items())}, indent=2) + "\n")
    print(f"relic assets: {len(files)} arquivo(s), {len(stale)} atualizado(s)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
