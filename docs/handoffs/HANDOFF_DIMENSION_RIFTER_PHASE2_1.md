# Handoff — Dimension Rifter Phase 2.1: Procedural Foundation Hardening, Destination Isolation & Consolidation

Branch `claude/nice-bell-vohhck` (Phase 2 at `4f34ba6`, from main `71f35e1`, RespectCraft 0.6.0). **Merged into `main`** by PR #70
(merge commit `38508d4`), **not released**. `mod_version` is unchanged (0.6.0). The generator was not rewritten.

- Guide: `docs/DIMENSION_RIFTER.md`, section *Phase 2.1*, which holds the policies and every measurement.
- Roadmap: `docs/DIMENSION_RIFTER_ROADMAP.md`.
- Evidence: `docs/archive/evidence/rifter_phase2_1/`.

## What changed

| Area | Where | Notes |
|---|---|---|
| Destination isolation | `rifter.RiftIsolation` (new), `RiftSession` (`safePos`, `safeRegion`, `lastRecovery`) | Periodic O(1) check every 10 ticks, plus login, respawn and arrival. Pearl and chorus teleports cancelled; Nether portal blocked. Recovery never kills or takes items. Operators in creative/spectator are exempt. |
| Atomic allocation | `rifter.worldgen.RiftRegionTable` | Atomic slots shared by the server and the chunk workers. `TOUCHED` = free region a chunk asked for (never allocated afterwards). `CONFLICT`/`CORRUPT`/`UNSUPPORTED` = quarantine. |
| Save hardening | `RiftProfileStore` (format 2), `RiftRegionFiles` (new) | Entries decoded one by one; unreadable entries kept verbatim; regions with chunks on disk reserved at load (header scan only); an unreadable file copied to `.dat.unreadable-<ms>`. |
| Generation versioning | `RiftTerrain.ALGORITHM` (1) per stored region; golden fingerprints in `ResonanceSelfTest` | Separate from the resolver version. An unknown algorithm means quarantine and never generation. |
| Resolver v2 | `ResonanceResolver` (resonance focus), `GenerationProfile.VERSION` 2, preview line | A strong recipe normally gets a compatible world type. Stored v1 profiles are unchanged. |
| Generator fixes | `RiftChunkGenerator` (own seed per animal pass), `RiftTerrain.veins` (pure ore veins) | The terrain algorithm itself is unchanged: the golden fingerprints still match. |
| Diagnostics | `RifterCommands`: `regions [list]`, `isolation <player>`, `resonance survey`, `resonance census` | `visit` (dev) now also unlocks the destination in the journal. |
| Statistics | `rifter.resonance.ResonanceSurvey` (new, pure) | Used by the command and the smoke test. |
| Tests | `ResonanceSelfTest` (isolation rule, table races, store decoding/quarantine, golden terrain, v2 focus), smoke test (`survey`, `regions`) | |

## Defects found and fixed

1. **Recovery put the player on the edge.**
   - Cause: the safe position was recorded up to the bound, and the recovery cleared it.
   - Effect: the next step crossed the bound again and sent the player to the region landing on the far side of the island.
   - Fix: safe positions are recorded only 16+ blocks inside the bound and are kept after use.
   - Retest: walking past 900 brought the player back to x = 883, and again on the next attempt.
2. **The first recovery was silent.** `lastRecovery = Long.MIN_VALUE` overflowed the throttle (`now - MIN_VALUE`), so
   there was no message and no log line. It now starts at −1,000,000.
3. **OR-gate requirement summary stayed red with the requirement met** (code OR item, holding the item). The colour now
   follows the server's availability.
4. **Phase 2, found by its census:** every animal pass of a chunk reused the same random state, so the passes repeated
   the same group. Each pass now has its own seed.
5. **Phase 2 resolver:** 64 Stone + 8 Obsidian gave a rocky world in only ~35% of seeds. Resolver v2 gives a rocky world in
   86% of 64 seeds (barren 42%, mountainous 33%, volcanic 11%; focus 78%).

## Policies (summary; full text in the guide)

- **Isolation.** A player may stand only inside a region whose destination meets three conditions: allocated, not
  quarantined, and unlocked in their own journal. They must also be within 900 blocks of its centre. Anything else is
  recovered.
- **Save compatibility.**
  - Phase 2 stores (format 1) and v1 profiles load unchanged.
  - Nothing is deleted or rewritten automatically.
  - A damaged entry or region is quarantined; the other destinations keep working.
  - Region files are never removed.
- **Versioning.**
  - Resolver version: how a profile was made. It is never re-run on stored profiles.
  - Terrain algorithm: how chunks are made, stamped per region.
  - A changed algorithm gets a new number and the old one is kept. An unknown number means quarantine.

## Acceptance matrix

Legend: ✅ tested and passed · ⚠️ partly tested · ❌ not tested. "Real client" = two NeoForge clients (Ana 1280×720,
Bia 854×480) on a dedicated server in this container.

| Feature | How it was tested | Result |
|---|---|---|
| Isolation rule, table races, store decoding, quarantine, golden terrain, v2 focus | `ResonanceSelfTest` inside `/respectcraft selftest` (smoke test) | ✅ |
| Isolation: `/tp` past the bound | Real client: Ana to x = 950, back to the safe position | ✅ |
| Isolation: walking or bridging past the bound | Real client: a bridge from region 0 towards region 1; back to x = 883 (after fix 1) | ✅ |
| Isolation: ender pearl | Real client: pearl thrown past the bound, cancelled with the message, position kept (`19_…`) | ✅ |
| Isolation: unauthorized player | Real client: Bia teleported into Ana's region, sent at once to the Overworld spawn (log line) | ✅ |
| Isolation: Nether portal | Real client: fire in an obsidian frame in the rift, no portal (`20_…`) | ✅ |
| Isolation: reconnect inside a destination | Real client: Ana reconnected in region 0 after a server kill; "allowed", safe position kept | ✅ |
| Isolation: elytra, vehicles, chorus fruit, respawn at a bed | Not driven in game. The periodic check covers any movement, and chorus uses the same event as the pearl | ⚠️ |
| Exploration never uses a free region | Rule + `TOUCHED` marks in the self-test; `regions` showed 0 touched after the bridge and flight tests | ✅ |
| Concurrent discoveries | Real client: Ana and Bia confirmed at the same time. Two destinations; exactly the selected items consumed (`11_…`, `12_…`) | ✅ |
| Death during discovery | Real client: `/kill` at 4 s of a 12 s scan. 16 stone kept, nothing stored (`13_…`, `14_…`) | ✅ |
| Logout during discovery | Real client: Bia's client killed (`kill -9`) mid-scan. 16 sand kept, nothing stored (`15_…`) | ✅ |
| Abrupt server kill | Unplanned (worker restart) and deliberate `kill -9` during Bia's travel preparation. Store reloaded (17 profiles, 16 regions, 0 quarantined); Bia kept her pearls; journal "discovered", not visited | ✅ |
| Procedural travel and arrival | Real client: Ana to a volcanic world (region 0); Bia to an archipelago (region 16, on a floating island) (`17_…`, `24_…`) | ✅ |
| Return from a procedural destination | Real client: 5 s tether charge, back in the Overworld (`21_…`) | ✅ |
| Preparation timeout | Timeout set to 5 s; the fresh region was ready in time, so the timeout path was not reached | ❌ |
| Authored gates: item-only | Real client: travelled with the compass (`01_…`, `02_…`) | ✅ |
| Authored gates: code OR item | Real client: granted with the item and without the code (`03_…`, `04_…`). Colour fix 3 not visually rechecked | ✅ |
| Authored gates: several items / consumed per trip | Real client: 2 blaze rods taken per trip, ghast tear and clock kept (`05_…`) | ✅ |
| Authored gates: item tag | Self-test and data only | ⚠️ |
| Authored gates: relic | Real client: locked without the relic, available with it in storage (`06_…`, `07_…`). The requirement shows the raw relic id | ✅ |
| Authored gates: quest | Real client: locked without the quest (`08_…`), also in creative. Met state not reached in game | ⚠️ |
| Creative | Real client: travelled through the several-items gate; 2 rods and the clock kept (`09_…`) | ✅ |
| Small window | Real client: Bia 854×480, GUI 2 (`22_…`, `23_…`) | ✅ |
| Reduced motion, narrator | Enabled on Bia's client; no layout problem seen. Narrator speech not checked (no audio in the container) | ⚠️ |
| Material influence statistics | `resonance survey` over 64 seeds for several recipes (guide table); smoke test asserts the rocky share | ✅ |
| Terrain, biomes, ores consumed | `resonance census` on 14 destinations (guide table) | ✅ |
| Monster spawning follows hostility | Night tests: 58–59 monsters at hostility 0.60, 0 at 0.20 | ✅ |
| Animal density | Counts measured: on/off and passes follow density, but counts follow biomes (noisy) | ⚠️ |
| Performance | `/tick query` and heap during discovery, travel, two-player exploration and restart (guide table) | ✅ |
| Build, smoke test, Python checks | See *Tests run* | ✅ |

## Tests run

All of these ran in this container on the final code. The only commits after the runs are documentation and evidence.

| Check | Result |
|---|---|
| `./gradlew build --offline` | BUILD SUCCESSFUL |
| `bash .github/scripts/server-smoke-test.sh` (fresh world) | "Teste de smoke do servidor dedicado: OK". It includes `RespectCraft self-test: OK` (with `ResonanceSelfTest`, `RifterSelfTest`, `RelicSelfTest`, `ArcaneSelfTest`), three terrain probes at 6/6 columns, `Rift regions: 3/256 allocated … OK` and the 64-seed survey (rocky 86%). |
| 15 Python/asset checks (`bbsync`, `test_export`, `check_shaders`, `make_sigils --check`, `make_icons --check`, `test_rigkit`, `validate_rig --repo`, `strawberry_finishers --check`, `test_scenekit`, `make_templates --check`, `make_relic_assets --check`, `import_pack --check`, `import_kit --check`, rifter `import_assets --check`, anomalous `make_content --check`) | all exit 0 |
| Material survey batch (15 recipes × 64 seeds) on a dedicated server | guide table |
| Real clients and multiplayer | acceptance matrix above; `/tick query` and heap samples in the guide |

The first smoke run on this machine failed two count checks ("3 stored", "3/… allocated") because the script reuses
`run/world`, and the leftover test world already held 18 profiles. With the test world moved aside it passed. CI always
starts from an empty `run/`.

## Limitations

- One shared experimental level with at most `maxRegions` regions. No recycling and no cleanup command.
- Falling into the void at a region's edge kills, like the End.
- Beds work in the rift level.
- Volcanic worlds have no monsters, because lava light keeps the ground above the block-light limit of 0.
- Animal counts follow biomes more than density.
- No structures. Gravity, stability, danger and sky are recorded only.
- `census` and `probe` stall the server for 1–4 s (admin tools).
- The timeout path is untested in game.
- The relic gate shows the raw id.
- "Saved to your journal" is visible while a discovery is still resolving (cosmetic).
- The screen's "last result" line is lost on reconnect.

## Recommended next milestone

**Phase 3, Production Procedural Dimension Lifecycle**, after the owner answers the questions still open in the
roadmap:
- the storage budget;
- the cleanup policy (manual archive or export);
- keep one shared level with regions, or use a pool of pre-registered levels;
- the default capacity;
- a portable recipe code for cross-server sharing.

The remaining Phase 2 content work can run in parallel: destination-bound keys, catalysts, journal notes, quest and relic
hooks, a balance pass and the first authored dimension.

## Status after consolidation

- Phase 2 + 2.1 merged into `main` (PR #70, merge commit `38508d4`, head `a5699f7`, CI green). No release; `mod_version` 0.6.0.
- Dimension Rifter development is **paused** by the owner. Phase 3 is not started; its provisional direction is in
  `docs/DIMENSION_RIFTER_ROADMAP.md` (Phase 3).
- The smoke test now creates a fresh world per run under `run/smoke_worlds/<date>-<pid>` (`level-name`), so it never
  reuses or deletes the development world `run/world` (the local false failure described in *Tests run*).
- Pending validation: everything marked ⚠️/❌ in the acceptance matrix above.
