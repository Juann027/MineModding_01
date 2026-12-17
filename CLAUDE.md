# CLAUDE.md — RespectCraft

RPG de humor para **Minecraft Java 1.21.1 / NeoForge 21.1.x / Java 21**: criador de personagem, roleta de
nascimento de **Elements** (Etapa 4.14, Core Rebirth), habilidades, painel Body & Status e consumíveis, rig GeckoLib do jogador com animações sincronizadas,
finalizações cinematográficas que **executam** o alvo de verdade (Etapa 4.10.1; efeitos visuais pelo motor
**Calamidade_Awakening**, Etapa 4.10), infraestrutura de chefes personalizados (Etapa 4.11),
avisos holográficos automáticos e caça a recompensa entre jogadores (Etapa 4.11), o Custom Rig Framework com o kit
Blockbench (Etapa 4.12), o Finisher Scene Authoring Kit (Etapa 4.13.2), o morango de gameplay com cinco
finalizações exclusivas e música própria (Etapa 4.13.3), o **Quest Engine** com a Notification HUD V2 e a seção Quests
(Etapa 4.14), o **Relic Framework** (relíquias com RNG por cópia, 3 primárias + 5 secundárias equipadas (Etapa 4.18.0), acervo exclusivo, visual físico no corpo; Etapa 4.17:
inventário animado na seção Relics do menu K e o pacote desligável **Experimental Relic Collection**),
a **Dimension Rifter** (bancada 1×2 com tela própria, destinos em dados, códigos, diário e viagem segura; Dimension Rifter
Phase 1), (Etapa 4.9, MVP) a dimensão **Inverted Realm**
(céu roxo, Madeira Retorcida, agua-vivas) e (Etapa 4.15) a dimensão **Time Warp** (oceano antigo sob neblina densa,
ilhas raras com casas abandonadas, viagem pelo relógio em escala 3,33:1, exposição e atmosfera). Versão atual: `0.6.0` — Dimensional Awakening (`gradle.properties`).

**Core Rebirth (Etapa 4.14):** o RespectCraft é um RPG **sem conteúdo adulto**. Coom, Bexiga, Intestino, penico e os
consumíveis ligados a eles, as Specialities de fetiche, os traços adultos e os ícones 🍆💦 saíram do Core (código
preservado no histórico do Git, commit `b05530f`). Na Etapa 4.14.1 saíram também **todos** os Birth Traits (High
Endurance, Limp/Short of Breath, Perfectly Average), a elegibilidade por corpo e Hidratação/Energia (código no
histórico, commit `581dff9`). Na Etapa 4.16.1 saíram a **Emoção**, a seleção de **cabelo** e o painel ao lado do
inventário (guia: `docs/handoffs/HANDOFF_STAGE4_16_1_LEGACY_CLEANUP_STATUS.md`). Conteúdo adulto será um **addon opcional separado** que depende do Core (nunca o
contrário): o Core não guarda nada adulto oculto ou desativado — não reintroduza nada disso no Core. Guia de extração
e pontos de integração: `docs/handoffs/HANDOFF_STAGE4_14_1_FINAL_CLEANUP.md`.

**Nome: RespectCraft**, público e interno (Etapa 4.7.1): mod id `respectcraft`, pacote `com.respectcraft`, classes
`RespectCraft*`, namespace de recursos `respectcraft`, comando `/respectcraft`, configs `respectcraft-*-server.toml` e
jar `respectcraft-<versão>.jar`. O nome antigo do projeto só aparece em handoffs históricos e no histórico do Git; não o
reintroduza em código, recursos, comandos, configs ou documentos ativos (nem como alias). Mundos criados antes da
Etapa 4.7.1 não são compatíveis (decisão do dono).

Leia este arquivo, o `README.md` e só os arquivos do pedido. Handoffs ficam em `docs/handoffs/` (consulte só os do
sistema em que vai mexer; veja o fim deste arquivo).

## Identidade e stack

| Item | Valor |
|---|---|
| Nome público / mod id / pacote | RespectCraft / `respectcraft` (`RespectCraft.MOD_ID`, `RespectCraft.id("caminho")`) / `com.respectcraft` |
| Minecraft / NeoForge | 1.21.1 / 21.1.265 (ModDevGradle, Parchment 2024.11.17), Gradle wrapper 9.2.1 |
| Java | 21 (toolchain no `build.gradle`) |
| GeckoLib | **4.9.3** (`software.bernie.geckolib:geckolib-neoforge-1.21.1`, Cloudsmith) — cliente e servidor. Não use a 5. |
| SmartBrainLib | 1.16.11 (`net.tslat.smartbrainlib:SmartBrainLib-neoforge-1.21.1`, Cloudsmith) — cliente e servidor. Sem uso no código desde a remoção do Leão do Fim (4.9.1); continua declarada até o dono decidir |
| Rimulib | **1.3.0** NeoForge (Etapa 4.8; sem Maven público: `curse.maven:rimulib-1753907:9676532` pelo CurseMaven) — cliente e servidor, não embutido. Conectado em `RespectCraft.RIMULIB`. Só `cyou.rimuru.rimulib.mc1211.api` no código comum; `...mc1211.client.api` (ex.: `FxApi`) só em `client` |
| Calamidade_Awakening | **0.16.9** (Etapa 4.10, obrigatório; aceita `[0.16.9,0.17.0)`: a API `api.v1` da 0.16.9 é a da 0.15 + adições (nada removido, conferido com `javap`), compila sem mudança de código; NeoForge 21.1.265 e RimuLib 1.3.0 atendem ao que ela pede; `calamidade_fx.glsl` idêntico ao da 0.16.9, versão 3; a 0.16.9 não tem release: `calamidade_url` aponta o jar do `dist/` da branch dela, fixado pelo commit). Sem Maven: a tarefa `baixarCalamidade` baixa o jar do release do GitHub para `libs/` (fora do git) e confere o SHA-256 (`gradle.properties`); `compileOnly` + `runtimeOnly`, nunca embutido. A RimuLib dele é a do CurseMaven acima (não baixe de novo). Servidor e clientes na **mesma versão**. Só `dev.calamidade_awakening.api.v1` no código comum; `api.v1.client` (`AddonLayers`) só em `client` |
| UI Lib / Architectury | **Não são dependências.** As telas usam o framework próprio `client.ui`. Não reintroduza. |

- Versões em `gradle.properties`; `neoforge.mods.toml` é gerado de `src/main/templates/`.
- Só APIs do NeoForge **21.1** (nada de Forge 1.20.x, Fabric ou NeoForge 21.2+: `RegisterClientPayloadHandlersEvent`,
  sync automático de attachments, `SavedDataType` etc.). Confira a assinatura 1.21.1.
- Nunca copie classes das bibliotecas para dentro do mod. Sem dependências novas sem pedido explícito.

## Arquitetura (pacotes)

| Pacote | O que é |
|---|---|
| `RespectCraft`, `registry` | Entrada comum: `ModItems`, `ModEntities`, `ModAttachments`, `ModSounds`, `ModCreativeTabs`; config SERVER `respectcraft-element-server.toml` (em `profile.ElementConfig`). |
| `client` | Tudo que importa `net.minecraft.client.*`. Entrada `client.RespectCraftClient` (`@Mod(dist = CLIENT)`). |
| `client.playergeo` | **Rig GeckoLib do jogador.** `PlayerRigLayer` é a primeira camada do `PlayerRenderer` vanilla: lê a pose vanilla, desenha o rig e devolve a pose ao `PlayerModel` (armadura, itens e camadas acompanham). F8 = modo de teste, F9 = aceno. |
| `client.bodylayer` | **Body Layers**: busto, cabelo, pele, rosto e acessórios como `BodyLayerDefinition` em `BodyLayers`. |
| `animation` | **Animation Manager.** Animações são dados (`PlayerAnimations`, `PlayerAnimationDef`, `AnimationSequence`); `PlayerAnimationService` é o único que inicia/para; estado sincronizado `PlayerAnimationState` (attachment). Comando `/respectcraft anim`. |
| `finisher`, `testgame`, `client.cinematic` | **Finisher Engine**: `Finishers` (dados), `FinisherTestMechanic` (sessão no servidor), `CameraTrack` + `CinematicCamera` (câmera dos participantes). Vários rigs (Etapa 4.8): `FinisherParticipants` (tipo, interação, clip por participante), `EntityFinisherClip` (clip no rig GeckoLib do mob), `FinisherSessionEvent`, `BossDefeats`/`BossDefeatEvent` (só preparação). O contador de derrotas e a plaqueta saíram na Etapa 4.18.0 (addon futuro conta pelo `FinisherSessionEvent.Completed`). Execuções reais (Etapa 4.10.1): `FinisherTargeting` (quem cada finalização pode executar; chefes só pela exclusiva) e `FinisherExecution` (golpe final = dano comum `respectcraft:finisher_execution`, resultado `SUCCESS`/`CANCELLED`/`FAILED`). Política de seleção por categoria de vítima `FinisherSelection` e pools de NPC `FruitFinishers` (Etapa 4.13.3). Comandos `/respectcraft test` (e `/stopitstopnow`), `/respectcraft finishers <alvo>` (elegibilidade). |
| `fx`, `client.fx` | **Ponte com o Calamidade_Awakening** (Etapa 4.10). `FinisherFx` é o **único dono** dos efeitos de finalização (registro no construtor do mod, HERO da cena, golpes/quedas nos marcadores, fim/abort); dados em `FinisherFxDef` (campo opcional `FinisherDef.fx()`), regras puras em `FinisherFxRules` (no `SelfTest`). Gancho de mobs `GeoFxKeyframes` (keyframe `calamidade:<efeito>`, lido no servidor). Passes de pós e shaders só em `client.fx.FinisherFxClient` + `assets/respectcraft/shaders/fx/finisher_*.fsh` (com a cópia de `calamidade_fx.glsl`). |
| `character`, `client.character` | **Character Creator** (primeira vez na tecla K): aparência (`CharacterAppearance`, `CharacterAppearanceService`), só Body (cabelo saiu na Etapa 4.16.1; bits antigos de cabelo no valor empacotado são ignorados); rascunho sem desenho `AppearanceDraft`. |
| `client.holo`, `ui` | **Menu holográfico da tecla K** (Etapas 4.8.1, 4.8.4-A, 4.8.4-B e 4.8.4-C). Criador e roleta são **janelas** do mesmo arco (`HoloPopup`: `CreatorView`, `RouletteView`); roleta sem desenho em `ui.RouletteMachine` (pura, no `SelfTest`) + `client.roulette.RouletteSession`; desenho da roda só em `client.roulette.PrizeWheel` (janela e tela de reserva). Núcleo `HoloMenu` (arco das seções Overview, Character, Body & Status, Element, Skills, superfícies por painel, passada 3D `Holo3D`, `press` comum de clique) com duas cascas: **`HoloWorld`** (padrão: placas paradas no mundo, `RenderFrameEvent.Pre` + `RenderLevelStageEvent` AFTER_LEVEL, K/Recall, posição sem paredes `ui.HoloPlacement`, mira/clique/arrasto/roda/dica) e `HoloCharacterScreen` (tela da 4.8.1, reserva temporária `mode = "SCREEN"`). Entrada no mundo: **`HoloWorldInput`** (dono por aperto com `ui.HoloInputArbiter`, modo cursor). Geometria pura em `ui.HoloGeometry` (no `SelfTest`); config de cliente `respectcraft-holomenu-client.toml`. **Tema arcano (Etapas 4.15/4.15.1):** paleta, símbolos e identidade das seções (`HoloStyle.Theme`) só em `HoloStyle`, componentes (corpo, cartão, lâmina, gema, cristal, medalhão, sprite) só em `HoloCanvas`, silhuetas puras em `ui.HoloSilhouette` (no `SelfTest`). |
| `profile`, `client.roulette` | **Ficha** (`CharacterProfile`, `ProfileService`), **roleta de nascimento** (`BirthRoulette`, `BirthOrigin`, `LegacyOriginIds`), **Elements** (`Element`, registro `Elements`, `ElementCatalog`, `ElementRarity`, `ElementOdds`, `ElementRoll`, `ElementConfig`) e a migração do Core Rebirth (`CoreRebirthMigration`). |
| `skill` | **Skill Trees**: 3 abas (`SkillBranch`), 15 habilidades convencionais em código (`Skills`; Lábia saiu na 4.16.2), árvores elementais (`ElementalSkills`, exemplos experimentais de escala em `FireScaling`), compra e modificadores em `SkillService`; a árvore é a seção Skills do menu K (`client.holo.SkillsView`). |
| `scaling` | **Attribute Scaling Framework** (Etapa 4.16.2): propriedades escalaveis por atributo (`ScalableProperty`, `ScalingTerm`, `ScalingFormula`/`ScalingFormulas`, `ScalingInput`, condições `ScalingCondition`/`ScalingConditions`), donos em `ScalingRegistry` (SKILL/PASSIVE/ACTIVE/FINISHER), avaliação pura `ScalingEvaluator` + `ScalingCache`, snapshot de ativação `ScalingSnapshot`, textos `ScalingText`, ids `SkillProperties`. Guia: `docs/ATTRIBUTE_SCALING_GUIDE.md`. |
| `consumable` | **Consumíveis** (`ConsumableEffects`/`ConsumableEffect`, `ConsumableService`, `ConsumableItem`, attachment `ActiveConsumableEffects`). O antigo pacote `needs` (Emoção) e o `client.hud` (orbe, painel do inventário) saíram na Etapa 4.16.1. |
| `status` | **Body & Status** (Etapa 4.16.1): linhas de status (`StatusEntry`, `StatusCategory`) de provedores (`StatusProviders`, núcleo em `CoreStatusProviders`; addons `StatusProviders.register`), precedência imunidade > absorção > resistência por tipo de dano (`StatusRules`, no `SelfTest`). Desenho na seção Body & Status do menu K (`client.holo.BodyView`) e `/respectcraft status`. |
| `network` | Payloads (`GameplayNetworking`, `TestGameNetworking`) e caches de cliente. |
| `entity`, `client.render`, `command` | Mobs **agua-vivas** (`AguaVivaEntity`, Etapa 4.9) e renderers. O Leão do Fim foi removido na Etapa 4.9.1 (não o reintroduza). `RespectCraftCommands` = árvore única `/respectcraft` (inclui os ramos `anim`, `test` e `realm`). |
| `dimension`, `client.dimension` | **Inverted Realm** (Etapa 4.9, MVP): dimensão, bioma e features são **dados** (`data/respectcraft/dimension*`, `worldgen/...`); `InvertedRealm` (chave, viagem de teste, chão seguro) e `InvertedRealmCommands` (`/respectcraft realm`); céu/neblina/luz em `client.dimension.InvertedRealmEffects`. |
| `dimension.timewarp`, `client.dimension` | **Time Warp** (Etapa 4.15), independente do Inverted Realm. Dimensão, biomas (`time_warp_ocean`, `time_warp_island`), ruído (`worldgen/noise/time_warp_*`, `density_function/time_warp/*`), estruturas e loot são **dados**. Código: `TimeWarp` (chaves, estado salvo, viagem segura, regras da dimensão), `TimeWarpTravel` (relógio, recuperação sem relógio), `TimeWarpExposure` (exposição, estágios, acontecimentos, avisos), regras puras `TimeWarpRules` (no `SelfTest`), `TimeWarpConfig` (`respectcraft-timewarp-server.toml`), estrutura `TimeWarpStructure` + peças `TimeWarpPiece`/`TimeWarpPathPiece` (registro `TimeWarpStructures`), `/respectcraft warp` (`TimeWarpCommands`). Rede `network.TimeWarpNetworking`; cliente `client.dimension.TimeWarpEffects` (céu/nuvens/luz) e `TimeWarpClient` (neblina, pistas de som, silêncio, `respectcraft-timewarp-client.toml`). |
| `block.wood`, `registry.ModBlocks` | **Madeira Retorcida** (Etapa 4.9, do pacote "O Avesso — Fase 2, Etapa A"): blocos em `ModBlocks`, itens em `ModItems`, placas/bancada em `TwistedFurniture`, barco por `enumextensions.json`; placas no cliente em `client.render.TwistedWoodRenderers`. |
| `boss` | **Chefes personalizados** (Etapa 4.11): `Bosses` (registro em código, **vazio**), `BossProfile` (tipo, exclusivas, condições), `BossCondition` (`HealthBelow`, `RequiresSkill`, `RequiresProgress`), `BossExecutionCheckEvent` (só recusa). Avaliado em `FinisherTestMechanic.eligibility` antes da cena. |
| `notice`, `client.holo.HoloToasts` | **Avisos holográficos automáticos** (Etapa 4.11). `HoloNotices` é o **único** caminho de um aviso (audiência, `HoloNoticeEvent` cancelável, pacote, farol); dados `HoloNotice` (`NoticeKind`, `NoticeSeverity`), regras puras `NoticeRules` (no `SelfTest`); faróis no Calamidade em `NoticeFx` (único dono). Fontes de hoje: chefe que aparece, chefe derrotado, portal do Nether aceso, chegada ao Inverted Realm, caça a recompensa; API pronta para chefes/portais/eventos futuros (`bossAppeared`, `portalOpened`, `worldEvent`). Cliente: `network.NoticeClientCache` (fila + histórico), cartões na tela `HoloToasts`, seção Alerts `client.holo.NoticesView`. Comando `/respectcraft notice`. |
| `quest`, `client.holo.QuestsView` | **Quest Engine** (Etapa 4.14.2–4.14.4). Missões = dados de datapack `data/<ns>/quest/*.json` (formato em `docs/QUESTS.md`), carregadas por `QuestRegistry` → `QuestCatalog` (índice por gatilho). Motor **puro** `QuestEngine` (no `SelfTest` via `QuestSelfTest`); `QuestService` é o **único dono** do progresso (`QuestLog`/`QuestProgress`, attachment `respectcraft:quests`). Tipos extensíveis: `QuestCondition.register`, `QuestObjective.register`; recompensas `QuestReward`. Rede individual `network.QuestNetworking` + `QuestClientCache`; seção 08 Quests e `client.holo.QuestTrackerHud`; comando `/respectcraft quest`. |
| `bounty` | **Caça a recompensa** contra jogadores (Etapa 4.11). `BountyService` é o único dono do quadro `BountyBoard` (SavedData do Overworld); contrato `Bounty`; regras puras `BountyRules` (no `SelfTest`); aba Bounty Hunt `client.holo.BountyView` + cache `network.BountyClientCache`; pacotes em `network.HoloNetworking`; comando `/respectcraft bounty`. |
| `rig`, `client.rig` | **Custom Rig Framework** (Etapa 4.12). Famílias de rig = manifesto `assets/<ns>/rigs/<id>.rig.json` (`RigDefinition`); entidade → família = `rigs/entities/<entidade>.json` (`RigBinding`); catálogo `CustomRigRegistry.GLOBAL` preenchido por `Rigs.bootstrap()` (os dois lados). Clips por família e requisitos de participante em `FinisherDef.rigs()` (`finisher.FinisherRigs`); elegibilidade única `finisher.FinisherEligibility` (+ `FinisherTestMechanic.check`). Partes (ocultar/expor) só por `RigVisuals` (attachment sem save, pacote `network.RigNetworking`); sockets em pose de repouso `RigSockets`. Cliente: `RigGeoModel`/`RigGeoRenderer` genéricos. Base de mob `entity.rig.CustomRigMob`; fixtures `entity.dev.RigMannequinEntity` (`dev_rig_mannequin_a/b`); morango `entity.fruit.StrawberryEntity` (4.13.1) sobre a base de frutas `entity.fruit.FruitMob` (4.13.3: IA neutra, música, spawn; `FruitCommands` = `/respectcraft fruit`; som no cliente `client.fruit.FruitMusicClient`). Comando `/respectcraft rig`. Kit externo em `rigkit/` + `tools/rigkit/`. |
| `scenekit/`, `tools/scenekit` | **Finisher Scene Authoring Kit** (Etapa 4.13.2, ferramenta externa, nada roda no jogo): projeto conjunto do Blockbench com ATTACKER (jogador, `ATK_`) e VICTIM (CustomRig ou jogador, `VIC_`) no palco do Finisher Engine (`compose_scene.py`), separação em um clip por participante + relatório de eventos (`split_scene.py`), templates/exemplos gerados por `make_templates.py` (protegido por hash). Contrato em `scenekit/CONTRACT.md`. Cena de teste `rig.Rigs.AUTHORING_DEMO` (`respectcraft:dev/authoring_demo`, fixture: só manequim B, `/respectcraft rig demo <alvo> authoring`). |
| `relic`, `relic.ability`, `client.relic` | **Relic Framework**. Definições = JSON em `data/<ns>/relics/` (`Relics`, `RelicDefinition` e partes); cópia = Data Component `respectcraft:relic` (`RelicInstance`: id, origem, sementes, rolagens, XP, estado); acervo = attachment `respectcraft:relics` (`RelicLoadout`, 3 primários + 5 secundários + coleção + fila pendente; Etapa 4.18.0: `RelicSlotCategory`, `RelicKind`, `RelicEquipDef`, `RelicMaterialDef`, `RelicVisibility`). `RelicService` é o **único dono** (equipar/guardar, efeitos, gatilhos, teclas, XP, sincronização); regras puras `RelicRules`, `RelicRng`, `RelicMath`, `RelicStacking`, `RelicCooldowns`, `RelicProgression`, `RelicVisualLayout`, `RelicMigration` (no `RelicSelfTest`). Habilidades em `relic.ability` (`RelicAbilityTypes`). Rede `network.RelicNetworking` + `RelicClientCache`. Cliente: `RelicRenderLayer` (camada do `PlayerRenderer`), `RelicClient` (teclas, cor/ícone do item, partículas), seção K `client.holo.RelicsView`. Etapa 4.17: pacotes (`Relics.packs()`, `RelicPackConfig`), `RelicModelPainter` (desenho único do corpo e da vitrine), `RelicAnimator` (idle), `RelicTextureComposer` (`colorize`), `RelicIcons` (ícone 16×16 por definição), `RelicStatusProvider` (Body & Status). Etapa 4.18.1 (maestria): `RelicProgressModifier`, `RelicSpecializationDef`, `RelicUnlock`/`RelicUnlocks`, `RelicVisualStage`, `RelicXpSources`, ponte de escala `RelicScaling`/`RelicScalingDef` (dono `RELIC`), contratos `RelicRequirement`/`RelicTransfer` (só leitura), `RelicProgressText`, comandos `RelicProgressCommands`, ativa `relic.ability.TimedBuffHandler`, fixtures `dev/mastery/*`, `RelicMasterySelfTest`. Comando `/respectcraft relic`. Guia `docs/RELIC_DEVELOPMENT_GUIDE.md`; assets dos protótipos por `tools/relic/make_relic_assets.py`. |
| `ui.arcane`, `client.holo.ArcaneSkin`/`ArcaneDraw` | **Arcane UI** (Etapa 4.17.1): kit de pixel art do menu K. Núcleo puro `ui.arcane` (`NineSlice`, `ArcaneAnimation`, `ArcaneState`, `ArcaneCatalog`, `ArcaneTheme`/`ArcaneThemes`, `RelicLayout`, `RelicSearch`, `AbilityCardState`; no `ArcaneSelfTest`); dados `assets/<ns>/arcane/catalog.json` (gerado) e `themes.json` + `themes/<id>.json` (seis famílias, à mão); cache no cliente `ArcaneSkin` (recarga de recursos); componentes só em `ArcaneDraw`. Captura de texto no mundo `client.holo.HoloTypingScreen`. Guia `docs/ARCANE_UI_GUIDE.md`. **Arcane Onboarding & Elemental UI** (marco visual depois da 4.18.0): kit `ui_kits/arcane_onboarding_v1/source/` pelo mesmo importador; perfis visuais `ui.arcane.ArcanePresentation` (`ElementVisual`, `RarityReveal`, barras por atributo) de `arcane/presentation.json`; componentes `ArcaneDraw.emblem/rarityBadge/attributeBar/plateButton/manifest/reveal`; telas de reserva por `client.ui.ArcaneGui`. |
| `rifter`, `client.rifter` | **Dimension Rifter** (Phase 1). Registro `DimensionRifter` (bloco/BE/item/Dimensional Key/menu), bloco 1×2 `rifter.block.DimensionRifterBlock` + `DimensionRifterBlockEntity` (fase = `RifterPhase`, fonte única da animação, trava de operador nunca salva), destinos em dados `rifter.destination` (`RifterDestination`, `DestinationRegistry` + `DestinationProvider`, `DestinationCodes`, `ProceduralSignatures`), requisitos `rifter.requirement` (`RifterRequirement.register`, `ItemTransaction`), diário `rifter.journal.RifterJournal` (attachment `respectcraft:rifter_journal`), `RifterService` é o **único dono** (viagem/retorno/âncora, varredura, autorização, commit), sessão `RiftSession` (não salva), chegada `RifterArrival`, regras puras `RifterRules`, config `RifterConfig`, limite de apresentação `RifterPresentationEvent`, comando `RifterCommands`. Rede `network.RifterNetworking` + `RifterClientCache`. Cliente: `DimensionRifterRenderer`, tela `DimensionRifterScreen` (fora do menu K), kit `RifterUiKit`/`RifterDraw`, `RifterClient`. **Phase 2:** `rifter.resonance` (`ResonanceProperty` com uso GENERATION/PERSISTED/RESERVED, `MaterialDefinition`, `ArchetypeDefinition`, `BiomeFamily`, `ResonanceCatalog`, resolvedor puro `ResonanceResolver`, `GenerationProfile` imutável/versionado, recarga `RifterResonance`), fluxo `rifter.ResonanceFlow` (seleção, prévia, descoberta, congelamento), gerador `rifter.worldgen` (`RiftWorldgen`, `RiftChunkGenerator`, `RiftBiomeSource`, `RiftTerrain`, `RiftNoise`, `RiftRegions`, `RiftProfileStore`), testes `ResonanceSelfTest`. **Phase 2.1:** isolamento `rifter.RiftIsolation`, tabela atômica de regiões `rifter.worldgen.RiftRegionTable`, reserva pelo disco `RiftRegionFiles`, estatística pura `rifter.resonance.ResonanceSurvey`. Guia `docs/DIMENSION_RIFTER.md`. |
| `relic.forge`, `client.forge` | **Arcane Forge** (Etapa 4.18.2): bancada `ArcaneForge` (bloco 1×2 `block.ArcaneForgeBlock`, BE de apresentação `block.ArcaneForgeBlockEntity`, menu sem slots), receitas `ForgeRecipe`/`ForgeRecipes`, planejador puro `ForgePlanner`, diário `ForgeJournal`, fases `ForgePhase`, âncoras `ForgeAnchors`, `ForgeService` (único dono), `ForgeCommands` (`/respectcraft forge`). Rede `network.ForgeNetworking` + `ForgeClientCache`; cliente `ArcaneForgeRenderer`, `ArcaneForgeScreen`, `ForgeClient`. |
| `selftest` | `SelfTest` (+ `RigSelfTest`, `QuestSelfTest`, `RelicSelfTest`, `ArcaneForgeSelfTest`, `ArcaneSelfTest`, `RifterSelfTest`): regras puras, rodado por `/respectcraft selftest` (teste de fumaça). |
| `biome`, `npc` | Só `LEIA-ME.md`: sem código (biomas são dados desde a 4.9). |
| `unlock`, `unlock.rules` | **Unlock & Progression Framework** (Stage 4.19). Pure rules `unlock.rules` (only `java.*`, tested by `tools/unlock/run.sh` in CI): `UnlockRequirement`/`Unlockable`/`UnlockLedger`/`UnlockCatalog`/`UnlockRules`/`UnlockRulesCheck`. Data `data/<ns>/unlockable/` read by `Unlockables`; `UnlockService` is the single owner (grants, revokes, evaluation, events, sync); attachment `respectcraft:unlocks`; config `UnlockConfig`; commands `UnlockCommands` (`/respectcraft unlock`). Network `network.UnlockNetworking` + `UnlockClientCache`. Guide `docs/UNLOCK_GUIDE.md`. |
| `finisher.loadout`, `client.finisher`, `client.holo.FinishersView` | **Finisher Selection & Loadout** (roadmap item 4, stacked on 4.19): `FinisherLoadout` (mode `random`/`preset`/`manual` + preset ≤ 4, attachment `respectcraft:finisher_loadout`), pure `FinisherLoadoutRules` (in the `SelfTest`), single owner `FinisherLoadoutService` (editing, sync, candidates, Preset pick, Manual offer/answer; transient `respectcraft:finisher_choice`), `FinisherLoadoutCommands` (`/respectcraft loadout`, `probe` in the smoke). Rede `network.FinisherLoadoutNetworking` + `FinisherLoadoutClientCache`; carrossel `client.finisher.FinisherChoiceScreen`; seção 10 do menu K `FinishersView`. Handoff `docs/handoffs/HANDOFF_FINISHER_SELECTION_LOADOUT.md`. |
| `relic.synergy`, `relic.RelicSynergies`, `relic.RelicRewards` | **Relic Synergies** (Etapa 4.18.4). Motor **puro** `relic.synergy` (só `java.*`, testado por `tools/relic_synergy/run.sh` no CI): `SynergyDefinition`/`SynergyCondition`/`MemberSelector`/`SynergyEffect`/`StackingRule`/`SynergyLimits`/`SynergyCatalog`/`SynergyCache`/`SynergyEngine`. Dados `data/<ns>/relic_synergy/` lidos por `RelicSynergies` (condições de relíquia viram folhas externas); recompensas `data/<ns>/relic_reward/` por `RelicRewards` + `RelicAcquisition.grant`. Comandos `RelicSynergyCommands`; testes no jogo `selftest.RelicSynergySelfTest` + `relic synergy probe`. Guia `docs/RELIC_SYNERGY_GUIDE.md`. |

## Regras importantes

- **Servidor autoritativo.** Sorteio da roleta, compra de habilidades, efeitos de necessidades, finalizações,
  dano e contador de derrotas acontecem só no servidor. O cliente envia só a intenção e exibe caches.
- **Separação de lado.** Nada fora de `client` importa `net.minecraft.client.*`. Handlers servidor→cliente são
  registrados por **lambdas** que chamam a classe do cliente (não troque por method reference).
- **Um dono por dado.** Ficha só por `ProfileService`; consumíveis e efeitos deles só por `ConsumableService`; status mostrado só por `StatusProviders`; animações só por
  `PlayerAnimationService`; aparência só por `CharacterAppearanceService`; relíquias só por `RelicService`.
  Não crie sistemas paralelos para algo que já existe — estenda o existente.
- **Sem estado de mundo em `static`.** Estáticos só para caches visuais do cliente, limpos no logout.
- **Sincronização multiplayer:** login, respawn, troca de dimensão, `StartTracking` e quando o valor muda. Nunca a
  cada tick. Animações trocam pelo relógio do servidor (`PlayerAnimationState.at`); não mande um pacote por clip.
- **Modificadores de atributo** do mod são transitórios (`respectcraft:stat/...`) e recolocados por
  `SkillService.refreshModifiers`; nunca grave no save.
- **Roleta:** sorteia só Element e atributos no servidor (as 8 origens com bônus de `BirthOrigin` são
  legadas); no máximo **1** novo giro (`CharacterProfile.canReroll`), que zera habilidades, devolve os pontos e
  sorteia Element e atributos de novo. Continuar envia `BirthConfirmRequest` e descarta o novo giro restante (`birthConfirmed`). A tela só
  apresenta o resultado. Todo `BirthRollRequest` (com o `rollCount` esperado e um `requestId`) recebe um
  `BirthRollReply` com o mesmo `requestId`; nunca descarte pedido em silêncio. Exceção no servidor vira resposta
  `ERROR` (nada gravado) ou `ROLLED` (já gravado) com log do `requestId`, sem a ficha inteira (Etapa 4.8.2).
  Gerador dos sorteios: só `BirthRoulette.newRandom()` (`SplittableRandom`, módulo `java.base`). **Nunca**
  `RandomGenerator.of("...")` com algoritmo nomeado: exige o módulo opcional `jdk.random`, ausente em alguns runtimes
  de launcher (causa confirmada do ERROR/timeout da roleta).
- **Conceitos separados:** **atributos** (`CharacterAttribute`: Força, Agilidade, Vigor, Inteligência,
  Carisma, Sorte — vêm do sorteio; fichas antigas incluem o bônus da origem legada), **Element** (sorteado).
  Carisma não tem modificador universal: o efeito vem das escalas de cada habilidade (Etapa 4.16.2).
- **Sem Birth Traits nem corpo no sorteio (Etapa 4.14.1):** o Core não sorteia traços; o campo `birth_traits` de
  saves antigos é ignorado pelo Codec (descartado na próxima gravação, sem sortear nada de novo). O corpo do
  Character Creator **não** participa do sorteio: todo Element é acessível a qualquer corpo e trocar a aparência nunca
  mexe na ficha (`CharacterAppearanceService` não chama `ProfileService`). Não reintroduza traços, elegibilidade por
  sexo/corpo ou acoplamento criador ↔ ficha no Core (são do addon, se ele quiser).
- **Elements (Etapa 4.14):** a roleta sorteia um `Element` (antes: Specialities). Raridade primeiro (`ElementRarity`:
  Common 41,5 · Uncommon 25 · Rare 20 · Epic 10 · Legendary 3 · **Mythic** 0,5%; Mythic é a antiga BONER, mesma chance;
  o id `boner` só é lido como alias), depois um Element dela, uniforme (`ElementRoll`); chances exatas em milésimos
  (`ElementOdds`, config SERVER `respectcraft-element-server.toml`); raridade sem Element dá `NO_ELEMENT_IN_RARITY`,
  **nunca redistribui**. Os 18 do Core: Common Fire/Water/Earth/Ice · Uncommon Lightning (eletricidade natural,
  velocidade, descargas)/Crystal/Poison · Rare Blood/Redstone (energia tecnológica, circuitos, dispositivos, controle
  territorial)/Light · Epic Sculk/Wither/Ender · Legendary Shadow/Gravity/Dragon · Mythic Void/Time. **Sem lista fixa:**
  o sorteio lê `Elements.catalog()`, montado do registro; addons chamam `Elements.register(Element.of("ns:id", raridade,
  cor))` no construtor do mod, nos dois lados. Ids completos (`respectcraft:fire`) gravados em `birth_element`/
  `current_element`; nome/descrição em `element.<ns>.<path>`; ícone provisório = cor do Element. Elements **não têm
  habilidades, perks nem efeitos ainda** (virão pela infraestrutura de habilidades; não implemente sem pedido).
  Fichas com origem social legada continuam com ela. Raridade forçada só por `/respectcraft admin roulette <player> <rarity>`.
- **Migração do Core Rebirth (`profile.CoreRebirthMigration`, na leitura do Codec, idempotente):** Speciality antiga →
  `element_migration` = raridade antiga; no login `ProfileService.resolveElementMigration` sorteia um Element **da mesma
  raridade** (nada mais muda; falha = continua pendente, nunca derruba o login). Habilidades removidas
  (`bexiga_de_aco`, `intestino_preso`) saem e devolvem o custo em pontos. Traços (`birth_traits`) são descartados
  (4.14.1). Campos `birth_speciality`/`current_speciality` só são lidos. O attachment `respectcraft:needs`
  (Emoção, 4.16.1) é uma lápide: lê e descarta o save antigo, nunca grava.
- **Roda da roleta (Etapa 4.7.1):** seis fatias **iguais** (`RouletteLayout`, só visual; o tamanho não é a chance).
  As chances reais vão do servidor ao cliente (`GameplayNetworking.ElementOddsSync`: login, antes de cada
  `BirthRollReply` e quando a config recarrega) e a tela as escreve em cada fatia, na dica da roda e no selo do
  resultado (`ProfileClientCache.odds()`). O cliente nunca envia chances. A roda sempre para na raridade da ficha.
- **Rig/render:** não cancele `RenderPlayerEvent.Pre` nem desenhe o jogador fora do renderer vanilla. Em
  `PlayerRigModel.compose` mantenha o `GeoBone::resetStateChanges` no fim. Peça de corpo nova = `BodyLayerDefinition`
  (não crie `RenderLayer` por peça). Não troque a textura da skin da conta. **Skin e Face saíram do criador
  (Etapa 4.8.4-C):** o servidor grava sempre pele/rosto "conta" (`withAccountSkinAndFace`) e
  `customSkinTone()/customFace()` são sempre falsos (valores antigos continuam válidos no pacote, só não aparecem).
  Não reintroduza essas opções sem pedido.
- **Cenas de dois participantes:** um clip `FULL_BODY` por participante, mesmo comprimento, iniciados por
  `playTogether`; posição no mundo é da sessão, keyframes só com deslocamentos que voltam a zero.
- **Vários rigs (Etapa 4.8):** cada participante resolve o próprio clip (`FinisherParticipants.resolve`): jogador →
  `PlayerAnimationDef`; mob/chefe → `EntityFinisherClip` (controlador e animação gatilho do **próprio** rig,
  `triggerAnim` no mesmo tick) ou parado. Nunca um controlador universal nem ossos de jogador em mob. Toda sessão
  precisa de um jogador (mob × mob é recusado). Mob é segurado sem gravar nada na entidade (sem `NoAI`). Não invente
  clips de mob: só registre `EntityFinisherClip` quando o asset existir. Chefe personalizado (Etapa 4.11) = ficha em
  `boss.Bosses` (exclusivas + condições); não registre chefe sem aprovação do dono. Chefe = tag `c:bosses` ou `respectcraft:bosses`;
  `BossDefeatEvent` sai no máximo uma vez por chefe e **ninguém concede recompensa** até as regras serem pedidas.
- **Custom Rig Framework (Etapa 4.12):** compatibilidade de rig é **explícita** (binding declarado + validador);
  nomes de bones iguais nunca bastam, sem retargeting. Resolução do clip de um mob: `entityClips` da finalização (tipo)
  → `clip_overrides` do binding → clip da família (`FinisherRigs.Clip`) → parado; requisito `requiresClip` recusa o
  parado **antes** da cena (com a mensagem do motivo). Requisitos por tipo, tag, família, capacidades e papel em
  `FinisherRigs.Requirement`; o sorteio só oferece o que `FinisherEligibility` aceita. Rig **não** é classificação de
  gameplay: a regra de chefes (tags) vale igual para entidades com rig. Partes só por `RigVisuals` (instruções de
  timeline `rig:hide:<parte>`, `rig:show:<parte>`, `rig:reset`, agendadas pelo relógio da sessão), snapshot no início e
  restauração em `release` (concluída, cancelada, golpe recusado); nunca gravadas no save. Sockets no servidor só em
  pose de repouso (efeitos/alinhamento, nunca dano); pose animada só no cliente. Observador que começa a rastrear um
  participante no meio da cena recebe o gatilho GeckoLib do clip (`FinisherTestMechanic.onStartTracking`). Manifestos
  ficam no jar (lidos por `getResourceAsStream`, como `GeoFxKeyframes`); família/binding nova = manifesto + uma linha em
  `Rigs.bootstrap()`. Os manequins `dev_rig_mannequin_a/b` e a cena `respectcraft:dev/rig_peel_demo` são **fixtures**
  (sem spawn natural, ovo, drop ou progressão; a cena fica fora do catálogo). Não crie frutas, texturas/animações
  artísticas nem finalizações exclusivas delas sem pedido. Assets da família/fixtures são gerados por
  `tools/rigkit/make_assets.py` (protegido por hash, como o exportador do jogador).
- **Morango (Etapa 4.13.1):** `respectcraft:strawberry` (`entity.fruit.StrawberryEntity`, base comum
  `entity.rig.CustomRigMob`, a mesma dos manequins) é o primeiro mob de gameplay da família, feito **fora** do
  repositório: `geo/entity/strawberry.geo.json`, `textures/entity/strawberry.png` e o binding
  `rigs/entities/strawberry.json` são os arquivos do artista **sem regeneração** (fonte em
  `model_sources/rig/strawberry/`, com `strawberry_visual_states.md`); não os passe pelo `make_assets.py`. No binding só
  `animation_file` + `clip_overrides` foram acrescentados (4.13.3, pedido do dono). Papel: **vítima** (nunca executor).
  **Etapa 4.13.3:** NPC neutro (`FruitMob`: passeia, olha, revida quem o fere com 2 de dano, larga o alvo perdido; golpes
  desligados durante uma cena), 12 HP, 3–5 XP, sem drops; spawn natural **só** em `minecraft:plains` e
  `minecraft:savanna` (biome modifier `neoforge/biome_modifier/strawberry_spawns.json`, peso 5, grupo 1–2, CREATURE);
  nascidos pelo mundo somem longe dos jogadores, ovo/`/summon` ficam persistentes. Cinco finalizações exclusivas
  (`FruitFinishers`: `strawberry_crusher`, `fruit_punch`, `ground_smasher`, `shut_up`, `strawberry_blender`); clips do
  jogador em `animations/player/respectcraft_authored_scenes.animation.json` e do morango em
  `animations/entity/strawberry.animation.json`, gerados **só** por `tools/scenekit/strawberry_finishers.py --install`
  a partir de `model_sources/rig/strawberry/finishers/` (conferido no CI com `--check`; não edite os clips à mão).
  Música `respectcraft:entity.strawberry.music` (OGG mono de `model_sources/sounds/strawberry_music.mp3`), tocada só no
  cliente por `FruitMusicClient` (loop preso à entidade, uma instância por fruta, limite/volume/desligar em
  `respectcraft-fruits-client.toml`); o servidor só liga o corte seco (`FruitMob.setMusicSilenced`, dado sincronizado,
  nunca salvo) no `Finishers.EVENT_SILENCE` da cena e o devolve no cancelamento/fruta viva. Fruta nova = subclasse de
  `FruitMob` + binding + som + pool, sem sistema paralelo. **Reprodução entre frutas** é decisão futura (roadmap): não
  implemente. Expressões são partes do binding: trocar de
  expressão = esconder `face_normal` + mostrar um olho, `brows_panic` e uma boca (exclusões e estados no
  `strawberry_visual_states.md`, conferidos no `RigSelfTest`); no meio de uma cena de destruição troque por
  `hide/show` explícitos — `rig:reset` devolve **todas** as partes (casca, folhas) ao padrão. `shell` cobre cabeça e
  torso juntos (descascar só um exige parte nova no contrato da família; não duplique bones em partes do binding).
- **Finisher Scene Authoring Kit (Etapa 4.13.2):** projeto conjunto só para autoria; a geometria conjunta nunca vai
  para o jogo e os modelos de origem só são lidos. Palco = referencial do executor (jogador: 1 bloco = 17,0667 px pelo
  15/16 do `PlayerRenderer`; CustomRig: 16/`render_scale`), distância como `FinisherParticipants.stageDistance`;
  `STAGE_*` são grupos de palco (`export: false`; `STAGE_VICTIM_SCALE` tem um keyframe constante de calibração) e
  animá-los é `ERROR` (a sessão não move entidades). O split preserva os keyframes do *Export Animations* do plugin
  (sem segunda conversão de eixos; `--bbmodel` só para lineares/easing, o resto vira `ERROR`), nunca descarta nada em
  silêncio e exige dono em cada linha da timeline (`@attacker`/`@victim`/`@scene`; eventos = os que o engine já
  entende: `hit`, `fall`, `shake`, `fov`, `sound`, `camera`, `execute` só no fim, `rig:`/`calamidade:` só em CustomRig).
  Eventos de jogador viram linhas Java no relatório (não são keyframes). Clips de jogador vão para arquivos próprios
  (`respectcraft_dev_scenes`/`respectcraft_authored_scenes`), nunca para a biblioteca de combate; `--install` recusa
  arquivos de outros geradores, fontes e arquivos editados fora do kit. Não regenere o binding/geo/png do morango:
  dar um clip ao morango (`animation_file` + `clip_overrides`) é decisão do dono.
- **Inventário de relíquias e pacotes (Etapa 4.17):** a seção Relics do menu K (`client.holo.RelicsView`, `wide()`)
  tem três encaixes, cofre em grade (células vazias até a capacidade, duplicatas = cópias independentes, filtros/ordem/
  raridade, rolagem própria, só as linhas visíveis), vitrine 3D (`HoloView.draw3D` → `Holo3D.model`, mesmo
  `RelicModelPainter` do corpo, fallback para o sprite) e informação em camadas com comparação lado a lado. A view
  **nunca** conhece uma relíquia pelo id: tudo vem da definição (`icon_texture`, `showcase`, `design`, elementos). Relíquia
  nova = dados (ou pacote pelo `tools/relic/import_pack.py`), sem tocar em view ou renderer. Pacote = `data/<ns>/relics/
  packs/<id>.json` listado em `index.json` (`packs`), desligável em `respectcraft-relics-startup.toml`
  (`disabled_packs`, STARTUP: reinício); desligado, as cópias salvas ficam **intactas** como tipo desconhecido e voltam
  ao religar. A Experimental Relic Collection (`respectcraft:experimental/*`) é `dev_only`, fora de loot de
  sobrevivência; `design.status` diz `functional`/`prototype`/`placeholder` (placeholder = só visual/stats, a UI avisa).
  Os arquivos do pacote são **gerados** pelo importador a partir de `relic_packs/experimental/` (fonte entregue em
  `source/`, intocada; `--check` no CI; não edite os gerados à mão). Âncoras novas (`left/right_waist`, `face`,
  `float_*_shoulder`) e seus pontos ficam só em `RelicAnchor` (o importador lê a mesma tabela). Comandos de dev
  (`givepack`, `giveall`, `populate`, `demo`, `combo`, `look`, `assets`, `clear`) exigem permissão 2.
- **Relíquias (Relic Framework):** servidor autoritativo em `RelicService` (cliente só pede por id único da cópia). Rolagens
  nascem da semente mecânica na geração (`RelicRng`, só `SplittableRandom`) e **nunca** são sorteadas de novo (equipar,
  mover, logout, reinício, dimensão, menu K); versão nova da definição só completa stats novos (`RelicMigration`).
  Origem = texto de dígitos (lore, até 64, zeros à esquerda preservados; não é dimensão). Raridade, qualidade intrínseca,
  progressão e especialização são eixos separados. **No máximo oito equipadas: 3 primárias (slots 0–2, I–III) + 5
  secundárias (3–7, i–v)** (Etapa 4.18.0, não configurável); guardadas não têm efeito; nada é
  apagado em silêncio (recusa com mensagem; acervo mantido na morte; tipo desconhecido fica intacto). Modificadores
  `respectcraft:relic/...` transitórios. Visual: elemento vai para o próprio âncora (slot não decide o lugar), segue as
  partes do `PlayerModel`, tingimento por máscara × cor da semente cosmética (nunca PNG por cópia), conflito de âncora
  nunca afeta a jogabilidade. Protótipos `respectcraft:dev/*` são **só de desenvolvimento** (`dev_only`, sem loot de
  sobrevivência); não distribua relíquias nem crie artefatos de franquias sem pedido. Curios/OctoLib não são dependências.
- **Relic Equipment Expansion (Etapa 4.18.0):** elegibilidade (`equip`: primary/secondary/both/none ou objeto com
  `stacking`/`conditions` por categoria) é **separada** da classificação de material (`kind`: complete,
  functional_material, fragment, crafting_material, fusion_catalyst); `crafting_material` nunca equipa nem tem
  habilidade (o Codec recusa). `unique` vale para o equipamento inteiro; outras políticas contam por categoria; efeitos
  agrupados por (definição, categoria); Equip automático (`RelicRules.autoSlot`) pula a categoria no limite. **Acervo
  exclusivo:** sem deposit/withdraw; `RelicItem.inventoryTick` absorve pilhas do inventário para o cofre
  (`RelicService.absorb`), cofre cheio = fila `pending` persistida (nunca apagada, entra sozinha); identidade repetida
  ganha id novo (rolagens intactas). `RelicLoadout` formato 2 (`format`, `visibility`, `conflict`, `pending`); saves da
  4.17.1 abrem com as 3 equipadas em I–III; migração no login (`RelicService.migrateLoadout`, idempotente).
  Visibilidade (global/categoria/slot) e modo de conflito são do **dono**, filtrados no servidor antes do `VisualSync`;
  nunca mudam a jogabilidade (`RelicService.equipped(loadout)` ignora o visual) e o pulso de combate de relíquia
  escondida vira faísca. Cinco teclas: a N-ésima equipada com ativa (`RelicRules.slotForKey`). `material` (tags/set) é
  só ponto de extensão (Forge/fusão futuras): não implemente receitas. Fixtures `respectcraft:dev/materials/*`.
  Handoff 4.18.0.
- **Relic Mastery & Progression (Etapa 4.18.1, consolidada na `main` pela 4.18.1.1, sem release):** progresso é **por cópia** (`RelicInstance.xp` +
  `specializations`; nível, patente, estágio e desbloqueios são derivados, nunca gravados). Curvas `geometric|linear|table`
  limitadas (`max_level` ≤ 100, XP total ≤ 1e9). XP só de fontes que a definição declara e só para as cópias **equipadas**
  que as declaram (`RelicService.awardSource`; nunca todas as equipadas); anti-farm em `RelicProgression.award` (intervalo,
  tetos por minuto/hora gravados na cópia, teto por alvo em `RelicTargetMemory` — gravada no jogador, attachment
  `respectcraft:relic_xp_guard`, chave pelo id da cópia, 64 entradas/1 h —, spawner, AFK, portões, nível máximo) +
  `RelicService.xpRefusal` (si mesmo, aliados/domados, tag `respectcraft:no_relic_xp`, invulnerável, alvo em criativo) +
  portador em criativo/espectador recusado (`GAME_MODE`; override só `creative_xp` no `respectcraft-relics-server.toml`) +
  `relicDamageDepth`. XP de evento sincroniza só os encaixes (`EquippedSync`, nunca o cofre a cada golpe; mudança de
  cofre/atributos/ação = `LoadoutSync`). Nada de contador global nem varredura de entidades. Requisitos de habilidade (`requires`) valem em
  **toda** ativação no servidor; a tecla usa as ativas liberadas (layout de cinco teclas inalterado). Especialização =
  escolha explícita no servidor, um caminho por tier, sem economia de respec (só reset de admin). Ordem do valor efetivo
  só em `RelicMath.effective` (rolagem → progresso → escala canônica → condições → sinergias → limites/arredondamento);
  cliente nunca recalcula. Escala por atributo só pelo `scaling` (dono `RELIC`, limites obrigatórios). Ativas fixam
  valores na ativação; passivas dinâmicas pelo `ScalingCache`. Estágio visual só apresentação (`VisualEntry.stage`, depois
  do filtro de visibilidade). Transferência/duplicatas: só `RelicTransfer.plan`/`RelicRequirement` (leitura); nada consome.
  Fixtures `respectcraft:dev/mastery/*` (pacote `mastery_dev`) são provisórias: nenhum código as conhece pelo id. Handoff
  `HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md` (seção 11 = hardening 4.18.1.1, medições, contratos da 4.18.2).
  Placeholders só (4.18.2–4.18.4): nada de assets finais, franquias ou coleções.
- **Relic Synergies (Etapa 4.18.4, framework, PR #75):** só o servidor avalia (`RelicService.evaluate`), por snapshot
  imutável do equipamento + ficha + Element, cache por (versão do catálogo, snapshot); nunca no cliente. Condições leem o
  snapshot, nunca o resultado (sem recursão); a condição `synergy` (habilidades por evento) é proibida dentro de sinergias.
  Modificadores transitórios `respectcraft:relic/synergy/<atributo>/<operação>` (namespace `synergy` reservado para
  relíquias); camada de stat nunca negativa; tetos **por atributo** na seção `synergy` da config (`attribute_caps`;
  `multiply_base`×`multiply_total` presos juntos entre 0,1 e 1 + teto); `max_health` sob condição de vida é recusado;
  `dev_fixtures` desligado por padrão (o smoke do CI liga). Mudança vinda do tick manda só
  `EquippedSync` (≤ 1 a cada 20 ticks). Fixtures `dev_only` só enxergam membros `dev_only`; sinergia de jogo nunca cita
  relíquia `dev_only` pelo id; regra `relic_reward` de jogo nunca entrega `dev_only`; nenhum código conhece fixture pelo
  id. Elenco, balanceamento e fontes de sobrevivência são do Juan. Handoff `HANDOFF_STAGE4_18_4_RELIC_SYNERGIES.md`.
- **Unlock & Progression (Stage 4.19, framework, draft PR stacked on #75):** only the server decides
  (`UnlockService`); the client copy is display only. Finishers are the first consumer: a common finisher locked by the
  catalog is never picked or started for a player attacker without the unlock (mob/boss attackers are not gated);
  boss/NPC-exclusive finishers are not lockable. An empty catalog must keep the selection identical. No gameplay
  unlockables are shipped: locking content, sources and balance are Juan's. Fixtures `respectcraft:dev/lock_*` are
  `dev_only` and off by default (`[unlocks] dev_fixtures`); no game logic knows their ids. Grants are idempotent and
  permanent (admin revoke only). Handoff `HANDOFF_STAGE4_19_UNLOCK_PROGRESSION.md`.
- **Finisher Selection & Loadout (roadmap item 4, stacked on 4.19, no stage number yet):** só contra vítima
  **jogador** (política permanente da 4.13.3; mobs, pools de NPC e chefes continuam com o sorteio do servidor). O loadout
  só escolhe **dentro** de `Finishers.options` (= o que `pickFor` sorteia: `FinisherSelection` + trava da 4.19 + skill +
  Element + rigs); nunca amplia. Random = o sorteio de antes, sem mudança (as regras devolvem `Kind.RANDOM` e o
  `start` chama o próprio `pickFor`, com a preferida do Element; nunca reimplemente o sorteio). Preset sorteia entre as do
  preset que servem (nenhuma = esse mesmo Random). Manual pergunta **antes** do convite (tela que não pausa nem protege
  ninguém, nunca substitui outra tela aberta, ignora teclas seguradas na abertura); o servidor aceita uma
  resposta por oferta (token, prazo de 200 ticks, id oferecido **e** ainda permitido), confere o convite de novo
  (`inviteChosen`) e o `accept` revalida a escolha ligada ao convite. Ids do preset fora do catálogo ficam (ignorados).
- **Arcane Forge (Etapa 4.18.2, bancada física):** bloco 1×2 `respectcraft:arcane_forge` (padrão da Rifter, sem
  acoplamento). O block entity é só **apresentação** (fase `ForgePhase`, `serial`, operador transitório): nunca guarda
  relíquias, progresso nem seleção. Receitas = dados `data/<ns>/arcane_forge/` (`index.json`); nada universal (razão de XP,
  consumo por ingrediente, herança de rolagens/XP/especialização, fixos, pesos, rolagem nova só se a receita pedir).
  `ForgePlanner` puro e determinístico (semente do `serial` do diário + receita + ids/sementes); `ForgeService` é o único
  dono da Forge e `RelicService.applyForge` a única escrita no acervo, num tick, com o diário `respectcraft:arcane_forge`
  (duplicata = uma saída). Seleção = ids das cópias do próprio acervo (sem inventário na bancada). Protegida nunca é
  consumida, equipada só com `allow_equipped`, evolução preserva identidade e rolagens, prévia nunca muda nada. Só na
  bancada (menu aberto, até 6 blocos): o menu K **não** forja. Interrupção antes da confirmação só cancela; depois, o
  resultado já está no acervo. Modelo/animações/texturas são placeholders de `tools/forge/make_placeholder_assets.py`
  (`--check` no CI); fases e âncoras `fx_*` são ganchos da 4.18.3 (sem Calamidade). Handoff
  `HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`.
- **Política de seleção de finalizações (Etapa 4.13.3, permanente):** `finisher.FinisherSelection` (regra pura, usada
  por `Finishers.pickFor`), separada da compatibilidade técnica (`FinisherTargeting`/`FinisherEligibility`). **PLAYER:** só
  comuns (`FinisherTargeting.Category.GENERIC`) com desbloqueio; consentimento/PvP/times como antes; o futuro seletor
  Random/Preset/Manual (roadmap 4) escolhe dentro delas — não implemente o seletor sem pedido. **BOSS:** só a exclusiva
  do chefe, nunca fallback. **MOB/NPC:** o servidor sorteia a cena completa; tipo com pool próprio
  (`FinisherTargeting.npcExclusive(tipos)`) usa só ele, sem desbloqueio pessoal; sem pool, as comuns compatíveis com mob;
  nada elegível = recusa antes de mexer no mundo. Exclusivas de NPC nunca contra jogador, chefe ou outro tipo e nunca no
  loadout de PvP (`FinisherSelection.pvpLoadoutAllowed`). Cena só PvE pode ter `FinisherDef.victim() == null` (sem clip
  PvP falso; só exclusiva de NPC) e eventos da vítima entidade em `entityVictimEvents` (quedas, `EVENT_SILENCE`),
  disparados pelo relógio da sessão. Suco/sementes/lascas de fruta saem do `FinisherFx` (partículas vanilla com a cor de
  `FruitMob.juice()`), sem framework de fluidos paralelo.
- **Dimension Rifter (Phase 1):** servidor autoritativo em `RifterService` (o cliente só manda intenções com a posição
  da bancada; tudo é revalidado: menu aberto, alcance, trava, limites de taxa, dados, requisitos). Consumo **só no
  commit**: plano (`ItemTransaction`) → teleporte confirmado → itens tirados no mesmo tick; qualquer falha antes não
  consome nem grava nada. O menu **não tem slots** (itens nunca entram na bancada). A fase da animação é do block entity
  (pacote vanilla do BE + `serial`; nunca um pacote por clip); fases ocupadas não sobrevivem ao reinício. Preparação só
  assíncrona (ticket `respectcraft_rift` + `getChunkNow`, tempo limite); nada de carga síncrona, plataformas ou blocos
  colocados. Destinos são dados (`data/<ns>/rifter_destination/`, sem tipo de alvo que execute comando); segredos nunca
  vão ao cliente antes da descoberta; nenhuma estatística inventada (ausente = Unknown). Time Warp é `sealed` (viagem só
  pelo relógio). Sem registro de dimensão em tempo de execução (1.21.1 não suporta): procedurais e WorldForge seguem o
  roadmap. Assets só por `tools/rifter/import_assets.py` (`--check` no CI; fontes intocadas em
  `model_sources/block/dimension_rifter/` e `ui_kits/dimension_rifter_v1/source/`). A bancada nunca mexe na câmera.
  Efeitos do Calamidade só pelo `RifterPresentationEvent` (Phase 6). Handoff `HANDOFF_DIMENSION_RIFTER_PHASE1.md`.
  **Phase 1.1 (0.6.0):** o valor do ticket é o **jogador** da sessão (vanilla funde tickets iguais; nunca use um valor
  derivado do chunk); o refresh automático da tela tem limitador próprio (não consome o das ações); a metade de cima só
  derruba o item com ferramenta que colhe a de baixo (`canHarvestBlock`), nunca pela atualização de vizinho;
  `onServerStopping` encerra as sessões. `/respectcraft rifter verify` confere as quebras por jogador (mão 0 / picareta de
  ferro 1). Matriz de validação e limitações: `HANDOFF_DIMENSION_RIFTER_PHASE1_1.md`; roadmap das Phases 1–7 em
  `docs/DIMENSION_RIFTER_ROADMAP.md` (trilha paralela: não invalida a 4.18.x).
  **Phase 2 (Material Resonance, na `main` pelo PR #70, sem release):** materiais, arquétipos e famílias de bioma são **dados**
  (`data/<ns>/rifter_material|rifter_archetype|rifter_biome_family/`); o resolvedor é puro e determinístico (mesma semente +
  mesmos materiais + mesmos dados + mesma versão = mesmo perfil); o perfil resolvido é imutável, guardado uma vez por mundo
  (`RiftProfileStore`) e **nunca** recalculado quando os dados mudam. Códigos: `PRC` = semente (combinada com materiais),
  `RFT` = referência a um perfil guardado (só no mesmo mundo; nunca muda de sentido com os materiais); prefixos `PRC`/`RFT`
  reservados. Pré-visualização é grátis e não sorteia de novo (a semente aleatória só avança no commit); materiais saem só
  depois do perfil e do diário gravados. Gerador experimental: nível pré-registrado `respectcraft:rift_experimental`,
  regiões de 2048 blocos (uma por perfil viajado, alocada na primeira viagem, nunca reciclada nesta fase); sem estruturas.
  Toda propriedade declara o uso (gera / registrada `*` / reservada `°`); nunca apresente uma propriedade sem consumidor
  como mecânica. Destinos `dev/gate_*` e `dev/resonance_vault` são fixtures (`dev_only`). Handoff
  `HANDOFF_DIMENSION_RIFTER_PHASE2.md`.
  **Phase 2.1 (hardening, na `main` pelo PR #70, sem release; Rifter pausada, Phase 3 não iniciada — direção provisória no roadmap):** destino procedural = lugar físico compartilhado; descoberta, autorização e
  diário individuais. Isolamento só por `RiftIsolation` (região alocada, fora de quarentena e desbloqueada no diário do
  jogador, até 900 blocos do centro; O(1) a cada 10 ticks + login/renascimento/chegada; pérola/coro cancelados; sem portal do
  Nether; recuperação nunca mata nem tira itens; operador em criativo/espectador isento). Regiões só por `RiftRegionTable`
  (slots atômicos lidos pelos workers; região livre pedida por chunk vira `TOUCHED` e nunca é alocada); nada é apagado ou
  reciclado sozinho: entrada ilegível, duas entradas na mesma região ou algoritmo desconhecido = quarentena (viagem
  recusada, o resto funciona); regiões com chunks no disco são reservadas ao carregar. Versão do resolvedor
  (`GenerationProfile.VERSION` 2, foco de ressonância) é separada da do algoritmo de terreno (`RiftTerrain.ALGORITHM` 1,
  gravada por região, impressões digitais fixas no `ResonanceSelfTest`): mudança que altera chunks = número novo, mantendo o
  antigo. Diagnósticos `/respectcraft rifter regions [list]|isolation <jogador>|resonance survey|census`. Handoff
  `HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`.
- **Câmera cinematográfica** segue o estado de animação sincronizado e restaura a perspectiva em qualquer saída.
- **Regra permanente de chefes (Etapa 4.10.1):** chefes podem ser derrotados normalmente (dano comum, armas,
  habilidades; nunca imunes à morte), mas **só a finalização exclusiva designada para aquele chefe pode executá-lo pelo
  Finisher Engine. Finalizações comuns nunca executam chefes.** Regra em `FinisherTargeting` (campo
  `FinisherDef.targeting()`, padrão `REGULAR`; `exclusiveTo(<tipo de entidade do chefe>)` só para o chefe daquele tipo e
  nenhum outro alvo). A recusa é no servidor, em `FinisherTestMechanic.start`, **antes** de palco, animação, trava,
  efeito ou dano — vale para o clique, o convite e o `/respectcraft admin finisher`. Chefe = `FinisherParticipants.Kind.BOSS`:
  tag `c:bosses` **ou** `respectcraft:bosses` (dados; chefes futuros do mod e de outros mods sem `c:bosses` entram aí),
  partes (`PartEntity`, ex.: Dragão do Fim) contam como a dona; nunca por vida, tamanho, nome ou barra. O sorteio
  (`Finishers.pickFor`) só oferece o que pode executar o alvo; exclusiva nunca é sorteada contra mob/jogador. **Nenhum
  chefe do RespectCraft nem finalização exclusiva existe ainda:** não crie chefes, ids, animações ou exclusivas
  provisórias, não use Wither/Dragão como substitutos permanentes e não registre fixtures (as do `SelfTest` ficam fora do
  catálogo). Desbloqueio por progressão (conquistas, Skill Trees), recompensas de execução e invocação de chefes são de
  etapas futuras (plano no handoff 4.10.1).
- **Execuções reais (Etapa 4.10.1):** a cena concluída termina com **um** golpe final (`FinisherExecution.execute`, em
  `FinisherTestMechanic.complete`, depois de `release` e do `FinisherFx.end`): `LivingEntity.hurt` com o tipo de dano
  `respectcraft:finisher_execution` causado pelo executor — morte normal do Minecraft (eventos, matador, loot e XP de
  morte por jogador, estatísticas, conquistas, mensagem de morte), respeitando totem, invulnerabilidade/criativo, PvP do
  servidor/times e mods de proteção (`AttackEntityEvent`). Nunca `discard()` nem vida forçada a zero. `SUCCESS` só com o
  `LivingDeathEvent` da execução confirmado (LOWEST, não cancelado); dano recusado/vítima viva = `FAILED` (sem segunda
  tentativa); qualquer interrupção = `CANCELLED` (sem golpe final). `FinisherSessionEvent.getOutcome()` carrega isso.
  PvP desligado/times recusam o convite e o início. A sessão sai do mapa antes do golpe (idempotente). Jogador vítima
  também morre (com consentimento do convite, como antes); se sobreviver, volta a recuperação caída de antes.
  `BossDefeatEvent.Method.FINISHER` só para morte confirmada pelo golpe final de uma exclusiva do próprio chefe
  (crédito em `persistentData` só durante o golpe).
- **Servidor parando (Etapa 4.10.2):** o `/stop` desconecta sem `PlayerLoggedOutEvent`; por isso
  `FinisherTestMechanic.onServerStopping` encerra toda sessão ativa por `abort` (`CANCELLED (server stopping)`, nunca
  executa) e limpa convites, recuperações e cooldowns. Estado novo de finalização em `static` precisa ser limpo ali também.
- **Efeitos de finalização (Etapa 4.10, Calamidade_Awakening):** só `fx.FinisherFx` começa/encerra efeitos de
  finalização (não chame `Effects.start` para isso em outro lugar). `FinisherDef` sem `FinisherFxDef` = partículas
  vanilla de antes (sons ficam no `FinisherTestMechanic` nos dois casos). Por sessão: um efeito **HERO** da cena
  (timeline do tamanho da cena, no ponto da cena, `arrivingFrom` executor→vítima ou yaw da âncora); golpes (`EVENT_HIT`
  1/2/3 → luz; + anel no chão a partir de 2; + impact frame só no 3) e quedas (`EVENT_FALL` → poeira e luz no chão)
  nos **marcadores** da cena, que são os ticks dos eventos das animações; contra chefe (`c:bosses`), atmosfera. Fonte =
  `EffectSource.player` do jogador participante (executor, senão vítima). Encerramento em `abort` (stop) e `complete`
  (release, que cai para stop sem sustain): nada da cena fica ativo. **Nunca** `film`, conjurador nem `post.shake`
  (câmera e tremor são da `CinematicCamera`). Sem ossos do GeckoLib: pontos pela âncora + deslocamentos no referencial
  orientado. Passes próprios multiplicam por `post.screenEffects()`, não piscam sem `flashAllowed()` e não se mexem sem
  `motionEffects()` (`FinisherFxRules.screenStrength`/`impactFrameInverts`). Estado da cena vive na sessão (`Scene`).
  Keyframe `calamidade:<efeito>` em animação de mob só dispara por `GeoFxKeyframes.triggerAnim` no servidor (nunca por
  handler de keyframe no cliente). `SkillEffect.Kind.VISUAL_FX` existe, mas nenhuma habilidade o usa e `SkillService`
  não o aplica. Antes de usar algo novo do Calamidade/RimuLib, confira com `javap` no jar.
- **Sem contador de derrotas (Etapa 4.18.0):** `DefeatCounter`, a plaqueta `DefeatCounterNameplate`, o pacote
  `defeat_count_sync`, a fonte `respectcraft:defeat_icons` e `/respectcraft test defeats` saíram do Core (vão para um
  addon, que conta pelo `FinisherSessionEvent.Completed` com `SUCCESS`). Não reintroduza. A chave
  `respectcraft_special_defeats` é apagada do `persistentData` no login. Dano com `bypasses_invulnerability` (`/kill`,
  vazio) a um participante cancela a cena e passa; outro dano é descartado. Vítima jogador que sobrevive ao golpe final
  volta à recuperação caída (`FinisherRules.playerVictim`).
- **Sem necessidades (Etapa 4.16.1):** Emoção, Hidratação e Energia saíram do Core (com `MOOD_BONUS`/`NEED_RATE`);
  `cantil` e `rede` ficaram sem efeito (degraus da árvore). Na 4.16.2 a Lábia saiu (1 SP devolvido uma vez na leitura,
  `CoreRebirthMigration`) e os seis consumíveis inertes saíram do registro (pilhas antigas viram itens vanilla por
  `ModItems.RETIRED_ITEM_ALIASES`). Não reintroduza medidores, orbe na tela nem painel ao lado do inventário vanilla. Consumível
  novo = entrada em `ConsumableEffects`. Pontos de habilidade por nível continuam no tick de `ConsumableService`.
- **Body & Status (Etapa 4.16.1):** o painel nunca calcula por conta própria: passivas por `PassiveRules.activePassives`
  (só efetivas, nos dois espaços; superadas e de Element trocado somem), descritas pela própria `PassiveDef.status`
  com os mesmos auxiliares de `PassiveRules` que o dano usa; modificadores pela lista de `SkillService.modifiers` (a
  mesma que `refreshModifiers` aplica); atributos/efeitos vanilla do jogador (no cliente só os atributos sincronizados).
  Sem Fire fixo no painel. Mesmo tipo de dano: imunidade > absorção > resistência (`StatusRules.resolve`).
- **Escala por atributos (Etapa 4.16.2):** só `scaling` calcula valores escalados; a fonte é a ficha
  (`ScalingContext.of(profile)`), nunca atributos vanilla já modificados nem outro valor escalado (sem recursão). Cada
  habilidade define as próprias regras (nenhuma relação atributo → propriedade fixa no Core). Ativas/finalizações fixam
  os valores na ativação (`ScalingSnapshot`: `CastContext.scaling()`, sessão do `FinisherTestMechanic`); passivas e
  modificadores leem `DYNAMIC` pelo `ScalingCache` (nunca por tick). O motor de ativas lê `COOLDOWN`/`RANGE`/`RADIUS`/
  `MAX_TARGETS`; efeitos de atributo escalam por `SkillProperties.effect(i)` (`SkillService.effectAmount`); finalizações
  por `FinisherScalingHooks` (só depois de `SUCCESS`). Menu K, Body & Status (`attribute_scaling`) e
  `/respectcraft scaling` descrevem com `ScalingText` sobre a mesma avaliação. Propriedade com termos declara min/max.
  Os números de Fire (`FireScaling`: Flame Burst, Ember Ward, Inferno Verdict) são validação, não balanceamento; Heat
  Resistance (50%) e Flame Absorption não escalam.
- **Visual do menu K (Etapa 4.15, Arcane Interface):** grafite + ouro envelhecido/bronze/prata, energia violeta pálida
  discreta; nada de neon azul. Cor nova entra em `HoloStyle` (por papel), ornamento novo em `HoloCanvas`; nas views, prefira
  os papéis do `HoloStyle` a ARGB solto. Runas (fonte vanilla `minecraft:alt`) são só decoração e somem no alto contraste. Sem shader/passada nova.
  **4.15.1:** cada seção tem silhueta própria (`HoloSilhouette.Kind`) e usa a mesma forma nos próprios cartões; não volte
  a uma moldura única para tudo. Forma nova = `Kind` + caso em `polygon` (o `SelfTest` confere todas). O contorno 3D lê
  `HoloPanel.shape`. Ícones neutros que substituíram os do tema antigo (`textures/item/skilltree/` tome, scroll, prism,
  skull, swords, shield, mask, mountain, dice) vêm de `tools/holo/make_icons.py`. Sprites do menu (`textures/gui/holo/`) são gerados por `tools/holo/make_sigils.py` (não edite os
  PNG à mão). A placa da frente nunca fica mais baixa que `HoloSilhouette.minPlateHeight` (cobre a mira; senão a roda
  vai para a hotbar e o arco para de girar).
- **Arcane UI (Etapa 4.17.1):** o kit original fica intocado em `ui_kits/arcane_v1/source/`; `tools/arcane/import_kit.py` é
  o **único** caminho para `textures/gui/arcane/` e `arcane/catalog.json` (limpeza de franja magenta, emendas, faixas de
  animação próprias, pedestais/ícones que faltavam; `--check` no CI; não edite os gerados). Conceitos e atlas são
  referência, nunca imagem de jogo. Famílias de tema são **dados** (`assets/<ns>/arcane/themes.json` + `themes/<id>.json`;
  pacotes de recursos acrescentam famílias e mudam o mapa de seções); não duplique telas por tema. Desenho só por
  `ArcaneDraw`: todo componente devolve `false` sem o kit/sprite e a view desenha a reserva procedural da 4.15 (o menu
  funciona com o kit desligado, `arcaneSkin` na config). Camadas: atmosfera → sigilos (mantidos) → molduras/materiais →
  conteúdo → ornamentos → sobreposições; ornamento nunca cobre controle; texto nunca na textura. As silhuetas por seção
  (4.15.1) continuam: o kit entra dentro delas. WORLD = superfícies translúcidas, sem arte ilustrada grande, vitrine de
  relíquias à **esquerda**; SCREEN = mais opaco, cantos/plataformas ilustrados, vitrine à **direita** (`RelicLayout`).
  Faixas animadas com amostragem própria (`ArcaneAnimation`, sem `.mcmeta`), por tempo e com movimento reduzido.
  Prateleira de favoritas na seção Relics **não** é tipo de equipamento (o framework tem os oito encaixes: placas primárias + faixa secundária, `RelicLayout.secondary`). A Arcane Forge (4.18.2)
  tem tela própria na bancada (`client.forge.ArcaneForgeScreen`), não no menu K.
- **Menu K holográfico (Etapas 4.8.1, 4.8.4-A, 4.8.4-B e 4.8.4-C):** desenho e clique/hover usam as mesmas matrizes do quadro
  (`HoloPanel`); conteúdo novo entra numa `HoloView` desenhada com `HoloCanvas` (regiões registradas no desenho) e
  vale para as duas cascas (`HoloMenu`). **Modo mundo (padrão):** nada de `Screen` nem entrada capturada; a âncora
  (olho + yaw, `HoloWorld`) só muda por K/Recall; o depth buffer do mundo nunca é limpo (`Holo3D.beginWorld/endWorld`);
  fecha na morte, respawn, troca de nível/dimensão, logout e telas incompatíveis. **Entrada no mundo (4.8.4-B):** só
  por `HoloWorldInput` (nunca desligue controles vanilla de forma global). A mira é o raio do vanilla (olhos/olhar da
  entidade da câmera, mesmo quadro do `hitResult`); a placa só é dona pela face da frente, no alcance e **mais perto**
  que o alvo do vanilla. O dono de cada botão é decidido no aperto (`InputEvent.MouseButton.Pre`, cancelado = nada de
  ataque/mineração/uso/balanço) e vale até soltar; aperto do mundo nunca vira clique de placa, mas a repetição segurada
  não age atrás de uma placa (`InteractionKeyMappingTriggered`). Roda só é consumida com a mira numa placa. Modo cursor
  (Alt esquerdo segurado) solta o mouse e o prende de novo ao soltar/perder o foco. A tela da 4.8.1 é reserva temporária
  (sem recursos novos). Não aloque framebuffer por quadro, não crie entidades/blocos para o menu e devolva todo o
  estado GL em `Holo3D.end`/`endWorld`. Fundo do mundo pelo Rimulib
  com passada própria (`FxApi` + `shaders/fx/holo_backdrop.fsh`): os campos de `Frame.screen()` sozinhos não fazem nada
  no 1.3.0. Fontes do Rimulib: o `y` do `UiApi.text` é a linha de base (`HoloCanvas.capHeight`).
  **Criador e roleta no mundo (4.8.4-C):** são janelas (`HoloMenu.popup`, como o Display) na frente do arco; enquanto
  abertas só elas respondem (`HoloMenu.exclusive()`), o resto recua e o clique nele é só consumido. No modo mundo
  **nunca** abra `CharacterCreationScreen`/`BirthRouletteScreen` (`HoloWorld.onScreenOpening` os troca pela janela).
  K segue o fluxo: sem aparência → criador; sem nascimento → roleta; nascido → Hub. Estado do criador só em
  `AppearanceDraft` e da roleta só em `RouletteSession`/`RouletteMachine` (as telas de reserva usam os mesmos): não
  duplique pedido, `requestId`, erro ou timeout da 4.8.2. Novo giro e Continuar com giro sobrando pedem segundo clique.
  As telas antigas saem na 4.8.5.
- **Seções do menu K (Etapas 4.11, 4.14.3 e Relic Framework):** dez — Overview, Character, Body & Status, Element,
  Skills, **Alerts**, **Bounty Hunt**, **Quests**, **Relics** e **Finishers** (roadmap item 4, a décima, sem tecla numérica)
  (`HoloCharacterScreen.Section`, ids/ordem fazem parte das teclas 1–9 da tela de reserva). Seção nova = valor no enum + `HoloView` no array de `HoloMenu` (o arco, os chips e as teclas se ajustam ao número de seções; chip
  estreito vira só ícone com a dica). Ponto aceso no chip por `HoloNav.badge`; a fita tem o botão ✉ (não lidos).
- **Avisos holográficos (Etapa 4.11):** só `notice.HoloNotices` manda aviso (nunca mande o pacote direto) e só
  `notice.NoticeFx` acende farol de aviso no Calamidade (pilar + anel + luz no local, sem `film`/`shake`/câmera;
  recusado pelos limites = aviso sem farol). Aviso é só exibição: nunca concede nada (chefe derrotado continua **sem
  recompensa**). Duplicatas pela chave (`NoticeRules.DEDUPE_MILLIS`) são descartadas no cliente; histórico só no
  cliente (`HISTORY_LIMIT`), limpo no logout. Cartões no canto superior esquerdo (somem com F3 ou com `noticeToasts`
  desligado na config/Display; continuam na seção Alerts). Sistemas futuros (chefes do mod, portais, eventos) chamam a
  API de `HoloNotices`; categoria nova entra no **fim** de `NoticeKind` (o pacote usa o ordinal).
- **Notification HUD V2 (Etapa 4.14.1):** a mesma infraestrutura dos avisos: `HoloNotice` escolhe apresentação
  (`NoticePresentation` cartão/janela/ambos), estilo (`NoticeStyle`, novos só no **fim**, o pacote usa o ordinal),
  subtítulo, duração (0,5–20 s), grupo e `modifiers`. Janela `client.holo.HoloCinematic` = camada da GUI (nunca
  `Screen`, nunca captura o mouse); fila pura `NoticeQueue` + regras em `NoticeRules` (no `SelfTest`). Janela desligada
  na config vira cartão; nada do jogo depende das preferências de exibição. Fenômenos visuais só por
  `client.holo.HoloPhenomena` (Etapa 4.16.1, contrato em `docs/HOLO_PHENOMENA.md`); efeito real de gameplay é decidido no servidor.
- **Quest Engine (Etapa 4.14.2):** servidor autoritativo em `QuestService`; o cliente só pede Accept/Abandon/Claim/
  Track/Untrack/Refresh. Condições de **estado** (`advancement`, `quest`, `in_dimension`) × **acontecimento**
  (`advancement_earned`, `entered_dimension`, `kill`, `finisher`, `boss_defeat`); `requires` só estado. Eventos
  indexados (nada por tick além da varredura de 5 s do registro dos jogadores online). `finisher` conta só
  `FinisherSessionEvent.Completed` com `SUCCESS` e morte confirmada; a morte vanilla da execução conta só para `kill`.
  Objetivos das ativas antes da descoberta (o evento revelador não conta). Resgate grava `claimed` antes de entregar;
  recompensa nunca executa comando. Missão oculta nunca vai ao cliente (pista `hint` sem id). Ids de missão = caminho
  do arquivo (estáveis); ids sem definição ficam no registro; objetivos alterados migram sem apagar. Missão/objetivo/
  condição/recompensa novos = **dados** ou um tipo registrado, nunca subclasse de missão. Não implemente portais,
  invasões nem progressão compartilhada sem pedido (roadmap 13–16; o Time Warp veio na 4.15). Conquista sem display
  conta pelo `AdvancementProgressEvent` (o NeoForge 21.1 só dispara `AdvancementEarnEvent` com display).
- **Caça a recompensa (Etapa 4.11):** servidor autoritativo em `BountyService`. Recompensa = a pilha inteira da mão
  principal de quem paga, guardada no quadro (sem moeda/economia); paga ao caçador que **aceitou** o contrato quando ele
  mata o alvo (inclusive pela execução real de uma finalização jogador × jogador, `SUCCESS`; totem/`FAILED` e
  cancelamento nunca pagam, `BountyRules.finisherClaims`; o contrato sai do quadro no primeiro pagamento); volta ao pagador no cancelamento (só sem caçadores) ou
  ao expirar (1/3/7 dias de jogo, conferido a cada 5 s; offline = no próximo login). Limites em `BountyRules`. O quadro
  vai a cada jogador no login, quando muda e quando a aba pede (a cada 5 s com a aba na frente, limite de 40 ticks por
  jogador); o rastreio é só distância arredondada + oito ventos para quem aceitou, nunca a posição exata. A aba
  "Post bounty" pede segundo clique (tira os itens da mão).
- **Telas** herdam `client.ui.RespectScreen` e usam os widgets de `client.ui` (texturas próprias, sem blur vanilla).
  Texto nunca passa da coluna/painel: quebre ou encurte com `Ui.wrap`/`Ui.fit` e ofereça a dica com o texto inteiro
  (Etapa 4.7.2). Confira GUI 2, GUI 3 e a menor GUI (320×240).
- **Textos visíveis ao jogador em inglês** (Etapa 4.6) via `Component`/lang: `en_us.json` é o arquivo completo. A
  Etapa 4.14 (pedido do dono) criou `pt_br.json` **só com as chaves novas** (avisos V2, missões, seção Quests); o resto
  cai no inglês. Chave nova da 4.14 em diante: `en_us` sempre, `pt_br` quando o pedido incluir. Mensagens de comando/chat também em inglês. Código,
  comentários, docs e ids internos seguem como estão.
- **Mobs:** recursos `geo/entity/<nome>.geo.json`, `animations/entity/<nome>.animation.json`,
  `textures/entity/<nome>.png`; GeckoLib só anima, dano/alvo/IA no servidor. Registre em `ModEntities` + atributos,
  renderer em `client.render` registrado em `RespectCraftClient`.
- **Expansão Anomalous (Etapa 4.15.6):** blocos/itens nativos do Time Warp `respectcraft:anomalous_*` (pacote
  `anomalous`: `AnomalousBlocks`, `AnomalousItems`, `AnomalousFluids` (água própria na tag `minecraft:water`),
  `AnomalousMaterials` (tiers/armaduras), `AnomalousBlockTypes` (o que o vanilla amarra a blocos vanilla), `AnomalousPalette`
  (vanilla → Anomalous; construções e processador `respectcraft:anomalous_palette` para `.nbt` futuras)). **Texturas não vão
  no jar:** `client.anomalous.AnomalousTexturePack` (pacote embutido obrigatório, no fundo) gera cada PNG na hora a partir
  do Programmer Art da instalação do jogador (senão o vanilla) com `AnomalousPaint` (contas do script do dono + 10% de
  dessaturação, aplicada uma vez); o mapa é o `assets/respectcraft/anomalous/asset-manifest.json` do dono. Nunca commite os
  PNGs gerados nem ligue o Programmer Art para o jogo todo. Blockstates, modelos, loot, receitas, tags, combustíveis,
  features do worldgen e o idioma são **gerados** por `tools/anomalous/make_content.py` a partir dos dados vanilla 1.21.1
  (`--check` no CI; não edite os arquivos listados em `tools/anomalous/generated.json` à mão). Progressão: madeira=pedra,
  pedra=ferro, ferro=diamante, diamante=netherite (ouro/netherite/armaduras pelo `progression-spec.json`); nunca mexa nos
  equipamentos vanilla. **Relógio:** `respectcraft:anomalous_pocket_watch` (GeckoLib, assets do dono sem mudança; receita
  no Overworld: relógio + 4 ametistas) substitui o relógio vanilla na viagem e na recuperação; animações por gatilho do
  servidor (`activate` = open → temporal_error ~1,36x, `close`), efeitos só em `dimension.timewarp.TimeWarpFx`.
  `/respectcraft warp anomalous` confere loot/receitas/extração/atributos (teste de fumaça). Handoff 4.15.6.
- **Time Warp (Etapa 4.15):** `respectcraft:time_warp` (tipo, gerador e `noise_settings` com o mesmo id), dimensão
  **separada** do Inverted Realm (não reaproveite blocos, céu, geometria nem a viagem dele). Mundo oceânico (≈90–91%
  de água nas seeds 1/42/20111118 desde a 4.15.6; mar até y 63, `sea_level` 64), ilhas 2D (ruído `time_warp_islands` +
  `time_warp_islets`, sem ilhas flutuantes) feitas de blocos **Anomalous** (ver abaixo). Mobs não nascem (solidão). Estruturas `respectcraft:time_warp_house` (casa de
  madeira/pedregulho/abrigo de terra, às vezes plantação e doca) e `respectcraft:time_warp_settlement` (área comum, 3–6
  casas, obra inacabada, caminhos, plantações, docas) — tipo `respectcraft:time_warp_dwelling`, peças
  `time_warp_building`/`time_warp_path` (ids nos chunks; tipos novos de construção só no **fim** de `TimeWarpPiece.Kind`).
  Peças usam o `seed` próprio (iguais em todos os chunks); **nunca** acesse `Level` na geração (ex.: placa por codec, não
  `setText`). Sem aldeões/NPCs/entidades. **Viagem:** segurar usar com o **Anomalous Pocket Watch** (`chargeSeconds`, 60 ticks) no
  Overworld ↔ Time Warp; fator **só** por `DimensionType.getTeleportationScale` (coordinate_scale 3,33) aplicado uma vez
  em `TimeWarp.enter/exit`; saída na posição escalada (nunca volta ao ponto de entrada); borda com margem; chegada em
  terra num raio pequeno, senão na superfície do mar (cabeça fora d'água + respiração aquática 60 s), sem plataformas;
  cooldown gravado (relógio do mundo); barco fica para trás; nada criado/consumido. Sem relógio: parado olhando reto para o céu 15 s
  (terra, água ou barco) leva ao **ponto de entrada** (sem escala). Sem dormir nem ponto de renascimento no Time
  Warp; portal do Nether não acende lá. **Exposição:** ticks no Time Warp (vivo, não espectador), gravados em
  `persistentData["respectcraft_time_warp"]` (copiado na morte); fora cai `recoveryRate`/tick só online; estágios
  0–60–120–180 s (`stageSeconds`); nunca mata. Acontecimentos raros pelo servidor (individuais: porta/passos/neblina/
  silêncio/mensagens; compartilhado: ruído numa construção próxima para todos por perto); nunca mudam blocos nem criam
  entidades. Avisos só por `HoloNotices` (`NoticeKind.TIME_WARP`, estilos existentes + `SYSTEM_ERROR`; modificadores
  `time_warp`/`phenomenon:*`, desenhados pelo Holographic UI Phenomena da 4.16.1). Nunca contador regressivo na tela. Quests: conquistas
  ocultas `respectcraft:time_warp/{entered,found_island,found_house,explored_settlement,lingered,returned}` (sem display;
  `QuestService.onAdvancementProgress` as entrega ao motor) e a secreta `respectcraft:secret/echoes_of_an_old_world`. Não
  implemente Herobrine, criatura observadora, chefe, perseguição, jumpscare, invasões nem instâncias privadas sem pedido.
- **Inverted Realm (Etapa 4.9, MVP):** `respectcraft:inverted_realm` (tipo, gerador e `noise_settings` com o mesmo id),
  bioma único `respectcraft:twisted_wilds`. Céu roxo = `sky_color` do bioma + `fixed_time` 12400 (crepúsculo eterno) +
  `InvertedRealmEffects` (id = `effects` do tipo). Terreno: chão de 3D noise com saliências (y ≈ 60–115, mar em 60) e uma
  faixa de ilhas flutuantes (y 148–236, `InvertedRealm.ISLAND_FLOOR`). Acesso **só** por `/respectcraft realm
  enter|leave [players]` (permissão 2; chegada no chão de baixo, nunca no alto de uma ilha; sem chão seco num raio de 48,
  plataforma 3×3) e `check [raio]` (usado no teste de fumaça). **Não há portal** ainda. O chão usa blocos vanilla
  (grama/micélio tingidos pelo bioma, terracota roxa, deepslate) até a arte da Fase 1 chegar; `twisted_log` é
  provisório (casca de `twisted_wood` + `twisted_log_top` gerado por `tools/inverted_realm/make_twisted_log_top.py`).
  Agua-vivas (`agua_viva` gigante, `agua_viva_filhote`) são passivas e flutuam (categoria AMBIENT no bioma): os clips
  `attack_beam` e `grab` existem mas **não** têm regra de combate — não invente.
- **Tema:** o mod não tem mais eleições, política, partidos, mandatos, urna, economia ou símbolos nacionais. Não
  reintroduza (nem a partir do histórico do Git) sem pedido explícito.

## IDs persistentes e compatibilidade de saves (não renomear)

Válidos desde a Etapa 4.7.1, que trocou o namespace inteiro para `respectcraft` e quebrou de propósito a
compatibilidade com mundos, saves e configs anteriores. A partir dela, estes ids voltam a ser estáveis.

| Dado | Onde fica |
|---|---|
| `respectcraft:character_profile`, `respectcraft:needs` (lápide desde 4.16.1), `respectcraft:need_effects` (consumíveis), `respectcraft:player_animation` | attachments (`ModAttachments`); nomes de campos dos Codecs também são estáveis (incl. `birth_element`, `current_element`, `element_migration`; `birth_speciality`/`current_speciality` só lidos para migrar; `birth_traits`, `hidratacao` e `energia` aposentados na 4.14.1 — ignorados, não reutilize) |
| `respectcraft_character_appearance_v1`, `respectcraft_allow_mob_finishers_test`, `respectcraft_debug_fail_next_roll` | `persistentData` do jogador |
| `respectcraft_boss_finisher_credit`, `respectcraft_boss_defeat_posted` | `persistentData` de entidades chefe (Etapa 4.8) |
| `respectcraft_realm_return` | `persistentData` do jogador: volta do `/respectcraft realm leave` (Etapa 4.9) |
| `respectcraft_bounties` (campos `bounties`, `pending_returns` e os do Codec de `Bounty`) | SavedData do Overworld (`data/respectcraft_bounties.dat`): contratos abertos e recompensas a devolver (Etapa 4.11) |
| ids de `BirthOrigin`, `Element` (`respectcraft:<id>`), `ElementRarity`, `CharacterAttribute`, `Skills` (`combate/...`), finalizações e animações | gravados na ficha/estado |
| itens, blocos (`twisted_*`), block entities `twisted_sign`/`twisted_hanging_sign`, `respectcraft:agua_viva`, `respectcraft:agua_viva_filhote` | registries |
| entidades `respectcraft:dev_rig_mannequin_a`, `respectcraft:dev_rig_mannequin_b` (fixtures da 4.12), `respectcraft:strawberry` + item `respectcraft:strawberry_spawn_egg` e os nomes das partes do binding do morango (4.13.1), família `respectcraft:fruit_humanoid_v1` (nomes dos bones e animações `animation.fruit_humanoid_v1.*` fazem parte do contrato v1) | registries / manifestos (Etapa 4.12); o attachment `respectcraft:rig_visual` não é salvo |
| finalizações `respectcraft:strawberry_crusher`, `fruit_punch`, `ground_smasher`, `shut_up`, `strawberry_blender`; som `respectcraft:entity.strawberry.music` | catálogo/estado de animação e `sounds.json` (Etapa 4.13.3) |
| attachment `respectcraft:quests` (campos `version`, `quests`, e de cada missão `state`, `progress`, `discovered_at`, `accepted_at`, `finished_at`, `cooldown_until`, `completions`, `tracked`, `signature`), ids das missões (`respectcraft:journey/a_journey_begins`, `respectcraft:secret/a_fruitful_encounter`, `respectcraft:journey/beyond_the_unknown`) e ids dos objetivos delas | jogador (Etapa 4.14; `respectcraft:quest_requests` não é salvo) |
| tipo de dano `respectcraft:finisher_execution` (mensagens `death.attack.respectcraft.finisher_execution*`), tag de entidade `respectcraft:bosses` | dados (Etapa 4.10.1) |
| ids `respectcraft:experimental/*` (relíquias do pacote), id de pacote `respectcraft:experimental`, campos `design`, `showcase`, `icon_texture`, `animation`, `secondary_mask`, `tint_mode` das definições, âncoras `left_waist`/`right_waist`/`face`/`float_left_shoulder`/`float_right_shoulder` (Etapa 4.17) | dados / cópias salvas |
| attachment `respectcraft:relics` (campos `storage`, `equipped`, `hidden`; Etapa 4.18.0: `visibility`, `conflict`, `pending`, `format`), campos `equip`, `kind`, `material` das definições e os valores de `RelicSlotCategory`/`RelicKind`/`ConflictMode`, ids `respectcraft:dev/materials/*`, Data Components `respectcraft:relic` (campos do Codec de `RelicInstance`; 4.18.1: `specializations`) e `respectcraft:relic_template`, item `respectcraft:relic`, função de loot `respectcraft:roll_relic`, tipo de dano `respectcraft:relic_resonance`, ids de relíquias/stats/habilidades/modos (`respectcraft:dev/*`) | registries / dados / cópias (Relic Framework); `respectcraft:relic_runtime` não é salvo. Etapa 4.18.1: campos `curve`, `step`, `table`, `xp_multiplier`, `gates`, `modifiers`, `specializations`, `visual_stages`, `cap_per_hour`, `per_target_cap`, `allow_spawner`, `allow_idle` de `progression`, `requires` das habilidades, `attribute_scaling`/`numeric`/`rounding` dos stats, chaves `xp_last:`/`xp_win:`/`xp_sum:`/`xp_hwin:`/`xp_hsum:` da `state`, attachment `respectcraft:relic_xp_guard` (4.18.1.1: entradas `k`/`xp`/`t`), tipo `respectcraft:timed_buff`, tag `respectcraft:no_relic_xp`, pacote `respectcraft:mastery_dev` e ids `respectcraft:dev/mastery/*` |
| itens/blocos `respectcraft:anomalous_*` (incl. `anomalous_pocket_watch`), fluidos `respectcraft:anomalous_water`/`flowing_anomalous_water`, tipo de fluido `respectcraft:anomalous_water`, block entities `respectcraft:anomalous_chest|anomalous_bed|anomalous_sign`, materiais de armadura `respectcraft:anomalous_*`, `Boat.Type` `respectcraft:anomalous_oak` (enum `RESPECTCRAFT_ANOMALOUS_OAK`), processador `respectcraft:anomalous_palette` | registries, chunks e inventários (Etapa 4.15.6) |
| dimensão `respectcraft:time_warp`, biomas `respectcraft:time_warp_ocean`/`time_warp_island`, estruturas `respectcraft:time_warp_house`/`time_warp_settlement`, tipo de estrutura `respectcraft:time_warp_dwelling`, peças `respectcraft:time_warp_building` (NBT `Kind`, `Seed`) e `respectcraft:time_warp_path`, conquistas `respectcraft:time_warp/*`, missão `respectcraft:secret/echoes_of_an_old_world`, `persistentData["respectcraft_time_warp"]` (`exposure`, `stage`, `last_travel`, `last_event`, `entered_at`, `anchor`) | pasta do mundo, chunks e jogador (Etapa 4.15); o attachment `respectcraft:time_warp_session` não é salvo |
| bloco/item/block entity/menu `respectcraft:arcane_forge` (NBT `format`, `phase`, `phase_start`, `serial`; ordinal de `ForgePhase`), attachment `respectcraft:arcane_forge` (campos `serial`, `recent` e de cada entrada `digest`, `recipe`, `result`, `consumed`, `time`), ids de receita `respectcraft:dev/forge/*` e campos das receitas | registries, chunks e jogador (Etapa 4.18.2); o attachment `respectcraft:arcane_forge_session` não é salvo |
| bloco/item/block entity/menu `respectcraft:dimension_rifter` (NBT `format`, `phase`, `phase_start`, `hold`, `serial`, `preview`; ordinal de `RifterPhase`), item `respectcraft:dimensional_key`, attachment `respectcraft:rifter_journal` (campos `format`, `entries`, `return_point`, `scans` e de cada entrada `discovered_at`, `unlocked_at`, `first_visit_at`, `last_visit_at`, `visits`, `favorite`, `note`), ids de destino (`respectcraft:overworld`, `the_nether`, `inverted_realm`, `time_warp`, `dev/*`, `procedural/<código>`) e seus códigos | registries, chunks e jogador (Dimension Rifter Phase 1); o attachment `respectcraft:rifter_session` não é salvo |
| nível/tipo de dimensão `respectcraft:rift_experimental`, bioma `respectcraft:rift_void`, codecs de gerador/fonte de biomas `respectcraft:rift`, SavedData `respectcraft_rift_profiles` (campos `format`, `profiles` (`profile`, `region`, `created`), `touched` e os do Codec de `GenerationProfile`: `version`, `seed`, `origin`, `archetype`, `materials`, `properties`, `biomes`, `blocks`, `provider`, `fingerprint`, `preset`), ids `respectcraft:rift/<código RFT>`, campos `resonances` e `coded_at` do diário (formato 2), ids de materiais/arquétipos/famílias (`respectcraft:<id>`) gravados nos perfis | pasta do mundo, chunks, SavedData e jogador (Dimension Rifter Phase 2) |
| attachment `respectcraft:unlocks` (fields `grants` with `id`/`source`/`time`, `marks`; mark prefixes `boss_defeat/`, `boss_execution/`; sources `requirements`, `quest:<id>`, `admin`), data directory `unlockable` (JSON fields), quest reward `unlock`, config `respectcraft-unlocks-server.toml` (`[unlocks] dev_fixtures`), packet `respectcraft:unlock_sync`, fixture ids `respectcraft:dev/lock_*` | player / data / config (Stage 4.19) |
| attachment `respectcraft:finisher_loadout` (fields `mode` = `random`/`preset`/`manual`, `preset`), payloads `respectcraft:finisher_loadout_sync`/`finisher_loadout_request`/`finisher_choice_offer`/`finisher_choice` | jogador (roadmap item 4); `respectcraft:finisher_choice` não é salvo |
| diretórios de dados `relic_synergy` e `relic_reward` (campos dos JSON), campo `tags` das relíquias, condição de relíquia `synergy`, recompensas de missão `relic`/`relic_pool`, seção `synergy` da config, prefixo de modificador `respectcraft:relic/synergy/`, pacote `respectcraft:synergy_dev`, pool `respectcraft:synergy_dev`, ids `respectcraft:dev/synergy/*` e `respectcraft:dev/*` de sinergia/recompensa | dados / config (Etapa 4.18.4); nada novo é salvo no jogador |
| dimensão `respectcraft:inverted_realm`, bioma `respectcraft:twisted_wilds`, `WoodType`/`BlockSetType` e `Boat.Type` `respectcraft:twisted` (enum `RESPECTCRAFT_TWISTED`) | pasta do mundo, chunks e NBT de barcos (Etapa 4.9) |

- Id de origem aposentado: adicione o alias em `profile.LegacyOriginIds` (lido pelo Codec da ficha e regravado com o
  id novo) e um caso no `SelfTest`. Nunca converta um perfil inválido em "personagem não criado".
- Remover item/entidade registrado apaga essas instâncias em mundos antigos: avise no PR e no handoff.
- Aposentados no Core Rebirth (Etapa 4.14; não reutilize): itens `penico`, `laxante_industrial`, `antidiarreico`,
  `cha_diuretico`, `afrodisiaco_misterioso`, `pilula_azul` (somem de mundos salvos); habilidades
  `sobrevivencia/bexiga_de_aco` e `sobrevivencia/intestino_preso`; traços `heavy_loader`, `loadless`, `hung`,
  `tiny_dick`, `fertile`, `infertile`; ids de Speciality (só como alias de raridade em `CoreRebirthMigration`);
  raridade `boner`; config `respectcraft-needs-server.toml` e `respectcraft-speciality-server.toml`.
- Aposentados na Etapa 4.14.1 (não reutilize): traços `high_endurance`, `limp`, `average` (campo `birth_traits`);
  necessidades `hidratacao` e `energia`; `SkillEffect.Kind.NEED_RATE`.
- Aposentados na Etapa 4.16.1 (não reutilize): necessidade `humor` (Emoção), `SkillEffect.Kind.MOOD_BONUS`, pacote
  `needs_sync`, bits 8–15 do valor empacotado da aparência (cabelo/cor), ícones `carteira_trabalho`,
  `identidade_dinheiro`, `moeda_real`, `caveira`, `pix`, `montanha`, `tigrinho` (no histórico do Git).
- Aposentados na Etapa 4.16.2 (não reutilize): habilidade `respectcraft:malandragem/labia` (reembolso na leitura),
  itens/efeitos `agua_de_coco`, `cafezinho`, `guarana`, `pao_de_queijo`, `coxinha`, `brigadeiro` (alias de registro
  para pão, batata assada, cookie e garrafa de vidro), ícone `skilltree/cafezinho`.
- Aposentados no hotfix 0.5.7 (não reutilize): itens/efeitos `cafe_extraforte`, `cha_calmante`, `energetico_do_tigrinho`
  (alias para garrafa de vidro; catálogo de consumíveis do Core vazio) e os ícones `skilltree/` com nome em português
  (`amazonia`, `cafe_extraforte`, `chimarrao`, `estadio`, `favela`, `jumento`, `niobio`, `picanha`, `sertao`, `trevo`,
  `vacina`, `vira_lata`; `reliquia` virou `relic`), trocados pelos ícones neutros.
- Aposentados na Etapa 4.18.0 (não reutilize): chave `respectcraft_special_defeats` do `persistentData` (apagada no
  login), pacote `respectcraft:defeat_count_sync`, fonte `respectcraft:defeat_icons`.
- Aposentados (não reutilize os ids): entidade `respectcraft:leao_do_fim` e item `respectcraft:leao_do_fim_spawn_egg`
  (Leão do Fim removido na Etapa 4.9.1, pedido do dono; Leões e ovos de mundos salvos somem).
- Recomende sempre backup dos mundos antes de atualizar.

## Blockbench e animações do jogador

- Projetos `.bbmodel` do jogador em `model_sources/player/` (`respectcraft_animated_player`, `respectcraft_player_combat`,
  `respectcraft_combo_scene` — este só para ajustar o tempo da cena).
- `tools/player_anim/export.py` gera a biblioteca de combate (`assets/respectcraft/animations/player/
  respectcraft_player_combat.animation.json`, `PlayerAnimations.COMBAT_FILE`) e os `.bbmodel` a partir de
  `poses.py`/`clips.py`.
- `tools/player_anim/master.json` escolhe a fonte de verdade: `gerador` (scripts) ou `blockbench` (edição manual).
  Editou keyframes no Blockbench? Mude para `blockbench`. O exportador recusa sobrescrever arquivo editado fora dele
  (manifesto de hashes); `--force` regrava com cópia em `.backup/` e nunca com mestre `blockbench`. Use
  `--dry-run`/`--check`/`--out`.
- Convenções GeckoLib 4.9.3: rotação com X e Y invertidos, posição com X invertido, ordem Z·Y·X. O `.bbmodel` guarda
  a convenção do Blockbench (`bbsync.flip`); `python3 tools/player_anim/bbsync.py` confere os dois (roda no CI).
- Guia passo a passo: `tools/player_anim/README.md`. Conferência com o Blockbench real: `tools/player_anim/blockbench/check.sh`.

## Build e testes

```bash
./gradlew build                          # compila e empacota (build/libs/respectcraft-<versão>.jar)
bash .github/scripts/server-smoke-test.sh # servidor dedicado: zumbis vanilla, /respectcraft selftest, catálogos (mundo novo em run/smoke_worlds/, nunca run/world)
python3 tools/player_anim/bbsync.py      # .bbmodel x .animation.json
python3 tools/player_anim/test_export.py # proteção do exportador
python3 tools/fx/check_shaders.py        # shaders fx montados como a Rimulib + glslangValidator (roda no CI)
python3 tools/holo/make_sigils.py --check # sprites do menu K (sigilos, anel de runas) em dia
python3 tools/holo/make_icons.py --check  # ícones neutros das seções/habilidades em dia
python3 tools/rigkit/test_rigkit.py      # validador de rigs, template e gerador em dia (roda no CI)
python3 tools/rigkit/validate_rig.py --repo  # famílias e bindings do repositório
python3 tools/scenekit/strawberry_finishers.py --check  # clips das 5 cenas do morango == separação da fonte (CI)
python3 tools/scenekit/test_scenekit.py     # kit de autoria de cenas: composição, separação, proteção (roda no CI)
python3 tools/scenekit/make_templates.py --check  # templates, exemplos e clips da cena de teste em dia
python3 tools/relic/make_relic_assets.py --check  # assets das relíquias de desenvolvimento em dia (precisa do Pillow)
python3 tools/relic/import_pack.py relic_packs/experimental --check  # pacote experimental de relíquias em dia (CI)
python3 tools/arcane/import_kit.py --check        # Arcane UI: texturas e catálogo do kit em dia (precisa do Pillow; roda no CI)
python3 tools/rifter/import_assets.py --check     # Dimension Rifter: modelo, animações e kit de GUI copiados das fontes (roda no CI)
python3 tools/forge/make_placeholder_assets.py --check  # Arcane Forge: modelo/animações/texturas provisórios e âncoras (roda no CI)
# Rifter Phase 2 no servidor: /respectcraft rifter resonance catalog|profiles|preview <semente> [item*qtd]|probe <semente> [item*qtd] (gera 6 colunas e compara; usado no smoke)
python3 tools/anomalous/make_content.py --check   # dados Anomalous (modelos, loot, receitas, tags, worldgen) em dia (roda no CI)
bash tools/anomalous/check_paint.sh <pacote local>  # gerador de texturas x PNGs do script do dono (so local, PNGs fora do git)
# Time Warp no servidor: /respectcraft warp survey [raio] [seed] (água/ilhas), census [raio] [seed] (estruturas),
# check (chegada e blocos estranhos), status/exposure/happen <jogador> (exposição e atmosfera), enter|leave (admin)
bash tools/scenekit/blockbench/check_scene.sh # templates no Blockbench web real (job do CI; precisa de github.com)
./gradlew runClient                      # cliente de desenvolvimento
./gradlew runServer                      # servidor dedicado (aceita comandos no console)
```

- Não há JUnit. Regra pura nova entra no `selftest.SelfTest` (sai como `RespectCraft self-test: OK` no smoke test).
- O CI (`.github/workflows/build.yml`) roda `bbsync.py`, os kits de rigs e de cenas, `./gradlew build`, o teste de
  fumaça e (job `scenekit-blockbench`) os templates no Blockbench real; publica os ZIPs dos dois kits.
- Teste com clientes reais (`tools/visual-test/helpers.sh`, Xvfb) só quando a mudança afeta render, telas ou
  sincronização multiplayer; um cenário representativo basta. Não repita a validação de etapas anteriores nem rode
  clientes para mudanças só de documentação.
- Em sessões de nuvem o `maven.neoforged.net` ou a Mojang podem estar bloqueados; então valide pelo CI do GitHub.
- Nunca diga que compilou ou testou sem ter rodado o comando.

## GitHub e entregas (política do dono do repositório)

1. Trabalhe numa branch própria (em sessões de nuvem, a branch designada; se o PR anterior dela já foi integrado,
   recomece a partir da `main` atualizada). Commits organizados por assunto.
2. Rode os testes pertinentes e corrija erros antes do PR.
3. Abra o PR para a `main` e aguarde o workflow **Build** (build + teste de fumaça).
4. Com CI verde e sem conflitos, faça o merge (merge commit) — o dono autorizou merge automático. Confirme o merge
   e informe PR, commit de merge e resumo.
5. Nunca faça merge com CI vermelho/pendente, nem contorne proteções (force-push na `main`, desativar checks,
   pular testes). Se bloqueado, explique o motivo.
6. **Release:** o workflow **Release** publica quando `mod_version` muda na `main` (título, notas e pre-release em
   `.github/release-*.txt|md`). Só mude `mod_version` quando a release for pedida. Não altere tags/releases publicadas.

## Documentação complementar

- `README.md` — visão geral, instalação e uso. `AGENTS.md` — resumo para agentes.
- Handoffs das etapas em [`docs/handoffs/`](docs/handoffs/README.md): o índice diz etapa, sistema, status e
  limitações. **Abra só o handoff do sistema que a tarefa toca** (nunca todos): rig/Body Layers → Etapa 2; telas,
  criador, roleta, skills, necessidades, finalizações → Etapas 3/3.1; animações e Blockbench → Etapas 4/4.1;
  contador de derrotas → 4.2; Specialities → 4.7 (histórico); Core Rebirth, Elements e migração → 4.14
  (`HANDOFF_STAGE4_14_CORE_REBIRTH.md`); remoção dos Birth Traits/Hidratação/Energia e guia de extração do addon →
  4.14.1 (`HANDOFF_STAGE4_14_1_FINAL_CLEANUP.md`); finalizações com vários rigs, Rimulib e recompensas de chefe
  (preparação) → 4.8; legado, saves e ids aposentados → 4.4; marca RespectCraft e protocolo da
  roleta → 4.5; criador limpo, traços de nascimento e Hidratação/Energia inativas → 4.5 revisada; traços por corpo
  (universais × só masculinos) e textos em inglês → 4.6; rebrand técnico (mod id/pacote/comandos/configs) e roda da
  roleta com chances do servidor → 4.7.1; erro estruturado da roleta e `requestId` → 4.8.2; layout de texto do Hub e do painel Body & Status → 4.7.2; menu holográfico da
  tecla K (projeção, clique, Rimulib UiApi/FxApi) → 4.8.1; auditoria e plano do menu no mundo → 4.8.3; menu K no mundo
  (âncora, posição, passada no mundo, K/Recall) → 4.8.4-A; clique, arrasto, roda, dicas, dono da entrada e modo cursor
  no mundo → 4.8.4-B; criador e roleta como janelas holográficas, fluxo do primeiro personagem, Skin/Face removidos →
  4.8.4-C; visual da roda da roleta (roda de prêmios) → `HANDOFF_ROULETTE_PRIZE_WHEEL.md`; dimensão Inverted Realm (céu
  roxo, terreno, `/respectcraft realm`), Madeira Retorcida e agua-vivas → 4.9 (`HANDOFF_STAGE4_9_PURPLE_DIMENSION_MVP.md`);
  remoção do Leão do Fim → 4.9.1; efeitos das finalizações no Calamidade_Awakening (ponte `fx`, shaders, gancho
  GeckoLib, dependência) → 4.10 (`HANDOFF_STAGE4_10_FINISHER_FX_CALAMIDADE.md`); execuções reais, regra de chefes,
  finalizações exclusivas e plano de desbloqueio → 4.10.1 (`HANDOFF_STAGE4_10_1_TRUE_EXECUTIONS.md`); validação
  multiplayer com dois clientes reais (PvP, times, totem, mob × jogador, saídas, servidor parando) → 4.10.2
  (`HANDOFF_STAGE4_10_2_MULTIPLAYER_VALIDATION.md`); avisos holográficos automáticos, faróis no Calamidade, seções
  Alerts/Bounty Hunt e caça a recompensa → 4.11 (`HANDOFF_STAGE4_11_NOTICES_BOUNTIES.md`); ciclo de vida do Finisher
  (contador só com `SUCCESS`, `/kill` na cena) e registro de chefes personalizados → 4.11
  (`HANDOFF_STAGE4_11_FINISHER_CONSOLIDATION_BOSSES.md`); Custom Rig Framework, família `fruit_humanoid_v1`, kit
  Blockbench, validador e manequins → 4.12 (`HANDOFF_STAGE4_12_CUSTOM_RIG_FRAMEWORK.md`); integração de assets
  externos e morango → 4.13.1 (`HANDOFF_STAGE4_13_1_STRAWBERRY.md`); autoria conjunta de finalizações (kit de cenas,
  templates, separação) → 4.13.2 (`HANDOFF_STAGE4_13_2_FINISHER_SCENE_KIT.md`); visual arcano do menu K → 4.15
  (`HANDOFF_STAGE4_15_ARCANE_INTERFACE.md`); silhuetas por seção, sigilos e rolagem até a Bounty Hunt → 4.15.1
  (`HANDOFF_STAGE4_15_1_ARCANE_REDESIGN.md`); remoção de Emoção/cabelo/painel do inventário, ícones neutros e
  painel Body & Status → 4.16.1 (`HANDOFF_STAGE4_16_1_LEGACY_CLEANUP_STATUS.md`); escala de habilidades por atributos,
  remoção da Lábia e dos seis consumíveis → 4.16.2 (`HANDOFF_STAGE4_16_2_ATTRIBUTE_SCALING.md`, guia
  `docs/ATTRIBUTE_SCALING_GUIDE.md`); morango de gameplay (spawn, IA, XP,
  música), política de seleção e finalizações do morango → 4.13.3 (`HANDOFF_STAGE4_13_3_STRAWBERRY_GAMEPLAY.md`); missões,
  Notification HUD V2, seção Quests e rastreador → 4.14 (`HANDOFF_STAGE4_14_QUEST_ENGINE.md`; formato `docs/QUESTS.md`);
  dimensão Time Warp (worldgen oceânico, casas/assentamentos, neblina, relógio 3,33:1, exposição, atmosfera, quest
  secreta) → 4.15 (`HANDOFF_STAGE4_15_TIME_WARP.md`); blocos/itens/armaduras Anomalous, texturas geradas da instalação,
  ilhas a ~90% de mar e o Anomalous Pocket Watch → 4.15.6 (`HANDOFF_STAGE4_15_6_ANOMALOUS.md`); relíquias (RNG por
  cópia, três slots, visual no corpo) → Relic Framework (`HANDOFF_STAGE4_14_RELIC_FRAMEWORK.md`, guia
  `docs/RELIC_DEVELOPMENT_GUIDE.md`); consolidação dos PRs #55–#59, inventário animado de relíquias, pacotes de
  relíquias e a Experimental Relic Collection → 4.17 (`HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md`); Arcane UI (kit de
  pixel art, temas, componentes, seção Relics refeita, busca) → 4.17.1 (`HANDOFF_STAGE4_17_1_ARCANE_UI.md`, guia
  `docs/ARCANE_UI_GUIDE.md`); oito encaixes (3 primários + 5 secundários), acervo exclusivo, classificação de material,
  visibilidade e remoção do contador de derrotas → 4.18.0 (`HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`); maestria, fontes de XP,
anti-farm, desbloqueio de habilidades, especialização, escala de relíquias (dono `RELIC`), estágios visuais e contratos da
Forge → 4.18.1 (`HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md`); kit de onboarding,
  criador Arcane Mirror, roleta Arcane Ritual of Origin (roda inalterada), santuário elemental e perfis visuais dos
  Elements → marco visual depois da 4.18.0 (`HANDOFF_VISUAL_ARCANE_ONBOARDING.md`).
- Arcane Forge (bancada física, receitas, prévia determinística, transação, diário, fases/âncoras placeholder) →
  `docs/handoffs/HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`.
- Dimension Rifter (bancada, tela própria, destinos, códigos, requisitos, diário, viagem, limites WorldForge/Calamidade)
  → `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1.md`; Material Resonance, perfis de geração, códigos `RFT`, gerador
  experimental → `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2.md`; isolamento de destinos, regiões/quarentena, versão do
  algoritmo de terreno, resolvedor v2 e medições → `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`, guia `docs/DIMENSION_RIFTER.md`, roadmap Phases 1–7
  `docs/DIMENSION_RIFTER_ROADMAP.md`.
- **Roadmap** (funcionalidades futuras, só registro — não implemente sem pedido): [`docs/ROADMAP.md`](docs/ROADMAP.md).
  Evolução das relíquias (Etapas 4.18.0–4.18.4, decisões do dono e pontos de entrada): [`docs/RELIC_EVOLUTION_ROADMAP.md`](docs/RELIC_EVOLUTION_ROADMAP.md).
- Os handoffs são históricos: quando contradizem este arquivo ou o código, vale o código e este arquivo.
