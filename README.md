# RespectCraft

A humorous RPG mod for **Minecraft Java 1.21.1** on **NeoForge 21.1.x**. Current version: **0.6.0 — Dimensional
Awakening**.

> **Development pre-release.** RespectCraft is not a complete RPG yet. Many systems are experimental, and most art,
> models, textures, icons and relics in the repository are **placeholders** used to build and test the systems. See
> [Status and limitations](#status-and-limitations).

## What is in the mod

- **Holographic character menu (K key).** Floating panels arranged in an arc stay fixed in the world in front of you,
  so you can keep walking and looking around. Aim and click to navigate. Sections: Overview, Character, Body & Status,
  Element, Skills, Relics, Quests, Alerts and Bounty Hunt.
- **Character Creator and birth roulette.** Create your body in an in-world window, then the server rolls your
  **Element** (18 Elements across six rarities, from Common to Mythic) and your six attributes (Strength, Agility,
  Vigor, Intelligence, Charisma, Luck). You get one optional re-roll.
- **Skills.** Three skill branches (Combat, Survival, Street smarts) with 15 skills bought with points earned from XP
  levels, plus an experimental elemental skill tree for Fire. Skills scale with your attributes.
- **Body & Status.** One panel with your effective resistances, immunities, passive effects and timed effects (also
  `/respectcraft status`).
- **Cinematic finishers.** Two-character finisher scenes with a dynamic camera, played on GeckoLib rigs (player vs
  player, player vs mob). A completed finisher kills the target as a normal Minecraft death; visual effects come from
  the Calamidade_Awakening engine. Regular finishers are refused against bosses.
- **Relics (framework).** Each relic copy is unique: its origin, quality and stat rolls are rolled once on the server.
  Equip up to 3 primary and 5 secondary relics; they show on your body. Relics gain XP and mastery, and the **Arcane
  Forge** workstation evolves them through data-driven recipes. The relics shipped today are development prototypes
  and a switchable experimental pack, available only through operator commands.
- **Quests and system windows.** The game reveals quests as things happen (some are secret) and shows cinematic
  notification windows. Quests are datapack data.
- **Holographic notices and bounty hunting.** Corner cards announce bosses, portals and events; players can put a
  bounty on another online player.
- **Dimensions.** The **Dimension Rifter** workstation lets you scan, unlock and travel safely to destinations
  (Overworld, Nether, Inverted Realm), plus an experimental procedural mode (Material Resonance). The **Inverted
  Realm** is a purple-sky test dimension. The **Time Warp** is a foggy "forgotten old world" ocean dimension, entered
  with the Anomalous Pocket Watch.

A tour of each feature is in [Playing RespectCraft](docs/getting-started/playing.md).

## Installation

You need NeoForge **21.1.265 or newer (21.1.x)** for Minecraft 1.21.1, with **Java 21**, and five jars in your `mods`
folder:

| Jar | Version |
|---|---|
| RespectCraft | `respectcraft-<version>.jar` |
| GeckoLib | **4.9.3** (not 5.x) |
| SmartBrainLib | 1.16.11 |
| Rimulib | 1.3.0 for NeoForge ([CurseForge](https://www.curseforge.com/minecraft/mc-mods/rimulib/files/9676532)) |
| Calamidade_Awakening | **0.16.9** (accepted range `[0.16.9,0.17.0)`) |

For multiplayer, the server and every client need the same five jars, with **the same Calamidade_Awakening version**
on both sides. **Back up your worlds before updating.** Full instructions, configuration files and the list of
breaking changes: [Installation](docs/getting-started/installation.md).

## Building and testing

```bash
./gradlew build                           # jar in build/libs/
bash .github/scripts/server-smoke-test.sh # starts a dedicated server and runs /respectcraft selftest
./gradlew runClient                       # development client
```

More commands, the CI checks and the in-game test commands: [Building and testing](docs/getting-started/building.md).

## Documentation

Start at the [documentation index](docs/README.md). It lists every guide in reading order: getting started, system
guides for addon and content authors, roadmaps, reference and project history.

For contributors and AI agents: [`CLAUDE.md`](CLAUDE.md) (full rules and architecture) and [`AGENTS.md`](AGENTS.md)
(summary). Release history: [`CHANGELOG.md`](CHANGELOG.md).

## Status and limitations

- Pre-release: placeholder art for faces, hands and icons; sounds use vanilla events.
- Relics, relic models, textures and Arcane Forge recipes are development placeholders (`dev/*` and the
  `experimental/*` pack). They are not in survival loot, chests or rewards.
- Only Fire has an elemental skill tree; the other Elements have no abilities yet.
- Finishers against mobs only animate the player; the mob stays still until its rig gets clips.
- Legs have no knee, so kneeling and all-fours poses are approximations.
- The Inverted Realm is an MVP (no dedicated portal, tinted vanilla blocks, jellyfish without attacks).
- The Dimension Rifter's procedural generation (Phase 2) is experimental.
- Notices only cover the vanilla Nether portal; bounties only accept targets that are online when the contract opens.
- Tested with software rendering and up to two simultaneous clients.

## License

All Rights Reserved (`mod_license` in `gradle.properties`). GeckoLib, SmartBrainLib, Rimulib and Calamidade_Awakening
are separate projects with their own licenses.
