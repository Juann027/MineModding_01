# Dimension Rifter — guide (Phase 1)

The Dimension Rifter (`respectcraft:dimension_rifter`) is a 1×1×2 arcane workstation that discovers, records, authorizes
and opens rifts to destinations. Phase 1 covers the workstation, its own GUI, the destination framework, codes, keys
and requirements, the per-player journal and a safe end-to-end travel flow. The roadmap is in
[`DIMENSION_RIFTER_ROADMAP.md`](DIMENSION_RIFTER_ROADMAP.md).

## Playing

1. Craft a **Dimension Rifter**:

   ```
   A P A
   G A G
   O O O
   ```

   A = amethyst shard, P = ender pearl, G = gold ingot, O = obsidian.

   Place it on solid ground; it needs two free blocks of height. It faces you and needs an iron pickaxe to drop.

2. **Right-click either half** to open the Rifter screen. Opening plays `interact`; it never starts travel.

3. Use the four sections:
   - **Navigation:** shows the selected destination (art, sky, known environment, stability/danger meters, key slot,
     first requirement). Change it by scrolling over the viewport or with ←/→. Then press **Travel**.
   - **Discovery:** **Scan** sweeps for a signal (4 s). It either resolves an undiscovered scan-discoverable destination
     (40 % chance when one exists) or records a procedural signature. Procedural signatures cannot be travelled to
     until Phase 3.
   - **Journal:** search, filter (All, Favs, Seen, Open, Locked), cards with status, details, and **Plot route**, which
     selects the entry in Navigation. Toggle favourite by clicking a card's icon, by right-clicking the card, or with F.
   - **Authorization:** type or paste a destination code and press **Validate**. A valid code records the destination;
     if its requirements are met, it unlocks it (ON_UNLOCK costs are taken here).

4. **Return** (the footer button) opens a rift back to the point where your last rift left from.

5. The **Dimensional Key** (`respectcraft:dimensional_key`) can be used anywhere: stand still for 5 s to open a return
   rift to the same point. It has a 30 s cooldown and is not consumed. Craft it with:

   ```
     A
   G P G
     G
   ```

Travel flow:

1. **Scanning:** the server loads the target area asynchronously.
2. **Access granted:** a safe arrival spot was found.
3. **Rift opening** (5 s).
4. **Teleport.**
5. **Rift active**, then **closing** on the workstation.

Nothing is consumed and nothing is written to your journal until the teleport is confirmed. Logging out, dying,
walking away (more than 6 blocks), breaking the Rifter, Abort or a server stop all cancel, and nothing is taken.

### Keyboard and accessibility

| Key | Action |
|---|---|
| Tab / Shift+Tab | Move focus |
| Enter / Space | Activate the focused control |
| 1–4 | Switch section |
| ←/→ | Change destination (Navigation) |
| ↑/↓ | Move through the list (Journal) |
| F | Toggle favourite (Journal) |
| Ctrl+V or the paste button | Paste a code |
| Esc or the inventory key | Close |

- Every control has a tooltip. Text cut by an ellipsis shows its full value on hover.
- The narrator reads focus changes and results.
- The K menu's **reduced motion** setting replaces animated sheets with their still frames and stops the subject's bob.
- The screen works without shaders.
- It uses the kit's 384×240 layout and switches to the 320×240 compact layout when the scaled screen is narrower than
  384. Both are centred at integer pixels, which covers the smallest GUI (320×240) as well as GUI 2 and GUI 3.

## Test codes and destinations

| Destination | Kind | Discovery | Code | Requirement | Travel |
|---|---|---|---|---|---|
| `respectcraft:overworld` | registered | public | — | — | yes (surface, scaled) |
| `respectcraft:the_nether` | registered | public | — | 1 ender pearl, **consumed once on unlock** | yes (inside the caverns, y ≤ 120) |
| `respectcraft:inverted_realm` | authored | scan or code | `VRTX-7Q2M` | Dimensional Key, **never consumed** | yes (y ≤ 140) |
| `respectcraft:time_warp` | secret | code only | `W4RP-ECH5` | — | **sealed**: recorded only; travel stays pocket-watch only (Etapa 4.15) |
| `respectcraft:dev/calibration_ground` | registered, dev | code | `DEVX-CA7B` | — | yes (Overworld spawn) |
| `respectcraft:dev/sealed_vault` | authored, dev | code | `DENY-TEST` | a barrier block, consumed per trip | demonstrates denial |
| procedural | procedural | scan or code | `PRC-XXXX-XXXX` | — | no (Phase 3) |

- Dev destinations are visible only to operators (permission 2), or to everyone with `devDestinationsForEveryone`.
- Procedural codes have 7 data characters and 1 check character (Crockford Base32, weighted mod 31). A code with a
  typo is refused as unknown.

### Codes

- **Normalization:** separators (`- – — _ . /`) and spaces are removed and letters are uppercased. O is read as 0, and
  I and L as 1.
- **Length:** 4–16 characters after normalization, at most 32 characters typed.
- **Refusals:** anything else is refused, with a reason (`empty`, `too_long`, `too_short`, `invalid_characters`,
  `unknown`).
- **Rate limits:** 8 code attempts per minute per player; every Rifter action has a 4-tick minimum interval and a cap
  of 40 per minute. The screen's automatic refresh has its own budget (10-tick interval, 30 per minute), so it can
  never make the next click fail as "too fast" (Phase 1.1 fix).
- The client never sends destination data, only intents (`refresh`, `travel <id>`, `return`, `scan`, `authorize
  <code>`, `favorite <id>`, `cancel`). The `<id>`/`<code>` argument is at most 64 characters, and every intent is
  re-validated on the server.

## Destination data format

Files live at `data/<namespace>/rifter_destination/<path>.json`, and the id is `<namespace>:<path>`. A file that does
not parse is skipped and logged; the rest still load.

```jsonc
{
  "kind": "registered | authored | secret | event | temporary",   // "procedural" is reserved for the provider
  "display": {
    "name": "translation key, or literal:Text",
    "description": "translation key (optional)",
    "art": "destinations/<asset>",        // GUI kit asset id; default destinations/unknown
    "sky": "backgrounds/<asset>"          // default backgrounds/observatory
  },
  "discovery": "public | code | scan | secret", // secret = never sent to clients before discovery
  "codes": ["ABCD-1234"],                   // unique across all files; the PRC prefix is reserved
  "target": { "type": "dimension", "dimension": "minecraft:the_nether",
              "arrival": { "mode": "surface | cavern | spawn", "max_y": 120, "radius": 16 }, "scale": true },
  // or { "type": "sealed", "reason": "translation key" }
  // or { "type": "worldforge", "export": "<export id>", "dimension": "<ns>:<dim>", "seed": "...", "preset": "...", "arrival": {...} }
  "environment": {                          // every field optional: missing = "Unknown" in the GUI, never invented
    "temperature": "key", "gravity": "key", "atmosphere": "key", "summary": "key",
    "stability": 0-100, "danger": 0-100
  },
  "requirements": [ /* see below */ ],
  "dev_only": false,
  "order": 100
}
```

Field notes:

- **`target` types:** there is no type that runs commands. An unknown type refuses the file.
- **`scale`:** applies the vanilla coordinate scale between the two dimension types.
- **`arrival.mode`:**
  - `surface` uses the heightmap.
  - `cavern` scans down from `max_y` for a two-block air gap over a solid floor.
  - `spawn` uses the world spawn.

  Arrival is searched in rings up to `radius` blocks. It refuses any fluid (water and lava included), fire, campfires, magma, powder
  snow, cactus, sweet berries, wither roses, pointed dripstone and portals.

### Requirements

| type | fields | notes |
|---|---|---|
| `item` | `item`, `count` 1–64, `consume` `never`/`on_unlock`/`on_travel` | |
| `item_tag` | `tag`, `count`, `consume` | |
| `advancement` | `id` | done for the player |
| `quest` | `id` | completed or claimed (Quest Engine) |
| `relic` | `id`, `equipped` | owns (or has equipped) a relic (Relic Framework) |
| `boss_defeat` | `entity` | **reserved**: always "cannot be checked yet" (the Core keeps no per-player boss record) |
| `all` / `any` | `requirements` | composite |

Addons register new types with `RifterRequirement.register(type, codec)` from the mod constructor.

**Consumption is transactional:**

1. The server plans every cost against the inventory, without double-counting items between costs.
2. It re-verifies the plan in the same tick it commits.
3. It takes only what was planned. A stale plan is refused and nothing is taken.

**When costs are taken:**

- `on_unlock` costs are taken when a code is authorized, or on the first trip.
- `on_travel` costs are taken on every trip, right after the teleport is confirmed.
- Creative mode, or `consumeItems = false`, consumes nothing.

## Persistence and ids

| Data | Where | Notes |
|---|---|---|
| Journal | attachment `respectcraft:rifter_journal` (`format`, `entries`, `return_point`, `scans`; per entry `discovered_at`, `unlocked_at`, `first_visit_at`, `last_visit_at`, `visits`, `favorite`, `note`) | Copied on death. Survives workstation destruction and restarts. |
| Session | attachment `respectcraft:rifter_session` | Never saved. |
| Workstation | block entity NBT (`format`, `phase`, `phase_start`, `hold`, `serial`, `preview`) | Saves only the animation state. |

Journal limits and recovery:

- At most 256 entries, 64 of them procedural; notes are cut to 64 characters.
- Unknown ids, for example from a removed datapack, are kept, never deleted.
- After a restart, a workstation that was saved in a busy phase plays `rift_closing` or `access_denied` and returns
  to idle. The lock is never restored.

## Multiplayer and ownership

- Several players may have the screen of one Rifter open; each gets their own filtered snapshot.
- One **operator** drives a workstation at a time. The lock lives in the block entity, is never saved, and is released
  on every exit. Requests run on the server thread, so the first one claims the lock.
- A player runs at most one session.
- A watchdog (every 8 ticks) closes the workstation's animation if its operator vanished.
- Items never enter the Rifter, so closing, breaking or disconnecting can never lose or duplicate them.
- The menu has no slots, so while it is open it mirrors the viewer's **own** changed inventory slots to their client
  (Phase 1.1); key and pearl indicators stay current when items arrive or leave with the screen open.
- A failure the operator cannot see on the screen (workstation broken by someone else, left the range) is shown on the
  action bar (Phase 1.1).
- The journal is personal. Shared discoveries are a later phase.

## Commands (`/respectcraft rifter`, permission 2)

| Command | Purpose |
|---|---|
| `anim <pos> <phase>` | Previews any of the nine clips. Loops end on their own; refused while someone operates the Rifter. |
| `check` | Catalog health: loaded and invalid files, travel-capable destinations, missing levels, codes. |
| `codes` | Lists every code. |
| `resolve <code>` | Normalizes and resolves a code. |
| `verify [pos]` | Places a Rifter, checks both halves and the single block entity, breaks each half and expects exactly one drop. Used by the smoke test. |
| `journal <player> show\|clear\|discover <id>\|unlock <id>` | Inspects or edits a journal. |

## Configuration

`respectcraft-rifter-server.toml` (SERVER):

| Setting | Default |
|---|---|
| `interactionRange` | 6 |
| `prepareTimeoutSeconds` | 20 |
| `scanSeconds` | 4 |
| `riftActiveSeconds` | 6 |
| `travelCooldownSeconds` | 5 |
| `tetherChargeSeconds` | 5 |
| `tetherCooldownSeconds` | 30 |
| `consumeItems` | true |
| `devDestinationsForEveryone` | false |
| `scanFindPercent` | 40 |

## Animations and presentation

- **The block entity's phase is the single source of truth.** It is saved and travels in the vanilla block entity
  update packet with a `serial`. A client that reloads the chunk, or joins late, resumes the current clip.
- **One-shots chain back to idle** (`thenPlay(clip).thenLoop(idle)`). `rift_opening` holds its last frame until
  `rift_active`.
- **The workstation never moves the camera** and never shakes the screen.
- **`RifterPresentationEvent`** (`PhaseChanged`, `TravelCompleted`, on `NeoForge.EVENT_BUS`) is the optional VFX
  boundary for Phase 6. It is informative only, and nothing depends on a listener.
- **FX anchors** are the six empty bones in the model: `fx_core`, `fx_rift_origin`, `fx_energy_emission`,
  `fx_key_insert`, `fx_console`, `fx_ground_sigil`. The self-test checks that they are present.
  `RifterPresentationEvent.anchorOffset` gives their rest-pose offsets.

## Assets

The delivered sources stay untouched:

- `model_sources/block/dimension_rifter/`: bbmodel, geo, animations, textures, glowmask, TECH_SPEC, renders. The
  28 MB preview GIFs were left out of the repository.
- `ui_kits/dimension_rifter_v1/source/`: the full Arcane Dimensional UI kit.

`tools/rifter/import_assets.py` is the only path to the runtime copies:

- `geo/block`, `animations/block`, `textures/block` (with `_glowmask`)
- `textures/item/dimensional_key.png`
- `assets/respectcraft/dimension_rifter/{assets,layouts,animations}.json`
- 221 GUI sprites in `textures/gui/dimension_rifter/`

The files are copied byte for byte and the contracts are checked: nine animations, six anchors, every layout
reference. CI runs it with `--check`; do not edit the copies by hand.

## Performance notes

- **No per-tick disk access, world scans or synchronous generation.** Target chunks use a ticket
  (`respectcraft_rift`, distance 2, value = the session's player, so two sessions aimed at the same chunk never share
  one ticket — Phase 1.1 fix) and are polled with `getChunkNow`. A 20 s timeout fails without consuming anything.
- **The workstation ticks only on the server, only the lower half.** It checks for nearby players every 20 ticks and
  runs the watchdog every 8 ticks.
- **Rendering:** one GeckoLib model per workstation, an explicit render box, and an 80-block view distance. The
  emissive glow comes from GeckoLib's glowmask layer.
- **Snapshots are on demand:** on open, on changes, and every 5 s while the screen is open. The client cache keeps at
  most 8 results and is cleared on logout.
