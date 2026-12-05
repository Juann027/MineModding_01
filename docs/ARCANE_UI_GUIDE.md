# Arcane UI — guia (Etapa 4.17.1)

O menu K usa o **Arcane UI Asset Kit V1** (pixel art entregue pela direção de arte) sobre a Arcane Interface procedural
das Etapas 4.15/4.15.1. O kit é **dado**: catálogo de sprites, famílias de tema em JSON e componentes reutilizáveis que
qualquer seção desenha com o mesmo código. Sem o kit (desligado na config, recurso ausente, alto contraste parcial) tudo
volta ao desenho procedural: nenhum componente depende do kit para funcionar.

## Camadas e fluxo

```
ui_kits/arcane_v1/source/        kit original, intocado (PNGs, ASSET-CATALOG.json, conceitos, folhas de contato, atlas)
        │  tools/arcane/import_kit.py   (único caminho; --check no CI)
        ▼
assets/respectcraft/textures/gui/arcane/<categoria>/<nome>.png   141 texturas de jogo (limpas)
assets/respectcraft/arcane/catalog.json                          tamanhos, nine-slice, âncoras, fillRect, animações
assets/respectcraft/arcane/themes.json + themes/<id>.json         famílias (escritas à mão) e mapa seção → família
        │  client.holo.ArcaneSkin.reload  (recarga de recursos, F3+T)
        ▼
ui.arcane.ArcaneThemes  (snapshot imutável: catálogo + temas + erros)  ── puro, no SelfTest (ArcaneSelfTest)
        │
client.holo.ArcaneDraw  (componentes)  →  HoloView / RelicsView / demais seções
```

| Pacote / arquivo | Papel |
|---|---|
| `ui.arcane.NineSlice` | Nine-slice puro: cantos nativos, bordas **repetidas** (último pedaço cortado), centro esticado; `fillPixels` da barra. |
| `ui.arcane.ArcaneAnimation` | Faixas verticais de quadros com amostragem própria (o GUI não usa `.mcmeta`): tempo em segundos, independente de FPS, `loop`/one-shot, movimento reduzido = quadro parado (loop) ou nada (one-shot). |
| `ui.arcane.ArcaneState` | Estados normal/hover/pressed/selected/disabled/locked/equipped/empty, precedência e mapeamento para botão e encaixe. |
| `ui.arcane.ArcaneCatalog` | Sprites do catálogo (`<categoria>/<nome>`, namespace padrão `respectcraft`). |
| `ui.arcane.ArcaneTheme` | Família: sprites, paleta, apresentação WORLD/SCREEN, movimento; `validate` (sprites, contraste WCAG, alfas). |
| `ui.arcane.ArcaneThemes` | Carrega todos os namespaces (o núcleo primeiro), resolve seção → família, override do jogador, ciclo. |
| `ui.arcane.RelicLayout`, `RelicSearch`, `AbilityCardState` | Layout da placa de relíquias, busca por texto e estado do cartão de habilidade (puros, no `SelfTest`). |
| `client.holo.ArcaneSkin` | Cache visual no cliente (recarregado com os pacotes de recursos; erros no log uma vez). |
| `client.holo.ArcaneDraw` | Desenho em lote (um `Tesselator` por componente, amostragem nearest, pixels inteiros) e os componentes. |

**Ordem das camadas** (de trás para frente): atmosfera → sigilos da seção (mantidos) → molduras/materiais → conteúdo →
ornamentos → sobreposições animadas. Ornamentos nunca ficam sobre controles: o brasão só aparece no cabeçalho quando
cabe entre o título e os botões; cantos ilustrados só onde a apresentação permite e só nos cantos.

## Famílias de tema

Seis famílias (`assets/respectcraft/arcane/themes/<id>.json`): Imperial Arcane, Celestial Observatory, Ancient Codex,
Obsidian Reliquary, Alchemical Apparatus, Enchanted Crystal. Mapa padrão (`themes.json`): Overview/Skills = Imperial,
Character/Alerts = Celestial, Body = Alchemical, Element = Crystal, Quests = Codex, Bounty/Relics = Obsidian
(`forge` = Alchemical, reservado para a Arcane Forge). O jogador escolhe "Auto" (por seção) ou uma família para tudo na
página **Arcane** do Display (`respectcraft-holomenu-client.toml`: `arcaneSkin`, `arcaneTheme`, `arcaneDecor`).

Campos de uma família:

| Campo | Uso |
|---|---|
| `name` | chave de idioma do nome |
| `sprites.frame` | moldura nine-slice (painéis da vitrine, prévias) |
| `sprites.crest`, `corner` | brasão do cabeçalho; cantos ilustrados (só SCREEN por padrão) |
| `sprites.material`, `inset` | material da família; fundo dos painéis/cofre (repetido em tamanho nativo) |
| `sprites.card` | cartão de habilidade 40×54 (`iconAnchor`, `rankAnchor` do catálogo) |
| `sprites.progress.frame/fill` | barra de progresso (moldura nine-slice em largura + preenchimento cortado no `fillRect`) |
| `sprites.pedestal`, `platform` | pedestal da vitrine; plataforma ilustrada (SCREEN) |
| `sprites.ritual`, `atmosphere` | círculo ritual atrás da vitrine; atmosfera da placa |
| `sprites.animations.*` | `ambient` (partículas), `select` (brilho de seleção), `awaken` (encaixe ao equipar, one-shot), `flow` (carga na barra), `resonance` (forja, one-shot) |
| `palette` | `accent`, `accent_soft`, `text`, `muted`, `dim`, `glow`, `surface` (o `SelfTest` exige contraste ≥ 7 do texto e ≥ 4,5 do texto secundário sobre `surface`) |
| `world` / `screen` | `surface_alpha`, `atmosphere_alpha`, `ornament_alpha`, `illustrated` (WORLD sempre mais translúcido que SCREEN) |
| `motion` | `speed` (velocidade das faixas), `glow` (intensidade do brilho) |

### WORLD × SCREEN

O estado e a lógica são os mesmos (`HoloMenu`); só a apresentação muda. **WORLD**: superfícies translúcidas
(`surface_alpha` 0,45), atmosfera fraca, sem arte ilustrada grande, sigilos mantidos; na seção Relics a vitrine fica **à
esquerda**. **SCREEN**: superfícies mais opacas, cantos ilustrados, plataformas ilustradas, vitrine **à direita**.

## Componentes (`ArcaneDraw`)

`nine`, `tile`, `blit`/`anchored`, `icon` (16×16 do kit), `frame`/`anim` (faixas), `panel`, `atmosphere`, `crest`,
`corners`, `socket` (`Tier.PRIMARY` 32, `SECONDARY` 24, `COLLECTION` 22, por estado), `button` (`action`, `tab`, `icon`,
`toggle` por estado), `progress`, `card`, `pedestal`, `ritual`, `texture16`, `actionButton` (rótulo + ícone opcional,
clique pelo `HoloZone`, flash curto de "pressionado"), `iconButton`, cores da paleta (`text/muted/dim/accent`; alto
contraste mantém as do menu). Todo componente devolve `false` quando não pôde desenhar (kit desligado, sprite ausente,
tamanho pequeno demais) e quem chama desenha a reserva procedural. **Texto nunca é parte da textura**: rótulos são
desenhados por cima, encurtados com `Ui.fit` e com a dica do texto inteiro.

## Seções

| Seção | O que usa do kit |
|---|---|
| Relics | Layout `RelicLayout` (vitrine esquerda/direita), encaixes primários (3 placas I–III) com estados e animação de despertar ao equipar, **Etapa 4.18.0:** faixa secundária (5 encaixes `Tier.SECONDARY` i–v, borda pontilhada, olho do grupo; `RelicLayout.secondary`), olho global/conflito (`iconButton` "eye"/"toggle") e filtro de classificação (ícone "filter"), prateleira de favoritas na mesma fileira (encaixes secundários; **não** é um tipo de equipamento), cofre em encaixes de coleção com brilho de seleção, busca por texto, vitrine com painel, círculo ritual, pedestal/plataforma e encaixe ilustrado da reserva 2D, botões de ação/ícone, abas, cartões de habilidade e barra de XP do tema com fluxo de carga quando o XP muda. |
| Skills | Base dos nós = encaixe secundário pelo estado (bloqueada, disponível, comprada, escolhida). |
| Quests | Progresso total da missão aberta na barra do Ancient Codex. |
| Bounty Hunt | A pilha de recompensa real num encaixe de coleção do contrato. |
| Alerts | Ícone do kit por categoria de aviso (o glifo fica como reserva). |
| Element | Faixa animada do tema em volta da gema do Element. |
| Body & Status | Ícone do kit pela categoria da linha. |
| Character | Pedestal/plataforma da família sob o holograma do jogador. |
| Overview e todas | Atmosfera da placa, brasão no cabeçalho, cantos ilustrados (SCREEN). |
| Arcane Forge | **Não existe sistema de forja/fusão** no mod: só os componentes (`ritual`, `fusion/illustrated_ingredient`, `forge_resonance`, família `forge`). Nenhuma tela de forja foi inventada. |

As silhuetas de cada seção (Etapa 4.15.1) continuam: o kit entra dentro delas, nunca as troca por uma moldura única.

## Como fazer

- **Nova família de tema:** crie `assets/<ns>/arcane/themes/<id>.json` (campos acima; sprites podem ser de qualquer
  namespace: `outro_ns:frames/x`) e liste o id em `assets/<ns>/arcane/themes.json` (`themes`; `sections` opcional para
  mudar o mapa). Um pacote de recursos basta (F3+T recarrega). O log diz o que falhou (`Arcane UI: ...`); família
  inválida é ignorada e a seção cai na família padrão.
- **Novo pacote de assets:** `assets/<ns>/arcane/catalog.json` no mesmo formato do núcleo (gerado pelo seu próprio
  script ou à mão); os sprites ficam em `<ns>:<categoria>/<nome>`. Não edite o catálogo do núcleo à mão: ele é gerado.
- **Novo ícone:** máscara ASCII em `EXTRA_ICONS` do `tools/arcane/import_kit.py` (ou PNG 16×16 no kit de origem) e rode
  o script; use com `ArcaneDraw.icon(c, "<nome>", ...)`.
- **Nova relíquia na UI:** nada a fazer. A seção lê tudo da definição (`icon_texture`, `showcase`, modelo, textos,
  habilidades). O ícone do cartão de habilidade vem do campo opcional `icon` da habilidade (textura 16×16 completa, ex.:
  `"icon": "respectcraft:textures/gui/relic_ability/burst.png"`); sem ele, o ícone do kit pelo tipo de ativação.
- **Modelo da vitrine:** `visual.showcase` da definição (`model`, `scale`, `rotation`, `offset`, `spin`, `pedestal`,
  `accent`); a vitrine desenha um modelo 3D por vez (só a cópia escolhida) e cai no sprite ampliado sem modelo.
- **Novo componente:** função estática em `ArcaneDraw` que devolve `false` sem o kit; regra pura (medidas, estados) em
  `ui.arcane` com caso no `ArcaneSelfTest`.
- **Animação nova:** faixa vertical 16×(16·N) no script (`ANIMATIONS`), com `ticksPerFrame` e `loop` no catálogo;
  desenhe com `ArcaneDraw.anim` (respeita velocidade da família, configuração de movimento e movimento reduzido).
- **Estilo WORLD/SCREEN:** só pelos blocos `world`/`screen` da família; não crie ramos por tela nas views além de
  `c.menu.world` para layout.

## Limpeza feita no kit

- Franja magenta (chroma key) só nos pixels de borda dos ornamentos/plataformas ilustradas (cor da arte vizinha; o
  roxo/ametista do interior fica).
- Emendas dos materiais repetíveis suavizadas em 1 px.
- As oito faixas de animação do protótipo (todas a mesma órbita) substituídas por faixas próprias; as originais ficam na
  fonte.
- Pedestais que faltavam (Imperial, Codex) gerados por remapeamento de luminância; 10 ícones extras (equip, unequip,
  deposit, withdraw, sort, toggle, passive, trigger, level, unknown).
- Amostragem nearest, destino em pixels inteiros; o `SelfTest` confere o tamanho de cada PNG contra o catálogo.

## Desempenho

Um lote por componente; nenhuma alocação por quadro nos componentes (o `SliceSink` é reaproveitado); cofre desenha só as
linhas visíveis; listas filtradas/ordenadas em cache por sincronização + filtros + busca; um modelo 3D na vitrine.
