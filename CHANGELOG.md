# Changelog

Changes per stage starting from 4.17.1. Earlier history is in the handoffs (`docs/archive/pt/handoffs/README.md`, Portuguese, archived) and in the
release notes (`.github/release-*`). The mod version (`gradle.properties`) only changes when a release is requested.

## Unreleased — Stage 4.18.2: Arcane Forge (physical workbench, no release)

- Workbench `respectcraft:arcane_forge` (1×1×2, GeckoLib, crafting recipe: gold, amethyst, anvil, obsidian) with its own
  screen on right-click; the K menu does not forge.
- Recipes in data (`data/<ns>/arcane_forge/`): evolution/creation, per-ingredient consumption, XP ratio, roll
  inheritance (keep/weighted/best/new), missing stats, fixed stats, specializations; a protected relic is never consumed, an equipped one only with
  `allow_equipped`.
- Deterministic preview = result; single-tick transaction with the `respectcraft:arcane_forge` journal (duplicate confirmation =
  one output); interruptions before confirmation consume nothing.
- Nine presentation phases and seven `fx_*` anchors for 4.18.3; placeholder model/animations/textures
  (`tools/forge/make_placeholder_assets.py`, `--check` in CI). Fixtures `respectcraft:dev/forge/*`.
- `/respectcraft forge check|recipes|journal|plan|anim`; `ArcaneForgeSelfTest`.

## Unreleased — Stage 4.18.1.1: Relic Mastery Final Hardening & Consolidation (no release)

- A player in creative/spectator gains no relic XP from play (refusal `game_mode`); development override
  `creative_xp` in `respectcraft-relics-server.toml` (off by default).
- Per-target cap (`per_target_cap`) recorded on the player (new attachment `respectcraft:relic_xp_guard`, limited to 64
  entries/one hour), keyed by the copy: changing slot, relogging, restarting, changing dimension or dying does not reset it.
- Combat XP syncs only the eight slots (`EquippedSync`, ~3.4 KB) instead of the whole collection (13.9 KB with 36
  stored); specialization sends one packet instead of two. Relic network protocol `"4"`.
- `/respectcraft relic netstats [reset|<player>]` (diagnostics of packet frequency and size).
- Visual test: openbox without the Alt+click shortcut (the K menu's cursor-mode click did not reach the game); `wclick`/`wscroll`.
- Documentation: hardening, measurements and 4.18.2 contracts in the 4.18.1 handoff (section 11); the owner's provisional direction for the
  Arcane Forge and the placeholder policy in `RELIC_EVOLUTION_ROADMAP.md`.

## Unreleased — Stage 4.18.1: Relic Mastery & Progression (consolidated in 4.18.1.1, no release)

Per-relic-copy progression framework, with placeholder content only. No change to `mod_version`; no dependencies.
Handoff `docs/archive/pt/handoffs/HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md`.

- **Data-driven curves:** `geometric` (the previous default), `linear`, `table`; `max_level` 1–100, capped total XP,
  `xp_multiplier`, named ranks, gates (`gates`: level held until a path is chosen or conditions are met).
- **XP sources declared per relic** (only equipped copies that declare the source gain XP): damage dealt/taken,
  kills, boss damage/kill, active use, advancement, dimension change, quest completed (new `QuestCompletedEvent`),
  and handler sources (`damage_prevented`, `heal_ally`, any id). Anti-farm: interval, cap per minute/hour/target,
  spawner, AFK (3 min), self/allies/tamed, tag `respectcraft:no_relic_xp`, invulnerable targets, creative, recursion.
- **Skill unlocking** (`requires`: level, rank, path, another skill, conditions, alternatives),
  checked on the server on every activation; the key uses the unlocked actives.
- **Specialization** through exclusive tiers with requirements/exclusions, explicit choice (two clicks), recorded on the copy;
  no respec economy (admin reset only).
- **Progress modifiers** (continuous, steps, bands, per rank/path, non-linear, negative).
- **Canonical attribute scaling:** `RELIC` owner in `ScalingRegistry`, `attribute_scaling` per stat (any attribute,
  several formulas, conditions, mandatory limits), integer stats with rounding; old format unchanged.
- **Layers** (roll → progress → attributes → conditions → synergies → limits) identical on the server, K menu, Body &
  Status and `/respectcraft relic calc`; actives fix values at activation (new `timed_buff`), passives are dynamic.
- **Visual evolution** by stages (elements, tint, emissive, scale, spin), respecting visibility.
- **K menu:** Growth tab (`tab.progress`: level, XP, ranks, gate, sources, locks, paths, appearance, next-level preview);
  layers line and next value in Stats; lock reason on skills.
- **4.18.2 contracts (read-only):** `RelicRequirement`, `RelicTransfer.plan`.
- **Fixtures** `respectcraft:dev/mastery/*` (`mastery_dev` pack, dev_only, reused assets); `RelicMasterySelfTest`.
- Commands: `/respectcraft relic progress|level|setxp|spec|calc|snapshot|xptest|thresholds`.

## Unreleased — Dimension Rifter Phase 2.1 (on `main` via PR #70, no release)

- **Smoke test:** each run uses a new world in `run/smoke_worlds/<date>-<pid>`; it never reuses or deletes the
  development world `run/world`. Rifter development paused by the owner; provisional direction for Phase 3 in the roadmap.

Hardening of the procedural base, isolation between destinations and consolidation. No change to `mod_version`; generator not
rewritten. Handoff `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`.

- **Destination isolation** (`RiftIsolation`): in the shared level `rift_experimental`, each player may only be in an
  allocated region that is not quarantined and is unlocked in their **own** journal, up to 900 blocks from the centre. O(1) check every
  10 ticks and on login, respawn and arrival; Ender pearls/chorus fruit to a forbidden place are cancelled;
  Nether portals do not light in the level. Recovery never kills or takes items (last safe position on land 16+
  blocks from the edge → the region's landing → return point → Overworld spawn). Operators in creative/spectator are exempt.
- **Atomic allocation:** region table with atomic slots shared between the server and the chunk workers;
  no terrain under a wrong or missing profile; exploring the void never reserves a free region (only chunks inside the
  footprint touch a region; the isolation border leaves 372 blocks to the neighbour, safe up to a 23-chunk view distance).
- **Robust saves:** entries read one by one; an unreadable entry is kept intact and the region quarantined; two entries
  in the same region, a region off the grid and an unknown terrain algorithm become quarantine; regions with chunks on disk
  are reserved on load; a wholly unreadable file is copied to `.dat.unreadable-<ms>`. Nothing is deleted automatically.
- **Terrain algorithm version** recorded per region (`algorithm`, v1) and checked against fixed fingerprints in the
  self-test, separate from the resolver version; unknown version = region quarantined (never generates new chunks next
  to old ones with another algorithm).
- **Resolver v2 (resonance focus):** the odds blend base weights and material bonuses via `s = B/(B+1.5)`;
  64 stone + 8 obsidian gave 86% rocky worlds over 64 seeds (v1: ~35%). The preview shows the focus. Stored v1
  profiles do not change.
- **Generator:** each animal pass with its own seed (previously the passes repeated the same group); ores through
  pure veins (`RiftTerrain.veins`, same result across 729 compared chunks).
- **Diagnostics:** `/respectcraft rifter regions [list]`, `isolation <player>`, `resonance survey <n> <materials>`,
  `resonance census <radius> <code>`; `visit` unlocks in the journal.
- **Fixed (tests with real clients):** isolation recovery returned the player right against the border and, on the
  next step, to the landing on the other side of the island; the first recovery neither warned nor logged (`Long.MIN_VALUE`
  overflow); the requirements summary of an OR gate stayed red with the requirement met.

## Unreleased — Dimension Rifter Phase 2 (on `main` via PR #70, no release)

Base for dimensional progression and experimental procedural generation. No change to `mod_version`.

- **Material Resonance:** materials (20 examples), archetypes (14; `subterranean`/`chaotic` profile only) and biome
  families (12) as datapack data; pure, deterministic resolver with quantity curves, diminishing returns,
  incompatibilities, required combinations, synergies, guarantees, restrictions and tuning toward authored destinations.
- **Generation profiles**, immutable and versioned, stored once per world (`respectcraft_rift_profiles`); changing the
  data never alters existing destinations.
- **Codes:** `RFT-…` (reference to a stored profile, same world) and `PRC-…` (seed, combined with materials;
  reproducible with the same data and version). Prefixes reserved for authored data.
- **Screen:** Resonance mode in the Discovery section (virtual inventory selection, free preview with odds and modifiers
  marked as generates/recorded/reserved, optional seed, Discover in two clicks, last result), profile details
  in the journal.
- **Experimental generator:** pre-registered level `respectcraft:rift_experimental` divided into 2048-block regions;
  terrain, water, floating islands, caves, biomes, ores, animal and monster density come from the profile. Travel,
  return and anchor work there.
- **Authorization:** `code` requirement and development gates (code only, item only, code AND item, code OR item,
  several items, tag, relic, quest).
- Commands `/respectcraft rifter resonance catalog|profiles|preview|probe|visit`; `ResonanceSelfTest`; smoke test
  with terrain probes.
- **Fixed:** the config comment said the preparation pearl was paid on the first trip (it is on unlock);
  stability/danger hints said "measured" (now "recorded, no effect").

## 0.6.0 — Dimensional Awakening (development pre-release)

First release since v0.5.7 (2026-11-17, still `tupinicraft`) and the first under the RespectCraft name. Brings together Stages
4.4 → 4.18.0, the Arcane Onboarding & Elemental UI milestone and the Dimension Rifter (Phases 1 and 1.1). Worlds/configs from v0.5.7
are not compatible (new mod id, Stage 4.7.1). Full notes: `.github/release-notes.md`.

### Dimension Rifter — Phase 1.1: validation and consolidation
- **Fixed:** chunk tickets from two sessions targeting the same chunk were the same ticket (vanilla merges identical
  tickets) and the first to finish released the other's; the ticket value is now the session's player.
- **Fixed:** breaking the **top** half by hand in Survival dropped the item (the bottom half dropped through the
  neighbour update, without the tool check); it now only drops with a tool that harvests the workbench (iron
  pickaxe or better). `/respectcraft rifter verify` checks the four breaks per player.
- **Fixed:** the screen's automatic refresh (every 5 s) used the same rate limiter as actions, and a click right after it
  failed as "too fast"; the refresh has its own limiter.
- **Fixed:** a stopping server now ends the sessions (tickets released, workbench phases closed before the save),
  as the guide already said.
- **Fixed (real clients):** with the screen open the client inventory was not synced (the menu has no slots) and
  the key/pearl indicators went stale; the menu mirrors the player's own changed slots.
- **Fixed:** without a usable screen (workbench broken, out of reach) the failure reason did not appear; it now goes to the
  action bar.
- **Fixed:** a code that resolves to a sealed/procedural/not-installed destination showed "ROUTE AUTHORIZED"; now "SIGNAL
  RECORDED".
- **Fixed:** `Ui.wrap` joined the wrapped lines without the space on the last line with an ellipsis (notice cards:
  "isupsid…").
- Regressions in `RifterSelfTest`; validation with real clients and two players (matrix in
  `docs/archive/pt/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md`); roadmap redone as Phases 1–7
  (`docs/DIMENSION_RIFTER_ROADMAP.md`); README/AGENTS/CLAUDE without outdated claims (consumables, defeat counter,
  relic search, Calamidade, access to the Inverted Realm).

## Arcane Onboarding & Elemental UI (visual milestone after 4.18.0)

**Arcane Mirror** creator, **Arcane Ritual of Origin** roulette (wheel unchanged), **Elemental Sanctum** Element section,
visual profiles for the 18 Elements, rarity seals and per-attribute bars (kit `ui_kits/arcane_onboarding_v1/source/`).
Client only. Handoff `docs/archive/pt/handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md`.

## Stage 4.18.0 — Relic Equipment Expansion

Eight slots (3 primary + 5 secondary), `equip` eligibility separate from the `kind` classification, exclusive collection
(the vault absorbs relics from the inventory; persisted `pending` queue), visibility per slot/category and conflict
mode, five skill keys, automatic migration of 4.17.1 saves; the defeat counter was removed from the Core.
Handoff `docs/archive/pt/handoffs/HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`.

## Dimension Rifter — Phase 1: Core Foundation & Arcane GUI

### New
- **Dimension Rifter** (`respectcraft:dimension_rifter`): 1×1×2 workbench with the delivered GeckoLib model (emissive
  glowmask), facing the player, two validated halves, a single block entity, one drop, no orphan half; nine
  animations (`dormant`, `idle`, `interact`, `scanning`, `access_granted`, `access_denied`, `rift_opening`,
  `rift_active`, `rift_closing`) synced through the block entity's state (chunk reload and late joiners).
- **Its own screen** (right-click; outside the K menu) with the *Arcane Dimensional UI Asset Kit V1*: Navigation, Discovery,
  Journal and Authorization; default 384×240 and compact 320×240 layouts, animated sheets with fixed reduced-motion
  frames, keyboard/focus/scrolling/tooltips/narrator, no shaders.
- **Destinations in data** (`data/<ns>/rifter_destination/`) with providers (datapack, procedural signatures), codes
  normalized and validated on the server (procedural `PRC-XXXX-XXXX` with a check digit), extensible requirements
  (item, tag, advancement, quest, relic, reserved boss, all/any) and transactional consumption (`never`/`on_unlock`/
  `on_travel`) only after the teleport is confirmed.
- **Per-player journal** (`respectcraft:rifter_journal`: discovered, unlocked, visited, favourite, return point,
  scans), copied on death.
- **Safe travel**: asynchronous preparation (ticket + `getChunkNow`, timeout), safe arrival without placing blocks,
  cancellation on logout/death/distance/break/server stopping without consuming anything; **Return** and **Dimensional Key**
  (5 s return anchor).
- Initial destinations: Overworld, The Nether (1 pearl, consumed once), Inverted Realm (`VRTX-7Q2M`, key), Time Warp
  (`W4RP-ECH5`, recorded only: travel still goes through the clock) and two development ones (`DEVX-CA7B`, `DENY-TEST`).
- `/respectcraft rifter` (`anim`, `check`, `codes`, `resolve`, `verify`, `journal`), `RifterSelfTest`, checks in the
  smoke test, `tools/rifter/import_assets.py --check` in CI, config `respectcraft-rifter-server.toml`.
- `RifterPresentationEvent` presentation boundary (Calamidade effects in Phase 6) and `worldforge` destination (only points
  to dimensions that are already installed). Guide `docs/DIMENSION_RIFTER.md`, roadmap `docs/DIMENSION_RIFTER_ROADMAP.md`.

## Stage 4.17.1 — Arcane UI (no version change)

Visual layer over Stage 4.17 (developed as "4.18"; the mechanical 4.18.0 — Relic Equipment Expansion — came
later, in the section above).

### New
- **Arcane UI Asset Kit V1** integrated into the K menu: the original kit stays in `ui_kits/arcane_v1/source/`;
  `tools/arcane/import_kit.py` generates 141 game textures and the catalogue `assets/respectcraft/arcane/catalog.json`
  (`--check` in CI).
- Six **theme families** in data (`assets/respectcraft/arcane/themes/`), one per section or one for everything; resource
  packs can add families.
- **Arcane** page in Display: turns the textures on/off, picks the family (Auto = per section), ornament intensity
  and live preview.
- **Relics section redone**: showcase on the left in the world and on the right on the screen; kit slots with states (empty, hover,
  selected, locked, equipped) and an equip animation; favourites shelf; **text search** (name, id,
  rarity, `#digits` of the origin; in the world it opens a text capture like the chat, without pausing); showcase with panel,
  ritual circle, pedestal/platform; action buttons and icon; tabs; **skill cards** with synced state
  (locked, dormant, cooldown, on, ready); theme XP bar with a flow when XP changes.
- Per-section touches: Skills tree nodes in kit slots, Ancient Codex bar in quests, Bounty reward
  in a slot, kit icons in Alerts and Body & Status, theme energy in the Element gem, pedestal under the
  Character hologram; atmosphere, crest and illustrated corners on all panels.
- Optional `icon` field on relic skills (visual only).
- `ArcaneSelfTest` in `/respectcraft selftest`: nine-slice, bands, states, jar data (size of each PNG, themes,
  contrast), missing resources, layout, search, cards, client/server separation.

### Limitations
- Arcane Forge: components only (there is no forging/fusion system in the mod).
- Overview only gets the panel layers (atmosphere, crest, corners).
- Kit slots and buttons are the same in all families; Display tabs shortened at GUI 3.
- Not validated on a real client: Quests/Bounty pieces with data, XP bar flow, cursor-mode (Alt) clicks
  in WORLD, reduced motion and high contrast (only `SelfTest`/code). Details in the 4.17.1 handoff.
