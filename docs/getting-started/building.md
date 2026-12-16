# Building and testing

This page is for developers, addon authors and content creators who build RespectCraft from source.

## Requirements

- **Java 21** (toolchain set in `build.gradle`) and the Gradle wrapper in the repository.
- Network access to the NeoForge and Mojang Maven repositories, Cloudsmith (GeckoLib, SmartBrainLib) and CurseMaven
  (Rimulib). Where those hosts are blocked, use the GitHub Actions CI to compile and test.
- `./gradlew build` downloads Calamidade_Awakening from its GitHub release (or pinned `dist/` jar) into `libs/`
  (outside git) and checks its SHA-256 against `gradle.properties`.
- Python 3 for the tools in `tools/` (some need Pillow), and `glslangValidator` for the shader check.

## Everyday commands

```bash
./gradlew build                           # jar in build/libs/respectcraft-<version>.jar
bash .github/scripts/server-smoke-test.sh # dedicated server in a fresh world, runs /respectcraft selftest and checks catalogs
python3 tools/player_anim/bbsync.py       # player .bbmodel files match the .animation.json files
python3 tools/fx/check_shaders.py         # compiles the fx shaders the way Rimulib does (needs glslangValidator)
./gradlew runClient                       # development client
./gradlew runServer                       # development dedicated server
```

The full list of checks (rig kit, scene kit, relic assets, Arcane UI kit, Dimension Rifter, Arcane Forge, Anomalous
content) is in [`CLAUDE.md`](../../CLAUDE.md#build-and-tests).

- There is no JUnit. Pure rules are tested by `selftest.SelfTest` and its companions, run by `/respectcraft selftest`
  (the smoke test expects `RespectCraft self-test: OK`).
- The **Build** workflow (`.github/workflows/build.yml`) runs on every push and pull request: player animation sync,
  rig and scene kits, relic assets, `./gradlew build`, generated-content checks, shader validation, the dedicated
  server smoke test, and a separate job that opens the scene-kit templates in the real Blockbench. It uploads the jar,
  the rig kit ZIP, the scene kit ZIP and the server logs as artifacts.
- The **Release** workflow publishes a release when `mod_version` changes on `main` (title, notes and pre-release flag
  in `.github/release-*`).

## In-game test commands

See [Commands](../reference/commands.md). The most useful while developing: `/respectcraft selftest`,
`/respectcraft element simulate <rolls>`, `/respectcraft anim ...`, `/respectcraft test finisher accept|deny` and the
`/respectcraft admin ...` branch.

## Player animations in Blockbench

Projects live in `model_sources/player/`. Use Blockbench 5.x with the **GeckoLib Models & Animations** plugin, edit
only keyframes and export the `.animation.json`. `tools/player_anim/master.json` says whether the source of truth is
the generator (`poses.py`/`clips.py` + `export.py`) or Blockbench; the exporter never overwrites manual edits without
`--force`. Full guide: [`tools/player_anim/README.md`](../../tools/player_anim/README.md).

## Kits for external authors

| Kit | For | Guide |
|---|---|---|
| Rig kit (`rigkit/`) | Modelling a custom mob family for finishers (Blockbench template, contract, validator) | [`rigkit/README.md`](../../rigkit/README.md) |
| Scene kit (`scenekit/`) | Authoring a two-participant finisher scene and splitting it into clips | [`scenekit/README.md`](../../scenekit/README.md) |
| Experimental relic pack (`relic_packs/experimental/`) | Importing a relic pack (placeholders) | [`relic_packs/experimental/README.md`](../../relic_packs/experimental/README.md) |
| UI kits (`ui_kits/`) | Source art for the Arcane UI, onboarding and Dimension Rifter screens | [`ui_kits/arcane_v1/source/INTEGRATION-GUIDE.md`](../../ui_kits/arcane_v1/source/INTEGRATION-GUIDE.md) |
