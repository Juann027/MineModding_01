# Handoff — Etapa 4.17.1: Arcane UI (kit de pixel art no menu K)

Branch: `claude/wizardly-fermi-dx7rvt` (a partir da `main` em `a9205fd`). `mod_version` continua `0.5.7` (nenhuma
release pedida). Sem dependências novas. Guia completo: [`docs/ARCANE_UI_GUIDE.md`](../ARCANE_UI_GUIDE.md).
Mudanças resumidas: [`CHANGELOG.md`](../../CHANGELOG.md).

**Numeração:** desenvolvida como "Etapa 4.18" e reclassificada como **4.17.1** na consolidação (camada visual da
Etapa 4.17). A **4.18.0 é mecânica** (Relic Equipment Expansion) e continua não implementada; o plano 4.18.0–4.18.4 está
em [`docs/RELIC_EVOLUTION_ROADMAP.md`](../RELIC_EVOLUTION_ROADMAP.md). Nada de jogabilidade nova nesta etapa.

## 1. Auditoria (antes de implementar)

- O menu K já tinha o visual arcano procedural (4.15/4.15.1: `HoloStyle`, `HoloCanvas`, silhuetas por seção, sigilos)
  e a seção Relics da 4.17 (encaixes, cofre, vitrine 3D, abas). Nada desenhava texturas de interface.
- O kit entregue (`RespectCraft-Arcane-UI-Asset-Kit-V1.zip`) tem PNGs por categoria, `ASSET-CATALOG.json`, conceitos,
  folhas de contato e atlas. Problemas encontrados: franja magenta (chroma key) nas bordas dos ornamentos e plataformas,
  emendas visíveis nos materiais repetíveis, as oito faixas de animação eram a mesma órbita, faltavam pedestais
  (Imperial, Codex) e ícones de ação, e os botões declaravam cantos de 7 px enquanto os colchetes da arte têm 13 px
  (o centro esticado virava listras atrás do texto).
- Dados que a UI precisa já existiam no servidor (`RelicNetworking.LoadoutSync`, `RelicView`/`AbilityView`,
  `ActionRequest`): a seção nunca precisou de um inventário próprio nem de valores do cliente.

## 2. Arquitetura

| Camada | Onde | Observação |
|---|---|---|
| Kit original (intocado) | `ui_kits/arcane_v1/source/` | Referência; conceitos/atlas nunca vão ao jogo. |
| Importador | `tools/arcane/import_kit.py` | Único caminho para as texturas e o catálogo; `--check` no CI. |
| Texturas de jogo | `assets/respectcraft/textures/gui/arcane/**` | 141 PNGs limpos (gerados). |
| Catálogo | `assets/respectcraft/arcane/catalog.json` | Tamanho, nine-slice, âncoras, `fillRect`, faixas (gerado). |
| Temas | `assets/respectcraft/arcane/themes.json` + `themes/<id>.json` | Seis famílias, escritos à mão; pacotes de recursos acrescentam. |
| Núcleo puro | `ui.arcane` (`NineSlice`, `ArcaneAnimation`, `ArcaneState`, `ArcaneCatalog`, `ArcaneTheme`, `ArcaneThemes`, `RelicLayout`, `RelicSearch`, `AbilityCardState`) | Sem `net.minecraft.client.*`; no `ArcaneSelfTest`. |
| Cache do cliente | `client.holo.ArcaneSkin` | Recarregado com os pacotes de recursos (F3+T); log "Arcane UI: 6 theme families, 141 sprites". |
| Componentes | `client.holo.ArcaneDraw` | Um lote por componente, nearest, pixels inteiros; todo componente devolve `false` sem o kit. |
| Captura de texto no mundo | `client.holo.HoloTypingScreen` | Tela sem pausa e sem fundo; o holograma continua no mundo. |
| Config | `respectcraft-holomenu-client.toml`: `arcaneSkin`, `arcaneTheme`, `arcaneDecor` | Página **Arcane** do Display, com prévia. |

Camadas: atmosfera → sigilos (mantidos) → molduras/materiais → conteúdo → ornamentos → sobreposições animadas.
Texto nunca está na textura. Kit desligado ou sprite ausente = desenho procedural da 4.15 (o menu funciona igual).

## 3. Famílias de tema e apresentações

Imperial Arcane, Celestial Observatory, Ancient Codex, Obsidian Reliquary, Alchemical Apparatus, Enchanted Crystal.
"Auto" usa o mapa seção → família de `themes.json`; o jogador pode fixar uma família para tudo (troca ao vivo).
Correção desta etapa: ids sem namespace em `default`/`sections` de um pacote pertencem ao namespace **do pacote**
(`ArcaneThemes.local`), senão um pacote de terceiros apontava para famílias do núcleo por engano.

**WORLD** (padrão): superfícies translúcidas, atmosfera fraca, sem arte ilustrada grande, sigilos mantidos, vitrine de
relíquias à **esquerda**. **SCREEN**: mais opaco, cantos e plataformas ilustrados, vitrine à **direita**. Mesma
lógica (`HoloMenu`); só `RelicLayout.compute(..., world, ...)` e os blocos `world`/`screen` da família mudam.

## 4. Seção Relics

- Três encaixes primários do kit com estados (vazio, hover, selecionado, bloqueado/tipo desconhecido, equipado), número
  romano, animação `awaken` ao equipar (one-shot) e brilho `select`.
- Prateleira de favoritas (encaixes secundários, a partir das cópias favoritadas no servidor): arrastar para um encaixe
  equipa, clicar seleciona. **Não** é tipo de equipamento.
- Barra de ferramentas: busca por texto (nome, id, raridade, `#dígitos` da origem; `RelicSearch`), × para limpar,
  botão de ícone "depositar a mão" (desligado com dica quando a mão não tem relíquia), filtros/ordem/raridade.
  Em SCREEN o teclado vai direto ao campo; em WORLD o clique abre `HoloTypingScreen`.
- Cofre em encaixes de coleção com brilho de seleção; células vazias só sem busca; "nenhum resultado" com busca.
- Vitrine: painel da família, círculo ritual, partículas ambientes, pedestal (WORLD) ou plataforma (SCREEN), encaixe
  ilustrado atrás do sprite 2D quando não há modelo 3D.
- Ações: Equip/Unequip/Take out (`actionButton`) e favorito/proteger (`iconButton`). Todas pelo `ActionRequest`
  existente; o servidor valida. O cliente nunca envia valores.
- Abas temáticas leves (rótulos inteiros), barra de XP do tema com fluxo `flow` por 1,5 s quando o XP sincronizado muda.
- Cartões de habilidade 40×54: ícone do campo opcional `icon` da habilidade (novo, só visual) ou do kit pelo tipo de
  ativação; cadeado, recarga com segundos, nível de desbloqueio em romano, estado (`AbilityCardState`: bloqueada,
  adormecida, recarga, ligada, pronta), barra de cargas.

## 5. Outras seções (sem sistemas inventados)

Skills: base dos nós em encaixe secundário por estado. Quests: barra do tema no progresso total da missão aberta.
Bounty Hunt: pilha de recompensa num encaixe de coleção. Alerts: ícone do kit por `NoticeKind`. Element: faixa
animada em volta da gema. Body & Status: ícone do kit por categoria. Character: pedestal sob o holograma. Todas:
atmosfera, brasão no cabeçalho (só quando cabe), cantos ilustrados (SCREEN). Display: página Arcane; abas da
configuração encolhem quando não cabem (o título não é mais coberto).

## 6. Animações, limpeza e desempenho

Faixas verticais com amostragem própria (`ArcaneAnimation`: tempo em segundos, independente de FPS, loop/one-shot;
movimento reduzido = quadro parado ou nada; velocidade da família). Limpeza listada no guia (franja, emendas, faixas
próprias, pedestais por remapeamento de luminância, 10 ícones extras, insets dos botões 13/5). Desempenho: um lote por
componente, sem alocação por quadro (`SliceSink` reaproveitado), cofre só com linhas visíveis, listas filtradas em
cache por sincronização + filtros + busca, um modelo 3D na vitrine.

## 7. Testes rodados

| Comando | Resultado |
|---|---|
| `python3 tools/arcane/import_kit.py --check` | OK (141 texturas) |
| `./gradlew build` | OK |
| `bash .github/scripts/server-smoke-test.sh` | OK (`RespectCraft self-test: OK`, inclui `ArcaneSelfTest`) |
| Cliente real (Xvfb, llvmpipe, 1280×720, GUI 2) + servidor dedicado | ver §8 |

`ArcaneSelfTest` cobre: nine-slice (cantos, repetição, corte, `fillPixels`), faixas (quadro por tempo, loop/one-shot,
movimento reduzido), precedência de estados, catálogo e temas do jar (tamanho real de cada PNG, sprites de cada
família, contraste WCAG 7:1/4,5:1, alfas WORLD < SCREEN), recursos ausentes e reserva (catálogo vazio, família
quebrada de um pacote, override desconhecido, ciclo do seletor), layout WORLD/SCREEN (regiões sem sobreposição e dentro
da placa numa grade de tamanhos, prateleira, linhas visíveis), busca, cartões de habilidade, `EQUIP_SLOTS` vindo do
framework e separação cliente/servidor (o pedido de relíquia só carrega intenção: ação, id da cópia, encaixe). O
`ui.arcane` não importa `net.minecraft.client.*` (o `SelfTest` roda no servidor dedicado).

## 8. Validação visual no jogo (cliente real)

Feita com cliente e servidor reais sob Xvfb (renderização por software). Evidências em
[`docs/evidencias/etapa4_17_1/`](../evidencias/etapa4_17_1/):

| Arquivo | O que mostra |
|---|---|
| `01_world_relics_showcase_left.jpg`, `02_world_relics_zoom.jpg` | WORLD: placa Relics no mundo, vitrine à esquerda, encaixes/cofre do kit, sigilos mantidos (captura anterior ao último ajuste do campo de busca). |
| `03_screen_relics_selected_ability_card.jpg` | SCREEN: vitrine à direita, relíquia equipada pelo servidor (encaixe I "Ready"), abas, cartão de habilidade. |
| `04_screen_relics_text_search.jpg` | Busca "clock" filtrando o cofre para 2 cópias. |
| `05_screen_relics_favorites_shelf.jpg` | Favorito → prateleira. |
| `06_screen_imperial_theme_live.jpg` | Família Imperial Arcane aplicada ao vivo. |
| `07`/`08_screen_sections_montage_*.jpg` | As nove seções em SCREEN. |
| `09_screen_alerts_kit_icons.jpg` | Ícones do kit em Alerts. |
| `10_screen_settings_arcane_page.jpg`, `11_settings_and_relics_side_by_side.jpg` | Página Arcane do Display com prévia; abas que encolhem. |

**Não exercitado visualmente:** peças de Quests/Bounty (sem missões/contratos no mundo de teste), barra de XP com fluxo
(a relíquia de teste não progride), cliques no modo cursor (Alt) do WORLD — o Xvfb não entrega esse fluxo de mouse;
no WORLD os cliques foram feitos pela mira. Movimento reduzido e alto contraste só pelo `SelfTest` e leitura de código.

## 9. Limitações

- **Arcane Forge:** não existe sistema de forja/fusão; só os componentes (`ritual`, `fusion/illustrated_ingredient`,
  `forge_resonance`, família `forge`). Nenhuma tela foi inventada.
- Overview só recebe as camadas da placa (atmosfera, brasão, cantos).
- Os sprites de encaixe e botão do kit são compartilhados pelas famílias (o kit não traz variantes por família); a
  família muda moldura, material, cartão, barra, pedestal, ornamentos, paleta e animações.
- Abas da configuração encurtam para "Me…"/"Arc…" em GUI 3 (dica com o texto inteiro).
- A tela de reserva SCREEN continua sendo a da 4.8.1 (as telas antigas saem na 4.8.5).

## 10. Próximo passo sugerido

Validar Quests/Bounty/XP com dados reais e o modo cursor num cliente com janela de verdade; variantes de encaixe por
família se a direção de arte entregar; Arcane Forge só quando houver pedido de sistema de forja.
