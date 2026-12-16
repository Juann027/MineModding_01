# RespectCraft — Roadmap

Future direction of the mod. **Nothing here is implemented**, except what is marked as implemented (Stage 4.12:
sections 1 and 2, base), and nothing should be done ahead of time (no empty classes, provisional
registries, temporary assets or speculative abstractions). The order and numbering of the stages will be decided later,
based on technical dependencies. Each item, when it becomes a stage, gets its own handoff in `docs/archive/pt/handoffs/`.

Starting point: the consolidation branch (Stages 4.10.1, 4.10.2, 4.11 finisher/bosses, 4.11 notices/bounty
hunt and Calamidade_Awakening 0.14.0). State of the code: `CLAUDE.md`.

**Parallel tracks** with their own roadmap (they do not change the numbering of these stages): relic evolution
([`RELIC_EVOLUTION_ROADMAP.md`](RELIC_EVOLUTION_ROADMAP.md), 4.18.1–4.18.4) and the **Dimension Rifter**
([`DIMENSION_RIFTER_ROADMAP.md`](DIMENSION_RIFTER_ROADMAP.md): Phases 1 and 1.1 implemented in 0.6.0; 2 dimensional
progression, 3 procedural lifecycle, 4 WorldForge, 5 environments, 6 Calamidade cinematics, 7 exploration/bosses/
endgame). The portal, invasion and shared-progression items below tie in with Rifter Phases 5–7.

## Architecture guidelines

- Reuse infrastructure that already works before creating a new system; extend the existing owner (`CLAUDE.md`,
  "One owner per piece of data").
- Separate content (data/registries), assets, gameplay, animations, VFX and interface.
- **Calamidade_Awakening** is the cinematic effects engine (single bridges such as `fx.FinisherFx`/`notice.NoticeFx`).
- **GeckoLib 4.9.3** for geometry and animation; the **Animation Manager** (`PlayerAnimationService`) and the **Finisher Engine**
  remain the sole owners of what they already control — no second animation engine.
- Authoritative server over gameplay; the client sends intent and displays caches.
- Multiplayer from the first commit (login, respawn, dimension, `StartTracking`, value change).
- No redundant systems; extensible to new mobs, bosses, skills and content.
- Assets produced **externally in Blockbench** by the owner; Claude does infrastructure, contracts, technical
  templates, validation, import, behaviour, synchronization and integration.
- No abstraction without a real use case: the first concrete consumer defines the format.

## 1. Custom Rig Framework — **implemented in Stage 4.12** (base)

Done (handoff `HANDOFF_STAGE4_12_CUSTOM_RIG_FRAMEWORK.md`): `rig` package with families by JSON manifest
(`RigDefinition`, `assets/<ns>/rigs/<id>.rig.json`), entity → family association (`RigBinding`,
`rigs/entities/<entity>.json`), registry `CustomRigRegistry`, capabilities (`RigCapabilities`), sockets in rest
pose on the server (`RigSockets`), hideable/detachable parts with visual state synced and restored at the end of the
scene (`RigVisuals`), per-family clips and participant requirements in `FinisherDef` (`FinisherRigs`), resolution
explicit → binding override → family → idle, single eligibility (`FinisherEligibility` +
`FinisherTestMechanic.check`), generic renderer (`client.rig.RigGeoRenderer`), reference family
`respectcraft:fruit_humanoid_v1` and two test mannequins (`dev_rig_mannequin_a/b`). Command `/respectcraft rig`.

Still future: **temporal sync of clips for late observers** (whoever starts tracking an entity
in the middle of a finisher currently receives the clip from the start, because the GeckoLib 4.9.3 trigger does not accept an
offset; ideally they would join at the right point of the scene); other families (quadruped, flying, mechanical, serpent — the format already accepts arbitrary anatomy),
animated pose on the server (GeckoLib 4.9.3 does not have it), IK, retargeting, gore/fragments with physics, extension by addons
outside the mod jar (today the manifests are read from the jar).

## 2. External production pipeline (Blockbench) — **kit delivered in Stage 4.12**

Done: `rigkit/` (README with a production guide for Blockbench Web and an integration guide, `CONTRACT.md`, editable
`.bbmodel` template with mannequin, sockets and shared animations, exported reference, binding example,
`BBFORGE_PROMPT.md`), protected generator `tools/rigkit/make_assets.py`, validator `tools/rigkit/validate_rig.py`
(ERROR/WARN/OK/CHECK), tests `tools/rigkit/test_rigkit.py` and standalone ZIP (`tools/rigkit/package_kit.py`).
Template opened and tested in Blockbench Web by the owner; first artistic model integrated in Stage 4.13.1
(strawberry). Next: `strawberry.animation.json` + updated `.bbmodel`, produced externally by the owner.

### 2.1 Finisher authoring tool (PlayerRig + CustomRig) — **done in Stage 4.13.2 (Finisher Scene Authoring Kit)**

A **Blockbench reference scene** with the player rig (`respectcraft_player_combat`) and a family model
(CustomRig, e.g. strawberry) side by side, at the finisher's staging distance/alignment, to animate both
participants together: see contact, hands on the sockets and hit timings; keep the same duration and the same
event markers (`EVENT_HIT`/`EVENT_FALL`, `rig:`/`calamidade:` on the timeline) on both; and **export each clip
separately** to its usual destination — the player's to the combat library (`tools/player_anim`, with hash
protection and `bbsync.flip`) and the mob's to `<entity>.animation.json` (or the family), with the matching
`clip_overrides`/`FinisherRigs.Clip` — checked by `validate_rig.py` and `bbsync.py`. It extends
what exists (`respectcraft_combo_scene.bbmodel`, `tools/player_anim`, `tools/rigkit`); it creates no new engine or
format, and the game still plays one clip per participant through the Finisher Engine.

Done (4.13.2): `scenekit/` (player × strawberry and player × family mannequin templates, contract, guides for
Blockbench Web and for Claude in Chrome, examples) and `tools/scenekit/` (`compose_scene.py`, `split_scene.py`,
hash-protected `make_templates.py`, tests, check in real Blockbench in CI, ZIP). The player clips go
to a file of their own (the combat library remains `export.py`'s). Next: the first definitive finisher
made with the kit (owner's request), with the strawberry's `clip_overrides`.

## 3. AI Fruit Love Island Mobs

Exaggerated, expressive, dramatic and deliberately annoying humanoid fruits, inspired by the AI-generated fruit
soap-opera shorts (TikTok/Kwai; the reference is not Italian Brainrot). Candidates: banana, watermelon, strawberry,
orange, pineapple, others later. GeckoLib models and animations (made by the owner), personalities, expressions, dances,
taunts, repetitive spatialized music attached to the entity (abrupt cut on the final impact as a joke; exact sound to be
defined), aggressive finishers with stylized destruction (peel, pulp, seeds, juice, fragments, detachable
parts).

Future programming: entity registration, association with the rig family, asset import/validation, AI and
behaviour, entity-bound audio, detachable parts, visual destruction, finishers and targeting,
synchronization, integration with the Animation Manager, Finisher Engine and Calamidade. The "fruit" family is just **one
registered implementation** in the Custom Rig Framework and serves as its practical validation. Ready since 4.12: the contract
`respectcraft:fruit_humanoid_v1` (skeleton, sockets, `shell`/`core` parts, shared reference animations)
and the production kit. Stage 4.13.1: strawberry `respectcraft:strawberry` (artist's assets, victim). **Stage 4.13.3:**
the strawberry is a complete gameplay NPC — natural spawning (plains/savanna), neutral AI with retaliation, XP, its own looping
music (reusable base `entity.fruit.FruitMob` + `client.fruit.FruitMusicClient`, hard cut on the decisive impact) and
five exclusive finishers (its own pool). Next (do not implement without a request):

- the fruits' own locomotion, attack and personality animations (produced externally by the owner);
- banana, watermelon and pineapple (extend `FruitMob`: their own binding, attributes, sound and pool);
- **breeding between fruits (owner's design decision, 4.13.3):** the humanoid fruits may breed in the future,
  including across different species of the family (strawberry × strawberry, strawberry × banana, banana × watermelon, pineapple ×
  strawberry...). Resulting species, conditions, growth, offspring and hybrids are left for a future stage — no
  breeding, offspring, hybrids or speculative infrastructure before then;
- **Universal Fluid & Destruction FX Framework** in Calamidade_Awakening (juice, seeds and fragments are currently
  vanilla particles through `FinisherFx`);
- advanced destruction and detachable parts with physics (currently the `extra_*` parts only appear/disappear, still attached).

## 4. Finisher Selection & Loadout

Three modes: **Random** (today's roll among eligible and unlocked ones), **Preset** (equip beforehand through the holographic
menu) and **Manual** (when finishing, a holographic carousel/slides to choose). Consider previews, name and
description, rarity, requirements, compatibility with the target, locked × unlocked, boss-exclusive and
entity/rig-exclusive finishers (`FinisherTargeting`). The server revalidates eligibility on confirmation; opening the selector does not pause the
server or grant invulnerability. Reuses the holographic menu (`HoloMenu`/`HoloWorldInput`) and the `Finishers`
catalogue.

**Permanent selection policy (Stage 4.13.3, `finisher.FinisherSelection`):** PLAYER = ordinary finishers only, with
unlocking (the Random/Preset/Manual selector chooses among them; NPC-exclusive ones never enter the loadout); BOSS = only
the boss's exclusive one, never a fallback; MOB/NPC = the server rolls a complete scene — the type's own pool
(`FinisherTargeting.npcExclusive`, no personal unlocking) or, without a pool, the ordinary mob-compatible ones; nothing eligible =
refusal before touching the world.

## 5. Unlock & Progression Framework

Common infrastructure for registering, unlocking, requirements, persistence and synchronization of special content
(finishers, powers, mounts, boss summons, appearances, others). Possible sources: bosses, quests, rare
drops, advancements, Skill Trees, events, secrets, dimensional progression. It does not replace progression systems that already
exist (e.g. `SkillService`); each category keeps its own gameplay rules. The 4.10.1 unlock plan
(`HANDOFF_STAGE4_10_1_TRUE_EXECUTIONS.md`) is the starting point for finishers.

## 5.1 Relic Evolution (Stages 4.18.0–4.18.4) — **planned**

Stage 4.17 consolidated (PR #61, `ef30e480`): animated inventory, relic packs, Experimental Relic Collection
(temporary, removable). Next stages — 3 primary + 5 secondary and exclusive collection (4.18.0, includes removing the
player's defeat counter), mastery and attribute scaling (4.18.1), Arcane Forge (4.18.2), cinematic fusion
(4.18.3), synergies and content (4.18.4) — with the owner's decisions, acceptance criteria and entry points in
[`RELIC_EVOLUTION_ROADMAP.md`](RELIC_EVOLUTION_ROADMAP.md). Do not implement without a request. 4.18.1 (mastery, progression,
specialization and attribute scaling, framework only with placeholder fixtures) was consolidated on `main` by 4.18.1.1
(`HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md`, section 11). 4.18.2 (Arcane Forge) is implemented as a physical workbench
(placeholders, everything by recipe; `HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`); 4.18.3 (cinematic fusion) has not started. 4.18.0 is implemented; the
Arcane Onboarding & Elemental UI visual milestone came after it, outside the numbering (4.18.1–4.18.4 remain the same).

## 6. Active Ability System

> **Relics (Relic Framework):** the Relic Framework already has its own relic skills (active, reactive, passive,
> toggleable; charges, cooldown, modes, reusable conditions) with a key per slot. They belong to the equipped item, not to the
> character; the system below remains future and may reuse `relic.ability` (conditions, cooldowns) when it arrives.
> Relic to-dos: survival sources (loot, bosses, WorldForge), real content (there are three prototypes
> `respectcraft:dev/*` and the 4.17 Experimental Relic Collection: 20 relics with real art, 6 with mechanics and 14
> `placeholder`), mechanics for the 14 placeholders, text search in the vault (the in-world menu does not capture the keyboard),
> rarity/quality per pack in loot, final art and balancing.

Powers used outside an execution (e.g. Sword Slash, Energy Ball, area, projectiles, movement, barriers), activated
by key/shortcut/holographic menu and unlocked through quests, bosses, drops or progression. Plan for cooldown, cost,
targeting, requirements, rarity, damage, animations, VFX, restrictions by dimension/situation and server validation.
Reuses the Animation Manager and Calamidade; lifecycle **independent** of finisher sessions (they are not
disguised finishers), sharing infrastructure where it makes sense. `SkillEffect.Kind.VISUAL_FX` exists and
remains unused until then.

## 7. Holographic Quick Menu

Quick-access holographic menu (radial, carousel, compact panel or another format in the mod's visual style) to choose a
finisher, equip/activate powers, summon mounts, access unlocks and configurable shortcuts. Reuses the
rendering, input, navigation and interaction of the K menu; no parallel UI.

## 7.1 Arcane UI — **base implemented in Stage 4.17.1**

Pixel art kit (Arcane UI Asset Kit V1) integrated into the K menu: catalogue, six theme families in data, reusable
components, WORLD/SCREEN, Relics section redone and per-section touches (guide `docs/ARCANE_UI_GUIDE.md`). Next steps:
**Arcane Forge** (the kit has a ritual circle, illustrated ingredient and resonance, but there is no forging/fusion system —
it needs the owner's decision on the server mechanic before any screen); skill cards also in the Skills
tree; themed bars in Overview/Character (the current rows are too short for the 14 px bar); a reusable text field
outside the Relics section; third-party theme packs checked by an offline validator.

## 8. Mount Summoning

Special mounts from rewards/very rare boss drops. Permanent, reusable unlock; each summon
with limited duration, cooldown, disappearance when time runs out, summoning through the holographic menu, cinematic entry/exit.
Consider combat, flight, dimensions, disconnection. Balancing to be defined. Models made externally.

## 9. Boss Summoning

Summon bosses through the holographic menu with requirements (previous bosses, dimension, altar, items/resources, progression,
events, individual or collective conditions). Plan for server validation, no duplicate summoning, cooldown,
position restriction, world events, notices (`HoloNotices.bossAppeared`/`worldEvent`) and progression. Reuses
`boss.Bosses`/`BossProfile`, `BossDefeats` and the notices. **Summon condition ≠ execution condition** (`BossCondition`
only applies to the exclusive finisher).

## 10. Holographic UI Phenomena — **visual MVP in Stage 4.16.1**

Done (client only, visual only): `client.holo.HoloPhenomena` registers `static`, `glitch`, `haunted`, `danger`,
`low_power` and `time_warp` (pure rules in `ui.HoloPhenomenaRules`, in `SelfTest`), composed with intensity and duration,
applied to the cinematic window, the cards, the tracker and the K menu (WORLD and SCREEN, only on top of the panels).
The Time Warp turns on `time_warp` through the already synced exposure stage. Command `/respectcraft notice phenomenon`.
Contract in `docs/HOLO_PHENOMENA.md`. Missing: bosses/events using the phenomena (via `HoloNotice.modifiers` or an
ambient source like the Time Warp's), mysterious messages with their own content and a real "battery" (gameplay,
decided on the server). **Always separate** the purely aesthetic phenomenon (client) from the real gameplay effect.

The holographic interface reacts to the world, dimensions, events, bosses and secrets: temporary colours, red/dark tone
in danger, interference, glitches, distortion, haunted look, "low battery", instability in certain
dimensions, apparently corrupted information, secret messages, altered sounds, elements revealed under conditions.
Infrastructure of visual and behavioural modifiers applied **on top of** the existing menu (without spreading dimension/boss
conditions across the UI classes). Separate: purely aesthetic effect × phenomenon that alters the information shown ×
real gameplay restriction (the latter decided on the server). Consider composition, priority, duration, cleanup,
performance and accessibility (respect `post.screenEffects()`/`flashAllowed()`/`motionEffects()` like the fx passes).

## 11. Party System

Player groups: create, invite, accept/decline, leadership, identification, status and HP, markers,
communication, configurable friendly fire, bosses, cooperative quests, rewards and shared progression where
appropriate. It may pave the way for skills and finishers with several participants (today a session has two).
Rules to be defined. Interacts with the bounty hunt (e.g. a party member as target/hunter) — decide in the stage.

## 12. Quest Engine — **implemented in Stage 4.14** (base)

Datapack quests (`docs/QUESTS.md`), Quests section and tracker. Next steps recorded below (13–16).

## 13. Quest Portals

Some secret quests will allow **physically summoning a portal through the holographic menu**, leading to dimensions, special
areas, structures or challenges. Plan for activation conditions, access, duration and closing, server validation
and a `portal_available` notice (the style already exists). Reuse `HoloNotices.portalOpened` and the Quest Engine (new reward/
objective by registered type). Do not implement without a request.

## 14. Multiplayer Quest Invasions

Quests that other players can invade (inspiration: Dark Souls, Deepwoken), possibly tied to the Bounty Hunt
when the player is wanted. Always dependent on the quest's rules, PvP/teams and the server
configuration. No speculative invasion networking or systems until requested.

## 15. Time Warp Dimension

**Base implemented in Stage 4.15** (`HANDOFF_STAGE4_15_TIME_WARP.md`): dimension `respectcraft:time_warp`, independent
of the Inverted Realm — ocean with ≈95% water, rare islands, abandoned houses and settlements (no inhabitants), dense
fog per stage, travel via the clock 3.33 : 1 with safe arrival and recovery without a clock, individual exposure in
four stages (never kills), rare sound/visual occurrences, System notices through Notification HUD V2 and the
secret quest *Echoes of an Old World*.

Future (do not implement without a request):
- **Old textures only in the Time Warp** (Alpha/Beta): currently approximated through biome colours, light and fog; swapping the
  atlas per dimension requires a renderer change (or an optional player resource pack).
- **Holographic phenomena** (item 10) inside the Time Warp: done in Stage 4.16.1 (interference through the exposure
  stage); reactions to specific rare occurrences are still missing.
- **Advanced secret quests** using the existing hidden advancements (`explored_settlement`, `lingered`) and
  occurrences that only happen at high stages; quest portals (item 13) leading to the Time Warp.
- Larger **unknown occurrences** (shared world events, physical changes to buildings), always
  without confirming anyone's presence; no explicit Herobrine/watching creature without the owner's decision.
- Its own clock/artifact with an artistic model; physical portal; multiplayer invasions (item 14) starting from the Time Warp.

## 16. Advanced Progression

Future integration of quests with: PvP finisher unlocking (item 4), active skills (6), rare summons and
mounts (8, 9), boss appearance conditions and exclusive bosses, special events and the Party System (11,
cooperative quests and shared progress — today progress is always individual).

## Owner's decisions (consolidation)

- **"4.11" numbering:** the historical one is kept; the two stages are "4.11 (finisher)" and "4.11 (notices)".
- **Reward × kill credit:** vanilla credit (`getKillCredit`) is kept in `BountyService.onDeath`, including
  when the final death is `/kill` (also during a scene).

## Elemental skills and adult addon (after the Core Rebirth, Stage 4.14)

- **Elemental skills:** the 18 Elements are already rolled and recorded (`profile.Elements`), but they have no
  skills, perks or art. The skills must use the existing infrastructure (`Skills`/`SkillEffect`,
  `SkillService`), with definitive icons instead of the coloured square.
- **Optional adult addon:** a separate project that registers its own content through the Core's APIs
  (`Elements.register`, `Skills.register`, events). The Core never depends on it. Starting point in the old code:
  commits `b05530f` (adult content) and `581dff9` (Birth Traits, body-based eligibility, Hydration/Energy). What
  the Core lacks for it (generic gauge registry, birth event, public consumable registry) is
  in `docs/archive/pt/handoffs/HANDOFF_STAGE4_14_1_FINAL_CLEANUP.md` (Portuguese, archived); it only enters the Core on request and with nothing adult.
- **Canteen and Porch Hammock** (`sobrevivencia/cantil`, `sobrevivencia/rede`) have had no effect since 4.14.1: decide
  new effects, a cost or removal (with a refund).
