# Development history

RespectCraft was built in numbered stages. Each stage left a **handoff**: a record of
what was built, how it was tested and what was left open. This page is the English
summary of every stage. The detailed records of earlier stages were written in
Portuguese and are kept, unchanged, in [`archive/pt/handoffs/`](archive/pt/handoffs/).
The English records of recent work are in [`handoffs/`](handoffs/README.md).

Handoffs are **historical**. They describe the code as it was at the time. When a
handoff disagrees with the code or with [`CLAUDE.md`](../CLAUDE.md), the code and
`CLAUDE.md` win. Two things to keep in mind when reading old records:

- The public name changed to RespectCraft in stage 4.5, but the internal ids (mod id,
  package, namespace, `/tupini*` commands and configs) only changed in stage 4.7.1.
  Older records say `tupinicraft`.
- Records before stage 4.14 describe adult content that was removed from the core
  mod in 4.14 and 4.14.1. That content is history only.

Paths quoted inside archived records point to where files lived at the time. Evidence
that used to be in `docs/evidencias/` is now in [`archive/evidence/`](archive/evidence/),
and records that were in `docs/handoffs/` are now in `docs/archive/pt/handoffs/`.

**Do not read them all.** Open only the record of the system you are about to change.

## Stages

| Stage | What it added | Record |
|---|---|---|
| 1 | GeckoLib player test and the Xvfb visual test | [archived](archive/pt/handoffs/HANDOFF_GECKOLIB_STAGE1.md) |
| 2 | Player rig (`PlayerRigLayer`), body layers, Animation Manager, multiplayer sync | [archived](archive/pt/handoffs/HANDOFF_GECKOLIB_STAGE2.md) |
| 3 | Custom UI, Character Creator, Birth Roulette, skills, needs, Finisher Engine | [archived](archive/pt/handoffs/HANDOFF_ETAPA3.md) |
| 3.1 | HUD, single roulette reroll, 3D preview, consumables (some content removed later) | [archived](archive/pt/handoffs/HANDOFF_ETAPA3_1.md) |
| 4 | Combat animation library (keyframes) | [archived](archive/pt/handoffs/HANDOFF_PLAYER_ANIMATIONS_STAGE4.md) |
| 4.1 | Blockbench sync (`bbsync`, master project) and animation sequences | [archived](archive/pt/handoffs/HANDOFF_PLAYER_ANIMATIONS_STAGE4_1.md) |
| 4.2 | Defeat counter above the name tag (removed in 4.18.0) | [archived](archive/pt/handoffs/HANDOFF_DEFEAT_COUNTER_STAGE4_2.md) |
| 4.4 | Legacy cleanup and id migration | [archived](archive/pt/handoffs/HANDOFF_LEGACY_CLEANUP.md) |
| 4.5 | Rebrand to RespectCraft, roulette fix | [archived](archive/pt/handoffs/HANDOFF_STAGE4_5.md) |
| 4.5 rev. | Creator and roulette revisions | [archived](archive/pt/handoffs/HANDOFF_STAGE4_5_REVISED.md) |
| 4.6 | Birth traits per body (removed in 4.14.1), English player-facing text | [archived](archive/pt/handoffs/HANDOFF_BIRTH_TRAITS_STAGE4_6.md) |
| 4.7 | Specialities in the roulette (became Elements in 4.14) | [archived](archive/pt/handoffs/HANDOFF_SPECIALITIES_STAGE4_7.md) |
| 4.7.1 | Technical rebrand (mod id `respectcraft`, package `com.respectcraft`, `/respectcraft`), equal roulette slices with real server odds. **Older worlds are not compatible.** | [archived](archive/pt/handoffs/HANDOFF_STAGE4_7_1_REBRAND_ROULETTE.md) |
| 4.7.2 | UI text layout polish | [archived](archive/pt/handoffs/HANDOFF_STAGE4_7_2_UI_POLISH.md) |
| 4.8 | Multi-rig Finisher Engine, Rimulib 1.3.0 | [archived](archive/pt/handoffs/HANDOFF_STAGE4_8_MULTIRIG_RIMULIB.md) |
| 4.8.1 | Holographic K menu (screen version) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_8_1_HOLOGRAPHIC_MENU.md) |
| 4.8.2 | Roulette diagnostics (structured replies, `requestId`, `admin roulette_fail`) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_8_2_ROULETTE_DIAGNOSTICS.md) |
| 4.8.3 | Audit and plan for the in-world menu (docs only) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_8_3_AUDIT_WORLD_HOLO_PLAN.md) |
| 4.8.4-A | K menu in the world (`HoloMenu`, `HoloWorld`) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_8_4A_WORLD_HOLO.md) |
| 4.8.4-B | In-world input: click, drag, scroll, cursor mode | [archived](archive/pt/handoffs/HANDOFF_STAGE4_8_4B_WORLD_HOLO_INPUT.md) |
| 4.8.4-C | Creator and roulette as holographic windows | [archived](archive/pt/handoffs/HANDOFF_STAGE4_8_4C_HOLO_CREATOR_ROULETTE.md) |
| 4.8.4-C visual | Roulette prize wheel look | [archived](archive/pt/handoffs/HANDOFF_ROULETTE_PRIZE_WHEEL.md) |
| 4.9 | Inverted Realm dimension (MVP) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_9_PURPLE_DIMENSION_MVP.md) |
| 4.9.1 | Removal of the End Lion mob. **Saved lions and eggs disappear.** | [archived](archive/pt/handoffs/HANDOFF_STAGE4_9_1_REMOVE_LEAO.md) |
| 4.10 | Finisher effects from Calamidade_Awakening (required dependency) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_10_FINISHER_FX_CALAMIDADE.md) |
| 4.10.1 | Real executions (finishers kill), boss rule | [archived](archive/pt/handoffs/HANDOFF_STAGE4_10_1_TRUE_EXECUTIONS.md) |
| 4.10.2 | Multiplayer validation with two real clients | [archived](archive/pt/handoffs/HANDOFF_STAGE4_10_2_MULTIPLAYER_VALIDATION.md) |
| 4.11 | Finisher consolidation and custom boss infrastructure | [archived](archive/pt/handoffs/HANDOFF_STAGE4_11_FINISHER_CONSOLIDATION_BOSSES.md) |
| 4.11 | Calamidade_Awakening 0.14.0 update | [evidence](archive/evidence/calamidade_0_14_0/resumo.txt) |
| 4.11 | Holographic notices and Bounty Hunt | [archived](archive/pt/handoffs/HANDOFF_STAGE4_11_NOTICES_BOUNTIES.md) |
| 4.11 consolidation | One base for the parallel 4.10 and 4.11 work, roadmap | [archived](archive/pt/handoffs/HANDOFF_CONSOLIDATION_4_11.md) |
| 4.12 | Custom Rig Framework, `fruit_humanoid_v1` family, Blockbench rig kit | [archived](archive/pt/handoffs/HANDOFF_STAGE4_12_CUSTOM_RIG_FRAMEWORK.md) |
| 4.13.1 | Strawberry mob with external assets | [archived](archive/pt/handoffs/HANDOFF_STAGE4_13_1_STRAWBERRY.md) |
| 4.13.2 | Finisher Scene Authoring Kit (`scenekit/`) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_13_2_FINISHER_SCENE_KIT.md) |
| 4.13.3 | Strawberry gameplay and NPC finishers | [archived](archive/pt/handoffs/HANDOFF_STAGE4_13_3_STRAWBERRY_GAMEPLAY.md) |
| 4.14 | Core Rebirth: adult content removed, Specialities became Elements | [archived](archive/pt/handoffs/HANDOFF_STAGE4_14_CORE_REBIRTH.md) |
| 4.14 | Quest Engine and Notification HUD V2 | [archived](archive/pt/handoffs/HANDOFF_STAGE4_14_QUEST_ENGINE.md) |
| 4.14 (relics) | Relic Framework | [archived](archive/pt/handoffs/HANDOFF_STAGE4_14_RELIC_FRAMEWORK.md) |
| 4.14.1 | Final cleanup: birth traits, hydration and energy removed | [archived](archive/pt/handoffs/HANDOFF_STAGE4_14_1_FINAL_CLEANUP.md) |
| 4.15 | Arcane Interface (K menu restyle) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_15_ARCANE_INTERFACE.md) |
| 4.15 | Time Warp dimension | [archived](archive/pt/handoffs/HANDOFF_STAGE4_15_TIME_WARP.md) |
| 4.15.1 | Arcane Interface redesign | [archived](archive/pt/handoffs/HANDOFF_STAGE4_15_1_ARCANE_REDESIGN.md) |
| 4.15.6 | Anomalous expansion of the Time Warp | [archived](archive/pt/handoffs/HANDOFF_STAGE4_15_6_ANOMALOUS.md) |
| 4.16 | Elemental Skill Framework | [archived](archive/pt/handoffs/HANDOFF_STAGE4_16_ELEMENTAL_SKILL_FRAMEWORK.md) |
| 4.16.1 | Legacy cleanup and the Body & Status panel | [archived](archive/pt/handoffs/HANDOFF_STAGE4_16_1_LEGACY_CLEANUP_STATUS.md) |
| 4.16.2 | Attribute Scaling Framework | [archived](archive/pt/handoffs/HANDOFF_STAGE4_16_2_ATTRIBUTE_SCALING.md) |
| 4.17 | Relic inventory and the experimental relic pack | [archived](archive/pt/handoffs/HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md) |
| 4.17.1 | Arcane UI kit and themes | [archived](archive/pt/handoffs/HANDOFF_STAGE4_17_1_ARCANE_UI.md) |
| 4.18.0 | Relic equipment expansion (3 primary + 5 secondary slots) | [archived](archive/pt/handoffs/HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md) |
| Visual | Arcane onboarding and elemental UI | [archived](archive/pt/handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md) |
| 4.18.1 | Relic mastery and progression | [archived](archive/pt/handoffs/HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md) |
| 4.18.2 | Arcane Forge | [archived](archive/pt/handoffs/HANDOFF_STAGE4_18_2_ARCANE_FORGE.md) |
| Rifter 1 | Dimension Rifter | [English](handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1.md) |
| Rifter 1.1 | Validation, fixes and the 0.6.0 release | [archived](archive/pt/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md) |
| Rifter 2 | Material Resonance and the procedural base | [English](handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2.md) |
| Rifter 2.1 | Hardening and destination isolation | [English](handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md) |

There is no record for stage 4.3. The plan for the next relic stages is in
[`RELIC_EVOLUTION_ROADMAP.md`](RELIC_EVOLUTION_ROADMAP.md), and the overall plan in
[`ROADMAP.md`](ROADMAP.md).
