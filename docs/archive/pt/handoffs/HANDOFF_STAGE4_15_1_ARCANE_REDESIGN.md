# Handoff — Etapa 4.15.1: Arcane Interface Redesign

Continuação da 4.15 (`HANDOFF_STAGE4_15_ARCANE_INTERFACE.md`), base `c64a252`. A 4.15 ainda parecia "a interface
antiga com bordas douradas"; esta etapa troca a **geometria**: cada placa ganha silhueta própria, os componentes têm
formas diferentes entre si e os elementos arcanos entram na composição (sigilos projetados, medalhões, heptagrama).
Só visual: nenhuma mecânica de RPG, rede, save ou regra mudou.

## Linguagem visual

| Peça | Forma (4.15.1) |
|---|---|
| Placas das seções | Silhueta por seção (`ui.HoloSilhouette.Kind`): Overview **CODEX** (corte fundo no alto-esquerdo, degrau no topo), Character **MIRROR** (cortes diagonais opostos), Body & Status **VESSEL** (entalhe em V, base recolhida), Element **PRISM** (paralelogramo de prisma), Skills **TOME** (entalhes de livro nas laterais), Alerts **BEACON** (flâmula com ponta), Bounty Hunt **WARRANT** (edital com pé dentado) |
| Janelas (criador/roleta) | **ALTAR** (frontão e ombros); Display: **SEAL** (octógono) |
| Fita de identidade | **RIBBON** com pontas; brasão de runas na cor da raridade do Element; ações viram **gemas em losango** |
| Abas das seções | Parada = **TABLET** (pontas laterais); ativa = **KEYSTONE** (pedra-chave apontando para a placa) |
| Cabeçalho | Medalhão com numeral romano saindo do canto, aba de título em diagonal, **lema da seção** embaixo (`gui.respectcraft.holo.motto.*`) |
| Cartões internos | Cada seção usa a própria forma: palco do jogador em **arco gótico** (ARCH, grade só dentro), cartão do Element em prisma com o cristal girando, Emoção em vaso, contratos em edital, avisos em flâmula, árvore em selo |
| Botões | **Lâminas** (paralelogramos); hover acende a aresta, selecionado ganha enchimento e marca de runa |
| Selos (pílulas) | **Gemas** com pontas laterais |
| Barras | **Cristal** inclinado com cortes inclinados, faísca na ponta e marcos de losango |
| Divisória | Inscrição assimétrica: traço que nasce apagado, nó de losango a 68% e três runas no fim |
| Rolagem | Trilho pontilhado e cursor de lâmina com gema |
| Projeção | Interlace dentro da forma, luz subindo do pé, sombra no alto, **sigilo da seção** girando devagar ao fundo (aditivo: só aparece sobre o vidro) com anel de runas em contra-giro; o do Element brilha na cor do Element |
| Contorno 3D | Segue a silhueta (`Holo3D.outline(poly)`); brilhos no meio dos cortes |
| Fundo 3D | Heptagrama das sete seções no anel de fundo; a ponta da seção ativa acende |

Sprites próprios (brancos, tingidos no jogo) em `textures/gui/holo/`: `sigil_<seção>.png` (7), `rune_ring.png`,
`orb.png`, gerados por `python3 tools/holo/make_sigils.py` (`--check` confere se estão em dia; determinístico).
Filtro linear só nesses sprites.

## Onde fica

- `ui/HoloSilhouette` (puro, no `SelfTest`): polígonos, faixas de preenchimento, área, perímetro e
  `minPlateHeight`.
- `client/holo/HoloStyle.Theme`: forma, sigilo, posição/tamanho/giro do sigilo e lema por seção.
- `client/holo/HoloCanvas`: `body`, `card`, `gridIn`, `titleTab`, `medallion`, `sprite`, `blade`, `gemTag`, `rhombus`,
  `polyline`, `spanGradient`, `managed` (lotes aninhados viram um só), e os novos `bar`/`button`/`pill`/`divider`/`scan`.
- `HoloPanel.silhouette(...)`: cache da forma por tamanho (o contorno 3D lê o mesmo polígono).

## Rolagem até a Bounty Hunt (investigação)

Causa: as placas encolhem até o conteúdo (`HoloMenu.fitHeight`, mínimo fixo de 120). A Alerts vazia ficava com ~120
de altura e terminava **acima da mira** (centro da vista, y = 180 do layout de 360; topo das placas em 48). Com a mira
fora de qualquer placa, `HoloWorldInput.onScroll` não consome a roda (regra da 4.8.4-B: roda só com a mira numa placa),
então o vanilla trocava o slot da hotbar e o arco nunca passava da 6ª seção.

Correção: altura mínima da placa da frente = `HoloSilhouette.minPlateHeight` (cobre o centro da vista + 36 de folga,
nunca acima do máximo). A regra da roda não mudou. Conferido no cliente real: a roda percorre as sete seções.

Também corrigido: o contorno 3D das placas recuadas atrás da janela (criador/roleta) era desenhado por cima dela
(as "cantoneiras soltas" vistas nas capturas da 4.15). Atrás de uma janela aberta o contorno agora some.

## Desempenho e acessibilidade

Sem shader, passada ou framebuffer novos. O corpo de uma placa é preenchido por faixas (poucas dezenas de retângulos,
recalculadas só quando o tamanho muda); arestas diagonais são degraus de 1 px; sigilos são 2 blits por placa.
Alto contraste: sem sigilos, interlace, runas ou realces; vidro opaco e bordas na cor da seção. `motion = 0` para o giro
dos sigilos e dos medalhões. Textos e regiões de clique continuam nos mesmos lugares (o retângulo do painel é o mesmo).

## Evidências

`docs/evidencias/etapa4_15_1/`: Hub, roleta e seções (4.15 | 4.15.1) em 1280×720, Hub + roleta em 854×480, detalhe e a
folha dos sigilos. Cliente real (Xvfb, GUI 2).

## Limitações

- Clique continua pelo retângulo do painel (um clique num canto cortado ainda conta como na placa).
- O criador (janela I) não foi capturado nesta etapa; usa a mesma janela ALTAR e o palco em arco do Character.
- GUI 3/4K não conferidas em cliente real. Telas de reserva (`client.ui`) seguem com o visual antigo.

## Validação

- `./gradlew build`: OK. `python3 tools/holo/make_sigils.py --check`: OK.
- `bash .github/scripts/server-smoke-test.sh` (inclui o `SelfTest` das silhuetas): OK (`RespectCraft self-test: OK`).
- Cliente real: sete seções pela roda, roleta, 1280×720 e 854×480.
