# Handoff — Arcane Onboarding & Elemental UI (marco visual depois da Etapa 4.18.0)

**Tipo:** marco **visual, só de cliente** e independente da numeração mecânica. Não começa a Etapa 4.18.1 e não
renumera o roadmap: 4.18.1 Relic Mastery & Progression, 4.18.2 Arcane Forge, 4.18.3 Cinematic Relic Fusion e 4.18.4
Relic Synergies & Content continuam como planejadas (`docs/RELIC_EVOLUTION_ROADMAP.md`).

**Base:** `main` em `d8085cd` (Etapa 4.18.0 consolidada). Versão do mod inalterada (`0.5.7`).

## O que entrou

| Área | O que mudou | Onde |
|---|---|---|
| Kit de assets | `RespectCraft-Arcane-Onboarding-UI-Kit` preservado intocado; 85 PNGs de produção importados (54 emblemas, 13 de onboarding, 6 selos, 12 barras) | `ui_kits/arcane_onboarding_v1/source/`, `tools/arcane/import_kit.py` (`build_onboarding`, mesmo `--check`) |
| Contratos de apresentação | Perfis de Element (`ElementVisual`), revelação por raridade (`RarityReveal`), barra por atributo, carregados com o resto do Arcane UI | `ui.arcane.ArcanePresentation`, `assets/respectcraft/arcane/presentation.json` (à mão) |
| Componentes | `emblem`/`emblemOrGem`/`emblemTexture`, `rarityBadge`, `attributeBar`, `onboardingPanel`, `ornament`, `plateButton` (placa + peças ancoradas, limites fixos por estado), `manifest` (manifestação elemental), `reveal` (coreografia da raridade), `nineScaled` | `client.holo.ArcaneDraw` |
| Character Creator | **Arcane Mirror**: jogador 3D ao vivo na moldura de retrato, pedestal, anéis de projeção em contra-rotação, cartões de corpo com os ícones do kit, painel de dica/estado, Back/Random/Save em placas com ícones | `client.holo.CreatorView.drawMirror` (reserva: `drawProcedural`) |
| Birth Roulette | **Arcane Ritual of Origin** em volta da roda **inalterada**: painel, friso, brasão do nascimento, emblema 64 + manifestação + coreografia, selo traduzido + chance real, barras do kit com brilho na revelação, placas Spin/Continue/Back | `client.holo.RouletteView` (`resultKit`) |
| Seção Element | **Elemental Sanctum**: manifestação central de dados, selo + chance, nome/descrição, cartões primário/secundário com emblemas 32, escada de raridades com o selo | `client.holo.ElementView` |
| Consistência | Overview (emblema, selo, barras do kit), fita do menu (emblema 16), Body & Status (emblemas nos espaços), Skills (emblema na aba elemental, manifestação na árvore vazia) | `OverviewView`, `HoloNav`, `BodyView`, `SkillsView` |
| Telas de reserva | Adaptador leve (só blit de sprites do catálogo) para `CharacterCreationScreen`/`BirthRouletteScreen` | `client.ui.ArcaneGui` |
| Testes | `ArcaneSelfTest.onboarding`: 18 Elements × 3 tamanhos, perfis diferentes, cerimônia crescente por raridade, barras dos 6 atributos, selos, placas nine-slice, override por pacote, Element de addon sem arte | `selftest.ArcaneSelfTest` |

Guia de uso, convenções e como trocar/estender a arte: `docs/ARCANE_UI_GUIDE.md` (seção "Arcane Onboarding & Elemental UI").

## Garantias (o que **não** mudou)

- Roda da roleta: `PrizeWheel`, geometria, seis fatias iguais, ponteiro, animação de giro, parada na raridade da ficha.
- Servidor autoritativo: sorteio, chances (`ElementOddsSync`), atributos iniciais, regra do novo giro, `requestId`,
  erro/timeout, Spin/Continue (segundo clique mantido). O `rarityOdds` do catálogo do kit **não é lido**.
- Criador: só a opção Body (sem cabelo, pele, olhos ou opções fictícias); `AppearanceDraft`, validação no servidor,
  Save/Back/Random, rotação por arrasto, prévia ao vivo pela mesma passada 3D (relíquias equipadas incluídas).
- Elements sem fraquezas/afinidades/resistências/habilidades novas: os perfis são só visuais.
- Etapa 4.18.0 intacta (oito encaixes, acervo exclusivo, materiais, fila persistente, visibilidade, render das relíquias
  no corpo, favoritas, busca, pacote experimental removível). `DefeatCounter` continua fora.
- Modo WORLD: âncora, perspectiva, profundidade, navegação, hitboxes, sigilos e fenômenos inalterados; superfícies do kit
  com centro mais translúcido no WORLD; ícones/texto com opacidade própria; alto contraste sem brilho/partículas;
  movimento reduzido = composição parada; `arcaneSkin = false` volta ao procedural.
- Sem dependências novas; Calamidade/RimuLib não foram usados por esta etapa. Nenhum texto novo no idioma (só chaves
  existentes), então o `en_us.json` e sua ordem não mudaram.

## Validação feita

Veja a seção "Evidências" no fim (comandos realmente rodados e capturas em `docs/evidencias/visual_arcane_onboarding/`).

## Limitações conhecidas

- A aprovação artística é do dono: nada aqui está "aprovado".
- O kit não traz faixas de animação: toda animação é procedural (anéis de runas existentes, motes, brilhos) — nenhum
  spritesheet foi inventado.
- Os emblemas 64 aparecem com escala não inteira (48–64 unidades) na roleta e no santuário; amostragem nearest mantém o
  pixel art, mas a densidade de pixels varia com a escala do menu.
- As peças de ornamento das placas ficam ancoradas aos cantos/centro: em botões muito largos os redemoinhos do estado
  "selected" ficam nos cantos (não se estendem).
- Corpos além dos dois do jogo usariam o cartão sem ícone (só rótulo) até o kit trazer um ícone.
- Telas de reserva (convencionais) só ganharam ornamentos/emblema; continuam com o layout da 4.7.x (saem na 4.8.5).
- A seção Character não foi redesenhada (já usa o pedestal da 4.17.1); o holograma grande do jogador cobrindo o rótulo
  "HOLOGRAM" é anterior a esta etapa (visto em WORLD e SCREEN; `CharacterView` não mudou).
- A rotação da prévia por arrasto não foi exercitada no cliente real (o Xvfb não prende o mouse no mundo); o código do
  arrasto é o de antes, só a zona e a dica foram reposicionadas.
- Escalas de GUI: as placas do menu K não dependem da escala da GUI; as telas de reserva foram vistas em GUI 2 e 3.

## Evidências

Comandos (todos com saída OK nesta branch):

```bash
./gradlew build                                   # respectcraft-0.5.7.jar
bash .github/scripts/server-smoke-test.sh         # "RespectCraft self-test: OK" (inclui ArcaneSelfTest.onboarding)
python3 tools/arcane/import_kit.py --check        # arcane kit up to date (234 textures)
python3 tools/anomalous/make_content.py --check   # anomalous content OK: 954 files
python3 tools/relic/make_relic_assets.py --check  # relic assets: OK
python3 tools/relic/import_pack.py relic_packs/experimental --check
python3 tools/holo/make_sigils.py --check
python3 tools/holo/make_icons.py --check
```

Cliente real (Xvfb 1280×720, `tools/visual-test/helpers.sh`, servidor dedicado de desenvolvimento, um jogador). "Antes"
= `main` sem as mudanças; "depois" = esta branch. Mira no modo mundo por `/tp` (yaw/pitch) + clique, como nas etapas
anteriores. O log do cliente carregou `Arcane UI: 6 theme families, 234 sprites` sem erros.

| Captura | O que mostra |
|---|---|
| `01_before_creator_world` / `02_after_creator_world_arcane_mirror` | criador antes/depois (moldura, pedestal, anéis, cartões, placas) |
| `03_after_creator_body_female` | troca de corpo; Save gravou `Body: Female` no servidor (seção Character depois) |
| `04_before_roulette_idle` / `05_after_roulette_idle` | roleta antes do giro (brasão, barras vazias, placas) |
| `06_before_roulette_result` / `07_after_reveal_uncommon_crystal` | resultado comum (giro real, Uncommon) |
| `08_after_reveal_legendary_gravity`, `09_after_reveal_mythic_void` | perfis Legendary/Mythic (`/respectcraft admin roulette Ana <raridade>`, chances intactas) |
| `10_after_reveal_epic_sequence` | quadros a 2 fps de uma gravação: giro → revelação Epic (Wither) → atributos um a um |
| `11_before_overview` / `12_after_overview` | Overview (emblema, selo, barras do kit) |
| `13_before_element` / `14_after_sanctum_void` | seção Element → santuário |
| `15_after_sanctum_six_elements` | Fire, Gravity, Time, Water, Lightning, Ender (`admin element replace`) |
| `16_after_sanctum_primary_secondary` | primário Fire + secundário Ice (fita, Body & Status e abas de Skills com emblemas) |
| `17_after_screen_sanctum` | modo SCREEN |
| `18_after_fallback_no_kit` | `arcaneSkin = false`: gemas procedurais de antes |
| `19_after_reserve_roulette_gui3` | tela de reserva da roleta em GUI 3 (emblema 16, cantos e friso corrigidos) |

Correções feitas durante a validação: o friso das telas de reserva cobria o fim do título (foi para a linha divisória à
direita) e os cantos espelhados num só eixo eram descartados pelo culling (agora desenhados sem culling e menores, para
não cobrir "Skill points").
