# Installation

This page is for players and server owners.

## Requirements

1. NeoForge **21.1.265 or newer (21.1.x)** for Minecraft 1.21.1, with **Java 21**.
2. In the `mods` folder, **five jars**:
   - `respectcraft-<version>.jar`
   - **GeckoLib 4.9.3** (not 5.x)
   - **SmartBrainLib 1.16.11**
   - **Rimulib 1.3.0** for NeoForge ([CurseForge](https://www.curseforge.com/minecraft/mc-mods/rimulib/files/9676532))
   - **Calamidade_Awakening 0.16.9** (`calamidade_awakening-0.16.9.jar`). Version 0.16.9 has no release of its own:
     the jar is the one in the `dist/` folder of its branch, pinned by commit and SHA-256 in `gradle.properties`. The
     accepted range is `[0.16.9,0.17.0)`; version 0.14 from the v0.14.0 release and 0.17.x do **not** load.
3. Multiplayer: the same five jars on the dedicated server and on every client, with **the same Calamidade_Awakening
   version** on both sides (its network protocol changes between minor versions). Client and server also need the
   same RespectCraft version (network protocol 7).

UI Lib and Architectury are **no longer** required.

## Configuration files

| File | What it holds |
|---|---|
| `config/respectcraft-element-server.toml` | Roulette odds (generated with the approved defaults). A copy in `<world>/serverconfig/` applies to that world only. |
| `config/respectcraft-holomenu-client.toml` | K-menu client options (placement, cursor mode, `mode = "SCREEN"` development fallback). |
| `respectcraft-timewarp-server.toml` / `respectcraft-timewarp-client.toml` | Time Warp rules and client atmosphere. |

The old `respectcraft-speciality-server.toml` and `respectcraft-needs-server.toml` files are no longer read and can be
deleted.

## Breaking changes and world compatibility

**Back up your worlds before updating.**

- **Identity migration (Stage 4.7.1, breaks compatibility).** The project was called TupiniCraft up to the old 0.5.x.
  Since Stage 4.7.1 the mod is RespectCraft internally too: mod id and namespace `respectcraft`, package
  `com.respectcraft`, jar `respectcraft-<version>.jar`, command `/respectcraft` and configs
  `respectcraft-*-server.toml`. Worlds, character sheets and configs created under the old name are **not** loaded:
  the mod's items, entities and character data in those worlds disappear. Start a new world.
- **End Lion removed (Stage 4.9.1).** The End Lion test mob, its spawn egg and the `/leaodofim` command were removed.
  Lions that existed in saved worlds **disappear** when the world loads (and the egg disappears from inventories).
- **Core Rebirth (Stage 4.14).** RespectCraft is now an RPG without adult content (which may come in the future only
  as a separate optional addon). The removed items **disappear** from saved worlds. Old characters are migrated on
  first login: their Speciality becomes an Element rolled by the server **of the same rarity**, and removed skills
  refund their points; attributes, other skills, points and progress stay as they were.
- **Final Cleanup (Stage 4.14.1).** Birth Traits and body-based eligibility were removed: the roulette rolls only the
  Element and attributes, and every Element is available to every body. Traits stored in old saves are discarded
  safely on load (nothing is rolled again). Hydration and Energy were also removed; the Canteen and Porch Hammock
  skills, which only affected them, have no effect for now.
- **Legacy Cleanup (Stage 4.16.1).** Emotion (orb, meter, calculation, network and save), hair selection (Hairstyle and
  Hair Color) and the Body & Status panel next to the inventory were removed. Old hair and Emotion data is ignored or
  discarded on load. Icons inherited from the old theme were replaced by neutral fantasy placeholders.
- **Consumables.** Only the infrastructure remains; the Core catalog has been **empty** since hotfix 0.5.7. Stacks from
  old worlds turn into the similar vanilla item.
- Characters created before Stage 4.7 keep their old social origin until they use the re-roll.

## Language

All visible text is in English (`en_us.json` is complete). `pt_br.json` only translates the keys added from Stage
4.14 on (notices, quests); everything else falls back to English.
