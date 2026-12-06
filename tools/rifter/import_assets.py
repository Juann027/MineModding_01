#!/usr/bin/env python3
"""Dimension Rifter assets -> runtime resources (Dimension Rifter Phase 1).

The two delivered packages live untouched in the repository:

* ``model_sources/block/dimension_rifter/``  workstation art (Blockbench project, GeckoLib geo/animation, 256x256
  texture + emissive glowmask, renders, generator). The 28 MB of preview GIFs were left out of git (size); the
  generator in ``generator/`` rebuilds them (``make_previews.py``).
* ``ui_kits/dimension_rifter_v1/source/``     RespectCraft Arcane Dimensional UI Asset Kit V1 (sprites, atlases,
  animation sheets, mockups, manifests, docs).

This script is the only path from them to the game. It never edits a pixel or a keyframe: every runtime file is a
byte-identical copy, so ``--check`` (CI) only compares bytes.

* geometry/animations/textures -> ``assets/respectcraft/{geo,animations,textures}/block/dimension_rifter*``
  (``DefaultedBlockGeoModel`` paths; ``_glowmask`` is GeckoLib's ``AutoGlowingGeoLayer`` suffix);
* every sprite listed in ``manifests/assets.json`` -> ``textures/gui/dimension_rifter/<id>.png``;
* the three manifests -> ``assets/respectcraft/dimension_rifter/{assets,layouts,animations}.json`` (read at runtime by
  ``client.rifter.RifterUiKit``; layout data drives the screen, nothing is hard-coded twice);
* ``icons/dimensional_key_16`` -> ``textures/item/dimensional_key.png`` (the Dimensional Key item reuses the kit icon:
  no item art was delivered, nothing is fabricated).

Usage: python3 tools/rifter/import_assets.py [--check]
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MODEL = ROOT / "model_sources" / "block" / "dimension_rifter"
KIT = ROOT / "ui_kits" / "dimension_rifter_v1" / "source"
RES = ROOT / "src" / "main" / "resources" / "assets" / "respectcraft"

EXPECTED_ANIMATIONS = ["dormant", "idle", "interact", "scanning", "access_granted", "access_denied",
                       "rift_opening", "rift_active", "rift_closing"]
EXPECTED_ANCHORS = ["fx_core", "fx_rift_origin", "fx_energy_emission", "fx_key_insert", "fx_console", "fx_ground_sigil"]


def plan():
    pairs = [
        (MODEL / "dimension_rifter.geo.json", RES / "geo" / "block" / "dimension_rifter.geo.json"),
        (MODEL / "dimension_rifter.animation.json", RES / "animations" / "block" / "dimension_rifter.animation.json"),
        (MODEL / "dimension_rifter.png", RES / "textures" / "block" / "dimension_rifter.png"),
        (MODEL / "dimension_rifter_glowmask.png", RES / "textures" / "block" / "dimension_rifter_glowmask.png"),
        (KIT / "assets" / "icons" / "dimensional_key_16.png", RES / "textures" / "item" / "dimensional_key.png"),
    ]
    for name in ("assets", "layouts", "animations"):
        pairs.append((KIT / "manifests" / f"{name}.json", RES / "dimension_rifter" / f"{name}.json"))
    manifest = json.loads((KIT / "manifests" / "assets.json").read_text())
    for asset_id, spec in sorted(manifest["assets"].items()):
        pairs.append((KIT / spec["file"], RES / "textures" / "gui" / "dimension_rifter" / f"{asset_id}.png"))
    return pairs


def validate():
    """Contract checks on the sources (ids the Java side relies on)."""
    problems = []
    geo = json.loads((MODEL / "dimension_rifter.geo.json").read_text())["minecraft:geometry"][0]
    if geo["description"]["identifier"] != "geometry.dimension_rifter":
        problems.append("geometry identifier changed")
    bones = {b["name"] for b in geo["bones"]}
    for anchor in EXPECTED_ANCHORS:
        if anchor not in bones:
            problems.append(f"missing FX anchor bone {anchor}")
    anims = json.loads((MODEL / "dimension_rifter.animation.json").read_text())["animations"]
    for name in EXPECTED_ANIMATIONS:
        if f"animation.dimension_rifter.{name}" not in anims:
            problems.append(f"missing animation {name}")
    layouts = json.loads((KIT / "manifests" / "layouts.json").read_text())["layouts"]
    assets = json.loads((KIT / "manifests" / "assets.json").read_text())["assets"]
    sheets = json.loads((KIT / "manifests" / "animations.json").read_text())["animations"]
    for tab in ("navigation", "discovery", "journal", "authorization"):
        for variant in ("standard", "compact"):
            for key, el in layouts[tab][variant]["elements"].items():
                if "asset" in el and el["asset"] not in assets:
                    problems.append(f"{tab}/{variant}/{key}: unknown asset {el['asset']}")
                if "animation" in el and el["animation"] not in sheets:
                    problems.append(f"{tab}/{variant}/{key}: unknown animation {el['animation']}")
    for name, sheet in sheets.items():
        if sheet["asset"] not in assets:
            problems.append(f"animation {name}: unknown sheet {sheet['asset']}")
        if sheet.get("reduced_motion_asset") and sheet["reduced_motion_asset"] not in assets:
            problems.append(f"animation {name}: unknown still {sheet['reduced_motion_asset']}")
    return problems


def main():
    check = "--check" in sys.argv
    problems = validate()
    stale = []
    for src, dst in plan():
        if not src.is_file():
            problems.append(f"missing source {src.relative_to(ROOT)}")
            continue
        data = src.read_bytes()
        if check:
            if not dst.is_file() or dst.read_bytes() != data:
                stale.append(str(dst.relative_to(ROOT)))
        else:
            dst.parent.mkdir(parents=True, exist_ok=True)
            dst.write_bytes(data)
    for p in problems:
        print("ERROR", p)
    for s in stale:
        print("STALE", s)
    if problems or stale:
        print("Dimension Rifter assets: FAILED (run python3 tools/rifter/import_assets.py)" if stale else
              "Dimension Rifter assets: FAILED")
        sys.exit(1)
    print(f"Dimension Rifter assets: OK ({len(plan())} files{' checked' if check else ' written'})")


if __name__ == "__main__":
    main()
