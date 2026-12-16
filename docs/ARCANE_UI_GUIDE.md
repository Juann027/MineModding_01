# Arcane UI — guide (Stage 4.17.1 + Arcane Onboarding & Elemental UI visual milestone)

The K menu uses the **Arcane UI Asset Kit V1** (pixel art delivered by art direction) on top of the procedural Arcane
Interface from Stages 4.15/4.15.1. The kit is **data**: a sprite catalog, theme families in JSON and reusable components
that any section draws with the same code. Without the kit (turned off in the config, missing resource, partial high
contrast) everything falls back to procedural drawing: no component depends on the kit to work.

## Layers and flow

```
ui_kits/arcane_v1/source/        original kit, untouched (PNGs, ASSET-CATALOG.json, concepts, contact sheets, atlases)
        │  tools/arcane/import_kit.py   (the only path; --check in CI)
        ▼
assets/respectcraft/textures/gui/arcane/<category>/<name>.png   141 game textures (cleaned)
assets/respectcraft/arcane/catalog.json                          sizes, nine-slice, anchors, fillRect, animations
assets/respectcraft/arcane/themes.json + themes/<id>.json         families (hand-written) and section → family map
        │  client.holo.ArcaneSkin.reload  (resource reload, F3+T)
        ▼
ui.arcane.ArcaneThemes  (immutable snapshot: catalog + themes + errors)  ── pure, in the SelfTest (ArcaneSelfTest)
        │
client.holo.ArcaneDraw  (components)  →  HoloView / RelicsView / other sections
```

| Package / file | Role |
|---|---|
| `ui.arcane.NineSlice` | Pure nine-slice: native corners, **tiled** edges (last piece cropped), stretched center; `fillPixels` for the bar. |
| `ui.arcane.ArcaneAnimation` | Vertical frame strips with their own sampling (the GUI does not use `.mcmeta`): time in seconds, FPS-independent, `loop`/one-shot, reduced motion = still frame (loop) or nothing (one-shot). |
| `ui.arcane.ArcaneState` | normal/hover/pressed/selected/disabled/locked/equipped/empty states, precedence and mapping for button and socket. |
| `ui.arcane.ArcaneCatalog` | Catalog sprites (`<category>/<name>`, default namespace `respectcraft`). |
| `ui.arcane.ArcaneTheme` | Family: sprites, palette, WORLD/SCREEN presentation, motion; `validate` (sprites, WCAG contrast, alphas). |
| `ui.arcane.ArcaneThemes` | Loads all namespaces (the core first), resolves section → family, player override, cycling. |
| `ui.arcane.RelicLayout`, `RelicSearch`, `AbilityCardState` | Relic board layout, text search and ability card state (pure, in the `SelfTest`). |
| `client.holo.ArcaneSkin` | Client-side visual cache (reloaded with resource packs; errors logged once). |
| `client.holo.ArcaneDraw` | Batched drawing (one `Tesselator` per component, nearest sampling, whole pixels) and the components. |

**Layer order** (back to front): atmosphere → section sigils (kept) → frames/materials → content →
ornaments → animated overlays. Ornaments never sit on top of controls: the crest only appears in the header when it
fits between the title and the buttons; illustrated corners only where the presentation allows and only in the corners.

## Theme families

Six families (`assets/respectcraft/arcane/themes/<id>.json`): Imperial Arcane, Celestial Observatory, Ancient Codex,
Obsidian Reliquary, Alchemical Apparatus, Enchanted Crystal. Default map (`themes.json`): Overview/Skills = Imperial,
Character/Alerts = Celestial, Body = Alchemical, Element = Crystal, Quests = Codex, Bounty/Relics = Obsidian
(`forge` = Alchemical, reserved for the Arcane Forge). The player picks "Auto" (per section) or one family for
everything on the **Arcane** page of Display (`respectcraft-holomenu-client.toml`: `arcaneSkin`, `arcaneTheme`,
`arcaneDecor`).

Fields of a family:

| Field | Use |
|---|---|
| `name` | language key for the name |
| `sprites.frame` | nine-slice frame (showcase panels, previews) |
| `sprites.crest`, `corner` | header crest; illustrated corners (SCREEN only by default) |
| `sprites.material`, `inset` | family material; background of panels/vault (tiled at native size) |
| `sprites.card` | 40×54 ability card (`iconAnchor`, `rankAnchor` from the catalog) |
| `sprites.progress.frame/fill` | progress bar (nine-slice frame across the width + fill cropped to `fillRect`) |
| `sprites.pedestal`, `platform` | showcase pedestal; illustrated platform (SCREEN) |
| `sprites.ritual`, `atmosphere` | ritual circle behind the showcase; board atmosphere |
| `sprites.animations.*` | `ambient` (particles), `select` (selection glow), `awaken` (socket on equip, one-shot), `flow` (charge on the bar), `resonance` (forge, one-shot) |
| `palette` | `accent`, `accent_soft`, `text`, `muted`, `dim`, `glow`, `surface` (the `SelfTest` requires contrast ≥ 7 for text and ≥ 4.5 for secondary text on `surface`) |
| `world` / `screen` | `surface_alpha`, `atmosphere_alpha`, `ornament_alpha`, `illustrated` (WORLD always more translucent than SCREEN) |
| `motion` | `speed` (strip speed), `glow` (glow intensity) |

### WORLD × SCREEN

State and logic are the same (`HoloMenu`); only the presentation changes. **WORLD**: translucent surfaces
(`surface_alpha` 0.45), faint atmosphere, no large illustrated art, sigils kept; in the Relics section the showcase is
**on the left**. **SCREEN**: more opaque surfaces, illustrated corners, illustrated platforms, showcase **on the
right**.

## Components (`ArcaneDraw`)

`nine`, `tile`, `blit`/`anchored`, `icon` (16×16 from the kit), `frame`/`anim` (strips), `panel`, `atmosphere`, `crest`,
`corners`, `socket` (`Tier.PRIMARY` 32, `SECONDARY` 24, `COLLECTION` 22, by state), `button` (`action`, `tab`, `icon`,
`toggle` by state), `progress`, `card`, `pedestal`, `ritual`, `texture16`, `actionButton` (label + optional icon,
click through the `HoloZone`, short "pressed" flash), `iconButton`, palette colors (`text/muted/dim/accent`; high
contrast keeps the menu's colors). Every component returns `false` when it could not draw (kit off, missing sprite,
size too small) and the caller draws the procedural fallback. **Text is never part of the texture**: labels are
drawn on top, shortened with `Ui.fit` and with a tooltip showing the full text.

## Sections

| Section | What it uses from the kit |
|---|---|
| Relics | `RelicLayout` layout (showcase left/right), primary sockets (3 plates I–III) with states and an awaken animation on equip, **Stage 4.18.0:** secondary row (5 `Tier.SECONDARY` sockets i–v, dotted border, group eye; `RelicLayout.secondary`), global/conflict eye (`iconButton` "eye"/"toggle") and sort filter ("filter" icon), favorites shelf in the same row (secondary sockets; **not** an equipment type), vault in collection sockets with selection glow, text search, showcase with panel, ritual circle, pedestal/platform and illustrated socket for the 2D fallback, action/icon buttons, tabs, ability cards and the theme's XP bar with a charge flow when XP changes. |
| Skills | Node base = secondary socket by state (locked, available, purchased, chosen). |
| Quests | Total progress of the open quest on the Ancient Codex bar. |
| Bounty Hunt | The real reward stack in a collection socket on the contract. |
| Alerts | Kit icon per notice category (the glyph stays as fallback). |
| Element | The theme's animated strip around the Element gem. |
| Body & Status | Kit icon by the row's category. |
| Character | The family's pedestal/platform under the player hologram. |
| Overview and all | Board atmosphere, crest in the header, illustrated corners (SCREEN). |
| Arcane Forge | **There is no forge/fusion system** in the mod: only the components (`ritual`, `fusion/illustrated_ingredient`, `forge_resonance`, `forge` family). No forge screen was invented. |

Each section's silhouettes (Stage 4.15.1) remain: the kit goes inside them, never replaces them with a single frame.

## How to

- **New theme family:** create `assets/<ns>/arcane/themes/<id>.json` (fields above; sprites can come from any
  namespace: `other_ns:frames/x`) and list the id in `assets/<ns>/arcane/themes.json` (`themes`; `sections` optional
  to change the map). A resource pack is enough (F3+T reloads). The log says what failed (`Arcane UI: ...`); an
  invalid family is ignored and the section falls back to the default family.
- **New asset pack:** `assets/<ns>/arcane/catalog.json` in the same format as the core's (generated by your own
  script or by hand); the sprites live at `<ns>:<category>/<name>`. Do not edit the core catalog by hand: it is
  generated.
- **New icon:** ASCII mask in `EXTRA_ICONS` of `tools/arcane/import_kit.py` (or a 16×16 PNG in the source kit) and run
  the script; use it with `ArcaneDraw.icon(c, "<name>", ...)`.
- **New relic in the UI:** nothing to do. The section reads everything from the definition (`icon_texture`, `showcase`,
  model, texts, abilities). The ability card icon comes from the ability's optional `icon` field (full 16×16 texture,
  e.g. `"icon": "respectcraft:textures/gui/relic_ability/burst.png"`); without it, the kit icon for the activation type.
- **Showcase model:** `visual.showcase` in the definition (`model`, `scale`, `rotation`, `offset`, `spin`, `pedestal`,
  `accent`); the showcase draws one 3D model at a time (only the chosen copy) and falls back to the enlarged sprite
  without a model.
- **New component:** a static function in `ArcaneDraw` that returns `false` without the kit; pure rules (measurements,
  states) in `ui.arcane` with a case in `ArcaneSelfTest`.
- **New animation:** vertical 16×(16·N) strip in the script (`ANIMATIONS`), with `ticksPerFrame` and `loop` in the
  catalog; draw it with `ArcaneDraw.anim` (respects the family's speed, the motion setting and reduced motion).
- **WORLD/SCREEN style:** only through the family's `world`/`screen` blocks; do not create per-screen branches in the
  views beyond `c.menu.world` for layout.

## Cleanup done on the kit

- Magenta (chroma key) fringe only on the edge pixels of ornaments/illustrated platforms (color of the neighboring
  art; the purple/amethyst of the interior stays).
- Seams of tileable materials smoothed by 1 px.
- The prototype's eight animation strips (all the same orbit) replaced by dedicated strips; the originals stay in the
  source.
- Missing pedestals (Imperial, Codex) generated by luminance remapping; 10 extra icons (equip, unequip,
  deposit, withdraw, sort, toggle, passive, trigger, level, unknown).
- Nearest sampling, whole-pixel destination; the `SelfTest` checks each PNG's size against the catalog.

## Performance

One batch per component; no per-frame allocation in the components (the `SliceSink` is reused); the vault draws only
the visible rows; filtered/sorted lists cached by sync + filters + search; one 3D model in the showcase.

## Arcane Onboarding & Elemental UI (visual milestone after Stage 4.18.0)

A **visual- and client-only** milestone, independent of the mechanical numbering (Stages 4.18.1–4.18.4 stay as they
are). Handoff (Portuguese, archived):
[`HANDOFF_VISUAL_ARCANE_ONBOARDING.md`](archive/pt/handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md).

### Asset integration

```
ui_kits/arcane_onboarding_v1/source/   delivered kit, untouched (85 production PNGs, ASSET-CATALOG.json, previews, SVG concepts, atlases)
        │  tools/arcane/import_kit.py  (same script and same --check as V1: build_onboarding)
        ▼
textures/gui/arcane/elements/<id>_<16|32|64>.png    54 emblems (fringe cleaned; violet art with the strict test)
textures/gui/arcane/rarity/<rarity>.png             6 seals (nine-slice [4,3,4,3]; label always in game text)
textures/gui/arcane/attributes/<attr>_track|_fill   12 bars (nine-slice track [3,1,3,1] + fillRect; cropped fill)
textures/gui/arcane/onboarding/*                    portrait frame, pedestal, frieze, corners, crest, icons, panel, plates
arcane/catalog.json                                 the same generated catalog (V1 + onboarding, 234 sprites)
arcane/presentation.json                            HAND-WRITTEN: Element profiles, reveals by rarity, bars by attribute
```

- The V1 kit remains untouched and is imported as before; nothing from it was regenerated.
- SVG concepts, previews and atlases stay only in the source (composition reference, never a game texture).
- The kit catalog's `rarityOdds` block **is not imported**: odds always come from the server (`ElementOddsSync`).
- **Plate buttons:** the two state textures have different native sizes (96×46 and 96×58) and ornaments outside the
  plate (stars; swirls in "selected"). The importer splits each one into a **plate** (nine-slice, stars erased by
  copying a plain column, so the edges tile cleanly) + up to six anchored **pieces** (left/center/right ×
  top/bottom of the plate, `anchor` field). In game the plate fills exactly the button's logical rectangle at half
  scale, in every state: label and click area never move.
- Magenta fringe: only edge pixels; violet emblems (Crystal, Void, Gravity, Ender, Shadow, Wither, Sculk, Time) and the
  crest use the strict test (`is_chroma_strict`); seals are not cleaned (the outline is the rarity color).

### Emblem conventions

- Sprite `<ns>:elements/<path>_<size>`; `ElementVisual.emblem(id, size)` picks 16/32/64 (the smallest native ≥ the
  requested one).
- **16** on seals/HUD/ribbon (menu header, Element slots in Body & Status, fallback roulette); **32** in the regular UI
  (Overview, slot cards in the Element section, elemental tabs of the Skills tree); **64** in the central manifestation
  of the Element section and in the roulette reveal.
- No art: `ArcaneDraw.emblemOrGem` draws the procedural gem in the Element's color (kit off, or an addon Element with no
  PNG).

### Element visual profiles (`presentation.json` → `elements`)

| Field | Values |
|---|---|
| `emblem` | sprite base (default `<ns>:elements/<path>`) |
| `accent`, `secondary` | manifestation colors (default: the Element's registered color) |
| `motion` | `pulse`, `rise`, `fall`, `sway`, `flicker`, `crackle`, `orbit`, `hover`, `still` |
| `ring`, `ring_speed` | `none`, `single`, `double`, `counter`, `triple`, `broken`; degrees/s (sign = direction) — the existing rune ring |
| `particles`, `particle_count` | `embers`, `drops`, `dust`, `flakes`, `sparks`, `shards`, `bubbles`, `motes`, `ash`, `void`, `orbit`, `runes`, `none`; 0–24 |
| `glow`, `scale` | 0–1.5; 0.6–1.4 |

A single drawer (`ArcaneDraw.manifest`) for all of them: Fire raises embers and flickers, Gravity has bodies in tilted
orbits, Time three counter-rotating rings with dial marks, Lightning a ring that jumps and an emblem that crackles, etc.
**Visual only**: no field is a weakness, affinity, resistance or ability. Procedural particles are limited (≤ 24,
deterministic by time, no per-frame allocation); reduced motion/motion 0 = still composition; high contrast
removes glow and particles.

### Reveal by rarity (`presentation.json` → `rarities`)

`rings`, `burst`, `flash`, `duration`, `orbiters`, `rays`, `sigil`, `stages` (`RarityReveal`). Common/Uncommon: restrained
glow and sparks. Rare/Epic: counter-rotating sigil, orbits and (Epic) rays. Legendary/Mythic: staged choreography
(pulses before settling), more rings, rays and orbits. The "flash" is a local glow limited by the profile and by the
cinematic effects setting — never fullscreen, never post-processing. The `SelfTest` guarantees that the ceremony
never shrinks as rarity goes up. Rarity always comes from the server's character sheet.

### Character creator — Arcane Mirror (`CreatorView.drawMirror`)

Stage: the live 3D player (the same perspective pass as before, equipped relics included) inside the portrait frame,
on the pedestal, with two flattened counter-rotating projection rings. Manifestation on open; golden pulse
on body swap/Random; green pulse on Save. Right column: **only the real options** — the two bodies as cards
(kit icons, selected plate), the mouse wheel switches; a panel with the save hint/status; Back, Random and Save on
plates with the kit icons. Without the kit: the Stage 4.15.1 drawing (`drawProcedural`).

### Birth roulette — Arcane Ritual of Origin (`RouletteView`)

**The wheel is the same** (`PrizeWheel`, geometry, equal slices, pointer, spin, odds written on the slices, the note
"Equal slices · % = real server odds"). Around it: a single panel for result + attributes, a frieze under the title,
the birth crest before the result (spins faster while waiting for the server), the result with a 64 emblem +
manifestation + rarity choreography, a seal with the translated label and the real odds, attributes revealed on the
kit's bars (glow at the tip on each reveal), Spin/Continue/Back on plates (Continue becomes "selected" when the result is
ready). A new spin, and Continue with spins left over, still ask for the second click. To test rare rarities without
changing probabilities: `/respectcraft admin roulette <player> <rarity>` (already existing, permission 2).

### Element section — Elemental Sanctum (`ElementView`)

A prism sanctum with the Element's manifestation in the center (64 emblem, data profile, short rarity choreography on
each visit), the rarity seal + the server's odds, name and description, cards for the primary/secondary slots (32
emblems; the secondary only when unlocked and filled) and the rarity ladder (kit seal on the player's rarity). To see
other Elements: `/respectcraft admin element replace <player> primary|secondary <element>`.

### Other sections and fallback screens

Overview (emblem + seal + kit bars), header ribbon (16 emblem), Body & Status (emblem in the slots), Skills
(emblem on the elemental tab; manifestation in the empty tree). Quests, Alerts, Bounty Hunt and Relics did not change.
The conventional fallback screens (`CharacterCreationScreen`, `BirthRouletteScreen`) use the lightweight adapter
`client.ui.ArcaneGui` (only blits catalog sprites: corners, frieze, pedestal, emblem) — it is not a new framework.

### How to replace or extend the art

- **Replace an emblem:** replace the PNG in the source kit and run `python3 tools/arcane/import_kit.py` (or, in a
  resource pack, override `textures/gui/arcane/elements/<id>_<size>.png` with the same size).
- **Addon Element:** its own catalog `assets/<ns>/arcane/catalog.json` with `elements/<path>_16|_32|_64` and, if you
  want custom motion, an entry in `assets/<ns>/arcane/presentation.json`. No screen changes. With art missing, the log
  warns (`Arcane UI: emblem ... missing`) and the procedural gem appears.
- **Tune a profile/rarity:** edit `presentation.json` (or override fields from a pack: only the listed fields
  change). F3+T reloads.
- **Turn off:** `arcaneSkin = false` (Display → Arcane) returns to procedural drawing on every screen.
