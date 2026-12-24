# Handoff — Etapa 4.18.3: Cinematic Relic Fusion

Status: implementada (sem release; `mod_version` inalterada). Continua a Arcane Forge física da 4.18.2: a fusão já
aplicada no servidor vira uma **cena** sobre a bancada, vista por todos por perto. A transação, o diário, a prévia e as
regras de segurança da 4.18.2 **não mudaram**: a cena começa depois do commit e nunca decide nada.

## 1. Arquitetura

| Peça | Arquivo | Papel |
|---|---|---|
| Perfil | `relic.forge.fusion.FusionProfile` | dados de uma apresentação: família, tempos (beats), coreografia (`Pattern`), sigilo, feixes, cores, partículas, sons, clarão, intensidade |
| Catálogo | `relic.forge.fusion.FusionProfiles` | lê `assets/respectcraft/arcane_forge/fusion_profiles.json` do jar (os dois lados, como as âncoras); desconhecido = `respectcraft:arcane` |
| Linha do tempo | `relic.forge.fusion.FusionTimeline` | **pura**: present → converge → resonate → impact → reveal → linger; escala da receita (0.5–3), +3 ticks de convergência por ingrediente, teto 30 s |
| Coreografia | `relic.forge.fusion.FusionChoreography` | **pura**: pose de cada relíquia, do resultado, energia do núcleo, sigilo, choque e clarão por tick (sem aleatoriedade; `motion` 0 = movimento reduzido) |
| Cena | `relic.forge.fusion.FusionScene` | pacote: posição, perfil, escala, tick do commit, linha do tempo, fase, aparência das cópias (definição, semente cosmética, qualidade, estágio visual, consumida/retida), resultado e nível |
| Receita | `ForgeRecipe.Presentation` | campo opcional `presentation: { profile, scale }` (padrão `respectcraft:arcane`, 1.0) |
| Bancada | `ArcaneForgeBlockEntity.beginFusion` | `fusing`/`revealing`/`completed` duram o que a cena dura (transitório: recarga já leva a `completed`) |
| Serviço | `ForgeService.presentFusion` | depois do commit: monta a cena (aparência lida **antes** do commit), manda a quem acompanha o chunk e publica o evento |
| Evento | `ForgePresentationEvent` (`PhaseChanged`, `FusionStarted`) | fronteira de apresentação (como o `RifterPresentationEvent`): informativo, sem cancelamento |
| Calamidade | `fx.ForgeFusionFx` | **único dono** dos efeitos do Calamidade da Forge: no impacto (`fusing` → `revealing`), clarão de luz, anel que corre pelo chão e pilar curto nas cores do perfil, `boundTo` a bancada; sem `film`/`shake`/câmera |
| Rede | `network.ForgeNetworking.Scene` (`respectcraft:forge_scene`, registrador `"2"`) | servidor → clientes que acompanham o chunk; o gancho do cliente é registrado pelo lado do cliente (`ForgeClientCache.sceneSink`) |
| Cliente | `client.forge.FusionScenes` | uma cena por bancada; relógio do mundo (quem chega no meio entra no meio); sons por momento; partículas por família; pular; fecha a tela da própria fusão |
| Cliente | `client.forge.FusionSceneRenderer` | desenho no renderer da bancada: sigilo do chão (anel de runas + desenho da família), feixes, núcleo, relíquias (`RelicModelPainter`; sem modelo 3D = o item/ícone dela), onda de choque, resultado com halo da raridade e rótulo, clarão |
| Config | `client.forge.ForgeClientConfig` (`respectcraft-forge-client.toml`) | `scenes`, `quality` (LOW/MEDIUM/HIGH), `flashes`, `sounds`, `watch`, `label`; movimento reduzido vem do `HoloConfig` |
| Comando | `ForgeCommands` | `/respectcraft forge scene <pos> <perfil> [n] [escala]` (permissão 2): cena de **demonstração** sem copia nenhuma (fixtures de desenvolvimento) |
| Testes | `ArcaneForgeSelfTest.fusion` | perfis das 9 famílias, ids de som/partícula no registro vanilla, linha do tempo, coreografia de todos os perfis (origem → convergência/origem, resultado em `fx_result`, sem NaN, com e sem movimento), receitas, pacote |

## 2. Famílias (coreografia distinta, não só cor)

| Perfil | Coreografia (`pattern`) | Sigilo | Feixes | Partículas | Cena (3 relíquias, escala 1) |
|---|---|---|---|---|---|
| `respectcraft:arcane` | anel plano | runas | fio | enchant / end_rod | 7,8 s |
| `respectcraft:cosmic` | constelação (órbitas inclinadas) | estrela de 8 pontas | arcos | end_rod / firework | 10,4 s |
| `respectcraft:temporal` | relojoaria (saltos de 1/12, pares em sentido contrário) | relógio com ponteiros | fio | scrape / end_rod | 8,4 s |
| `respectcraft:divine` | ascensão (arco para cima) | halo | pilar + fios | wax_on / end_rod | 8,7 s |
| `respectcraft:demonic` | vórtice descendente | selo de 5 pontas | raios | flame / crimson_spore | 7,65 s |
| `respectcraft:technological` | grade (trechos retos) | circuito com trilha que acende | raios | electric_spark / wax_off | 6,95 s |
| `respectcraft:natural` | flor (rosa de 3 pétalas) | raízes | arcos | cherry_leaves / happy_villager | 8,4 s |
| `respectcraft:abyssal` | afunda/sobe de baixo da bancada | vazio (espiral) | arcos | sculk_soul / glow_squid_ink | 9,6 s |
| `respectcraft:comedic` | quique (amassa e estica) | runas | nenhum | note / happy_villager | 6,85 s |

Sons = eventos vanilla por momento (o self-test confere que existem). Fixtures: `mastery_infusion` → arcane 1.0,
`ember_refinement` → demonic 0.8, `starlit_synthesis` → cosmic 1.6 (fusão "excepcional", mais longa).

Perfil novo = entrada no JSON (pode usar `extends`); família/coreografia nova = valor no enum + caso em
`FusionChoreography`/`FusionSceneRenderer` (o self-test passa a cobri-la sozinho).

## 3. Regras

- A cena é só apresentação: o resultado já está no acervo; quebrar a bancada, pular, desligar as cenas, sair de perto ou
  deslogar nunca mudam nada. A bancada continua ocupada (`presenting`) até `completed` acabar, como na 4.18.2.
- Servidor: nada por tick além da máquina de fases que já existia. Um pacote por fusão, para quem acompanha o chunk.
- Cliente: estado só visual, limpo no logout; nenhuma alocação de framebuffer, shader ou passada nova (só `RenderType`
  vanilla: `lightning` e `entityTranslucentEmissive`). Partículas seguem a opção vanilla e a qualidade do preset.
- Acessibilidade: movimento reduzido (menu K) tira giro, tremor, sobressalto e clarão e corta partículas pela metade;
  `flashes = false` tira o clarão; `scenes = false` deixa só o clip da bancada; "Skip scene" na tela da bancada pula
  só para quem clicou. A câmera nunca é mexida.
- Calamidade: só `ForgeFusionFx` (API já usada pelo `NoticeFx`: `Effects.register/timeline/beams/lights/start`,
  `Placement.boundTo`, conferido com `javap` no jar 0.16.9). Recusado pelos limites = cena sem a luz do mundo.

## 4. Testes e evidências

- `./gradlew build`; teste de fumaça (`forge check` agora diz `9 fusion profiles`; `forge scene ~ 302 ~
  respectcraft:cosmic 4 1.5` responde `4 relics`); `/respectcraft selftest` OK (inclui `ArcaneForgeSelfTest.fusion`);
  `import_kit.py`, `make_content.py`, `make_relic_assets.py`, `import_pack.py`, `make_placeholder_assets.py`,
  `make_sigils.py` com `--check`.
- Cliente real (Xvfb 1280×720, um jogador; `docs/evidencias/stage4_18_3/`): as nove famílias com 3 relíquias em quatro
  momentos (convergência, fim da ressonância, impacto, revelação) — `01`/`02`; fusão de verdade pela tela (Starlit
  Synthesis: prévia 62% → confirmar fecha a tela → cena cosmic 1,6× → servidor registra 2 consumidas, 1 retida) — `07`,
  `03`; ícones de materiais e o modelo 3D do resultado com rótulo "New relic · Quality 61% · Lv 1" — `04`; Skip — `05`;
  impacto com e sem movimento reduzido — `06`.
- Não testado em cliente real: segundo observador entrando no meio da cena, troca de dimensão durante a cena, presets
  LOW/MEDIUM, `scenes = false`, alto contraste (cobertos por código; o relógio do mundo é o mesmo dos clips da bancada).

## 5. Limitações

- Arte provisória: a bancada ainda é o placeholder da 4.18.2; as cenas usam sprites existentes (`rune_ring`, `orb`) e
  partículas vanilla. O modelo final do dono só precisa manter as âncoras `fx_*`.
- O resultado sempre aparece com o halo da raridade dele (não da família); sem trilha sonora própria (sons vanilla).
- Quem começa a acompanhar o chunk depois do commit não recebe a cena (vê só o clip da bancada).
- Sem câmera cinematográfica (a bancada nunca mexe na câmera); sem efeitos dentro do menu K.
- Só fixtures `dev_only`; nenhuma receita de produção, economia, chance de falha ou conteúdo de franquia.
