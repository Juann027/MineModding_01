# AGENTS.md — RespectCraft

The full rules are in [`CLAUDE.md`](CLAUDE.md); this file is the summary. When in doubt, `CLAUDE.md` prevails.

- **Brand:** **RespectCraft** everywhere (Stage 4.7.1): mod id and namespace `respectcraft`, package `com.respectcraft`,
  single command `/respectcraft` (branches `anim`, `test`, `realm`, `warp`, `relic`, `rifter`…), configs `respectcraft-*-server.toml`. The old name only remains in
  historical handoffs; do not reintroduce it, not even as an alias. Worlds from before 4.7.1 are not compatible.
- **Stack:** Minecraft 1.21.1, NeoForge 21.1.x (21.1 APIs only), Java 21, GeckoLib 4.9.3, SmartBrainLib 1.16.11 (unused in the code since 4.9.1),
  Rimulib 1.3.0 (Stage 4.8; CurseMaven, not embedded; `mc1211.client.api` only in `client`), Calamidade_Awakening 0.16.9
  (Stage 4.10; accepts `[0.16.9,0.17.0)`; required, jar pinned by commit (`calamidade_url`) in `libs/` with SHA-256, not embedded; `api.v1.client` only in `client`).
  No UI Lib/Architectury and no new dependencies unless requested.
- **Start with** `README.md`, `CLAUDE.md` and only the files the request concerns. Do not do general audits. Stage records:
  `docs/history.md` lists every stage; new handoffs go in `docs/handoffs/` (English), older ones are archived in
  `docs/archive/pt/handoffs/` (Portuguese). Read only the one for the system the task touches.
- **Authoritative server:** the client sends intents; each piece of data has a single owning service (`ProfileService`,
  `ConsumableService`, `PlayerAnimationService`, `CharacterAppearanceService`, `RelicService`; `DefeatCounter` was removed in Stage 4.18.0). Extend what exists.
- **Side separation:** `net.minecraft.client.*` only inside `com.respectcraft.client`.
- **Saves:** do not rename persisted ids (attachments, `persistentData` keys, origin ids, Elements, attributes,
  skills, items and entities). Retired id → alias in `profile.LegacyOriginIds` + `SelfTest`.
- **Core Rebirth (Stage 4.14):** the Core has no adult content (not even hidden or disabled); that will be a separate
  optional addon that depends on the Core (never the other way round). Do not reintroduce Coom/Bexiga/Intestino, fetish
  Specialities, Birth Traits (all removed in 4.14.1), body-based eligibility or 🍆💦 icons. Extraction guide:
  `docs/archive/pt/handoffs/HANDOFF_STAGE4_14_1_FINAL_CLEANUP.md`.
- **Character:** attributes (`CharacterAttribute`) and Element are separate systems; Emotion (and the `needs` package)
  was removed in Stage 4.16.1 (the `respectcraft:needs` attachment remains only as a tombstone that discards the old save). Effective status
  (resistances, immunities/absorption, passives, temporary effects) only through `status.StatusProviders` (addons:
  `StatusProviders.register`; a new passive describes itself through `PassiveDef.status`). The
  roulette rolls only an `Element` and the attributes; the creator's body takes no part in the roll. It rolls an `Element`
  (registry `Elements`, open to addons; 18 in the Core; Mythic rarity = the former BONER); Elements have no effect yet.
  Old character sheets migrate through `profile.CoreRebirthMigration` (rarity preserved). The wheel has equal slices (visual
  only) and shows the server's real odds (`ElementOddsSync`). `birth_traits`, `hidratacao` and `energia` from old saves
  are ignored on read (Stage 4.14.1).
- **Attribute scaling (Stage 4.16.2):** `scaling` package (guide `docs/ATTRIBUTE_SCALING_GUIDE.md`). Each skill,
  passive, active or finisher declares its own scalable properties (`.scaling(...)`, `ScalingRegistry`); values
  come only from pure evaluation over the character sheet (`ScalingEvaluator`/`ScalingCache`), fixed at activation for actives/finishers
  and dynamic (cached) for passives. The K menu and Body & Status describe them with `ScalingText` (no math in the interface).
  Lábia and the six Emotion consumables were removed (refund/registry alias).
- **Language:** player-facing text in English, in `en_us.json` (complete); `pt_br.json` holds only the keys added from Stage 4.14 on
  (V2 quests/notices), everything else falls back to English. Documentation is English-only. Code, comments and ids stay as they are.
- **Theme:** elections, politics, parties, terms of office, ballot boxes, economy and national symbols were removed; do not
  reintroduce them without an explicit request.
- **End Lion removed (Stage 4.9.1):** entity, spawn egg, `/leaodofim`, assets and scripts were removed; do not reintroduce. Finisher
  tests with a mob use vanilla zombies; `SelfTest` uses the fictitious id `respectcraft:test_rig_mob`.
- **Finisher effects (Stage 4.10):** `fx` package; `FinisherFx` is the sole owner (scene HERO, hits and falls at the
  markers, boss atmosphere, stop on abort/release at the end). `FinisherDef.fx()` is optional (without it, vanilla
  particles). Camera and shake remain exclusively `CinematicCamera`'s (no Calamidade `film`/`shake`). Shaders and
  `AddonLayers` only in `client.fx`. The GeckoLib hook `calamidade:<effect>` (`GeoFxKeyframes`, server) and
  `SkillEffect.VISUAL_FX` are infrastructure only.
- **Notices and bounty hunt (Stage 4.11):** `notice.HoloNotices` is the only path for a holographic notice
  (on-screen cards `HoloToasts` + the K menu's Alerts section) and `notice.NoticeFx` the sole owner of the notice beacons in
  Calamidade. Sources: boss appeared/defeated (no reward), Nether portal lit, arrival at the Inverted Realm,
  bounty hunt; API ready for future bosses/portals/events. `bounty.BountyService` is the sole owner of the board
  (`BountyBoard`, SavedData `respectcraft_bounties`): reward = main-hand items, paid to the hunter who accepted
  when the target dies (finisher only with `SUCCESS`), returned on cancellation/expiry. K menu with seven sections (Alerts and Bounty Hunt at the end).
- **Finishers (Stage 4.8):** each participant uses its own rig (`FinisherParticipants`, `EntityFinisherClip`);
  a session always involves a player; no defeat counter in the Core (Stage 4.18.0); `BossDefeatEvent` is preparation only (nothing granted).
- **Executions and bosses (Stage 4.10.1):** a completed scene = a real final blow (`FinisherExecution`, ordinary damage
  `respectcraft:finisher_execution`: loot, XP, statistics, totem, PvP and Minecraft protections); cancellation never
  executes; `SUCCESS` only with confirmed death. **Permanent rule:** bosses (`c:bosses` or `respectcraft:bosses`) die
  normally in combat, but only their **exclusive** finisher (`FinisherTargeting.exclusiveTo`) can execute them;
  ordinary finishers are refused on the server before the scene (also in the admin command). No boss or exclusive finisher
  exists yet: do not invent one.
- **Multiplayer (Stage 4.10.2):** validated with two real clients; a stopping server ends the scenes
  (`FinisherTestMechanic.onServerStopping`, `CANCELLED (server stopping)`) and clears static state.
- **K menu (Stages 4.8.1, 4.8.4-A, 4.8.4-B and 4.8.4-C):** holographic in `client.holo`, core `HoloMenu`. Default = **in the world**
  (`HoloWorld`: panels standing still in the world, the player walks/jumps/looks around; K summons/dismisses, R calls it back; no `Screen`).
  Click/drag/scroll via the crosshair (Alt held = cursor mode) through `HoloWorldInput`: the button's owner is decided on press
  and nothing passes through a panel into the world (no attack, mining, use, swing or slot change). The
  `HoloCharacterScreen` screen is only a temporary fallback (`mode = "SCREEN"`). The creator (Body only; hair was removed in 4.16.1) and the
  roulette are holographic windows of the same arc (`CreatorView`, `RouletteView`); in world mode the old screens never
  open. Single non-drawing logic: `AppearanceDraft`, `RouletteSession`/`ui.RouletteMachine`. The skill tree is the Skills section.
  The old `CharacterHubScreen`/`SkillTreeScreen` no longer exist.
- **Time Warp (Stage 4.15):** dimension `respectcraft:time_warp`, separate from the Inverted Realm (world/biomes/structures in
  data; `dimension.timewarp` in code). Travel via the clock (hold use for 3 s) with scaling only through
  `DimensionType.getTeleportationScale` (coordinate_scale 3.33), exposure in `persistentData["respectcraft_time_warp"]`,
  notices only through `HoloNotices`, structure pieces with their own seed and no `Level` access during generation. Details in
  `CLAUDE.md` and in `docs/archive/pt/handoffs/HANDOFF_STAGE4_15_TIME_WARP.md`.
- **Anomalous (Stage 4.15.6):** Time Warp blocks/items `respectcraft:anomalous_*`; textures generated on the client from
  the installation's Programmer Art (no Mojang PNG in the repository/jar); data generated by
  `tools/anomalous/make_content.py` (`--check` in CI). Travel uses the `respectcraft:anomalous_pocket_watch` (GeckoLib),
  not the vanilla clock. Handoff `HANDOFF_STAGE4_15_6_ANOMALOUS.md`.
- **Inverted Realm (Stage 4.9, MVP):** dimension/biome/features in data (`data/respectcraft/dimension*`, `worldgen/`),
  code only in `dimension` (`/respectcraft realm enter|leave|check`) and `client.dimension` (sky). No portal. Twisted
  Wood in `block.wood` (`ModBlocks` + `ModItems`); passive jellyfish (`AguaVivaEntity`), no invented combat.
- **Animations:** data in `PlayerAnimations`; `.bbmodel` in `model_sources/player/`; respect
  `tools/player_anim/master.json` and never use `export.py --force` over Blockbench edits.
- **Validation:** `./gradlew build`, `bash .github/scripts/server-smoke-test.sh` and (fx shaders) `python3 tools/fx/check_shaders.py`;
  new pure rules in `SelfTest`.
  Never say it compiled or was tested without running the commands.
- **Delivery:** own branch, PR to `main`, merge only with green CI (full flow in `CLAUDE.md`).
- **Roadmap:** future features in [`docs/ROADMAP.md`](docs/ROADMAP.md) — record only, do not implement without a request.
- **Custom rigs (Stage 4.12):** `rig` package (families by `.rig.json` manifest, per-entity bindings,
  `CustomRigRegistry`, `RigVisuals` for parts, `RigSockets`), `FinisherRigs`/`FinisherEligibility` in the Finisher Engine,
  generic renderer `client.rig`, fixtures `dev_rig_mannequin_a/b`, command `/respectcraft rig`. External kit in
  `rigkit/` (`.bbmodel` template, contract, prompt) and tools in `tools/rigkit/` (generator, validator, tests, ZIP).
- **Strawberry (Stage 4.13.1):** `respectcraft:strawberry`, the first mob of the family made with external assets (the
  artist's files, not regenerated; source in `model_sources/rig/strawberry/`). Finisher victim, no natural spawning.
- **Finisher Scene Authoring Kit (Stage 4.13.2):** `scenekit/` (joint player × CustomRig/PvP templates, contract,
  guides) and `tools/scenekit/` (`compose_scene.py`, `split_scene.py`, protected generator, tests, ZIP). External tool:
  nothing runs in the game; the test scene `respectcraft:dev/authoring_demo` (mannequin B) uses the split clips.
- **Relics (Relic Framework):** `relic` package (JSON definitions in `data/<ns>/relics/`, copy = Data Component
  `respectcraft:relic`, collection = attachment `respectcraft:relics`, 3 primary + 5 secondary since 4.18.0, exclusive collection with a pending queue; handoff `HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`). `RelicService` is the sole owner; pure rules
  in `RelicSelfTest`; on-body visuals through `client.relic.RelicRenderLayer`; Relics section of the K menu. Rolls are never
  re-rolled. Guide: `docs/RELIC_DEVELOPMENT_GUIDE.md`; prototype assets via `tools/relic/make_relic_assets.py`.
  Stage 4.17: relic packs (`data/<ns>/relics/packs/`, can be disabled in `respectcraft-relics-startup.toml`), the
  Experimental Relic Collection generated by `tools/relic/import_pack.py relic_packs/experimental` (`--check` in CI; do not
  edit the generated files), grid inventory + 3D showcase in the Relics section; a new relic = data, never code in the view.
  Handoff: `docs/archive/pt/handoffs/HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md`. 4.18.0 (3+5 slots, exclusive
  collection, material classification, removal of the defeat counter) is implemented. 4.18.1 (mastery: curves,
  declared XP sources with anti-farm, ranks, gates, skill unlocking, specialization, progress
  modifiers, attribute scaling through the `RELIC` owner of `scaling`, visual stages, Growth tab; fixtures
  `respectcraft:dev/mastery/*`) was consolidated on `main` by 4.18.1.1 (creative without XP, per-target cap recorded per copy,
  `EquippedSync`), without a release: handoff `HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md` (section 11).
  4.18.2 (Arcane Forge: physical 1×2 workbench, recipes in data, deterministic preview, single-tick transaction with a journal,
  placeholders) is implemented: handoff `HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`. The next ones (4.18.3 cinematic
  fusion, 4.18.4 synergies) are only a plan in `docs/RELIC_EVOLUTION_ROADMAP.md`.
- **Dimension Rifter (Phase 1):** `rifter` package (1×2 block + block entity holding the animation phase, destinations in data
  `data/<ns>/rifter_destination/`, codes `DestinationCodes`, extensible requirements `RifterRequirement`, journal
  `respectcraft:rifter_journal`), `RifterService` is the sole owner (travel, scanning, authorization, return, consumption only
  after the teleport is confirmed); its own screen `client.rifter.DimensionRifterScreen` (outside the K menu) drawn from the kit
  `ui_kits/dimension_rifter_v1/source/`; `tools/rifter/import_assets.py` is the only path for the assets (`--check` in CI).
  Guide `docs/DIMENSION_RIFTER.md`, roadmap `docs/DIMENSION_RIFTER_ROADMAP.md`, handoff
  `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1.md`.
- **Dimension Rifter Phase 2 (Material Resonance):** materials/archetypes/biome families are **data**
  (`rifter_material`, `rifter_archetype`, `rifter_biome_family`), resolved by the pure function `rifter.resonance.ResonanceResolver`
  into an immutable, versioned `GenerationProfile`, stored once per world (`RiftProfileStore`, SavedData
  `respectcraft_rift_profiles`; the journal stores only `respectcraft:rift/<code>`). A stored profile is never recomputed.
  Experimental generator `rifter.worldgen` (pre-registered level `respectcraft:rift_experimental`, one 2048-block region per
  travelled profile, allocated only on the first trip; no runtime dimension registration). Every property states
  who uses it (`ResonanceProperty.Use`); do not present a recorded/reserved property as a mechanic. Preview never
  consumes or re-rolls; materials are only taken after the commit. Tests in `ResonanceSelfTest`; handoff
  `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2.md`.
- **Dimension Rifter Phase 2.1:** procedural destinations are shared places; discovery/authorization/journal are
  individual. `rifter.RiftIsolation` keeps each player in an allocated region that is not quarantined and is unlocked in their **own**
  journal (O(1) check every 10 ticks + login/respawn/arrival; never kills or takes items). Regions through
  `RiftRegionTable` (atomic slots shared with the workers; terrain never under the wrong profile); nothing is deleted or recycled automatically
  (unreadable entry/conflict/unknown algorithm = quarantine). Resolver version (`GenerationProfile.VERSION`, 2) ≠
  terrain algorithm version (`RiftTerrain.ALGORITHM`, 1, recorded per region and pinned by fingerprints in the self-test):
  if chunks change = new number, the old one stays. Handoff `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`.
- **Arcane UI (Stage 4.17.1):** original kit untouched in `ui_kits/arcane_v1/source/`; `tools/arcane/import_kit.py` is the
  only path to `textures/gui/arcane/` + `arcane/catalog.json` (`--check` in CI; do not edit the generated files). Themes =
  data (`assets/<ns>/arcane/themes*.json`); pure core in `ui.arcane` (in `ArcaneSelfTest`); drawing only in
  `client.holo.ArcaneDraw` (each component returns `false` without the kit and the view draws the procedural fallback); cache
  `client.holo.ArcaneSkin`. Guide `docs/ARCANE_UI_GUIDE.md`; handoff `docs/archive/pt/handoffs/HANDOFF_STAGE4_17_1_ARCANE_UI.md`.
- **Arcane Onboarding & Elemental UI (visual milestone after 4.18.0, no stage number):** second untouched kit in
  `ui_kits/arcane_onboarding_v1/source/`, imported by the same `import_kit.py`; Element visual profiles, reveal
  by rarity and per-attribute bars are data (`arcane/presentation.json`, `ui.arcane.ArcanePresentation`); the roulette
  wheel and the server's odds do not change. Handoff `docs/archive/pt/handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md`.
