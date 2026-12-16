# RespectCraft — Relic Evolution Roadmap (Stages 4.18.x)

Planning document for the evolution of the Relic Framework after Stage 4.17. **Stage 4.18.0 is implemented**
(section 1, handoff [`HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`](archive/pt/handoffs/HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md), Portuguese, archived);
Stages 4.18.1–4.18.4 remain planned only. The visual milestone **Arcane Onboarding & Elemental UI** (after 4.18.0,
client only, handoff [`HANDOFF_VISUAL_ARCANE_ONBOARDING.md`](archive/pt/handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md), Portuguese, archived) is not a
stage of this sequence and renumbers nothing. Project overview: [`ROADMAP.md`](ROADMAP.md) (this file does not replace it). State of the code:
`CLAUDE.md`. Relic authoring today: [`RELIC_DEVELOPMENT_GUIDE.md`](RELIC_DEVELOPMENT_GUIDE.md).

Read **only the section of the stage** you are going to work on. Each stage, when it starts, gets its own handoff in
`docs/archive/pt/handoffs/`.

Status legend: **Implemented** (code on `main`) · **Validated** (checked in an automated test and/or a real
client) · **Awaiting owner approval** · **Partial** · **Planned** · **Experimental** (temporary,
removable content).

## 0. Current state (base: `main` `ef30e480`, PR #61)

### 0.1 Consolidation

| Item | Status |
|---|---|
| PRs #55 (strawberry), #56 (Quest Engine/HUD V2), #57 (Time Warp), #58 (Anomalous) | Implemented (merged) |
| PR #59 (Holographic UI Phenomena) | Implemented **by PR #61** (consolidation commit `4d958e2`); PR #59 is still open on GitHub and can be closed as superseded (owner's decision) |
| PR #61 — Stage 4.17 | Implemented, merged in `ef30e480` |

### 0.2 Stage 4.17 (handoff [`HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md`](archive/pt/handoffs/HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md), Portuguese, archived)

| Capability | Status | Where |
|---|---|---|
| Arcane K menu, Relics section (wide plate, world and screen modes) | Implemented · Validated (real client) | `client.holo.RelicsView`, `HoloMenu` |
| Graphical inventory (grid vault, filters, sorting, rarity, scrolling) | Implemented · Validated | `RelicsView` |
| Three equippable slots (click, drag, second click to replace) | Implemented · Validated | `RelicRules.EQUIP_SLOTS = 3`, `RelicLoadout` |
| Animated icons (`.png.mcmeta`) | Implemented · Validated | `RelicIcons` |
| Rotating 3D showcase (idle, drag, automatic framing) | Implemented · Validated | `RelicModelPainter`, `RelicAnimator`, `Holo3D` |
| Duplicate comparison (▲/▼, "lower is better") | Implemented · Validated | `RelicsView` |
| Physical visuals on the body (anchors, mask tinting) | Implemented · Validated | `client.relic.RelicRenderLayer`, `RelicAnchor` |
| Individual per-copy RNG and multiversal origin (digit string) | Implemented · Validated | `RelicRng`, `RelicInstance`, `RelicOriginDef` |
| Experimental Relic Collection (20 relics, 6 `prototype`, 14 `placeholder`) | **Experimental** (`dev_only`; the owner can remove it entirely) | `relic_packs/experimental/` |
| Data-driven asset importer (`--check` in CI) | Implemented · Validated | `tools/relic/import_pack.py` |
| Modular registration by packs (can be disabled) | Implemented · Validated | `Relics.packs()`, `RelicPackConfig` |
| Element conditions | Implemented (one consumer: Tideglass Vial) | `RelicCondition` |
| Body & Status integration | Implemented · Validated | `RelicStatusProvider` |
| Multiplayer render (a second client sees the relics) | Validated | evidence `13_multiplayer_second_client` |
| Disable/re-enable a pack without losing copies | Validated (seeds checked byte by byte) | evidence `10`/`11` |
| Swap an asset without losing the copy's data | Validated | importer + `--check` |
| New relic without Java | Validated (21st relic, reverted) | evidence `12` |
| Attribute scaling in relic stats | **Partial**: stats accept `scaling` (Vermilion Oathseed); abilities/charges/cooldowns do not all go through the `ScalingRegistry` yet | `RelicMath`, `scaling` |
| Progression (XP, levels, ranks, capped sources) | **Partial**: per-copy XP/level/ranks exist; no ability unlocking, specialization, visual evolution or transfer | `RelicProgression`, `RelicProgressionDef` |
| Synergies | **Partial**: the `RelicSynergy` contract exists; no real content | `RelicSynergy` |

Known limitations (kept): 14 placeholders with no mechanics; numbers of the 6 functional ones are provisional; no text
search in the vault; shared anchors make relics overlap (visual only); compact plate in world mode; idle only with
linear keyframes; no survival sources (loot, bosses, WorldForge); current storage uses `ItemStack`
(`RelicItem` + Data Component) with deposit/withdrawal from the hand (`RelicService.depositHand`/`withdraw`).

### 0.3 Stage 4.17.1 — Arcane UI (handoff [`HANDOFF_STAGE4_17_1_ARCANE_UI.md`](archive/pt/handoffs/HANDOFF_STAGE4_17_1_ARCANE_UI.md), Portuguese, archived)

A **visual-only** layer already on `main`: pixel-art kit, six theme families, `ArcaneDraw` components, Relics section with
**text search** in the vault (resolves the limitation above), favorites shelf (not a slot type) and ability
cards. Nothing from stages 4.18.x was implemented. The new screens of 4.18.x (5 secondary slots in 4.18.0, Arcane Forge in
4.18.2) must use these components and the theme families (`docs/ARCANE_UI_GUIDE.md`), with no parallel UI.

## Guidelines that apply to all 4.18.x stages

- `RelicService` remains the **only owner** of the collection, equipment, effects, XP and syncing. Extend, do not duplicate.
- New pure rules go into `RelicSelfTest`; persisted ids (`respectcraft:relics`, fields `storage`/`equipped`/
  `hidden`, `respectcraft:relic`) are not renamed — format changes migrate on read (`RelicMigration`).
- Rolls are never rerolled outside an explicit recipe rule (4.18.2).
- Intrinsic quality (RNG), progression, player scaling, conditions and synergies are **separate axes** up to the final
  effective value (`RelicMath.Breakdown`).
- The view never knows a relic by id; new content = data.
- Visuals never change mechanical data; cosmetics never change gameplay.
- Experimental content remains removable; no stage may depend on the Experimental Relic Collection.

---

## 1. Stage 4.18.0 — Relic Equipment Expansion

**Status: Implemented** (handoff [`HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`](archive/pt/handoffs/HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md)).

| Capability | Status | Where |
|---|---|---|
| 3 primary (I–III) + 5 secondary (i–v), per-definition eligibility (`equip`), stacking and conditions per category | Implemented · Validated (`RelicSelfTest`) | `RelicSlotCategory`, `RelicEquipDef`, `RelicRules.canEquip/canMove` |
| Material classification separate from eligibility (`kind`: complete, functional_material, fragment, crafting_material, fusion_catalyst) + `material` extension point (tags/set) | Implemented · Validated | `RelicKind`, `RelicMaterialDef`, fixtures `dev/materials/*` |
| Exclusive collection: direct acquisition, absorption of inventory stacks, persisted pending queue, repeated identity re-identified (rolls intact), migration 4.17.1 → 4.18.0 | Implemented · Validated (selftest + server) | `RelicService.absorb/migrateLoadout`, `RelicLoadout` format 2 |
| Global/category/slot visibility + owner's conflict mode (all clients) and combat spark for a hidden relic | Implemented · Validated (selftest + two real clients) | `RelicVisibility`, `RelicVisualLayout.resolve(..., mode)`, `RelicClientCache` |
| Five ability keys (N-th equipped relic with an active) | Implemented | `RelicRules.slotForKey`, `RelicClient` |
| Removal of the defeat counter (separate commit) | Implemented · Validated (smoke test) | `FinisherRules.playerVictim`; retired list in `CLAUDE.md` |
| Relics section: primary plates + secondary strip, per-group/slot/global eyes, conflict, classification filter, materials without equipment actions | Implemented · Validated (real client, WORLD and SCREEN) | `RelicsView`, `RelicLayout` |

Decisions made during the stage (delegated to the implementer by the roadmap): `withdraw`/`deposit` **removed** (the
collection is exclusive; the `relic item` command still produces a physical stack to test absorption); the pending queue
has no limit and never discards; `unique` applies to the whole loadout, the other policies count per category; keys = five,
in the order of the slots with an active.

### Owner's decisions (mandatory)

- **3 primary slots + 5 secondary** (8 equipped at most), replacing the current 3.
- Primary leans toward strong effects, actives and unique mechanics; secondary leans toward passives and complements.
  **A tendency, not a restriction:** the definition declares eligibility (`primary`, `secondary` or both).
- The two categories have independent RNG, scaling, progression, visuals and stacking policy.
- **Independent classifications** (do not mix slot category with material type):
  primary · secondary · complete relic · functional material relic · fragment · crafting-only material ·
  fusion catalyst. A functional material relic can be primary or secondary and works on its own,
  independently of recipes (e.g. six functional cosmic gems that together form a complete artifact).
  Crafting-only material does not take a slot and has no ability.
- **Exclusive inventory:** relics and relic materials stay in the K menu collection, never in regular inventory
  slots as permanent storage. A physical representation in the world (discovery) is still possible; acquisition
  transfers to the collection, with safe handling of overflow (full collection).
- **Cosmetic visibility:** global, per category (primary/secondary), per copy or slot, and configurable
  anchor conflict resolution. Never changes gameplay; essential combat feedback remains.
- **Remove the player's victims/finishers counter** (`DefeatCounter`, nameplate `DefeatCounterNameplate`,
  persistence `respectcraft_special_defeats`, syncing). It moves to a future addon. **Preserve** the Finisher
  Engine and the generic events (`FinisherSessionEvent`, `BossDefeatEvent`).

### Entry points (existing code)

- `relic.RelicRules` (`EQUIP_SLOTS`, `firstFreeSlot`, slot validation) → per-category slot model.
- `relic.RelicLoadout` (`equipped` array, 3-bit `hiddenMask`, Codec) → 8 slots + migration of the 3 old ones to
  primary I–III (same order), expanded `hidden`; `RelicMigration` for the format.
- `relic.RelicDefinition` (+ `RelicCodecs`) → new fields `equip` (eligible categories) and `kind` (material
  classification), optional with a compatible default (no field = primary+secondary, `complete`).
- `relic.RelicStacking` → per-category policy.
- `relic.RelicService` (`depositHand`, `store`, `withdraw`, `giveNew`, `equip`, `unequip`, `toggleVisual`) →
  direct acquisition into the collection; `withdraw` becomes controlled export/debug only or is removed (decided in the stage);
  migration of `respectcraft:relic` stacks already in regular inventories (on login: move to the collection, preserving id,
  seeds, rolls, XP and appearance; overflow → persisted pending queue, never delete).
- `relic.RelicAcquisition`, `RollRelicFunction` → deliver to the collection; physical drop only as a representation.
- `network.RelicNetworking`/`RelicClientCache` → payload with 8 slots + visibility flags.
- `client.holo.RelicsView` → 3 primary + 5 secondary on the wide plate (compact world mode).
- `client.relic.RelicRenderLayer`, `RelicVisualLayout` → visibility filter before drawing; budget for 8
  artifacts (reuse `colorize` compositions in an LRU, no per-frame allocation).
- Per-slot keys in `client.relic.RelicClient` → actives only where an active is equipped (8 fixed keys are not
  mandatory; decide the layout in the stage).
- Counter removal: `testgame.DefeatCounter`, `client.testgame.DefeatCounterNameplate`, references in
  `FinisherTestMechanic`, `TestGameCommands`, `RespectCraft`, `RespectCraftClient`, `SelfTest`
  (`FinisherRules.countsDefeat`), font `respectcraft:defeat_icons`; the key `respectcraft_special_defeats` goes to the
  retired list (do not reuse). Update `CLAUDE.md`/`AGENTS.md` ("one owner per piece of data").

### Acceptance criteria

- 4.17 saves open with the 3 equipped relics in primary I–III, nothing lost; copies in regular inventories migrate.
- Primary/secondary respect the definition's eligibility on the server (refusal with a message).
- Visibility (4 levels) does not change stats, effects or cooldowns (`RelicSelfTest`).
- Two real clients see 8 relics and respect the owner's visibility.
- The counter and nameplate no longer exist; finishers and events keep working (smoke test).
- The experimental pack, disabled/re-enabled, stays intact.

### Deferred (balancing/owner's decision)

Default collection capacity with materials; key layout for actives; per-category stacking limits.

---

## 2. Stage 4.18.1 — Relic Mastery & Progression

Depends on: 4.18.0 (categories). Audit and **extend** `RelicProgression`/`RelicProgressionDef` (there is already per-copy XP,
a curve, ranks, sources with `cooldownTicks`/`capPerMinute` and a guard against recursion), without rewriting.

> **State (consolidated on `main` by Stage 4.18.1.1, no release; `mod_version` 0.6.0):** implemented as a framework, with
> provisional fixtures `respectcraft:dev/mastery/*` (pack `mastery_dev`). Handoff
> [`HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md`](archive/pt/handoffs/HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md)
> (Portuguese, archived; schemas, anti-exploit, 4.18.2 contracts, validation). Everything under "Planned" below exists; "Deferred" remains
> deferred (production curves/caps, transfer and duplicate economy, paid respec).

### Planned

- Per-copy XP and level (exists), configurable sources (exists; expand the catalog), optional ranks (exists).
- Ability unlocking by level; progressive ability modification; specialization paths;
  optional visual evolution (variant/emissive swap by level, with no per-copy PNG); configurable limits.
- Anti-exploit: per-minute limits (exists), no XP from damage to self/allies/fixtures, no XP from relic effects
  (exists), no XP in spawner/AFK loops (rule decided in the stage).
- Optional progression: a relic without a `progression` block remains valid.
- **Intrinsic quality × progression kept separate:** a new high-quality relic and a developed low-quality
  relic must both have value. Prepare (without finalizing the economy) XP transfer and use of duplicates.

### Attribute Scaling (canonical: `scaling`, guide [`ATTRIBUTE_SCALING_GUIDE.md`](ATTRIBUTE_SCALING_GUIDE.md))

- Every mechanical property of a relic eligible for scaling: percentages, multipliers, fixed values, integers,
  durations, cooldowns, costs, charges, number of targets, activation chances and arbitrary ability properties.
- Any attribute influences any property; increasing and decreasing relations, non-linear, multiple
  attributes, conditions and bounds (`ScalingFormula`, `ScalingCondition`, min/max required with terms).
- Nothing hard-coded in the Core (Strength ≠ the only damage attribute, Intelligence ≠ the only magic attribute).
- New owner `RELIC` in `ScalingRegistry` (today SKILL/PASSIVE/ACTIVE/FINISHER); actives lock in at activation
  (`ScalingSnapshot`), passives read `DYNAMIC` through the `ScalingCache`.
- Order of the effective value (shown in layers in the Stats tab): intrinsic roll → progression → player scaling →
  conditions → synergies → bounds → final value (`RelicMath.Breakdown`, `ScalingText`).

### Acceptance criteria

Identical values on the server, Body & Status and the K menu; rules in `RelicSelfTest`; relics without progression unchanged.

### Deferred

Curves, level caps, cost/economy of XP and duplicate transfer.

---

## 3. Stage 4.18.2 — Arcane Forge (crafting and fusion)

> **Implemented** (no release) as a 1×1×2 **physical workbench** (owner's amendment: it is no longer a K menu sub-view). Handoff
> `docs/archive/pt/handoffs/HANDOFF_STAGE4_18_2_ARCANE_FORGE.md` (Portuguese, archived). Recipes in `data/<ns>/arcane_forge/` (not in `relics/recipes/`),
> journal `respectcraft:arcane_forge`, transaction within one tick. The text below is the original plan, kept as history.

Depends on: 4.18.0 (exclusive collection, classifications), 4.18.1 (progression/quality requirements).

Ready contracts from 4.18.1 (read-only, nothing consumes them): `RelicRequirement` (ingredient by relic/type/level/rank/
quality/path/not protected), `RelicTransfer.plan` (XP from donors with a configurable ratio, overflow reported, no
consumption), `RelicProgression.addXp`, `RelicInstance.withXp/withSpecializations` (identity intact), `RelicUnlocks` and
`RelicSpecializationDef.check`. Everything about the transaction is missing (recipes, journal, consumption, RNG inheritance, preview).

### Planned

- Sub-view of the Relics section in the K menu, visually integrated; no vanilla workbench.
- Data-driven recipes (`data/<ns>/relics/recipes/`), separate from transactions in progress.
- Ingredients: functional relics, complete relics, fragments, crafting-only materials, catalysts, several copies
  of the same type, optional progression and quality requirements.
- Outputs: new relics, combined artifacts, evolved, specialized, materials, awakened forms.
- A recipe defines requirements, consumption, eligibility conditions, output type, inheritance rules and
  presentation profile (4.18.3). Extension point for custom handlers (registry like `RelicAbilityTypes`).
- **RNG inheritance** per recipe: direct property inheritance, weighted, fixed output, configurable bonus, controlled
  new roll, custom behavior. No single quality formula (e.g. the cosmic gems artifact inherits
  each power from the corresponding gem).
- **Anti-reroll:** output seed derived deterministically from the ingredients' ids/seeds + recipe
  (preview = result); cancelling and repeating the preview never changes the result.
- **Atomic server-side transaction:** selection → preview → validation → explicit confirmation → consumption → persisted
  output → delivery. Persisted transaction journal (`pending` state written before consuming) to recover from
  disconnect/restart; never duplicate or lose. Closing/skipping the animation never changes the result.

### Acceptance criteria

Idempotent transaction (double confirmation = one output); a server crash mid-way recovers to "before" or "after",
never "neither"; stable preview; pure rules in `RelicSelfTest`.

### Awaiting owner approval

Destructive upgrade economies, dismantling costs, fees and failure chances.

### Owner's provisional direction (recorded in Stage 4.18.1.1)

The Arcane Forge does **not** impose a universal XP transfer ratio, a universal quality inheritance formula
or a universal consumption policy. Each **recipe** declares:

| Recipe field (proposal) | What it decides |
|---|---|
| XP transfer ratio | how much of the donors' XP becomes the output's XP (`RelicTransfer.Policy.ratio`) |
| cross-definition transfer | whether donors of another definition count (`Policy.crossDefinition`) |
| per-ingredient consumption | each ingredient is **consumed** or **kept** (e.g. catalyst kept) |
| inheritance of intrinsic rolls | direct per property, weighted, fixed, or a new roll **only if the recipe asks for it** |
| XP inheritance | none, from the base, sum with ratio, highest, weighted |
| specialization inheritance | keep, clear, map path → path, fixed |
| requirements | quality and progression per ingredient (`RelicRequirement`) |
| fixed output properties | stats/paths/stage fixed by the recipe |
| weighted inheritance | per-ingredient weights for each property |
| identity and transformation | keeps the copy's id (evolution) or creates a new copy (fusion/creation) |

Default safety direction (applies until the owner decides otherwise):

- a **protected** relic is never consumed;
- an **equipped** relic is not consumed by default (the recipe must allow it, and the transaction checks again);
- an **evolution** recipe that preserves a relic preserves identity (copy id), seeds and intrinsic rolls,
  unless the recipe explicitly defines otherwise;
- a **preview** never modifies or consumes anything; repeated previews with the same inputs give the same result
  (seed derived from the ingredients' ids/seeds + recipe id);
- no permanent economy or destructive upgrade rule has been decided; no random failure chance in crafting.

The current specialization reset policy (admin command only, no cost) remains **provisional**.

### Placeholder policy (4.18.2, 4.18.3 and 4.18.4)

Only existing experimental content and removable development fixtures (`dev_only`). No final owner assets,
franchise artifacts, production collections, or final models or textures. Visual assets remain replaceable without
changing mechanical data (definition → `visual`/`icon_texture`/`showcase`; rolls, XP and ids are independent of the art).

---

## 4. Stage 4.18.3 — Cinematic Relic Fusion

Depends on: 4.18.2 (transaction completed before any effect). Audiovisual quality is a primary owner requirement.

### Planned

- **Relic Fusion Visual Framework**: reusable timelines + per-recipe presentation profiles (presentation of the
  models, trajectories/orbits, convergence choreography, runes and circles, particles, beams, trails,
  emissive, distortion, light, sounds, camera/showcase, reveal, duration/intensity, extensions).
- Families with **distinct choreography** (not just color): Arcane, Cosmic, Temporal, Divine, Demonic, Technological,
  Natural, Abyssal, Comedic.
- Sequence: presentation → convergence → resonance/build-up → impact → reveal → inherited properties and
  final quality.
- Simple recipes = short; exceptional/cosmic fusions = long.
- Accessibility: quality presets, reduced motion (`HoloConfig.motion()`), fewer flashes
  (`flashAllowed()`), skip animation.
- Calamidade_Awakening (0.15.0) and RimuLib (1.3.0) **where the compatible API helps** — check the pinned versions and
  signatures with `javap` first. **Do not assume** that Calamidade effects draw inside the K menu (SCREEN/WORLD):
  plan a bridge (`HoloView.draw3D`/`Holo3D` + own particles/sprites) or a lightweight fallback. No new graphics engine.
- Visual playback independent of the authoritative transaction (the client plays the scene from the already-saved result).

### Reuse

`Holo3D`, `RelicModelPainter`, `RelicAnimator`, `HoloCanvas`/`HoloStyle`, `client.holo.HoloPhenomena` (aesthetic
distortion), `RelicFx`, patterns from `fx.FinisherFx` (timeline, HERO, stop on abort).

---

## 5. Stage 4.18.4 — Relic Synergies & Content

Depends on: 4.18.0–4.18.2.

- Primary × secondary synergies, between relics, elemental; attribute-dependent builds; conditional
  mechanics; configurable stacking and diminishing returns (`RelicSynergy`, `RelicStacking`,
  `RelicConditionalBonus`).
- Thematic acquisition, boss/exploration rewards (depends on real bosses, roadmap 9), rare discoveries,
  meaningful duplicate collection (4.18.1/4.18.2).
- First production relics: free inspiration (anime, films, mythology, games, original concepts), with a
  preference for original assets and identities. **Final roster not decided.** The experimental pack remains
  removable.

---

## Dependencies between stages

`4.18.0` → `4.18.1` → `4.18.2` → `4.18.3`; `4.18.4` after `4.18.2` (category synergies can start after
`4.18.0`). None of them blocks the other goals in `ROADMAP.md` (elemental abilities, Calamidade, dimensions,
quests, bosses).

## Quick entry — starting Stage 4.18.0

1. Read this section 1, `RelicRules`, `RelicLoadout`, `RelicService` (equip/store/withdraw/giveNew/sync) and `RelicMigration`.
2. Suggested order: (a) per-category slot model + Codec migration + `RelicSelfTest`; (b) eligibility in the
   definition; (c) direct acquisition into the collection + migration of stacks in inventories; (d) network/cache; (e) `RelicsView` and
   `RelicRenderLayer` with visibility; (f) removal of `DefeatCounter` (separate commit).
3. Validation: `./gradlew build`, smoke test, `import_pack.py --check`; one real client for the view and a second one for
   multiplayer render.

(Done: see the 4.18.0 handoff. The next entry point is section 2, Stage 4.18.1.)
