# Handoff — Dimension Rifter Phase 2: Dimensional Progression, Material Resonance & Procedural Foundation

Branch `claude/nice-bell-vohhck` (from main `71f35e1`, RespectCraft 0.6.0). **Not merged, not released**; `mod_version`
unchanged (0.6.0). Guide: `docs/DIMENSION_RIFTER.md` (section *Phase 2*). Roadmap: `docs/DIMENSION_RIFTER_ROADMAP.md`.

> **Continued by Phase 2.1** (`HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`): destination isolation, atomic region allocation,
> quarantine, terrain algorithm versioning and resolver v2. Where the two disagree, Phase 2.1 is current.

## What exists now

| System | Where | Notes |
|---|---|---|
| Material Resonance data | `data/respectcraft/rifter_material/` (20), `rifter_archetype/` (14), `rifter_biome_family/` (12) | Development balance. Loaded by `RifterResonance` (reload listener; tags re-matched on `TagsUpdatedEvent`). |
| Properties | `rifter.resonance.ResonanceProperty` | 27 properties; each declares GENERATION / PERSISTED / RESERVED. |
| Resolver | `ResonanceResolver` (pure) | Validation, quantity curves, synergies, guarantees, restrictions, weighted archetype, biome selection. |
| Profile | `GenerationProfile` (version 1, Codec) | Immutable; canonical form + identity hash → `RFT` code. |
| World registry | `rifter.worldgen.RiftProfileStore` (SavedData `respectcraft_rift_profiles`) | ≤ 4096 profiles, region table (`maxRegions`, default 256). |
| Flow | `rifter.ResonanceFlow` + `RifterService.handleResonance` | Select (from the player's inventory), preview, discover (two clicks), finish (store → journal → consume). |
| Codes | `DestinationCodes` | `PRC` seed (35 bits + check), `RFT` reference (40 bits + check, salted); prefixes reserved for authored data. |
| Generator | `RiftWorldgen`, `RiftChunkGenerator`, `RiftBiomeSource`, `RiftTerrain`, `RiftNoise`, `RiftRegions` | Pre-registered level `respectcraft:rift_experimental`; 2048-block regions. |
| Authorization | `RifterRequirements` (`code` requirement), dev gates in `rifter_destination/dev/` | code-only, item-only, AND, OR, several items, tag, relic, quest, consumed and never-consumed items. |
| GUI | `client.rifter.DimensionRifterScreen` (Resonance mode of Discovery, journal tooltips) | Reuses the Arcane Dimensional kit; no new textures. |
| Journal | `RifterJournal` format 2 (`resonances`, `coded_at`) | Format 1 migrates on read. |
| Commands | `/respectcraft rifter resonance catalog|profiles|preview|probe|visit` | `probe`/`visit` are dev tools (probe generates six columns synchronously). |
| Tests | `selftest.ResonanceSelfTest` (inside `/respectcraft selftest`), smoke-test additions | See below. |

## Decisions

- **Experimental provider = one pre-registered level split into regions** (option 2 of the roadmap). Reversible: profiles
  and codes do not depend on it (`provider` field), and the level can be replaced by Phase 3 without changing codes.
  No runtime `ServerLevel` registration.
- **Terrain is independent of the world seed** (own noise, algorithm v1), so a `PRC` seed + materials reproduces the same
  terrain on another server with the same data.
- **Region allocation only on the first travel**: previews, discoveries and authorizations never allocate or generate.
- **Profiles are frozen** when first stored (discovery, scan find, code authorization); never recomputed from current data.
- **Material selection is virtual**: no slots, nothing enters the workstation (Phase 1 safety model kept).
- **The Dimensional Key is not required** by any Phase 2 destination; its look stays provisional.

## Acceptance matrix

Legend: ✅ tested and passed · ⚠️ partly tested · ❌ not tested.

| Feature | How it was tested | Result |
|---|---|---|
| Material loading, item/tag matching, invalid definitions refused | `ResonanceSelfTest` (shipped catalog + malformed fixtures); `resonance catalog` on the dedicated server (20/14/12, 0 invalid) | ✅ |
| Quantity curves, diminishing returns, min/max, 8-kind limit | `ResonanceSelfTest` | ✅ |
| Incompatible / required combinations, synergies, guarantee, restriction, attunement | `ResonanceSelfTest`; incompatible pair refused in the smoke test (`preview` sand + ice) | ✅ |
| Weighted archetype resolution, order independence, ranges | `ResonanceSelfTest` | ✅ |
| Determinism, codec round trip, stored profile unchanged after data changes | `ResonanceSelfTest` | ✅ |
| `RFT` codes, collision salt, `PRC` check characters | `ResonanceSelfTest` | ✅ |
| `PRC` seed reproducibility across worlds | Smoke world and a separate flat test world: `PRC-0000-01AF` + 32 prismarine → `RFT-G4RH-SCPQX` (Mountainous) in both | ✅ |
| Persistence after restart | Real server restarted: Koryon (created before) still stored with region 0 and travelled; smoke test reload | ✅ |
| Journal format 1 → 2 migration | `ResonanceSelfTest` | ✅ |
| Different profiles generate different terrain | `ResonanceSelfTest` surveys (sea share follows `terrain.water` within 15 points; more water → more sea; pearls → more floating land; stone → higher max ground); smoke `probe` 6/6 columns match the predicted shape in three regions; screenshots of three worlds (`docs/archive/evidence/rifter_phase2/09`, `14`, `24`) | ✅ |
| Biome selection/diversity consumed | Self-test biome diversity; F3 shows profile biomes (lukewarm ocean, wooded badlands) | ✅ |
| Ores, animal density, monster gate consumed | Code path in `RiftChunkGenerator`; ore veins seen only in the self-test/probe path, not measured in game | ⚠️ |
| GUI: selection, add/remove, Shift ×8, scroll, preview, odds and material tooltips, legend, seed box, two-click Discover, result line | Real client (1280×720, GUI 2) and second client (854×480, GUI 1) | ✅ |
| Preview never consumes; materials consumed only after commit | Real client: inventory unchanged by previews; only the selected stacks removed after Discover | ✅ |
| Failed discovery consumes nothing | Contention case below; refusals in self-test/smoke (`incompatible`, empty) | ✅ |
| Creative exemption | Code path (`consumes()`), not re-tested in game this phase | ⚠️ |
| Travel to a procedural destination (GUI) and safe arrival | Koryon (oceanic, landed on a floating island), Draanox (volcanic, dry land beside a lava sea), two players | ✅ |
| Return by Dimensional Key tether from the procedural level | Real client: 5 s charge, back at the Overworld Rifter | ✅ |
| Authored gates: code-only, code AND item (consumed on unlock), wrong code refused | Real client (`GATE-C0DE`, `GATE-AND7` with 2 of 3 gold taken; `GATE-AND7E` refused) | ✅ |
| Authored gates: item-only, OR, several items, relic, quest | Data + requirement self-test; not clicked in game | ⚠️ |
| Multiplayer contention: one workstation, two players | Bia discovered while Ana's Discover was disabled; Ana's materials untouched; Ana discovered afterwards | ✅ |
| Independent journals | `journal show` for both players after the test | ✅ |
| Shared `RFT` code between players (same world) | Bia entered Ana's `RFT-XPFA-JK6D8`: refused without a pearl (clear message), granted with one (1 pearl taken) | ✅ |
| Several players in the same procedural destination | Ana and Bia together in region 2 | ✅ |
| Compact GUI layout at the smallest window | Not captured this phase (Phase 1.1 covered the layout itself) | ❌ |
| Narrator / reduced motion for the new controls | Narration calls added; not listened to | ❌ |
| Logout/death during a resonance discovery | Same session-cancel path as scans (code); not tested in game | ❌ |
| Performance | Real clients under llvmpipe software rendering: 26–30 fps; no "Can't keep up" in the server logs during travel/generation. Tick time and memory not measured | ⚠️ |

Regression checks run on the final branch state: `./gradlew build`, dedicated-server smoke test (self-test OK incl.
`ResonanceSelfTest`, catalog, probes 6/6), and the 15 Python checks of `CLAUDE.md`.

## Defects found and fixed during this phase

- The local smoke world kept rift chunks generated by an earlier draft of the algorithm, so the probe failed there (CI
  always starts from a fresh world). Profiles carry the algorithm version (`GenerationProfile.VERSION` = 1); after changing
  the terrain algorithm locally, delete `run/world/dimensions/respectcraft/rift_experimental` and the profile store.
- Land/sea share ignored `terrain.water` (cut moved to the water quantile); floating islands were too rare (new threshold).
- Procedural signature showed invented stability/danger for unknown archetypes (now empty).
- GUI: card grid noise, borders through text, double-dash codes, overlong tooltips, no persistent last result, empty "()"
  use markers — fixed. Stability/danger tooltips said "measured"; now "recorded, no gameplay effect yet".
- Config comment said the preparation pearl is paid on the first travel; it is paid on **unlock** (code authorization or
  first travel). Comment and guide corrected.

## Known limitations

- Generation is experimental: one shared level, regions never recycled, no structures, vanilla blocks/biomes only.
- `structures.*`, `creatures.diversity`, `environment.stability|danger` are recorded only; `landmarks`, `gravity`,
  `daylight`, `rare_encounters` are reserved. `subterranean` and `chaotic` are profile-only (not travel-capable).
- `RFT` codes work only in the world that stored the profile. `PRC` reproducibility needs the same data and version.
- Archetype choice is weighted: 64 stone + 8 obsidian rolled *Lush* at seed 42.
- The last resonance result shown in the GUI is not kept across a reconnect (the journal keeps the destination).
- Navigation shows stability/danger bars for procedural destinations (tooltip says they have no effect).
- `probe` and `visit` generate/teleport synchronously; they are permission-2 dev commands only.

## Next steps (recommended)

1. Owner decisions for Phase 3 (shared vs per-player destinations, storage budget, recycling, cross-server codes).
2. Remaining Phase 2 progression items (destination-bound keys, catalysts, journal notes, quest condition, relic hooks).
3. Balance pass on materials/archetypes with the owner; first real authored dimension.
