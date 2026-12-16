# Playing RespectCraft

A tour of what a player can do today. Most content is experimental and uses placeholder art; see the
[status and limitations](../../README.md#status-and-limitations).

## First steps

1. Press **K** the first time: the **Character Creator** opens as a holographic window in the world. You keep walking
   and looking around while it is open. It shows your own player in 3D as a live preview (drag to rotate) and only has
   **Body** options (arrows, click the value or use the mouse wheel over an option; a Random button). Skin and face
   always come from your account skin. Save only completes once the server confirms it.
2. Your first character then goes straight to the **birth roulette** (Character Creator → Birth Roulette → Hub, all in
   the world).
3. After that, **K** opens the holographic menu, and the creator is under Appearance.

## The holographic menu (K)

- Floating panels in an arc, **fixed in the world** in front of where you were looking. You can keep walking, jumping,
  looking around and even walk around them.
- **K** summons and dismisses the menu. **R** (*Recall*, configurable in Controls) brings the panels in front of where
  you are aiming now. Placement avoids walls: in a small room the panels come closer, with the same apparent size.
- **Aim and click** (left or right button) to navigate, buy skills, drag the skill tree and use the Display controls.
  The mouse wheel over a panel rotates the arc. Clicking a panel never attacks, mines or uses what is behind it, and
  outside the panels the Minecraft controls work as usual.
- Holding **Left Alt** (cursor mode, configurable) frees the mouse so you can point with a cursor without turning the
  camera.
- Sections: Overview, Character, Body & Status, Element, Skills, Relics, Quests, Alerts and Bounty Hunt. The **Display**
  panel holds visual options (theme, notice cards, system windows).
- Options: `config/respectcraft-holomenu-client.toml`. The old 4.8.1 screen is kept as a development fallback
  (`mode = "SCREEN"`).
- **Arcane UI.** The menu uses the *Arcane UI Asset Kit*: six theme families (Imperial Arcane, Celestial Observatory,
  Ancient Codex, Obsidian Reliquary, Alchemical Apparatus, Enchanted Crystal), one per section or one for everything
  (the **Arcane** page of the Display panel).

## Birth roulette and Elements

- The server rolls one **Element** out of 18, in six rarities. The rarity is rolled first, then the Element:
  - Common 41.5%: Fire, Water, Earth, Ice
  - Uncommon 25%: Lightning, Crystal, Poison
  - Rare 20%: Blood, Redstone, Light
  - Epic 10%: Sculk, Wither, Ender
  - Legendary 3%: Shadow, Gravity, Dragon
  - Mythic 0.5%: Void, Time
- It also rolls the six attributes: Strength, Agility, Vigor, Intelligence, Charisma and Luck.
- You get **one** optional re-roll. Continue confirms the result. Every Element can come up for any character: the body
  chosen in the creator does not affect the roll.
- The wheel has six equal slices (slice size is not the chance) and shows the real odds configured on the server.
- Only **Fire** has an elemental tree today (a working, experimental example: passives, an active ability and an
  exclusive finisher). The other Elements have no abilities yet and use placeholder icons in their color. Addons can
  register their own Elements and trees ([Elemental skills guide](../ELEMENTAL_SKILLS_GUIDE.md)).

## Skills and attributes

- **Skill trees:** the Combat, Survival and Street smarts tabs hold 15 regular skills bought with points earned per XP
  level, plus the experimental Fire elemental tree for characters born with Fire.
- **Attribute scaling:** each skill defines how Strength, Agility, Vigor, Intelligence, Charisma and Luck change its own
  properties (damage, targets, cooldown, range, damage reduction, ally protection and so on), with base, cap,
  thresholds and conditions shown in the K menu and in Body & Status. The Fire tree holds experimental examples.
- **Body & Status:** an RPG panel with your effective values: Resistances (fire, physical, explosion, fall, others),
  Immunities & Absorption, Passive Effects (elemental passives equipped in the two slots, attribute modifiers from skills
  and the character sheet) and Temporary Effects (buffs and debuffs with a duration). Only what is active is shown. Also
  available as `/respectcraft status [player]`.

## Finishers

- **Cinematic finishers** between two characters, with a dynamic camera. Participants can use different GeckoLib rigs
  (player vs player, player vs mob, mob vs player, boss vs player), each on its own rig.
- **Real executions:** a completed finisher kills the target like a normal Minecraft death (loot, XP, statistics,
  advancements, death message). Totems, invulnerability, PvP disabled and server protections still apply. Cancelling
  (Shift, `/stopitstopnow`, taking damage, leaving) never kills.
- **Bosses** (Wither, Ender Dragon and anything tagged `c:bosses` or `respectcraft:bosses`) die normally in combat, but
  regular finishers are refused against them before the scene starts. In the future each boss will have its own
  exclusive finisher, unlocked through progression.
- **Effects** come from the Calamidade_Awakening engine: each finisher has a lead effect that follows the scene, light
  and a ground ring on each hit, impact frames, dust waves on falls and a darkened sky against bosses. They respect
  Calamidade's accessibility options (screen-effect intensity, hiding flashes, motion effects).
- The player's animations are drawn by a GeckoLib rig integrated with the vanilla `PlayerRenderer` (skins, armor and
  held items are kept), with a combat animation library and sequences synchronized by the server.

## Relics

- Each copy of a relic is unique: an origin in a "reality" (a lore-only number, e.g. `#0958…329`), quality, stat rolls
  and gem color are rolled once on the server and never again.
- Up to **eight equipped: 3 primary + 5 secondary**, managed in the **Relics** section of the K menu (equip, move,
  show or hide, compare copies, mark favorites, protect, see rolled versus effective values). Equipped relics appear
  **on the body** (floating, on the chest, wrist or ankle) and follow animations and armor.
- Relics and materials live only in the K-menu vault (never in the inventory). The vault has text search, filters and
  sorting, and a rotating 3D showcase.
- Five ability keys follow the equipped relics that have an active ability (the first on **G**; **Shift** = alternate
  action).
- Relics gain XP and mastery. The **Arcane Forge** workstation evolves and creates relics from data-driven recipes.
- **Content status:** the relics available today are three development prototypes (`respectcraft:dev/*`), the
  mastery and forge fixtures and the switchable **Experimental Relic Collection** (`respectcraft:experimental/*`, 20
  relics with placeholder models, 14 of them visual only). They are obtained only through operator commands or the
  operator creative tab (`/respectcraft relic give|givepack|demo`), never through survival loot. They are placeholders,
  not the mod's final relics.

## Quests and notices

- **Quests:** the system reveals quests when the right things happen (advancements, deaths, finishers, dimensions,
  other quests), and some are secret. Cinematic windows in front of your view announce discoveries, objectives,
  completions and dangers without locking the controls (size, position, opacity, volume, duration, animation and
  effects are in the Display panel, with a Preview button). The **Quests** section has filters, objectives, rewards and
  Accept/Track/Abandon/Claim, plus a compact on-screen tracker. Three starting quests: *A Journey Begins*, *A Fruitful
  Encounter* (secret) and *Beyond the Unknown*.
- **Holographic notices:** cards in the corner of the screen when a boss appears or is defeated, a Nether portal is lit,
  you arrive in the Inverted Realm or something happens in a bounty hunt, with distance and direction to the event and
  a light beacon from Calamidade_Awakening at the spot. All of them stay in the **Alerts** section (✉ button with the
  unread count). The "Notice cards" option is in the Display panel.
- **Bounty hunting:** in the **Bounty Hunt** tab (or `/respectcraft bounty`), put a price on another online player's
  head using the stack in your main hand as the reward, for 1, 3 or 7 game days. Hunters accept the contract, see the
  target's approximate distance and direction and receive the reward when they kill or finish the target. When it
  expires (or is cancelled before anyone accepts), the items go back to the payer.

## Dimensions

- **Dimension Rifter:** a 1×1×2 arcane workstation (GeckoLib model with its own glow and nine synchronized animations)
  with **its own screen** (Navigation, Discovery, Journal and Authorization; outside the K menu). Scan for signals,
  type destination codes, unlock routes with keys and requirements and travel safely to the Overworld, the Nether and
  the Inverted Realm (code `VRTX-7Q2M` + Dimensional Key). The Time Warp can be recorded (`W4RP-ECH5`) but stays sealed:
  travel there is only through the Anomalous Pocket Watch.
  - **Material Resonance (Phase 2/2.1, experimental, on `main`, not released yet):** in the Discovery section's
    **Resonance** mode you pick materials from your inventory (free preview), and the server resolves an immutable
    generation profile (archetype, terrain, biomes, ores, creatures) with an `RFT-…` code (same world) or from a `PRC-…`
    seed (reproducible with the same data). Travelling leads to your own region of the experimental level
    `respectcraft:rift_experimental`, with real terrain generated from the profile. Items are consumed only after the
    teleport is confirmed. A personal journal keeps discovered, unlocked, visited and favorite destinations and the
    return point; the **Dimensional Key** opens a rift back from anywhere.
  - Guide: [Dimension Rifter](../DIMENSION_RIFTER.md). Admin: `/respectcraft rifter`.
- **Time Warp:** a dimension that looks like an old Minecraft world forgotten for years: an almost endless ocean under
  dense fog, strong green grass, rare islands and sometimes houses of wood, cobblestone or dirt, even a rare "abandoned
  server" with paths, crops and docks. Nobody lives there. **Hold the use button with the Anomalous Pocket Watch** for
  3 s (recipe: clock + 4 amethyst shards) in the Overworld to enter, and in the Time Warp to leave. Each block walked
  there counts as **3.33 blocks** in the Overworld. Bring a boat. Staying more than three minutes is not recommended:
  the System warns you, the fog closes in and strange things start to happen. Without a watch, stand still looking at
  the sky for 15 s to return to your entry point.
  - Everything there is **Anomalous**: blocks, ores, tools and armor with a Minecraft Beta look, one step above the
    vanilla equivalent (Anomalous wood = stone, …, Anomalous diamond = netherite). The textures are built in your own
    game from your installation's Programmer Art: the mod ships no Mojang images and does not turn Programmer Art on
    for the rest of the game.
  - Admin: `/respectcraft warp`.
- **Inverted Realm (MVP):** a **purple-sky** dimension in eternal twilight (magenta horizon, faint stars, no clouds,
  slightly violet light), with the Twisted Wilds biome: violet grass, twisted trees with crimson canopies, purple
  terracotta cliffs, glowing amethyst sprouts, violet lakes and floating islands high up. Enter through the Dimension
  Rifter or an admin command (`/respectcraft realm enter|leave`); it has no portal of its own yet.
  - **Twisted Wood:** a complete wood set (log, wood, planks, stairs, slab, fence, gate, door, trapdoor, button,
    pressure plate, ladder, signs, hanging sign, bookshelf, crafting table, boat and chest boat), in the mod's tab.
  - **Jellyfish:** the Giant Jellyfish and Baby Jellyfish float in the Inverted Realm sky (passive for now), with spawn
    eggs in the mod's tab.

Commands for each system: [Commands](../reference/commands.md).
