# Changelog

Mudanças por etapa a partir da 4.17.1. O histórico anterior está nos handoffs (`docs/handoffs/README.md`) e nas notas de
release (`.github/release-*`). A versão do mod (`gradle.properties`) só muda quando uma release é pedida.

## Não lançado — Dimension Rifter Phase 2 (branch `claude/nice-bell-vohhck`)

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
