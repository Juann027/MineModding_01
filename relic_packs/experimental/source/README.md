# RespectCraft Experimental Relic Collection

Twenty original inventory sprites and wearable or floating models for RespectCraft’s Minecraft 1.21.1 art pipeline. The collection draws on the pixel density, compact silhouettes and selective emissive treatment of [Relics by Octo-Studios](https://github.com/Octo-Studios/relics/tree/1.21.1).

## Find an asset

Open [CONTACT-SHEET.png](CONTACT-SHEET.png) to browse the collection. [RELIC-CATALOG.json](RELIC-CATALOG.json) indexes every relic by ID and includes lore, suggested rarity, a potential mechanic, resource paths and provisional placement. Each relic also has a self-contained `relic-info.json`.

| Location | Contents |
| --- | --- |
| `inventory/` | Canonical transparent PNG. Animated items include a vertical 16 × 16 frame strip, matching `.png.mcmeta` and a separate static frame. |
| `blockbench/` | Editable project with an embedded base atlas, named cubes, groups and any authored idle keyframes. |
| `geo/` and `animations/` | GeckoLib geometry and looping idle animations where applicable. |
| `textures/` | Base atlas and optional emissive and tint layers. |
| `previews/` | Model, mannequin, equipment, cosmetic and motion sheets plus individual studies. |

## Open and edit in Blockbench

1. Use Blockbench 5.x with the GeckoLib Models & Animations plugin installed and enabled. Open a `.bbmodel` with **File → Open Model**. The project includes its own base texture and uses per-face UVs.
2. In **Edit**, select a cube or group in the Outliner to inspect geometry, UVs or pivots. The flat base atlas is also provided separately at its native resolution.
3. In **Animate**, select `animation.<relic_id>.idle` and play or scrub the timeline. Ten projects contain an idle. The same clip ID appears in the separate GeckoLib animation JSON.
4. After editing a texture in Blockbench, export it to the matching `textures/` path and save the project so its embedded copy matches. Maintain the 32 × 32 atlas and update any corresponding layer masks if the UV layout changes. When re-exporting geometry, keep the geometry identifier listed in `relic-info.json`.

## Use the resource files

The tree is a delivery layout. The catalog paths are relative to this folder. For a future integration, map the exported geometry, animation and texture paths to asset locations under the chosen mod namespace and use the listed resource identifiers. Place each animated inventory PNG beside its matching `.png.mcmeta` in the item texture location. Use `_static.png` for a single-frame reference or thumbnail. Select nearest-neighbor sampling and preview the icons at native 16 × 16 as well as at integer magnification.

The art targets a NeoForge 21.1.267, Java 21 and GeckoLib 4.9.x pipeline. The accompanying JSON describes provisional placement and art intent. Suggested mechanics are catalog descriptions. Attachment mapping, variant selection, texture composition and gameplay belong to the eventual integration.

## Place a relic on the player

The previews use the classic Minecraft mannequin with 4-pixel-wide arms, 8 × 8 × 8 head and 8 × 12 × 4 torso. The feet are at Y = 0 and the top of the head is at Y = 32. There are 16 model units per Minecraft block. In the Blockbench and attachment-preview coordinate system, +X points to the player's left, +Y points up and −Z points forward. Right and left refer to the wearer.

In each attachment definition, `reference_anchor` is the mannequin-space rest position and `local_position` is the authored offset relative to that anchor. Scale the model around its root at (0, 0, 0), rotate about X, then Y, then Z by the listed degrees and translate by the anchor and offset. Use the corresponding moving part when integrating an anchor on a live skeleton. The floating anchors describe independent rest positions. GeckoLib geometry stores the reflected X coordinate and uses the Bedrock export angle convention. The attachment values describe the pose in the stated preview axes. Map them through your renderer or transform stack.

The four [equipment combinations](previews/COMBINATION-SHEET.png) space the relics across the head, torso, limbs, back or floating anchors. Treat those examples as starting points for visual placement when three slots are in use. The mannequin has a neutral stance. Held items, armor, slim arms and player poses change the available clearance.

## Read the texture layers

| Layer | Artistic use |
| --- | --- |
| Base `.png` | Painted material ramps and baked pixel details. All occupied atlas texels are opaque. The base texture can be rendered by itself. |
| `_emissive.png` | Optional color and alpha for a selective fullbright pass, aligned to the base atlas. Use the regions listed in the catalog. To display an emissive cosmetic variant, apply the same masked color transformation to its relevant emissive texels. |
| `_tint_mask.png` | White pixels with alpha mark tintable accents. Retain the source shading and leave unmasked materials at their canonical colors. |
| `_tint_mask_secondary.png` | Separate chamber-enamel region on Clockwork Ventricle. This can vary independently from the pressure crystal. |

The masks are artistic resources for future deterministic per-instance cosmetic variation. A renderer can choose from the listed swatches with a stable instance seed and compose or cache the result at atlas resolution. [Accent palette studies](previews/COSMETIC-SHEET.png) show the canonical atlas and two example treatments for six relics. Emissive layers are optional and the base art uses ordinary texture sampling.

## Preview and validation index

- [Inventory sheet](CONTACT-SHEET.png) and [sprite animation strips](previews/INVENTORY-MOTION-SHEET.png)
- [Model sheet](previews/MODEL-SHEET.png), `previews/individual/` and [GeckoLib motion studies](previews/MOTION-SHEET.png)
- [Attachment sheet](previews/ATTACHMENT-SHEET.png), `previews/player-attachments/` and [three-relic combinations](previews/COMBINATION-SHEET.png)
- [Cosmetic studies](previews/COSMETIC-SHEET.png)
- [Validation report](VALIDATION.md)
