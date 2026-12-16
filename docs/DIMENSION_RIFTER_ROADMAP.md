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
| 1.1 | Validation & Consolidation | Done in 0.6.0 (see `docs/archive/pt/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md` (archived, in Portuguese)) |
| 2 | Dimensional Progression, Material Resonance & Procedural Foundation | Foundation merged into `main` (PR #70, `38508d4`; not released, `mod_version` 0.6.0); progression items listed below remain |
| 2.1 | Procedural Foundation Hardening, Destination Isolation & Consolidation | Merged into `main` with Phase 2 (PR #70, `38508d4`; not released; see `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`) |
| 3 | Production Procedural Dimension Lifecycle | Planned, **not started**; provisional direction recorded below. Rifter development is **paused** by the owner after Phase 2.1 |
| 4 | WorldForge Integration | Planned |
| 5 | Dimensional Environments | Planned |
| 6 | Calamidade Cinematic Integration | Planned |
| 7 | Exploration, Bosses & Endgame | Planned |

## Verified platform limits (Minecraft 1.21.1 / NeoForge 21.1)

- **Dimensions** (`LevelStem`) are registered when the server loads its registries, from datapacks and mods. There is
  no supported API to add a level to a running server, and datapack dimensions only take effect when a world is
  created or the server restarts.
- **WorldForge Studio 1.2.0** says the same in its own `docs/LIMITATIONS.md` (no hot reload: when the worldgen changes,
  re-export and create a new world). Its *Minecraft Export* is a datapack (`pack_format` 48) plus a `manifest.json` with a
  sha256 per file; the AI Context/Delta manifests list the dimension ids (`ids`). Its own roadmap records that
  **"Terrain Recipes" do not exist** in any branch, tag or commit (checked 2026-12-04): terrain comes from the terrain
  editor, material layers and modular relief. Phase 4 below uses "generation presets" for that reason.
- **Consequence:** "infinite" procedural worlds cannot be created at runtime in 1.21.1 with supported APIs. Phase 2
  therefore uses **one pre-registered level** cut into regions (option 2 below) for its experimental provider.

## Phase 1 — Core Foundation & Arcane GUI (implemented)

Workstation (two-block, GeckoLib model with glowmask, nine synced animations), Arcane Dimensional GUI (Navigation,
Discovery, Journal, Authorization; standard and compact layouts), data-driven destinations with providers, codes
(procedural codes with a check character), requirements with transactional consumption, the Player Dimension Journal,
travel/return/tether/scan flows, commands, self-test and smoke test. Details: `docs/DIMENSION_RIFTER.md`.

## Phase 1.1 — Validation & Consolidation (0.6.0)

Independent audit, defect fixes with regressions, real-client and two-client validation on a dedicated server,
documentation cleanup, this roadmap and the 0.6.0 release. The acceptance matrix (what was actually tested, what
passed, what is still unverified) is in `docs/archive/pt/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md` (archived, in Portuguese).

## Phase 2 — Dimensional Progression, Material Resonance & Procedural Foundation

**Implemented (foundation; details in `docs/DIMENSION_RIFTER.md#phase-2--material-resonance-and-the-procedural-foundation`,
handoff `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2.md`):**

- Three access modes: authored destinations, random material resonance, seed (`PRC`) + materials.
- Material Resonance registry as data (`rifter_material`, 20 development examples), archetypes (`rifter_archetype`, 14:
  12 native, 2 profile-only), biome families (`rifter_biome_family`, 12), pure deterministic resolver.
- Immutable, versioned `GenerationProfile` stored once per world (`respectcraft_rift_profiles`); `RFT` reference codes
  (same world), `PRC` seed codes (portable with the same data and algorithm version).
- Resonance mode in the Discovery section (virtual selection from the inventory, free previews, two-click discovery,
  materials taken only after the commit), journal profile details, shared codes via Authorization.
- Native experimental provider: pre-registered level `respectcraft:rift_experimental`, one 2048-block region per
  travelled profile; terrain, water, floating islands, caves, biomes, ores, animal density and monster gate come from the
  profile. Travel, return and tether work there.
- Authorization rules: `code` requirement plus `all`/`any`; dev gates for code-only, item-only, AND, OR, several items,
  item tags, relic, quest, consumed and never-consumed items.

**Remaining Phase 2 work (not started):**

- **Destination-bound keys**: a key attuned to one destination (data component), checked by a new requirement type.
- **Dimensional artifacts and catalysts**: the catalyst slot becomes real (consumable modifiers) through the same
  cost pipeline; rare artifacts as requirement items or resonance materials.
- **Progression gates** beyond quests/advancements: `boss_defeat` needs an owner system (the Core counts no defeats).
- **Improved journal**: notes edited in the GUI, filters by archetype/provider.
- **Relic and quest hooks**: quest condition "destination discovered/visited" as a registered `QuestCondition`; relics
  as resonance modifiers only through `RelicService`.
- **Structures and creature families** from the recorded `structures.*`/`creatures.diversity` values (needs Phase 3/4
  decisions about structure sets in a shared level).
- **Final balance** of materials and archetypes; real authored dimensions (owner content).
- **Dimensional Key redesign** (owner art: GeckoLib artifact); gameplay already decoupled from its look.

## Phase 2.1 — Procedural Foundation Hardening, Destination Isolation & Consolidation

**Owner decisions (adopted):** procedural destinations are shared physical environments with persistent identities;
discovery, authorization and the journal stay individual; players authorized to the same code explore together;
constructions persist; destinations never silently change or disappear; no automatic destructive region recycling
(administrators configure capacity, cleanup policies come later); chunks generate on demand, never at discovery or
preview; authored destinations stay a separate access mode; `PRC` (seed) and `RFT` (reference) stay distinct;
cross-server reproducibility when algorithm version and data are identical; WorldForge stays optional; the Dimensional
Key stays provisional.

**Implemented** (details in `docs/DIMENSION_RIFTER.md#phase-21--hardening-isolation-and-consolidation`):

- Destination isolation in the shared rift level (periodic O(1) check, pearl/chorus cancellation, no Nether portals,
  recovery that never kills or takes items, operator exemption in creative/spectator).
- Atomic region slots shared by the server thread and the chunk workers; no terrain under a wrong or missing profile;
  unallocated regions are never claimed by exploration (only chunks inside a footprint can touch a free region, and the
  isolation bound keeps view distances up to 23 chunks away from neighbours).
- Save hardening: entries decoded one by one, unreadable entries kept verbatim, duplicate claims and unsupported
  algorithms quarantined, regions with chunks on disk reserved at load, an unreadable store copied aside.
- Terrain algorithm versioned per region (`algorithm`, golden fingerprints in the self-test) separately from the
  resolver version; resolver v2 (resonance focus) so a committed material recipe normally gets a compatible world.
- Diagnostics: `rifter regions [list]`, `rifter isolation`, `rifter resonance survey|census`.

## Phase 3 — Production Procedural Dimension Lifecycle

**Provisional owner direction (recorded after Phase 2.1; not implemented, do not start without a dedicated prompt):**

- Shared persistent procedural destinations; discovery, authorization and journals stay individual.
- Keep the current region-based architecture (option 2 below, one shared pre-registered level).
- Default capacity 256 destinations, configurable up to the current maximum of 1024.
- Proposed configurable storage budget: 25 GiB for the rift level.
- No automatic deletion or destructive recycling; future cleanup is manual archival with backups.
- Portable cross-server generation recipes carrying seed, materials and generation compatibility metadata (resolver
  version, terrain algorithm, data fingerprint), separate from `PRC` seeds and `RFT` references.
- WorldForge Studio integration stays optional.
- The Dimensional Key keeps its provisional look until the owner supplies new 3D animated assets.

**Remaining limitations and pending validation carried into Phase 3:** preparation-timeout path not reproduced in game;
narrator speech, elytra/vehicle isolation, item-tag gate and the completed-quest gate not driven in game; volcanic
worlds have no monsters (lava light); animal counts follow biomes more than density; no structures; gravity/stability/
danger/sky recorded only; falling off a region edge kills; `census`/`probe` stall the server 1–4 s. Details in
`docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`.

Goal: production lifecycle for procedural destinations — persistent, deterministic, safe for saves and multiplayer.
Phase 2 already provides profiles, codes and a working experimental provider (option 2, one shared pre-registered level,
regions never recycled); Phase 3 decides whether to keep, extend or replace it. Keep the 35-bit seed and the check character of `PRC` codes: they are the stable public form of a
signature. Generation stays asynchronous (tickets, never synchronous chunk loads on the tick thread). Phase 1 `PRC`
signatures typed in Authorization resolve to a profile (`origin = signature`) and are travel-capable through the
experimental provider; the code system does not change.

**Architecture options (owner decision required; nothing is chosen yet):**

| Option | How | Pros | Cons |
|---|---|---|---|
| 1. Pre-registered dimension pools | Ship N dimensions (e.g. `respectcraft:rift/slot_00..15`), each with its own `dimension_type`/noise; a signature maps to a slot + parameters | Supported API; independent sky/`effects` per slot; each slot is a normal save folder; isolation between players by slot | Fixed count; parameters limited to what a pre-registered noise/biome source can vary; recycling a slot means deleting its region files (must happen with the server stopped or the level unloaded — needs care); storage grows per slot |
| 2. Region-based instances in one shared dimension | One `respectcraft:rift` dimension; each signature gets a far-apart region (e.g. 100k blocks apart) | One level; simplest lifecycle; storage only where visited; deterministic placement from the seed | One sky/dimension type for all; terrain variety only through biome source/density functions keyed by position; recycling = trimming region files; very large coordinates need border/precision care |
| 3. Installed WorldForge exports | Server installs exports (datapacks) before world creation; destinations point at them (`worldforge` targets, already resolvable) | Full authored control; exact reproducibility of an export; no runtime hacks | Not procedural per player; needs a world restart/creation per change; content fixed at install |
| 4. Custom runtime level management | Create `ServerLevel`s at runtime (as some mods do via reflection/mixins) | Truly independent per-destination worlds | **Not supported** by NeoForge 21.1; save-integrity and compatibility risk; out of scope unless verified evidence shows a supported path |

Settled by the owner in Phase 2.1: shared destinations with individual authorization, multiplayer isolation between
destinations, no automatic destructive recycling, cross-server reproducibility when version and data match (the native
provider already generates from the profile only, independent of the world seed). Still open: the storage budget and
the administrator cleanup policy (what an explicit cleanup does to builds and to players standing there), whether to
stay on option 2 or move to option 1 for independent skies (or per-region effects in Phase 5/6), the 256-region default
and a portable recipe code (long) for sharing a profile across servers without its `PRC` + materials.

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
