# Dimension Rifter — roadmap (Phases 1–7)

This file records the plan only. Do not implement a later phase without a request from the owner. The Rifter is a
**parallel development track**: it never invalidates the main RespectCraft milestones (`docs/ROADMAP.md`) or the Relic
Evolution plan (`docs/RELIC_EVOLUTION_ROADMAP.md`, 4.18.1–4.18.4).

Every phase keeps the Phase 1 boundaries:

- destinations are **data** and providers only **describe** them (`DestinationProvider`);
- `RifterService` is the only owner of travel, scans, authorization and the tether;
- `RifterJournal` is the only per-player record;
- `RifterPresentationEvent` is the only presentation hook, and the six FX anchors of the model (`fx_core`,
  `fx_rift_origin`, `fx_energy_emission`, `fx_key_insert`, `fx_console`, `fx_ground_sigil`) are the only effect points;
- destination identity (id, code, display) stays separate from generation metadata (seed, archetype, recipe/preset),
  from environment parameters and from the server-level lifecycle (which `ServerLevel` exists and when).

## Status overview

| Phase | Name | Status |
|---|---|---|
| 1 | Core Foundation & Arcane GUI | Implemented (0.6.0) |
| 1.1 | Validation & Consolidation | Done in 0.6.0 (see `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md`) |
| 2 | Dimensional Progression | Planned |
| 3 | Procedural Dimension Lifecycle | Planned — architecture needs an owner decision |
| 4 | WorldForge Integration | Planned |
| 5 | Dimensional Environments | Planned |
| 6 | Calamidade Cinematic Integration | Planned |
| 7 | Exploration, Bosses & Endgame | Planned |

## Verified platform limits (Minecraft 1.21.1 / NeoForge 21.1)

- **Dimensions** (`LevelStem`) are registered when the server loads its registries, from datapacks and mods. There is
  no supported API to add a level to a running server, and datapack dimensions only take effect when a world is
  created or the server restarts.
- **WorldForge Studio 1.2.0** says the same in its own `docs/LIMITATIONS.md` ("Sem hot reload. Mudou o worldgen →
  reexportar e criar mundo novo"). Its *Minecraft Export* is a datapack (`pack_format` 48) plus a `manifest.json` with a
  sha256 per file; the AI Context/Delta manifests list the dimension ids (`ids`). Its own roadmap records that
  **"Terrain Recipes" do not exist** in any branch, tag or commit (checked 2026-12-04): terrain comes from the terrain
  editor, material layers and modular relief. Phase 4 below uses "generation presets" for that reason.
- **Consequence:** "infinite" procedural worlds cannot be created at runtime in 1.21.1 with supported APIs.

## Phase 1 — Core Foundation & Arcane GUI (implemented)

Workstation (two-block, GeckoLib model with glowmask, nine synced animations), Arcane Dimensional GUI (Navigation,
Discovery, Journal, Authorization; standard and compact layouts), data-driven destinations with providers, codes
(procedural codes with a check character), requirements with transactional consumption, the Player Dimension Journal,
travel/return/tether/scan flows, commands, self-test and smoke test. Details: `docs/DIMENSION_RIFTER.md`.

## Phase 1.1 — Validation & Consolidation (0.6.0)

Independent audit, defect fixes with regressions, real-client and two-client validation on a dedicated server,
documentation cleanup, this roadmap and the 0.6.0 release. The acceptance matrix (what was actually tested, what
passed, what is still unverified) is in `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md`.

## Phase 2 — Dimensional Progression

- **Authored destinations**: more data destinations with real environment values measured in the world.
- **Destination-bound keys**: a key attuned to one destination (data component on the key), checked by the existing
  requirement pipeline (new requirement type, never a special case in the service).
- **Dimensional artifacts and catalysts**: the catalyst slot becomes real (consumable modifiers such as stability or
  arrival mode) through the same cost/transaction pipeline; rare artifacts as requirement items.
- **Unlock requirements and progression gates**: `boss_defeat` backed by a per-player record (needs an owner system;
  the Core counts no defeats since 4.18.0), advancement/quest gates through the existing requirement registry.
- **Improved journal**: notes edited in the GUI (the field exists, up to 64 characters), timestamps, filters.
- **Integration with relics and quests**: quest conditions "destination discovered/visited" as a registered
  `QuestCondition` type; relic hooks only through `RelicService` (never a parallel inventory).

## Phase 3 — Procedural Dimension Lifecycle

Goal: persistent procedural destinations reachable from their `PRC` codes, deterministic, safe for saves and
multiplayer. Keep the 35-bit seed and the check character of `PRC` codes: they are the stable public form of a
signature. Generation stays asynchronous (tickets, never synchronous chunk loads on the tick thread). When the chosen
lifecycle exists, `ProceduralTarget` becomes travel-capable in `RifterService.evaluate`; the code system does not change.

**Architecture options (owner decision required; nothing is chosen yet):**

| Option | How | Pros | Cons |
|---|---|---|---|
| 1. Pre-registered dimension pools | Ship N dimensions (e.g. `respectcraft:rift/slot_00..15`), each with its own `dimension_type`/noise; a signature maps to a slot + parameters | Supported API; independent sky/`effects` per slot; each slot is a normal save folder; isolation between players by slot | Fixed count; parameters limited to what a pre-registered noise/biome source can vary; recycling a slot means deleting its region files (must happen with the server stopped or the level unloaded — needs care); storage grows per slot |
| 2. Region-based instances in one shared dimension | One `respectcraft:rift` dimension; each signature gets a far-apart region (e.g. 100k blocks apart) | One level; simplest lifecycle; storage only where visited; deterministic placement from the seed | One sky/dimension type for all; terrain variety only through biome source/density functions keyed by position; recycling = trimming region files; very large coordinates need border/precision care |
| 3. Installed WorldForge exports | Server installs exports (datapacks) before world creation; destinations point at them (`worldforge` targets, already resolvable) | Full authored control; exact reproducibility of an export; no runtime hacks | Not procedural per player; needs a world restart/creation per change; content fixed at install |
| 4. Custom runtime level management | Create `ServerLevel`s at runtime (as some mods do via reflection/mixins) | Truly independent per-destination worlds | **Not supported** by NeoForge 21.1; save-integrity and compatibility risk; out of scope unless verified evidence shows a supported path |

Questions to settle with the owner before Phase 3: persistent per-player destinations vs shared ones, multiplayer
isolation, maximum storage budget, recycling policy (and what happens to a player standing in a recycled destination),
whether codes must reproduce identical terrain across servers (requires seed-only generation, independent of the world
seed), and independent sky profiles (option 1 or Phase 5/6 per-region effects).

## Phase 4 — WorldForge Integration

- A `DestinationProvider` reads installed WorldForge exports (their `manifest.json` ids present in the world's
  datapacks) and produces `worldforge` targets (`export`, `dimension`, optional `seed`/`preset`).
- Generation presets, biomes, structures and generation metadata come from the export; the Rifter only points at
  dimensions that already exist. Never install or generate a world from the game.
- Authored and procedural content share the same destination identity model.
- Compatibility note: WorldForge 1.2.0's Calamidade scene addon targets **Calamidade 0.17.1**, while RespectCraft
  accepts `[0.16.9,0.17.0)`. Using both in one instance requires the Calamidade upgrade described in Phase 6.

## Phase 5 — Dimensional Environments

- Environmental properties beyond the display values of Phase 1: atmospheric conditions, gravity, dimensional
  anomalies, stability and danger with gameplay meaning, environmental progression.
- Custom sky profiles per destination (vanilla `effects` for pre-registered dimensions; Calamidade `SkyProfile` for
  per-region skies).
- Rules stay server-authoritative and pure where possible (self-test), like `TimeWarpRules`.

## Phase 6 — Calamidade Cinematic Integration

- Listen to `RifterPresentationEvent.PhaseChanged`/`TravelCompleted` in an optional bridge class, the same pattern as
  `fx.FinisherFx` (the only owner of its effects).
- Spatial distortion, dimensional rifts, energy beams, emissive bloom, holographic sigils, procedural particles,
  celestial environments, cinematic arrival and departure effects at the six FX anchors (rest offsets on the server,
  animated bone poses only on the client).
- Constraints: check every API with `javap` against the pinned jar; never `film`, `post.shake` or camera control (the
  Rifter never moves the camera); respect the screen-effect/flash/motion accessibility settings.
- **Dependency upgrade (prerequisite if 0.17 APIs are needed):** the newest Calamidade lines are 0.17.0–0.17.2 on
  unmerged branches (main and the last tag are 0.14.0). From the pinned 0.16.9 commit to 0.17.2 the `api` package grows
  (+1,859 lines in 12 files, e.g. `CinematicWindow`, `SkyProfile` states) with small signature changes in `Point` and
  `SkyProfile.State`. Upgrading means: a reproducible jar URL + SHA-256, recompiling `fx`/`notice`/`client.fx` against
  it, `javap` checks of every used class, shader copy check (`calamidade_fx.glsl`), the smoke test, a real-client pass,
  and only then widening `calamidade_version_range`. Server and clients must run the same Calamidade version.

## Phase 7 — Exploration, Bosses & Endgame

- Dimensional structures, exclusive creatures, bosses (only with owner approval; the boss rules of 4.10.1/4.11 apply),
  rare artifacts, relic acquisition (through `RelicService` and loot functions), secret destinations.
- Temporary events: `event` and `temporary` destination kinds with time windows, announced through `HoloNotices`.
- Cooperative exploration: shared discoveries (a world-level record with an owner policy, separate from the personal
  journal), party travel (several players through one rift, consent prompt like the finisher invitations),
  return-point history.
- Advanced progression and admin tooling (catalog reload report, per-destination statistics).
