# Handoff — Etapa 4.15.6: Time Warp — Anomalous Expansion

Branch `claude/affectionate-feynman-wto5fc`, empilhada sobre a 4.15 (`claude/keen-hamilton-mdwmuu`, PR #57, que contém
a 4.14 e a 4.13.3). Versão pública **0.5.7** (inalterada). Assets do dono: `anomalous-pocket-watch-assets.zip`,
`anomalous-beta-complete-gerador.zip` (script, `asset-manifest.json`, `en_us.fragment.json`, `progression-spec.json`) e
`anomalous-beta-complete-local.zip` (270 PNGs gerados na máquina do dono — **não** entram no repositório nem no jar).

## 1. Texturas: geradas na instalação do jogador

- `client.anomalous.AnomalousTexturePack` é um pacote de recursos embutido, **obrigatório e no fundo da pilha** (pacotes
  do jogador continuam podendo trocar tudo). Ele responde por cada destino do `asset-manifest.json` (copiado sem mudança
  para `assets/respectcraft/anomalous/`): lê a origem no **Programmer Art da instalação** (pacote embutido
  `programmer_art`, aberto só para leitura, nunca ativado), senão no vanilla da instalação; aplica `anomalous.AnomalousPaint`
  e devolve o PNG (cache em memória); o `.mcmeta` da origem (água animada) vai junto. Nada é gravado em disco.
- `AnomalousPaint` é a conta do `build-anomalous-beta.ps1`, operação por operação (`copy`, `grass_tint`, `foliage_tint`,
  `water_*_beta`, `copper_*`, `netherite_*`, `grass_side_composite`) + o filtro de 10% (Rec.709) aplicado **uma vez**;
  arredondamento metade-para-par como o `[Math]::Round` do .NET.
- **Conferido contra os PNGs do dono:** `bash tools/anomalous/check_paint.sh <pasta do pacote local>` compila o mesmo
  `AnomalousPaint` e compara os 270: **267 idênticos, 3 com diferença máxima de 1/255** (pixels semitransparentes do gelo,
  arredondamento do GDI+). O `ImageIO` aplica gama em PNG cinza, por isso o verificador lê o raster cru (o stb do jogo não
  aplica).
- Extra fora do manifesto: `textures/entity/boat/anomalous_oak.png` (barco de carvalho da instalação, mesma receita) para
  o barco Anomalous. Alias: a placa é servida também em `entity/signs/anomalous_oak` (material da `WoodType`). Baú e cama
  entram nos atlas vanilla por `assets/minecraft/atlases/{chests,beds}.json` (fontes `single`).
- O jar público leva só o `asset-manifest.json` (metadados) e o PNG do relógio de bolso (arte do dono). Sem PNG da Mojang.

## 2. Conteúdo registrado (`com.respectcraft.anomalous`)

- **88 blocos** (`AnomalousBlocks` + a água em `AnomalousFluids`): terreno, minérios e blocos de minério (8 + 9, cobre e
  netherite nas formas clássicas do dono), carvalho completo (tronco, madeira, tábuas, folhas, muda, escada, laje,
  cerca, portão, porta, alçapão, botão, placa de pressão, placa), pedra trabalhada (escadas/lajes/muros de pedregulho,
  musgoso, pedra, tijolos de pedra, tijolos, arenito), vidro/painel, lã vermelha, porta e alçapão de ferro, bancada,
  fornalha, baú, cama vermelha, tocha, plantas (capim, capim alto, dente-de-leão, papoula, cana, cacto, arbusto seco,
  cogumelos, vitória-régia, trigo). Propriedades copiadas do vanilla equivalente (`Properties.ofFullCopy`).
- O que o vanilla amarra a blocos vanilla fica em `AnomalousBlockTypes`: grama (espalha para a terra Anomalous, farinha
  de osso = capim/flores Anomalous), terra arada (volta à terra Anomalous), trigo (semente Anomalous), cacto (empilha no
  próprio), vitória-régia (qualquer fonte da tag `minecraft:water`), gelo (derrete em água Anomalous), bancada (o
  `CraftingMenu` aceita a nossa), baú/cama/placa (tipos de block entity próprios), fornalha (tipo vanilla `furnace`
  aceita o bloco por `BlockEntityTypeAddBlocksEvent`). Enxada em terra/grama Anomalous → terra arada Anomalous
  (`BlockToolModificationEvent`).
- **Água Anomalous** (`respectcraft:anomalous_water`): fluido próprio (a textura clássica não cabe no tipo de fluido da água
  vanilla), propriedades da água (nada, afoga, apaga fogo, hidrata, barcos, vira fonte) e **na tag `minecraft:water`**
  (pesca, cana, neblina debaixo d'água, chegada segura do Time Warp). Balde vazio vanilla ou Anomalous pega a fonte e vira
  balde de água Anomalous. Textura sem tint (já é azul).
- **Itens:** materiais, comida, utilidades (balde, tesoura, isqueiro, vara, arco, flecha, barco `Boat.Type`
  `RESPECTCRAFT_ANOMALOUS_OAK`), relógio comum com os 64 quadros (predicado vanilla `time`), 30 ferramentas, 24 peças de
  armadura + Anomalous Turtle Shell (respiração aquática fora d'água como o casco vanilla). Predicados vanilla (`pull`,
  `pulling`, `cast`, `time`) são as mesmas funções do vanilla registradas nos itens Anomalous. Couro tingível (camada 0).
- **Aba criativa:** tudo na aba existente do RespectCraft (relógio de bolso primeiro). Faces e quadros não são itens.

## 3. Progressão (`AnomalousMaterials`, no `SelfTest`)

| Anomalous | Equivale a | Durab. | Vel. | Dano | Extração |
|---|---|---|---|---|---|
| Madeira | Pedra | 131 | 4 | +1 | `incorrect_for_stone_tool` |
| Pedra | Ferro | 250 | 6 | +2 | `incorrect_for_iron_tool` |
| Ferro | Diamante | 1561 | 8 | +3 | `incorrect_for_diamond_tool` |
| Diamante | Netherite | 2031 | 9 | +4 | `incorrect_for_netherite_tool` |
| Ouro (spec) | — | 128 | 14 | +1 | ferro, encantamento 24 |
| Netherite (spec) | acima do netherite | 2539 | 11 | +5 | netherite, resistente a fogo |

Base de ataque por ferramenta = a do degrau vanilla (o machado e a enxada mudam por material). Armaduras: couro = malha,
malha = ferro, ferro = diamante (resistência 2), diamante = netherite (3, 0,1), ouro = defesa/durabilidade do ferro com
encantamento 25, netherite = netherite com fator 44 (~+20%), resistência 4,0 e 0,15 de repulsão; casco com fator 33.
Camadas `respectcraft:textures/models/armor/anomalous_<material>_layer_1|2.png` (+ `_overlay` no couro). Reparo com o
material Anomalous (couro com couro vanilla e casco com escama de tartaruga: não existe par Anomalous). **Valores de
ouro, netherite e armaduras são as recomendações do `progression-spec.json`** (marcadas lá como "não aprovadas"): ajuste
em `AnomalousMaterials` se o dono decidir outros. Equipamentos vanilla não mudam.

## 4. Dados gerados (`tools/anomalous/make_content.py`)

Fonte: a tabela do script + o manifesto + os dados do próprio jar 1.21.1. Para cada bloco/item Anomalous o vanilla
equivalente é copiado com `minecraft:X → respectcraft:anomalous_X` e as texturas do manifesto: 88 blockstates, 167
modelos de bloco, modelos de item (arco, vara e relógio com os próprios overrides), 85 loot tables (fortuna, toque de
seda, tesoura vanilla **ou** Anomalous), **179 receitas** (as vanilla remapeadas + feitas à mão: malha = ferro e linha
alternados no desenho da peça, netherite = 4 diamantes + 4 ouros, ferramentas/armaduras de netherite por receita normal,
lã vermelha = 4 linhas, neve = 4 gelos, relógio de bolso), tags vanilla (mineração, nível de ferramenta, logs, leaves,
dirt...; tags de **ingrediente** de receitas vanilla ficam de fora para não misturar progressões), `c:tools/*`,
`neoforge:enchanting_fuels`, combustíveis (data map) e o worldgen (§5). Idioma: `en_us.fragment.json` do dono + extras,
mesclado sem tocar nas outras chaves. `generated.json` lista o que é do gerador; `--check` roda no CI.

## 5. Worldgen

- `noise_settings`: pedra/água padrão e superfície (leito, areia, cascalho, grama, terra) Anomalous.
- Features próprias em `worldgen/{configured,placed}_feature/time_warp/*`: carvalho Anomalous, minérios no
  pedregulho/pedra Anomalous com distribuição das versões antigas (carvão 20×0–127, ferro 20×0–63, cobre 8×0–95, ouro
  2×0–31, redstone 8×0–15, diamante 1×0–15, lápis 1 trapézio 0–32, esmeralda 3×4–31 só nas ilhas), discos de
  areia/argila/cascalho, flores, capim, cana, cogumelos. `placed_feature/time_warp_trees` saiu (virou `time_warp/trees`).
- **Mar ~90%:** novo ruído `worldgen/noise/time_warp_islets` (×0,26) somado ao `island_value`; limiar da ilha 0,245 → 0,16
  (`shape`) e fronteira de bioma 0,445 → 0,36. Assentamentos: spacing 40→52 / separation 16→20 para manter a raridade.

| seed | água antes | água agora | ilhas (16 km×16 km) antes → agora | casas/km² | assentamentos/km² |
|---|---|---|---|---|---|
| 1 | 95,52% | **91,22%** | 121 → 214 | 2,10 | 0,09 |
| 42 | 94,67% | **90,09%** | — → 206 | 2,39 | 0,13 |
| 20111118 | 95,48% | **90,82%** | 117 → 214 | 2,21 | 0,13 |

(Assentamentos antes: 0,09–0,12/km²; casas crescem com a terra, por km² de terra ficam iguais.)

## 6. Construções

`TimeWarpPiece`/`TimeWarpPathPiece` constroem com `AnomalousPalette` (vanilla → Anomalous com as mesmas propriedades;
cozido na fornalha continua vanilla). Baús Anomalous com os loots de sempre; os loots trocaram os itens com par por
Anomalous e o relógio do assentamento virou o **relógio de bolso**. **Para as `.nbt` futuras:** processador
`respectcraft:anomalous_palette` e lista `worldgen/processor_list/time_warp/anomalous.json` (bloco vanilla do template →
Anomalous; conteúdo de baús/placas preservado). Estrutura nova = template pool com essa lista + `structure` jigsaw +
`structure_set` próprio (frequência/raridade pelo `spacing`/`separation`/`frequency` do conjunto), biomas pela tag
`respectcraft:time_warp_land`. Nenhuma construção nova nesta etapa.

## 7. Anomalous Pocket Watch

- `respectcraft:anomalous_pocket_watch` (`dimension.timewarp.AnomalousPocketWatchItem`, GeckoLib): geo, animações,
  textura e `models/item` do dono **sem mudança**; projeto Blockbench em `model_sources/item/`. Renderizador só no
  cliente (`client.timewarp.PocketWatchRendering`).
- Uso: o item entra em "uso" (sem animação vanilla); o servidor aceita/recusa em `TimeWarpTravel.beginCharge`
  (dimensão, ausente, cooldown, viagem em curso), conta **60 ticks de servidor** em `chargeTick` e viaja; `onStopUsing`
  (soltar, trocar de item, etc.) cancela. Escala 3,33:1, chegada segura, cooldown gravado, multiplayer e persistência
  são os da 4.15, sem mudança.
- Animações (nomes exatos): controlador `hands` = `idle` em laço; controlador `watch` = `closed` parado, gatilho
  `activate` = `open` (0,8 s) → `temporal_error` em laço a 3,0/2,2 ≈ 1,36x (`TimeWarpRules.temporalErrorSpeed`), gatilho
  `close` no cancelamento e na conclusão. Gatilhos GeckoLib pelo servidor (vistos por quem acompanha).
- Efeitos (`TimeWarpFx`, único dono, Calamidade API v1): anéis + luz presos ao jogador durante a carga (parados no
  cancelamento/fim), lampejo + coluna no ponto de partida, anel no chão de chegada. Sem `film`/`shake`/câmera.
- Obtenção no Overworld: receita relógio vanilla + 4 cacos de ametista; também no baú dos assentamentos. Recuperação sem
  relógio (olhar para o céu 15 s) agora procura o relógio de bolso. Config: a chave `clockTravel` foi mantida (só o
  comentário mudou).

## 8. Validação

### Executado nesta sessão
- `./gradlew build` → `build/libs/respectcraft-0.5.7.jar` (sem PNG da Mojang dentro; único PNG novo = relógio do dono).
- `bash .github/scripts/server-smoke-test.sh` → **exit 0**: `RespectCraft self-test: OK` (casos novos: filtro, tints, água,
  composição, velocidade do temporal_error, tiers e armaduras contra o vanilla), Time Warp com **0 blocos estranhos e 325
  Anomalous** na amostra, água nas três seeds dentro de 88–93%, censo, e
  `/respectcraft warp anomalous`: `88 blocks, 0 without loot, 179 recipes | harvest wood->iron_ore true,
  wood->diamond_ore false, stone->diamond_ore true, iron->obsidian true | stone pickaxe on diamond ore drops 1x
  respectcraft:anomalous_diamond | diamond sword 8.0 (vanilla netherite 8.0) | iron pickaxe uses 1561 (vanilla diamond 1561)`.
- `python3 tools/anomalous/make_content.py --check` e `bash tools/anomalous/check_paint.sh` (267/270 exatos, máx. 1/255).
- **Cliente real** (Xvfb, llvmpipe, 1280×720), evidências em `docs/evidencias/stage4_15_6/`: vitrine de blocos com as
  texturas geradas (Programmer Art da instalação; vidro, folhas, plantas, água, portas, baú duplo, cama, placa), muda que
  cresceu em carvalho Anomalous, inventário (ícones, relógio GeckoLib na GUI), relógio em primeira e terceira pessoa,
  armaduras equipadas (diamante, ouro, couro tingido, netherite, malha, ferro, casco), carga com os efeitos do Calamidade,
  cancelamento (`charge cancelled after 21 of 60 ticks`), entrada (mar e terra), casa/assentamento/costa no Time Warp,
  saída e recuperação sem relógio. Logs do servidor nessas rodadas:
  `Ana pocket watch charge cancelled after 21 of 60 ticks` · `Ana entered (minecraft:overworld 6 2) -> respectcraft:time_warp 1, 63, 0 (ocean)` ·
  `Ana entered (minecraft:overworld 1 1) -> respectcraft:time_warp 0, 70, 0 (land)` ·
  `Ana left (respectcraft:time_warp 1 41) -> minecraft:overworld 1, -60, 134 (land)` ·
  `Ana drifted back without a clock -> minecraft:overworld 1, -60, 134`.
- Os outros testes do repositório (`bbsync`, kits de rig e de cenas, shaders, exportador) continuam sem falhas.

### Não verificado / limitações
- Chegada no mar: com a água Anomalous o jogador afunda devagar se não nadar, como na água vanilla (respiração
  aquática de 60 s da 4.15 continua). Nadar/afogar/barco vêm do tipo de fluido do NeoForge (não são o código da água
  vanilla): `player.isInWater()` é falso na água Anomalous; o código do mod que precisa disso usa `isInFluidType()`.
- O GeckoLib 4.9.3 registra `Unsupported geometry json version: 1.21.0` para o geo do relógio, mas carrega e desenha o
  modelo (visto nas capturas). O arquivo é o do dono; trocar só o `format_version` para `1.12.0` calaria o aviso.
- Instalação **sem** Programmer Art (pacote ausente no índice): cai no vanilla da instalação (com o mesmo ajuste/filtro);
  não testado em cliente.
- Áudio (sem OpenAL no container), GPU real/Fabulous e distâncias maiores: não testados.
- O nível de extração dos blocos Anomalous segue as tags vanilla (ex.: minério de diamante Anomalous pede ferro vanilla
  ou pedra Anomalous); ferramentas vanilla também quebram blocos Anomalous.
- Vermelhão, lápis e esmeralda Anomalous são só materiais (sem fio de redstone/comércio próprios); lápis Anomalous serve
  na mesa de encantamento (`neoforge:enchanting_fuels`).
- Mundos do Time Warp gerados antes desta etapa mantêm os chunks já gerados com blocos vanilla; chunks novos saem
  Anomalous e com a nova distribuição de ilhas (pode haver costura na fronteira). Recomende backup.
