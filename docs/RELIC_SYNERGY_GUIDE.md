# RespectCraft — Guia de Sinergias, Condições e Recompensas de Relíquias (Etapa 4.18.4)

Este guia é o contrato de autoria das sinergias (`data/<ns>/relic_synergy/*.json`), das regras de recompensa
(`data/<ns>/relic_reward/*.json`) e das recompensas de relíquia em missões. Handoff da etapa:
[`handoffs/HANDOFF_STAGE4_18_4_RELIC_SYNERGIES.md`](handoffs/HANDOFF_STAGE4_18_4_RELIC_SYNERGIES.md).

> **Política permanente de conteúdo.** As relíquias definitivas do RespectCraft são criadas pelo Juan, separadamente.
> Tudo o que esta etapa entrega como conteúdo (as quatro relíquias `respectcraft:dev/synergy/*`, as nove sinergias de
> `relic_synergy/dev/` e as duas regras de `relic_reward/dev/`) é **fixture de desenvolvimento**: `dev_only`, fora do
> loot de sobrevivência, com números provisórios (não é balanceamento) e removível apagando as pastas e o pacote
> `synergy_dev`. Nenhuma lógica do mod cita um id de relíquia experimental: tudo vem dos dados.

## 1. O que uma sinergia é

Uma sinergia é um arquivo de dados com **condições** (`when`) e **efeitos** (`effects`). O servidor avalia todas as
sinergias contra o **loadout equipado** do jogador (nunca o acervo guardado nem a fila pendente). Quando as condições
valem, os efeitos entram:

| Efeito | O que faz | Onde entra |
|---|---|---|
| `stat` | Soma uma fração no stat de relíquias equipadas que casam com um seletor | Camada `synergy` do `RelicMath` (mesmo teto 0,5 de antes) |
| `attribute` | Modificador de atributo vanilla/registrado no jogador | Modificador transitório `respectcraft:relic/synergy/<ns>/<atributo>/<op>` |
| `flag` | Liga uma marca que habilidades leem com a condição `synergy` | Efeitos disparados por evento (habilidades reativas/ativas) |

Uma sinergia **nunca** depende de outra sinergia (sem recursão, sem ciclos): a condição `synergy` é recusada dentro de
`relic_synergy` no carregamento.

## 2. Formato do arquivo

```json
{
  "description": "texto livre opcional",
  "dev_only": false,
  "when": { "type": "pair", "primary": { "classification": "offense" }, "secondary": { "tag": "mymod.flame" } },
  "effects": [
    { "type": "attribute", "attribute": "minecraft:generic.attack_damage", "operation": "add", "amount": 1.0 }
  ]
}
```

- O id da sinergia é o caminho do arquivo: `data/mymod/relic_synergy/flame/pair.json` → `mymod:flame/pair`.
- Chaves desconhecidas são erro (o leitor é estrito para pegar erros de digitação).
- `when` pode ser um objeto ou uma lista (lista = `all`). Sem `when`, a sinergia vale sempre que algo está equipado.
- `dev_only: true` só carrega com `synergy.dev_fixtures = true` (**desligado por padrão**; o CI liga explicitamente) e só **enxerga** cópias de
  relíquias `dev_only` (as outras não contam para as condições nem recebem efeito de stat). Uma sinergia normal que cita
  pelo id uma relíquia `dev_only` é recusada. Atenção: relíquia sem bloco `acquisition` é `dev_only` por padrão (regra da
  4.14); conteúdo de jogo declara `"acquisition": { "dev_only": false, ... }`.

### 2.1 Seletor de relíquias equipadas

Usado em `equipped`, `distinct`, `pair` e no alvo (`target`) do efeito `stat`. Todos os campos são opcionais; os
presentes precisam casar ao mesmo tempo (E). Listas são OU dentro do campo.

| Campo | Exemplo | Casa quando |
|---|---|---|
| `relic` / `relics` | `"mymod:fire/blade"` | id da definição |
| `tag` / `tags` | `"mymod.flame"` | a definição tem a tag (campo novo `tags` da relíquia) |
| `classification` / `classifications` | `"defense"` | classificação (`offense`, `defense`, `support`, …) |
| `role` | `"primary"` / `"secondary"` | tipo do encaixe (primários 0–2, secundários 3–7) |
| `min_rarity` | `"rare"` | raridade igual ou acima |
| `min_level` | `5` | nível de maestria da cópia |
| `min_stage` | `1` | estágio visual (evolução) atingido pela cópia, contado de 1 (0 = qualquer, inclusive relíquia sem estágios) |
| `specialization` | `"mymod:fire/edge_path"` | especialização escolhida na cópia |

Relíquias ganharam o campo opcional `"tags": ["mymod.flame", "mymod.blade"]` (minúsculas, `[a-z0-9_.:/-]`, até 32 por
relíquia, sem repetição). É o jeito recomendado de agrupar relíquias para sinergias sem escrever ids.

### 2.2 Condições

| `type` | Campos | Vale quando |
|---|---|---|
| `all` / `any` | `conditions: [...]` | todas / alguma |
| `not` | `condition: {...}` | a interna não vale |
| `equipped` | seletor + `min` (padrão 1) + `max` (opcional) | nº de cópias equipadas que casam está no intervalo |
| `distinct` | seletor + `min` (padrão 2) | nº de **definições diferentes** que casam (cópias repetidas contam uma vez) |
| `pair` | `primary: {seletor}`, `secondary: {seletor}` | uma cópia num primário e **outra** cópia num secundário |
| `character_attribute` | `attribute`, `min` e/ou `max` | ficha do personagem (`forca`/`strength`, `agilidade`/`agility`, `vigor`/`vitality`, `inteligencia`/`intelligence`, `carisma`/`charisma`, `sorte`/`luck`; 1–10) |
| `element_is` | `id` ou `ids` | Element ativo do jogador |
| qualquer condição de relíquia | ex. `health_below`, `biome`, `dimension`, `sneaking`, `nearby_entities`, … | mesma semântica de `RelicCondition` (seção de condições do `RELIC_DEVELOPMENT_GUIDE.md`) |

As condições de relíquia existentes viram condições "externas": são as únicas que dependem do mundo (vida, bioma,
movimento, entidades por perto). Sem nenhuma delas, a sinergia é **estática** e o resultado fica em cache até o equipamento ou a ficha mudar.

Uma lista `when` vazia é recusada: para valer sempre, omita `when`. Numa sinergia que não é `dev_only`, toda relíquia
citada pelo id (no seletor ou em `equipped_with`, inclusive dentro de `not`) precisa existir e não ser `dev_only`.

Limites por definição (recusa se passar): 48 nós de condição, profundidade 6, 16 efeitos, 4 escalas por efeito,
1024 definições por catálogo.

### 2.3 Efeitos

```json
{ "type": "stat", "target": { "tag": "mymod.flame" }, "stat": "edge", "amount": 0.10 }
{ "type": "attribute", "attribute": "minecraft:generic.armor", "operation": "add", "amount": 2.0 }
{ "type": "flag", "flag": "mymod:flame_attuned" }
```

- `operation` de `attribute`: `add`, `multiply_base` ou `multiply_total` (as três operações de `AttributeModifier`).
  O atributo precisa existir no registro; senão o arquivo é recusado com o caminho do campo.
- `amount` de `stat` é fração do stat (0,10 = +10%) e não pode ser negativo. Se o `scaling` o deixar abaixo de zero
  (ficha baixa), a contribuição vale 0: a camada de sinergia nunca reduz um stat.
- `scaling` (opcional, lista): soma `per_point × (atributo − from)` ao `amount`; `from` padrão = 3 (valor neutro da
  ficha). Exemplo: `{ "attribute": "intelligence", "per_point": 0.5 }` com Inteligência 7 → +2,0.
- `group` (opcional): nome do grupo de empilhamento. Efeitos no mesmo alvo e grupo se combinam pela regra `stacking`.

### 2.4 Empilhamento e limites

Cada contribuição é agrupada por **alvo** (stat de um encaixe, ou atributo+operação) e por **grupo**. Dentro do grupo:

| `policy` | Resultado com valores ordenados v1 ≥ v2 ≥ … |
|---|---|
| `additive` (padrão) | soma |
| `highest` | só o maior |
| `multiplicative` | 1 − Π(1 − vᵢ), cada v limitado a [−1; 0,95] |
| `diminishing` | v1 + v2·f + v3·f² + … (`falloff` f em (0; 1], padrão 0,5) |

Depois: `soft_cap { at, factor }` (o excesso acima de `at` vale `factor`), depois `min`/`max` (teto duro do grupo).
Todos os efeitos de um mesmo grupo precisam declarar a **mesma** regra; se não, a primeira definição (por id) fica e as
outras são recusadas. Valores não finitos são descartados antes da conta.

Sem `group`, cada sinergia é o seu próprio grupo (soma simples entre sinergias diferentes).

Por fim os **limites globais** (`respectcraft-relics-server.toml`, seção `synergy`) valem no total do alvo:

| Chave | Padrão | Efeito |
|---|---|---|
| `dev_fixtures` | `false` | carrega sinergias `dev_only` (o smoke do CI liga; um mundo normal nunca carrega) |
| `max_stat_bonus` | 0,5 | total da camada de sinergia num stat (o `RelicMath` ainda corta em 0,5) |
| `attribute_caps` | lista abaixo | teto **por atributo**: `"<id>=<add>[,<multiply>]"` |
| `max_attribute_add` | 5 | \|soma\| dos `add` num atributo **sem** entrada em `attribute_caps` |
| `max_attribute_multiply` | 0,5 | fator multiplicativo combinado (menos 1) num atributo sem entrada em `attribute_caps` |

**Fator multiplicativo combinado.** O teto multiplicativo vale para os dois modos juntos, não para cada operação:
`(1 + multiply_base) · (1 + multiply_total)` fica sempre entre **0,1** (nunca abaixo de 10% do valor sem sinergia) e
**1 + teto**. Primeiro `multiply_base` é preso em [−0,9, teto]; depois `multiply_total` é preso para que o produto caia
nessa faixa (e, sozinho, também em [−0,9, teto]). Antes da revisão de QA cada operação tinha o próprio teto, e
`+1,0` base com `+1,0` total chegava a 4×, ou −0,9 com −0,9 caía a 1%. Cada efeito isolado também é recusado na
leitura se passar do teto do seu atributo.

Tetos padrão por atributo (`add`, `multiply`), ids `minecraft:`:

| Atributo | add | multiply | Atributo | add | multiply |
|---|---|---|---|---|---|
| `generic.movement_speed` | 0,03 | 0,3 | `generic.luck` | 2 | 0,5 |
| `generic.flying_speed` | 0,02 | 0,3 | `generic.jump_strength` | 0,1 | 0,2 |
| `generic.attack_speed` | 1 | 0,5 | `generic.step_height` | 0,5 | 0,5 |
| `generic.attack_damage` | 4 | 0,5 | `generic.scale` | 0,25 | 0,25 |
| `generic.armor` | 8 | 0,5 | `generic.gravity` | 0,02 | 0,25 |
| `generic.armor_toughness` | 4 | 0,5 | `generic.safe_fall_distance` | 3 | 0,5 |
| `generic.max_health` | 10 | 0,5 | `generic.fall_damage_multiplier` | 0,5 | 0,5 |
| `generic.knockback_resistance` | 0,3 | 0,3 | `generic.oxygen_bonus` | 2 | 0,5 |
| `generic.attack_knockback` | 1 | 0,5 | `player.block_interaction_range` | 1 | 0,25 |
| `player.block_break_speed` | 0,5 | 0,5 | `player.entity_interaction_range` | 1 | 0,25 |

Esses padrões são **conservadores e de desenvolvimento**, não balanceamento: os valores finais são decisão do Juan.
Entrada inválida em `attribute_caps` é ignorada e aparece como recusa no log das sinergias. Os tetos valem só para a
camada de sinergia (modificadores de outras fontes, inclusive das próprias relíquias, ficam de fora). Resultado:
nenhuma combinação produz NaN/infinito, multiplicador sem limite, recarga negativa, velocidade inválida ou modificador
duplicado.

**Vida máxima com condição de vida é recusada.** Um efeito `attribute` em `minecraft:generic.max_health` numa sinergia
cujo `when` lê `health_below`/`health_above` (direto, em lista, `all`/`any` ou `not`) é recusado na leitura: mudar a
vida máxima muda a fração de vida, e a sinergia se ligaria e desligaria sozinha a cada reavaliação. Limite conhecido:
o leitor só pega esse caso direto. Outras sinergias que mexem no próprio gatilho (ex.: velocidade com a condição
`moving`) não são detectadas; quem escreve a sinergia evita esse desenho.

### 2.5 Exemplo de diminishing com teto suave (fixture)

Duas sinergias no grupo `dev_stride`, cada uma com `movement_speed multiply_base 0,04`, `diminishing 0,5`,
`soft_cap {at 0,05, factor 0,5}`, `max 0,1`: 0,04 + 0,04·0,5 = 0,06 → 0,05 + 0,01·0,5 = **0,055**.

## 3. Avaliação, autoridade e desempenho

- **Só o servidor** avalia. O cliente recebe o resultado dentro da sincronização normal do dono (stats efetivos e
  atributos), nunca decide.
- Entrada: snapshot imutável do loadout (encaixe, papel, definição, cópia, classificação, tags, raridade, nível,
  estágio, especializações), da ficha e do Element. A ordem é determinística (encaixes 0–7, definições por id).
- **Cache por jogador** chaveado por (versão do catálogo, snapshot). Catálogo estático + mesmo snapshot = resultado
  reaproveitado. Com condições externas, as externas são reavaliadas a cada verificação (sem cache parcial).
- Gatilhos: equipar/desequipar, trocar de encaixe, subir de nível/estágio, especialização, ficha, Element, login,
  respawn, troca de dimensão e o tick de relíquias (a cada 10 ticks, só jogadores com algo equipado). Os modificadores
  só são recolocados quando o resultado **muda** (ou quando há bônus condicional de relíquia). Mudança vinda do tick
  sincroniza só os encaixes (`EquippedSync`, ~3,4 KB), no máximo uma vez a cada 20 ticks e só se os bônus de stat
  mudaram; o acervo inteiro (`LoadoutSync`) só vai nas ações do dono.
- `sim` recusa jogadores × passos acima de 200 000, para não travar o tick do servidor.
- Modificadores são transitórios (`respectcraft:relic/synergy/...`): nunca gravados; `refreshModifiers` remove todos os
  `respectcraft:relic/*` e recoloca. Morte, respawn, relog e reinício do servidor reconstroem tudo do loadout salvo.
- `/reload` reconstrói o catálogo (nova versão → caches velhos são descartados).

Medições (container de desenvolvimento, motor puro, sem servidor; ruidosas, são ordem de grandeza): catálogo de 47
sinergias estáticas, 99% de acertos no cache, ~0,9 µs por avaliação com cache e ~27 µs sem; com 4 condições externas,
~10% de acertos e ~12–13 µs por avaliação. No tick (a cada 10 ticks por jogador com relíquia), isso é desprezível. A
simulação de 100 jogadores × 2000 janelas com condições externas fica na faixa de ~15 µs por avaliação: estimativa
de ~1,5 ms a cada 10 ticks para 100 jogadores no pior caso. **Ainda não medido** num servidor real com muitos jogadores
conectados (o probe usa um jogador falso só); isso fica pendente para quando houver um teste de carga.

## 4. Condição `synergy` em habilidades (efeitos por evento)

Habilidades e bônus condicionais de relíquias podem ler o resultado:

```json
{ "type": "synergy", "id": "mymod:flame/pair" }
{ "type": "synergy", "flag": "mymod:flame_attuned" }
```

Exatamente um de `id` ou `flag`. Fora de um jogador (contexto de teste), é sempre falsa. É assim que uma sinergia muda
uma habilidade (ex.: um gatilho reativo que só funciona com a sinergia ativa) sem um sistema de efeitos novo.

## 5. Recompensas (aquisição por dados)

### 5.1 Regras `relic_reward`

```json
{
  "source": { "type": "boss_defeat", "id": "mymod:some_boss", "finisher_only": false },
  "relic": "mymod:fire/blade",
  "chance": 1.0,
  "dev_only": false
}
```

```json
{
  "source": { "type": "advancement", "id": "minecraft:story/mine_diamond" },
  "pool": "mymod:explorer",
  "chance": 0.25
}
```

- `source.type`: `boss_defeat` (evento `BossDefeatEvent` do RespectCraft, só o jogador creditado; `finisher_only`
  exige finalização) ou `advancement` (o jogador que concluiu a conquista).
- Exatamente um de `relic` ou `pool`. `chance` em (0; 1].
- A entrega usa a mesma porta de todas as aquisições (`RelicAcquisition.grant`): vai para o acervo; acervo cheio →
  fila pendente; duplicata vira nova cópia própria (identidade nova, sem mexer nas outras).
- Uma regra **não** `dev_only` que aponta para relíquia `dev_only` é recusada. Pools só sorteiam `dev_only` em regras
  `dev_only`. Regras `dev_only` **nunca** disparam por evento real; só por `/respectcraft relic reward test`.
- Não há chefes inventados: as regras só reagem a chefes que já disparam `BossDefeatEvent` e a conquistas existentes.

### 5.2 Missões

`QuestReward` ganhou `relic` e `relic_pool`:

```json
{ "type": "relic", "id": "mymod:fire/blade" }
{ "type": "relic_pool", "id": "mymod:explorer" }
```

A missão é recusada se a relíquia não existir ou for `dev_only`, ou se o pool não tiver nenhuma relíquia elegível
fora de `dev_only` (senão a recompensa sumiria sem aviso).

### 5.3 Outras fontes

Loot tables continuam pelo pacote de relíquias (`acquisition.pools`); a entrega direta no acervo é
`/respectcraft relic give`. Fixtures ficam no pool próprio `respectcraft:synergy_dev`, fora de qualquer loot.

## 6. Erros e diagnóstico

Cada arquivo inválido é recusado sozinho, com o caminho do campo, e o resto carrega. Exemplos de mensagens no log:

```
mymod:bad/x: when.conditions[1]: unknown field 'mni'
mymod:bad/y: effects[0]: unknown attribute minecraft:generic.nope
mymod:bad/z: when: relic respectcraft:dev/synergy/cinder_blade is dev_only; only a dev_only synergy may name it
mymod:bad/w: when.condition: a synergy cannot depend on another synergy (condition 'synergy')
mymod:bad/v: when.conditions[0]: 'min' must be an integer
mymod:bad/u: effects[0]: an attribute effect on minecraft:generic.max_health cannot be gated by a health condition (when) ...
mymod:bad/t: effects[0]: effect attribute: |amount| above 0.03 for add
```

Toda mensagem começa pelo caminho do campo (`file`, `when...`, `effects[i]...`), inclusive as de tipo errado
(lista, inteiro, texto, verdadeiro/falso).

Comandos (operador):

| Comando | Para quê |
|---|---|
| `/respectcraft relic synergy list` | contagem carregada / dev_only / recusada |
| `/respectcraft relic synergy validate` | revalida sinergias e recompensas, lista problemas |
| `/respectcraft relic synergy inspect [jogador]` | sinergias ativas, flags, bônus de stat e atributos de um jogador |
| `/respectcraft relic synergy rules [rodadas]` | teste das regras do motor (empilhamento, limites, fuzz) |
| `/respectcraft relic synergy sim [semente [jogadores passos]]` | simulação determinística sem cliente |
| `/respectcraft relic synergy probe` | equipa as fixtures num jogador falso e confere modificadores reais, passando pelos handlers reais de tick, login e respawn (`skipped` sem as fixtures) |
| `/respectcraft relic reward list` / `reward test <regra> [jogador]` | regras de recompensa |

## 7. Compatibilidade e migração

- O campo antigo `synergies` das relíquias (bônus fixo com outra relíquia/classificação) continua funcionando como
  antes; a camada de dados soma no mesmo slot `synergy` do `RelicMath`, com o mesmo teto.
- `tags` é opcional; relíquias antigas carregam iguais. Nada novo é gravado no jogador (sem migração de save).
- Remover uma sinergia ou recarregar só muda modificadores transitórios.
- Modificadores de sinergia usam `respectcraft:relic/synergy/<atributo>/<operação>`; os de relíquia usam
  `respectcraft:relic/<namespace>/<caminho>/...`. Por isso o namespace `synergy` fica reservado para relíquias.
- O motor (`com.respectcraft.relic.synergy`) não importa Minecraft; outros mods podem gerar o mesmo JSON por datapack.

## 8. Remover as fixtures

Apagar `data/respectcraft/relic_synergy/dev/`, `data/respectcraft/relic_reward/dev/`,
`data/respectcraft/relics/dev/synergy/`, `data/respectcraft/relics/packs/synergy_dev.json`, a entrada
`synergy_dev` do `relics/index.json` e as chaves de idioma `relic.respectcraft.dev.synergy.*`,
`relic.respectcraft.stat.edge`/`warmth`. O `server-smoke-test.sh` percebe sozinho que as pastas sumiram: pula as
conferências das fixtures, espera 31 relíquias em 2 pacotes e exige que o `relic synergy probe` responda `skipped`. O
caso `fixtures` do `RelicSynergySelfTest` também tolera a ausência.
