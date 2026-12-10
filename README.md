# RespectCraft

RPG de humor para **Minecraft Java 1.21.1** com **NeoForge 21.1.x**. Versão atual: **0.6.0 — Dimensional Awakening**
(pre-release de desenvolvimento: **não** é um RPG completo; vários recursos são experimentais ou têm arte provisória —
veja [Estado e limitações](#estado-e-limitações)).

> **Etapa 4.7.1 — migração de identidade (quebra compatibilidade).** O projeto se chamava TupiniCraft até a 0.5.x
> antiga; desde a Etapa 4.7.1 o mod é RespectCraft também por dentro: mod id e
> namespace `respectcraft`, pacote `com.respectcraft`, jar `respectcraft-<versão>.jar`, comando `/respectcraft` e configs
> `respectcraft-*-server.toml`. Mundos, fichas e configs criados com o nome antigo **não** são carregados: itens,
> as entidades e os dados do personagem desses mundos somem. Comece um mundo novo (e faça backup dos antigos).

## Funcionalidades

- **Menu holográfico do personagem** (tecla **K**, Etapas 4.8.1, 4.8.4-A, 4.8.4-B e 4.8.4-C): placas flutuantes num arco, **paradas no
  mundo** na frente de onde o jogador olhava (ele continua andando, pulando e olhando em volta; dá para dar a volta
  nelas). **K** invoca e dispensa; **R** (*Recall*, configurável em Controles) traz as placas para a frente da mira
  atual. A posição evita paredes (em sala pequena as placas chegam mais perto, com o mesmo tamanho aparente). Seções
  Overview, Character, Body & Status, Element e Skills, o próprio jogador em 3D, partículas e animações de
  abertura/fechamento. **Mire e clique** (botão esquerdo ou direito) para navegar, comprar habilidades, arrastar a
  árvore e os controles do Display; a roda sobre uma placa gira o arco. Clicar numa placa nunca ataca, minera ou usa o
  que está atrás dela, e fora das placas os controles do Minecraft continuam normais. Segurar **Alt esquerdo** (modo
  cursor, configurável) solta o mouse para apontar com o cursor sem girar a câmera. A tela antiga da 4.8.1 fica como
  reserva de desenvolvimento (`mode = "SCREEN"`). Opções em `config/respectcraft-holomenu-client.toml`.
- **Character Creator** (primeira vez na tecla **K**, depois em Appearance no menu): janela holográfica no mesmo arco
  do menu, no mundo (o jogador continua andando e olhando), com o próprio jogador em 3D como prévia ao vivo (arrastar
  gira) e só **Body** (setas, clique no valor ou a roda do mouse sobre a opção; botão Random; a seleção de cabelo saiu na
  Etapa 4.16.1). A pele e o rosto são sempre os da skin da conta. Save só termina com a confirmação do servidor; o primeiro
  personagem segue direto para a roleta (Character Creator → Birth Roulette → Hub, tudo no mundo).
- **Roleta de nascimento:** sorteio no servidor de um **Element** (18, em seis raridades: Common 41,5% — Fire, Water,
  Earth, Ice; Uncommon 25% — Lightning, Crystal, Poison; Rare 20% — Blood, Redstone, Light; Epic 10% — Sculk, Wither,
  Ender; Legendary 3% — Shadow, Gravity, Dragon; Mythic 0,5% — Void, Time — a raridade sai primeiro, depois o Element), dos
  6 atributos (Força, Agilidade, Vigor, Inteligência, Carisma, Sorte), com **um** novo giro opcional. Todo Element pode
  sair para qualquer personagem (o corpo escolhido no criador não influencia o sorteio). Continuar confirma o resultado. A roda tem seis fatias iguais (o tamanho
  não é a chance) e mostra em números as chances reais configuradas no servidor. Só **Fire** tem árvore elemental (exemplo
  funcional e experimental da Etapa 4.16: passivas, ativa e finalização exclusiva); os outros Elements ainda não têm
  habilidades (ícones provisórios na cor de cada um). Addons registram Elements e árvores próprios
  ([`docs/ELEMENTAL_SKILLS_GUIDE.md`](docs/ELEMENTAL_SKILLS_GUIDE.md)).
  Personagens criados antes da 4.7 mantêm a origem social antiga (Favela, Sertão etc.) até usarem o novo giro.
- **Idioma:** todo texto visível do mod está em inglês (`en_us.json` completo); `pt_br.json` traduz só as chaves novas
  da Etapa 4.14 (avisos, missões); o resto cai no inglês.
- **Skill Trees:** abas Combate, Sobrevivência e Malandragem, 15 habilidades convencionais compradas com pontos ganhos
  por nível de XP, mais a árvore elemental de Fire (experimental) para quem nasceu com Fire.
- **Body & Status (menu K, Etapa 4.16.1):** painel RPG com os valores efetivos do personagem — Resistances (fogo,
  físico, explosão, queda, outros), Immunities & Absorption, Passive Effects (passivas elementais equipadas nos dois
  espaços, modificadores de atributo das habilidades e da ficha) e Temporary Effects (buffs/debuffs com duração). Só o
  que está ativo aparece (passiva superada pela evolução ou de Element trocado some). Também em
  `/respectcraft status [player]`. O inventário vanilla não tem mais painel ao lado e a tela de jogo não tem mais o orbe
  de Emoção (a Emoção saiu do Core na 4.16.1; dados antigos são descartados com segurança).
- **Escala por atributos (Etapa 4.16.2):** cada habilidade define como Força, Agilidade, Vigor, Inteligência, Carisma
  e Sorte mudam as próprias propriedades (dano, alvos, recarga, alcance, redução de dano, proteção de aliados…), com
  base, teto, limiares e condições mostrados no menu K e no Body & Status. Exemplos experimentais na árvore de Fire.
  Guia para addons: [`docs/ATTRIBUTE_SCALING_GUIDE.md`](docs/ATTRIBUTE_SCALING_GUIDE.md).
- **Consumíveis:** só a infraestrutura (`ConsumableEffects`, efeitos temporários e atrasados) continua; o catálogo do
  Core está **vazio** desde o hotfix 0.5.7 (os seis consumíveis da Emoção saíram na 4.16.2 e os três da Etapa 3.1 no
  hotfix; pilhas de mundos antigos viram o item vanilla parecido).
- **Animações do jogador com GeckoLib:** o jogador é desenhado por um rig integrado ao `PlayerRenderer` vanilla
  (skins, armaduras e itens preservados), com biblioteca de combate e sequências sincronizadas pelo servidor.
- **Finalizações cinematográficas** entre dois personagens, com câmera dinâmica. Desde a Etapa 4.8 o motor aceita
  participantes com rigs GeckoLib diferentes (jogador × jogador, jogador × mob, mob × jogador, chefe × jogador),
  cada um no próprio rig.
- **Execuções reais (Etapa 4.10.1):** a finalização concluída mata o alvo como uma morte normal do Minecraft (loot, XP,
  estatísticas, conquistas, mensagem de morte); totem, invulnerabilidade, PvP desligado e proteções do servidor
  continuam valendo. Cancelar (Shift, `/stopitstopnow`, dano, saída) nunca mata. **Chefes** (Wither, Dragão do Fim e
  qualquer `c:bosses`/`respectcraft:bosses`) morrem normalmente em combate, mas finalizações comuns são recusadas contra
  eles antes da cena: no futuro cada chefe terá a própria finalização exclusiva, desbloqueada por progressão.
- **Efeitos das finalizações (Etapa 4.10)** pelo motor **Calamidade_Awakening**: cada finalização tem um efeito
  protagonista (HERO) que acompanha a cena — linhas de foco no Takedown (discreto), arco rente ao chão na Rasteira
  (médio) e cúpula de pressão no Combo (o mais intenso) —, luz e anel no chão a cada golpe, impact frame no golpe de
  força 3, onda de poeira nas quedas e céu escurecido contra chefes. Respeitam as opções de acessibilidade do
  Calamidade (intensidade dos efeitos de tela, ocultar clarões, efeitos de movimento). A câmera continua a do RespectCraft.
- **Avisos holográficos automáticos (Etapa 4.11):** cartões no canto da tela com o visual do menu K quando um chefe
  aparece ou é derrotado, um portal do Nether é aceso, você chega ao Inverted Realm ou algo acontece na caça a
  recompensa — com distância e direção até o evento e um farol de luz do Calamidade_Awakening no local. Todos ficam na
  nova seção **Alerts** do menu K (botão ✉ com os não lidos). Chefes, portais e eventos que ainda vão chegar usam o
  mesmo caminho. Opção "Notice cards" no painel Display.
- **Caça a recompensa (Etapa 4.11):** aba **Bounty Hunt** do menu K (ou `/respectcraft bounty`): ponha um preço na
  cabeça de outro jogador online usando a pilha da mão principal como recompensa, por 1, 3 ou 7 dias de jogo. Caçadores
  aceitam o contrato, veem a distância aproximada e a direção do alvo e recebem a recompensa ao matá-lo ou finalizá-lo.
  Ao expirar (ou se for cancelado antes de alguém aceitar), os itens voltam a quem pagou.
- **Relíquias (Relic Framework, framework + protótipos de desenvolvimento):** cada cópia de uma relíquia é única — origem
  numa "realidade" (um número só de lore, ex.: `#0958…329`), qualidade, rolagens de stats e cor da gema sorteadas uma
  vez no servidor e nunca de novo. Até **oito equipadas — 3 primárias + 5 secundárias** (Etapa 4.18.0; seção **Relics** do menu K: equipar, mover, mostrar/esconder, comparar
  cópias, favoritar, proteger, ver valor sorteado × efetivo); as equipadas aparecem **no corpo** (flutuando, no peito,
  no pulso, no tornozelo) e acompanham animações e armadura. Relíquias e materiais ficam só no cofre do menu K (nunca no inventário). Cinco teclas de habilidade seguem as relíquias
  equipadas com ativa (a 1 em **G**; **Shift** = ação alternativa). Definições são JSON (`data/<ns>/relics/`); guia em
  [`docs/RELIC_DEVELOPMENT_GUIDE.md`](docs/RELIC_DEVELOPMENT_GUIDE.md). Há três protótipos de desenvolvimento e, desde a
  Etapa 4.17, o pacote desligável **Experimental Relic Collection** (20 relíquias com modelo 3D, animação de repouso,
  ícone animado e cores por cópia; 6 com mecânica, o resto marcado como placeholder), tudo por comando de operador
  (`/respectcraft relic give|givepack|demo`), sem loot de sobrevivência. A seção Relics mostra encaixes, cofre em
  grade e uma vitrine 3D que gira.
- **Arcane UI (Etapa 4.17.1):** o menu K ganhou a arte do *Arcane UI Asset Kit*: seis famílias de tema (Imperial Arcane,
  Celestial Observatory, Ancient Codex, Obsidian Reliquary, Alchemical Apparatus, Enchanted Crystal), uma por seção ou
  uma para tudo (página **Arcane** do Display). A seção Relics foi refeita: encaixes com estados, prateleira das
  favoritas, cofre com **busca por texto**, vitrine com pedestal, cartões de habilidade e barra de XP do tema; no mundo a
  vitrine fica à esquerda e as placas são translúcidas, na tela fica à direita com molduras ilustradas. Guia em
  [`docs/ARCANE_UI_GUIDE.md`](docs/ARCANE_UI_GUIDE.md).
- **Missões e janelas do sistema (Etapa 4.14):** o sistema revela missões quando as coisas certas acontecem (conquistas,
  mortes, finalizações, dimensões, outras missões) — algumas secretas. Janelas cinematográficas diante da visão
  anunciam descobertas, objetivos, conclusões e perigos sem travar os controles (tamanho, posição, opacidade, volume,
  duração, animação e efeitos no painel Display, com botão Preview). Seção **Quests** no menu K (filtros, objetivos,
  recompensas, Accept/Track/Abandon/Claim) e rastreador compacto na tela. Missões são dados de datapack: formato e
  exemplos em [`docs/QUESTS.md`](docs/QUESTS.md). Três iniciais: *A Journey Begins*, *A Fruitful Encounter* (secreta) e
  *Beyond the Unknown*.
- **Dimension Rifter (Phase 1, validada na 0.6.0):** bancada arcana 1×1×2 (modelo GeckoLib com brilho próprio e nove animações
  sincronizadas) com **tela própria** feita do kit Arcane Dimensional UI (Navigation, Discovery, Journal e
  Authorization; fora do menu K). Varra o espaço atrás de sinais, digite códigos de destino, libere rotas com chaves e
  requisitos e viaje com segurança para o Overworld, o Nether e o Inverted Realm (código `VRTX-7Q2M` + Dimensional Key).
  O Time Warp pode ser registrado (`W4RP-ECH5`), mas continua selado: a viagem é só pelo Anomalous Pocket Watch.
  **Phase 2 (experimental, em desenvolvimento na branch, ainda sem release):** no modo **Resonance** da seção Discovery
  o jogador escolhe materiais do próprio inventário (pré-visualização grátis), e o servidor resolve um perfil de geração
  imutável (arquétipo, terreno, biomas, minérios, criaturas) com um código `RFT-…` (mesmo mundo) ou a partir de uma
  semente `PRC-…` (reproduzível com os mesmos dados). Viajar leva a uma região própria do nível experimental
  `respectcraft:rift_experimental`, com terreno gerado de verdade a partir do perfil. Itens só são consumidos depois que o
  teleporte é confirmado. Um diário pessoal guarda destinos descobertos, liberados, visitados e favoritos e o ponto de
  retorno; a **Dimensional Key** abre uma fenda de volta em qualquer lugar. Destinos são dados de datapack
  (`data/<ns>/rifter_destination/`). Guia: [`docs/DIMENSION_RIFTER.md`](docs/DIMENSION_RIFTER.md); roadmap (mundos
  procedurais, WorldForge, efeitos do Calamidade): [`docs/DIMENSION_RIFTER_ROADMAP.md`](docs/DIMENSION_RIFTER_ROADMAP.md).
  Admin: `/respectcraft rifter` (`anim`, `check`, `codes`, `resolve`, `verify`, `journal`, `resonance`).
- **Time Warp (Etapa 4.15):** uma dimensão que parece um mundo antigo do Minecraft esquecido há anos — um oceano quase
  sem fim sob neblina densa, grama de verde forte, ilhas raras e, às vezes, casas de madeira, pedregulho ou terra e até
  um raro "servidor abandonado" com caminhos, plantações e docas. Ninguém mora lá. **Segure o botão de usar com o
  Anomalous Pocket Watch** (3 s; receita: relógio + 4 cacos de ametista) no Overworld para entrar e no Time Warp para sair; cada bloco andado lá vale **3,33 blocos** no
  Overworld. Leve um barco. Ficar mais de três minutos não é recomendado: o Sistema avisa, a neblina fecha e coisas
  estranhas começam a acontecer. Sem relógio, fique parado olhando para o céu por 15 s para voltar ao ponto de entrada.
  Admin: `/respectcraft warp` (`enter|leave`, `status`, `exposure`, `happen`, `survey`, `census`, `pieces`, `check`, `anomalous`).
  Lá tudo é **Anomalous** (Etapa 4.15.6): blocos, minérios, ferramentas e armaduras próprios com a cara do Minecraft
  Beta, um degrau acima do vanilla equivalente (madeira Anomalous = pedra, …, diamante Anomalous = netherite). As
  texturas são montadas no seu próprio jogo a partir do Programmer Art da sua instalação — o mod não traz imagens da
  Mojang e não liga o Programmer Art no resto do jogo.
- **Inverted Realm (Etapa 4.9, MVP de teste):** dimensão de **céu roxo** em crepúsculo eterno (horizonte magenta,
  estrelas fracas, sem nuvens, luz levemente violeta), bioma Twisted Wilds com grama violeta, árvores retorcidas de copa
  carmesim, penhascos de terracota roxa, brotos de ametista que brilham, lagos violeta e ilhas flutuantes no alto.
  Entrada pelo **Dimension Rifter** (código `VRTX-7Q2M` ou varredura + Dimensional Key) ou por comando de admin
  (`/respectcraft realm enter|leave`); ainda sem portal próprio.
- **Madeira Retorcida:** conjunto completo (tronco, madeira, tábuas, escada, laje, cerca, portão, porta, alçapão, botão,
  placa de pressão, escada de mão, placas, placa pendurada, estante, bancada, barco e barco com baú), na aba do mod.
- **Agua-vivas:** Giant Jellyfish e Baby Jellyfish flutuam no céu do Inverted Realm (passivas por enquanto), com ovos
  na aba do mod.

## Instalação

1. NeoForge **21.1.265 ou mais novo (21.1.x)** para Minecraft 1.21.1, com **Java 21**.
2. Na pasta `mods`, **cinco jars**: `respectcraft-<versão>.jar`, **GeckoLib 4.9.3** (não a 5), **SmartBrainLib 1.16.11**,
   **Rimulib 1.3.0** para NeoForge ([CurseForge](https://www.curseforge.com/minecraft/mc-mods/rimulib/files/9676532)) e
   **Calamidade_Awakening 0.16.9** (`calamidade_awakening-0.16.9.jar`; a 0.16.9 não tem release próprio: o jar é o do
   `dist/` da branch dela, fixado por commit e SHA-256 em `gradle.properties`; aceita `[0.16.9,0.17.0)` — a 0.14 do
   release v0.14.0 e a 0.17.x **não** carregam).
3. Multiplayer: os mesmos cinco jars no servidor dedicado e em cada cliente, com **a mesma versão do Calamidade** nos
   dois lados (o protocolo de rede dele muda entre versões menores).

UI Lib e Architectury **não** são mais necessários.

**Leão do Fim removido (Etapa 4.9.1):** o mob de teste Leão do Fim, o ovo e o comando `/leaodofim` saíram do mod.
Leões que existiam em mundos salvos **somem** ao carregar o mundo com esta versão (e o ovo some dos inventários).

**Core Rebirth (Etapa 4.14):** o RespectCraft agora é um RPG sem conteúdo adulto (que virá, no futuro, só como addon
opcional separado). Coom, Bexiga, Intestino, o Penico e os consumíveis ligados a eles saíram; os itens removidos
**somem** de mundos salvos. Personagens antigos são migrados no primeiro login: a Speciality vira um Element sorteado
pelo servidor **da mesma raridade** (BONER → Mythic) e habilidades removidas devolvem os pontos; atributos, demais
habilidades, pontos e progresso ficam como estavam.

**Final Cleanup (Etapa 4.14.1):** os Birth Traits (High Endurance, Short of Breath, Perfectly Average) e a
elegibilidade por corpo saíram do Core: a roleta sorteia só o Element e os atributos, e todo Element vale para qualquer
corpo. Traços gravados em saves antigos são descartados com segurança no carregamento (nada é sorteado de novo).
Hidratação e Energia também saíram; as habilidades Canteen e Porch Hammock, que só mexiam nelas, ficaram sem efeito
por enquanto.

**Legacy Cleanup (Etapa 4.16.1):** saíram a Emoção (orbe, medidor, cálculo, rede e save), a seleção de cabelo
(Hairstyle/Hair Color, malhas e textura) e o painel Body & Status ao lado do inventário. Dados antigos de cabelo e
Emoção são ignorados/descartados no carregamento. Ícones herdados do tema antigo (documentos, dinheiro, emblemas e
marcas) foram trocados por placeholders neutros de fantasia (`tools/holo/make_icons.py`). Cliente e servidor precisam
da mesma versão (protocolo de rede 7).

**Faça backup dos mundos antes de atualizar.** Desde a Etapa 4.7.1 o namespace mudou para `respectcraft`: mundos
anteriores perdem os itens, entidades e dados do mod. As chances da roleta ficam em
`config/respectcraft-element-server.toml` (gerado com os padrões aprovados; uma cópia em
`<mundo>/serverconfig/` vale só para aquele mundo). Os antigos `respectcraft-speciality-server.toml` e
`respectcraft-needs-server.toml` não são mais lidos (podem ser apagados).

## Compilar e testar

```bash
./gradlew build                           # jar em build/libs/
bash .github/scripts/server-smoke-test.sh # sobe o servidor dedicado e roda /respectcraft selftest
python3 tools/player_anim/bbsync.py       # confere .bbmodel x .animation.json
python3 tools/fx/check_shaders.py         # compila os shaders fx como a Rimulib (precisa do glslangValidator)
./gradlew runClient                       # cliente de desenvolvimento
./gradlew runServer                       # servidor de desenvolvimento
```

O `./gradlew build` baixa o Calamidade_Awakening do release do GitHub para `libs/` (fora do git) e confere o SHA-256.
O CI do GitHub roda os quatro primeiros em cada push e PR. Comandos úteis no jogo (árvore única `/respectcraft`):
`/respectcraft profile`, `/respectcraft skills list`, `/respectcraft finishers` (admins: `/respectcraft finishers <alvo>`
mostra quais finalizações podem executar aquele alvo),
`/respectcraft test finisher accept|deny` e, para admins, `/respectcraft selftest`, `/respectcraft element list|odds|simulate <rolls>`,
`/respectcraft anim list|play|together|sequence|next|stop`, `/respectcraft realm enter|leave [players]|check [radius]`
e `/respectcraft admin profile|points|roulette|reset|skill|finisher|effect|need ...`
(ex.: `/respectcraft admin roulette <player> mythic`). `/stopitstopnow` continua como está.

## Animações no Blockbench

Os projetos ficam em `model_sources/player/`. Use Blockbench 5.x com o plugin **GeckoLib Models & Animations**,
edite só keyframes e exporte o `.animation.json`. O arquivo `tools/player_anim/master.json` diz se a fonte de verdade
é o gerador (`poses.py`/`clips.py` + `export.py`) ou o Blockbench; o exportador nunca sobrescreve edições manuais
sem `--force`. Guia completo: [`tools/player_anim/README.md`](tools/player_anim/README.md).

## Estado e limitações

- Pre-release: arte provisória em rostos, mãos e ícones; sons usam eventos vanilla.
- Finalizações contra mobs só animam o jogador; o mob fica parado até ganhar clips no próprio rig (Etapa 4.8). O
  contador de derrotas saiu do Core na Etapa 4.18.0 (vai para um addon).
- Rimulib 1.3.0 desenha o fundo do menu K no mundo (`FxApi` + shader próprio); os efeitos das finalizações vêm do
  Calamidade_Awakening.
- Pernas sem joelho tornam ajoelhar e quatro apoios aproximações.
- Testado com renderização por software e até dois clientes simultâneos.
- Inverted Realm é um MVP: sem portal próprio (Dimension Rifter ou comando de admin), chão com blocos vanilla tingidos até a arte própria
  chegar, tronco retorcido com arte provisória e agua-vivas sem ataque.
- `npc` é pasta reservada, ainda sem conteúdo.
- Dimension Rifter: a geração procedural da Phase 2 é **experimental** (um nível compartilhado em regiões, regiões nunca
  recicladas, sem estruturas; estabilidade/perigo/gravidade só registrados; arquétipos `subterranean`/`chaotic` só perfil;
  balanço dos materiais provisório; códigos `RFT` só no mesmo mundo; vulcânicos sem monstros pela luz da lava; matrizes em
  `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE2.md` e `HANDOFF_DIMENSION_RIFTER_PHASE2_1.md`; Phase 2.1 isola os destinos
  no nível compartilhado), slot de catalisador decorativo, requisito `boss_defeat` reservado, sem efeitos do Calamidade (Phase 6). Validação com clientes reais e
  dois jogadores: matriz em `docs/handoffs/HANDOFF_DIMENSION_RIFTER_PHASE1_1.md` (o que não foi testado está marcado).
- Relíquias: os três protótipos `respectcraft:dev/*` e as 20 da Experimental Relic Collection (`respectcraft:experimental/*`,
  14 só visuais/placeholder), obtidas por comando/aba criativa de operador; sem drops, baús ou recompensas de
  sobrevivência ainda. O cofre tem busca por texto, filtros e ordenação (Etapa 4.17.1).
- Avisos de portal só cobrem o portal do Nether vanilla (o mod ainda não tem portais) e eventos de mundo ainda não
  existem; a caça a recompensa só aceita alvos online na hora de abrir o contrato.

Para desenvolvedores e agentes: [`CLAUDE.md`](CLAUDE.md) e [`AGENTS.md`](AGENTS.md).
