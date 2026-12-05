# Validation Report — RespectCraft Iconic & Vessel Relic Art Package

All **29** relic artifacts (26 iconic artifacts + 3 Infinity Stone vessel variants) were generated and independently validated in the cloud environment.

| Check | Result |
| --- | --- |
| Artifact count | 29 unique silhouettes (26 iconic + 3 Infinity Stone vessel variants: Eye of Agamotto, The Orb, Vision Head Relic). |
| Inventory sprites | 29 transparent 16×16 canonical icons; 29 animated vertical strips with valid `.png.mcmeta` and matching `_static.png` frame-0 references. |
| Blockbench & GeckoLib parity | 29 editable Blockbench 5.0 `.bbmodel` projects and 29 GeckoLib 4.9.x (`1.12.0`) `.geo.json` exports. Verified matching bone counts, cuboid counts, UUIDs, and byte-identical embedded PNGs. |
| UV & Atlas integrity | 64×64 shelf-packed atlases with **zero UV overlap** and zero out-of-bounds face coordinates. |
| Emissive & Tint layers | 29/29 emissive glowmasks (`_emissive.png`) and 29/29 tintable cosmetic masks (`_tint_mask.png`), all dimension-aligned to their base atlas. |
| Animations | 58 unique GeckoLib (`1.8.0`) animation clips (every relic has both a looping `idle` and a bespoke secondary state) authored in both `.animation.json` and `.bbmodel`. |
| Mesh budget | 294 cuboids across 132 descriptive bones. Zero degenerate cubes. |
| Transform & Art notes | All 29 `relic-info.json` files include provisional transforms for `hand_held`, `head_mask`, `chest_wearable`, and `accessory_floating`, plus source inspiration, recognizability, and animation notes. |
| Visual previews | Generated [`CONTACT-SHEET.png`](CONTACT-SHEET.png) and [`previews/MODEL-SHEET.png`](previews/MODEL-SHEET.png) using an independent software 3D renderer reading the delivered `.geo.json` and PNG atlases. |
