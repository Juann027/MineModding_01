# Dimension Rifter — Technical Specification

**Registry name:** `dimension_rifter` · **Mod:** RespectCraft · **Target:** Minecraft Java 1.21.1 · NeoForge · GeckoLib 4.x
**Project format:** Blockbench `geckolib_model`, model type **BLOCK** (block entity), modid `respectcraft`

This package is art only. It contains no Java, block entity, GUI, collision or gameplay code.

---

## 1. Files

| File | Purpose |
|---|---|
| `dimension_rifter.bbmodel` | Editable Blockbench project with the texture embedded, the full rig and all 9 animations |
| `dimension_rifter.geo.json` | GeckoLib geometry (`format_version 1.12.0`, `geometry.dimension_rifter`) |
| `dimension_rifter.animation.json` | GeckoLib animations (`format_version 1.8.0`) |
| `dimension_rifter.png` | 256×256 texture atlas, RGBA |
| `dimension_rifter_glowmask.png` | Emissive mask for GeckoLib `AutoGlowingGeoLayer`: same colours where emissive, transparent elsewhere |
| `renders/` | Front, side, rear, 3/4 front and 3/4 rear renders, plus a contact sheet |
| `previews/` | One GIF per animation, plus `rift_sequence.gif` (idle → opening → active → closing → idle) |
| `generator/` | Reproducible Python generator, validator, renderer and exporter (see §8) |

Suggested resource paths:
`assets/respectcraft/geo/block/dimension_rifter.geo.json`,
`assets/respectcraft/animations/block/dimension_rifter.animation.json`,
`assets/respectcraft/textures/block/dimension_rifter.png` and `..._glowmask.png`.
Use whatever layout your GeckoLib `GeoModel` expects; no renderer contract is assumed.

The geo and animation JSON match what the Blockbench GeckoLib plugin exports from this project. Both were exported from the plugin inside Blockbench Web and compared against the generator output with a canonical SHA-256 digest: the geometry and all 9 animations are identical.

## 2. Dimensions

- Volume: **16 × 32 × 16** Blockbench units (1×1×2 blocks). Ground at Y = 0. Front faces **−Z** (north).
- Rest-pose bounds: X −8…8, Y 0…32, Z −8…8. Every permanent cube stays inside the volume (checked by `check.py`).
- Animated extents stay inside the volume, with one exception: during `interact` the console tips up and briefly reaches Z −8.25.
- Reactor centre: (0, 17, 0).
- Counts: **165 cubes**, **45 bones** (27 animated, 7 FX anchors), one texture atlas.

## 3. Silhouette and sections

| Section | Y range | Contents |
|---|---|---|
| Foundation | 0 – 11 | Obsidian plinth with a recessed cyan inlay band, metal trim, an engraved stone body with gold glyph inlays, four reinforced corner posts with gold caps, cyan side channels between rails, a violet rear vent housing, a deck with a gold sigil, the reactor pedestal/emitter and 4 diagonal conduits. Two gold prongs at the front corners. |
| Control terminal | 4 – 10 (front) | A console tilted 40° toward the player: a holographic glyph display, 4 glyph keys and a gold key/artifact receptacle with a glowing socket |
| Rear arch | 11 – 29.5 (back corners) | Two pylons with cyan channels, gold collars, violet spire gems and brackets that carry the halo. The front is left open, so the core stays visible from the front and from 3/4 views. |
| Dimensional reactor | 10.5 – 24 | A stellated violet/cyan crystal core with polar shell caps, 6 floating shards and 3 nested segmented containment rings at different angles (inner violet, middle magenta, outer cyan) |
| Rift stabilisation | 22 – 32 | A segmented violet halo, 2 rear and 2 front (halo-hung) stabiliser arms, 3 orbiting rune plates, 4 retractable crown petals and the magenta emission aperture ring at the top |

**Curves:** each ring and the halo is built from straight segments, each rotated about the ring centre. This keeps them pure cuboids for GeckoLib. The rings sit on separate radius shells, so they can never intersect, whatever axis they rotate around:
inner 4.35–4.85, middle 5.05–6.05, outer 6.30–6.80 (corner reach ≤ 6.95).

## 4. Bone hierarchy

```text
root
├── foundation
│   ├── base_plating            (plinth, body, posts, caps, console base, rear housing, front prongs)
│   ├── energy_channels         (side + rear emissive channels and rails)
│   ├── control_console         rest rot X −40°, pivot (0, 8.5, −4.5)
│   │   ├── console_display
│   │   │   └── fx_console
│   │   ├── console_glyphs
│   │   └── key_receptacle
│   │       └── fx_key_insert
│   └── lower_mechanisms        (pedestal emitter, conduits)
├── support_frame               (rear pylons, spires, halo brackets) — static
├── reactor                     pivot (0, 17, 0)
│   ├── core_float
│   │   ├── core_inner          (crystal + spindle)
│   │   ├── core_outer          (polar shell caps)
│   │   ├── core_fragments
│   │   │   ├── fragments_a     rest rot X 20°
│   │   │   └── fragments_b     rest rot Z −20°
│   │   └── fx_core
│   ├── containment_ring_inner  rest rot (0, 40, −10)   spins on local X
│   ├── containment_ring_middle rest rot (0, −50, 15)   spins on local X
│   ├── containment_ring_outer  rest rot (0, 0, 8)      spins on local Y
│   ├── stabilizer_rear_east    hinge on pylon, rest pitch −12°
│   └── stabilizer_rear_west
├── upper_assembly
│   ├── upper_halo
│   │   ├── stabilizer_front_east   hinge on halo, rest pitch −70°
│   │   └── stabilizer_front_west
│   ├── rune_plate_01..03       orbit bones (pivot on the Y axis)
│   │   └── rune_plate_0N_face  plate-local tilt (pivot at plate centre)
│   ├── retractable_mechanisms
│   │   └── petal_south / petal_east / petal_north / petal_west   hinge at r = 5, rest tilt −30° (inward)
│   └── aperture_ring
└── fx_anchors
    ├── fx_ground_sigil     (0, 0, 0)
    ├── fx_rift_origin      (0, 29, 0)
    └── fx_energy_emission  (0, 32, 0)
```

Rotations are listed in Blockbench edit space; the exporter converts them to Bedrock/GeckoLib conventions. Every rest pose equals frame 0 of `idle`, so a bone that an animation leaves unkeyed falls back to an idle-compatible pose.

The spec's single `stabilizer_north/south/east/west` set became 2 rear and 2 front stabilisers. Pylons at all four corners would have hidden the core in 3/4 views.

## 5. FX anchors (empty bones, for Calamidade Awakening later)

| Anchor | Parent | Position | Moves with |
|---|---|---|---|
| `fx_core` | core_float | (0, 17, 0) | core levitation and ascent (+1.3 in rift) |
| `fx_rift_origin` | fx_anchors | (0, 29, 0) | static: centre of the crown opening |
| `fx_energy_emission` | fx_anchors | (0, 32, 0) | static: top aperture / beam origin |
| `fx_key_insert` | key_receptacle | (3, 9, −6) | the receptacle socket |
| `fx_console` | console_display | (−1.75, 9, −6) | the holographic display surface |
| `fx_ground_sigil` | fx_anchors | (0, 0, 0) | static: ground sigil centre |

No particles, beams or portal planes are baked into the geometry.

## 6. Animations

| Name | Length | Loop | What it does |
|---|---|---|---|
| `animation.dimension_rifter.dormant` | 8 s | loop | Core sunk −0.5 and dimmed (scale 0.9). Fragments pulled in. Petals closed tighter, arms lowered, runes settled. The shell turns slowly. |
| `animation.dimension_rifter.idle` | 12 s | seamless loop | Core bobs ±0.2 and pulses. The rings spin on their own axes at 720° / −360° / 180° with slight gimbal wobble. Runes orbit and bob out of phase, stabilisers breathe, the aperture turns. |
| `animation.dimension_rifter.interact` | 1.2 s | once | Console tips up 6° with overshoot. Glyph keys pop, the receptacle rises, the core dips and then reacts. The rings kick and realign. Ends in the idle pose. |
| `animation.dimension_rifter.scanning` | 4 s | loop | Stepped alignment: the inner and middle rings lock face-on to the player and the outer ring levels, with holds between steps. Runes index in 120° steps and tilt in, the core spins fast and pulses twice a second. |
| `animation.dimension_rifter.access_granted` | 2 s | once | Rings contract to 0.95 and then expand to 1.06 into a locked formation. The core rises 0.6, petals open in a staggered order, arms lift and runes rise. Returns to idle. |
| `animation.dimension_rifter.access_denied` | 1 s | once | Rings briefly desync, the core jitters a little, petals and arms retract and the receptacle rejects. Everything settles by 0.75 s. |
| `animation.dimension_rifter.rift_opening` | 5 s | hold last frame | ① anticipation (everything sinks and contracts) → ② stabilisers unfold in a stagger → ③ rings accelerate, expand to 1.08 and lift +0.8 → ④ the core ascends +1.3 → ⑤ petals open in sequence and runes rise and tilt in → ⑥ fragments snap into a single plane → ⑦ climax pulse at 4.4 s (core flare, shell burst, aperture flare, arm spike). The last frame is the first frame of `rift_active`. |
| `animation.dimension_rifter.rift_active` | 6 s | seamless loop | Orthogonal gyroscope: inner ring XY plane at 1440°, middle ring YZ plane at −1440°, outer ring 720°. The core holds high and pulses, stabilisers stay extended, petals stay open and runes orbit. |
| `animation.dimension_rifter.rift_closing` | 3 s | once | Rings decelerate, the core descends first, then rings and fragments shrink back. Petals close, runes lower, and stabilisers retract last. Ends in the idle pose. |

Notes:
- Keyframes are linear and baked at 0.1 s through the eased segments (smoothstep, cubic in/out, out-back). GeckoLib then plays them exactly as previewed, with no dependence on easing extensions.
- Spins end on a ring's rotational symmetry (inner and middle rings 180°, outer ring 90°), so every loop is seamless.
- Suggested controller states: `dormant` ⇄ `idle` → `interact` → `scanning` → `access_granted` | `access_denied` → `rift_opening` → `rift_active` → `rift_closing` → `idle`.

## 7. Texture

- **Atlas:** 256×256. **Texel density:** a constant 2 px per unit (32 px per block face), applied to every face.
- 228 packed regions with a 1 px extruded gutter to stop sampling bleed. About 33% of the atlas height is used, which leaves room for later detail; 512×512 wasn't needed.
- Faces that are never visible (cube bottoms on the ground, faces buried in other cubes) have no UV, so they don't render.
- **Palette:** obsidian `#171923`, arcane metal `#303647`, highlight `#657084`, ancient gold `#B29A65`, cyan `#48E4FF`, violet `#8756E8`, magenta `#D35DF5`. Every colour is a hand-picked palette ramp; there's no noise or blur.
- **Materials:**
  - stone: ashlar blocks, lit top lips, mortar, 2-px clusters, hairline cracks, carved or gold-inlaid glyphs.
  - metal: tonal bands, one directional streak, recessed panels, rivets, bevel light from the top-left.
  - gold: grooves and studs.
  - energy: graded core lines.
  - Special materials: holographic glass, sigil deck, vent slits, socket and emitter rings.
- **Emissive:** about 5.7% of the used pixels. Only energy channels, runes, console glyphs, ring inlays, crystals and the aperture glow. The stone and metal mass stays dark, so the glow has contrast.

## 8. Reproducing and validating (`generator/`)

```bash
python3 rifter.py           # geometry, rig, texture atlas + glowmask, animations -> out/*.bbmodel/png
python3 export_geckolib.py  # out/*.geo.json, out/*.animation.json (plugin-identical)
python3 check.py            # bounds, pixel-size and OBB clipping validation for every animation
python3 make_previews.py    # renders + GIFs
```

- `paint.py`: the procedural pixel-art painter. `fk.py`: forward kinematics, which matches Blockbench's preview exactly (spot-checked against Blockbench Web). `render.py`: the software preview renderer.
- `check.py` results:
  - 0 cubes outside the volume and 0 non-pixel-aligned sizes.
  - **0 clipping pairs** across all 9 animations (OBB SAT, 0.05 s steps).
  - Every intended contact (hinges inside pylons and the halo, the console seated in the body) is reported at rest and excluded.
- **BbForgeVersionPro wasn't available in this session.** Its geometry, texture and density validators weren't run; `check.py` covers bounds, texel density, clipping and loop seams instead.
- **Regeneration safety:** the generator only writes to `out/`. It never opens or overwrites a `.bbmodel` you've edited by hand. If you edit the model in Blockbench, treat that file as the source of truth, and don't regenerate over it without merging your changes back.
