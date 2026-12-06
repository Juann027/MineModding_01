# Dimension Rifter — roadmap (Phases 1–7)

This file records the plan only. Do not implement a later phase without a request from the owner. Each phase builds on
the Phase 1 boundaries: destinations are data, providers only describe, `RifterService` is the only owner of travel,
`RifterJournal` is the only per-player record, and `RifterPresentationEvent` is the only presentation hook.

## Verified platform limits (Minecraft 1.21.1 / NeoForge 21.1)

- **Dimensions** (`LevelStem`) are registered when the server loads its registries, from datapacks and mods. There is
  no supported API to add a level to a running server, and datapack dimensions only take effect when a world is
  created or restarted.
- **WorldForge Studio 1.2.0** states the same in its own `docs/LIMITATIONS.md`: "Sem hot reload. Mudou o worldgen →
  reexportar e criar mundo novo." Its *Minecraft Export* is a datapack (`pack_format` 48) plus a `manifest.json` with
  a sha256 per file. Its AI Context/Delta manifests list the dimension ids (`ids`).
- **Consequence:** "infinite" procedural worlds cannot be created at runtime in 1.21.1. The viable approaches are:
  1. **Pre-registered pools.** Ship N noise-configurable dimensions (for example `respectcraft:rift/slot_00..15`) and
     map a procedural signature to a slot plus parameters, with recycling rules.
  2. **Region-based procedural instances** inside one shared dimension, with each signature getting a far-apart region.
  3. **Installed exports.** A server installs WorldForge exports (datapacks) before the world is created; the Rifter
     points at them with `worldforge` targets.

  Unsupported hacks (reflection into `MinecraftServer#levels`) are out of scope.

## Phase 1 — Core foundation and Arcane GUI (this release)

Done:

- The workstation: block, block entity, GeckoLib model with glowmask, nine synced animations, item render.
- The dedicated screen built from the Arcane Dimensional kit.
- Data-driven destinations with providers.
- Codes, including procedural codes with a checksum.
- Requirements and transactional consumption.
- The journal.
- Travel, return, tether and scan flows.
- Commands, the self-test and the smoke test.

Known limitations:

- Procedural signatures are recorded but cannot be travelled to.
- `boss_defeat` cannot be checked yet.
- The catalyst slot is a placeholder.
- No shared discoveries.
- Arrival refuses water: an Overworld destination over a deep ocean fails with "no safe arrival" rather than placing
  blocks.

## Phase 2 — Destination content and keys

- More authored destinations: data only, with real environment values measured from the world.
- Key variants and attunement: a key bound to a destination, using a data component on the key.
- A real catalyst slot: consumable modifiers such as stability or arrival mode, again through the requirement/cost
  pipeline.
- `boss_defeat` backed by a per-player record (it needs an owner system first; today the Core counts no defeats).
- Journal notes edited in the GUI (the field already exists, up to 64 characters), plus timestamps shown in the GUI.

## Phase 3 — Procedural destinations

- Choose one of the three approaches above, with an owner decision; pre-registered pools are recommended.
- Map signature to pool slot to parameters: archetype, sky, noise. Generation stays asynchronous (tickets, no
  synchronous chunk loads).
- Keep the 35-bit seed and the check character of the `PRC` codes; they are the stable public form of a signature.
- Then `ProceduralTarget` becomes travel-capable in `RifterService.evaluate`. No change to the code system.

## Phase 4 — WorldForge integration

- A `DestinationProvider` reads installed WorldForge exports: the `manifest.json` ids of exports present in the
  world's datapacks. It produces `worldforge` targets (`export`, `dimension`, optional `seed`/`preset`).
- Today a `worldforge` target already resolves when its dimension exists and shows "WorldForge export not installed"
  otherwise.
- Never install or generate a world from the game. The Rifter only points at dimensions that already exist.

## Phase 5 — Shared and social travel

- Shared discoveries: a world-level record with an owner policy, separate from the personal journal.
- Party rifts: several players through one rift, with a consent prompt like the finisher invitations.
- Return-point history: several points, with a limit.

## Phase 6 — Presentation (Calamidade_Awakening)

- Listen to `RifterPresentationEvent.PhaseChanged`/`TravelCompleted` in an optional bridge class, the same pattern as
  `fx.FinisherFx`, which is the only owner of its effects.
- Position effects at the six FX anchors: rest offsets on the server; animated bone poses only on the client.
- Effects to add: rift portal, beams, ground sigil, sky preview, arrival bloom.
- Constraints:
  - Check every API used with `javap` against the pinned Calamidade jar.
  - Never `film`, `post.shake` or camera control, because the Rifter never moves the camera.
  - Respect the screen-effect/flash/motion accessibility settings.

## Phase 7 — Events and temporary destinations

- `event` and `temporary` kinds with time windows, announced through `HoloNotices` (the only notice path).
- Optional Quest Engine hooks: quest conditions for "discovered/visited destination", as a registered condition type.
- Admin tooling: catalog reload report, per-destination statistics.
