# Relic development guide (Stage 4.14)

How to create a new relic in RespectCraft's **Relic Framework**. A relic is **data** (a JSON file) + at most one new
ability type in Java + its own assets. Everything that is per-copy (rolls, origin, seeds, XP, cooldowns) is generated on
the server and lives on the stack itself (`ItemStack`), never in a per-copy file.

Quick read of the model:

| Concept | Where | What it is |
|---|---|---|
| Definition | `data/<ns>/relics/<path>.json` → `relic.RelicDefinition` | the type: rarity, rollable stats, abilities, stacking, visuals… |
| Copy | Data Component `respectcraft:relic` on the item `respectcraft:relic` → `relic.RelicInstance` | unique id, origin, mechanical seed, cosmetic seed, rolls, XP, state |
| Collection | attachment `respectcraft:relics` → `relic.RelicLoadout` | stored collection (configurable capacity) + **8** slots (3 primary + 5 secondary, Stage 4.18.0) + pending queue |
| Owner | `relic.RelicService` | the only one that equips, stores, applies effects, grants XP and syncs |

Rules that apply to every relic:

- **Server-authoritative.** The client only requests (`RelicNetworking.ActionRequest`/`ActivateRequest`) and shows caches.
- **Never rerolls.** Rolls are born from the mechanical seed at generation; equipping, moving, logging out, restarting,
  changing dimension or opening the K menu never touch them. A new stat in a new version of the definition is rolled
  **only for that stat**, deterministically (`RelicMigration`); a removed stat stays stored.
- **At most eight equipped** (Stage 4.18.0: three primary I–III + five secondary i–v), many stored (including
  duplicates). A stored relic has no effect at all. The definition says which categories it fits (`equip`).
- **Exclusive collection** (4.18.0): relics and materials live in the K menu vault, never in the regular inventory. A
  stack that reaches the inventory (loot, `relic item`, old saves) moves into the vault on its own; vault full =
  persisted **pending queue**, which enters when there is room.
- **Nothing disappears silently.** With no room, the copy waits in the pending queue (or the operation is refused with a message); the collection is kept on death; an
  unknown type (removed definition) stays intact and reappears when the definition comes back.
- **Origin** (`origin`) is lore: a string of digits (leading zeros preserved, up to 64 digits). It is not a dimension,
  does not open a portal, does not change gameplay.

---

## Step 1 — Define the concept and the classification

Write in one sentence what the relic does and choose:

- `rarity`: `common`, `uncommon`, `rare`, `epic`, `legendary`, `mythic` (presentation and pools only; it is **not** quality).
- `classification`: free text (`power`, `defense`, `mobility`, `utility`…) used by synergies, `equipped_with`
  conditions and exclusive groups. A new class needs the key `relic.respectcraft.class.<id>` in `en_us.json`.

Rarity, **intrinsic quality** (how good this copy's rolls were), **progression** (level/XP, optional) and
**specialization** (future) are separate axes: never derive one from another.

### Slot and material type (Stage 4.18.0)

Two **independent** axes, both optional:

- `kind` (material classification): `complete` (default), `functional_material` (usable on its own and a future
  ingredient), `fragment`, `crafting_material` (crafting only: **never** equips or has abilities; inspectable in the
  menu), `fusion_catalyst`.
- `equip` (eligibility): shorthand `"primary"`, `"secondary"`, `"both"` or `"none"`, or an object:

```json
"equip": {
  "slots": ["secondary", "primary"],
  "secondary": { "stacking": { "policy": "additive", "max_copies": 3 }, "conditions": [ { "type": "night" } ] }
}
```

  `slots` is also the preference order of the Equip button. Without `equip`, the `kind` default applies (complete and
  functional material = both; fragment, catalyst and crafting-only material = none). Each category can have its own
  `stacking` (`max_copies` ≤ 3 primary / ≤ 5 secondary) and **adds** its own `conditions` to the general
  `equip_conditions`. `unique` applies to the whole loadout; the other policies count copies within the category.
  Effects and modifiers of a definition equipped in both categories are grouped by category.
- `material` (extension point, nothing consumes it yet): `tags` (ingredient groups, e.g. `"cosmic_gem"`) and `set`
  (a set that forms an artifact). The Arcane Forge (4.18.2) and fusion (4.18.3) will read from here.

Development fixtures: `respectcraft:dev/materials/*` (crafting-only material, fragment, catalyst, secondary functional
material with a passive).

## Step 2 — Create the definition JSON

File `src/main/resources/data/respectcraft/relics/<path>.json` and one line in `data/respectcraft/relics/index.json`
(`"relics": [..., "<path>"]`). The JSON `id` must be `respectcraft:<path>`. Another mod/namespace calls
`Relics.bootstrapNamespace(ns, anchorClass)` in its own initialization.

Minimal skeleton:

```json
{
  "id": "respectcraft:minha/reliquia",
  "version": 1,
  "rarity": "rare",
  "classification": "utility",
  "stats": [],
  "abilities": [],
  "stacking": { "policy": "unique" },
  "acquisition": { "pools": [ { "pool": "respectcraft:dev", "weight": 1 } ], "dev_only": true },
  "visual": { "icon": 0, "elements": [] }
}
```

Top-level fields (all optional except `id`): `version`, `rarity`, `classification`, `kind`, `equip`, `material`, `stats`, `abilities`, `stacking`,
`equip_conditions`, `synergies`, `conditional`, `progression`, `acquisition`, `origin`, `cosmetic`, `visual`,
`quality_bands`. The codec rejects the whole definition (with the reason in the log and in `/respectcraft relic validate`) if anything
is invalid: duplicate id, referenced stat that does not exist, bounds that do not contain the range, invalid color…

Bump `version` when you add stats to a relic that has already been handed out (old copies gain only the new stats).

## Step 3 — Configure the RNG of each property

Each entry in `stats`:

| Field | Default | Use |
|---|---|---|
| `id` | — | `[a-z0-9_]+`; visible name in `relic.respectcraft.stat.<id>` |
| `numeric` | `decimal` | `integer` rolls integers with equal chance per step (before the distribution) |
| `min`, `max` | — | rollable range (`min == max` = fixed, outside quality) |
| `better` | `higher` | `lower` for cooldowns, hits required… (q = 1 is always the **best** value) |
| `distribution` | `standard` | preset (`standard`, `generous`, `steady`, `uniform`) or object (below) |
| `weight` | 1 | weight of the stat in intrinsic quality (0 = does not count) |
| `group`, `correlation` | —, 0 | stats in the same group pull toward a shared roll (0..1) |
| `floor`, `ceiling` | ½·min, 2·max | **safety bounds** of the effective value (after level, attributes, conditions, synergies) |
| `scaling` | `[]` | `[{ "attribute": "strength", "per_point": 0.06, "mode": "multiply" }]`; `mode: add` adds directly |
| `per_level` | 0 | relative improvement per progression level (0..0.5) |
| `unit` | `""` | `%` (value 0..1 shown ×100), `s`, `m`… |

Distributions as objects (`"type"` required):

```json
{ "type": "uniform" }
{ "type": "skewed", "exponent": 2.0 }                       // >1 pulls toward bad values
{ "type": "banded", "bands": [ { "from": 0.0, "to": 0.6, "weight": 62 }, { "from": 0.6, "to": 1.0, "weight": 38 } ] }
{ "type": "discrete", "steps": [ { "q": 0.0, "weight": 75 }, { "q": 1.0, "weight": 25 } ] }
{ "type": "fixed", "q": 1.0 }
```

Attributes accepted in `scaling` (the profile's): `strength`, `agility`, `vigor`, `intelligence`, `charisma`, `luck` (or the
ids `forca`, `agilidade`…). Scaling counts points above the base (3); the total multiplier stays within [-50%, +200%].

Order of the effective value (`RelicMath.effective`, shown in the K menu tooltip):
`rolled → level (per_level) → attributes (multiply, then add) → conditionals → synergies → bounds [floor, ceiling]`.
For `better: lower` every improvement divides (`v / (1 + k)`), and it never goes negative.

Quality bands: `quality_bands` (`[{ "id": "fine", "min": 0.5, "color": "#7FE0FF" }]`, the first one starts at 0).
Default: flawed 0 · standard .25 · fine .5 · superior .7 · exceptional .85 · perfect .97. The values and bands of the
prototypes are **representative, not final**.

Check the distribution before publishing:

```
/respectcraft relic report respectcraft:minha/reliquia 5000 [seed]
```

(minimum, p10, median, p90, maximum and mean of each stat, % per quality band and "all rolls within bounds").

## Step 4 — Abilities

Each entry in `abilities`:

| Field | Use |
|---|---|
| `id`, `type` | local id and the type registered in `RelicAbilityTypes` (`respectcraft:attribute_bonus`, `resonance`, `kinetic_ward`, `ward_release`, `phase_dash`) |
| `activation` | `passive`, `active` (slot key), `reactive` (event), `toggle` (key turns it on/off) |
| `trigger` | reactive: `damage_taken`, `damage_dealt`, `kill`, `fall`, `jump` |
| `conditions` | reusable conditions (below); all of them must hold |
| `cooldown_stat`, `charges_stat` | stats that give the cooldown (s) and the number of charges |
| `unlock_level` | progression level that unlocks it |
| `modes` | modes switched with Shift + slot key (name in `<ability key>.mode.<mode>`) |
| `exclusive_group` | among several equipped relics, only the first one of the group acts |
| `params` | free text for the handler (`key_stat` picks the main copy when there are duplicates) |
| `player_animation` | `PlayerAnimations` id played on activation (by the `PlayerAnimationService`) |
| `icon` | Stage 4.17.1, optional, visual only: full 16×16 texture of the ability card in the K menu (e.g. `respectcraft:textures/gui/relic_ability/burst.png`); without it the card uses the Arcane UI icon for the activation type |

Conditions (`"type"`): `health_below`/`health_above` (`fraction`), `sneaking`, `sprinting`, `moving`, `airborne`,
`in_water`, `dimension` (`id`), `biome` (`id` or `tag`), `time` (`of`: `day`/`night`), `nearby_entities` (`radius` ≤ 32,
`min`, `hostile_only`), `attribute` (`attribute`, `min`), `equipped_with` (`relic` or `classification`), `not`
(`condition`). Conditional stat bonuses: `"conditional": [{ "stat": "...", "bonus": 0.25, "conditions": [...] }]`.
Synergies: `"synergies": [{ "classification": "defense", "stat": "cooldown", "bonus": 0.15 }]` (total ≤ 50%).

New ability type (Java, server): implement `relic.ability.RelicAbilityHandler` and register it in
`RelicAbilityTypes.bootstrap()`:

- `modifiers(ctx)` → **transient** attribute modifiers (`respectcraft:relic/...`, reapplied by
  `RelicService.refreshModifiers`, never saved);
- `tick(ctx)` → every 10 ticks while the relic is equipped;
- `react(ctx, trigger)` → events (`RelicTrigger.setAmount` changes the damage);
- `activate(ctx)` → key; return a `RelicRules.Result`;
- `unequipped(ctx)` → cleanup.

Use only `ctx.stat(...)` (already aggregated across copies and bounded), `ctx.onCooldown/startCooldown`, `ctx.state/setState`,
`ctx.awardXp(source, amount)` and `ctx.pulse(...)` ("activated" visual state). Damage dealt by a relic goes through
`RelicService.relicDamage(...)` (it does not trigger other reactions) with its own damage type. Never keep world state
in `static`. Write the ability text in `<relic key>.ability.<id>` and `.desc`.

## Step 5 — Stacking and duplicates

`stacking`: `policy` = `unique` (default: one per player), `additive`, `multiplicative`, `best_only`, `diminishing`
(`falloff` per extra copy), `custom` (the handler decides); `max_copies`; `exclusive_group` (different types that cannot
be equipped together). A `better: lower` stat never adds up: the best copy wins. Stored duplicates are full copies
(with their own rolls) and the K menu compares them.

## Step 6 — Progression (optional)

Without `progression` the relic stays at level 1 and the menu does not show level/XP.

```json
"progression": {
  "max_level": 10, "base_xp": 60, "growth": 1.3,
  "ranks": [ { "id": "dormant", "level": 1 }, { "id": "awakened", "level": 10 } ],
  "sources": { "damage_prevented": { "xp_per_unit": 2, "min_amount": 1, "cooldown_ticks": 10, "cap_per_minute": 80 } }
}
```

XP only comes from `ctx.awardXp(source, amount)` with a declared source (anti-farm: minimum, interval and per-minute cap).
Nothing is destructive: dismantling, fusing, awakening and rerolling are future extension points (see handoff); they do not exist.

### Stage 4.18.1 — mastery, specialization, scaling (full reference in the 4.18.1 handoff)

```json
"progression": {
  "max_level": 10, "curve": "table", "table": [40, 60, 90, 120, 160, 200, 250, 300, 360],
  "ranks": [ { "id": "initiate", "level": 1 }, { "id": "adept", "level": 5, "name": "Adept" } ],
  "sources": {
    "damage_dealt": { "xp_per_unit": 1, "cooldown_ticks": 10, "cap_per_minute": 90, "cap_per_hour": 2400, "per_target_cap": 40 },
    "kill": { "xp_per_unit": 6, "cooldown_ticks": 0 },
    "quest_completed": { "xp_per_unit": 50, "cooldown_ticks": 0, "allow_idle": true }
  },
  "gates": [ { "level": 4, "requires_specialization": true } ],
  "specializations": { "unlock_level": 3, "paths": [
    { "id": "edge", "tier": 1 }, { "id": "bulwark", "tier": 1 },
    { "id": "edge_mastery", "tier": 2, "level": 6, "requires": [ "edge" ] } ] },
  "modifiers": [
    { "stat": "force", "mode": "relative", "value": 0.04, "scale": "per_level" },
    { "stat": "force", "mode": "relative", "value": 0.5, "scale": "once", "specialization": "edge" },
    { "stat": "force", "mode": "relative", "value": -0.25, "scale": "once", "specialization": "bulwark" },
    { "stat": "cooldown", "mode": "relative", "value": 0.2, "scale": "once", "rank": "adept" }
  ],
  "visual_stages": [ { "id": "awake", "level": 5, "emissive": 1.8, "tint": "#FFC861", "tint_strength": 0.5 } ]
}
```

- Ability unlocked by progress: `"requires": { "level": 3 }` (or `rank`, `specialization`, `not_specialization`,
  `abilities`, `conditions`, `any_of`). The server refuses a locked activation; the key uses the unlocked actives.
- Attribute scaling of a stat: `"attribute_scaling": { "terms": [ { "attributes": { "strength": 1 }, "mode":
  "relative", "formula": { "type": "offset", "pivot": 3, "per": 0.06 } } ], "relative": [ -0.3, 0.6 ] }` (owner `RELIC`
  of `scaling`; bounds required). Integer stat: `"numeric": "integer", "rounding": "floor"`.
- Event sources: `damage_dealt`, `damage_taken`, `kill`, `boss_damage`, `boss_kill`, `ability_used`, `advancement`,
  `dimension_entered`, `quest_completed`; handler sources: `damage_prevented`, `heal_ally` or any id via `ctx.awardXp`.
- Without `progression`: the previous behavior (level 1). Rolls never change with level, path, stage or slot.
- Active with values fixed at activation: type `respectcraft:timed_buff` (`attribute`, `stat`, `duration_stat`,
  `operation`, `scale`). Passives are dynamic.
- Check with: `/respectcraft relic thresholds <relic>`, `progress <slot>`, `calc <slot> [stat]`, `xptest <slot> <source> <n>`.

## Step 7 — Physical visuals

Your own assets (never copy models/textures from another project):

- GeckoLib model `assets/<ns>/geo/relic/<name>.geo.json` (model origin = anchor point; front = -Z, Y up);
- base texture, **tint mask** (white where the copy's color goes; the renderer multiplies by the color from the cosmetic
  seed, with no per-copy PNG) and an optional emissive.

`visual.elements[]`: `id`, `anchor` (`head`, `neck`, `chest`, `back`, `waist`, `left/right_shoulder`, `left/right_arm`,
`left/right_wrist`, `left/right_leg`, `float`, `orbit`, `socket` + `socket`), `fallback`, `model`, `texture`, `tint_mask`,
`emissive`, `offset` (px, Blockbench convention: +X = wearer's right, +Y = up, -Z = front), `rotation` (degrees),
`scale`, `motion` (`bob`, `spin`, `orbit_radius`, `orbit_speed`), `particles` (`type`, `interval`, `tinted`), `detail`
(`low`/`medium`/`high`: minimum quality in the client config). At the top level: `icon` (item icon index, override
`respectcraft:relic_icon`), `render_distance`, `conflict` (`shift`, `fallback`, `hide` — two elements at the same point;
never turns off gameplay). The equipped slot does **not** decide placement: the element always goes to its own anchor.

`cosmetic`: `gem`/`secondary` (`#RRGGBB`), `hue_range` (≤ 60°), `saturation_range`/`brightness_range` (≤ 0.5),
`particle_range`, `variants` (`id`, `weight`, optional colors), `quality_glow`. The appearance comes only from the cosmetic seed
(`RelicCosmeticDef.resolve`): subtle and always the same for the same copy. Preview variations with
`/respectcraft relic variants <relic> <n> [seed]`.

Elements follow the `PlayerModel` parts (which the GeckoLib rig updates): walking, sneaking, swimming and the combat
animations. New socket: `RelicAnchors.registerSocket(name, part, position)` on the client.

The prototype assets are generated by `tools/relic/make_relic_assets.py` (hash-protected; `--check` in CI).

## Step 8 — Text and acquisition

`en_us.json` (the only language file): `relic.<ns>.<path with dots>` (name), `.desc`, `.ability.<id>`(`.desc`,
`.mode.<mode>`), stats, classes, variants, ranks and new bands.

Acquisition: `acquisition.pools` (`pool` + `weight`) and `dev_only` (default `true`: kept out of every survival
source). Sources call `RelicAcquisition.pick(pool, random, allowDevOnly)` and `RelicAcquisition.create(...)`
(fires `RelicAcquisition.Created` on the NeoForge event bus) or the loot function `respectcraft:roll_relic`
(`relic` or `pool`, `allow_dev`). The stack only gets its copy when it reaches a player (on the server). **No relic
is in survival loot today**; WorldForge (and other generators) come in through this same API, with no dependency.

## Step 9 — Testing

```
/respectcraft relic validate                         # definitions and ability types
/respectcraft relic give <relic> [n] [player]        # new copies straight into the collection (full = pending queue)
/respectcraft relic item <relic> [player]            # physical stack in the inventory (the exclusive collection absorbs it on the next tick)
/respectcraft relic storage [player]                 # collection, slots (category/numeral) and pending queue
/respectcraft relic loadout [player]                 # eight slots, visibility and conflict mode
/respectcraft relic migrate [player]                 # reruns the login migration (idempotent) and shows the report
/respectcraft relic inspect held|slot <n>|stored <i> # rolls, quality, effective values (layers), state
/respectcraft relic equip <i> [slot 1-8] · unequip <slot> · move <from> <to>
/respectcraft relic visibility all|primary|secondary|slot <n>   # toggles visuals (never gameplay)
/respectcraft relic conflict per_relic|shift|hide|fallback      # owner's anchor conflict resolution
/respectcraft relic activate <slot> [alternate]      # tests the ability without a key
/respectcraft relic xp <slot> <amount>               # progression
/respectcraft relic report <relic> <samples> [seed]
/respectcraft relic variants <relic> <n> [seed]
```

A new pure rule goes into `selftest.RelicSelfTest` (runs in `/respectcraft selftest` and in the smoke test). Check the
visuals in a real client (third person, sneaking, armor, another player) and the **Relics** section of the K menu.

---

# Stage 4.17 — Content packs, animated inventory and importer

Since 4.17 relics can arrive in **content packs** (e.g. `respectcraft:experimental`, the 20 experimental
relics). The core never names a pack relic: the index `data/respectcraft/relics/index.json` only lists the
**pack** (`"packs": ["experimental"]`) and the pack file (`data/respectcraft/relics/packs/<pack>.json`, generated)
lists the relics.

## Adding a relic (importer flow)

1. Put the artist's folder in `relic_packs/<pack>/source/relics/<id>/` with `relic-info.json` (same format as the
   experimental pack: `resources` with `inventory`, `inventory_animation_metadata`, `geometry`,
   `geometry_identifier`, `animation`, `idle_animation_identifier`, `textures.base|emissive|tint_mask|secondary_tint_mask`;
   `attachment` with `anchor`, `reference_anchor`, `local_position`, `rotation_xyz_degrees`, `uniform_scale`).
2. Add the `<id>` entry to `relic_packs/<pack>/pack.json` → `relics`: `rarity`, `classification`, `status`
   (`functional` | `prototype` | `placeholder` | `concept`), `effect` (text), `stats`, `abilities` (registered types
   only: `respectcraft:attribute_bonus`, `phase_dash`, `kinetic_ward`, `ward_release`, `resonance`), optional
   `progression`, `ability_text` (`{"<ability>": ["Name", "Description"]}`), `modes`, `particles`, `visual` (`anchor`,
   `offset_adjust`, `motion`, `detail`), `showcase` (`mode`, `spin`, `scale`, `rotation`, `offset`, `accent`, `pedestal`),
   extra `cosmetic`/`variants`.
3. Run `python3 tools/relic/import_pack.py relic_packs/<pack>` (validates and installs). `--validate` only checks;
   `--check` is the CI mode. A 21st relic does **not** require changing `RelicsView`, the renderer, the core or the index.

The importer checks: geometry identifier (`geometry.<id>`), base texture size = size declared in the
geometry, masks/emissive of the same size, 16 px wide sprite (vertical strip of frames with a valid `.png.mcmeta`:
indices within the strip, times > 0), bones referenced by the animation exist in the geometry, bone parents
exist, known anchor, and the fields referenced by abilities (`cooldown_stat`, `charges_stat`, `params.stat`)
exist. Error = nothing is written.

Generated (do not edit by hand; `generated_manifest.json` keeps the hashes, manual edits are refused without `--force`, which
copies to `.backup/`): `assets/<ns>/textures/item/relic/<pack>/<id>.png(.mcmeta)` (icon),
`models/item/relic/<pack>/<id>.json`, `geo/relic/<pack>/<id>.geo.json`,
`animations/relic/<pack>/<id>.animation.json`, `textures/relic/<pack>/<id>[_emissive|_tint_mask|_tint_mask_secondary].png`,
`data/<ns>/relics/<pack>/<id>.json`, `data/<ns>/relics/packs/<pack>.json` and the pack's keys in `en_us.json`
(only its own; the others stay intact).

A new pack from scratch: `python3 tools/relic/import_pack.py --scaffold <delivered folder> relic_packs/<new>` (copies the source,
creates `pack.json` with a suggested rarity and status `concept`), add `"<new>"` to `packs` in the index and run the
importer.

## Artist coordinates → renderer

Pack convention (artist preview): +X = wearer's **left**, +Y = up, −Z = front, 16 px/block, feet
at y = 0, rotation X → Y → Z at the root, uniform scale. The importer adds `reference_anchor + local_position`, converts to
vanilla model space (`y = 24 − y`), subtracts the vanilla part's pivot and the RespectCraft anchor point (table in
`relic.RelicAnchor`, the single source; the importer reads it from the Java) and writes the `offset` in the definition's convention (+X = wearer's
right, +Y = up, −Z = front). Rotation `(a, b, c)` → `(a, −b, −c)` (the renderer applies Z·Y·X after GeckoLib's
mirror). Pack anchors → RespectCraft anchors: `face`, `neck`, `chest`, `back`, `waist_left|right` →
`left_waist|right_waist`, `shoulder_left|right`, `left|right_wrist`, `float_left|right`,
`float_above_left|right_shoulder` → `float_left_shoulder|float_right_shoulder`. Fine tuning without touching the source:
`visual.offset_adjust` in `pack.json`.

## Icon, model, animation, variants

- **Icon**: `visual.icon_texture` (`respectcraft:item/relic/<pack>/<id>`) = atlas texture + item model with the
  same id. The `respectcraft:relic` item resolves the model from the stack's definition (`client.relic.RelicIcons`), so the
  PNG + `.png.mcmeta` animates in the inventory, in hand and in the K menu. Changing the icon = replacing the PNG and running the importer.
- **Model**: `elements[].model` (GeckoLib). **Idle animation**: `elements[].animation` (`file`, `idle`, `speed`),
  played by `client.relic.RelicAnimator` (client clock + the copy's phase; re-equipping never restarts it; numeric
  keyframes with linear interpolation — molang/catmullrom are not supported). Can be turned off on the client
  (`respectcraft-relics-client.toml`, `animate`).
- **Showcase** in the K menu: `visual.showcase` (3D model of the first element, framed by the model's bounds; `scale`,
  `rotation`, `offset` only correct it; `mode: sprite` shows the enlarged icon).
- **Variants/cosmetic RNG**: `cosmetic.variants` (the importer creates `canonical` + one per `palette_suggestions`,
  weights in `defaults`), `cosmetic.tint_mode: colorize` (only the texels of the primary/secondary masks change hue and
  saturation, the artist's brightness stays; the emissive gets the same transformation). Composed once per appearance in a
  bounded cache (`client.relic.RelicTextureComposer`). `overlay` (default, dev relics) = tinted mask on top.
  Inventory sprites stay canonical.

## Disabling, removing, replacing

- **Disable the whole pack**: `config/respectcraft-relics-startup.toml` → `disabled_packs = ["respectcraft:experimental"]`
  (same value on the server and on clients; with the game closed). The game opens normally, the K menu works, no
  resource is missing (the files stay in the jar, they are just not used), no ability/visual from the pack runs. Copies already
  saved stay **intact** in the collection as an "unknown type" (no effect; the menu says which pack is disabled) and
  return to normal when it is re-enabled — they are never deleted or rerolled.
- **Remove the art** (icon/model): the definition stays; the menu falls back to the rendered item and the showcase to the sprite.
- **Remove the definition**: `python3 tools/relic/import_pack.py relic_packs/<pack> --remove` deletes only the generated
  files (source and `pack.json` stay); take the pack out of `packs` in the index. Saved copies stay as an "unknown type".
- **Replace** an icon/model/animation: swap the file in the source and run the importer; not a single line of Java.

## Development commands (permission 2)

`/respectcraft relic packs` · `givepack <pack> [copies] [player]` · `giveall [player]` · `populate <n> [seed]`
(random copies, mixed rarities/qualities) · `demo [player]` (all of them + duplicates of three types) ·
`combo <n> [player]` (fills the eight slots with real-mechanic relics that each slot's category accepts) · `look <slot>` (variant, colors, offsets,
tint mode) · `assets` (files referenced by the definitions exist in the jar) · `clear confirm [player]` (test
worlds only) · and the earlier ones (`give`, `inspect`, `equip`, `activate`, `xp`, `report`, `variants`, `validate`). Stage 4.18.1:
`progress <slot> [player]`, `level <slot> <n>`, `setxp <slot> <xp>`, `spec <slot> list|choose <path>|reset`,
`calc <slot> [stat]`, `snapshot <slot>`, `xptest <slot> <source> <amount>` (does not save), `thresholds <relic>`.

## K menu (Relics section)

**Stage 4.18.0:** three large primary plates (I–III) and an engraved strip with a dotted border holding five smaller
secondary slots (i–v); the groups are told apart by size, shape and numeral (uppercase × lowercase), not just by color.
An eye per group at the end of each row, a global eye and the conflict mode in the header, a per-slot eye in the equipped
copy's actions; dragging from one slot to another moves/swaps (the server validates both categories); a slot of a category
that is not accepted is dimmed with the explanation in the tooltip. Classification selector (fits primary/secondary and each
material type). Crafting-only material: inspectable, with no Equip button or abilities tab. No deposit or withdrawal
(exclusive collection); the pending queue appears in the header. The favorites shelf shares the second row.

Up to 4.17.1: three always-visible sockets (sprite, numeral, key, charges/cooldown, empty art; clicking with a chosen copy
equips it there, an occupied one asks for a second click; dragging a cell onto the socket equips it; dragging the socket to the vault
unequips it), grid vault (empty cells up to capacity, ornament by rarity, favorite ★, protected ◆, its own
scrolling, only visible rows drawn, cached sorting/filtering; filters for favorites, same type, working mechanic
and rarity), persistent 3D showcase (rotate by dragging, slow spin after 3 s) and layered information
(main + Lore/Stats/Skills/Growth/Origin tabs; side-by-side comparison of duplicates in Stats). No text field:
the in-world menu does not capture the keyboard, so search is done through filters. Wide plate (up to 560) when there is room;
narrow = Vault/Inspect sub-views.

## Arcane Forge recipes (Stage 4.18.2)

Recipe = JSON in `data/<ns>/arcane_forge/<path>.json`, listed in `data/<ns>/arcane_forge/index.json` (`recipes`).
Fields: `mode` (`evolve`|`create`), `inputs` (1–6: `role`, `requirement` = `RelicRequirement`, `consume`, `xp`, `weight`,
`specializations`), `output` (`relic`, `xp_ratio`, `cross_definition`, `keep_xp`, `rolls` keep/weighted/best/new,
`missing` minimum/new, `fixed`, `specializations` keep/none/union), `allow_equipped`, `dev_only`, `name`. Name in
`forge.<ns>.<path with dots>`. Check with `/respectcraft forge recipes` and `/respectcraft forge plan <player>
<recipe> <copies…>` (read-only). Details and rules: `docs/archive/pt/handoffs/HANDOFF_STAGE4_18_2_ARCANE_FORGE.md` (Portuguese, archived).
