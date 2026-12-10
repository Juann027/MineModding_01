# Handoff — Dimension Rifter Phase 1.1: validação, consolidação e release 0.6.0

Trilha paralela às etapas 4.18.x (não as invalida). Base: branch `claude/relaxed-knuth-uyrct5` (Phase 1, `ce23737`) sobre a
`main` `933a932`; trabalho em `claude/nice-bell-vohhck`. Versão `0.6.0` — Dimensional Awakening (pre-release de
desenvolvimento). Roadmap das Phases 1–7: [`../DIMENSION_RIFTER_ROADMAP.md`](../DIMENSION_RIFTER_ROADMAP.md). Guia:
[`../DIMENSION_RIFTER.md`](../DIMENSION_RIFTER.md). Evidências (capturas de clientes reais):
[`../evidencias/rifter_phase1_1/`](../evidencias/rifter_phase1_1/).

## 1. Auditoria do repositório

- `main` sem mudanças depois de `933a932`; a branch da Phase 1 estava 5 commits à frente e 0 atrás (sem conflitos).
  Nada mais novo a preservar; os sistemas listados no pedido (relíquias 4.18.0, onboarding, criador, roleta, Elements,
  escala, quests, finalizações, Time Warp, Inverted Realm, coleção experimental) não foram tocados além do `Ui.wrap`.
- Calamidade_Awakening: a `main` dele e a última tag estão na 0.14.0; 0.17.0–0.17.2 só em branches; o RespectCraft
  continua fixado na **0.16.9** (`[0.16.9,0.17.0)`, jar pelo commit `92010fb`). Nada foi atualizado nem alargado
  (pré-requisitos de uma subida no roadmap, Phase 6).
- WorldForge Studio 1.2.0: exportação = datapack (pack_format 48) + `manifest.json` com SHA-256, sem recarga a quente;
  "Terrain Recipes" ainda não existem; o addon Calamidade dele mira a 0.17.1. Opções da Phase 3/4 no roadmap (sem
  escolha: decisão do dono).

## 2. Defeitos encontrados e corrigidos

| # | Defeito | Correção | Regressão |
|---|---|---|---|
| 1 | Duas sessões que miravam o mesmo chunk usavam o **mesmo ticket** (vanilla funde tickets de mesmo tipo/nível/posição/valor); a primeira a terminar soltava o da outra | Valor do ticket = UUID do jogador (`RifterArrival.TICKET`, `RiftSession.ticketOwner`) | `RifterSelfTest` (comparador distingue jogadores); dois clientes chegando no mesmo chunk do Nether |
| 2 | Quebrar a metade de **cima** à mão em Sobrevivência derrubava a bancada (a de baixo caía pela atualização de vizinho, sem checar ferramenta) | `playerWillDestroy` da metade de cima só derruba com `canHarvestBlock` e remove a de baixo com flag 35 | `/respectcraft rifter verify` (FakePlayer: mão 0 / picareta de ferro 1, as duas metades) no teste de fumaça |
| 3 | O refresh automático da tela (5 s) usava o limitador das ações; um clique logo depois falhava "too fast" | Limitador próprio `refreshLimiter` | `RifterSelfTest` |
| 4 | Servidor parando não encerrava sessões (o guia dizia que sim) | `RifterService.onServerStopping` | `/stop` com duas preparações ativas (cliente real) |
| 5 | Com a tela aberta o inventário do cliente não era sincronizado (menu sem slots): chave/pérola recebidas não apareciam | `DimensionRifterMenu.broadcastChanges` espelha os slots alterados do próprio jogador (pacote `-2`, o mesmo do pick-block) | Cliente real: pérolas 1 → 3 com a tela aberta (`19_inventory_sync_fix.jpg`) |
| 6 | Sem tela utilizável (bancada quebrada por outro jogador, fora do alcance) o motivo da falha não aparecia | `fail` manda o motivo para a barra de ação quando o menu não está válido | Código; o caso foi visto antes da correção (Ana não recebia mensagem) |
| 7 | Código de destino selado/procedural/não instalado mostrava "ROUTE AUTHORIZED" | Cabeçalho "SIGNAL RECORDED" (`rifter.ui.preview_recorded`) | Cliente real com `W4RP-ECH5` antes da correção |
| 8 | `Ui.wrap` (comum, cartões de aviso) colava as linhas quebradas sem o espaço na última linha com reticências ("isupsid…") | A sobra é cortada do texto original | Cliente real (aviso de chegada ao Inverted Realm) |

## 3. Matriz de aceitação

Ambiente: servidor dedicado de desenvolvimento (`runServer`, mundo plano, `online-mode=false`) e clientes reais
(`runClient`) em Xvfb + llvmpipe (renderização por software). Ana: 1920×1080, GUI 4 (e janelas de 1280×720 e 700×500);
Bia: 1280×720, GUI 2. **Testado** = feito com clientes reais e conferido no servidor (journal, inventário, posição, NBT do
block entity). **Código** = conferido só por leitura/regra pura. **Não verificado** = não executado.

### Bancada e animações

| Item | Estado | Resultado |
|---|---|---|
| Colocação 1×2, quebra, um drop, sem metade órfã | Testado (smoke + verify) | OK (mão 0 / picareta 1 nas duas metades) |
| Render único + emissivo à noite | Testado | OK (`01_workstation_night.jpg`) |
| 9 fases (dormant … rift_closing) | Testado (`/respectcraft rifter anim`) | OK, quadros distintos (`02_nine_animation_phases.jpg`) |
| Transições em viagem real (interact → scanning → access_granted → rift_opening → chegada) | Testado | OK (`04_nether_travel_sequence.jpg`) |
| Outro jogador vê a fase (sincronização) | Testado | OK (`07_mp_other_player_sees_interact_phase.jpg`) |
| Abrir a tela nunca viaja | Testado | OK |
| Reinício do servidor com preparação ativa | Testado | Bancadas voltaram `phase 0`, `hold -1` (sem trava) |
| Descarregar/recarregar chunk com a bancada ocupada | Não verificado separadamente | O reinício cobre a leitura do disco; fases ocupadas não sobrevivem (por desenho) |

### Tela (Arcane Dimensional GUI)

| Item | Estado | Resultado |
|---|---|---|
| Navigation / Discovery / Journal / Authorization | Testado | OK |
| Layout padrão GUI 4 (1080p), GUI 3 (1280×720), GUI 2 (1280×720) | Testado | OK (`03_…`, `18_…`) |
| Layout compacto (700×500, GUI 2) | Testado | OK, textos encurtados com dica (`17_compact_layout_gui2.jpg`) |
| Teclas 1–4, ←/→, ↑/↓, F (favorita), foco do campo de código | Testado | OK (dígitos vão para o campo quando ele tem foco) |
| Código digitado, colado (botão), minúsculas/espaços normalizados, inválido | Testado | OK (`09_…`, `10_…`) |
| Busca e lista do diário, favorita persistida | Testado | OK (`13_…`, `14_…`) |
| Dicas (tooltips) | Testado | OK |
| Movimento reduzido | Testado | Scanner parado (`21_reduced_motion_static.jpg`) |
| Narrador, recurso ausente (fallback do kit) | **Não verificado** | Sem áudio no ambiente; fallback só por código |

### Multiplayer (2 clientes reais, mesmo servidor)

| Item | Estado | Resultado |
|---|---|---|
| Dois jogadores com a tela da mesma bancada | Testado | OK |
| Viagem simultânea na mesma bancada | Testado | A segunda é recusada ("Another traveler is operating…"), nada consumido (`06_…`) |
| Duas bancadas viajando ao mesmo tempo para o mesmo chunk | Testado | Os dois chegaram (0.5, 98, 0.5 no Nether) |
| Varredura simultânea em duas bancadas | Testado | Os dois descobriram o Inverted Realm (`08_…`) |
| Outro jogador quebra a bancada durante a preparação | Testado | Viagem cancelada, operador fica, diário intacto |
| Operador morre / sai do alcance durante a preparação | Testado | Nada consumido (pérolas 2 → 2), nada gravado, trava solta |
| Operador desconecta durante a preparação | Código (`onLogout`) + `/stop` testado | Caminho real de logout não exercido com cliente |
| Diários independentes | Testado | OK (`journal clear` de um não muda o outro) |

### Viagem, retorno e falhas

| Item | Estado | Resultado |
|---|---|---|
| Nether: 1ª liberação consome 1 pérola; viagens seguintes não | Testado | OK (2 → 1, depois 1 → 1; visitas ×4) |
| Creative: requisitos conferidos, nada consumido | Testado | OK (3 → 3, liberado) |
| Inverted Realm por varredura e por `VRTX-7Q2M`; chave exigida e nunca consumida | Testado | OK; chegada segura (`11_…`) |
| Time Warp `W4RP-ECH5` | Testado | Registrado, **selado** (botão "Sealed", sem liberação) |
| Assinatura procedural (`PRC-Q98C-2WGC`, "Caelialis") | Testado | Registrada, persistida, sem viagem |
| Destino inseguro (fixture `rtest:void_drop`) | Testado | "No safe arrival point", nada gravado (`15_…`) |
| Mundo ausente (fixture `rtest:missing_world`) | Testado | "Not installed", botão desligado |
| Destino removido do datapack e devolvido | Testado | Some da tela, entrada do diário intacta; volta liberada |
| Abort | Testado | "nothing was consumed" (`16_…`) |
| `/stop` no meio de duas preparações | Testado | Nada consumido (Bia 2 pérolas), nada gravado, bancadas livres |
| Retorno pelo botão (inclusive a bancada de origem destruída) | Testado | Volta ao ponto exato de partida |
| Tether da chave: carga, interrupção ao andar, cooldown | Testado | OK |
| Retorno depois de reconectar + reinício do servidor | Testado | OK |
| Ponto de retorno obstruído | Testado | Chegada em cima da obstrução (`20_…`) |
| Dimensão do ponto de retorno ausente | Código | Recusa "not installed" |
| Tempo limite da preparação de chunks | Código | Limite de 180 s no ticket + tempo da sessão; não forçado com cliente |

### Regressão

| Verificação | Resultado |
|---|---|
| `./gradlew build` (0.6.0) | OK |
| Teste de fumaça do servidor dedicado (`/respectcraft selftest` com `RifterSelfTest`, `RelicSelfTest`, `ArcaneSelfTest`, `QuestSelfTest`, `RigSelfTest`; catálogo do Rifter; verify) | OK (`Teste de fumaça do servidor dedicado: OK`; Rifter 6 destinos, 0 inválidos, verify com mão 0 / picareta 1) |
| 15 verificações Python do CI (bbsync, export, shaders, sigilos, ícones, rigkit, scenekit, relíquias, pacote, Arcane, Rifter, Anomalous) | OK |
| Jar distribuível `respectcraft-0.6.0.jar` num servidor NeoForge 21.1.265 de produção (instalador oficial) com GeckoLib 4.9.3, SmartBrainLib 1.16.11, Rimulib 1.3.0 e Calamidade 0.16.9 | OK: carrega, `self-test: OK`, `rifter check`/`verify`/`codes` OK; sem Rimulib/Calamidade embutidos |
| Logs das três sessões de servidor | Sem exceção do mod; nenhum "Can't keep up" |

## 4. Desempenho observado (sem números inventados)

Só o que foi medido: cliente em llvmpipe (software), 1920×1080, distância 4, limite 30 fps → **28 fps** no F3 com a
bancada na tela (`22_f3_llvmpipe.jpg`). O servidor não registrou "Can't keep up" em ~40 min com dois jogadores,
viagens, varreduras, reinícios e datapack recarregado. Não houve medição de tick time nem de memória.

## 5. Limitações conhecidas

- Cooldowns de viagem/tether ficam na sessão (relog zera o da viagem; o da chave é o cooldown vanilla do item).
- O ponto de retorno é sempre a partida do último rift (ida e volta alternam).
- Falha do `ItemTransaction` depois da chegada só é registrada no log (o teleporte já aconteceu).
- No Creative a linha do requisito diz "consumed on unlock" embora nada seja consumido.
- Procedurais, WorldForge, progressão dimensional, ambientes e efeitos cinematográficos: roadmap (Phases 2–7).

## 6. Próximo marco recomendado

Phase 2 — Dimensional Progression (chaves por destino, catalisadores, gates, diário melhor, ligação com relíquias e
quests), depois de o dono decidir as perguntas abertas do roadmap (catalisadores, custo por viagem, modelo da Phase 3).
