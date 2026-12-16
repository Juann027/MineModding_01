RespectCraft is an RPG mod for **Minecraft Java 1.21.1** on **NeoForge 21.1.x** (Java 21): character creation, a birth
roulette of Elements, skill trees, relics, quests, cinematic finishers, custom dimensions and now the **Dimension
Rifter**.

> **Development preview, not a complete RPG.** This is the first release under the RespectCraft name and gathers
> everything built since v0.5.7 (2026-11-17). Many systems are foundations with placeholder art, experimental numbers
> or content that is still being authored. Expect balance changes and breaking changes between previews.
> **Back up your worlds before installing.**

## ⚠ Compatibility — read before updating

- **The mod id changed from `tupinicraft` to `respectcraft`** (namespace, package, items, blocks, entities, attachments,
  data paths, the `/respectcraft` command and the `respectcraft-*.toml` configs). Worlds, player data and configs
  created with **v0.5.7 or earlier are not compatible**: TupiniCraft items, blocks and progress will not carry over.
  Start a new world for 0.6.0 (or keep a backup of the old one and play it with the old version).
- Older TupiniCraft configs are not read; new `respectcraft-*` configs are generated on first launch.
- Content removed on purpose since v0.5.7 disappears from old saves: the politics/election theme, the adult content
  (the Core is now free of it; it may return only as a separate optional addon), Birth Traits, the Emotion/Hydration/
  Energy needs and their consumables, the defeat counter above the name, and the End Lion mob.
- Server and every client must run the **same RespectCraft and the same Calamidade_Awakening version**.

## Requirements

| Mod | Version |
|---|---|
| Minecraft / NeoForge | 1.21.1 / 21.1.265 or newer 21.1.x |
| GeckoLib | 4.9.3 or newer 4.x (not 5) |
| SmartBrainLib | 1.16.11 or newer |
| Rimulib | 1.3.0 (CurseForge) |
| Calamidade_Awakening | 0.16.9 (accepted range `[0.16.9,0.17.0)`) — no GitHub release yet; the pinned jar is `dist/calamidade_awakening-0.16.9.jar` at commit `92010fb` of `Juann027/Calamidade_Awakening-Mod-1.21.1` |

All of them are required on the server and on clients; none is bundled in the RespectCraft jar.

## Highlights since v0.5.7

### Dimension Rifter (new)
- A two-block **workstation** with its own Arcane Dimensional GUI (Navigation, Discovery, Journal, Authorization),
  nine synchronized animation phases and emissive rendering.
- **Destinations as data** (`data/<ns>/rifter_destination/`): the Overworld, the Nether (first unlock costs one Ender
  Pearl), the **Inverted Realm** (found by scanning or with code `VRTX-7Q2M`; needs a Dimensional Key, which is never
  consumed) and the **Time Warp**, which can be discovered (`W4RP-ECH5`) but stays **sealed** — it is still reached only
  with the Anomalous Pocket Watch.
- Per-player **journal** (discoveries, unlocks, visits, favorites, notes, search and filters), destination codes with a
  check character, procedural signatures (`PRC-…`) that are recorded but **not travel-capable yet**.
- Safe travel: asynchronous chunk preparation, safe arrival search, costs consumed only after a confirmed teleport,
  nothing lost on cancel, death, logout, leaving range, a broken workstation or a server stop.
- **Return rift**: the Return button or holding the Dimensional Key (5 s tether) brings you back to your last departure
  point, also after reconnecting or a server restart.
- Phase 1.1 (this release) audited and fixed chunk-ticket sharing between sessions, a tool-less harvest through the
  upper half, the auto-refresh rate limit, server-stop cleanup, stale inventory indicators while the screen is open,
  missing failure messages without an open screen and a misleading "Route authorized" label for sealed codes.

### Character, Elements and progression
- **Core Rebirth**: Specialities became **Elements** — 18 Elements across six rarities (Common 41.5% · Uncommon 25% ·
  Rare 20% · Epic 10% · Legendary 3% · Mythic 0.5%), real odds sent by the server and shown on the wheel, one optional
  re-roll; addons can register more Elements.
- **Arcane Onboarding**: Arcane Mirror character creator, Arcane Ritual of Origin around the (unchanged) prize wheel,
  Elemental Sanctum section and visual profiles for every Element.
- **Elemental Skill Framework** with an **experimental Fire tree** (numbers are validation values, not balance) and the
  **Attribute Scaling Framework** (skills scale with Strength, Agility, Vigor, Intelligence, Charisma and Luck).
- **Body & Status** panel built from status providers (immunity > absorption > resistance).

### Holographic K menu
- The K menu is now a set of **holographic plates in the world** (aim, click, drag, scroll, cursor mode with Alt), with
  the Arcane Interface look and nine sections: Overview, Character, Body & Status, Element, Skills, Alerts, Bounty
  Hunt, Quests and Relics. A classic screen remains as a fallback.

### Relics
- **Relic Framework**: every relic copy has its own deterministic rolls, origin and progression; relics render on the
  body. **Relic Equipment Expansion**: 3 primary + 5 secondary slots, an exclusive vault that absorbs relics from the
  inventory, per-slot visibility and five ability keys. Animated inventory with a 3D showcase and search.
- The **Experimental Relic Collection** is development content (not in survival loot).

### Quests, notices and bounties
- **Quest Engine** (quests as datapack JSON), Quests section and tracker; holographic **notices** and the cinematic
  Notification HUD; **bounty hunting** between players with item rewards held by the server.

### Finishers and creatures
- Finishers now **truly execute** the target (normal death, loot, XP, totems, PvP and protection mods respected), with
  multi-rig scenes, effects through Calamidade_Awakening and a strict boss rule (only a boss's own exclusive finisher can
  execute it — no boss exists yet).
- **Custom Rig Framework** and the Blockbench **Scene Authoring Kit**; the neutral **Strawberry** mob (plains and
  savanna) with five exclusive finishers and its own music.

### Dimensions
- **Inverted Realm** (purple sky, twisted wood, jellyfish), now reachable with the Dimension Rifter or the admin command.
- **Time Warp**: a foggy ancient ocean with rare islands, abandoned houses and settlements, 3.33:1 travel with the
  Anomalous Pocket Watch, exposure stages and atmosphere, plus the **Anomalous** block/item/armor set whose textures are
  generated from your installation.

## Known limitations

- Development preview: placeholder art (twisted logs, some icons), experimental Fire numbers, relic prototypes.
- Dimension Rifter: procedural destinations, WorldForge integration, dimensional progression (catalysts,
  destination-bound keys), environments and the cinematic Calamidade effects are **planned** (see
  `docs/DIMENSION_RIFTER_ROADMAP.md`). Travel cooldowns are kept per session (a relog resets them). The return point is
  always the departure of your last rift.
- Narrator output and a missing-resource-pack fallback of the Rifter GUI were not verified with real clients in this
  release.
- No boss, boss reward, Arcane Forge or relic fusion exists yet.

Full change history: `CHANGELOG.md` and `docs/handoffs/`. Validation matrix of this release:
`docs/archive/pt/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md`.
