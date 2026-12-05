# Experimental Relic Collection (`respectcraft:experimental`)

Twenty provisional relics used to validate the relic inventory, showcase, attachment, cosmetic and ability frameworks
(Stage 4.17). **Not survival content**: every relic is `dev_only` (no loot table, no natural source), obtainable only
through `/respectcraft relic` dev commands (permission 2).

- `source/` — the delivered art package, kept verbatim (Blockbench projects, GeckoLib geometry, idle animations,
  inventory sprites with `.png.mcmeta`, base/emissive/tint-mask/secondary-mask textures, catalog, previews).
- `pack.json` — how RespectCraft uses the art: rarity, class, mechanics (existing ability types only), RNG ranges,
  cosmetic variants, transform adjustments and texts. Edit this, never the generated files.
- `generated_manifest.json` — hashes of the files written by `tools/relic/import_pack.py` (edit protection).

Install / update: `python3 tools/relic/import_pack.py relic_packs/experimental` (CI: `--check`).
Disable the whole pack: `disabled_packs = ["respectcraft:experimental"]` in `config/respectcraft-relics-startup.toml`
(server and clients). Saved copies are kept untouched and come back when the pack is enabled again.

## Mechanics (honest status)

| Status | Relics |
|---|---|
| **prototype** (real mechanic, provisional numbers) | Clockwork Ventricle (active dash, charges + recharge, fall guard, levels up by dashing), Foldwarden Casket (reactive damage ward storing absorbed force, releases it as absorption at low health; levels up by blocking damage), Thunder Stitch (hit-count resonance burst, two modes: focused / chain), Moonwoven Knot (safe fall distance; speed at night — environmental condition), Borrowed Gills (water movement and underwater mining while in water), Vermilion Oathseed (attack damage that scales with Strength and Charisma) |
| **placeholder** (simple attribute bonus; the concept's own mechanic is NOT implemented) | Tideglass Vial (air reserve; + water movement only with the Water Element), Aeon Prism, Cairn Oracle, Hollow Votive, Pocket Perihelion, Atlas of the Unwalked, Eyebloom Sentinel, Pilgrim's Wick, Bell of Forgetting, Mossbound Teacup, Moth of the Last Dawn, Compass of the Unfound, Mirror of the Unspoken, Threshold Fork |

The original concept of each relic (from the art package) is shown in the K menu under *Lore → Original concept* and
in the language file (`relic.respectcraft.experimental.<id>.concept`).
