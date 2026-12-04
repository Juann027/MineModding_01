# Inverted Realm — WorldForge package

External worldgen workspace for `respectcraft:inverted_realm`. Nothing here is loaded by the mod; WorldForge is
not a runtime dependency. The mod's worldgen in `src/main/resources/data/respectcraft/` is unchanged.

| Path | What it is |
|---|---|
| `inverted_realm.blueprint.json` | AI Blueprint (dimension + biome `twisted_wilds` + 2 spawn rules), namespace `respectcraft` |
| `kit/kit.json`, `kit/AGENT.md` | RespectCraft Creation Kit: WorldForge's schemas with namespace `respectcraft`, context and the RespectCraft catalog. Give these two files to an AI agent to write/modify Blueprints |
| `catalog/respectcraft.json` | Same catalog as a WorldForge workspace snapshot (`catalogs/<id>.json`, format 1), for `--catalog respectcraft` |
| `original/datapack/` | Verbatim copy of the 17 original files + `pack.mcmeta` (reference / exact native preview) |
| `COMPATIBILITY.md` | What is exact, approximated and unsupported |

The catalog was read from the mod sources (20 blocks, 5 entities, dimension, biome, 7 configured + 4 placed
features, 2 tags), not synced from a running game. Block properties are listed only for logs/wood (`axis`).
Fixtures and the strawberry carry "no natural spawn" restrictions.

## Import and preview (WorldForge Studio)

1. Start a **new project** with namespace `respectcraft`.
2. Optional, for verified references: copy `catalog/respectcraft.json` to `<workspace>/catalogs/respectcraft.json`
   (or sync a Bridge catalog of an instance with RespectCraft installed, which also covers vanilla ids).
3. **Project → Import AI Blueprint / asset package** → `inverted_realm.blueprint.json`. Review: 4 creates, no
   errors.
4. Delete the starter dimension `respectcraft:islands` from the new project (it is the editor's starting point,
   not part of the Inverted Realm).
5. Preview: the approximate preview works offline. **Preview in Minecraft** needs the Bridge instance with
   RespectCraft 0.5.7 + its dependencies (GeckoLib 4.9.3, SmartBrainLib, RimuLib 1.3.0, Calamidade 0.14.0), since
   the Blueprint references `respectcraft:*` blocks, features, entities and the sky `effects` id.
6. To compare with the real dimension, import the folder `original/datapack/` as data into a separate project and
   use the native sample (opaque dimension, edits limited to dimension properties and biome list).

CLI equivalent (from the WorldForge repo):

```bash
WF_WORKSPACE=<workspace> npm run wf -- blueprint-validate <path>/inverted_realm.blueprint.json --ns respectcraft
```

```bash
WF_WORKSPACE=<workspace> npm run wf -- blueprint-import <path>/inverted_realm.blueprint.json --ns respectcraft --catalog respectcraft --out <new-dir>
```

## Iteration workflow

1. Generate or modify `inverted_realm.blueprint.json` (an agent uses `kit/`).
2. Maintainer imports it into WorldForge, previews and adjusts.
3. Rejected → change only the Blueprint.
4. Approved → maintainer exports the worldgen.
5. Only the approved files are integrated into `src/main/resources/data/respectcraft/`, respecting
   `COMPATIBILITY.md` (never overwrite the originals with a lossy export without explicit approval).
6. RespectCraft keeps creatures/AI, blocks/items, access (`/respectcraft realm`), portals and progression;
   Calamidade keeps sky/cinematic presentation.
