# Command reference

All RespectCraft commands live under `/respectcraft`, except `/stopitstopnow`.
"Admin" means permission level 2 (operator). This list is generated from the
command registrations in `src/main/java/com/respectcraft/`; when it and the code
disagree, the code wins.

Most admin groups exist for testing and content authoring. Relics, rig fixtures and
demo commands work with **placeholder content**; see the content policy in
[`AGENTS.md`](../../AGENTS.md).

## Player commands

| Command | What it does |
|---|---|
| `/respectcraft profile` | Prints your character sheet: birth and current element, attributes, rerolls, points, skills and active effects. |
| `/respectcraft status` | Prints the lines of the Body & Status panel, computed on the server. |
| `/respectcraft scaling` | Shows the scaled values of the skills you own. |
| `/respectcraft skills list` | Lists every registered skill. |
| `/respectcraft finishers` | Lists every registered finisher. |
| `/respectcraft test finisher accept` / `deny` | Accepts or refuses a pending test finisher. |
| `/respectcraft test finisher mobtest` | Runs the finisher demo against a mob. |
| `/respectcraft test finisher mobs on` / `off` | Opts in or out of mob finishers. |
| `/respectcraft bounty` | Bounty Hunt: `list`, and `place <target> <days>`. |
| `/stopitstopnow` | Cancels the running finisher or animation. Cancelling never kills. |

## Admin commands

### Character and elements

| Command | What it does |
|---|---|
| `/respectcraft status <player>` | Body & Status lines of another player. |
| `/respectcraft scaling <player>` | Scaled skill values of another player. |
| `/respectcraft scaling registry` | Every scaling owner, evaluated with all attributes at the neutral value. |
| `/respectcraft finishers <target>` | Which finishers can be used against a target. |
| `/respectcraft selftest` | Runs the built-in self-test (the dedicated server smoke test calls this). |
| `/respectcraft element list` | Lists the elements. |
| `/respectcraft element odds` | Shows the Birth Roulette odds. |
| `/respectcraft element simulate <rolls>` | Simulates up to 1,000,000 roulette rolls. |
| `/respectcraft admin profile <player>` | Prints a player's character sheet. |
| `/respectcraft admin points <player> <amount>` | Sets skill points. |
| `/respectcraft admin roulette <player> [rarity]` | Rolls the Birth Roulette, optionally forcing a rarity (for example `mythic`). |
| `/respectcraft admin roulette_fail <player>` | Makes the player's next Birth Roulette request fail (tests the retry path). |
| `/respectcraft admin reset <player>` | Resets the character sheet. |
| `/respectcraft admin skill <player> <skill>` | Unlocks a skill. |
| `/respectcraft admin finisher <attacker> <target> <id>` | Triggers a finisher between two living entities. |
| `/respectcraft admin effect <player> <effect>` | Applies a consumable effect. |
| `/respectcraft admin element replace <player> <slot> <element>` | Replaces the primary or secondary element. |
| `/respectcraft admin element secondary <player> <unlocked>` | Locks or unlocks the secondary element slot. |
| `/respectcraft admin skill_cast <player> <slot>` | Casts the active skill in a loadout slot. |

### Animation and rigs

| Command | What it does |
|---|---|
| `/respectcraft anim list` | Lists player animations. |
| `/respectcraft anim play <players> <animation> [loop]` | Plays an animation. |
| `/respectcraft anim together <first> <second> <animation>` | Plays a paired animation. |
| `/respectcraft anim sequence <players> fall [steps]` | Plays a scripted sequence. |
| `/respectcraft anim next <players>` / `stop <players>` | Advances or stops the current animation. |
| `/respectcraft rig list` | Lists registered rigs. |
| `/respectcraft rig inspect\|clips\|part <entity>` | Inspects a rigged entity, its clips or its parts. |
| `/respectcraft rig check <attacker> <target>` | Checks a paired rig placement. |
| `/respectcraft rig fixtures\|demo\|peel\|authoring` | Development fixtures for the rig framework (dev only). |
| `/respectcraft fruit spawns` | Fruit humanoid spawn diagnostics. |
| `/respectcraft fruit music <entity> <on>` | Toggles a fruit entity's music. |

### Notices, phenomena and quests

| Command | What it does |
|---|---|
| `/respectcraft notice kinds` / `styles` / `phenomena` | Lists notice kinds, styles and holographic phenomena. |
| `/respectcraft notice test <kind> <players>` | Shows a test notice. |
| `/respectcraft notice phenomenon <id> <seconds> <intensity> <players>` | Starts a phenomenon. |
| `/respectcraft notice cinematic <style> <seconds> <players>` | Plays a cinematic overlay. |
| `/respectcraft bounty admin clear <id>` | Removes a bounty. |
| `/respectcraft quest list` / `info <quest>` | Lists quests or shows one. |
| `/respectcraft quest player <player>` | Shows a player's quest state. |
| `/respectcraft quest diagnose\|discover\|reset <player> <quest>` | Diagnoses, reveals or resets a quest for a player. |

### Relics and the Arcane Forge

| Command | What it does |
|---|---|
| `/respectcraft relic list` / `validate` / `packs` / `assets` | Lists, validates and inspects relic definitions and packs. |
| `/respectcraft relic give <relic> [count] [player]` | Gives relics (placeholder content, never survival loot). |
| `/respectcraft relic givepack <pack> [copies] [player]` / `giveall [player]` | Gives a whole relic pack, or everything. |
| `/respectcraft relic demo [player]` | Sets up the relic demo (dev only). |
| `/respectcraft relic storage\|loadout\|inspect ...` | Storage vault, loadout (`equip`, `unequip`, `activate`, `xp`) and inspection. |
| `/respectcraft relic visibility ...` | Which equipped relics render on the player. |
| `/respectcraft relic report <relic> [samples] [seed]` / `variants ...` | Roll and variant reports for balancing. |
| `/respectcraft relic progress ...` | Relic level, XP, specializations and network stats (`level`, `setxp`, `spec`, `calc`, `snapshot`, `xptest`, `netstats`, `thresholds`). |
| `/respectcraft relic clear confirm <player>` | Clears a player's relics. |
| `/respectcraft forge check` / `recipes` | Validates and lists Arcane Forge recipes. |
| `/respectcraft forge journal <player>` | Shows a player's forge journal. |
| `/respectcraft forge plan <player> <recipe> [copies]` | Read-only fusion plan. |
| `/respectcraft forge anim <pos> <phase>` | Plays a forge animation phase at a block. |

### Dimensions

| Command | What it does |
|---|---|
| `/respectcraft realm enter\|leave <players>` | Sends players into or out of the Inverted Realm (no portal yet). |
| `/respectcraft realm check [radius]` | Inverted Realm terrain check. |
| `/respectcraft warp enter\|leave <players>` | Sends players into or out of the Time Warp. |
| `/respectcraft warp status\|exposure\|happen ...` | Exposure and happenings for a player. |
| `/respectcraft warp survey\|census [radius] [seed]` / `pieces` / `check` / `anomalous` | Time Warp generation diagnostics. |
| `/respectcraft rifter anim <pos> <phase>` | Plays a Dimension Rifter animation phase. |
| `/respectcraft rifter check` / `codes` / `resolve <code>` / `verify <pos>` | Catalog check, codes and placement verification. |
| `/respectcraft rifter resonance ...` | Resonance catalog, profiles, preview, probe, survey and census. |
| `/respectcraft rifter visit <player> <code>` / `regions list` / `isolation <player>` | Region travel and isolation checks. |
| `/respectcraft rifter journal <player> show\|clear\|discover\|unlock` | A player's Rifter journal. |

Bracketed arguments (`[...]`) are optional. For the exact argument types and limits,
read the matching `*Commands.java` file.
