# Guia de desenvolvimento de relíquias (Etapa 4.14)

Como criar uma relíquia nova no **Relic Framework** do RespectCraft. Uma relíquia é **dados** (um JSON) + no máximo um
tipo de habilidade novo em Java + assets próprios. Tudo o que é por cópia (rolagens, origem, sementes, XP, recargas) é
gerado no servidor e vive na própria pilha (`ItemStack`), nunca em arquivo por cópia.

Leitura rápida do modelo:

| Conceito | Onde | O que é |
|---|---|---|
| Definição | `data/<ns>/relics/<caminho>.json` → `relic.RelicDefinition` | o tipo: raridade, stats sorteáveis, habilidades, empilhamento, visual… |
| Cópia | Data Component `respectcraft:relic` no item `respectcraft:relic` → `relic.RelicInstance` | id único, origem, semente mecânica, semente cosmética, rolagens, XP, estado |
| Acervo | attachment `respectcraft:relics` → `relic.RelicLoadout` | coleção guardada (capacidade configurável) + **3** slots equipados |
| Dono | `relic.RelicService` | único que equipa, guarda, aplica efeitos, dá XP e sincroniza |

Regras que valem para toda relíquia:

- **Servidor autoritativo.** O cliente só pede (`RelicNetworking.ActionRequest`/`ActivateRequest`) e mostra caches.
- **Nunca sorteia de novo.** As rolagens nascem da semente mecânica na geração; equipar, mover, sair, reiniciar,
  trocar de dimensão ou abrir o menu K não mexem nelas. Stat novo numa versão nova da definição é sorteado **só para
  ele**, de forma determinística (`RelicMigration`); stat removido continua gravado.
- **Máximo de três equipadas**, várias guardadas (inclusive duplicatas). Guardada não tem efeito nenhum.
- **Nada some em silêncio.** Sem espaço, a operação é recusada com mensagem; o acervo é mantido na morte; tipo
  desconhecido (definição removida) fica intacto e reaparece quando a definição voltar.
- **Origem** (`origin`) é lore: uma sequência de dígitos (zeros à esquerda preservados, até 64 dígitos). Não é dimensão,
  não abre portal, não muda gameplay.

---

## Passo 1 — Defina o conceito e a classificação

Escreva em uma frase o que a relíquia faz e escolha:

- `rarity`: `common`, `uncommon`, `rare`, `epic`, `legendary`, `mythic` (só apresentação e pools; **não** é qualidade).
- `classification`: texto livre (`power`, `defense`, `mobility`, `utility`…) usado por sinergias, condições
  `equipped_with` e grupos exclusivos. Classe nova precisa da chave `relic.respectcraft.class.<id>` no `en_us.json`.

Raridade, **qualidade intrínseca** (quão boas foram as rolagens desta cópia), **progressão** (nível/XP, opcional) e
**especialização** (futuro) são eixos separados: nunca derive um do outro.

## Passo 2 — Crie o JSON da definição

Arquivo `src/main/resources/data/respectcraft/relics/<caminho>.json` e uma linha em `data/respectcraft/relics/index.json`
(`"relics": [..., "<caminho>"]`). O `id` do JSON precisa ser `respectcraft:<caminho>`. Outro mod/namespace chama
`Relics.bootstrapNamespace(ns, classeÂncora)` na própria inicialização.

Esqueleto mínimo:

```json
{
  "id": "respectcraft:minha/reliquia",
  "version": 1,
  "rarity": "rare",
  "classification": "utility",
  "stats": [],
  "abilities": [],
  "stacking": { "policy": "unique" },
  "acquisition": { "pools": [ { "pool": "respectcraft:dev", "weight": 1 } ], "dev_only": true },
  "visual": { "icon": 0, "elements": [] }
}
```

Campos de topo (todos opcionais menos `id`): `version`, `rarity`, `classification`, `stats`, `abilities`, `stacking`,
`equip_conditions`, `synergies`, `conditional`, `progression`, `acquisition`, `origin`, `cosmetic`, `visual`,
`quality_bands`. O codec recusa a definição inteira (com o motivo no log e em `/respectcraft relic validate`) se algo
estiver inválido: id repetido, stat referenciado que não existe, limites que não contêm o intervalo, cor inválida…

Mude `version` quando adicionar stats a uma relíquia já distribuída (cópias antigas ganham só os stats novos).

## Passo 3 — Configure o RNG de cada propriedade

Cada item de `stats`:

| Campo | Padrão | Uso |
|---|---|---|
| `id` | — | `[a-z0-9_]+`; nome visível em `relic.respectcraft.stat.<id>` |
| `numeric` | `decimal` | `integer` sorteia inteiros com chance igual por degrau (antes da distribuição) |
| `min`, `max` | — | intervalo sorteável (`min == max` = fixo, fora da qualidade) |
| `better` | `higher` | `lower` para recargas, golpes necessários… (q = 1 sempre é o **melhor** valor) |
| `distribution` | `standard` | preset (`standard`, `generous`, `steady`, `uniform`) ou objeto (abaixo) |
| `weight` | 1 | peso do stat na qualidade intrínseca (0 = não conta) |
| `group`, `correlation` | —, 0 | stats do mesmo grupo puxam para um sorteio compartilhado (0..1) |
| `floor`, `ceiling` | ½·min, 2·max | **limites de segurança** do valor efetivo (depois de nível, atributos, condições, sinergias) |
| `scaling` | `[]` | `[{ "attribute": "strength", "per_point": 0.06, "mode": "multiply" }]`; `mode: add` soma direto |
| `per_level` | 0 | melhoria relativa por nível de progressão (0..0.5) |
| `unit` | `""` | `%` (valor 0..1 mostrado ×100), `s`, `m`… |

Distribuições como objeto (`"type"` obrigatório):

```json
{ "type": "uniform" }
{ "type": "skewed", "exponent": 2.0 }                       // >1 puxa para valores ruins
{ "type": "banded", "bands": [ { "from": 0.0, "to": 0.6, "weight": 62 }, { "from": 0.6, "to": 1.0, "weight": 38 } ] }
{ "type": "discrete", "steps": [ { "q": 0.0, "weight": 75 }, { "q": 1.0, "weight": 25 } ] }
{ "type": "fixed", "q": 1.0 }
```

Atributos aceitos em `scaling` (os do perfil): `strength`, `agility`, `vigor`, `intelligence`, `charisma`, `luck` (ou os
ids `forca`, `agilidade`…). A escala conta pontos acima da base (3); o multiplicador total fica em [-50%, +200%].

Ordem do valor efetivo (`RelicMath.effective`, mostrada na dica do menu K):
`rolado → nível (per_level) → atributos (multiply, depois add) → condicionais → sinergias → limites [floor, ceiling]`.
Para `better: lower` toda melhoria divide (`v / (1 + k)`), nunca fica negativa.

Faixas de qualidade: `quality_bands` (`[{ "id": "fine", "min": 0.5, "color": "#7FE0FF" }]`, a primeira começa em 0).
Padrão: flawed 0 · standard .25 · fine .5 · superior .7 · exceptional .85 · perfect .97. Os valores e as faixas dos
protótipos são **representativos, não finais**.

Confira a distribuição antes de publicar:

```
/respectcraft relic report respectcraft:minha/reliquia 5000 [semente]
```

(mínimo, p10, mediana, p90, máximo e média de cada stat, % por faixa de qualidade e "all rolls within bounds").

## Passo 4 — Habilidades

Cada item de `abilities`:

| Campo | Uso |
|---|---|
| `id`, `type` | id local e o tipo registrado em `RelicAbilityTypes` (`respectcraft:attribute_bonus`, `resonance`, `kinetic_ward`, `ward_release`, `phase_dash`) |
| `activation` | `passive`, `active` (tecla do slot), `reactive` (evento), `toggle` (tecla liga/desliga) |
| `trigger` | reativas: `damage_taken`, `damage_dealt`, `kill`, `fall`, `jump` |
| `conditions` | condições reutilizáveis (abaixo); todas precisam valer |
| `cooldown_stat`, `charges_stat` | stats que dão a recarga (s) e o número de cargas |
| `unlock_level` | nível de progressão que libera |
| `modes` | modos trocados com Shift + tecla do slot (nome em `<chave da habilidade>.mode.<modo>`) |
| `exclusive_group` | de várias relíquias equipadas, só a primeira do grupo age |
| `params` | texto livre para o handler (`key_stat` escolhe a cópia principal quando há duplicatas) |
| `player_animation` | id de `PlayerAnimations` tocado na ativação (pelo `PlayerAnimationService`) |

Condições (`"type"`): `health_below`/`health_above` (`fraction`), `sneaking`, `sprinting`, `moving`, `airborne`,
`in_water`, `dimension` (`id`), `biome` (`id` ou `tag`), `time` (`of`: `day`/`night`), `nearby_entities` (`radius` ≤ 32,
`min`, `hostile_only`), `attribute` (`attribute`, `min`), `equipped_with` (`relic` ou `classification`), `not`
(`condition`). Bônus condicionais de stat: `"conditional": [{ "stat": "...", "bonus": 0.25, "conditions": [...] }]`.
Sinergias: `"synergies": [{ "classification": "defense", "stat": "cooldown", "bonus": 0.15 }]` (total ≤ 50%).

Tipo de habilidade novo (Java, servidor): implemente `relic.ability.RelicAbilityHandler` e registre em
`RelicAbilityTypes.bootstrap()`:

- `modifiers(ctx)` → modificadores de atributo **transitórios** (`respectcraft:relic/...`, recolocados por
  `RelicService.refreshModifiers`, nunca gravados);
- `tick(ctx)` → a cada 10 ticks com a relíquia equipada;
- `react(ctx, trigger)` → eventos (`RelicTrigger.setAmount` muda o dano);
- `activate(ctx)` → tecla; devolva `RelicRules.Result`;
- `unequipped(ctx)` → limpeza.

Use só `ctx.stat(...)` (já agregado entre cópias e limitado), `ctx.onCooldown/startCooldown`, `ctx.state/setState`,
`ctx.awardXp(fonte, quantidade)` e `ctx.pulse(...)` (estado visual "ativada"). Dano causado por relíquia passa por
`RelicService.relicDamage(...)` (não dispara outras reações) com um tipo de dano próprio. Nunca guarde estado de mundo
em `static`. Escreva o texto da habilidade em `<chave da relíquia>.ability.<id>` e `.desc`.

## Passo 5 — Empilhamento e duplicatas

`stacking`: `policy` = `unique` (padrão: uma por jogador), `additive`, `multiplicative`, `best_only`, `diminishing`
(`falloff` por cópia extra), `custom` (o handler decide); `max_copies`; `exclusive_group` (tipos diferentes que não podem
ser equipados juntos). Stat `better: lower` nunca soma: vale a melhor cópia. Duplicatas guardadas são cópias completas
(rolagens próprias) e o menu K as compara.

## Passo 6 — Progressão (opcional)

Sem `progression` a relíquia fica no nível 1 e o menu não mostra nível/XP.

```json
"progression": {
  "max_level": 10, "base_xp": 60, "growth": 1.3,
  "ranks": [ { "id": "dormant", "level": 1 }, { "id": "awakened", "level": 10 } ],
  "sources": { "damage_prevented": { "xp_per_unit": 2, "min_amount": 1, "cooldown_ticks": 10, "cap_per_minute": 80 } }
}
```

XP só vem de `ctx.awardXp(fonte, quantidade)` com uma fonte declarada (anti-farm: mínimo, intervalo e teto por minuto).
Nada é destrutivo: desmontar, fundir, despertar e re-sortear são pontos de extensão futuros (ver handoff), não existem.

## Passo 7 — Visual físico

Assets próprios (nunca copie modelos/texturas de outro projeto):

- modelo GeckoLib `assets/<ns>/geo/relic/<nome>.geo.json` (origem do modelo = ponto de ancoragem; frente = -Z, Y para cima);
- textura base, **máscara de tingimento** (branca onde a cor da cópia entra; o renderer multiplica pela cor da semente
  cosmética, sem PNG por cópia) e emissiva opcional.

`visual.elements[]`: `id`, `anchor` (`head`, `neck`, `chest`, `back`, `waist`, `left/right_shoulder`, `left/right_arm`,
`left/right_wrist`, `left/right_leg`, `float`, `orbit`, `socket` + `socket`), `fallback`, `model`, `texture`, `tint_mask`,
`emissive`, `offset` (px, convenção do Blockbench: +X = direita de quem usa, +Y = cima, -Z = frente), `rotation` (graus),
`scale`, `motion` (`bob`, `spin`, `orbit_radius`, `orbit_speed`), `particles` (`type`, `interval`, `tinted`), `detail`
(`low`/`medium`/`high`: qualidade mínima na config de cliente). No topo: `icon` (índice do ícone do item, override
`respectcraft:relic_icon`), `render_distance`, `conflict` (`shift`, `fallback`, `hide` — dois elementos no mesmo ponto;
nunca desliga a jogabilidade). O slot equipado **não** decide o lugar: o elemento sempre vai para o próprio âncora.

`cosmetic`: `gem`/`secondary` (`#RRGGBB`), `hue_range` (≤ 60°), `saturation_range`/`brightness_range` (≤ 0.5),
`particle_range`, `variants` (`id`, `weight`, cores opcionais), `quality_glow`. A aparência sai só da semente cosmética
(`RelicCosmeticDef.resolve`): sutil e sempre igual para a mesma cópia. Veja variações com
`/respectcraft relic variants <relíquia> <n> [semente]`.

Os elementos seguem as partes do `PlayerModel` (que o rig GeckoLib atualiza): andar, agachar, nadar e as animações de
combate. Socket novo: `RelicAnchors.registerSocket(nome, parte, posição)` no cliente.

Os assets dos protótipos são gerados por `tools/relic/make_relic_assets.py` (protegido por hash; `--check` no CI).

## Passo 8 — Textos e aquisição

`en_us.json` (único arquivo de idioma): `relic.<ns>.<caminho com pontos>` (nome), `.desc`, `.ability.<id>`(`.desc`,
`.mode.<modo>`), stats, classes, variantes, postos e faixas novas.

Aquisição: `acquisition.pools` (`pool` + `weight`) e `dev_only` (padrão `true`: fica fora de qualquer fonte de
sobrevivência). Fontes chamam `RelicAcquisition.pick(pool, random, allowDevOnly)` e `RelicAcquisition.create(...)`
(dispara `RelicAcquisition.Created` no barramento do NeoForge) ou a função de loot `respectcraft:roll_relic`
(`relic` ou `pool`, `allow_dev`). A pilha só ganha a cópia quando chega a um jogador (no servidor). **Nenhuma relíquia
está em loot de sobrevivência hoje**; o WorldForge (e outros geradores) entram por essa mesma API, sem dependência.

## Passo 9 — Teste

```
/respectcraft relic validate                         # definições e tipos de habilidade
/respectcraft relic give <relíquia> [n] [jogador]    # cópias novas direto no acervo
/respectcraft relic item <relíquia> [jogador]        # cópia como item no inventário
/respectcraft relic storage [jogador]                # acervo e slots
/respectcraft relic inspect held|slot <n>|stored <i> # rolagens, qualidade, valores efetivos (camadas), estado
/respectcraft relic equip <i> [slot] · unequip <slot> · deposit · withdraw <i>
/respectcraft relic activate <slot> [alternate]      # testa a habilidade sem tecla
/respectcraft relic xp <slot> <quantidade>           # progressão
/respectcraft relic report <relíquia> <amostras> [semente]
/respectcraft relic variants <relíquia> <n> [semente]
```

Regra pura nova vai para `selftest.RelicSelfTest` (roda no `/respectcraft selftest` e no teste de fumaça). Confira em
cliente real o visual (terceira pessoa, agachar, armadura, outro jogador) e a seção **Relics** do menu K.
