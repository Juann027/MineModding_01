# AGENTS.md — RespectCraft

As regras completas estão no [`CLAUDE.md`](CLAUDE.md); este arquivo é o resumo. Em caso de dúvida, vale o `CLAUDE.md`.

- **Marca:** **RespectCraft** em tudo (Etapa 4.7.1): mod id e namespace `respectcraft`, pacote `com.respectcraft`,
  comando único `/respectcraft` (ramos `anim`, `test`, `realm`, `warp`, `relic`, `rifter`…), configs `respectcraft-*-server.toml`. O nome antigo só fica em
  handoffs históricos; não o reintroduza nem como alias. Mundos anteriores à 4.7.1 não são compatíveis.
- **Stack:** Minecraft 1.21.1, NeoForge 21.1.x (só APIs 21.1), Java 21, GeckoLib 4.9.3, SmartBrainLib 1.16.11 (sem uso no código desde a 4.9.1),
  Rimulib 1.3.0 (Etapa 4.8; CurseMaven, não embutido; `mc1211.client.api` só em `client`), Calamidade_Awakening 0.16.9
  (Etapa 4.10; aceita `[0.16.9,0.17.0)`; obrigatório, jar fixado por commit (`calamidade_url`) em `libs/` com SHA-256, não embutido; `api.v1.client` só em `client`).
  Sem UI Lib/Architectury e sem dependências novas sem pedido.
- **Comece por** `README.md`, `CLAUDE.md` e só os arquivos do pedido. Não faça auditorias gerais. Handoffs em
  `docs/handoffs/` (índice no `README.md` de lá): leia só o do sistema que a tarefa toca.
- **Servidor autoritativo:** o cliente envia intenções; cada dado tem um único serviço dono (`ProfileService`,
  `ConsumableService`, `PlayerAnimationService`, `CharacterAppearanceService`, `RelicService`; o `DefeatCounter` saiu na Etapa 4.18.0). Estenda o que existe.
- **Separação de lado:** `net.minecraft.client.*` só dentro de `com.respectcraft.client`.
- **Saves:** não renomeie ids persistidos (attachments, chaves de `persistentData`, ids de origens, Elements, atributos,
  habilidades, itens e entidades). Id aposentado → alias em `profile.LegacyOriginIds` + `SelfTest`.
- **Core Rebirth (Etapa 4.14):** o Core não tem conteúdo adulto (nem oculto ou desativado); isso será um addon
  opcional separado, que depende do Core (nunca o contrário). Não reintroduza Coom/Bexiga/Intestino, Specialities de
  fetiche, Birth Traits (removidos todos na 4.14.1), elegibilidade por corpo ou ícones 🍆💦. Guia de extração:
  `docs/handoffs/HANDOFF_STAGE4_14_1_FINAL_CLEANUP.md`.
- **Personagem:** atributos (`CharacterAttribute`) e Element são sistemas separados; a Emoção (e o pacote `needs`)
  saiu na Etapa 4.16.1 (attachment `respectcraft:needs` só como lápide que descarta o save antigo). Status efetivo
  (resistências, imunidades/absorção, passivas, temporários) só por `status.StatusProviders` (addons:
  `StatusProviders.register`; passiva nova descreve a si mesma por `PassiveDef.status`). A
  roleta sorteia só um `Element` e os atributos; o corpo do criador não participa do sorteio. Ela sorteia um `Element`
  (registro `Elements`, aberto a addons; 18 no Core; raridade Mythic = antiga BONER); Elements não têm efeito ainda.
  Fichas antigas migram por `profile.CoreRebirthMigration` (raridade preservada). A roda tem fatias iguais (só
  visual) e mostra as chances reais do servidor (`ElementOddsSync`). `birth_traits`, `hidratacao` e `energia` de saves
  antigos são ignorados na leitura (Etapa 4.14.1).
- **Escala por atributos (Etapa 4.16.2):** pacote `scaling` (guia `docs/ATTRIBUTE_SCALING_GUIDE.md`). Cada habilidade,
  passiva, ativa ou finalização declara as próprias propriedades escaláveis (`.scaling(...)`, `ScalingRegistry`); valores
  só pela avaliação pura sobre a ficha (`ScalingEvaluator`/`ScalingCache`), fixados na ativação para ativas/finalizações
  e dinâmicos (cacheados) para passivas. Menu K e Body & Status descrevem com `ScalingText` (sem conta da interface).
  Lábia e os seis consumíveis da Emoção saíram (reembolso/alias de registro).
- **Idioma:** texto visível ao jogador em inglês, só em `en_us.json` (não recrie `pt_br.json`). Código, comentários,
- **Saves:** não renomeie ids persistidos (attachments, chaves de `persistentData`, ids de origens, Specialities, atributos,
  necessidades, habilidades, itens e entidades). Id aposentado → alias em `profile.LegacyOriginIds` + `SelfTest`.
- **Personagem:** atributos (`CharacterAttribute`), necessidades (`Need`; ativas = Coom, Bexiga, Intestino, Emoção;
  Hidratação/Energia são legadas e inativas) e traços de nascimento (`BirthTrait`) são sistemas separados. Origem/Speciality não
  é traço; Specialities não têm efeito (Etapa 4.7). A roda da roleta tem fatias iguais (só visual) e mostra as chances reais
  do servidor (`SpecialityOddsSync`, Etapa 4.7.1). Traço sem efeito aprovado não ganha bônus. Elegibilidade (`BirthTrait.Eligibility`) só filtra sorteios novos
  pelo corpo do criador; traço gravado nunca é apagado (Etapa 4.6).
- **Idioma:** texto visível ao jogador em inglês, em `en_us.json` (completo); `pt_br.json` existe só com as chaves da Etapa 4.14 (missões/avisos V2), o resto cai no inglês. Código, comentários,
  docs e ids continuam como estão.
- **Tema:** eleições, política, partidos, mandatos, urna, economia e símbolos nacionais foram removidos; não
  reintroduza sem pedido explícito.
- **Leão do Fim removido (Etapa 4.9.1):** entidade, ovo, `/leaodofim`, assets e scripts saíram; não reintroduza. Testes
  de finalização com mob usam zumbis vanilla; o `SelfTest` usa o id fictício `respectcraft:test_rig_mob`.
- **Efeitos de finalização (Etapa 4.10):** pacote `fx`; `FinisherFx` é o único dono (HERO da cena, golpes e quedas nos
  marcadores, atmosfera de chefe, stop no abort/release no fim). `FinisherDef.fx()` opcional (sem ele, partículas
  vanilla). Câmera e tremor continuam só da `CinematicCamera` (nada de `film`/`shake` do Calamidade). Shaders e
  `AddonLayers` só em `client.fx`. Gancho GeckoLib `calamidade:<efeito>` (`GeoFxKeyframes`, servidor) e
  `SkillEffect.VISUAL_FX` são só infraestrutura.
- **Avisos e caça a recompensa (Etapa 4.11):** `notice.HoloNotices` é o único caminho de um aviso holográfico
  (cartões na tela `HoloToasts` + seção Alerts do menu K) e `notice.NoticeFx` o único dono dos faróis de aviso no
  Calamidade. Fontes: chefe que aparece/derrotado (sem recompensa), portal do Nether aceso, chegada ao Inverted Realm,
  caça a recompensa; API pronta para chefes/portais/eventos futuros. `bounty.BountyService` é o único dono do quadro
  (`BountyBoard`, SavedData `respectcraft_bounties`): recompensa = itens da mão principal, paga ao caçador que aceitou
  quando o alvo morre (finalização só com `SUCCESS`), devolvida no cancelamento/expiração. Menu K com sete seções (Alerts e Bounty Hunt no fim).
- **Finalizações (Etapa 4.8):** cada participante usa o próprio rig (`FinisherParticipants`, `EntityFinisherClip`);
  sessão sempre com um jogador; sem contador de derrotas no Core (Etapa 4.18.0); `BossDefeatEvent` é só preparação (nada concedido).
- **Execuções e chefes (Etapa 4.10.1):** cena concluída = um golpe final real (`FinisherExecution`, dano comum
  `respectcraft:finisher_execution`: loot, XP, estatísticas, totem, PvP e proteções do Minecraft); cancelamento nunca
  executa; `SUCCESS` só com morte confirmada. **Regra permanente:** chefes (`c:bosses` ou `respectcraft:bosses`) morrem
  normalmente em combate, mas só a finalização **exclusiva** deles (`FinisherTargeting.exclusiveTo`) pode executá-los;
  finalizações comuns são recusadas no servidor antes da cena (também no comando de admin). Nenhum chefe ou exclusiva
  existe ainda: não invente.
- **Multiplayer (Etapa 4.10.2):** validado com dois clientes reais; servidor parando encerra as cenas
  (`FinisherTestMechanic.onServerStopping`, `CANCELLED (server stopping)`) e limpa o estado estático.
- **Menu K (Etapas 4.8.1, 4.8.4-A, 4.8.4-B e 4.8.4-C):** holográfico em `client.holo`, núcleo `HoloMenu`. Padrão = **no mundo**
  (`HoloWorld`: placas paradas no mundo, jogador anda/pula/olha; K invoca/dispensa, R chama de volta; sem `Screen`).
  Clique/arrasto/roda pela mira (Alt segurado = modo cursor) via `HoloWorldInput`: o dono do botão é decidido no aperto
  e nada atravessa uma placa para o mundo (sem ataque, mineração, uso, balanço ou troca de slot). A
  tela `HoloCharacterScreen` é só reserva temporária (`mode = "SCREEN"`). Criador (só Body; cabelo saiu na 4.16.1) e
  roleta são janelas holográficas do mesmo arco (`CreatorView`, `RouletteView`); no modo mundo as telas antigas nunca
  abrem. Lógica sem desenho única: `AppearanceDraft`, `RouletteSession`/`ui.RouletteMachine`. A árvore de habilidades é a seção Skills.
  Os antigos `CharacterHubScreen`/`SkillTreeScreen` não existem mais.
- **Time Warp (Etapa 4.15):** dimensão `respectcraft:time_warp` separada do Inverted Realm (mundo/biomas/estruturas em
  dados; `dimension.timewarp` no código). Viagem pelo relógio (segurar usar 3 s) com escala só por
  `DimensionType.getTeleportationScale` (coordinate_scale 3,33), exposição em `persistentData["respectcraft_time_warp"]`,
  avisos só por `HoloNotices`, peças de estrutura com seed próprio e sem acesso a `Level` na geração. Detalhes no
  `CLAUDE.md` e em `docs/handoffs/HANDOFF_STAGE4_15_TIME_WARP.md`.
- **Anomalous (Etapa 4.15.6):** blocos/itens `respectcraft:anomalous_*` do Time Warp; texturas geradas no cliente a
  partir do Programmer Art da instalação (nada de PNG da Mojang no repositório/jar); dados gerados por
  `tools/anomalous/make_content.py` (`--check` no CI). A viagem usa o `respectcraft:anomalous_pocket_watch` (GeckoLib),
  não o relógio vanilla. Handoff `HANDOFF_STAGE4_15_6_ANOMALOUS.md`.
- **Inverted Realm (Etapa 4.9, MVP):** dimensão/bioma/features em dados (`data/respectcraft/dimension*`, `worldgen/`),
  código só em `dimension` (`/respectcraft realm enter|leave|check`) e `client.dimension` (céu). Sem portal. Madeira
  Retorcida em `block.wood` (`ModBlocks` + `ModItems`); agua-vivas passivas (`AguaVivaEntity`), sem combate inventado.
- **Animações:** dados em `PlayerAnimations`; `.bbmodel` em `model_sources/player/`; respeite
  `tools/player_anim/master.json` e nunca use `export.py --force` sobre edições do Blockbench.
- **Validação:** `./gradlew build`, `bash .github/scripts/server-smoke-test.sh` e (shaders fx) `python3 tools/fx/check_shaders.py`;
  regras puras novas no `SelfTest`.
  Nunca diga que compilou ou testou sem rodar os comandos.
- **Entrega:** branch própria, PR para a `main`, merge só com CI verde (fluxo completo no `CLAUDE.md`).
- **Roadmap:** funcionalidades futuras em [`docs/ROADMAP.md`](docs/ROADMAP.md) — só registro, não implemente sem pedido.
- **Rigs customizadas (Etapa 4.12):** pacote `rig` (famílias por manifesto `.rig.json`, bindings por entidade,
  `CustomRigRegistry`, `RigVisuals` para partes, `RigSockets`), `FinisherRigs`/`FinisherEligibility` no Finisher Engine,
  renderer genérico `client.rig`, fixtures `dev_rig_mannequin_a/b`, comando `/respectcraft rig`. Kit externo em
  `rigkit/` (template `.bbmodel`, contrato, prompt) e ferramentas em `tools/rigkit/` (gerador, validador, testes, ZIP).
- **Morango (Etapa 4.13.1):** `respectcraft:strawberry`, primeiro mob da família feito com assets externos (arquivos
  do artista sem regeneração; fonte em `model_sources/rig/strawberry/`). Vítima de finalizações, sem spawn natural.
- **Finisher Scene Authoring Kit (Etapa 4.13.2):** `scenekit/` (templates conjuntos jogador × CustomRig/PvP, contrato,
  guias) e `tools/scenekit/` (`compose_scene.py`, `split_scene.py`, gerador protegido, testes, ZIP). Ferramenta externa:
  nada roda no jogo; a cena de teste `respectcraft:dev/authoring_demo` (manequim B) usa os clips separados.
- **Relíquias (Relic Framework):** pacote `relic` (definições JSON em `data/<ns>/relics/`, cópia = Data Component
  `respectcraft:relic`, acervo = attachment `respectcraft:relics`, 3 primários + 5 secundários desde a 4.18.0, acervo exclusivo com fila pendente; handoff `HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`). `RelicService` é o único dono; regras puras
  no `RelicSelfTest`; visual no corpo por `client.relic.RelicRenderLayer`; seção Relics do menu K. Rolagens nunca são
  sorteadas de novo. Guia: `docs/RELIC_DEVELOPMENT_GUIDE.md`; assets dos protótipos por `tools/relic/make_relic_assets.py`.
  Etapa 4.17: pacotes de relíquias (`data/<ns>/relics/packs/`, desligáveis em `respectcraft-relics-startup.toml`), a
  Experimental Relic Collection gerada por `tools/relic/import_pack.py relic_packs/experimental` (`--check` no CI; não
  edite os gerados), inventário em grade + vitrine 3D na seção Relics; relíquia nova = dados, nunca código na view.
  Handoff: `docs/handoffs/HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md`. A 4.18.0 (3+5 encaixes, acervo
  exclusivo, classificação de material, remoção do contador de derrotas) está implementada. A 4.18.1 (maestria: curvas,
  fontes de XP declaradas com anti-farm, patentes, portões, desbloqueio de habilidades, especialização, modificadores de
  progresso, escala por atributo pelo dono `RELIC` do `scaling`, estágios visuais, aba Growth; fixtures
  `respectcraft:dev/mastery/*`) foi consolidada na `main` pela 4.18.1.1 (criativo sem XP, teto por alvo gravado por cópia,
  `EquippedSync`), sem release: handoff `HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md` (seção 11).
  A 4.18.2 (Arcane Forge: bancada física 1×2, receitas em dados, prévia determinística, transação num tick com diário,
  placeholders) está implementada: handoff `HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`. As próximas (4.18.3 fusão
  cinematográfica, 4.18.4 sinergias) são só plano em `docs/RELIC_EVOLUTION_ROADMAP.md`.
- **Unlock & Progression (Stage 4.19):** package `unlock` (pure rules in `unlock.rules`, data `data/<ns>/unlockable/`,
  attachment `respectcraft:unlocks`, `UnlockService` is the single owner). Finishers are the first consumer; no gameplay
  unlockables are shipped. Guide `docs/UNLOCK_GUIDE.md`, handoff `docs/handoffs/HANDOFF_STAGE4_19_UNLOCK_PROGRESSION.md`.
- **Finisher Selection & Loadout (roadmap item 4, stacked on 4.19):** package `finisher.loadout` (`FinisherLoadoutService`
  is the single owner; attachment `respectcraft:finisher_loadout`). Random/Preset/Manual only against player victims.
  Handoff `docs/handoffs/HANDOFF_FINISHER_SELECTION_LOADOUT.md`.
- **Dimension Rifter (Phase 1):** pacote `rifter` (bloco 1×2 + block entity com a fase da animação, destinos em dados
  `data/<ns>/rifter_destination/`, códigos `DestinationCodes`, requisitos extensíveis `RifterRequirement`, diário
  `respectcraft:rifter_journal`), `RifterService` é o único dono (viagem, varredura, autorização, retorno, consumo só
  depois do teleporte confirmado); tela própria `client.rifter.DimensionRifterScreen` (fora do menu K) desenhada do kit
  `ui_kits/dimension_rifter_v1/source/`; `tools/rifter/import_assets.py` é o único caminho dos assets (`--check` no CI).
  Guia `docs/DIMENSION_RIFTER.md`, roadmap `docs/DIMENSION_RIFTER_ROADMAP.md`, handoff
  `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1.md`.
- **Dimension Rifter Phase 2 (Material Resonance):** materiais/arquétipos/famílias de bioma são **dados**
  (`rifter_material`, `rifter_archetype`, `rifter_biome_family`), resolvidos pela função pura `rifter.resonance.ResonanceResolver`
  num `GenerationProfile` imutável e versionado, guardado uma vez por mundo (`RiftProfileStore`, SavedData
  `respectcraft_rift_profiles`; o diário guarda só `respectcraft:rift/<código>`). Perfil guardado nunca é recalculado.
  Gerador experimental `rifter.worldgen` (nível pré-registrado `respectcraft:rift_experimental`, uma região de 2048 blocos por
  perfil viajado, alocada só na primeira viagem; nada de registro de dimensão em tempo de execução). Toda propriedade diz
  quem a usa (`ResonanceProperty.Use`); não apresente propriedade registrada/reservada como mecânica. Pré-visualização nunca
  consome nem sorteia de novo; materiais só saem depois do commit. Testes em `ResonanceSelfTest`; handoff
  `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2.md`.
- **Dimension Rifter Phase 2.1:** destinos procedurais são lugares compartilhados; descoberta/autorização/diário são
  individuais. `rifter.RiftIsolation` mantém cada jogador numa região alocada, fora de quarentena e desbloqueada no **próprio**
  diário (verificação O(1) a cada 10 ticks + login/renascimento/chegada; nunca mata nem tira itens). Regiões por
  `RiftRegionTable` (slots atômicos com os workers; terreno nunca sob perfil errado); nada é apagado nem reciclado sozinho
  (entrada ilegível/conflito/algoritmo desconhecido = quarentena). Versão do resolvedor (`GenerationProfile.VERSION`, 2) ≠
  versão do algoritmo de terreno (`RiftTerrain.ALGORITHM`, 1, gravada por região e presa por impressões digitais no self-test):
  mudou chunks = número novo, o antigo fica. Handoff `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`.
- **Arcane UI (Etapa 4.17.1):** kit original intocado em `ui_kits/arcane_v1/source/`; `tools/arcane/import_kit.py` é o
  único caminho para `textures/gui/arcane/` + `arcane/catalog.json` (`--check` no CI; não edite os gerados). Temas =
  dados (`assets/<ns>/arcane/themes*.json`); núcleo puro em `ui.arcane` (no `ArcaneSelfTest`); desenho só em
  `client.holo.ArcaneDraw` (cada componente devolve `false` sem o kit e a view desenha a reserva procedural); cache
  `client.holo.ArcaneSkin`. Guia `docs/ARCANE_UI_GUIDE.md`; handoff `docs/handoffs/HANDOFF_STAGE4_17_1_ARCANE_UI.md`.
- **Arcane Onboarding & Elemental UI (marco visual depois da 4.18.0, sem número de etapa):** segundo kit intocado em
  `ui_kits/arcane_onboarding_v1/source/`, importado pelo mesmo `import_kit.py`; perfis visuais de Element, revelação
  por raridade e barras por atributo são dados (`arcane/presentation.json`, `ui.arcane.ArcanePresentation`); a roda da
  roleta e as chances do servidor não mudam. Handoff `docs/handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md`.
