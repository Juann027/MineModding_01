#!/usr/bin/env python3
"""Importador de pacotes de reliquias (RespectCraft, Etapa 4.17).

Le um pacote artistico entregue (pasta com relics/<id>/relic-info.json, sprites, .geo.json, animacoes, texturas e
mascaras) e o overlay do RespectCraft (pack.json: raridade, classe, mecanicas com tipos de habilidade existentes, RNG,
variantes, ajustes de transformacao, textos) e gera tudo o que o jogo le:

  assets/<ns>/textures/item/relic/<pack>/<id>.png (+ .png.mcmeta)   sprite do inventario (animado quando o pacote tem)
  assets/<ns>/models/item/relic/<pack>/<id>.json                    modelo de item (mesmo id do sprite)
  assets/<ns>/geo/relic/<pack>/<id>.geo.json                        geometria GeckoLib
  assets/<ns>/animations/relic/<pack>/<id>.animation.json           animacao idle (quando o pacote tem)
  assets/<ns>/textures/relic/<pack>/<id>[_emissive|_tint_mask|_tint_mask_secondary].png
  data/<ns>/relics/<pack>/<id>.json                                 definicao (schema do Relic Framework)
  data/<ns>/relics/packs/<pack>.json                                indice do pacote (desligavel por config)
  assets/<ns>/lang/en_us.json                                       so as chaves do pacote (as outras ficam intactas)

O core nunca conhece estes ids: o indice do namespace (data/<ns>/relics/index.json) so lista o PACOTE.

Uso:
  python3 tools/relic/import_pack.py relic_packs/experimental            # valida e instala
  python3 tools/relic/import_pack.py relic_packs/experimental --check    # CI: sai 1 se algo estiver desatualizado
  python3 tools/relic/import_pack.py relic_packs/experimental --validate # so valida o pacote, nao grava nada
  python3 tools/relic/import_pack.py relic_packs/experimental --remove   # tira o pacote inteiro do jogo (arquivos gerados)
  python3 tools/relic/import_pack.py --scaffold <pacote entregue> <pasta nova>  # pack.json inicial de um pacote novo

Protecao: <pacote>/generated_manifest.json guarda o hash do que foi gravado; arquivo gerado editado a mao nao e
sobrescrito sem --force (copia em .backup/). Conversao das coordenadas do pacote (eixos do preview: +X esquerda de quem
usa, +Y cima, -Z frente, 16 px/bloco, rotacao X->Y->Z na raiz) para o renderer: ver docs/RELIC_DEVELOPMENT_GUIDE.md.
"""
import argparse
import hashlib
import json
import re
import shutil
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "src/main/resources"
ANCHOR_JAVA = ROOT / "src/main/java/com/respectcraft/relic/RelicAnchor.java"

# ancora do pacote -> RelicAnchor (nomes em minusculas, como no JSON das definicoes)
ANCHOR_MAP = {
    "face": "face", "head": "head", "neck": "neck", "chest": "chest", "back": "back", "waist": "waist",
    "waist_left": "left_waist", "waist_right": "right_waist",
    "shoulder_left": "left_shoulder", "shoulder_right": "right_shoulder",
    "left_wrist": "left_wrist", "right_wrist": "right_wrist", "wrist_left": "left_wrist", "wrist_right": "right_wrist",
    "left_arm": "left_arm", "right_arm": "right_arm", "left_leg": "left_leg", "right_leg": "right_leg",
    "float_left": "float_left", "float_right": "float_right",
    "float_above_left_shoulder": "float_left_shoulder", "float_above_right_shoulder": "float_right_shoulder",
}
# pivo de cada parte vanilla no espaco do modelo (px, Y para baixo, +X = esquerda de quem usa, -Z = frente)
PART_PIVOT = {
    "head": (0, 0, 0), "body": (0, 0, 0), "": (0, 0, 0),
    "right_arm": (-5, 2, 0), "left_arm": (5, 2, 0), "right_leg": (-1.9, 12, 0), "left_leg": (1.9, 12, 0),
}
RARITIES = ("common", "uncommon", "rare", "epic", "legendary", "mythic")
STATUSES = ("functional", "prototype", "placeholder", "concept")
# Etapa 4.18.0: elegibilidade de encaixe e classificacao de material (mesmas regras do RelicDefinition/RelicKind)
KINDS = ("complete", "functional_material", "fragment", "crafting_material", "fusion_catalyst")
EQUIP_SHORT = ("primary", "secondary", "both", "none")
SLOT_COUNT = {"primary": 3, "secondary": 5}


class Problems(list):
    def err(self, where, msg):
        self.append(f"ERROR {where}: {msg}")

    def warn(self, where, msg):
        self.append(f"WARN  {where}: {msg}")

    @property
    def errors(self):
        return [p for p in self if p.startswith("ERROR")]


def anchors_from_java():
    """Pontos de cada RelicAnchor (fonte unica: o enum Java)."""
    out = {}
    parts = {"": "", "head": "head", "body": "body", "left_arm": "left_arm", "right_arm": "right_arm",
             "left_leg": "left_leg", "right_leg": "right_leg"}
    pat = re.compile(r'^\s*([A-Z_]+)\("([a-z_]*)",\s*(-?[\d.]+)F,\s*(-?[\d.]+)F,\s*(-?[\d.]+)F')
    for line in ANCHOR_JAVA.read_text(encoding="utf-8").splitlines():
        m = pat.match(line)
        if m:
            out[m.group(1).lower()] = (m.group(2), float(m.group(3)), float(m.group(4)), float(m.group(5)))
    if not out:
        sys.exit(f"could not read anchor points from {ANCHOR_JAVA}")
    return out


def rnd(v):
    v = round(float(v), 4)
    return 0.0 if v == 0 else v


def convert_attachment(att, anchors):
    """Ponto de referencia + deslocamento do preview -> (ancora, offset, rotacao, escala) da definicao."""
    anchor = ANCHOR_MAP.get(att["anchor"])
    if anchor is None or anchor not in anchors:
        raise ValueError(f"unknown anchor '{att['anchor']}'")
    part, ax, ay, az = anchors[anchor]
    ref, loc = att["reference_anchor"], att["local_position"]
    px, py, pz = (ref[i] + loc[i] for i in range(3))
    mx, my, mz = px, 24.0 - py, pz                       # espaco do modelo vanilla
    qx, qy, qz = PART_PIVOT[part]
    vx, vy, vz = mx - qx - ax, my - qy - ay, mz - qz - az  # local da parte, a partir do ponto do ancora
    offset = [rnd(-vx), rnd(-vy), rnd(vz)]                # convencao da definicao: +X direita, +Y cima, -Z frente
    rx, ry, rz = att.get("rotation_xyz_degrees", [0, 0, 0])
    rotation = [rnd(rx), rnd(-ry), rnd(-rz)]              # X refletido: Y e Z trocam de sentido
    return anchor, offset, rotation, float(att.get("uniform_scale", 1))


# ------------------------------------------------------------------------------------------------ validacao

def geo_info(path, probs, where):
    g = json.loads(path.read_text(encoding="utf-8"))
    geos = g.get("minecraft:geometry") or []
    if len(geos) != 1:
        probs.err(where, f"{path.name}: expected exactly one geometry")
        return None
    d = geos[0]["description"]
    bones = {b["name"] for b in geos[0].get("bones", [])}
    for b in geos[0].get("bones", []):
        if b.get("parent") and b["parent"] not in bones:
            probs.err(where, f"bone {b['name']}: unknown parent {b['parent']}")
    return {"id": d.get("identifier"), "tw": d.get("texture_width"), "th": d.get("texture_height"), "bones": bones}


def validate_relic(rid, info, src, overlay, anchors, probs):
    where = rid
    res = info.get("resources", {})
    if info.get("id") != rid:
        probs.err(where, f"relic-info id '{info.get('id')}' does not match folder")
    if not re.fullmatch(r"[a-z0-9_]+", rid):
        probs.err(where, "id must be [a-z0-9_]+")

    def need(key, label):
        rel = res.get(key)
        if not rel:
            probs.err(where, f"missing resource '{key}' ({label})")
            return None
        p = src / rel
        if not p.is_file():
            probs.err(where, f"{label}: file {rel} not found")
            return None
        return p

    inv = need("inventory", "inventory sprite")
    geo = need("geometry", "geometry")
    tex = (res.get("textures") or {})
    base = src / tex["base"] if tex.get("base") else None
    if base is None or not base.is_file():
        probs.err(where, "base texture missing")
        base = None
    gi = geo_info(geo, probs, where) if geo else None
    if gi:
        if res.get("geometry_identifier") and gi["id"] != res["geometry_identifier"]:
            probs.err(where, f"geometry identifier {gi['id']} != relic-info {res['geometry_identifier']}")
        if gi["id"] != f"geometry.{rid}":
            probs.warn(where, f"geometry identifier {gi['id']} (expected geometry.{rid})")
    if base and gi:
        with Image.open(base) as im:
            if im.size != (gi["tw"], gi["th"]):
                probs.err(where, f"base texture {im.size} != geometry texture size {(gi['tw'], gi['th'])}")
            size = im.size
        for key in ("emissive", "tint_mask", "secondary_tint_mask"):
            if tex.get(key):
                p = src / tex[key]
                if not p.is_file():
                    probs.err(where, f"{key}: {tex[key]} not found")
                    continue
                with Image.open(p) as im:
                    if im.size != size:
                        probs.err(where, f"{key} size {im.size} != base {size}")
    if inv:
        with Image.open(inv) as im:
            w, h = im.size
            if w != 16 or h % 16:
                probs.err(where, f"inventory sprite must be 16 px wide and a multiple of 16 tall (got {w}x{h})")
            frames = h // 16
        meta = src / res["inventory_animation_metadata"] if res.get("inventory_animation_metadata") else None
        if meta and meta.is_file():
            m = json.loads(meta.read_text(encoding="utf-8")).get("animation", {})
            for fr in m.get("frames", []):
                idx = fr["index"] if isinstance(fr, dict) else fr
                t = fr.get("time", m.get("frametime", 1)) if isinstance(fr, dict) else m.get("frametime", 1)
                if not (0 <= idx < frames):
                    probs.err(where, f"mcmeta frame index {idx} outside the {frames}-frame strip")
                if t <= 0:
                    probs.err(where, "mcmeta frame time must be > 0")
        elif frames > 1:
            probs.err(where, "vertical strip without .png.mcmeta")
    anim = res.get("animation")
    if anim:
        p = src / anim
        if not p.is_file():
            probs.err(where, f"animation {anim} not found")
        else:
            a = json.loads(p.read_text(encoding="utf-8"))
            clip = res.get("idle_animation_identifier")
            if clip and clip not in a.get("animations", {}):
                probs.err(where, f"idle clip {clip} not in {anim}")
            if gi:
                for name, ad in a.get("animations", {}).items():
                    for bone in ad.get("bones", {}):
                        if bone not in gi["bones"]:
                            probs.err(where, f"animation {name}: bone '{bone}' not in the geometry")
    try:
        convert_attachment(info["attachment"], anchors)
    except (KeyError, ValueError) as e:
        probs.err(where, f"attachment: {e}")
    if overlay is None:
        probs.err(where, "no entry in pack.json 'relics'")
        return
    if overlay.get("rarity", "").lower() not in RARITIES:
        probs.err(where, f"rarity must be one of {RARITIES}")
    if overlay.get("status", "placeholder") not in STATUSES:
        probs.err(where, f"status must be one of {STATUSES}")
    stat_ids = {s["id"] for s in overlay.get("stats", [])}
    for ab in overlay.get("abilities", []):
        for k in ("cooldown_stat", "charges_stat"):
            if ab.get(k) and ab[k] not in stat_ids:
                probs.err(where, f"ability {ab['id']}: {k} '{ab[k]}' is not a stat")
        st = (ab.get("params") or {}).get("stat")
        if st and st not in stat_ids:
            probs.err(where, f"ability {ab['id']}: params.stat '{st}' is not a stat")
        if ab["id"] not in (overlay.get("ability_text") or {}):
            probs.warn(where, f"ability {ab['id']}: no ability_text (name/description)")
    validate_equip(where, overlay, probs)


def validate_equip(where, overlay, probs):
    """Etapa 4.18.0: 'equip' (atalho ou objeto) e 'kind' coerentes; material so de criacao nunca equipa nem tem habilidades."""
    kind = overlay.get("kind", "complete")
    if kind not in KINDS:
        probs.err(where, f"kind must be one of {KINDS}")
        return
    equip = overlay.get("equip")
    if equip is None:
        slots = ["primary", "secondary"] if kind in ("complete", "functional_material") else []
    elif isinstance(equip, str):
        if equip not in EQUIP_SHORT:
            probs.err(where, f"equip must be one of {EQUIP_SHORT} or an object")
            return
        slots = {"both": ["primary", "secondary"], "none": []}.get(equip, [equip])
    elif isinstance(equip, dict):
        slots = equip.get("slots", ["primary", "secondary"])
        for c in slots:
            if c not in SLOT_COUNT:
                probs.err(where, f"equip.slots: unknown category '{c}'")
        for c, n in SLOT_COUNT.items():
            mc = ((equip.get(c) or {}).get("stacking") or {}).get("max_copies")
            if mc is not None and not 1 <= mc <= n:
                probs.err(where, f"equip.{c}.stacking.max_copies must be in [1, {n}]")
    else:
        probs.err(where, "equip must be a string or an object")
        return
    if kind == "crafting_material" and slots:
        probs.err(where, "kind crafting_material can never occupy an equipment slot (equip must be none)")
    if kind == "crafting_material" and overlay.get("abilities"):
        probs.err(where, "kind crafting_material cannot have abilities")


# ------------------------------------------------------------------------------------------------ geracao

def parse_color(c):
    c = c.strip().lstrip("#")
    return "#" + c.upper()


def build_definition(pack, rid, info, overlay, anchors, has):
    ns, pk = pack["namespace"], pack["id"]
    defaults = pack.get("defaults", {})
    res = info["resources"]
    anchor, offset, rotation, scale = convert_attachment(info["attachment"], anchors)
    vis_adj = overlay.get("visual", {})
    if "offset_adjust" in vis_adj:
        offset = [rnd(offset[i] + vis_adj["offset_adjust"][i]) for i in range(3)]
    tex = f"{ns}:textures/relic/{pk}/{rid}"
    element = {
        "id": "main", "anchor": vis_adj.get("anchor", anchor),
        "model": f"{ns}:geo/relic/{pk}/{rid}.geo.json",
        "texture": f"{tex}.png",
    }
    if has["tint_mask"]:
        element["tint_mask"] = f"{tex}_tint_mask.png"
    if has["secondary_tint_mask"]:
        element["secondary_mask"] = f"{tex}_tint_mask_secondary.png"
    if has["emissive"]:
        element["emissive"] = f"{tex}_emissive.png"
    if any(offset):
        element["offset"] = offset
    if any(rotation):
        element["rotation"] = rotation
    if scale != 1:
        element["scale"] = scale
    if has["animation"]:
        element["animation"] = {"file": f"{ns}:animations/relic/{pk}/{rid}.animation.json",
                                "idle": res["idle_animation_identifier"]}
    if vis_adj.get("motion"):
        element["motion"] = vis_adj["motion"]
    if overlay.get("particles"):
        element["particles"] = overlay["particles"]
    element["detail"] = vis_adj.get("detail", "low")

    cv = info.get("cosmetic_variation", {})
    cos_defaults = dict(defaults.get("cosmetic", {}))
    palette = cv.get("palette_suggestions", [])
    variants = [{"id": "canonical", "weight": defaults.get("canonical_weight", 50)}]
    for p in palette:
        vid = re.sub(r"[^a-z0-9_]+", "_", p["name"].lower()).strip("_")
        v = {"id": vid, "weight": defaults.get("palette_weight", 25), "gem": parse_color(p["color"])}
        if has["secondary_tint_mask"] and p.get("secondary"):
            v["secondary"] = parse_color(p["secondary"])
        variants.append(v)
    for extra in overlay.get("variants", []):
        variants.append(extra)
    first = parse_color(palette[0]["color"]) if palette else "#C9A45E"
    cosmetic = {"gem": overlay.get("gem", first), "secondary": overlay.get("secondary", "#A8733F")}
    cosmetic.update(cos_defaults)
    cosmetic["variants"] = variants
    cosmetic.update(overlay.get("cosmetic", {}))

    showcase = dict(defaults.get("showcase", {}))
    showcase.update(overlay.get("showcase", {}))
    showcase.setdefault("mode", "model")
    showcase.setdefault("accent", overlay.get("gem", first))

    d = {
        "_comment": f"GENERATED by tools/relic/import_pack.py from relic_packs/{pk} (source + pack.json). Edit pack.json and re-run; do not edit here.",
        "id": f"{ns}:{pk}/{rid}",
        "version": overlay.get("version", 1),
        "rarity": overlay["rarity"].lower(),
        "classification": overlay.get("classification", "artifact"),
        "stats": overlay.get("stats", []),
        "abilities": overlay.get("abilities", []),
        "stacking": overlay.get("stacking", {"policy": "unique"}),
    }
    for k in ("equip", "kind", "material", "equip_conditions", "synergies", "conditional", "progression", "quality_bands"):
        if k in overlay:
            d[k] = overlay[k]
    d["acquisition"] = {"pools": [{"pool": pack.get("pool", f"{ns}:{pk}"), "weight": overlay.get("weight", 1)}],
                        "dev_only": overlay.get("dev_only", defaults.get("dev_only", True))}
    d["origin"] = overlay.get("origin", defaults.get("origin", {"mode": "random"}))
    d["cosmetic"] = cosmetic
    d["visual"] = {
        "icon_texture": f"{ns}:item/relic/{pk}/{rid}",
        "render_distance": overlay.get("render_distance", defaults.get("render_distance", 40)),
        "conflict": overlay.get("conflict", defaults.get("conflict", "shift")),
        "showcase": showcase,
        "elements": [element],
    }
    d["design"] = {"status": overlay.get("status", "placeholder"), "pack": f"{ns}:{pk}"}
    return d


def lang_for(pack, rid, info, overlay):
    ns, pk = pack["namespace"], pack["id"]
    key = f"relic.{ns}.{pk}.{rid}"
    out = {key: overlay.get("name", info.get("name", rid)),
           f"{key}.desc": overlay.get("description", info.get("lore", "")),
           f"{key}.concept": overlay.get("concept", info.get("potential_mechanic", "")),
           f"{key}.effect": overlay.get("effect", "")}
    for aid, (name, desc) in (overlay.get("ability_text") or {}).items():
        out[f"{key}.ability.{aid}"] = name
        out[f"{key}.ability.{aid}.desc"] = desc
    for aid, modes in (overlay.get("modes") or {}).items():
        for mid, label in modes.items():
            out[f"{key}.ability.{aid}.mode.{mid}"] = label
    return out


def generate(pack_dir, probs):
    pack = json.loads((pack_dir / "pack.json").read_text(encoding="utf-8"))
    ns, pk = pack["namespace"], pack["id"]
    src = pack_dir / pack.get("source", "source")
    anchors = anchors_from_java()
    files, lang = {}, dict(pack.get("lang", {}))
    relic_dirs = sorted(p for p in (src / "relics").iterdir() if (p / "relic-info.json").is_file())
    overlays = pack.get("relics", {})
    found = set()
    order = []
    for rdir in relic_dirs:
        rid = rdir.name
        if rid in pack.get("exclude", []):
            continue
        found.add(rid)
        info = json.loads((rdir / "relic-info.json").read_text(encoding="utf-8"))
        overlay = overlays.get(rid)
        n_before = len(probs.errors)
        validate_relic(rid, info, src, overlay, anchors, probs)
        if len(probs.errors) > n_before:
            continue
        res, tex = info["resources"], info["resources"].get("textures") or {}
        has = {k: bool(tex.get(k)) for k in ("emissive", "tint_mask", "secondary_tint_mask")}
        has["animation"] = bool(res.get("animation") and res.get("idle_animation_identifier"))
        a = f"assets/{ns}"
        files[f"{a}/textures/item/relic/{pk}/{rid}.png"] = (src / res["inventory"]).read_bytes()
        if res.get("inventory_animation_metadata"):
            files[f"{a}/textures/item/relic/{pk}/{rid}.png.mcmeta"] = (src / res["inventory_animation_metadata"]).read_bytes()
        files[f"{a}/models/item/relic/{pk}/{rid}.json"] = dump({"parent": "minecraft:item/generated",
                                                               "textures": {"layer0": f"{ns}:item/relic/{pk}/{rid}"}})
        files[f"{a}/geo/relic/{pk}/{rid}.geo.json"] = (src / res["geometry"]).read_bytes()
        if has["animation"]:
            files[f"{a}/animations/relic/{pk}/{rid}.animation.json"] = (src / res["animation"]).read_bytes()
        files[f"{a}/textures/relic/{pk}/{rid}.png"] = (src / tex["base"]).read_bytes()
        for k, suffix in (("emissive", "_emissive"), ("tint_mask", "_tint_mask"), ("secondary_tint_mask", "_tint_mask_secondary")):
            if has[k]:
                files[f"{a}/textures/relic/{pk}/{rid}{suffix}.png"] = (src / tex[k]).read_bytes()
        files[f"data/{ns}/relics/{pk}/{rid}.json"] = dump(build_definition(pack, rid, info, overlay, anchors, has))
        lang.update(lang_for(pack, rid, info, overlay))
        order.append(rid)
    for rid in overlays:
        if rid not in found:
            probs.err(rid, "listed in pack.json but no relics/<id>/relic-info.json in the source")
    index = {"_comment": f"GENERATED by tools/relic/import_pack.py: relics of the '{pk}' pack. Disable the whole pack with "
                         f"respectcraft-relics-startup.toml (disabledPacks), never by deleting saves.",
             "id": f"{ns}:{pk}", "name": pack.get("name", pk), "description": pack.get("description", ""),
             "relics": [f"{pk}/{rid}" for rid in order]}
    files[f"data/{ns}/relics/packs/{pk}.json"] = dump(index)
    return pack, files, lang


def dump(obj):
    return (json.dumps(obj, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def sha(b):
    return hashlib.sha256(b).hexdigest()


# ------------------------------------------------------------------------------------------------ instalacao

def lang_path(ns):
    return RES / f"assets/{ns}/lang/en_us.json"


def merge_lang(ns, keys, owned_before):
    path = lang_path(ns)
    data = json.loads(path.read_text(encoding="utf-8"))
    for k in owned_before:
        if k not in keys:
            data.pop(k, None)
    for k, v in keys.items():
        data[k] = v
    return (json.dumps(data, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("pack", nargs="?")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--validate", action="store_true")
    ap.add_argument("--remove", action="store_true")
    ap.add_argument("--force", action="store_true")
    ap.add_argument("--scaffold", nargs=2, metavar=("DELIVERED", "NEW_PACK_DIR"))
    args = ap.parse_args()
    if args.scaffold:
        return scaffold(Path(args.scaffold[0]), Path(args.scaffold[1]))
    if not args.pack:
        ap.error("pack directory required")
    pack_dir = Path(args.pack).resolve()
    manifest_path = pack_dir / "generated_manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8")) if manifest_path.is_file() else {"files": {}, "lang": []}
    probs = Problems()
    pack, files, lang = generate(pack_dir, probs)
    for p in probs:
        print(p)
    if probs.errors:
        print(f"{len(probs.errors)} error(s): nothing written")
        return 1
    if args.validate:
        print(f"pack {pack['id']}: {len(files)} files, {len(lang)} texts, valid")
        return 0
    ns = pack["namespace"]
    if args.remove:
        files, lang = {}, {}
    lang_bytes = merge_lang(ns, lang, manifest.get("lang", []))
    stale, edited = [], []
    targets = dict(files)
    for rel in manifest.get("files", {}):
        if rel not in targets:
            targets[rel] = None  # gerado antes e nao mais: remover
    for rel, data in targets.items():
        path = RES / rel
        cur = path.read_bytes() if path.is_file() else None
        recorded = manifest["files"].get(rel)
        if data is None:
            if cur is not None:
                stale.append(rel)
                if recorded and sha(cur) != recorded:
                    edited.append(rel)
            continue
        if cur != data:
            stale.append(rel)
            if cur is not None and recorded and sha(cur) != recorded:
                edited.append(rel)
            if cur is not None and not recorded:
                edited.append(rel)
    lang_cur = lang_path(ns).read_bytes()
    if lang_cur != lang_bytes:
        stale.append(str(lang_path(ns).relative_to(RES)))
    if args.check:
        if stale:
            print("out of date: " + ", ".join(stale[:12]) + (" ..." if len(stale) > 12 else ""))
            return 1
        print(f"pack {pack['id']}: {len(files)} generated files and {len(lang)} texts up to date")
        return 0
    if edited and not args.force:
        print("refusing to overwrite files edited outside the importer (use --force, a copy goes to .backup/):")
        for e in edited:
            print("  " + e)
        return 1
    backup = pack_dir / ".backup"
    for rel, data in targets.items():
        path = RES / rel
        if rel in edited and path.is_file():
            (backup / rel).parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(path, backup / rel)
        if data is None:
            if path.is_file():
                path.unlink()
            continue
        if not path.is_file() or path.read_bytes() != data:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    lang_path(ns).write_bytes(lang_bytes)
    manifest = {"_comment": "Hashes written by tools/relic/import_pack.py (edit protection).",
                "files": {rel: sha(data) for rel, data in sorted(files.items())}, "lang": sorted(lang)}
    if args.remove:
        manifest_path.unlink(missing_ok=True)
        print(f"pack {pack['id']} removed from the game files (source and pack.json kept). "
              f"Remember the 'packs' line in data/{ns}/relics/index.json.")
    else:
        manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        print(f"pack {pack['id']}: {len(files)} files, {len(lang)} texts installed ({len(stale)} changed)")
    return 0


def scaffold(delivered, new_dir):
    """pack.json inicial a partir de um pacote entregue: raridade sugerida, status 'concept', sem mecanica."""
    new_dir.mkdir(parents=True, exist_ok=True)
    src = new_dir / "source"
    if not src.exists():
        shutil.copytree(delivered, src)
    relics = {}
    for p in sorted((src / "relics").iterdir()):
        info_p = p / "relic-info.json"
        if not info_p.is_file():
            continue
        info = json.loads(info_p.read_text(encoding="utf-8"))
        relics[p.name] = {"rarity": info.get("suggested_rarity", "rare").lower(), "classification": "artifact",
                          "status": "concept", "effect": "", "stats": [], "abilities": []}
    pack = {"format": 1, "id": new_dir.name, "namespace": "respectcraft", "name": new_dir.name, "source": "source",
            "pool": f"respectcraft:{new_dir.name}", "defaults": {"dev_only": True}, "lang": {}, "relics": relics}
    (new_dir / "pack.json").write_text(json.dumps(pack, indent=2) + "\n", encoding="utf-8")
    print(f"scaffolded {new_dir}/pack.json with {len(relics)} relics (status 'concept'); add the pack id to "
          f"data/respectcraft/relics/index.json 'packs' and run the importer")
    return 0


if __name__ == "__main__":
    sys.exit(main())
