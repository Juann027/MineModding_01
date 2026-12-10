# Handoff — Dimension Rifter, Phase 1 (core foundation and Arcane GUI)

Version: no change to `mod_version` (0.5.7). Recommended release when the owner asks: **0.6.0**. The Rifter is a
major new system with new registries and save data, but it breaks nothing, so this is a minor bump.

Guides:

- [`docs/DIMENSION_RIFTER.md`](../DIMENSION_RIFTER.md): playing, data format, codes, commands, config.
- [`docs/DIMENSION_RIFTER_ROADMAP.md`](../DIMENSION_RIFTER_ROADMAP.md): Phases 1–7 and the verified platform limits.

## What exists

| Area | Classes / files |
|---|---|
| Registries | `rifter.DimensionRifter`: block, block entity, item, Dimensional Key, menu; ids `respectcraft:dimension_rifter`, `respectcraft:dimensional_key`. |
| Block | `rifter.block.DimensionRifterBlock`: door-style 1×2, FACING + HALF, loot only from the lower half, Creative break without a drop, `PushReaction.BLOCK`, interaction from either half. |
| Block entity | `rifter.block.DimensionRifterBlockEntity`: phase state machine (single source of truth), `serial` for resets, operator lock (never saved), watchdog, preview runs. |
| Phases | `rifter.RifterPhase`: the nine exact clips. Ordinals are saved and sent over the network, so new values go only at the end. |
| Rendering | `client.rifter.DimensionRifterRenderer`: GeckoLib + `AutoGlowingGeoLayer`, render box, view distance, item provider. |
| Destinations | `rifter.destination.*`: `RifterDestination` (record + codecs), `DestinationRegistry` (datapack reload, providers), `DestinationProvider`, `DestinationCodes`, `ProceduralSignatures`. |
| Requirements | `rifter.requirement.*`: `RifterRequirement` (extensible types), `RifterRequirements` (item, item_tag, advancement, quest, relic, boss_defeat, all, any), `ItemTransaction`. |
| Journal | `rifter.journal.RifterJournal`: attachment `respectcraft:rifter_journal`, copied on death, `format` 1. |
| Service | `rifter.RifterService`: **the only owner** of Rifter gameplay (open, requests, travel/return/tether, scan, authorize, favourite, ticking, commit, cancellation, snapshots). |
| Session | `rifter.RiftSession`: attachment `respectcraft:rifter_session`, never saved. |
| Arrival | `rifter.RifterArrival`: ticket `respectcraft_rift`, `getChunkNow` polling, safe-spot search. |
| Rules | `rifter.RifterRules`: pure (limiter, scale, border, progress, scan seed). |
| Config | `rifter.RifterConfig`: `respectcraft-rifter-server.toml`. |
| Presentation | `rifter.RifterPresentationEvent`: the optional VFX boundary, plus anchor rest offsets. |
| Network | `network.RifterNetworking` (Request/Snapshot/Result), `network.RifterClientCache`. |
| GUI | `client.rifter.DimensionRifterScreen` (extends `RespectScreen`, `MenuAccess`), `RifterUiKit` (manifests), `RifterDraw` (nine-slice, tile, flip, frames, text), `RifterClient` (registration). |
| Commands | `rifter.RifterCommands`: `/respectcraft rifter anim\|check\|codes\|resolve\|verify\|journal`. |
| Self-test | `selftest.RifterSelfTest`. |
| Data | `data/respectcraft/rifter_destination/*.json`; recipes `dimension_rifter`, `dimensional_key`; loot table; the pickaxe and iron-tool tags. |
| Assets | `tools/rifter/import_assets.py` (only path; `--check` in CI). Sources: `model_sources/block/dimension_rifter/`, `ui_kits/dimension_rifter_v1/source/`. |

## Decisions

- **The menu has no slots.** The key "slot" displays the matching item from the player's inventory. Items never enter
  the workstation, which removes any loss or duplication path (break, disconnect, two viewers).
- **Consumption happens only at commit.**
  - Costs are planned and verified.
  - The teleport happens and is confirmed.
  - Only then are the planned items taken, in the same tick.
  - `on_unlock` costs are taken at authorization, or on the first trip if never authorized.
  - Any earlier failure consumes nothing and records nothing.
- **The phase is server-owned and travels in the block entity update packet.** The `serial` forces animation resets,
  so chunk reloads and late joiners resume the right clip without extra packets. Busy phases do not survive a restart.
- **Preparation is asynchronous.** A region ticket at distance 2 is polled with `getChunkNow` during the
  scanning/granted animations, with a 20 s timeout. There are no synchronous loads, platforms or block placement.
- **Secrets never reach the client before discovery.** Undiscovered code/scan destinations appear only as masked
  signals (`masked:N` ids, no name or art).
- **Time Warp is sealed.** The Rifter records it but never opens it, because CLAUDE.md keeps Time Warp travel
  pocket-watch only (Etapa 4.15).
- **The End is not a destination in Phase 1.** Arrival safety there (void, the dragon fight) needs dedicated rules;
  it is in the roadmap.
- **No fabricated stats.** Vanilla destinations carry only qualitative facts; stability and danger are Unknown.
  Procedural signatures carry nothing but their archetype.
- **WorldForge:** the `worldforge` target resolves only to an existing dimension; otherwise it reports "not
  installed". No WorldForge API is called (there is none at runtime). The format is based on its `EXPORTS.md` and
  `LIMITATIONS.md`.
- **Calamidade:** nothing is called. `RifterPresentationEvent` is the boundary for Phase 6, and the model's FX anchors
  are preserved and checked.

## GUI asset status

- **Integrated:** all 221 sprites, 15 animation sheets with their reduced-motion stills, and both layout variants
  (standard 384×240, compact 320×240) for the four sections, plus the authorization granted/denied state overrides.
- **Tab sprites:** the kit has tab sprites only as `tabs/navigation_*`, and its own layouts use them for all four
  tabs, so the screen does the same.
- **Not used in Phase 1:** the kit's mockups/previews/sequences (references only); `celestial/*_front/back`, moons,
  markers and similar layers (the layouts do not reference them); `slots/rare_artifact`; `inputs/checkbox_*`; the
  slider widgets.
- **Missing:** nothing required by the layouts (the import tool and the self-test both check every reference).

## Validation done

- `./gradlew build`: OK.
- `python3 tools/rifter/import_assets.py --check`: OK.
- `python3 tools/anomalous/make_content.py --check`: OK. That generator merges `en_us.json`, so its keys stay at the
  end of the file.
- Smoke test (dedicated server), `bash .github/scripts/server-smoke-test.sh`: **passed**, including
  `RespectCraft self-test: OK`. The Rifter part checks:
  - the catalog: 6 loaded, 0 invalid, 5 travel-capable, 0 missing levels, 4 codes;
  - code resolution (`VRTX-7Q2M -> respectcraft:inverted_realm`) and refusal (`invalid_characters`);
  - placement and breaking: both halves, a single block entity, one drop each way;
  - the `rift_opening` preview and the config file;
  - `RifterSelfTest` inside `/respectcraft selftest`.
- **One real client** (Xvfb with software rendering, 854×480, GUI 2, so the compact layout), on a dedicated server:
  - The model renders once, two blocks tall, facing the player.
  - The screen opens on right-click. All four sections draw from the kit, with tooltips.
  - A scan resolved the Inverted Realm signal (progress bar, then the result art).
  - `VRTX-7Q2M` authorized, with the "Route authorized" art.
  - Nether trip in Creative: nothing consumed.
  - Nether trip in Survival: 2 pearls during preparation and 1 after arrival. The player landed on solid ground in a
    cavern.
  - Walking away during scanning cancelled the trip. The player stayed in the Overworld and kept the pearl.
- **Not done:**
  - the standard layout (a window ≥ 384 scaled pixels wide);
  - the glowmask at night;
  - the narrator;
  - two players on one Rifter;
  - the return and tether flows in a client;
  - chunk reload during `rift_active`.

  The steps are in the next section.

## In-game test checklist (real client)

1. Give yourself the blocks with `/give @s respectcraft:dimension_rifter` and `/give @s respectcraft:dimensional_key`.
2. **Placement:** placing it needs 2 free blocks. Check that it faces you, that the model renders once, and that the
   glowmask glows at night.
3. **Breaking:** break the upper half in Survival with an iron pickaxe and expect exactly one drop. Break it in
   Creative and expect no drop and no orphan half.
4. **Animations:** `/respectcraft rifter anim ~ ~ ~ <phase>` for all nine phases. Reload the chunk (F3+A) during
   `rift_active` and check that the clip resumes.
5. **Screen:** right-click and check that `interact` plays and the screen opens. Try GUI 2, GUI 3 and the smallest
   window (compact layout). Then check Tab focus, tooltips and the narrator.
6. **Nether:** travel to the Nether with one ender pearl. The pearl must be taken only after arrival, and only the
   first time.
7. **Cancellation:** start a trip, then log out or walk away during scanning. Nothing is consumed and the workstation
   closes.
8. **Authorization:** `VRTX-7Q2M` with and without a Dimensional Key; `W4RP-ECH5` (sealed); `DENY-TEST` (operators
   only, denied).
9. **Discovery:** scan until a procedural signature appears in the Journal.
10. **Return:** use the Return button and the key tether (stand still for 5 s).
11. **Multiplayer:** with two players on one Rifter, the second sees "Another traveler is operating this Rifter".

## Limitations and next steps

See "Known limitations" under Phase 1 in the roadmap. Recommended next phase: **Phase 2** (destination content, key
attunement, real catalyst), then Phase 3, after the owner chooses the procedural approach.
