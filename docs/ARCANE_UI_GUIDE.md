# Arcane UI — guia (Etapa 4.17.1 + marco visual Arcane Onboarding & Elemental UI)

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

## Arcane Onboarding & Elemental UI (marco visual depois da Etapa 4.18.0)

Marco **só visual e de cliente**, independente da numeração mecânica (as Etapas 4.18.1–4.18.4 continuam como estão).
Handoff: [`HANDOFF_VISUAL_ARCANE_ONBOARDING.md`](handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md).

### Integração dos assets

```
ui_kits/arcane_onboarding_v1/source/   kit entregue, intocado (85 PNGs de produção, ASSET-CATALOG.json, previews, conceitos SVG, atlas)
        │  tools/arcane/import_kit.py  (mesmo script e mesmo --check do V1: build_onboarding)
        ▼
textures/gui/arcane/elements/<id>_<16|32|64>.png    54 emblemas (franja limpa; arte violeta com teste estrito)
textures/gui/arcane/rarity/<raridade>.png           6 selos (nine-slice [4,3,4,3]; rótulo sempre em texto do jogo)
textures/gui/arcane/attributes/<attr>_track|_fill   12 barras (trilho nine-slice [3,1,3,1] + fillRect; preenchimento cortado)
textures/gui/arcane/onboarding/*                    moldura de retrato, pedestal, friso, cantos, brasão, ícones, painel, placas
arcane/catalog.json                                 o mesmo catálogo gerado (V1 + onboarding, 234 sprites)
arcane/presentation.json                            ESCRITO À MÃO: perfis de Element, revelações por raridade, barras por atributo
```

- O kit V1 continua intocado e é importado como antes; nada dele foi regenerado.
- Conceitos SVG, previews e atlas ficam só na fonte (referência de composição, nunca textura de jogo).
- O bloco `rarityOdds` do catálogo do kit **não é importado**: chances vêm sempre do servidor (`ElementOddsSync`).
- **Botões de placa:** as duas texturas de estado têm tamanhos nativos diferentes (96×46 e 96×58) e ornamentos fora da
  placa (estrelas; redemoinhos no "selected"). O importador separa cada uma em **placa** (nine-slice, estrelas apagadas
  copiando uma coluna lisa, para as bordas repetirem limpas) + até seis **peças** ancoradas (esquerda/centro/direita ×
  cima/baixo da placa, campo `anchor`). No jogo a placa ocupa exatamente o retângulo lógico do botão em meia escala, em
  todos os estados: rótulo e área de clique nunca se mexem.
- Franja magenta: só pixels de borda; emblemas violeta (Crystal, Void, Gravity, Ender, Shadow, Wither, Sculk, Time) e o
  brasão usam o teste estrito (`is_chroma_strict`); selos não são limpos (o contorno é a cor da raridade).

### Convenções dos emblemas

- Sprite `<ns>:elements/<path>_<tamanho>`; `ElementVisual.emblem(id, tamanho)` escolhe 16/32/64 (o menor nativo ≥ pedido).
- **16** em selos/HUD/fita (cabeçalho do menu, espaços de Element no Body & Status, roleta de reserva); **32** na UI comum
  (Overview, cartões de espaço da seção Element, abas elementais da árvore de Skills); **64** na manifestação central da
  seção Element e na revelação da roleta.
- Sem arte: `ArcaneDraw.emblemOrGem` desenha a gema procedural na cor do Element (kit desligado ou Element de addon sem PNG).

### Perfis visuais de Element (`presentation.json` → `elements`)

| Campo | Valores |
|---|---|
| `emblem` | base do sprite (padrão `<ns>:elements/<path>`) |
| `accent`, `secondary` | cores da manifestação (padrão: cor registrada do Element) |
| `motion` | `pulse`, `rise`, `fall`, `sway`, `flicker`, `crackle`, `orbit`, `hover`, `still` |
| `ring`, `ring_speed` | `none`, `single`, `double`, `counter`, `triple`, `broken`; graus/s (sinal = sentido) — o anel de runas existente |
| `particles`, `particle_count` | `embers`, `drops`, `dust`, `flakes`, `sparks`, `shards`, `bubbles`, `motes`, `ash`, `void`, `orbit`, `runes`, `none`; 0–24 |
| `glow`, `scale` | 0–1,5; 0,6–1,4 |

Um único desenhista (`ArcaneDraw.manifest`) para todos: Fire sobe brasas e tremula, Gravity tem corpos em órbitas
inclinadas, Time três anéis em contra-rotação com marcas de mostrador, Lightning anel que salta e emblema que estala, etc.
**Só visual**: nenhum campo é fraqueza, afinidade, resistência ou habilidade. Partículas procedurais limitadas (≤ 24,
deterministas pelo tempo, sem alocação por quadro); movimento reduzido/movimento 0 = composição parada; alto contraste
tira brilho e partículas.

### Revelação por raridade (`presentation.json` → `rarities`)

`rings`, `burst`, `flash`, `duration`, `orbiters`, `rays`, `sigil`, `stages` (`RarityReveal`). Common/Uncommon: brilho e
faíscas contidos. Rare/Epic: sigilo em contra-rotação, órbitas e (Epic) raios. Legendary/Mythic: coreografia em etapas
(pulsos antes do assentamento), mais anéis, raios e órbitas. O "flash" é um brilho local limitado pelo perfil e pelo
controle de efeitos cinematográficos — nunca tela cheia, nunca pós-processamento. O `SelfTest` garante que a cerimônia
nunca diminui com a raridade. A raridade sempre vem da ficha do servidor.

### Criador de personagem — Arcane Mirror (`CreatorView.drawMirror`)

Palco: o jogador 3D ao vivo (mesma passada em perspectiva de antes, relíquias equipadas incluídas) dentro da moldura de
retrato, sobre o pedestal, com dois anéis de projeção achatados em contra-rotação. Manifestação ao abrir; pulso dourado
na troca de corpo/Random; pulso verde no Save. Coluna da direita: **só as opções reais** — os dois corpos como cartões
(ícones do kit, placa selecionada), roda do mouse troca; painel com a dica/estado do salvamento; Back, Random e Save em
placas com os ícones do kit. Sem o kit: o desenho da Etapa 4.15.1 (`drawProcedural`).

### Roleta de nascimento — Arcane Ritual of Origin (`RouletteView`)

**A roda é a mesma** (`PrizeWheel`, geometria, fatias iguais, ponteiro, giro, chances escritas nas fatias, nota "Equal
slices · % = real server odds"). Em volta: um painel único para resultado + atributos, friso sob o título, brasão do
nascimento antes do resultado (gira mais rápido esperando o servidor), resultado com emblema 64 + manifestação +
coreografia da raridade, selo com o rótulo traduzido e a chance real, atributos revelados nas barras do kit (brilho na
ponta a cada revelação), Spin/Continue/Back em placas (Continue fica "selecionado" quando o resultado está pronto). Novo
giro e Continuar com giro sobrando continuam pedindo o segundo clique. Para testar raridades raras sem mudar
probabilidades: `/respectcraft admin roulette <jogador> <raridade>` (já existente, permissão 2).

### Seção Element — Elemental Sanctum (`ElementView`)

Santuário em prisma com a manifestação do Element no centro (emblema 64, perfil de dados, coreografia curta da raridade a
cada visita), selo da raridade + chance do servidor, nome e descrição, cartões dos espaços primário/secundário (emblemas
32; o secundário só quando liberado e preenchido) e a escada de raridades (selo do kit na raridade do jogador). Para ver
outros Elements: `/respectcraft admin element replace <jogador> primary|secondary <element>`.

### Outras seções e telas de reserva

Overview (emblema + selo + barras do kit), fita do cabeçalho (emblema 16), Body & Status (emblema nos espaços), Skills
(emblema na aba elemental; manifestação na árvore vazia). Quests, Alerts, Bounty Hunt e Relics não mudaram. As telas
convencionais de reserva (`CharacterCreationScreen`, `BirthRouletteScreen`) usam o adaptador leve `client.ui.ArcaneGui`
(só blit de sprites do catálogo: cantos, friso, pedestal, emblema) — não é um framework novo.

### Como trocar ou estender a arte

- **Trocar um emblema:** substitua o PNG no kit de origem e rode `python3 tools/arcane/import_kit.py` (ou, num pacote de
  recursos, sobrescreva `textures/gui/arcane/elements/<id>_<tamanho>.png` com o mesmo tamanho).
- **Element de addon:** catálogo próprio `assets/<ns>/arcane/catalog.json` com `elements/<path>_16|_32|_64` e, se quiser
  movimento próprio, uma entrada em `assets/<ns>/arcane/presentation.json`. Nenhuma tela muda. Faltando arte, o log
  avisa (`Arcane UI: emblem ... missing`) e a gema procedural aparece.
- **Ajustar um perfil/raridade:** edite `presentation.json` (ou sobrescreva campos por um pacote: só os campos listados
  mudam). F3+T recarrega.
- **Desligar:** `arcaneSkin = false` (Display → Arcane) volta ao desenho procedural em todas as telas.
