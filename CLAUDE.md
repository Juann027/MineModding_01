# CLAUDE.md — RespectCraft

A humorous RPG for **Minecraft Java 1.21.1 / NeoForge 21.1.x / Java 21**: character creator, birth roulette of
**Elements** (Stage 4.14, Core Rebirth), skills, Body & Status panel and consumables, a GeckoLib player rig with synced animations,
cinematic finishers that really **execute** the target (Stage 4.10.1; visual effects by the
**Calamidade_Awakening** engine, Stage 4.10), custom boss infrastructure (Stage 4.11),
automatic holographic notices and player-versus-player bounty hunting (Stage 4.11), the Custom Rig Framework with the
Blockbench kit (Stage 4.12), the Finisher Scene Authoring Kit (Stage 4.13.2), the gameplay strawberry with five
exclusive finishers and its own music (Stage 4.13.3), the **Quest Engine** with Notification HUD V2 and the Quests section
(Stage 4.14), the **Relic Framework** (relics with per-copy RNG, 3 primary + 5 secondary equipped (Stage 4.18.0), exclusive collection, physical visual on the body; Stage 4.17:
animated inventory in the Relics section of the K menu and the toggleable **Experimental Relic Collection** pack),
the **Dimension Rifter** (1×2 workbench with its own screen, data-driven destinations, codes, journal and safe travel; Dimension Rifter
Phase 1), (Stage 4.9, MVP) the **Inverted Realm** dimension
(purple sky, Twisted Wood, jellyfish) and (Stage 4.15) the **Time Warp** dimension (ancient ocean under dense fog,
rare islands with abandoned houses, travel by clock at a 3.33:1 scale, exposure and atmosphere). Current version: `0.6.0` — Dimensional Awakening (`gradle.properties`).

**Core Rebirth (Stage 4.14):** RespectCraft is an RPG **without adult content**. Coom, Bladder, Bowel, the chamber pot and the
consumables tied to them, the fetish Specialities, the adult traits and the 🍆💦 icons were removed from the Core (code
preserved in Git history, commit `b05530f`). In Stage 4.14.1 **all** Birth Traits (High
Endurance, Limp/Short of Breath, Perfectly Average), body-based eligibility and Hydration/Energy were removed as well (code in
history, commit `581dff9`). In Stage 4.16.1 **Emotion**, the **hair** selection and the panel next to the
inventory were removed (guide: `docs/archive/pt/handoffs/HANDOFF_STAGE4_16_1_LEGACY_CLEANUP_STATUS.md`, Portuguese, archived). Adult content will be a **separate optional addon** that depends on the Core (never the
other way around): the Core keeps nothing adult hidden or disabled — do not reintroduce any of it into the Core. Extraction guide
and integration points: `docs/archive/pt/handoffs/HANDOFF_STAGE4_14_1_FINAL_CLEANUP.md` (Portuguese, archived).

**Name: RespectCraft**, public and internal (Stage 4.7.1): mod id `respectcraft`, package `com.respectcraft`, classes
`RespectCraft*`, resource namespace `respectcraft`, command `/respectcraft`, configs `respectcraft-*-server.toml` and
jar `respectcraft-<version>.jar`. The project's old name only appears in historical handoffs and in Git history; do not
reintroduce it in code, resources, commands, configs or active documents (not even as an alias). Worlds created before
Stage 4.7.1 are not compatible (owner's decision).

Read this file, `README.md` and only the files the request concerns. Handoffs live in `docs/archive/pt/handoffs/` (read only those for the
system you are going to touch; see the end of this file).

## Identity and stack

| Item | Value |
|---|---|
| Public name / mod id / package | RespectCraft / `respectcraft` (`RespectCraft.MOD_ID`, `RespectCraft.id("caminho")`) / `com.respectcraft` |
| Minecraft / NeoForge | 1.21.1 / 21.1.265 (ModDevGradle, Parchment 2024.11.17), Gradle wrapper 9.2.1 |
| Java | 21 (toolchain in `build.gradle`) |
| GeckoLib | **4.9.3** (`software.bernie.geckolib:geckolib-neoforge-1.21.1`, Cloudsmith) — client and server. Do not use 5. |
| SmartBrainLib | 1.16.11 (`net.tslat.smartbrainlib:SmartBrainLib-neoforge-1.21.1`, Cloudsmith) — client and server. Unused in code since the End Lion was removed (4.9.1); stays declared until the owner decides |
| Rimulib | **1.3.0** NeoForge (Stage 4.8; no public Maven: `curse.maven:rimulib-1753907:9676532` via CurseMaven) — client and server, not embedded. Wired in `RespectCraft.RIMULIB`. Only `cyou.rimuru.rimulib.mc1211.api` in common code; `...mc1211.client.api` (e.g. `FxApi`) only in `client` |
| Calamidade_Awakening | **0.16.9** (Stage 4.10, required; accepts `[0.16.9,0.17.0)`: the `api.v1` API of 0.16.9 is that of 0.15 plus additions (nothing removed, checked with `javap`), compiles without code changes; NeoForge 21.1.265 and RimuLib 1.3.0 meet what it requires; `calamidade_fx.glsl` identical to 0.16.9's, version 3; 0.16.9 has no release: `calamidade_url` points to the jar in the `dist/` of its branch, pinned by commit). No Maven: the `baixarCalamidade` task downloads the jar from the GitHub release into `libs/` (outside git) and checks the SHA-256 (`gradle.properties`); `compileOnly` + `runtimeOnly`, never embedded. Its RimuLib is the CurseMaven one above (do not download it again). Server and clients on the **same version**. Only `dev.calamidade_awakening.api.v1` in common code; `api.v1.client` (`AddonLayers`) only in `client` |
| UI Lib / Architectury | **Not dependencies.** Screens use the in-house `client.ui` framework. Do not reintroduce them. |

- Versions in `gradle.properties`; `neoforge.mods.toml` is generated from `src/main/templates/`.
- Only NeoForge **21.1** APIs (no Forge 1.20.x, Fabric or NeoForge 21.2+: `RegisterClientPayloadHandlersEvent`,
  automatic attachment sync, `SavedDataType` etc.). Check the 1.21.1 signature.
- Never copy library classes into the mod. No new dependencies without an explicit request.

## Architecture (packages)

| Package | What it is |
|---|---|
| `RespectCraft`, `registry` | Common entry point: `ModItems`, `ModEntities`, `ModAttachments`, `ModSounds`, `ModCreativeTabs`; SERVER config `respectcraft-element-server.toml` (in `profile.ElementConfig`). |
| `client` | Everything that imports `net.minecraft.client.*`. Entry point `client.RespectCraftClient` (`@Mod(dist = CLIENT)`). |
| `client.playergeo` | **Player GeckoLib rig.** `PlayerRigLayer` is the first layer of the vanilla `PlayerRenderer`: it reads the vanilla pose, draws the rig and hands the pose back to the `PlayerModel` (armour, items and layers follow along). F8 = test mode, F9 = wave. |
| `client.bodylayer` | **Body Layers**: bust, hair, skin, face and accessories as `BodyLayerDefinition` in `BodyLayers`. |
| `animation` | **Animation Manager.** Animations are data (`PlayerAnimations`, `PlayerAnimationDef`, `AnimationSequence`); `PlayerAnimationService` is the only one that starts/stops them; synced state `PlayerAnimationState` (attachment). Command `/respectcraft anim`. |
| `finisher`, `testgame`, `client.cinematic` | **Finisher Engine**: `Finishers` (data), `FinisherTestMechanic` (server-side session), `CameraTrack` + `CinematicCamera` (participants' camera). Multiple rigs (Stage 4.8): `FinisherParticipants` (type, interaction, clip per participant), `EntityFinisherClip` (clip on the mob's GeckoLib rig), `FinisherSessionEvent`, `BossDefeats`/`BossDefeatEvent` (groundwork only). The defeat counter and the nameplate were removed in Stage 4.18.0 (a future addon counts via `FinisherSessionEvent.Completed`). Real executions (Stage 4.10.1): `FinisherTargeting` (whom each finisher may execute; bosses only by their exclusive one) and `FinisherExecution` (final blow = ordinary damage `respectcraft:finisher_execution`, result `SUCCESS`/`CANCELLED`/`FAILED`). Selection policy by victim category `FinisherSelection` and NPC pools `FruitFinishers` (Stage 4.13.3). Commands `/respectcraft test` (and `/stopitstopnow`), `/respectcraft finishers <target>` (eligibility). |
| `fx`, `client.fx` | **Bridge to Calamidade_Awakening** (Stage 4.10). `FinisherFx` is the **sole owner** of finisher effects (registration in the mod constructor, scene HERO, hits/falls at the markers, end/abort); data in `FinisherFxDef` (optional field `FinisherDef.fx()`), pure rules in `FinisherFxRules` (in the `SelfTest`). Mob hook `GeoFxKeyframes` (keyframe `calamidade:<effect>`, read on the server). Post passes and shaders only in `client.fx.FinisherFxClient` + `assets/respectcraft/shaders/fx/finisher_*.fsh` (with the copy of `calamidade_fx.glsl`). |
| `character`, `client.character` | **Character Creator** (first time on the K key): appearance (`CharacterAppearance`, `CharacterAppearanceService`), Body only (hair was removed in Stage 4.16.1; old hair bits in the packed value are ignored); draw-free draft `AppearanceDraft`. |
| `client.holo`, `ui` | **Holographic K-key menu** (Stages 4.8.1, 4.8.4-A, 4.8.4-B and 4.8.4-C). Creator and roulette are **windows** of the same arc (`HoloPopup`: `CreatorView`, `RouletteView`); draw-free roulette in `ui.RouletteMachine` (pure, in the `SelfTest`) + `client.roulette.RouletteSession`; wheel drawing only in `client.roulette.PrizeWheel` (window and fallback screen). Core `HoloMenu` (arc of the Overview, Character, Body & Status, Element, Skills sections, per-panel surfaces, 3D pass `Holo3D`, shared click `press`) with two shells: **`HoloWorld`** (default: panels standing still in the world, `RenderFrameEvent.Pre` + `RenderLevelStageEvent` AFTER_LEVEL, K/Recall, wall-free placement `ui.HoloPlacement`, aim/click/drag/wheel/tooltip) and `HoloCharacterScreen` (the 4.8.1 screen, temporary fallback `mode = "SCREEN"`). In-world input: **`HoloWorldInput`** (per-press owner with `ui.HoloInputArbiter`, cursor mode). Pure geometry in `ui.HoloGeometry` (in the `SelfTest`); client config `respectcraft-holomenu-client.toml`. **Arcane theme (Stages 4.15/4.15.1):** palette, symbols and section identity (`HoloStyle.Theme`) only in `HoloStyle`, components (body, card, blade, gem, crystal, medallion, sprite) only in `HoloCanvas`, pure silhouettes in `ui.HoloSilhouette` (in the `SelfTest`). |
| `profile`, `client.roulette` | **Profile** (`CharacterProfile`, `ProfileService`), **birth roulette** (`BirthRoulette`, `BirthOrigin`, `LegacyOriginIds`), **Elements** (`Element`, registry `Elements`, `ElementCatalog`, `ElementRarity`, `ElementOdds`, `ElementRoll`, `ElementConfig`) and the Core Rebirth migration (`CoreRebirthMigration`). |
| `skill` | **Skill Trees**: 3 tabs (`SkillBranch`), 15 conventional skills in code (`Skills`; Lábia was removed in 4.16.2), elemental trees (`ElementalSkills`, experimental scaling examples in `FireScaling`), purchase and modifiers in `SkillService`; the tree is the Skills section of the K menu (`client.holo.SkillsView`). |
| `scaling` | **Attribute Scaling Framework** (Stage 4.16.2): properties scalable by attribute (`ScalableProperty`, `ScalingTerm`, `ScalingFormula`/`ScalingFormulas`, `ScalingInput`, conditions `ScalingCondition`/`ScalingConditions`), owners in `ScalingRegistry` (SKILL/PASSIVE/ACTIVE/FINISHER), pure evaluation `ScalingEvaluator` + `ScalingCache`, activation snapshot `ScalingSnapshot`, texts `ScalingText`, ids `SkillProperties`. Guide: `docs/ATTRIBUTE_SCALING_GUIDE.md`. |
| `consumable` | **Consumables** (`ConsumableEffects`/`ConsumableEffect`, `ConsumableService`, `ConsumableItem`, attachment `ActiveConsumableEffects`). The old `needs` package (Emotion) and `client.hud` (orb, inventory panel) were removed in Stage 4.16.1. |
| `status` | **Body & Status** (Stage 4.16.1): status rows (`StatusEntry`, `StatusCategory`) from providers (`StatusProviders`, core in `CoreStatusProviders`; addons `StatusProviders.register`), precedence immunity > absorption > resistance per damage type (`StatusRules`, in the `SelfTest`). Drawn in the Body & Status section of the K menu (`client.holo.BodyView`) and `/respectcraft status`. |
| `network` | Payloads (`GameplayNetworking`, `TestGameNetworking`) and client caches. |
| `entity`, `client.render`, `command` | **Jellyfish** mobs (`AguaVivaEntity`, Stage 4.9) and renderers. The End Lion was removed in Stage 4.9.1 (do not reintroduce it). `RespectCraftCommands` = single `/respectcraft` tree (includes the `anim`, `test` and `realm` branches). |
| `dimension`, `client.dimension` | **Inverted Realm** (Stage 4.9, MVP): dimension, biome and features are **data** (`data/respectcraft/dimension*`, `worldgen/...`); `InvertedRealm` (key, test travel, safe ground) and `InvertedRealmCommands` (`/respectcraft realm`); sky/fog/light in `client.dimension.InvertedRealmEffects`. |
| `dimension.timewarp`, `client.dimension` | **Time Warp** (Stage 4.15), independent of the Inverted Realm. Dimension, biomes (`time_warp_ocean`, `time_warp_island`), noise (`worldgen/noise/time_warp_*`, `density_function/time_warp/*`), structures and loot are **data**. Code: `TimeWarp` (keys, saved state, safe travel, dimension rules), `TimeWarpTravel` (clock, recovery without a clock), `TimeWarpExposure` (exposure, stages, happenings, warnings), pure rules `TimeWarpRules` (in the `SelfTest`), `TimeWarpConfig` (`respectcraft-timewarp-server.toml`), structure `TimeWarpStructure` + pieces `TimeWarpPiece`/`TimeWarpPathPiece` (registry `TimeWarpStructures`), `/respectcraft warp` (`TimeWarpCommands`). Network `network.TimeWarpNetworking`; client `client.dimension.TimeWarpEffects` (sky/clouds/light) and `TimeWarpClient` (fog, sound cues, silence, `respectcraft-timewarp-client.toml`). |
| `block.wood`, `registry.ModBlocks` | **Twisted Wood** (Stage 4.9, from the "O Avesso — Fase 2, Etapa A" pack): blocks in `ModBlocks`, items in `ModItems`, signs/crafting table in `TwistedFurniture`, boat via `enumextensions.json`; client-side signs in `client.render.TwistedWoodRenderers`. |
| `boss` | **Custom bosses** (Stage 4.11): `Bosses` (registry in code, **empty**), `BossProfile` (type, exclusives, conditions), `BossCondition` (`HealthBelow`, `RequiresSkill`, `RequiresProgress`), `BossExecutionCheckEvent` (refusal only). Evaluated in `FinisherTestMechanic.eligibility` before the scene. |
| `notice`, `client.holo.HoloToasts` | **Automatic holographic notices** (Stage 4.11). `HoloNotices` is the **only** path for a notice (audience, cancellable `HoloNoticeEvent`, packet, beacon); data `HoloNotice` (`NoticeKind`, `NoticeSeverity`), pure rules `NoticeRules` (in the `SelfTest`); Calamidade beacons in `NoticeFx` (sole owner). Current sources: boss appears, boss defeated, Nether portal lit, arrival in the Inverted Realm, bounty hunt; API ready for future bosses/portals/events (`bossAppeared`, `portalOpened`, `worldEvent`). Client: `network.NoticeClientCache` (queue + history), on-screen cards `HoloToasts`, Alerts section `client.holo.NoticesView`. Command `/respectcraft notice`. |
| `quest`, `client.holo.QuestsView` | **Quest Engine** (Stage 4.14.2–4.14.4). Quests = datapack data `data/<ns>/quest/*.json` (format in `docs/QUESTS.md`), loaded by `QuestRegistry` → `QuestCatalog` (index by trigger). **Pure** engine `QuestEngine` (in the `SelfTest` via `QuestSelfTest`); `QuestService` is the **sole owner** of progress (`QuestLog`/`QuestProgress`, attachment `respectcraft:quests`). Extensible types: `QuestCondition.register`, `QuestObjective.register`; rewards `QuestReward`. Per-player network `network.QuestNetworking` + `QuestClientCache`; section 08 Quests and `client.holo.QuestTrackerHud`; command `/respectcraft quest`. |
| `bounty` | **Bounty hunting** against players (Stage 4.11). `BountyService` is the sole owner of the `BountyBoard` (Overworld SavedData); contract `Bounty`; pure rules `BountyRules` (in the `SelfTest`); Bounty Hunt tab `client.holo.BountyView` + cache `network.BountyClientCache`; packets in `network.HoloNetworking`; command `/respectcraft bounty`. |
| `rig`, `client.rig` | **Custom Rig Framework** (Stage 4.12). Rig families = manifest `assets/<ns>/rigs/<id>.rig.json` (`RigDefinition`); entity → family = `rigs/entities/<entity>.json` (`RigBinding`); catalog `CustomRigRegistry.GLOBAL` filled by `Rigs.bootstrap()` (both sides). Per-family clips and participant requirements in `FinisherDef.rigs()` (`finisher.FinisherRigs`); single eligibility `finisher.FinisherEligibility` (+ `FinisherTestMechanic.check`). Parts (hide/show) only via `RigVisuals` (unsaved attachment, packet `network.RigNetworking`); rest-pose sockets `RigSockets`. Client: generic `RigGeoModel`/`RigGeoRenderer`. Mob base `entity.rig.CustomRigMob`; fixtures `entity.dev.RigMannequinEntity` (`dev_rig_mannequin_a/b`); strawberry `entity.fruit.StrawberryEntity` (4.13.1) on the fruit base `entity.fruit.FruitMob` (4.13.3: neutral AI, music, spawning; `FruitCommands` = `/respectcraft fruit`; client-side sound `client.fruit.FruitMusicClient`). Command `/respectcraft rig`. External kit in `rigkit/` + `tools/rigkit/`. |
| `scenekit/`, `tools/scenekit` | **Finisher Scene Authoring Kit** (Stage 4.13.2, external tool, nothing runs in game): joint Blockbench project with ATTACKER (player, `ATK_`) and VICTIM (CustomRig or player, `VIC_`) on the Finisher Engine stage (`compose_scene.py`), split into one clip per participant + event report (`split_scene.py`), templates/examples generated by `make_templates.py` (hash-protected). Contract in `scenekit/CONTRACT.md`. Test scene `rig.Rigs.AUTHORING_DEMO` (`respectcraft:dev/authoring_demo`, fixture: mannequin B only, `/respectcraft rig demo <target> authoring`). |
| `relic`, `relic.ability`, `client.relic` | **Relic Framework**. Definitions = JSON in `data/<ns>/relics/` (`Relics`, `RelicDefinition` and parts); copy = Data Component `respectcraft:relic` (`RelicInstance`: id, origin, seeds, rolls, XP, state); collection = attachment `respectcraft:relics` (`RelicLoadout`, 3 primary + 5 secondary + collection + pending queue; Stage 4.18.0: `RelicSlotCategory`, `RelicKind`, `RelicEquipDef`, `RelicMaterialDef`, `RelicVisibility`). `RelicService` is the **sole owner** (equip/store, effects, triggers, keys, XP, sync); pure rules `RelicRules`, `RelicRng`, `RelicMath`, `RelicStacking`, `RelicCooldowns`, `RelicProgression`, `RelicVisualLayout`, `RelicMigration` (in the `RelicSelfTest`). Abilities in `relic.ability` (`RelicAbilityTypes`). Network `network.RelicNetworking` + `RelicClientCache`. Client: `RelicRenderLayer` (`PlayerRenderer` layer), `RelicClient` (keys, item colour/icon, particles), K section `client.holo.RelicsView`. Stage 4.17: packs (`Relics.packs()`, `RelicPackConfig`), `RelicModelPainter` (single drawing path for the body and the showcase), `RelicAnimator` (idle), `RelicTextureComposer` (`colorize`), `RelicIcons` (16×16 icon per definition), `RelicStatusProvider` (Body & Status). Stage 4.18.1 (mastery): `RelicProgressModifier`, `RelicSpecializationDef`, `RelicUnlock`/`RelicUnlocks`, `RelicVisualStage`, `RelicXpSources`, scaling bridge `RelicScaling`/`RelicScalingDef` (owner `RELIC`), contracts `RelicRequirement`/`RelicTransfer` (read-only), `RelicProgressText`, commands `RelicProgressCommands`, active `relic.ability.TimedBuffHandler`, fixtures `dev/mastery/*`, `RelicMasterySelfTest`. Command `/respectcraft relic`. Guide `docs/RELIC_DEVELOPMENT_GUIDE.md`; prototype assets via `tools/relic/make_relic_assets.py`. |
| `ui.arcane`, `client.holo.ArcaneSkin`/`ArcaneDraw` | **Arcane UI** (Stage 4.17.1): pixel-art kit for the K menu. Pure core `ui.arcane` (`NineSlice`, `ArcaneAnimation`, `ArcaneState`, `ArcaneCatalog`, `ArcaneTheme`/`ArcaneThemes`, `RelicLayout`, `RelicSearch`, `AbilityCardState`; in the `ArcaneSelfTest`); data `assets/<ns>/arcane/catalog.json` (generated) and `themes.json` + `themes/<id>.json` (six families, hand-written); client cache `ArcaneSkin` (resource reload); components only in `ArcaneDraw`. In-world text capture `client.holo.HoloTypingScreen`. Guide `docs/ARCANE_UI_GUIDE.md`. **Arcane Onboarding & Elemental UI** (visual milestone after 4.18.0): kit `ui_kits/arcane_onboarding_v1/source/` through the same importer; visual profiles `ui.arcane.ArcanePresentation` (`ElementVisual`, `RarityReveal`, per-attribute bars) from `arcane/presentation.json`; components `ArcaneDraw.emblem/rarityBadge/attributeBar/plateButton/manifest/reveal`; fallback screens via `client.ui.ArcaneGui`. |
| `rifter`, `client.rifter` | **Dimension Rifter** (Phase 1). Registration `DimensionRifter` (block/BE/item/Dimensional Key/menu), 1×2 block `rifter.block.DimensionRifterBlock` + `DimensionRifterBlockEntity` (phase = `RifterPhase`, single source of the animation, operator lock never saved), data-driven destinations `rifter.destination` (`RifterDestination`, `DestinationRegistry` + `DestinationProvider`, `DestinationCodes`, `ProceduralSignatures`), requirements `rifter.requirement` (`RifterRequirement.register`, `ItemTransaction`), journal `rifter.journal.RifterJournal` (attachment `respectcraft:rifter_journal`), `RifterService` is the **sole owner** (travel/return/anchor, scan, authorization, commit), session `RiftSession` (not saved), arrival `RifterArrival`, pure rules `RifterRules`, config `RifterConfig`, presentation boundary `RifterPresentationEvent`, command `RifterCommands`. Network `network.RifterNetworking` + `RifterClientCache`. Client: `DimensionRifterRenderer`, screen `DimensionRifterScreen` (outside the K menu), kit `RifterUiKit`/`RifterDraw`, `RifterClient`. **Phase 2:** `rifter.resonance` (`ResonanceProperty` with usage GENERATION/PERSISTED/RESERVED, `MaterialDefinition`, `ArchetypeDefinition`, `BiomeFamily`, `ResonanceCatalog`, pure resolver `ResonanceResolver`, immutable/versioned `GenerationProfile`, reload `RifterResonance`), flow `rifter.ResonanceFlow` (selection, preview, discovery, freezing), generator `rifter.worldgen` (`RiftWorldgen`, `RiftChunkGenerator`, `RiftBiomeSource`, `RiftTerrain`, `RiftNoise`, `RiftRegions`, `RiftProfileStore`), tests `ResonanceSelfTest`. **Phase 2.1:** isolation `rifter.RiftIsolation`, atomic region table `rifter.worldgen.RiftRegionTable`, reservation from disk `RiftRegionFiles`, pure statistics `rifter.resonance.ResonanceSurvey`. Guide `docs/DIMENSION_RIFTER.md`. |
| `relic.forge`, `client.forge` | **Arcane Forge** (Stage 4.18.2): workbench `ArcaneForge` (1×2 block `block.ArcaneForgeBlock`, presentation BE `block.ArcaneForgeBlockEntity`, slotless menu), recipes `ForgeRecipe`/`ForgeRecipes`, pure planner `ForgePlanner`, journal `ForgeJournal`, phases `ForgePhase`, anchors `ForgeAnchors`, `ForgeService` (sole owner), `ForgeCommands` (`/respectcraft forge`). Network `network.ForgeNetworking` + `ForgeClientCache`; client `ArcaneForgeRenderer`, `ArcaneForgeScreen`, `ForgeClient`. |
| `selftest` | `SelfTest` (+ `RigSelfTest`, `QuestSelfTest`, `RelicSelfTest`, `ArcaneForgeSelfTest`, `ArcaneSelfTest`, `RifterSelfTest`): pure rules, run by `/respectcraft selftest` (smoke test). |
| `biome`, `npc` | Only `README.md`: no code (biomes are data since 4.9). |

## Important rules

- **Authoritative server.** The roulette roll, skill purchases, needs effects, finishers,
  damage and the defeat counter happen only on the server. The client only sends the intent and displays caches.
- **Side separation.** Nothing outside `client` imports `net.minecraft.client.*`. Server→client handlers are
  registered through **lambdas** that call the client class (do not swap them for a method reference).
- **One owner per piece of data.** Profile only via `ProfileService`; consumables and their effects only via `ConsumableService`; displayed status only via `StatusProviders`; animations only via
  `PlayerAnimationService`; appearance only via `CharacterAppearanceService`; relics only via `RelicService`.
  Do not create parallel systems for something that already exists — extend the existing one.
- **No world state in `static`.** Statics only for client visual caches, cleared on logout.
- **Multiplayer sync:** login, respawn, dimension change, `StartTracking` and when the value changes. Never
  every tick. Animations switch on the server clock (`PlayerAnimationState.at`); do not send one packet per clip.
- **Attribute modifiers** of the mod are transient (`respectcraft:stat/...`) and re-applied by
  `SkillService.refreshModifiers`; never write them to the save.
- **Roulette:** rolls only the Element and attributes on the server (the 8 origins with `BirthOrigin` bonuses are
  legacy); at most **1** reroll (`CharacterProfile.canReroll`), which resets skills, refunds the points and
  rolls the Element and attributes again. Continue sends `BirthConfirmRequest` and discards the remaining reroll (`birthConfirmed`). The screen only
  presents the result. Every `BirthRollRequest` (with the expected `rollCount` and a `requestId`) receives a
  `BirthRollReply` with the same `requestId`; never drop a request silently. An exception on the server becomes an
  `ERROR` reply (nothing saved) or `ROLLED` (already saved), logging the `requestId`, without the whole profile (Stage 4.8.2).
  Roll generator: only `BirthRoulette.newRandom()` (`SplittableRandom`, module `java.base`). **Never**
  `RandomGenerator.of("...")` with a named algorithm: it requires the optional module `jdk.random`, missing from some launcher
  runtimes (confirmed cause of the roulette ERROR/timeout).
- **Separate concepts:** **attributes** (`CharacterAttribute`: Strength, Agility, Vigor, Intelligence,
  Charisma, Luck — they come from the roll; old profiles include the legacy origin bonus), **Element** (rolled).
  Charisma has no universal modifier: its effect comes from each skill's scaling (Stage 4.16.2).
- **No Birth Traits or body in the roll (Stage 4.14.1):** the Core does not roll traits; the `birth_traits` field of
  old saves is ignored by the Codec (discarded on the next save, without rolling anything new). The Character
  Creator's body does **not** take part in the roll: every Element is available to any body and changing the appearance never
  touches the profile (`CharacterAppearanceService` does not call `ProfileService`). Do not reintroduce traits, eligibility by
  sex/body or creator ↔ profile coupling in the Core (they belong to the addon, if it wants them).
- **Elements (Stage 4.14):** the roulette rolls an `Element` (previously: Specialities). Rarity first (`ElementRarity`:
  Common 41.5 · Uncommon 25 · Rare 20 · Epic 10 · Legendary 3 · **Mythic** 0.5%; Mythic is the former BONER, same chance;
  the id `boner` is only read as an alias), then one of its Elements, uniformly (`ElementRoll`); exact chances in thousandths
  (`ElementOdds`, SERVER config `respectcraft-element-server.toml`); a rarity with no Element yields `NO_ELEMENT_IN_RARITY`,
  it **never redistributes**. The Core's 18: Common Fire/Water/Earth/Ice · Uncommon Lightning (natural electricity,
  speed, discharges)/Crystal/Poison · Rare Blood/Redstone (technological energy, circuits, devices, territorial
  control)/Light · Epic Sculk/Wither/Ender · Legendary Shadow/Gravity/Dragon · Mythic Void/Time. **No fixed list:**
  the roll reads `Elements.catalog()`, built from the registry; addons call `Elements.register(Element.of("ns:id", raridade,
  cor))` in the mod constructor, on both sides. Full ids (`respectcraft:fire`) saved in `birth_element`/
  `current_element`; name/description in `element.<ns>.<path>`; provisional icon = the Element's colour. Elements **have no
  skills, perks or effects yet** (they will come through the skill infrastructure; do not implement without a request).
  Profiles with a legacy social origin keep it. Forced rarity only via `/respectcraft admin roulette <player> <rarity>`.
- **Core Rebirth migration (`profile.CoreRebirthMigration`, when the Codec reads, idempotent):** old Speciality →
  `element_migration` = old rarity; on login `ProfileService.resolveElementMigration` rolls an Element **of the same
  rarity** (nothing else changes; failure = stays pending, never breaks the login). Removed skills
  (`bexiga_de_aco`, `intestino_preso`) are dropped and their cost is refunded in points. Traits (`birth_traits`) are discarded
  (4.14.1). The `birth_speciality`/`current_speciality` fields are read only. The `respectcraft:needs` attachment
  (Emotion, 4.16.1) is a tombstone: it reads and discards the old save, never writes.
- **Roulette wheel (Stage 4.7.1):** six **equal** slices (`RouletteLayout`, visual only; size is not the chance).
  The real chances go from server to client (`GameplayNetworking.ElementOddsSync`: login, before each
  `BirthRollReply` and when the config reloads) and the screen writes them on each slice, in the wheel tooltip and on the
  result seal (`ProfileClientCache.odds()`). The client never sends chances. The wheel always stops on the profile's rarity.
- **Rig/render:** do not cancel `RenderPlayerEvent.Pre` or draw the player outside the vanilla renderer. In
  `PlayerRigModel.compose` keep `GeoBone::resetStateChanges` at the end. New body piece = `BodyLayerDefinition`
  (do not create a `RenderLayer` per piece). Do not change the account skin texture. **Skin and Face were removed from the creator
  (Stage 4.8.4-C):** the server always saves "account" skin/face (`withAccountSkinAndFace`) and
  `customSkinTone()/customFace()` are always false (old values remain valid in the packet, they just do not show).
  Do not reintroduce these options without a request.
- **Two-participant scenes:** one `FULL_BODY` clip per participant, same length, started by
  `playTogether`; world position belongs to the session, keyframes only with offsets that return to zero.
- **Multiple rigs (Stage 4.8):** each participant resolves its own clip (`FinisherParticipants.resolve`): player →
  `PlayerAnimationDef`; mob/boss → `EntityFinisherClip` (controller and trigger animation of its **own** rig,
  `triggerAnim` on the same tick) or still. Never a universal controller or player bones on a mob. Every session
  needs a player (mob × mob is refused). The mob is held without writing anything to the entity (no `NoAI`). Do not invent
  mob clips: only register `EntityFinisherClip` when the asset exists. Custom boss (Stage 4.11) = entry in
  `boss.Bosses` (exclusives + conditions); do not register a boss without the owner's approval. Boss = tag `c:bosses` or `respectcraft:bosses`;
  `BossDefeatEvent` fires at most once per boss and **nobody grants a reward** until the rules are requested.
- **Custom Rig Framework (Stage 4.12):** rig compatibility is **explicit** (declared binding + validator);
  matching bone names are never enough, no retargeting. Resolving a mob's clip: the finisher's `entityClips` (type)
  → the binding's `clip_overrides` → the family clip (`FinisherRigs.Clip`) → still; the `requiresClip` requirement refuses the
  still option **before** the scene (with the reason message). Requirements by type, tag, family, capabilities and role in
  `FinisherRigs.Requirement`; the roll only offers what `FinisherEligibility` accepts. A rig is **not** a gameplay
  classification: the boss rule (tags) applies equally to entities with a rig. Parts only via `RigVisuals` (timeline
  instructions `rig:hide:<part>`, `rig:show:<part>`, `rig:reset`, scheduled by the session clock), snapshot at the start and
  restoration on `release` (completed, cancelled, blow refused); never written to the save. Server-side sockets only in
  rest pose (effects/alignment, never damage); animated pose only on the client. An observer that starts tracking a
  participant mid-scene receives the clip's GeckoLib trigger (`FinisherTestMechanic.onStartTracking`). Manifests
  live in the jar (read via `getResourceAsStream`, like `GeoFxKeyframes`); new family/binding = manifest + one line in
  `Rigs.bootstrap()`. The mannequins `dev_rig_mannequin_a/b` and the scene `respectcraft:dev/rig_peel_demo` are **fixtures**
  (no natural spawn, egg, drop or progression; the scene stays out of the catalog). Do not create fruits, artistic
  textures/animations or exclusive finishers for them without a request. Family/fixture assets are generated by
  `tools/rigkit/make_assets.py` (hash-protected, like the player exporter).
- **Strawberry (Stage 4.13.1):** `respectcraft:strawberry` (`entity.fruit.StrawberryEntity`, common base
  `entity.rig.CustomRigMob`, the same as the mannequins) is the family's first gameplay mob, made **outside** the
  repository: `geo/entity/strawberry.geo.json`, `textures/entity/strawberry.png` and the binding
  `rigs/entities/strawberry.json` are the artist's files **without regeneration** (source in
  `model_sources/rig/strawberry/`, with `strawberry_visual_states.md`); do not run them through `make_assets.py`. In the binding only
  `animation_file` + `clip_overrides` were added (4.13.3, at the owner's request). Role: **victim** (never executor).
  **Stage 4.13.3:** neutral NPC (`FruitMob`: wanders, looks around, strikes back at whoever hurts it with 2 damage, drops a lost target; attacks
  disabled during a scene), 12 HP, 3–5 XP, no drops; natural spawn **only** in `minecraft:plains` and
  `minecraft:savanna` (biome modifier `neoforge/biome_modifier/strawberry_spawns.json`, weight 5, group 1–2, CREATURE);
  ones spawned in the world despawn far from players, egg/`/summon` ones stay persistent. Five exclusive finishers
  (`FruitFinishers`: `strawberry_crusher`, `fruit_punch`, `ground_smasher`, `shut_up`, `strawberry_blender`); player
  clips in `animations/player/respectcraft_authored_scenes.animation.json` and strawberry clips in
  `animations/entity/strawberry.animation.json`, generated **only** by `tools/scenekit/strawberry_finishers.py --install`
  from `model_sources/rig/strawberry/finishers/` (checked in CI with `--check`; do not edit the clips by hand).
  Music `respectcraft:entity.strawberry.music` (mono OGG from `model_sources/sounds/strawberry_music.mp3`), played only on the
  client by `FruitMusicClient` (loop bound to the entity, one instance per fruit, limit/volume/off switch in
  `respectcraft-fruits-client.toml`); the server only turns on the hard cut (`FruitMob.setMusicSilenced`, synced data,
  never saved) at the scene's `Finishers.EVENT_SILENCE` and turns it back off on cancellation/fruit still alive. New fruit = subclass of
  `FruitMob` + binding + sound + pool, no parallel system. **Breeding between fruits** is a future decision (roadmap): do not
  implement it. Expressions are binding parts: changing
  expression = hide `face_normal` + show one eye, `brows_panic` and one mouth (exclusions and states in
  `strawberry_visual_states.md`, checked in the `RigSelfTest`); in the middle of a destruction scene switch with
  explicit `hide/show` — `rig:reset` returns **all** parts (peel, leaves) to the default. `shell` covers head and
  torso together (peeling only one requires a new part in the family contract; do not duplicate bones in binding parts).
- **Finisher Scene Authoring Kit (Stage 4.13.2):** joint project for authoring only; the joint geometry never goes
  into the game and the source models are only read. Stage = the executor's frame of reference (player: 1 block = 17.0667 px from the
  15/16 of the `PlayerRenderer`; CustomRig: 16/`render_scale`), distance as `FinisherParticipants.stageDistance`;
  `STAGE_*` are stage groups (`export: false`; `STAGE_VICTIM_SCALE` has a constant calibration keyframe) and
  animating them is an `ERROR` (the session does not move entities). The split preserves the keyframes from the plugin's *Export Animations*
  (no second axis conversion; `--bbmodel` only for linear/easing, the rest becomes `ERROR`), never discards anything
  silently and requires an owner on every timeline line (`@attacker`/`@victim`/`@scene`; events = those the engine already
  understands: `hit`, `fall`, `shake`, `fov`, `sound`, `camera`, `execute` only at the end, `rig:`/`calamidade:` only on CustomRig).
  Player events become Java lines in the report (they are not keyframes). Player clips go to their own files
  (`respectcraft_dev_scenes`/`respectcraft_authored_scenes`), never to the combat library; `--install` refuses
  files from other generators, sources and files edited outside the kit. Do not regenerate the strawberry's binding/geo/png:
  giving the strawberry a clip (`animation_file` + `clip_overrides`) is the owner's decision.
- **Relic inventory and packs (Stage 4.17):** the Relics section of the K menu (`client.holo.RelicsView`, `wide()`)
  has three slots, a grid vault (empty cells up to capacity, duplicates = independent copies, filters/order/
  rarity, its own scrolling, only the visible rows), a 3D showcase (`HoloView.draw3D` → `Holo3D.model`, the same
  `RelicModelPainter` as the body, falling back to the sprite) and layered information with side-by-side comparison. The view
  **never** knows a relic by its id: everything comes from the definition (`icon_texture`, `showcase`, `design`, elements). New
  relic = data (or a pack via `tools/relic/import_pack.py`), without touching a view or renderer. Pack = `data/<ns>/relics/
  packs/<id>.json` listed in `index.json` (`packs`), can be disabled in `respectcraft-relics-startup.toml`
  (`disabled_packs`, STARTUP: restart); when disabled, saved copies stay **intact** as an unknown type and come back
  when it is re-enabled. The Experimental Relic Collection (`respectcraft:experimental/*`) is `dev_only`, outside survival
  loot; `design.status` says `functional`/`prototype`/`placeholder` (placeholder = visual/stats only, the UI warns about it).
  The pack's files are **generated** by the importer from `relic_packs/experimental/` (source delivered in
  `source/`, untouched; `--check` in CI; do not edit the generated files by hand). New anchors (`left/right_waist`, `face`,
  `float_*_shoulder`) and their points live only in `RelicAnchor` (the importer reads the same table). Dev commands
  (`givepack`, `giveall`, `populate`, `demo`, `combo`, `look`, `assets`, `clear`) require permission level 2.
- **Relics (Relic Framework):** authoritative server in `RelicService` (the client only requests by the copy's unique id). Rolls
  are born from the mechanical seed at generation (`RelicRng`, `SplittableRandom` only) and are **never** rerolled (equip,
  move, logout, restart, dimension, K menu); a new version of the definition only fills in new stats (`RelicMigration`).
  Origin = digit string (lore, up to 64, leading zeros preserved; it is not a dimension). Rarity, intrinsic quality,
  progression and specialization are separate axes. **At most eight equipped: 3 primary (slots 0–2, I–III) + 5
  secondary (3–7, i–v)** (Stage 4.18.0, not configurable); stored ones have no effect; nothing is
  deleted silently (refusal with a message; collection kept on death; unknown type stays intact). Modifiers
  `respectcraft:relic/...` are transient. Visual: each element goes to its own anchor (the slot does not decide the place), follows the
  `PlayerModel` parts, tinting by mask × cosmetic seed colour (never a PNG per copy), anchor conflicts
  never affect gameplay. The `respectcraft:dev/*` prototypes are **development only** (`dev_only`, no survival
  loot); do not distribute relics or create franchise artefacts without a request. Curios/OctoLib are not dependencies.
- **Relic Equipment Expansion (Stage 4.18.0):** eligibility (`equip`: primary/secondary/both/none or an object with
  `stacking`/`conditions` per category) is **separate** from the material classification (`kind`: complete,
  functional_material, fragment, crafting_material, fusion_catalyst); `crafting_material` never equips and never has an
  ability (the Codec refuses it). `unique` applies to the whole equipment; other policies count per category; effects
  grouped by (definition, category); automatic Equip (`RelicRules.autoSlot`) skips a category at its limit. **Exclusive
  collection:** no deposit/withdraw; `RelicItem.inventoryTick` absorbs inventory stacks into the vault
  (`RelicService.absorb`), full vault = persisted `pending` queue (never deleted, goes in on its own); a repeated identity
  gets a new id (rolls intact). `RelicLoadout` format 2 (`format`, `visibility`, `conflict`, `pending`); saves from
  4.17.1 open with the 3 equipped in I–III; migration on login (`RelicService.migrateLoadout`, idempotent).
  Visibility (global/category/slot) and conflict mode belong to the **owner**, filtered on the server before the `VisualSync`;
  they never change gameplay (`RelicService.equipped(loadout)` ignores the visual) and the combat pulse of a hidden
  relic becomes a spark. Five keys: the N-th equipped relic with an active ability (`RelicRules.slotForKey`). `material` (tags/set) is
  only an extension point (future Forge/fusion): do not implement recipes. Fixtures `respectcraft:dev/materials/*`.
  Handoff 4.18.0.
- **Relic Mastery & Progression (Stage 4.18.1, consolidated on `main` by 4.18.1.1, no release):** progress is **per copy** (`RelicInstance.xp` +
  `specializations`; level, rank, stage and unlocks are derived, never saved). Curves `geometric|linear|table`
  bounded (`max_level` ≤ 100, total XP ≤ 1e9). XP only from sources the definition declares and only for the **equipped** copies
  that declare them (`RelicService.awardSource`; never all equipped ones); anti-farm in `RelicProgression.award` (interval,
  per-minute/per-hour caps saved on the copy, per-target cap in `RelicTargetMemory` — saved on the player, attachment
  `respectcraft:relic_xp_guard`, keyed by the copy's id, 64 entries/1 h —, spawner, AFK, gates, max level) +
  `RelicService.xpRefusal` (oneself, allies/tamed, tag `respectcraft:no_relic_xp`, invulnerable, target in creative) +
  holder in creative/spectator refused (`GAME_MODE`; override only `creative_xp` in `respectcraft-relics-server.toml`) +
  `relicDamageDepth`. Event XP syncs only the slots (`EquippedSync`, never the vault on every hit; a change to the
  vault/attributes/action = `LoadoutSync`). No global counter and no entity scanning. Ability requirements (`requires`) apply on
  **every** activation on the server; the key uses the unlocked actives (five-key layout unchanged). Specialization =
  explicit choice on the server, one path per tier, no respec economy (admin reset only). The order of the effective value
  only in `RelicMath.effective` (roll → progress → canonical scaling → conditions → synergies → limits/rounding);
  the client never recalculates. Attribute scaling only through `scaling` (owner `RELIC`, limits required). Actives lock
  values at activation; dynamic passives via the `ScalingCache`. Visual stage is presentation only (`VisualEntry.stage`, after
  the visibility filter). Transfer/duplicates: only `RelicTransfer.plan`/`RelicRequirement` (read-only); nothing consumes.
  Fixtures `respectcraft:dev/mastery/*` (pack `mastery_dev`) are provisional: no code knows them by id. Handoff
  `HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md` (section 11 = 4.18.1.1 hardening, measurements, 4.18.2 contracts).
  Placeholders only (4.18.2–4.18.4): no final assets, franchises or collections.
- **Arcane Forge (Stage 4.18.2, physical workbench):** 1×2 block `respectcraft:arcane_forge` (Rifter pattern, no
  coupling). The block entity is **presentation** only (phase `ForgePhase`, `serial`, transient operator): it never stores
  relics, progress or selection. Recipes = data `data/<ns>/arcane_forge/` (`index.json`); nothing universal (XP ratio,
  per-ingredient consumption, inheritance of rolls/XP/specialization, fixed values, weights, a new roll only if the recipe asks for it).
  `ForgePlanner` pure and deterministic (seed from the journal's `serial` + recipe + ids/seeds); `ForgeService` is the sole
  owner of the Forge and `RelicService.applyForge` the only write to the collection, in one tick, with the journal `respectcraft:arcane_forge`
  (duplicate = one output). Selection = ids of copies from the player's own collection (no inventory in the workbench). A protected relic is never
  consumed, an equipped one only with `allow_equipped`, evolution preserves identity and rolls, the preview never changes anything. Only at the
  workbench (menu open, within 6 blocks): the K menu does **not** forge. Interruption before confirmation only cancels; after it, the
  result is already in the collection. Model/animations/textures are placeholders from `tools/forge/make_placeholder_assets.py`
  (`--check` in CI); the `fx_*` phases and anchors are hooks for 4.18.3 (no Calamidade). Handoff
  `HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`.
- **Finisher selection policy (Stage 4.13.3, permanent):** `finisher.FinisherSelection` (pure rule, used
  by `Finishers.pickFor`), separate from technical compatibility (`FinisherTargeting`/`FinisherEligibility`). **PLAYER:** only
  common ones (`FinisherTargeting.Category.GENERIC`) that are unlocked; consent/PvP/teams as before; the future
  Random/Preset/Manual selector (roadmap 4) chooses among them — do not implement the selector without a request. **BOSS:** only the boss's
  exclusive one, never a fallback. **MOB/NPC:** the server rolls the complete scene; a type with its own pool
  (`FinisherTargeting.npcExclusive(types)`) uses only that pool, without personal unlocks; with no pool, the common ones compatible with mobs;
  nothing eligible = refusal before touching the world. NPC exclusives never against a player, a boss or another type and never in the
  PvP loadout (`FinisherSelection.pvpLoadoutAllowed`). A PvE-only scene may have `FinisherDef.victim() == null` (no fake PvP
  clip; NPC exclusive only) and events of the entity victim in `entityVictimEvents` (falls, `EVENT_SILENCE`),
  fired by the session clock. Fruit juice/seeds/chips come out of `FinisherFx` (vanilla particles with the colour of
  `FruitMob.juice()`), no parallel fluid framework.
- **Dimension Rifter (Phase 1):** authoritative server in `RifterService` (the client only sends intents with the
  workbench position; everything is revalidated: menu open, reach, lock, rate limits, data, requirements). Consumption **only at
  commit**: plan (`ItemTransaction`) → teleport confirmed → items taken in the same tick; any failure before that
  consumes and saves nothing. The menu **has no slots** (items never go into the workbench). The animation phase belongs to the block entity
  (vanilla BE packet + `serial`; never one packet per clip); busy phases do not survive a restart. Preparation only
  asynchronous (ticket `respectcraft_rift` + `getChunkNow`, timeout); no synchronous loading, platforms or placed
  blocks. Destinations are data (`data/<ns>/rifter_destination/`, with no target type that runs a command); secrets never
  reach the client before discovery; no invented statistics (missing = Unknown). Time Warp is `sealed` (travel only
  by clock). No dimension registration at runtime (1.21.1 does not support it): procedural ones and WorldForge follow the
  roadmap. Assets only via `tools/rifter/import_assets.py` (`--check` in CI; untouched sources in
  `model_sources/block/dimension_rifter/` and `ui_kits/dimension_rifter_v1/source/`). The workbench never touches the camera.
  Calamidade effects only via `RifterPresentationEvent` (Phase 6). Handoff `HANDOFF_DIMENSION_RIFTER_PHASE1.md`.
  **Phase 1.1 (0.6.0):** the ticket value is the session's **player** (vanilla merges identical tickets; never use a value
  derived from the chunk); the screen's automatic refresh has its own limiter (it does not consume the actions' one); the upper half only
  drops the item with a tool that harvests the lower half (`canHarvestBlock`), never through a neighbour update;
  `onServerStopping` ends the sessions. `/respectcraft rifter verify` checks the breaks per player (hand 0 / iron
  pickaxe 1). Validation matrix and limitations: `docs/archive/pt/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md`; roadmap of Phases 1–7 in
  `docs/DIMENSION_RIFTER_ROADMAP.md` (parallel track: it does not invalidate 4.18.x).
  **Phase 2 (Material Resonance, on `main` via PR #70, no release):** materials, archetypes and biome families are **data**
  (`data/<ns>/rifter_material|rifter_archetype|rifter_biome_family/`); the resolver is pure and deterministic (same seed +
  same materials + same data + same version = same profile); the resolved profile is immutable, stored once per world
  (`RiftProfileStore`) and **never** recalculated when the data changes. Codes: `PRC` = seed (combined with materials),
  `RFT` = reference to a stored profile (same world only; its meaning never changes with the materials); `PRC`/`RFT` prefixes
  reserved. Preview is free and does not reroll (the random seed only advances at commit); materials are removed only
  after the profile and the journal are saved. Experimental generator: pre-registered level `respectcraft:rift_experimental`,
  2048-block regions (one per travelled profile, allocated on the first trip, never recycled in this phase); no structures.
  Every property declares its usage (generates / recorded `*` / reserved `°`); never present a property with no consumer
  as a mechanic. Destinations `dev/gate_*` and `dev/resonance_vault` are fixtures (`dev_only`). Handoff
  `HANDOFF_DIMENSION_RIFTER_PHASE2.md`.
  **Phase 2.1 (hardening, on `main` via PR #70, no release; Rifter paused, Phase 3 not started — provisional direction in the roadmap):** procedural destination = shared physical place; discovery, authorization and
  journal are per player. Isolation only via `RiftIsolation` (allocated region, outside quarantine and unlocked in the player's
  journal, within 900 blocks of the centre; O(1) every 10 ticks + login/respawn/arrival; pearl/chorus cancelled; no Nether
  portal; recovery never kills or takes items; operator in creative/spectator exempt). Regions only via `RiftRegionTable`
  (atomic slots read by the workers; a free region requested by a chunk becomes `TOUCHED` and is never allocated); nothing is deleted or
  recycled on its own: an unreadable entry, two entries in the same region or an unknown algorithm = quarantine (travel
  refused, the rest works); regions with chunks on disk are reserved on load. The resolver version
  (`GenerationProfile.VERSION` 2, resonance focus) is separate from the terrain algorithm version (`RiftTerrain.ALGORITHM` 1,
  saved per region, fixed fingerprints in the `ResonanceSelfTest`): a change that alters chunks = new number, keeping the
  old one. Diagnostics `/respectcraft rifter regions [list]|isolation <player>|resonance survey|census`. Handoff
  `HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`.
- **Cinematic camera** follows the synchronized animation state and restores the perspective on any exit.
- **Permanent boss rule (Stage 4.10.1):** bosses can be defeated normally (regular damage, weapons,
  skills; never immune to death), but **only the exclusive finisher designated for that boss can execute it through the
  Finisher Engine. Regular finishers never execute bosses.** The rule lives in `FinisherTargeting` (field
  `FinisherDef.targeting()`, default `REGULAR`; `exclusiveTo(<boss entity type>)` only for the boss of that type and
  no other target). The refusal happens on the server, in `FinisherTestMechanic.start`, **before** staging, animation, lock,
  effect or damage — it applies to the click, the invite and `/respectcraft admin finisher`. Boss = `FinisherParticipants.Kind.BOSS`:
  tag `c:bosses` **or** `respectcraft:bosses` (data; future bosses of the mod and of other mods without `c:bosses` go there),
  parts (`PartEntity`, e.g. the Ender Dragon) count as their owner; never by health, size, name or bar. The pick
  (`Finishers.pickFor`) only offers what can execute the target; an exclusive is never picked against a mob/player. **No
  RespectCraft boss and no exclusive finisher exists yet:** do not create provisional bosses, ids, animations or exclusives,
  do not use the Wither/Dragon as permanent stand-ins and do not register fixtures (the `SelfTest` ones stay out of the
  catalog). Unlocking through progression (advancements, Skill Trees), execution rewards and boss summoning belong to
  future stages (plan in the 4.10.1 handoff).
- **Real executions (Stage 4.10.1):** the completed scene ends with **one** final blow (`FinisherExecution.execute`, in
  `FinisherTestMechanic.complete`, after `release` and `FinisherFx.end`): `LivingEntity.hurt` with the damage type
  `respectcraft:finisher_execution` caused by the executor — a normal Minecraft death (events, killer, loot and
  player-kill XP, statistics, advancements, death message), respecting totems, invulnerability/creative, server
  PvP/teams and protection mods (`AttackEntityEvent`). Never `discard()` nor health forced to zero. `SUCCESS` only with the
  execution's `LivingDeathEvent` confirmed (LOWEST, not cancelled); damage refused/victim alive = `FAILED` (no second
  attempt); any interruption = `CANCELLED` (no final blow). `FinisherSessionEvent.getOutcome()` carries this.
  PvP off/teams refuse the invite and the start. The session leaves the map before the blow (idempotent). A player victim
  also dies (with the invite's consent, as before); if they survive, they go back to the downed recovery from before.
  `BossDefeatEvent.Method.FINISHER` only for a death confirmed by the final blow of the boss's own exclusive
  (credit in `persistentData` only during the blow).
- **Server stopping (Stage 4.10.2):** `/stop` disconnects without `PlayerLoggedOutEvent`; that is why
  `FinisherTestMechanic.onServerStopping` ends every active session through `abort` (`CANCELLED (server stopping)`, never
  executes) and clears invites, recoveries and cooldowns. New finisher state held in `static` must be cleared there too.
- **Finisher effects (Stage 4.10, Calamidade_Awakening):** only `fx.FinisherFx` starts/ends finisher
  effects (do not call `Effects.start` for this anywhere else). `FinisherDef` without `FinisherFxDef` = the previous vanilla
  particles (sounds stay in `FinisherTestMechanic` in both cases). Per session: one **HERO** effect for the scene
  (timeline as long as the scene, at the scene point, `arrivingFrom` executor→victim or the anchor's yaw); hits (`EVENT_HIT`
  1/2/3 → light; + ground ring from 2 on; + impact frame only on 3) and falls (`EVENT_FALL` → dust and light on the ground)
  at the scene's **markers**, which are the ticks of the animation events; against a boss (`c:bosses`), atmosphere. Source =
  `EffectSource.player` of the participating player (executor, otherwise victim). Shutdown in `abort` (stop) and `complete`
  (release, which falls back to stop without sustain): nothing from the scene stays active. **Never** `film`, caster or `post.shake`
  (camera and shake belong to `CinematicCamera`). No GeckoLib bones: points from the anchor + offsets in the oriented
  frame. Custom passes multiply by `post.screenEffects()`, do not flash without `flashAllowed()` and do not move without
  `motionEffects()` (`FinisherFxRules.screenStrength`/`impactFrameInverts`). Scene state lives in the session (`Scene`).
  A `calamidade:<effect>` keyframe in a mob animation only fires through `GeoFxKeyframes.triggerAnim` on the server (never through a
  keyframe handler on the client). `SkillEffect.Kind.VISUAL_FX` exists, but no skill uses it and `SkillService`
  does not apply it. Before using something new from Calamidade/RimuLib, check it with `javap` against the jar.
- **No defeat counter (Stage 4.18.0):** `DefeatCounter`, the `DefeatCounterNameplate` nameplate, the
  `defeat_count_sync` packet, the `respectcraft:defeat_icons` font and `/respectcraft test defeats` left the Core (they go to an
  addon, which counts through `FinisherSessionEvent.Completed` with `SUCCESS`). Do not reintroduce them. The key
  `respectcraft_special_defeats` is deleted from `persistentData` on login. Damage with `bypasses_invulnerability` (`/kill`,
  void) to a participant cancels the scene and goes through; other damage is discarded. A player victim who survives the final blow
  goes back to downed recovery (`FinisherRules.playerVictim`).
- **No needs (Stage 4.16.1):** Emotion, Hydration and Energy left the Core (with `MOOD_BONUS`/`NEED_RATE`);
  `cantil` and `rede` were left without effect (tree steps). In 4.16.2 Lábia left (1 SP refunded once on read,
  `CoreRebirthMigration`) and the six inert consumables left the registry (old stacks become vanilla items through
  `ModItems.RETIRED_ITEM_ALIASES`). Do not reintroduce meters, an on-screen orb or a panel next to the vanilla inventory. A new
  consumable = an entry in `ConsumableEffects`. Skill points per level stay in the `ConsumableService` tick.
- **Body & Status (Stage 4.16.1):** the panel never computes anything on its own: passives through `PassiveRules.activePassives`
  (effective ones only, in both spaces; superseded ones and those of a swapped Element disappear), described by the `PassiveDef.status` itself
  with the same `PassiveRules` helpers that damage uses; modifiers from the `SkillService.modifiers` list (the
  same one `refreshModifiers` applies); the player's vanilla attributes/effects (on the client only the synchronized attributes).
  No hard-coded Fire in the panel. Same damage type: immunity > absorption > resistance (`StatusRules.resolve`).
- **Attribute scaling (Stage 4.16.2):** only `scaling` computes scaled values; the source is the character sheet
  (`ScalingContext.of(profile)`), never already-modified vanilla attributes nor another scaled value (no recursion). Each
  skill defines its own rules (no fixed attribute → property relation in the Core). Actives/finishers lock
  the values on activation (`ScalingSnapshot`: `CastContext.scaling()`, the `FinisherTestMechanic` session); passives and
  modifiers read `DYNAMIC` through `ScalingCache` (never per tick). The actives engine reads `COOLDOWN`/`RANGE`/`RADIUS`/
  `MAX_TARGETS`; attribute effects scale through `SkillProperties.effect(i)` (`SkillService.effectAmount`); finishers
  through `FinisherScalingHooks` (only after `SUCCESS`). The K menu, Body & Status (`attribute_scaling`) and
  `/respectcraft scaling` describe it with `ScalingText` over the same evaluation. A property with terms declares min/max.
  The Fire numbers (`FireScaling`: Flame Burst, Ember Ward, Inferno Verdict) are validation, not balancing; Heat
  Resistance (50%) and Flame Absorption do not scale.
- **K menu visuals (Stage 4.15, Arcane Interface):** graphite + aged gold/bronze/silver, discreet pale violet
  energy; no blue neon. A new color goes into `HoloStyle` (by role), a new ornament into `HoloCanvas`; in the views, prefer
  the `HoloStyle` roles over loose ARGB. Runes (vanilla font `minecraft:alt`) are decoration only and disappear in high contrast. No new shader/pass.
  **4.15.1:** each section has its own silhouette (`HoloSilhouette.Kind`) and uses the same shape on its own cards; do not go
  back to a single frame for everything. A new shape = `Kind` + a case in `polygon` (the `SelfTest` checks them all). The 3D outline reads
  `HoloPanel.shape`. The neutral icons that replaced the old theme's (`textures/item/skilltree/` tome, scroll, prism,
  skull, swords, shield, mask, mountain, dice) come from `tools/holo/make_icons.py`. Menu sprites (`textures/gui/holo/`) are generated by `tools/holo/make_sigils.py` (do not edit the
  PNGs by hand). The front plate is never lower than `HoloSilhouette.minPlateHeight` (it covers the crosshair; otherwise the wheel
  goes to the hotbar and the arc stops turning).
- **Arcane UI (Stage 4.17.1):** the original kit stays untouched in `ui_kits/arcane_v1/source/`; `tools/arcane/import_kit.py` is
  the **only** path to `textures/gui/arcane/` and `arcane/catalog.json` (magenta fringe cleanup, seams, its own animation
  strips, missing pedestals/icons; `--check` in CI; do not edit the generated files). Concepts and atlases are
  reference, never in-game images. Theme families are **data** (`assets/<ns>/arcane/themes.json` + `themes/<id>.json`;
  resource packs add families and change the section map); do not duplicate screens per theme. Drawing only through
  `ArcaneDraw`: every component returns `false` without the kit/sprite and the view draws the 4.15 procedural fallback (the menu
  works with the kit turned off, `arcaneSkin` in the config). Layers: atmosphere → sigils (kept) → frames/materials →
  content → ornaments → overlays; an ornament never covers a control; text never in the texture. The per-section silhouettes
  (4.15.1) remain: the kit goes inside them. WORLD = translucent surfaces, no large illustrated art, relic showcase on the
  **left**; SCREEN = more opaque, illustrated corners/platforms, showcase on the **right** (`RelicLayout`).
  Animated strips with their own sampling (`ArcaneAnimation`, no `.mcmeta`), time-based and with reduced motion.
  The favorites shelf in the Relics section is **not** a kind of equipment (the framework has the eight slots: primary plates + secondary strip, `RelicLayout.secondary`). The Arcane Forge (4.18.2)
  has its own screen at the workbench (`client.forge.ArcaneForgeScreen`), not in the K menu.
- **Holographic K menu (Stages 4.8.1, 4.8.4-A, 4.8.4-B and 4.8.4-C):** drawing and click/hover use the same frame
  matrices (`HoloPanel`); new content goes into a `HoloView` drawn with `HoloCanvas` (regions registered while drawing) and
  applies to both shells (`HoloMenu`). **World mode (default):** no `Screen` and no captured input; the anchor
  (eye + yaw, `HoloWorld`) only changes through K/Recall; the world depth buffer is never cleared (`Holo3D.beginWorld/endWorld`);
  it closes on death, respawn, level/dimension change, logout and incompatible screens. **In-world input (4.8.4-B):** only
  through `HoloWorldInput` (never disable vanilla controls globally). The crosshair is the vanilla ray (eyes/look of the
  camera entity, same frame as `hitResult`); the plate only owns it through the front face, within reach and **closer**
  than the vanilla target. The owner of each button is decided on press (`InputEvent.MouseButton.Pre`, cancelled = no
  attack/mining/use/swing) and holds until release; a world press never becomes a plate click, but held repetition
  does not act behind a plate (`InteractionKeyMappingTriggered`). The wheel is only consumed with the crosshair on a plate. Cursor mode
  (left Alt held) releases the mouse and grabs it again on release/focus loss. The 4.8.1 screen is a temporary fallback
  (no new features). Do not allocate a framebuffer per frame, do not create entities/blocks for the menu and restore all
  GL state in `Holo3D.end`/`endWorld`. World backdrop through Rimulib
  with its own pass (`FxApi` + `shaders/fx/holo_backdrop.fsh`): the `Frame.screen()` fields alone do nothing
  in 1.3.0. Rimulib fonts: the `y` of `UiApi.text` is the baseline (`HoloCanvas.capHeight`).
  **Creator and roulette in the world (4.8.4-C):** they are windows (`HoloMenu.popup`, like Display) in front of the arc; while
  open only they respond (`HoloMenu.exclusive()`), the rest recedes and a click on it is only consumed. In world mode
  **never** open `CharacterCreationScreen`/`BirthRouletteScreen` (`HoloWorld.onScreenOpening` swaps them for the window).
  K follows the flow: no appearance → creator; no birth → roulette; born → Hub. Creator state only in
  `AppearanceDraft` and roulette state only in `RouletteSession`/`RouletteMachine` (the fallback screens use the same ones): do not
  duplicate the 4.8.2 request, `requestId`, error or timeout. A new spin and Continue with a spin left over require a second click.
  The old screens go away in 4.8.5.
- **K menu sections (Stages 4.11, 4.14.3 and Relic Framework):** nine — Overview, Character, Body & Status, Element,
  Skills, **Alerts**, **Bounty Hunt**, **Quests** and **Relics** (`HoloCharacterScreen.Section`; ids/order are part of the
  1–9 keys of the fallback screen). A new section = a value in the enum + a `HoloView` in the `HoloMenu` array (the arc, the chips and the keys adjust to the number of sections; a narrow
  chip becomes icon-only with the tooltip). A lit dot on the chip through `HoloNav.badge`; the ribbon has the ✉ button (unread).
- **Holographic notices (Stage 4.11):** only `notice.HoloNotices` sends a notice (never send the packet directly) and only
  `notice.NoticeFx` lights a notice beacon in Calamidade (pillar + ring + light at the location, no `film`/`shake`/camera;
  refused by the limits = notice without beacon). A notice is display only: it never grants anything (a defeated boss still has **no
  reward**). Duplicates by key (`NoticeRules.DEDUPE_MILLIS`) are discarded on the client; history only on the
  client (`HISTORY_LIMIT`), cleared on logout. Cards in the top-left corner (hidden with F3 or with `noticeToasts`
  turned off in the config/Display; they stay in the Alerts section). Future systems (the mod's bosses, portals, events) call the
  `HoloNotices` API; a new category goes at the **end** of `NoticeKind` (the packet uses the ordinal).
- **Notification HUD V2 (Stage 4.14.1):** the same infrastructure as the notices: `HoloNotice` chooses the presentation
  (`NoticePresentation` card/window/both), style (`NoticeStyle`, new ones only at the **end**, the packet uses the ordinal),
  subtitle, duration (0.5–20 s), group and `modifiers`. The `client.holo.HoloCinematic` window = a GUI layer (never
  `Screen`, never captures the mouse); pure queue `NoticeQueue` + rules in `NoticeRules` (in the `SelfTest`). With the window turned off
  in the config it becomes a card; nothing in the game depends on the display preferences. Visual phenomena only through
  `client.holo.HoloPhenomena` (Stage 4.16.1, contract in `docs/HOLO_PHENOMENA.md`); the real gameplay effect is decided on the server.
- **Quest Engine (Stage 4.14.2):** server-authoritative in `QuestService`; the client only requests Accept/Abandon/Claim/
  Track/Untrack/Refresh. **State** conditions (`advancement`, `quest`, `in_dimension`) × **occurrence** conditions
  (`advancement_earned`, `entered_dimension`, `kill`, `finisher`, `boss_defeat`); `requires` takes state only. Indexed
  events (nothing per tick beyond the 5 s sweep of the online players' registry). `finisher` counts only
  `FinisherSessionEvent.Completed` with `SUCCESS` and a confirmed death; the vanilla death of the execution counts only for `kill`.
  Objectives progress only on active quests, not before discovery (the revealing event does not count). Claiming writes `claimed` before delivering;
  a reward never runs a command. A hidden quest never goes to the client (a `hint` clue without id). Quest ids = the file
  path (stable); ids without a definition stay in the registry; changed objectives migrate without being erased. A new quest/objective/
  condition/reward = **data** or a registered type, never a quest subclass. Do not implement portals,
  invasions or shared progression without a request (roadmap 13–16; the Time Warp came in 4.15). An advancement without display
  counts through `AdvancementProgressEvent` (NeoForge 21.1 only fires `AdvancementEarnEvent` with display).
- **Bounty hunt (Stage 4.11):** server-authoritative in `BountyService`. Reward = the whole main-hand stack of
  the payer, held on the board (no currency/economy); paid to the hunter who **accepted** the contract when they
  kill the target (including through the real execution of a player × player finisher, `SUCCESS`; totem/`FAILED` and
  cancellation never pay, `BountyRules.finisherClaims`; the contract leaves the board on the first payment); returned to the payer on cancellation (only with no hunters) or
  on expiry (1/3/7 in-game days, checked every 5 s; offline = on the next login). Limits in `BountyRules`. The board
  goes to each player on login, when it changes and when the tab asks (every 5 s with the tab in front, a limit of 40 ticks per
  player); tracking is only a rounded distance + eight compass winds for whoever accepted, never the exact position. The
  "Post bounty" tab requires a second click (it takes the items from the hand).
- **Screens** extend `client.ui.RespectScreen` and use the `client.ui` widgets (own textures, no vanilla blur).
  Text never overflows the column/panel: wrap or shorten it with `Ui.wrap`/`Ui.fit` and offer the tooltip with the full text
  (Stage 4.7.2). Check GUI 2, GUI 3 and the smallest GUI (320×240).
- **Player-facing text in English** (Stage 4.6) through `Component`/lang: `en_us.json` is the complete file. Stage
  4.14 (owner's request) created `pt_br.json` **with the new keys only** (V2 notices, quests, Quests section); the rest
  falls back to English. New keys from 4.14 on: `en_us` always, `pt_br` when the request includes it. Command/chat messages also in English. Documentation
  (README, `docs/`, kit READMEs, handoffs, CHANGELOG) is written in English only. Code, comments and internal ids stay as they are.
- **Mobs:** resources `geo/entity/<name>.geo.json`, `animations/entity/<name>.animation.json`,
  `textures/entity/<name>.png`; GeckoLib only animates, damage/targeting/AI on the server. Register in `ModEntities` + attributes,
  renderer in `client.render` registered in `RespectCraftClient`.
- **Anomalous expansion (Stage 4.15.6):** Time Warp native blocks/items `respectcraft:anomalous_*` (package
  `anomalous`: `AnomalousBlocks`, `AnomalousItems`, `AnomalousFluids` (its own water in the `minecraft:water` tag),
  `AnomalousMaterials` (tiers/armor), `AnomalousBlockTypes` (what vanilla ties to vanilla blocks), `AnomalousPalette`
  (vanilla → Anomalous; buildings and the `respectcraft:anomalous_palette` processor for future `.nbt` files)). **Textures do not go
  in the jar:** `client.anomalous.AnomalousTexturePack` (mandatory built-in pack, at the bottom) generates each PNG on the fly from
  the Programmer Art of the player's installation (otherwise vanilla) with `AnomalousPaint` (the math from the owner's script + 10%
  desaturation, applied once); the map is the owner's `assets/respectcraft/anomalous/asset-manifest.json`. Never commit the
  generated PNGs nor turn Programmer Art on for the whole game. Blockstates, models, loot, recipes, tags, fuels,
  worldgen features and the language file are **generated** by `tools/anomalous/make_content.py` from the vanilla 1.21.1 data
  (`--check` in CI; do not edit the files listed in `tools/anomalous/generated.json` by hand). Progression: wood=stone,
  stone=iron, iron=diamond, diamond=netherite (gold/netherite/armor through `progression-spec.json`); never touch the
  vanilla equipment. **Watch:** `respectcraft:anomalous_pocket_watch` (GeckoLib, owner's assets unchanged; recipe
  in the Overworld: clock + 4 amethysts) replaces the vanilla clock for travel and recovery; animations by server
  trigger (`activate` = open → temporal_error ~1.36x, `close`), effects only in `dimension.timewarp.TimeWarpFx`.
  `/respectcraft warp anomalous` checks loot/recipes/extraction/attributes (smoke test). Handoff 4.15.6.
- **Time Warp (Stage 4.15):** `respectcraft:time_warp` (type, generator and `noise_settings` with the same id), a dimension
  **separate** from the Inverted Realm (do not reuse its blocks, sky, geometry or travel). Ocean world (≈90–91%
  water on seeds 1/42/20111118 since 4.15.6; sea up to y 63, `sea_level` 64), 2D islands (noise `time_warp_islands` +
  `time_warp_islets`, no floating islands) made of **Anomalous** blocks (see above). Mobs do not spawn (solitude). Structures `respectcraft:time_warp_house` (a
  wood/cobblestone/earth-shelter house, sometimes with a farm plot and a dock) and `respectcraft:time_warp_settlement` (common area, 3–6
  houses, an unfinished build, paths, farm plots, docks) — type `respectcraft:time_warp_dwelling`, pieces
  `time_warp_building`/`time_warp_path` (ids in the chunks; new building types only at the **end** of `TimeWarpPiece.Kind`).
  Pieces use their own `seed` (identical in every chunk); **never** access `Level` during generation (e.g. a sign through the codec, not
  `setText`). No villagers/NPCs/entities. **Travel:** hold use with the **Anomalous Pocket Watch** (`chargeSeconds`, 60 ticks) in the
  Overworld ↔ Time Warp; the factor **only** through `DimensionType.getTeleportationScale` (coordinate_scale 3.33) applied once
  in `TimeWarp.enter/exit`; exit at the scaled position (never back to the entry point); border with a margin; arrival on
  land within a small radius, otherwise at the sea surface (head above water + water breathing 60 s), no platforms;
  cooldown stored (world clock); a boat is left behind; nothing created/consumed. Without the watch: standing still looking straight up at the sky for 15 s
  (land, water or boat) takes you to the **entry point** (no scaling). No sleeping and no respawn point in the Time
  Warp; Nether portals do not light there. **Exposure:** ticks in the Time Warp (alive, not spectator), stored in
  `persistentData["respectcraft_time_warp"]` (copied on death); outside it drops by `recoveryRate`/tick, online only; stages
  0–60–120–180 s (`stageSeconds`); it never kills. Rare occurrences driven by the server (individual: door/footsteps/fog/
  silence/messages; shared: a noise in a nearby building for everyone nearby); they never change blocks nor create
  entities. Notices only through `HoloNotices` (`NoticeKind.TIME_WARP`, existing styles + `SYSTEM_ERROR`; modifiers
  `time_warp`/`phenomenon:*`, drawn by the 4.16.1 Holographic UI Phenomena). Never an on-screen countdown. Quests: hidden
  advancements `respectcraft:time_warp/{entered,found_island,found_house,explored_settlement,lingered,returned}` (no display;
  `QuestService.onAdvancementProgress` hands them to the engine) and the secret `respectcraft:secret/echoes_of_an_old_world`. Do not
  implement Herobrine, a watcher creature, a boss, a chase, jumpscares, invasions or private instances without a request.
- **Inverted Realm (Stage 4.9, MVP):** `respectcraft:inverted_realm` (type, generator and `noise_settings` with the same id),
  single biome `respectcraft:twisted_wilds`. Purple sky = the biome's `sky_color` + `fixed_time` 12400 (eternal dusk) +
  `InvertedRealmEffects` (id = the type's `effects`). Terrain: 3D-noise ground with overhangs (y ≈ 60–115, sea at 60) and a
  band of floating islands (y 148–236, `InvertedRealm.ISLAND_FLOOR`). Access **only** through `/respectcraft realm
  enter|leave [players]` (permission 2; arrival on the lower ground, never on top of an island; with no dry ground within a radius of 48,
  a 3×3 platform) and `check [radius]` (used in the smoke test). **There is no portal** yet. The ground uses vanilla blocks
  (grass/mycelium tinted by the biome, purple terracotta, deepslate) until the Phase 1 art arrives; `twisted_log` is
  provisional (`twisted_wood` bark + `twisted_log_top` generated by `tools/inverted_realm/make_twisted_log_top.py`).
  Jellyfish (`agua_viva` Giant Jellyfish, `agua_viva_filhote` Baby Jellyfish) are passive and float (AMBIENT category in the biome): the clips
  `attack_beam` and `grab` exist but have **no** combat rule — do not invent one.
- **Theme:** the mod no longer has elections, politics, parties, terms of office, ballot boxes, economy or national symbols. Do not
  reintroduce them (not even from the Git history) without an explicit request.

## Persistent IDs and save compatibility (do not rename)

Valid since Stage 4.7.1, which switched the whole namespace to `respectcraft` and deliberately broke
compatibility with earlier worlds, saves and configs. From then on, these ids are stable again.

| Data | Where it lives |
|---|---|
| `respectcraft:character_profile`, `respectcraft:needs` (tombstone since 4.16.1), `respectcraft:need_effects` (consumables), `respectcraft:player_animation` | attachments (`ModAttachments`); Codec field names are also stable (incl. `birth_element`, `current_element`, `element_migration`; `birth_speciality`/`current_speciality` only read for migration; `birth_traits`, `hidratacao` and `energia` retired in 4.14.1 — ignored, do not reuse) |
| `respectcraft_character_appearance_v1`, `respectcraft_allow_mob_finishers_test`, `respectcraft_debug_fail_next_roll` | player `persistentData` |
| `respectcraft_boss_finisher_credit`, `respectcraft_boss_defeat_posted` | `persistentData` of boss entities (Stage 4.8) |
| `respectcraft_realm_return` | player `persistentData`: return point for `/respectcraft realm leave` (Stage 4.9) |
| `respectcraft_bounties` (fields `bounties`, `pending_returns` and those of the `Bounty` Codec) | Overworld SavedData (`data/respectcraft_bounties.dat`): open contracts and rewards to be returned (Stage 4.11) |
| ids of `BirthOrigin`, `Element` (`respectcraft:<id>`), `ElementRarity`, `CharacterAttribute`, `Skills` (`combate/...`), finishers and animations | stored in the character sheet/state |
| items, blocks (`twisted_*`), block entities `twisted_sign`/`twisted_hanging_sign`, `respectcraft:agua_viva`, `respectcraft:agua_viva_filhote` | registries |
| entities `respectcraft:dev_rig_mannequin_a`, `respectcraft:dev_rig_mannequin_b` (4.12 fixtures), `respectcraft:strawberry` + item `respectcraft:strawberry_spawn_egg` and the part names of the strawberry binding (4.13.1), family `respectcraft:fruit_humanoid_v1` (bone names and `animation.fruit_humanoid_v1.*` animations are part of the v1 contract) | registries / manifests (Stage 4.12); the `respectcraft:rig_visual` attachment is not saved |
| finishers `respectcraft:strawberry_crusher`, `fruit_punch`, `ground_smasher`, `shut_up`, `strawberry_blender`; sound `respectcraft:entity.strawberry.music` | catalog/animation state and `sounds.json` (Stage 4.13.3) |
| attachment `respectcraft:quests` (fields `version`, `quests`, and for each quest `state`, `progress`, `discovered_at`, `accepted_at`, `finished_at`, `cooldown_until`, `completions`, `tracked`, `signature`), quest ids (`respectcraft:journey/a_journey_begins`, `respectcraft:secret/a_fruitful_encounter`, `respectcraft:journey/beyond_the_unknown`) and their objective ids | player (Stage 4.14; `respectcraft:quest_requests` is not saved) |
| damage type `respectcraft:finisher_execution` (messages `death.attack.respectcraft.finisher_execution*`), entity tag `respectcraft:bosses` | data (Stage 4.10.1) |
| ids `respectcraft:experimental/*` (the pack's relics), pack id `respectcraft:experimental`, fields `design`, `showcase`, `icon_texture`, `animation`, `secondary_mask`, `tint_mode` of the definitions, anchors `left_waist`/`right_waist`/`face`/`float_left_shoulder`/`float_right_shoulder` (Stage 4.17) | data / saved copies |
| attachment `respectcraft:relics` (fields `storage`, `equipped`, `hidden`; Stage 4.18.0: `visibility`, `conflict`, `pending`, `format`), fields `equip`, `kind`, `material` of the definitions and the values of `RelicSlotCategory`/`RelicKind`/`ConflictMode`, ids `respectcraft:dev/materials/*`, Data Components `respectcraft:relic` (fields of the `RelicInstance` Codec; 4.18.1: `specializations`) and `respectcraft:relic_template`, item `respectcraft:relic`, loot function `respectcraft:roll_relic`, damage type `respectcraft:relic_resonance`, ids of relics/stats/skills/modes (`respectcraft:dev/*`) | registries / data / copies (Relic Framework); `respectcraft:relic_runtime` is not saved. Stage 4.18.1: fields `curve`, `step`, `table`, `xp_multiplier`, `gates`, `modifiers`, `specializations`, `visual_stages`, `cap_per_hour`, `per_target_cap`, `allow_spawner`, `allow_idle` of `progression`, `requires` of the skills, `attribute_scaling`/`numeric`/`rounding` of the stats, keys `xp_last:`/`xp_win:`/`xp_sum:`/`xp_hwin:`/`xp_hsum:` of `state`, attachment `respectcraft:relic_xp_guard` (4.18.1.1: entries `k`/`xp`/`t`), type `respectcraft:timed_buff`, tag `respectcraft:no_relic_xp`, pack `respectcraft:mastery_dev` and ids `respectcraft:dev/mastery/*` |
| items/blocks `respectcraft:anomalous_*` (incl. `anomalous_pocket_watch`), fluids `respectcraft:anomalous_water`/`flowing_anomalous_water`, fluid type `respectcraft:anomalous_water`, block entities `respectcraft:anomalous_chest|anomalous_bed|anomalous_sign`, armor materials `respectcraft:anomalous_*`, `Boat.Type` `respectcraft:anomalous_oak` (enum `RESPECTCRAFT_ANOMALOUS_OAK`), processor `respectcraft:anomalous_palette` | registries, chunks and inventories (Stage 4.15.6) |
| dimension `respectcraft:time_warp`, biomes `respectcraft:time_warp_ocean`/`time_warp_island`, structures `respectcraft:time_warp_house`/`time_warp_settlement`, structure type `respectcraft:time_warp_dwelling`, pieces `respectcraft:time_warp_building` (NBT `Kind`, `Seed`) and `respectcraft:time_warp_path`, advancements `respectcraft:time_warp/*`, quest `respectcraft:secret/echoes_of_an_old_world`, `persistentData["respectcraft_time_warp"]` (`exposure`, `stage`, `last_travel`, `last_event`, `entered_at`, `anchor`) | world folder, chunks and player (Stage 4.15); the `respectcraft:time_warp_session` attachment is not saved |
| block/item/block entity/menu `respectcraft:arcane_forge` (NBT `format`, `phase`, `phase_start`, `serial`; ordinal of `ForgePhase`), attachment `respectcraft:arcane_forge` (fields `serial`, `recent` and for each entry `digest`, `recipe`, `result`, `consumed`, `time`), recipe ids `respectcraft:dev/forge/*` and the recipes' fields | registries, chunks and player (Stage 4.18.2); the `respectcraft:arcane_forge_session` attachment is not saved |
| block/item/block entity/menu `respectcraft:dimension_rifter` (NBT `format`, `phase`, `phase_start`, `hold`, `serial`, `preview`; ordinal of `RifterPhase`), item `respectcraft:dimensional_key`, attachment `respectcraft:rifter_journal` (fields `format`, `entries`, `return_point`, `scans` and for each entry `discovered_at`, `unlocked_at`, `first_visit_at`, `last_visit_at`, `visits`, `favorite`, `note`), destination ids (`respectcraft:overworld`, `the_nether`, `inverted_realm`, `time_warp`, `dev/*`, `procedural/<code>`) and their codes | registries, chunks and player (Dimension Rifter Phase 1); the `respectcraft:rifter_session` attachment is not saved |
| level/dimension type `respectcraft:rift_experimental`, biome `respectcraft:rift_void`, generator/biome source codecs `respectcraft:rift`, SavedData `respectcraft_rift_profiles` (fields `format`, `profiles` (`profile`, `region`, `created`), `touched` and those of the `GenerationProfile` Codec: `version`, `seed`, `origin`, `archetype`, `materials`, `properties`, `biomes`, `blocks`, `provider`, `fingerprint`, `preset`), ids `respectcraft:rift/<RFT code>`, journal fields `resonances` and `coded_at` (format 2), material/archetype/family ids (`respectcraft:<id>`) stored in the profiles | world folder, chunks, SavedData and player (Dimension Rifter Phase 2) |
| dimension `respectcraft:inverted_realm`, biome `respectcraft:twisted_wilds`, `WoodType`/`BlockSetType` and `Boat.Type` `respectcraft:twisted` (enum `RESPECTCRAFT_TWISTED`) | world folder, chunks and boat NBT (Stage 4.9) |

- Retired origin id: add the alias in `profile.LegacyOriginIds` (read by the character sheet Codec and rewritten with the
  new id) and a case in the `SelfTest`. Never turn an invalid profile into "character not created".
- Removing a registered item/entity deletes those instances in old worlds: flag it in the PR and in the handoff.
- Retired in the Core Rebirth (Stage 4.14; do not reuse): items `penico`, `laxante_industrial`, `antidiarreico`,
  `cha_diuretico`, `afrodisiaco_misterioso`, `pilula_azul` (they vanish from saved worlds); skills
  `sobrevivencia/bexiga_de_aco` and `sobrevivencia/intestino_preso`; traits `heavy_loader`, `loadless`, `hung`,
  `tiny_dick`, `fertile`, `infertile`; Speciality ids (only as a rarity alias in `CoreRebirthMigration`);
  rarity `boner`; configs `respectcraft-needs-server.toml` and `respectcraft-speciality-server.toml`.
- Retired in Stage 4.14.1 (do not reuse): traits `high_endurance`, `limp`, `average` (field `birth_traits`);
  needs `hidratacao` and `energia`; `SkillEffect.Kind.NEED_RATE`.
- Retired in Stage 4.16.1 (do not reuse): need `humor` (Emotion), `SkillEffect.Kind.MOOD_BONUS`, packet
  `needs_sync`, bits 8–15 of the packed appearance value (hair/color), icons `carteira_trabalho`,
  `identidade_dinheiro`, `moeda_real`, `caveira`, `pix`, `montanha`, `tigrinho` (in the Git history).
- Retired in Stage 4.16.2 (do not reuse): skill `respectcraft:malandragem/labia` (refund on read),
  items/effects `agua_de_coco`, `cafezinho`, `guarana`, `pao_de_queijo`, `coxinha`, `brigadeiro` (registry aliases
  to bread, baked potato, cookie and glass bottle), icon `skilltree/cafezinho`.
- Retired in hotfix 0.5.7 (do not reuse): items/effects `cafe_extraforte`, `cha_calmante`, `energetico_do_tigrinho`
  (aliased to glass bottle; the Core consumables catalog is empty) and the `skilltree/` icons with Portuguese names
  (`amazonia`, `cafe_extraforte`, `chimarrao`, `estadio`, `favela`, `jumento`, `niobio`, `picanha`, `sertao`, `trevo`,
  `vacina`, `vira_lata`; `reliquia` became `relic`), replaced by the neutral icons.
- Retired in Stage 4.18.0 (do not reuse): `persistentData` key `respectcraft_special_defeats` (deleted on
  login), packet `respectcraft:defeat_count_sync`, font `respectcraft:defeat_icons`.
- Retired (do not reuse the ids): entity `respectcraft:leao_do_fim` and item `respectcraft:leao_do_fim_spawn_egg`
  (End Lion removed in Stage 4.9.1, owner's request; Lions and eggs in saved worlds vanish).
- Always recommend backing up worlds before updating.

## Blockbench and player animations

- Player `.bbmodel` projects in `model_sources/player/` (`respectcraft_animated_player`, `respectcraft_player_combat`,
  `respectcraft_combo_scene` — the latter only for tuning the scene timing).
- `tools/player_anim/export.py` generates the combat library (`assets/respectcraft/animations/player/
  respectcraft_player_combat.animation.json`, `PlayerAnimations.COMBAT_FILE`) and the `.bbmodel` files from
  `poses.py`/`clips.py`.
- `tools/player_anim/master.json` picks the source of truth: `gerador` (scripts) or `blockbench` (manual editing).
  Edited keyframes in Blockbench? Switch to `blockbench`. The exporter refuses to overwrite a file edited outside it
  (hash manifest); `--force` rewrites with a copy in `.backup/` and never with a `blockbench` master. Use
  `--dry-run`/`--check`/`--out`.
- GeckoLib 4.9.3 conventions: rotation with X and Y inverted, position with X inverted, order Z·Y·X. The `.bbmodel` keeps
  the Blockbench convention (`bbsync.flip`); `python3 tools/player_anim/bbsync.py` checks both (runs in CI).
- Step-by-step guide: `tools/player_anim/README.md`. Check against the real Blockbench: `tools/player_anim/blockbench/check.sh`.

## Build and tests

```bash
./gradlew build                          # compiles and packages (build/libs/respectcraft-<version>.jar)
bash .github/scripts/server-smoke-test.sh # dedicated server: vanilla zombies, /respectcraft selftest, catalogs (new world in run/smoke_worlds/, never run/world)
python3 tools/player_anim/bbsync.py      # .bbmodel x .animation.json
python3 tools/player_anim/test_export.py # exporter protection
python3 tools/fx/check_shaders.py        # fx shaders assembled the way Rimulib does + glslangValidator (runs in CI)
python3 tools/holo/make_sigils.py --check # K menu sprites (sigils, rune ring) up to date
python3 tools/holo/make_icons.py --check  # neutral section/skill icons up to date
python3 tools/rigkit/test_rigkit.py      # rig validator, template and generator up to date (runs in CI)
python3 tools/rigkit/validate_rig.py --repo  # the repository's families and bindings
python3 tools/scenekit/strawberry_finishers.py --check  # clips of the 5 strawberry scenes == split of the source (CI)
python3 tools/scenekit/test_scenekit.py     # scene authoring kit: composition, splitting, protection (runs in CI)
python3 tools/scenekit/make_templates.py --check  # templates, examples and test scene clips up to date
python3 tools/relic/make_relic_assets.py --check  # development relic assets up to date (needs Pillow)
python3 tools/relic/import_pack.py relic_packs/experimental --check  # experimental relic pack up to date (CI)
python3 tools/arcane/import_kit.py --check        # Arcane UI: kit textures and catalog up to date (needs Pillow; runs in CI)
python3 tools/rifter/import_assets.py --check     # Dimension Rifter: model, animations and GUI kit copied from the sources (runs in CI)
python3 tools/forge/make_placeholder_assets.py --check  # Arcane Forge: placeholder model/animations/textures and anchors (runs in CI)
# Rifter Phase 2 on the server: /respectcraft rifter resonance catalog|profiles|preview <seed> [item*qty]|probe <seed> [item*qty] (generates 6 columns and compares; used in the smoke test)
python3 tools/anomalous/make_content.py --check   # Anomalous data (models, loot, recipes, tags, worldgen) up to date (runs in CI)
bash tools/anomalous/check_paint.sh <local pack>  # texture generator x PNGs from the owner's script (local only, PNGs outside git)
# Time Warp on the server: /respectcraft warp survey [radius] [seed] (water/islands), census [radius] [seed] (structures),
# check (arrival and strange blocks), status/exposure/happen <player> (exposure and atmosphere), enter|leave (admin)
bash tools/scenekit/blockbench/check_scene.sh # templates in the real Blockbench web (CI job; needs github.com)
./gradlew runClient                      # development client
./gradlew runServer                      # dedicated server (accepts commands on the console)
```

- There is no JUnit. A new pure rule goes into `selftest.SelfTest` (it shows up as `RespectCraft self-test: OK` in the smoke test).
- CI (`.github/workflows/build.yml`) runs `bbsync.py`, the rig and scene kits, `./gradlew build`, the smoke
  test and (job `scenekit-blockbench`) the templates in the real Blockbench; it publishes the ZIPs of both kits.
- Test with real clients (`tools/visual-test/helpers.sh`, Xvfb) only when the change affects rendering, screens or
  multiplayer sync; one representative scenario is enough. Do not repeat the validation of earlier stages nor run
  clients for documentation-only changes.
- In cloud sessions `maven.neoforged.net` or Mojang may be blocked; in that case validate through GitHub CI.
- Never claim you built or tested without having run the command.

## GitHub and deliveries (repository owner's policy)

1. Work on your own branch (in cloud sessions, the designated branch; if its previous PR has already been merged,
   start over from the updated `main`). Commits organized by topic.
2. Run the relevant tests and fix errors before the PR.
3. Open the PR against `main` and wait for the **Build** workflow (build + smoke test).
4. With green CI and no conflicts, merge it (merge commit) — the owner authorized automatic merging. Confirm the merge
   and report the PR, the merge commit and a summary.
5. Never merge with red/pending CI, nor bypass protections (force-push to `main`, disabling checks,
   skipping tests). If blocked, explain why.
6. **Release:** the **Release** workflow publishes when `mod_version` changes on `main` (title, notes and pre-release in
   `.github/release-*.txt|md`). Only change `mod_version` when a release is requested. Do not alter published tags/releases.

## Additional documentation

- `README.md` — overview, installation and usage. `AGENTS.md` — summary for agents. [`docs/README.md`](docs/README.md) —
  documentation index in reading order (getting started, system guides, command reference, plans, history).
- Stage handoffs: new ones are written in English in `docs/handoffs/`. Earlier ones are archived unchanged, in
  Portuguese, in [`docs/archive/pt/handoffs/`](docs/archive/pt/handoffs/); [`docs/history.md`](docs/history.md) gives the
  English summary of every stage with a link to its record. **Open only the handoff for the system the task touches** (never all of them): rig/Body Layers → Stage 2; screens,
  creator, roulette, skills, needs, finishers → Stages 3/3.1; animations and Blockbench → Stages 4/4.1;
  defeat counter → 4.2; Specialities → 4.7 (historical); Core Rebirth, Elements and migration → 4.14
  (`HANDOFF_STAGE4_14_CORE_REBIRTH.md`); removal of Birth Traits/Hydration/Energy and the addon extraction guide →
  4.14.1 (`HANDOFF_STAGE4_14_1_FINAL_CLEANUP.md`); finishers with multiple rigs, Rimulib and boss rewards
  (preparation) → 4.8; legacy, saves and retired ids → 4.4; RespectCraft brand and roulette
  protocol → 4.5; clean creator, birth traits and inactive Hydration/Energy → 4.5 revised; traits by body
  (universal × male-only) and English texts → 4.6; technical rebrand (mod id/package/commands/configs) and roulette
  wheel with server-side odds → 4.7.1; structured roulette error and `requestId` → 4.8.2; text layout of the Hub and the Body & Status panel → 4.7.2; holographic
  K-key menu (projection, click, Rimulib UiApi/FxApi) → 4.8.1; audit and plan for the in-world menu → 4.8.3; K menu in the world
  (anchor, position, in-world pass, K/Recall) → 4.8.4-A; click, drag, wheel, tooltips, input owner and cursor mode
  in the world → 4.8.4-B; creator and roulette as holographic windows, first-character flow, Skin/Face removed →
  4.8.4-C; roulette wheel visuals (prize wheel) → `HANDOFF_ROULETTE_PRIZE_WHEEL.md`; Inverted Realm dimension (purple
  sky, terrain, `/respectcraft realm`), Twisted Wood and jellyfish → 4.9 (`HANDOFF_STAGE4_9_PURPLE_DIMENSION_MVP.md`);
  removal of the End Lion → 4.9.1; finisher effects in Calamidade_Awakening (`fx` bridge, shaders, GeckoLib
  hook, dependency) → 4.10 (`HANDOFF_STAGE4_10_FINISHER_FX_CALAMIDADE.md`); real executions, boss rule,
  exclusive finishers and unlock plan → 4.10.1 (`HANDOFF_STAGE4_10_1_TRUE_EXECUTIONS.md`); multiplayer
  validation with two real clients (PvP, teams, totem, mob × player, exits, server stopping) → 4.10.2
  (`HANDOFF_STAGE4_10_2_MULTIPLAYER_VALIDATION.md`); automatic holographic notices, beacons in Calamidade, the
  Alerts/Bounty Hunt sections and bounty hunting → 4.11 (`HANDOFF_STAGE4_11_NOTICES_BOUNTIES.md`); Finisher lifecycle
  (counter only with `SUCCESS`, `/kill` during the scene) and registration of custom bosses → 4.11
  (`HANDOFF_STAGE4_11_FINISHER_CONSOLIDATION_BOSSES.md`); Custom Rig Framework, family `fruit_humanoid_v1`, Blockbench
  kit, validator and mannequins → 4.12 (`HANDOFF_STAGE4_12_CUSTOM_RIG_FRAMEWORK.md`); integration of external
  assets and the strawberry → 4.13.1 (`HANDOFF_STAGE4_13_1_STRAWBERRY.md`); joint authoring of finishers (scene kit,
  templates, splitting) → 4.13.2 (`HANDOFF_STAGE4_13_2_FINISHER_SCENE_KIT.md`); arcane visuals of the K menu → 4.15
  (`HANDOFF_STAGE4_15_ARCANE_INTERFACE.md`); per-section silhouettes, sigils and scrolling down to the Bounty Hunt → 4.15.1
  (`HANDOFF_STAGE4_15_1_ARCANE_REDESIGN.md`); removal of Emotion/hair/inventory panel, neutral icons and the
  Body & Status panel → 4.16.1 (`HANDOFF_STAGE4_16_1_LEGACY_CLEANUP_STATUS.md`); skill scaling by attributes,
  removal of Lábia and the six consumables → 4.16.2 (`HANDOFF_STAGE4_16_2_ATTRIBUTE_SCALING.md`, guide
  `docs/ATTRIBUTE_SCALING_GUIDE.md`); gameplay strawberry (spawn, AI, XP,
  music), selection policy and the strawberry's finishers → 4.13.3 (`HANDOFF_STAGE4_13_3_STRAWBERRY_GAMEPLAY.md`); quests,
  Notification HUD V2, Quests section and tracker → 4.14 (`HANDOFF_STAGE4_14_QUEST_ENGINE.md`; format `docs/QUESTS.md`);
  Time Warp dimension (ocean worldgen, houses/settlements, fog, 3.33:1 watch, exposure, atmosphere, secret
  quest) → 4.15 (`HANDOFF_STAGE4_15_TIME_WARP.md`); Anomalous blocks/items/armor, textures generated from the installation,
  islands at ~90% sea and the Anomalous Pocket Watch → 4.15.6 (`HANDOFF_STAGE4_15_6_ANOMALOUS.md`); relics (per-copy
  RNG, three slots, on-body visuals) → Relic Framework (`HANDOFF_STAGE4_14_RELIC_FRAMEWORK.md`, guide
  `docs/RELIC_DEVELOPMENT_GUIDE.md`); consolidation of PRs #55–#59, animated relic inventory, relic
  packs and the Experimental Relic Collection → 4.17 (`HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md`); Arcane UI (pixel
  art kit, themes, components, rebuilt Relics section, search) → 4.17.1 (`HANDOFF_STAGE4_17_1_ARCANE_UI.md`, guide
  `docs/ARCANE_UI_GUIDE.md`); eight slots (3 primary + 5 secondary), exclusive collection, material classification,
  visibility and removal of the defeat counter → 4.18.0 (`HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`); mastery, XP sources,
anti-farm, skill unlocking, specialization, relic scaling (owner `RELIC`), visual stages and Forge
contracts → 4.18.1 (`HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md`); onboarding kit,
  Arcane Mirror creator, Arcane Ritual of Origin roulette (wheel unchanged), elemental sanctuary and visual profiles of the
  Elements → visual milestone after 4.18.0 (`HANDOFF_VISUAL_ARCANE_ONBOARDING.md`).
- Arcane Forge (physical workbench, recipes, deterministic preview, transaction, journal, placeholder phases/anchors) →
  `docs/archive/pt/handoffs/HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`.
- Dimension Rifter (workbench, its own screen, destinations, codes, requirements, journal, travel, WorldForge/Calamidade limits)
  → `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1.md`; Material Resonance, generation profiles, `RFT` codes, experimental
  generator → `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2.md`; destination isolation, regions/quarantine, terrain
  algorithm version, v2 resolver and measurements → `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`, guide `docs/DIMENSION_RIFTER.md`, Phases 1–7 roadmap
  `docs/DIMENSION_RIFTER_ROADMAP.md`.
- **Roadmap** (future features, record only — do not implement without a request): [`docs/ROADMAP.md`](docs/ROADMAP.md).
  Relic evolution (Stages 4.18.0–4.18.4, owner's decisions and entry points): [`docs/RELIC_EVOLUTION_ROADMAP.md`](docs/RELIC_EVOLUTION_ROADMAP.md).
- The handoffs are historical: when they contradict this file or the code, the code and this file prevail.
