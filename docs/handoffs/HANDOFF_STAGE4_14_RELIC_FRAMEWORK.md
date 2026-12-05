# Handoff — Etapa 4.14: Relic Framework, RNG multiversal e equipamento físico

Status: **implementado** na branch `claude/hopeful-meitner-p59ju8` (sem merge na `main`; aguarda aprovação do dono).

> **Consolidação (2026-12-05).** A branch recebeu a `main` consolidada (Etapas 4.14 Core Rebirth → 4.16.2 Attribute
> Scaling, PR #60). O número "4.14" desta etapa colide com o Core Rebirth na `main`: a numeração definitiva fica para o
> dono (os nomes de arquivo foram mantidos). Ajustes da integração, sem mudar o comportamento das relíquias: seção
> Relics no tema arcano (`HoloStyle.theme`: silhueta `ALTAR`, sigilo `sigil_relics.png` de `tools/holo/make_sigils.py`,
> lema, acento `HoloStyle.GOLD`), config `respectcraft-relics-server.toml` ao lado da `respectcraft-element-server.toml`,
> `RelicSelfTest` depois de `ElementalSelfTest`/`ScalingSelfTest`. Onde este texto diz que não existe Elemental Skill
> Framework, isso valia para a base 4.13.2: hoje ele existe (4.16), mas a condição de elemento das relíquias continua
> como ponto de extensão, e as relíquias leem os atributos da ficha como o pacote `scaling` (sem usar
> `ScalableProperty`). Ligar essas peças é decisão do dono.
Guia de autoria: [`docs/RELIC_DEVELOPMENT_GUIDE.md`](../RELIC_DEVELOPMENT_GUIDE.md).

Código e assets originais do RespectCraft. O commit do Octo-Studios citado no pedido foi só referência de arquitetura:
nenhuma classe, textura, modelo ou shader foi copiado. **Curios e OctoLib não são dependências** (nem opcionais). Nada
do Calamidade_Awakening ou do WorldForge foi alterado; a progressão elemental existente não foi tocada (não existe um
"Elemental Skill Framework" no código; a condição de elemento ficou como ponto de extensão documentado). Nenhum
artefato de franquia (Joias do Infinito etc.) foi implementado: os três protótipos são originais e só de
desenvolvimento.

## Modelo de dados

| Camada | Classe | Persistência |
|---|---|---|
| Definição (tipo) | `relic.RelicDefinition` (+ `RelicStatDef`, `RelicDistribution`, `RelicAbilityDef`, `RelicCondition`, `RelicStacking`, `RelicSynergy`, `RelicConditionalBonus`, `RelicProgressionDef`, `RelicAcquisitionDef`, `RelicOriginDef`, `RelicCosmeticDef`, `RelicVisualDef`, `RelicQuality.Band`) | JSON em `data/<ns>/relics/` (lidos do jar como os manifestos de rig, `Relics.bootstrap()`, nos dois lados) |
| Cópia | `relic.RelicInstance` | Data Component `respectcraft:relic` no item `respectcraft:relic` (pilha de 1, resistente a fogo) |
| Pilha não gerada | — | Data Component `respectcraft:relic_template` (id do tipo); o servidor gera a cópia quando ela chega a um jogador (`RelicItem.inventoryTick`) |
| Acervo | `relic.RelicLoadout` | attachment `respectcraft:relics` (`storage`, `equipped` ×3, `hidden`), `copyOnDeath` |
| Estado de execução | `relic.RelicRuntime` | attachment `respectcraft:relic_runtime` **sem save** (valores agregados, alvos, movimento) |

`RelicInstance`: `instance` (UUID), `relic`, `version`, `origin` (texto de dígitos, zeros à esquerda preservados, até
64), `seed` (mecânica), `cosmetic_seed`, `rolls` (`q` 0..1 + valor), `xp`, `state` (recargas `cd:`, cargas `ch:`/`rc:`,
alternáveis `tg:`, modos `md:`, anti-farm `xp_*`, energia…), `acquired` (`source`, `time`, `finder`), `flags`
(favorita, protegida). Codec JSON/NBT e `STREAM_CODEC` próprio e compacto.

## RNG

- Só `SplittableRandom` (`RelicRng.newSource()` para gerar; nunca `RandomGenerator.of`).
- `RelicRng.rollAll(def, seed)`: um fluxo por stat (`mix(seed, "stat:<id>")`), grupos correlacionados por
  `mix(seed, "group:<g>")` + interpolação pela `correlation`. Mesma semente = mesmas rolagens (testado no `SelfTest`).
- Distribuições: `uniform`, `skewed`, `banded`, `discrete`, `fixed` + presets `standard`/`generous`/`steady`. Inteiros
  com degraus iguais; `better: lower` inverte (q = 1 é sempre o melhor); limites de segurança `floor`/`ceiling`.
- **Nunca sorteia de novo.** `RelicMigration` só completa stats novos de uma versão nova da definição (no login e ao
  guardar), sem mexer nos existentes; stats removidos ficam gravados.
- Raridade (do tipo) × qualidade intrínseca (`RelicQuality.aggregate`, média ponderada dos `q`, sem stats fixos) ×
  progressão (opcional) × especialização (futura) são eixos separados. Faixas configuráveis por tipo (padrão flawed →
  perfect). Valores e chances dos protótipos são **representativos, não finais**.
- Relatório: `/respectcraft relic report <relíquia> <amostras> [semente]` (também no teste de fumaça, 2000 amostras).

## Acervo, slots e transferência

- **Três slots** (`RelicRules.EQUIP_SLOTS`); o quarto é recusado (`SLOTS_FULL`). Equipar num slot ocupado troca (o
  ocupante volta para a mesma posição do acervo). Recusas: `UNIQUE_EQUIPPED`, `MAX_COPIES`, `EXCLUSIVE_GROUP`,
  `CONDITIONS`, `ALREADY_EQUIPPED`, `BAD_SLOT`, `UNKNOWN_DEFINITION` — mensagem na barra de ação, estado real reenviado.
- Capacidade do acervo: `relics.storage_capacity` em `respectcraft-relics-server.toml` (36, de 9 a 270). Acima da
  capacidade (config reduzida) nada é apagado: só não entra mais nada até sair.
- Depositar = a pilha da mão principal; retirar = para o inventário (cheio → recusado, nada some). Protegida não sai.
- Pedidos do cliente levam o **id único** da cópia (nunca índice), então pedidos atrasados não pegam outra cópia.
- Morte: o acervo inteiro é mantido (`copyOnDeath`); relíquia no inventário segue as regras vanilla (cai, como item).
- Guardada não tem efeito. Tipo desconhecido (definição removida) fica intacto, sem efeito, e volta a funcionar se a
  definição voltar.

## Efeitos e habilidades

- `RelicService` é o **único dono**: avalia stats (`Evaluation`: atributos do perfil, contexto, nível, condicionais,
  sinergias), agrega cópias pelo empilhamento, aplica modificadores transitórios `respectcraft:relic/<ns>/<path>/<habilidade>/<k>`
  (removidos e recolocados em `refreshModifiers`, nunca gravados), despacha gatilhos (`LivingIncomingDamageEvent`,
  `LivingDamageEvent.Post`, `LivingDeathEvent`, `LivingFallEvent`, `LivingJumpEvent`), faz o tick a cada 10 ticks
  (pulado durante uma finalização: `FinisherTestMechanic.inScene`) e trata as teclas.
- Ativação: `passive`, `active`, `reactive`, `toggle`; modos (Shift + tecla), cargas e recargas (`RelicCooldowns`,
  pelo relógio do servidor), desbloqueio por nível, grupos exclusivos, condições reutilizáveis (`RelicCondition`).
- Valor efetivo em camadas (`RelicMath.effective`): rolado → nível → atributos → condicionais → sinergias → limites.
  O menu K mostra cada camada.
- Dano das relíquias: tipo `respectcraft:relic_resonance` (na tag `minecraft:bypasses_cooldown`, para a explosão não
  sumir nos quadros de invulnerabilidade), causado por `RelicService.relicDamage` (não dispara outras reações).
- Tipos de habilidade (`relic.ability`): `attribute_bonus`, `resonance`, `kinetic_ward`, `ward_release`, `phase_dash`.

## Protótipos (só desenvolvimento, `dev_only`)

| Id | Papel | O que mostra |
|---|---|---|
| `respectcraft:dev/resonance_prism` (épica, `power`) | A — poder | 5 rolagens (inteiro discreto "menor é melhor", correlação de grupo), ressonância ofensiva com modos *focused*/*chain*, escala com Força/Inteligência/Agilidade, bônus abaixo de 50% de vida, sinergia com `defense`, cristal **flutuante**, tingimento + variantes |
| `respectcraft:dev/kinetic_aegis` (rara, `defense`) | B — defensiva | mitigação reativa (teto por golpe) que vira energia; `release` (nível 3, abaixo de 40% de vida) converte energia em absorção; recarga própria; empilhamento decrescente (2 cópias); progressão com XP por dano evitado (anti-farm); pingente no **peito** (cai para o pescoço em conflito) |
| `respectcraft:dev/stride_band` (incomum, `mobility`) | C — mobilidade | investida ativa com 2–3 cargas e recarga, distância sorteada, proteção de queda; `light_step` alternável (altura de passo); braçadeira no **pulso** + tornozeleira; estado de ativação = pulso do próprio modelo |

A "animação de ativação" do protótipo C é o estado procedural do modelo da relíquia (pulso de escala/brilho e giro).
O campo `player_animation` existe e toca um clip do `PlayerAnimationService`, mas nenhum clip de investida existe na
biblioteca do jogador; não foi inventado (fica para o dono produzir no Blockbench).

## Visual físico (cliente)

- `client.relic.RelicRenderLayer`: camada do `PlayerRenderer` depois do rig e das Body Layers. Lê só o visual público
  (`RelicNetworking.VisualSync`: slot, tipo, semente cosmética, qualidade), enviado no login, respawn, troca de
  dimensão, `StartTracking` e quando muda. Os slots não decidem o lugar; cada elemento vai para o próprio âncora.
- Âncoras (`RelicAnchors`): cabeça, pescoço, peito, costas, cintura, ombros, braços, pulsos, pernas (presos à parte do
  `PlayerModel`, que o rig GeckoLib atualiza: andar, agachar, nadar, animações de combate), `float`/`orbit` (referencial
  do corpo) e sockets registráveis. Desvio de armadura (capacete, peitoral, calça, botas). Conflitos: `shift`,
  `fallback`, `hide` (`RelicVisualLayout`, puro e testado); nunca afetam a jogabilidade.
- Passadas: base (`entityCutoutNoCull`), máscara de tingimento × cor da cópia (`entityTranslucent`) e emissiva
  (`entityTranslucentEmissive`, luz cheia; 40% quando o dono vê a própria relíquia em recarga). Estados: repouso
  (flutuar/girar), ativada (pulso de 650 ms, `RelicNetworking.Pulse`), recarga.
- Aparência por cópia: `RelicCosmeticDef.resolve(cosmeticSeed, quality)` (HSV sutil, variantes por peso), cache
  limitado `RelicLooks`; nenhum PNG por cópia. Partículas (`RelicClient`, respeitam a config vanilla, não aparecem em
  primeira pessoa para o próprio jogador). Ícone do item por tipo (`respectcraft:relic_icon`) e camada 1 tingida.
- Config de cliente `respectcraft-relics-client.toml`: `show`, `detail` (LOW/MEDIUM/HIGH), `particles`, `distanceScale`.
- Teclas: slot 1 = **G** (V é a Aurora do Calamidade; H/J são da RimuLib), slots 2 e 3 sem tecla (Controles → RespectCraft); Shift = ação alternativa.
- Assets dos protótipos: `tools/relic/make_relic_assets.py` (geo, base/máscara/emissiva, ícones, modelos do item,
  ícone da seção K; protegido por hash, `--check` compara pixels; roda no CI).

## Menu K — seção 08 "Relics"

`client.holo.RelicsView` (`HoloCharacterScreen.Section.RELICS`, no fim do enum): três cartões de slot (tecla,
estado da habilidade principal, mostrar/esconder no corpo, desequipar), guardar a relíquia da mão, coleção com ordenar
(raridade, qualidade, nome, mais nova), filtrar (todas, favoritas, mesmo tipo da selecionada), favoritas primeiro, e os
detalhes da cópia: raridade, classe, realidade de origem, qualidade (faixa e %), cada stat com rolagem, barra do `q` e
valor efetivo (camadas na dica, setas de comparação com outra cópia do mesmo tipo, respeitando "menor é melhor"),
habilidades com estado (cargas, recarga, modo, ligada, condições, desbloqueio), progressão só se o tipo tiver, amostra
da cor da cópia, e Equipar/Retirar/Favorita/Proteger. A prévia 3D do personagem no menu usa o renderer de entidade, então
mostra as relíquias equipadas quando o menu desenha o jogador.

## Aquisição

`RelicAcquisition.pick(pool, random, allowDevOnly)` / `create(level, def, source, finder)` (evento
`RelicAcquisition.Created`) e a função de loot `respectcraft:roll_relic` (`relic` ou `pool`, `allow_dev`). Pools por
peso, separados do RNG da cópia. **Nenhuma fonte de sobrevivência usa relíquias hoje**; os protótipos saem só por
comando e pela aba criativa com "Operator Items". Ponto de extensão para o WorldForge: a mesma API/função de loot,
sem dependência.

## Comandos (permissão 2)

`/respectcraft relic list | validate | give <relíquia> [n] [jogador] | item <relíquia> [jogador] | storage [jogador] |
inspect held|slot <n> [jogador]|stored <i> | deposit | withdraw <i> | equip <i> [slot] | unequip <slot> |
activate <slot> [alternate] | xp <slot> <quantidade> | report <relíquia> <amostras> [semente] |
variants <relíquia> <n> [semente]`.

## Testes

- `selftest.RelicSelfTest` (no `/respectcraft selftest`): definições, determinismo, limites, inteiros, "menor é
  melhor", proporções das faixas com semente, correlação, origem (zeros à esquerda, 64 dígitos, codecs JSON e rede),
  geração, qualidade, empilhamento, três slots e recusas, cargas/recarga, progressão e anti-farm, valor efetivo e
  limites, aparência determinística e sutil, conflitos de âncora, migração sem novo sorteio, definições inválidas
  recusadas.
- Teste de fumaça: carregamento, `list`, `validate`, relatório dos três protótipos (dentro dos limites), variantes,
  config gerada.
- **Cliente real** (Xvfb, 854×480 e 1280×720): ver "Validação gráfica" abaixo.

## Validação gráfica

Feita com cliente real em tela virtual (Mesa/llvmpipe), servidor dedicado local, três relíquias equipadas por comando:
cristal flutuando à direita do jogador, pingente no peito, braçadeira no pulso direito e tornozeleira na perna esquerda,
na câmera frontal; acompanham o agachar; o pingente fica por cima do peitoral de ferro e o capacete não cobre nada. O
que **não** foi validado em cliente real está listado em "Limitações".

Seção Relics do menu K no mundo (1280×720; a mira foi apontada por `tp` com yaw/pitch, porque o movimento relativo do
mouse não chega ao jogo no Xvfb): cabeçalho "3/3 equipped · 4/36 stored", cartões de slot com tecla, estado ("Ready",
"2/2 charges") e botões **Hide/Show** e **Unequip** (o Hide esconde o cristal do corpo e o Show o devolve; conferido na
câmera frontal), dica das teclas inteira, coleção com duplicatas de origens próprias (zero à esquerda) e %, detalhes
com origem, faixa de qualidade, Compare, valor sorteado × efetivo com setas e camadas na dica (4,62 → 5,18), modo
"Focused", variante e matiz, **Protect** → "Protected" (Take out desligado). Equipar uma quarta pela interface recusa
com "All three relic slots are full."; Shift + tecla troca o modo ("Resonance: Chain"); os dados persistem entre
reinícios do servidor.

Conflito de teclas encontrado no cliente real: o padrão antigo **V** também abria a habilidade Aurora do
Calamidade_Awakening 0.14.0 (padrões dela: U, I, K, V, Y, O, N, B, F7, F8, Alt; RimuLib 1.3.0: H, J). O slot 1 passou
para **G**, livre no vanilla, na RimuLib e no Calamidade; conferido: G só manda o pedido da relíquia. (A tecla K do
RespectCraft já coincide com o padrão de uma habilidade do Calamidade; é anterior a esta etapa e não foi mexida.)

## Limitações e próximos passos

- Elementos de relíquia não têm keyframes GeckoLib próprios: estados são procedurais (flutuar, girar, orbitar, pulso).
- Sem render em primeira pessoa (braço/mão) para relíquias de pulso.
- Sem efeitos do Calamidade_Awakening nas relíquias (o campo `particles` usa partículas vanilla); se um dia entrar,
  um dono único como `fx.FinisherFx`.
- Sockets só nas seis partes do `PlayerModel`; ossos extras do rig exigem expor o osso.
- Condição de elemento: ponto de extensão (não existe sistema de elementos no código).
- Especialização, desmontar, fundir, despertar e re-sortear: só pontos de extensão (nada destrutivo implementado).
- Busca por texto na coleção: não há campo de texto no mundo; ordenar/filtrar/favoritas cobrem o caso por enquanto.
- Relíquias só de desenvolvimento; distribuição em sobrevivência e balanceamento final são decisões do dono.

## Ids persistentes novos

attachment `respectcraft:relics` (campos `storage`, `equipped`, `hidden`); Data Components `respectcraft:relic` (campos
do Codec de `RelicInstance`) e `respectcraft:relic_template`; item `respectcraft:relic`; função de loot
`respectcraft:roll_relic`; tipo de dano `respectcraft:relic_resonance`; ids das relíquias, stats, habilidades e modos
gravados nas cópias (`respectcraft:dev/*`). O attachment `respectcraft:relic_runtime` não é salvo.
