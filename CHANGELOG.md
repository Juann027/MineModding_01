# Changelog

Mudanças por etapa a partir da 4.17.1. O histórico anterior está nos handoffs (`docs/handoffs/README.md`) e nas notas de
release (`.github/release-*`). A versão do mod (`gradle.properties`) só muda quando uma release é pedida.

## Etapa 4.17.1 — Arcane UI (sem mudança de versão)

Camada visual sobre a Etapa 4.17 (desenvolvida como "4.18"; a 4.18.0 mecânica — Relic Equipment Expansion — ainda
não foi implementada, plano em `docs/RELIC_EVOLUTION_ROADMAP.md`).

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
