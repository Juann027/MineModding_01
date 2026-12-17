# Changelog

Mudanças por etapa a partir da 4.17.1. O histórico anterior está nos handoffs (`docs/handoffs/README.md`) e nas notas de
release (`.github/release-*`). A versão do mod (`gradle.properties`) só muda quando uma release é pedida.

## Unreleased — Finisher Selection & Loadout (roadmap item 4, stacked on Stage 4.19, no release)

- Each player picks how their finisher is chosen against another player: Random (the old pick, default), Preset (up to
  four finishers; the very same Random draw when none fits the target) or Manual (a carousel before the invite; the game
  does not pause, combat input never answers it, and it never replaces another open screen).
- The loadout only chooses inside what the selection policy, the 4.19 unlock gate, skills, Element and rigs already
  allow. Mobs, NPC pools and bosses keep the server's choice; NPC-exclusive finishers never enter a preset.
- Manual answers are checked on the server (one per offer, 10 s, offered and still allowed), bound to the invite and
  checked again at accept.
- K menu section 10 "Finishers" (mode, preset, status per finisher); `/respectcraft loadout` commands; attachment
  `respectcraft:finisher_loadout` (kept on death); self-test and a dedicated-server probe in the smoke test.
- Names and short descriptions for the common finishers (`finisher.<ns>.<path>` and `.desc`, English and Portuguese);
  the Combo finisher had no name key.
- Handoff `HANDOFF_FINISHER_SELECTION_LOADOUT.md`. Stage number and the open decisions (handoff section 7) are the owner's.

## Unreleased — Stage 4.19: Unlock & Progression Framework (stacked on PR #75, no release)

- Data-driven unlockables in `data/<ns>/unlockable/` (category, target, requirements, `dev_only`), validated as a whole
  catalog with field-path errors (unknown category/target, one lock per target, cycles, missing references, limits).
- Pure rules package `unlock.rules` tested by `tools/unlock/run.sh` in CI (deterministic and property tests).
- Per-player ledger in the attachment `respectcraft:unlocks` (grants with source and time, boss marks), kept on death,
  synced to the client on login, respawn, dimension change, `/reload` and changes only.
- Requirements: `skill`, `quest`, `boss_defeat`, `boss_execution` (credited player only), `unlock`, `all`, `any`.
  New quest reward `unlock`; admin `/respectcraft unlock grant|revoke`. Grants are idempotent and permanent.
- First consumer: finishers. A locked common finisher is never picked or started for a player who has not unlocked it.
  No gameplay unlockables are shipped: every current finisher stays free.
- Commands `/respectcraft unlock list|validate|check|grant|revoke|rules|stats|probe`; dev-only fixtures (off by default)
  and a dedicated-server probe, plus a second server start in the smoke test to check persistence across a restart.
- Guide `docs/UNLOCK_GUIDE.md`; handoff `HANDOFF_STAGE4_19_UNLOCK_PROGRESSION.md`. Stage number and the open decisions
  (guide section 7) are pending the owner.

## Não lançado — Etapa 4.18.2: Arcane Forge (bancada física, sem release)

- Bancada `respectcraft:arcane_forge` (1×1×2, GeckoLib, receita de criação: ouro, ametista, bigorna, obsidiana) com tela
  própria pelo clique direito; o menu K não forja.
- Receitas em dados (`data/<ns>/arcane_forge/`): evolução/criação, consumo por ingrediente, razão de XP, herança de
  rolagens (keep/weighted/best/new), stats faltantes, fixos, especializações; protegida nunca consumida, equipada só com
  `allow_equipped`.
- Prévia determinística = resultado; transação num tick com diário `respectcraft:arcane_forge` (confirmação duplicada =
  uma saída); interrupções antes da confirmação não consomem nada.
- Nove fases de apresentação e sete âncoras `fx_*` para a 4.18.3; modelo/animações/texturas provisórios
  (`tools/forge/make_placeholder_assets.py`, `--check` no CI). Fixtures `respectcraft:dev/forge/*`.
- `/respectcraft forge check|recipes|journal|plan|anim`; `ArcaneForgeSelfTest`.

## Não lançado — Etapa 4.18.4: Relic Synergies, condições e recompensas por dados (PR #75, sem release)

- Motor de sinergias em Java puro (`relic.synergy`): condições `all`/`any`/`not`, contagem, `distinct`, par
  primária × secundária, ficha, Element e as condições de relíquia existentes; efeitos de stat, atributo e marca;
  empilhamento `additive`/`highest`/`multiplicative`/`diminishing` com teto suave e limites globais na config.
- Sinergias por datapack em `data/<ns>/relic_synergy/`, recarregáveis, com erro por campo; cache por jogador; só o
  servidor avalia; modificadores transitórios `respectcraft:relic/synergy/...`. Campo opcional `tags` nas relíquias.
- Condição `synergy` para habilidades por evento. Regras `relic_reward` (chefe derrotado, conquista) e recompensas de
  missão `relic`/`relic_pool`, nunca com relíquia `dev_only`. Nenhuma regra de sobrevivência incluída.
- Fixtures `dev_only` removíveis (pacote `synergy_dev`, 9 sinergias, 2 regras de exemplo) e comandos
  `relic synergy list|validate|inspect|rules|sim|probe`, `relic reward list|test`.
- Correção: relíquia sem estágio visual deixava os seletores de sinergia falsos no servidor (achado pelo probe).
- Revisão de QA (2026-12-16): tetos por atributo na config (`attribute_caps`, padrões conservadores, decisão pendente
  do Juan) e fator multiplicativo combinado preso entre 0,1 e 1 + teto (antes chegava a 4× ou caía a 1%);
  `max_health` sob condição de vida recusado na leitura; `dev_fixtures` desligado por padrão (o smoke liga e pula as
  conferências sem as fixtures); probe pelos handlers reais de tick, login e respawn; mensagens com caminho do campo.
- Guia `docs/RELIC_SYNERGY_GUIDE.md`; handoff `HANDOFF_STAGE4_18_4_RELIC_SYNERGIES.md`.

## Não lançado — Etapa 4.18.1.1: Relic Mastery Final Hardening & Consolidation (sem release)

- Jogador em criativo/espectador não ganha XP de relíquia por jogo (recusa `game_mode`); override de desenvolvimento
  `creative_xp` em `respectcraft-relics-server.toml` (padrão desligado).
- Teto por alvo (`per_target_cap`) gravado no jogador (attachment novo `respectcraft:relic_xp_guard`, limitado a 64
  entradas/uma hora), chaveado pela cópia: trocar de encaixe, relogar, reiniciar, mudar de dimensão ou morrer não o zera.
- XP de combate sincroniza só os oito encaixes (`EquippedSync`, ~3,4 KB) em vez do acervo inteiro (13,9 KB com 36
  guardadas); especialização manda um pacote em vez de dois. Protocolo de rede das relíquias `"4"`.
- `/respectcraft relic netstats [reset|<jogador>]` (diagnóstico de frequência e tamanho dos pacotes).
- Teste visual: openbox sem o atalho Alt+clique (o clique do modo cursor do menu K não chegava ao jogo); `wclick`/`wscroll`.
- Documentação: hardening, medições e contratos da 4.18.2 no handoff 4.18.1 (seção 11); direção provisória do dono para a
  Arcane Forge e política de placeholders no `RELIC_EVOLUTION_ROADMAP.md`.

## Não lançado — Etapa 4.18.1: Relic Mastery & Progression (consolidada na 4.18.1.1, sem release)

Framework de progressão por cópia de relíquia, só com conteúdo provisório. Sem mudança de `mod_version`; sem dependências.
Handoff `docs/handoffs/HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md`.

- **Curvas por dados:** `geometric` (padrão de antes), `linear`, `table`; `max_level` 1–100, XP total limitada,
  `xp_multiplier`, patentes com nome, portões (`gates`: nível segurado até escolher caminho ou cumprir condições).
- **Fontes de XP declaradas por relíquia** (só as cópias equipadas que declaram a fonte ganham): dano causado/sofrido,
  abates, dano/abate de chefe, uso de ativa, conquista, troca de dimensão, missão concluída (`QuestCompletedEvent` novo),
  e fontes de manipulador (`damage_prevented`, `heal_ally`, qualquer id). Anti-farm: intervalo, teto por minuto/hora/alvo,
  spawner, AFK (3 min), si mesmo/aliados/domados, tag `respectcraft:no_relic_xp`, invulneráveis, criativo, recursão.
- **Desbloqueio de habilidades** (`requires`: nível, patente, caminho, outra habilidade, condições, alternativas),
  conferido no servidor em toda ativação; tecla usa as ativas liberadas.
- **Especialização** por tiers exclusivos com requisitos/exclusões, escolha explícita (dois cliques), gravada na cópia;
  sem economia de respec (só reset de admin).
- **Modificadores de progresso** (contínuos, degraus, faixas, por patente/caminho, não lineares, negativos).
- **Escala por atributo canônica:** dono `RELIC` no `ScalingRegistry`, `attribute_scaling` por stat (qualquer atributo,
  várias fórmulas, condições, limites obrigatórios), stats inteiros com arredondamento; formato antigo igual.
- **Camadas** (rolagem → progresso → atributos → condições → sinergias → limites) iguais no servidor, menu K, Body &
  Status e `/respectcraft relic calc`; ativas fixam valores na ativação (`timed_buff` novo), passivas dinâmicas.
- **Evolução visual** por estágios (elementos, tinta, emissiva, escala, giro), respeitando a visibilidade.
- **Menu K:** aba Growth (`tab.progress`: nível, XP, patentes, portão, fontes, travas, caminhos, aparência, prévia do próximo nível);
  linha de camadas e próximo valor na Stats; motivo da trava nas habilidades.
- **Contratos da 4.18.2 (só leitura):** `RelicRequirement`, `RelicTransfer.plan`.
- **Fixtures** `respectcraft:dev/mastery/*` (pacote `mastery_dev`, dev_only, assets reusados); `RelicMasterySelfTest`.
- Comandos: `/respectcraft relic progress|level|setxp|spec|calc|snapshot|xptest|thresholds`.

## Não lançado — Dimension Rifter Phase 2.1 (na `main` pelo PR #70, sem release)

- **Teste de fumaça:** cada execução usa um mundo novo em `run/smoke_worlds/<data>-<pid>`; nunca reaproveita nem apaga o
  mundo de desenvolvimento `run/world`. Desenvolvimento da Rifter pausado pelo dono; direção provisória da Phase 3 no roadmap.

Endurecimento da base procedural, isolamento entre destinos e consolidação. Sem mudança de `mod_version`; gerador não
reescrito. Handoff `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`.

- **Isolamento de destinos** (`RiftIsolation`): no nível compartilhado `rift_experimental`, cada jogador só pode estar numa
  região alocada, não em quarentena e desbloqueada no **próprio** diário, até 900 blocos do centro. Verificação O(1) a
  cada 10 ticks e no login, renascimento e chegada; pérola do Fim/fruta do coro para um lugar proibido são canceladas;
  portal do Nether não acende no nível. Recuperação nunca mata nem tira itens (última posição segura em terra a 16+
  blocos da borda → pouso da região → ponto de retorno → spawn do Overworld). Operadores em criativo/espectador isentos.
- **Alocação atômica:** tabela de regiões com slots atômicos compartilhada entre o servidor e os workers de chunks;
  nenhum terreno sob perfil errado ou ausente; explorar o vazio nunca reserva uma região livre (só chunks dentro da
  pegada tocam uma região; a borda de isolamento deixa 372 blocos até o vizinho, seguro até 23 chunks de view distance).
- **Saves robustos:** entradas lidas uma a uma; entrada ilegível guardada intacta e região em quarentena; duas entradas
  na mesma região, região fora da grade e algoritmo de terreno desconhecido viram quarentena; regiões com chunks no disco
  são reservadas ao carregar; arquivo inteiro ilegível é copiado para `.dat.unreadable-<ms>`. Nada é apagado sozinho.
- **Versão do algoritmo de terreno** gravada por região (`algorithm`, v1) e conferida por impressões digitais fixas no
  self-test, separada da versão do resolvedor; versão desconhecida = região em quarentena (nunca gera chunks novos ao lado
  dos antigos com outro algoritmo).
- **Resolvedor v2 (foco de ressonância):** as chances misturam pesos base e bônus dos materiais por `s = B/(B+1,5)`;
  64 pedra + 8 obsidiana deu 86% de mundos rochosos em 64 sementes (v1: ~35%). Prévia mostra o foco. Perfis v1
  guardados não mudam.
- **Gerador:** cada passada de animais com semente própria (antes as passadas repetiam o mesmo grupo); minérios por
  veios puros (`RiftTerrain.veins`, mesmo resultado em 729 chunks comparados).
- **Diagnóstico:** `/respectcraft rifter regions [list]`, `isolation <jogador>`, `resonance survey <n> <materiais>`,
  `resonance census <raio> <código>`; `visit` desbloqueia no diário.
- **Corrigido (testes com clientes reais):** recuperação do isolamento devolvia o jogador colado na borda e, no passo
  seguinte, ao pouso do outro lado da ilha; primeira recuperação não avisava nem registrava (estouro de
  `Long.MIN_VALUE`); resumo de requisitos do portão OU ficava vermelho com o requisito cumprido.

## Não lançado — Dimension Rifter Phase 2 (na `main` pelo PR #70, sem release)

Base de progressão dimensional e geração procedural experimental. Sem mudança de `mod_version`.

- **Material Resonance:** materiais (20 exemplos), arquétipos (14; `subterranean`/`chaotic` só perfil) e famílias de
  bioma (12) como dados de datapack; resolvedor puro e determinístico com curvas de quantidade, retornos decrescentes,
  incompatibilidades, combinações exigidas, sinergias, garantias, restrições e sintonia de destinos autorais.
- **Perfis de geração** imutáveis e versionados, guardados uma vez por mundo (`respectcraft_rift_profiles`); mudar os
  dados nunca altera destinos existentes.
- **Códigos:** `RFT-…` (referência a um perfil guardado, mesmo mundo) e `PRC-…` (semente, combinada com materiais;
  reproduzível com os mesmos dados e versão). Prefixos reservados para dados autorais.
- **Tela:** modo Resonance na seção Discovery (seleção virtual do inventário, prévia grátis com chances e modificadores
  marcados como gera/registrado/reservado, semente opcional, Discover em dois cliques, último resultado), detalhes do
  perfil no diário.
- **Gerador experimental:** nível pré-registrado `respectcraft:rift_experimental` dividido em regiões de 2048 blocos;
  terreno, água, ilhas flutuantes, cavernas, biomas, minérios, densidade de animais e monstros vêm do perfil. Viagem,
  retorno e âncora funcionam lá.
- **Autorização:** requisito `code` e portões de desenvolvimento (só código, só item, código E item, código OU item,
  vários itens, tag, relíquia, missão).
- Comandos `/respectcraft rifter resonance catalog|profiles|preview|probe|visit`; `ResonanceSelfTest`; teste de fumaça
  com sondas de terreno.
- **Corrigido:** comentário da config dizia que a pérola de preparação era paga na primeira viagem (é no desbloqueio);
  dicas de estabilidade/perigo diziam "medido" (agora "registrado, sem efeito").

## 0.6.0 — Dimensional Awakening (pre-release de desenvolvimento)

Primeira release desde a v0.5.7 (2026-11-17, ainda `tupinicraft`) e a primeira com o nome RespectCraft. Reúne as Etapas
4.4 → 4.18.0, o marco Arcane Onboarding & Elemental UI e o Dimension Rifter (Phases 1 e 1.1). Mundos/configs da v0.5.7
não são compatíveis (mod id novo, Etapa 4.7.1). Notas completas: `.github/release-notes.md`.

### Dimension Rifter — Phase 1.1: validação e consolidação
- **Corrigido:** tickets de chunk de duas sessões que miravam o mesmo chunk eram o mesmo ticket (vanilla funde tickets
  iguais) e o primeiro a terminar soltava o do outro; agora o valor do ticket é o jogador da sessão.
- **Corrigido:** quebrar a metade de **cima** à mão em Sobrevivência derrubava o item (a metade de baixo caía pela
  atualização de vizinho, sem a checagem de ferramenta); agora só cai com ferramenta que colhe a bancada (picareta de
  ferro ou melhor). `/respectcraft rifter verify` confere as quatro quebras por jogador.
- **Corrigido:** o refresh automático da tela (a cada 5 s) usava o mesmo limitador das ações, e um clique logo depois
  falhava como "too fast"; o refresh tem limitador próprio.
- **Corrigido:** o servidor parando agora encerra as sessões (tickets soltos, fases da bancada fechadas antes do save),
  como o guia já dizia.
- **Corrigido (clientes reais):** com a tela aberta o inventário do cliente não era sincronizado (o menu não tem slots) e
  os indicadores de chave/pérola ficavam velhos; o menu espelha os slots alterados do próprio jogador.
- **Corrigido:** sem tela utilizável (bancada quebrada, fora do alcance) o motivo da falha não aparecia; agora vai para a
  barra de ação.
- **Corrigido:** código que resolve destino selado/procedural/não instalado mostrava "ROUTE AUTHORIZED"; agora "SIGNAL
  RECORDED".
- **Corrigido:** `Ui.wrap` colava as linhas quebradas sem o espaço na última linha com reticências (cartões de aviso:
  "isupsid…").
- Regressões no `RifterSelfTest`; validação com clientes reais e dois jogadores (matriz em
  `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md`); roadmap refeito em Phases 1–7
  (`docs/DIMENSION_RIFTER_ROADMAP.md`); README/AGENTS/CLAUDE sem afirmações antigas (consumíveis, contador de derrotas,
  busca de relíquias, Calamidade, acesso ao Inverted Realm).

## Arcane Onboarding & Elemental UI (marco visual depois da 4.18.0)

Criador **Arcane Mirror**, roleta **Arcane Ritual of Origin** (roda inalterada), seção Element **Elemental Sanctum**,
perfis visuais dos 18 Elements, selos de raridade e barras por atributo (kit `ui_kits/arcane_onboarding_v1/source/`).
Só cliente. Handoff `docs/handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md`.

## Etapa 4.18.0 — Relic Equipment Expansion

Oito encaixes (3 primários + 5 secundários), elegibilidade `equip` separada da classificação `kind`, acervo exclusivo
(o cofre absorve relíquias do inventário; fila `pending` persistida), visibilidade por slot/categoria e modo de
conflito, cinco teclas de habilidade, migração automática dos saves da 4.17.1; o contador de derrotas saiu do Core.
Handoff `docs/handoffs/HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`.

## Dimension Rifter — Phase 1: Core Foundation & Arcane GUI

### Novo
- **Dimension Rifter** (`respectcraft:dimension_rifter`): bancada 1×1×2 com o modelo GeckoLib entregue (glowmask
  emissiva), virada para o jogador, duas metades validadas, um único block entity, um drop, sem metade órfã; nove
  animações (`dormant`, `idle`, `interact`, `scanning`, `access_granted`, `access_denied`, `rift_opening`,
  `rift_active`, `rift_closing`) sincronizadas pelo estado do block entity (recarga de chunk e quem entra depois).
- **Tela própria** (clique direito; fora do menu K) com o *Arcane Dimensional UI Asset Kit V1*: Navigation, Discovery,
  Journal e Authorization; layouts padrão 384×240 e compacto 320×240, folhas animadas com quadros fixos de movimento
  reduzido, teclado/foco/rolagem/dicas/narrador, sem shaders.
- **Destinos em dados** (`data/<ns>/rifter_destination/`) com provedores (datapack, assinaturas procedurais), códigos
  normalizados e validados no servidor (procedurais `PRC-XXXX-XXXX` com dígito verificador), requisitos extensíveis
  (item, tag, conquista, missão, relíquia, chefe reservado, all/any) e consumo transacional (`never`/`on_unlock`/
  `on_travel`) só depois do teleporte confirmado.
- **Diário por jogador** (`respectcraft:rifter_journal`: descoberto, desbloqueado, visitado, favorito, ponto de retorno,
  varreduras), copiado na morte.
- **Viagem segura**: preparação assíncrona (ticket + `getChunkNow`, tempo limite), chegada segura sem colocar blocos,
  cancelamento em logout/morte/distância/quebra/servidor parando sem consumir nada; **Return** e **Dimensional Key**
  (âncora de retorno de 5 s).
- Destinos iniciais: Overworld, The Nether (1 pérola, consumida uma vez), Inverted Realm (`VRTX-7Q2M`, chave), Time Warp
  (`W4RP-ECH5`, só registrado: a viagem continua pelo relógio) e dois de desenvolvimento (`DEVX-CA7B`, `DENY-TEST`).
- `/respectcraft rifter` (`anim`, `check`, `codes`, `resolve`, `verify`, `journal`), `RifterSelfTest`, verificações no
  teste de fumaça, `tools/rifter/import_assets.py --check` no CI, config `respectcraft-rifter-server.toml`.
- Limite de apresentação `RifterPresentationEvent` (efeitos do Calamidade na Phase 6) e destino `worldforge` (só aponta
  para dimensões já instaladas). Guia `docs/DIMENSION_RIFTER.md`, roadmap `docs/DIMENSION_RIFTER_ROADMAP.md`.

## Etapa 4.17.1 — Arcane UI (sem mudança de versão)

Camada visual sobre a Etapa 4.17 (desenvolvida como "4.18"; a 4.18.0 mecânica — Relic Equipment Expansion — veio
depois, na seção acima).

### Novo
- **Arcane UI Asset Kit V1** integrado ao menu K: o kit original fica em `ui_kits/arcane_v1/source/`;
  `tools/arcane/import_kit.py` gera 141 texturas de jogo e o catálogo `assets/respectcraft/arcane/catalog.json`
  (`--check` no CI).
- Seis **famílias de tema** em dados (`assets/respectcraft/arcane/themes/`), uma por seção ou uma para tudo; pacotes de
  recursos podem acrescentar famílias.
- Página **Arcane** no Display: liga/desliga as texturas, escolhe a família (Auto = por seção), intensidade dos
  ornamentos e prévia ao vivo.
- **Seção Relics refeita**: vitrine à esquerda no mundo e à direita na tela; encaixes do kit com estados (vazio, hover,
  selecionado, bloqueado, equipado) e animação ao equipar; prateleira das favoritas; **busca por texto** (nome, id,
  raridade, `#dígitos` da origem; no mundo abre uma captura de texto como o chat, sem pausar); vitrine com painel,
  círculo ritual, pedestal/plataforma; botões de ação e ícone; abas; **cartões de habilidade** com estado sincronizado
  (bloqueada, adormecida, recarga, ligada, pronta); barra de XP do tema com fluxo quando o XP muda.
- Toques por seção: nós da árvore Skills em encaixes do kit, barra do Ancient Codex nas missões, recompensa da Bounty
  num encaixe, ícones do kit em Alerts e Body & Status, energia do tema na gema do Element, pedestal sob o holograma do
  Character; atmosfera, brasão e cantos ilustrados em todas as placas.
- Campo opcional `icon` nas habilidades de relíquia (só visual).
- `ArcaneSelfTest` no `/respectcraft selftest`: nine-slice, faixas, estados, dados do jar (tamanho de cada PNG, temas,
  contraste), recursos ausentes, layout, busca, cartões, separação cliente/servidor.

### Limitações
- Arcane Forge: só componentes (não há sistema de forja/fusão no mod).
- Overview só recebe as camadas da placa (atmosfera, brasão, cantos).
- Encaixes e botões do kit iguais em todas as famílias; abas do Display encurtadas em GUI 3.
- Não validado no cliente real: peças de Quests/Bounty com dados, fluxo da barra de XP, cliques no modo cursor (Alt)
  do WORLD, movimento reduzido e alto contraste (só `SelfTest`/código). Detalhes no handoff 4.17.1.
