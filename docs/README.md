# RespectCraft documentation

Everything about RespectCraft, in reading order. Pick the path that matches what you
want to do.

## For players and server owners

1. [Installation](getting-started/installation.md): requirements, the jars to install,
   config files and breaking changes between versions.
2. [Playing RespectCraft](getting-started/playing.md): a tour of every feature, from
   the first character to relics and dimensions.
3. [Command reference](reference/commands.md): every `/respectcraft` command, for
   players and for admins.

## For developers and addon authors

Read these first:

1. [Building and testing](getting-started/building.md): toolchain, build commands, the
   CI checks and the in-game test commands.
2. [`CLAUDE.md`](../CLAUDE.md): the technical reference. Architecture, packages, data
   formats, network protocol, save format and the rules every change follows.
3. [`AGENTS.md`](../AGENTS.md): the short version of the rules, including the content
   policy (current relics, models, textures and fixtures are placeholders).

Then open the guide for the system you are working on:

| System | Guide |
|---|---|
| Elements, skill trees, passives, active skills, elemental finishers | [ELEMENTAL_SKILLS_GUIDE.md](ELEMENTAL_SKILLS_GUIDE.md) |
| Attribute scaling of skills, finishers and relics | [ATTRIBUTE_SCALING_GUIDE.md](ATTRIBUTE_SCALING_GUIDE.md) |
| Relics (definitions, rolls, slots, abilities, mastery, packs) | [RELIC_DEVELOPMENT_GUIDE.md](RELIC_DEVELOPMENT_GUIDE.md) |
| Quests (datapack format, objectives, rewards) | [QUESTS.md](QUESTS.md) |
| Holographic phenomena and notices | [HOLO_PHENOMENA.md](HOLO_PHENOMENA.md) |
| Arcane UI (K menu themes and components) | [ARCANE_UI_GUIDE.md](ARCANE_UI_GUIDE.md) |
| Dimension Rifter (destinations, codes, resonance) | [DIMENSION_RIFTER.md](DIMENSION_RIFTER.md) |

### Art and animation kits

| Kit | Start here |
|---|---|
| Custom rig kit (Blockbench template, contract, validator) | [`rigkit/README.md`](../rigkit/README.md) |
| Finisher scene authoring kit | [`scenekit/README.md`](../scenekit/README.md) |
| Player animations (Blockbench sync) | [`tools/player_anim/README.md`](../tools/player_anim/README.md) |
| Arcane UI pixel-art kits | [`ui_kits/`](../ui_kits/) |

## Plans

- [ROADMAP.md](ROADMAP.md): the overall plan and what is next.
- [RELIC_EVOLUTION_ROADMAP.md](RELIC_EVOLUTION_ROADMAP.md): the relic stages.
- [DIMENSION_RIFTER_ROADMAP.md](DIMENSION_RIFTER_ROADMAP.md): the Dimension Rifter phases.

## History

- [CHANGELOG.md](../CHANGELOG.md): what changed in each version.
- [history.md](history.md): every development stage, with a link to its record.
- [handoffs/](handoffs/README.md): the English stage records.
- [archive/](archive/README.md): older records kept in Portuguese, and validation evidence.
