# Dimension Rifter — guide (Phases 1–2)

The Dimension Rifter (`respectcraft:dimension_rifter`) is a 1×1×2 arcane workstation that discovers, records, authorizes
and opens rifts to destinations. Phase 1 covers the workstation, its own GUI, the destination framework, codes, keys
and requirements, the per-player journal and a safe end-to-end travel flow. Phase 2 adds **Material Resonance** (materials
shape a procedural destination), immutable generation profiles, `RFT` reference codes, composite authorization rules and
a real experimental generator (see [Phase 2](#phase-2--material-resonance-and-the-procedural-foundation)). The roadmap is in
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
| `resonance catalog` | Material/archetype/family counts and invalid files (Phase 2). |
| `resonance profiles` | Stored profiles of this world, with archetype, seed, version and region. |
| `resonance preview <seed\|random\|PRC-…> [item*count …]` | Resolves a profile without storing or consuming anything; prints code, archetype, odds and a terrain survey. |
| `resonance probe <seed> [item*count …]` | Dev only: stores the profile, allocates a region, generates six columns **synchronously** and compares them with the predicted shape. Used by the smoke test. |
| `resonance visit <player> <RFT-…>` | Dev only: sends a player to a stored profile's landing (no costs). |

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
| `resonance.proceduralTravel` | `everyone` (`operators`, `disabled`) |
| `resonance.preparationItem` / `preparationCount` | `minecraft:ender_pearl` / 1 — paid once per player and procedural destination when it is unlocked (granted code authorization or first successful travel) |
| `resonance.visitItem` / `visitCount` | empty (free) / 1 — paid on every procedural travel |
| `resonance.consumeResonanceMaterials` | true — a successful discovery takes the selected materials |
| `resonance.maxRegions` | 256 (1–1024) |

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

## Phase 2 — Material Resonance and the procedural foundation

### Three access modes

| Mode | How the player uses it | What it resolves to | Where it is stored |
|---|---|---|---|
| **A. Authored** | Code in *Authorization* (and/or items, relics, quests…) | A destination file in `data/<ns>/rifter_destination/` (registered dimension, existing RespectCraft dimension, dev gate) | Journal entry (`discovered_at`, `coded_at`, `unlocked_at`) |
| **B. Random resonance** | *Discovery → Resonance*, materials selected, seed box empty, **Discover** twice | A new `GenerationProfile` from a server seed = hash(world seed, player UUID, journal `resonances` counter) | World registry `respectcraft_rift_profiles` + journal entry `respectcraft:rift/<code>` |
| **C. Seed resonance** | Same, with a `PRC-…` seed typed in the seed box | A profile from that seed **and** the selected materials | Same as B |

A resolved `RFT-…` code is a **finished destination**: it is entered in *Authorization*, never combined with materials,
so the same `RFT` code never changes meaning. A `PRC-…` code is a **seed**: in the Resonance seed box it is combined
with materials (new profile); typed in *Authorization* alone it resolves the Phase 1 procedural signature (its archetype
comes from the seed, `origin = signature`). The seed box tooltip says this in the game.

Authorization and discovery stay separate: a code records/discovers a destination (`coded_at`), the requirements decide
whether it may be unlocked and travelled to.

### Material Resonance — `data/<ns>/rifter_material/<id>.json`

| Field | Meaning |
|---|---|
| `items` / `tags` | Item ids and/or item tags that count as this material (a direct item id beats a tag match). |
| `category` | Display group (`terrain`, `frozen`, `spatial`, `volcanic`, …). |
| `influences` | Property → contribution at the reference quantity (−1…1). |
| `strength` | Multiplier of all contributions (default 1). |
| `priority` | Order of application when contributions are clamped (default 0). |
| `quantity` | `curve` (`linear`, `diminishing`, `sqrt`, `log`), `reference` (count giving factor 1), `min`, `max` (counts outside are refused). |
| `min_contribution` / `max_contribution` | Clamp of each contribution after the curve. |
| `archetypes` | Archetype id → extra weight (scaled by the quantity factor). |
| `biome_families` | Family id → extra weight. |
| `incompatible` | Materials that may not be combined with this one (the request is refused with the pair named). |
| `requires` | Materials that must also be present. |
| `synergies` | `with` (materials) + `influences`: extra contributions when all are present. |
| `guarantee` | `archetype` + `min_count`: at that quantity the archetype is forced (still subject to restrictions). |
| `restrict_archetypes` | Only these archetypes may result while this material is present. |
| `unlocks` | Destination ids this material attunes (the authored destination is offered instead of a random one; example: Nether Star → `respectcraft:dev/resonance_vault`). |

Validation (`ResonanceCatalog.parse`): unknown properties, NaN/infinite numbers, negative weights, empty item lists,
`min > max`, unknown references are reported as invalid files (`/respectcraft rifter resonance catalog`) and the file is
skipped; nothing crashes. A request allows at most **8 material kinds**, and each count is capped by its definition.

**Shipped examples (development balance, not final):** grass block, dirt, stone, sand, ice, packed/blue ice, amethyst
shard, ender pearl, end stone, echo shard, sculk, blaze powder, magma block, prismarine, obsidian, moss block, emerald,
diamond, nether star, soul sand. Examples of composition: pearls + amethyst + moss raise floating land, crystal biomes
and diversity (pearl/moss synergy); magma + blaze raise the volcanic weight, temperature and hostility; packed ice is
incompatible with blaze powder, magma and sand, and guarantees *Frozen* at 32.

### Properties and who uses them

Every property is labelled in the GUI and the journal: no marker = **used by generation**, `*` = **recorded only** (resolved
and saved, no runtime consumer yet), `°` = **reserved** (accepted and saved for a later phase).

| Use | Properties |
|---|---|
| Generation (native provider) | `terrain.elevation`, `verticality`, `mountains`, `islands`, `floating`, `caves`, `water`, `roughness`, `fragmentation`; `biomes.diversity` (biome count), `biomes.scale` (cell size); `resources.ores` (extra veins), `resources.rare` (diamond/emerald share); `creatures.density` (0–3 animal passes at chunk generation), `creatures.hostility` (< 0.25 = no natural monsters); `environment.temperature`, `environment.humidity` (biome family choice; temperature also freezes the sea) |
| Recorded only `*` | `structures.frequency`, `structures.ruins`, `structures.dungeons`, `creatures.diversity`, `environment.stability`, `environment.danger` |
| Reserved `°` | `structures.landmarks`, `creatures.rare_encounters`, `environment.gravity`, `environment.daylight` |

No structures are generated yet, and gravity/daylight/stability/danger have no gameplay effect.

### Archetypes — `data/<ns>/rifter_archetype/<id>.json`

`name` (lang key), `art` (GUI picture), `weight` (base weight), `generation` (`native` = the experimental provider can build
it, `profile_only` = resolved and recorded but **not travel-capable**), `properties` (base values), `biome_families`
(weights), `constraints` (property → `[min, max]` applied after the materials), `blocks` (`top`, `filler`, `stone`,
`deep`, `fluid`), `creatures` and `structures` (category tags, recorded only).

Shipped: terrestrial, mountainous, oceanic, archipelago, floating islands, volcanic, crystalline, frozen, desert, lush,
barren, alien (native); **subterranean** and **chaotic** (profile-only).

### Biome families — `data/<ns>/rifter_biome_family/<id>.json`

`biomes` (vanilla or modded biome ids), `temperature`, `humidity` (0–1, used to rank families against the profile's
climate) and an optional `surface` override (`top`, `filler`). Twelve shipped: temperate, lush, arid, badlands, frozen,
ocean, peaks, volcanic, crystal, sculk, barren, alien.

### Resolution

`ResonanceResolver.resolve(catalog, seed, origin, materials)` is a pure function:

1. Validate the selection (counts, kinds, `requires`, `incompatible`).
2. Start from the property defaults; add each material's contributions (quantity curve × strength, clamped), then synergies.
3. Archetype weights = base weight + material weights (+ guarantees, minus restrictions); pick one with a `SplittableRandom`
   seeded by the seed (order of materials never matters).
4. Merge the archetype's base properties, apply its constraints, clamp every property to its range.
5. Rank biome families by archetype weight × material weight × climate distance; pick `1 + round(diversity × 7)` biomes
   (max 8).

The GUI preview calls the same function; it is free, debounced (6 ticks) and has its own rate limit. **Previews never
consume or reroll**: the random seed only advances when a discovery is committed, so re-previewing an unchanged request
shows the same result.

### Generation profile (immutable, versioned)

`GenerationProfile` (`version` = 1, `seed`, `origin` (`random`/`seed`/`signature`), `archetype`, `materials`
(`material`, `count`), `properties`, `biomes`, `blocks` (`top`, `filler`, …), `provider`, `fingerprint`, optional
`preset`). It is stored once per world in the SavedData `respectcraft_rift_profiles` (Overworld; `format`, `profiles`
(`profile`, `region`, `created`), `touched`), at most 4096 profiles. Journals store only the destination id
`respectcraft:rift/<code>`, never the profile.

Raw inputs, material definitions, the resolved profile, the destination identity and the physical region are separate.
A stored profile is never recomputed: changing or deleting a material/archetype file does not change existing
destinations (self-tested). `fingerprint` records a hash of the definitions used, for diagnostics only.

### Codes and reproducibility

| Code | Form | Contains | Reproduces |
|---|---|---|---|
| Authored | 4–16 characters, not starting with `PRC`/`RFT` | Whatever the destination file lists | Wherever the same datapack is installed |
| `PRC-XXXX-XXXXC` | 35-bit seed + check character (Phase 1) | Seed only | Seed + same materials + same algorithm version + same material/archetype data ⇒ same profile on **any** world or server (verified: the smoke world and a flat test world both resolved `PRC-0000-01AF` + 32 prismarine to `RFT-G4RH-SCPQX`, Mountainous). Different data or version ⇒ possibly a different profile. |
| `RFT-XXXX-XXXXC` | 40-bit hash of the canonical profile + check character | A reference into this world's registry | **Same world only.** Another world/server does not have the profile; the code is refused as unknown. Collisions are handled by salting the hash. |

A short code cannot hold a material list or a full profile; portable recipe codes were not added (they would be long).
Determinism (same inputs ⇒ same profile, same code; order independence; terrain identical after save/load) is checked in
`ResonanceSelfTest`.

### Generation provider and the experimental level

- Providers: `respectcraft:native_experimental` (this phase), authored dimensions (Phase 1 targets), installed WorldForge
  exports (`worldforge` targets, resolvable since Phase 1). A future WorldForge generation provider plugs in through the
  profile's `provider` and `preset` fields; no WorldForge API is assumed (WorldForge Studio 1.2.0 has no runtime
  generation API or terrain recipes).
- One **pre-registered** level, `respectcraft:rift_experimental` (data: `dimension_type`, `dimension`, biome
  `respectcraft:rift_void`), generator `RiftChunkGenerator` + `RiftBiomeSource`. No runtime level registration.
- The level is cut into 2048-block **regions** on a 32×32 grid (region `n` is centred at `((n % 32)·2048, (n / 32)·2048)`).
  Land is generated within 640 blocks of the centre; beyond 760 blocks it is void, so regions never touch. A profile gets a
  region on its **first travel** (never when previewed, discovered or authorized). Unallocated regions generate nothing.
- Terrain is built from the profile by `RiftTerrain` (own Perlin noise, algorithm v1, independent of the world seed):
  ground height from elevation/verticality/mountains/roughness, land/sea split at the `terrain.water` quantile, islands
  and fragmentation, a floating-island layer (y ≈ 150–200) from `terrain.floating`, caves, lava/frozen seas from
  temperature, biomes in cells sized by `biomes.scale`, ores. Chunk generation is asynchronous like vanilla's; the Rifter
  waits with a ticket and never loads chunks synchronously.
- Measured differences (`/respectcraft rifter resonance preview`, seed 42): 32 prismarine → Mountainous, 44.1% land /
  55.9% water; 16 pearls + 16 amethyst → Floating Islands, 57.2% floating land; 64 stone + 8 obsidian → Lush, 66.4% land
  (archetype choice is weighted, not guaranteed).
- Travel: arrival on dry land near the region centre (`RiftTerrain.landing`), on a floating island if the land is under
  water; return and tether work as in Phase 1 (the return point is the departure point).

### Lifecycle (foundation only)

Profiles are permanent; regions are never recycled in this phase (`maxRegions`, default 256 = 524k×524k blocks of address
space, of which only visited chunks use disk). A full store or region table refuses the discovery/travel with a message and
consumes nothing. Several players may visit the same destination (same region). Cleanup, recycling and per-player
isolation are Phase 3 decisions.

### Authored authorization rules

Requirements now include `{"type": "code"}` (met only if the destination was entered by code, `coded_at`), plus the
composites `all`/`any` from Phase 1. Development destinations (`dev_only`, `rifter_destination/dev/`) show every case:

| Destination | Rule |
|---|---|
| `dev/gate_code_only` | code `GATE-C0DE`, nothing else |
| `dev/gate_item_only` | public, holds a compass (never consumed) |
| `dev/gate_code_and_item` | code `GATE-AND7` **and** 2 items from `c:ingots/gold` (taken on unlock) |
| `dev/gate_code_or_item` | public, code `GATE-0R8X` **or** a recovery compass |
| `dev/gate_multi_item` | 2 blaze rods (each travel), a ghast tear (on unlock), a clock (never consumed) |
| `dev/gate_relic` | equipped relic `respectcraft:dev/stride_band` |
| `dev/gate_quest` | quest `respectcraft:journey/a_journey_begins` completed |
| `dev/resonance_vault` | secret code `VXT0-R3SN`; also attuned by a Nether Star in Resonance |

All of them open the Overworld spawn: they are test fixtures, not dimensions.

### Costs

| Operation | Default cost |
|---|---|
| Preview | Never anything |
| Resonance discovery | The selected materials, taken only after the profile is stored and the journal written (`consumeResonanceMaterials`) |
| Authored unlock | The destination's `on_unlock` requirements |
| Unlocking a procedural destination (its `RFT` code granted in Authorization, or the first travel) | `preparationItem` (1 ender pearl), once per player |
| Every travel | `on_travel` requirements; `visitItem` for procedural destinations (free by default) |

Creative mode pays nothing. A failure (invalid request, full store, timeout, unsafe arrival, logout, death, cancellation,
server stopping) consumes nothing and marks nothing visited. A repeated click while a discovery is resolving is refused
(operator lock + session), so one request cannot be committed twice.

### Dimensional Key

Unchanged in function and id (`respectcraft:dimensional_key`). It is one possible requirement among others, not a
universal one; no Phase 2 destination needs it. Its sprite is provisional: the item's look is only its model/texture, so a
future GeckoLib artifact can replace it without touching requirements or saves.

### Guides

- **New material:** add `data/<ns>/rifter_material/<id>.json` (fields above); `/reload`; check `/respectcraft rifter
  resonance catalog` (0 invalid) and `preview <seed> <item>*<count>`. Add a lang key `rifter.material.<ns>.<id>` only if
  the item name is not wanted.
- **New archetype:** add `rifter_archetype/<id>.json` with `generation: profile_only` first; switch to `native` only if the
  native provider can build it with its parameters (it reads properties and blocks, not custom code). Add the lang key in
  `name`.
- **New authored dimension:** register the dimension as data (as `inverted_realm`), then add a `rifter_destination` file
  with a `dimension` target, its codes and its requirements (`code`, `item`, `item_tag`, `relic`, `quest`,
  `advancement`, `all`/`any`). No Java change.
- **Generation preset:** the profile carries an optional `preset`; today no provider reads it. A WorldForge-backed
  provider (Phase 4) is where presets will be interpreted.

### Persistence and migration (Phase 2)

- Journal `format` 2: per-player `resonances` counter (random seed derivation) and per-entry `coded_at`. Format 1 journals
  migrate on read (self-tested).
- New persistent ids: level/dimension type `respectcraft:rift_experimental`, biome `respectcraft:rift_void`, generator
  and biome source codecs `respectcraft:rift`, SavedData `respectcraft_rift_profiles`, destination ids
  `respectcraft:rift/<code>`, data folders `rifter_material`, `rifter_archetype`, `rifter_biome_family`.
