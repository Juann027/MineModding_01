# RespectCraft — Iconic & Infinity Vessel Relic Art Package

Standalone, framework-independent artistic asset package containing **29** Minecraft-style relic artifacts (26 iconic relics + 3 Infinity Stone vessel variants) for RespectCraft.

> **Pure Art Deliverable (No Code):** This folder contains only visual assets and provisional artistic metadata (`relic-info.json`, `RELIC-CATALOG.json`). It makes zero assumptions about Java classes, registries, or runtime schemas.

## Browse the Collection

- [`CONTACT-SHEET.png`](CONTACT-SHEET.png) — All 29 16×16 inventory sprites at 4× nearest-neighbor scale.
- [`previews/MODEL-SHEET.png`](previews/MODEL-SHEET.png) — Software-rendered 3D isometric previews of all 29 GeckoLib models.
- [`RELIC-CATALOG.json`](RELIC-CATALOG.json) — Complete index of all artifacts, resource paths, emissive/tintable regions, recommended transforms, and artistic notes.
- [`VALIDATION.md`](VALIDATION.md) — Automated asset integrity report.

## Per-Artifact Folder Layout (`relics/<id>/`)

| Folder / File | Contents |
| --- | --- |
| `inventory/` | 16×16 transparent PNG sprite (animated vertical strip when animated), matching `.png.mcmeta`, and `_static.png` (frame 0). |
| `blockbench/` | Editable Blockbench 5.0 `.bbmodel` (GeckoLib format) with embedded base atlas, descriptive bone hierarchy, per-face UVs, and all authored animations. |
| `geo/` | GeckoLib 4.9.x (`format_version: 1.12.0`) geometry `.geo.json`. |
| `animations/` | GeckoLib (`format_version: 1.8.0`) `.animation.json` containing both `idle` and a bespoke secondary state. |
| `textures/` | 64×64 non-overlapping base atlas `.png`, optional `_emissive.png` glowmask, and optional `_tint_mask.png` cosmetic RNG mask. |
| `relic-info.json` | Provisional artistic specification: source inspiration, recognizability notes, animation intent, emissive/tint regions, and recommended transforms for `hand_held`, `head_mask`, `chest_wearable`, and `accessory_floating`. |

## Included Artifacts (29)

1. **Naruto:** `sharingan_jar`, `mangekyou_sharingan_jar`, `rinnegan_eye`, `shinigami_mask`, `obitos_mask`
2. **Demon Slayer:** `hanafuda_earrings`
3. **Marvel / MCU:** `arc_reactor`, `strange_symbiote`, `super_soldier_serum`
4. **League of Legends:** `threshs_lantern`
5. **Dragon Ball:** `saiyan_hair_strand`
6. **Jujutsu Kaisen:** `inventory_curse`
7. **Attack on Titan:** `titan_serum`
8. **JoJo's Bizarre Adventure:** `stone_mask`
9. **Cyberpunk:** `sandevistan`
10. **Bleach:** `hollow_mask`
11. **Pokémon:** `exp_share`, `lucky_egg`
12. **Hollow Knight:** `weaversong`, `gathering_swarm`
13. **Risk of Rain 2:** `tougher_times`
14. **Lord of the Rings:** `palantir`, `the_one_ring`
15. **Hellraiser:** `lament_configuration`
16. **Adventure Time:** `enchiridion`
17. **Fallout:** `pip_boy`
18. **Infinity Stone Vessel Variants (Additive):** `eye_of_agamotto` (Time Stone), `power_stone_orb` (Power Stone), `vision_mind_stone` (Mind Stone)
