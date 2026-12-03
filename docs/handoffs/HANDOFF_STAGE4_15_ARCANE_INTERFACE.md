# Handoff — Etapa 4.15: Arcane Interface

Reforma **só estética** do menu da tecla K (modo mundo e tela de reserva), com a base do Core Rebirth 4.14.1. Direção:
"sistema sobrenatural de uma civilização medieval fantástica" — grafite e preto com metais escuros, filetes em ouro
envelhecido/bronze/prata, runas e losangos discretos, energia mágica violeta pálida usada com parcimônia. Nada de neon
azul nem pergaminho.

**Sem mudança de lógica:** layout, navegação, seções, dados, botões, roleta (sorteio, chances, protocolo), habilidades,
networking e persistência ficaram iguais. Nenhum asset, shader, dependência ou passada de render nova.

## Onde fica o tema

| Arquivo | Papel |
|---|---|
| `client/holo/HoloStyle.java` | **Único lugar da paleta e dos símbolos.** Metais (`AGED_GOLD`, `BRIGHT_GOLD`, `BRONZE`, `SILVER`, `IRON`), energia (`ARCANE`, `AMETHYST`), estados (`VERDIGRIS`, `GARNET`, `EMBER`), placas (`GLASS_*`, `WELL`, `PLAQUE*`), texto (marfim), medidas (`INNER_INSET`, `CHAMFER`), runas (`runes`, `runeSlice`) e `roman`. Os nomes antigos (`CYAN`, `VIOLET`, `GOLD`...) continuam como **papéis** (ex.: `CYAN` = metal principal), então as views não precisaram mudar. |
| `client/holo/HoloCanvas.java` | Componentes reutilizáveis: `glass` (placa chanfrada de grafite, rede gravada, filete de ferro + filete interno de ouro, cantoneiras, losango-chave), `scan` (brilho que corre no filete), `divider` (losango central + rebites), `pill`, `bar` (poço com tampas, entalhes e gema na ponta), `button` (placa chanfrada; selecionado = losango + sublinhado), e as primitivas novas `plate`, `brackets`, `diamond`, `diamondOutline`, `runes`. |
| `HoloView`/`HoloPopup` | Cabeçalho com numeral romano num selo, losango e faixa de runas apagada (some se não couber); barra de rolagem de ferro com cabeça de losango. |
| `HoloNav` | Fita e chips como soquetes/placas chanfradas; chip ativo com losango + sublinhado; ponto de aviso vira losango. |
| `HoloBackdrop` | Só o `Tint` do fundo do Rimulib (grafite quente); o shader é o mesmo. |

Runas: fonte vanilla `minecraft:alt` (a da mesa de encantamento) por `Style.withFont` — **decoração apenas**, nunca
informação, e desligadas no alto contraste. Cores de Element, raridade, ramos de habilidade e atributos continuam as
próprias (contexto). Seções: Skills → bronze, Bounty Hunt → `EMBER` (antes laranja solto).

Desempenho: tudo são `fill`/gradientes/texto no mesmo `GuiGraphics` da superfície já existente (algumas dezenas de
retângulos a mais por placa, redesenhadas só quando a placa já redesenhava). Sem framebuffer, shader ou passada novos.
Micro-animações reaproveitam `hoverAnim`/`stage`/`scan` e respeitam `HoloConfig.motion()`.

## Evidências

`docs/evidencias/etapa4_15/`: Hub 1280×720, roleta 1280×720, Hub + roleta 854×480, seções II–VI (antes | depois) e
detalhe 2×. Cliente real (Xvfb, GUI 2), servidor dedicado local.

## Limitações / próximos passos

- Bounty Hunt não foi capturada de frente (a roda do mouse não chega na 7ª seção com a mira no ponto usado; mesma
  limitação do "antes"). Usa as mesmas primitivas das outras seções.
- As linhas/cantoneiras soltas perto dos botões da roleta já existiam antes (rastros 3D do arco), não são desta etapa.
- Telas de reserva antigas (`client.ui.Ui`, fora do menu K) não foram restilizadas.
- GUI 3 / 4K não conferidas em cliente real (os tamanhos da placa no mundo não dependem da escala da GUI).

## Validação

- `./gradlew build`: OK.
- `bash .github/scripts/server-smoke-test.sh`: OK (`RespectCraft self-test: OK`).
- Cliente real: Hub (7 seções percorridas pela roda, 6 capturadas), janela da roleta, 1280×720 e 854×480.
