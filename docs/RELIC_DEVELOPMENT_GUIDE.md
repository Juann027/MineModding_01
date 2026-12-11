# Guia de desenvolvimento de relíquias (Etapa 4.14)

Como criar uma relíquia nova no **Relic Framework** do RespectCraft. Uma relíquia é **dados** (um JSON) + no máximo um
tipo de habilidade novo em Java + assets próprios. Tudo o que é por cópia (rolagens, origem, sementes, XP, recargas) é
gerado no servidor e vive na própria pilha (`ItemStack`), nunca em arquivo por cópia.

Leitura rápida do modelo:

| Conceito | Onde | O que é |
|---|---|---|
| Definição | `data/<ns>/relics/<caminho>.json` → `relic.RelicDefinition` | o tipo: raridade, stats sorteáveis, habilidades, empilhamento, visual… |
| Cópia | Data Component `respectcraft:relic` no item `respectcraft:relic` → `relic.RelicInstance` | id único, origem, semente mecânica, semente cosmética, rolagens, XP, estado |
| Acervo | attachment `respectcraft:relics` → `relic.RelicLoadout` | coleção guardada (capacidade configurável) + **8** encaixes (3 primários + 5 secundários, Etapa 4.18.0) + fila pendente |
| Dono | `relic.RelicService` | único que equipa, guarda, aplica efeitos, dá XP e sincroniza |

Regras que valem para toda relíquia:

- **Servidor autoritativo.** O cliente só pede (`RelicNetworking.ActionRequest`/`ActivateRequest`) e mostra caches.
- **Nunca sorteia de novo.** As rolagens nascem da semente mecânica na geração; equipar, mover, sair, reiniciar,
  trocar de dimensão ou abrir o menu K não mexem nelas. Stat novo numa versão nova da definição é sorteado **só para
  ele**, de forma determinística (`RelicMigration`); stat removido continua gravado.
- **No máximo oito equipadas** (Etapa 4.18.0: três primárias I–III + cinco secundárias i–v), várias guardadas
  (inclusive duplicatas). Guardada não tem efeito nenhum. A definição diz em quais categorias entra (`equip`).
- **Acervo exclusivo** (4.18.0): relíquias e materiais vivem no cofre do menu K, nunca no inventário comum. Uma pilha
  que chega ao inventário (loot, `relic item`, saves antigos) entra sozinha no cofre; cofre cheio = **fila pendente**
  persistida, que entra quando houver espaço.
- **Nada some em silêncio.** Sem espaço, a cópia espera na fila pendente (ou a operação é recusada com mensagem); o acervo é mantido na morte; tipo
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

### Encaixe e tipo de material (Etapa 4.18.0)

Dois eixos **independentes**, ambos opcionais:

- `kind` (classificação de material): `complete` (padrão), `functional_material` (usável sozinha e ingrediente
  futuro), `fragment`, `crafting_material` (só criação: **nunca** equipa nem tem habilidades; inspecionável no menu),
  `fusion_catalyst`.
- `equip` (elegibilidade): atalho `"primary"`, `"secondary"`, `"both"` ou `"none"`, ou objeto:

```json
"equip": {
  "slots": ["secondary", "primary"],
  "secondary": { "stacking": { "policy": "additive", "max_copies": 3 }, "conditions": [ { "type": "night" } ] }
}
```

  `slots` é também a ordem de preferência do botão Equip. Sem `equip`, vale o padrão do `kind` (completa e material
  funcional = as duas; fragmento, catalisador e material só de criação = nenhuma). Cada categoria pode ter
  `stacking` próprio (`max_copies` ≤ 3 primários / ≤ 5 secundários) e **soma** `conditions` próprias às
  `equip_conditions` gerais. `unique` vale para o equipamento inteiro; as outras políticas contam cópias dentro da
  categoria. Efeitos e modificadores de uma definição equipada nas duas categorias são agrupados por categoria.
- `material` (ponto de extensão, nada o consome ainda): `tags` (grupos de ingrediente, ex.: `"cosmic_gem"`) e `set`
  (conjunto que forma um artefato). A Arcane Forge (4.18.2) e a fusão (4.18.3) vão ler daqui.

Fixtures de desenvolvimento: `respectcraft:dev/materials/*` (material só de criação, fragmento, catalisador, material
funcional secundário com passiva).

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

Campos de topo (todos opcionais menos `id`): `version`, `rarity`, `classification`, `kind`, `equip`, `material`, `stats`, `abilities`, `stacking`,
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
| `icon` | Etapa 4.17.1, opcional, só visual: textura 16×16 completa do cartão de habilidade no menu K (ex.: `respectcraft:textures/gui/relic_ability/burst.png`); sem ela o cartão usa o ícone do Arcane UI pelo tipo de ativação |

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

### Etapa 4.18.1 — maestria, especialização, escala (referência completa no handoff 4.18.1)

```json
"progression": {
  "max_level": 10, "curve": "table", "table": [40, 60, 90, 120, 160, 200, 250, 300, 360],
  "ranks": [ { "id": "initiate", "level": 1 }, { "id": "adept", "level": 5, "name": "Adept" } ],
  "sources": {
    "damage_dealt": { "xp_per_unit": 1, "cooldown_ticks": 10, "cap_per_minute": 90, "cap_per_hour": 2400, "per_target_cap": 40 },
    "kill": { "xp_per_unit": 6, "cooldown_ticks": 0 },
    "quest_completed": { "xp_per_unit": 50, "cooldown_ticks": 0, "allow_idle": true }
  },
  "gates": [ { "level": 4, "requires_specialization": true } ],
  "specializations": { "unlock_level": 3, "paths": [
    { "id": "edge", "tier": 1 }, { "id": "bulwark", "tier": 1 },
    { "id": "edge_mastery", "tier": 2, "level": 6, "requires": [ "edge" ] } ] },
  "modifiers": [
    { "stat": "force", "mode": "relative", "value": 0.04, "scale": "per_level" },
    { "stat": "force", "mode": "relative", "value": 0.5, "scale": "once", "specialization": "edge" },
    { "stat": "force", "mode": "relative", "value": -0.25, "scale": "once", "specialization": "bulwark" },
    { "stat": "cooldown", "mode": "relative", "value": 0.2, "scale": "once", "rank": "adept" }
  ],
  "visual_stages": [ { "id": "awake", "level": 5, "emissive": 1.8, "tint": "#FFC861", "tint_strength": 0.5 } ]
}
```

- Habilidade liberada por progresso: `"requires": { "level": 3 }` (ou `rank`, `specialization`, `not_specialization`,
  `abilities`, `conditions`, `any_of`). O servidor recusa a ativação trancada; a tecla usa as ativas liberadas.
- Escala por atributo de um stat: `"attribute_scaling": { "terms": [ { "attributes": { "strength": 1 }, "mode":
  "relative", "formula": { "type": "offset", "pivot": 3, "per": 0.06 } } ], "relative": [ -0.3, 0.6 ] }` (dono `RELIC`
  do `scaling`; limites obrigatórios). Stat inteiro: `"numeric": "integer", "rounding": "floor"`.
- Fontes de evento: `damage_dealt`, `damage_taken`, `kill`, `boss_damage`, `boss_kill`, `ability_used`, `advancement`,
  `dimension_entered`, `quest_completed`; de manipulador: `damage_prevented`, `heal_ally` ou qualquer id via `ctx.awardXp`.
- Sem `progression`: comportamento de antes (nível 1). Rolagens nunca mudam com nível, caminho, estágio ou encaixe.
- Ativa com valores fixados na ativação: tipo `respectcraft:timed_buff` (`attribute`, `stat`, `duration_stat`,
  `operation`, `scale`). Passivas são dinâmicas.
- Conferir: `/respectcraft relic thresholds <relíquia>`, `progress <slot>`, `calc <slot> [stat]`, `xptest <slot> <fonte> <n>`.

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
/respectcraft relic give <relíquia> [n] [jogador]    # cópias novas direto no acervo (cheio = fila pendente)
/respectcraft relic item <relíquia> [jogador]        # pilha física no inventário (o acervo exclusivo a absorve no tick seguinte)
/respectcraft relic storage [jogador]                # acervo, encaixes (categoria/numeral) e fila pendente
/respectcraft relic loadout [jogador]                # oito encaixes, visibilidade e modo de conflito
/respectcraft relic migrate [jogador]                # roda de novo a migração do login (idempotente) e mostra o relatório
/respectcraft relic inspect held|slot <n>|stored <i> # rolagens, qualidade, valores efetivos (camadas), estado
/respectcraft relic equip <i> [slot 1-8] · unequip <slot> · move <de> <para>
/respectcraft relic visibility all|primary|secondary|slot <n>   # alterna o visual (nunca a jogabilidade)
/respectcraft relic conflict per_relic|shift|hide|fallback      # resolução de conflito de âncora do dono
/respectcraft relic activate <slot> [alternate]      # testa a habilidade sem tecla
/respectcraft relic xp <slot> <quantidade>           # progressão
/respectcraft relic report <relíquia> <amostras> [semente]
/respectcraft relic variants <relíquia> <n> [semente]
```

Regra pura nova vai para `selftest.RelicSelfTest` (roda no `/respectcraft selftest` e no teste de fumaça). Confira em
cliente real o visual (terceira pessoa, agachar, armadura, outro jogador) e a seção **Relics** do menu K.

---

# Etapa 4.17 — Pacotes de conteúdo, inventário animado e importador

Desde a 4.17 relíquias podem chegar em **pacotes de conteúdo** (ex.: `respectcraft:experimental`, as 20 relíquias
experimentais). O core nunca nomeia uma relíquia de pacote: o índice `data/respectcraft/relics/index.json` só lista o
**pacote** (`"packs": ["experimental"]`) e o arquivo do pacote (`data/respectcraft/relics/packs/<pacote>.json`, gerado)
lista as relíquias.

## Adicionar uma relíquia (fluxo do importador)

1. Coloque a pasta do artista em `relic_packs/<pacote>/source/relics/<id>/` com `relic-info.json` (mesmo formato do
   pacote experimental: `resources` com `inventory`, `inventory_animation_metadata`, `geometry`,
   `geometry_identifier`, `animation`, `idle_animation_identifier`, `textures.base|emissive|tint_mask|secondary_tint_mask`;
   `attachment` com `anchor`, `reference_anchor`, `local_position`, `rotation_xyz_degrees`, `uniform_scale`).
2. Acrescente a entrada `<id>` em `relic_packs/<pacote>/pack.json` → `relics`: `rarity`, `classification`, `status`
   (`functional` | `prototype` | `placeholder` | `concept`), `effect` (texto), `stats`, `abilities` (só tipos
   registrados: `respectcraft:attribute_bonus`, `phase_dash`, `kinetic_ward`, `ward_release`, `resonance`), `progression`
   opcional, `ability_text` (`{"<ability>": ["Nome", "Descrição"]}`), `modes`, `particles`, `visual` (`anchor`,
   `offset_adjust`, `motion`, `detail`), `showcase` (`mode`, `spin`, `scale`, `rotation`, `offset`, `accent`, `pedestal`),
   `cosmetic`/`variants` extras.
3. Rode `python3 tools/relic/import_pack.py relic_packs/<pacote>` (valida e instala). `--validate` só confere;
   `--check` é o modo do CI. Uma 21ª relíquia **não** exige mudar `RelicsView`, o renderer, o core ou o índice.

O importador confere: identificador da geometria (`geometry.<id>`), tamanho da textura base = tamanho declarado na
geometria, máscaras/emissiva com o mesmo tamanho, sprite 16 px de largura (tira vertical de quadros com `.png.mcmeta`
válido: índices dentro da tira, tempos > 0), ossos citados pela animação existentes na geometria, pais de ossos
existentes, âncora conhecida e campos citados pelas habilidades (`cooldown_stat`, `charges_stat`, `params.stat`) que
existem. Erro = nada é gravado.

Gerados (não edite à mão; `generated_manifest.json` guarda os hashes, edição manual é recusada sem `--force`, que
copia para `.backup/`): `assets/<ns>/textures/item/relic/<pacote>/<id>.png(.mcmeta)` (ícone),
`models/item/relic/<pacote>/<id>.json`, `geo/relic/<pacote>/<id>.geo.json`,
`animations/relic/<pacote>/<id>.animation.json`, `textures/relic/<pacote>/<id>[_emissive|_tint_mask|_tint_mask_secondary].png`,
`data/<ns>/relics/<pacote>/<id>.json`, `data/<ns>/relics/packs/<pacote>.json` e as chaves do pacote em `en_us.json`
(só as dele; as outras ficam intactas).

Pacote novo do zero: `python3 tools/relic/import_pack.py --scaffold <pasta entregue> relic_packs/<novo>` (copia a fonte,
cria o `pack.json` com raridade sugerida e status `concept`), acrescente `"<novo>"` em `packs` do índice e rode o
importador.

## Coordenadas do artista → renderer

Convenção dos pacotes (preview do artista): +X = **esquerda** de quem usa, +Y = cima, −Z = frente, 16 px/bloco, pés
em y = 0, rotação X → Y → Z na raiz, escala uniforme. O importador soma `reference_anchor + local_position`, passa ao
espaço do modelo vanilla (`y = 24 − y`), tira o pivô da parte vanilla e o ponto do âncora do RespectCraft (tabela em
`relic.RelicAnchor`, a única fonte; o importador a lê do Java) e grava o `offset` na convenção da definição (+X = direita
de quem usa, +Y = cima, −Z = frente). Rotação `(a, b, c)` → `(a, −b, −c)` (o renderer aplica Z·Y·X depois do espelho
do GeckoLib). Âncoras do pacote → do RespectCraft: `face`, `neck`, `chest`, `back`, `waist_left|right` →
`left_waist|right_waist`, `shoulder_left|right`, `left|right_wrist`, `float_left|right`,
`float_above_left|right_shoulder` → `float_left_shoulder|float_right_shoulder`. Ajuste fino sem mexer na fonte:
`visual.offset_adjust` no `pack.json`.

## Ícone, modelo, animação, variantes

- **Ícone**: `visual.icon_texture` (`respectcraft:item/relic/<pacote>/<id>`) = textura do atlas + modelo de item de
  mesmo id. O item `respectcraft:relic` resolve o modelo pela definição da pilha (`client.relic.RelicIcons`), então o
  PNG + `.png.mcmeta` anima no inventário, na mão e no menu K. Trocar o ícone = trocar o PNG e rodar o importador.
- **Modelo**: `elements[].model` (GeckoLib). **Animação de repouso**: `elements[].animation` (`file`, `idle`, `speed`),
  tocada por `client.relic.RelicAnimator` (relógio do cliente + fase da cópia; reequipar nunca reinicia; keyframes
  numéricos com interpolação linear — molang/catmullrom não são suportados). Desligável no cliente
  (`respectcraft-relics-client.toml`, `animate`).
- **Vitrine** do menu K: `visual.showcase` (modelo 3D do primeiro elemento, enquadrado pelos limites do modelo; `scale`,
  `rotation`, `offset` só corrigem; `mode: sprite` mostra o ícone ampliado).
- **Variantes/RNG cosmético**: `cosmetic.variants` (o importador cria `canonical` + uma por `palette_suggestions`,
  pesos em `defaults`), `cosmetic.tint_mode: colorize` (só os texels das máscaras primária/secundária mudam de matiz e
  saturação, o brilho do artista fica; a emissiva recebe a mesma transformação). Composição uma vez por aparência num
  cache limitado (`client.relic.RelicTextureComposer`). `overlay` (padrão, relíquias de dev) = máscara tingida por cima.
  Sprites do inventário ficam canônicos.

## Desligar, remover, substituir

- **Desligar o pacote inteiro**: `config/respectcraft-relics-startup.toml` → `disabled_packs = ["respectcraft:experimental"]`
  (mesmo valor no servidor e nos clientes; com o jogo fechado). O jogo abre normalmente, o menu K funciona, nenhum
  recurso falta (os arquivos continuam no jar, só não são usados), nenhuma habilidade/visual do pacote roda. Cópias já
  salvas ficam **intactas** no acervo como "tipo desconhecido" (sem efeito; o menu diz qual pacote está desligado) e
  voltam ao normal ao religar — nunca são apagadas nem sorteadas de novo.
- **Remover a arte** (ícone/modelo): a definição continua; o menu cai no item renderizado e a vitrine no sprite.
- **Remover a definição**: `python3 tools/relic/import_pack.py relic_packs/<pacote> --remove` apaga só os arquivos
  gerados (fonte e `pack.json` ficam); tire o pacote de `packs` no índice. Cópias salvas ficam como "tipo desconhecido".
- **Substituir** um ícone/modelo/animação: troque o arquivo na fonte e rode o importador; nenhuma linha de Java.

## Comandos de desenvolvimento (permissão 2)

`/respectcraft relic packs` · `givepack <pacote> [cópias] [jogador]` · `giveall [jogador]` · `populate <n> [semente]`
(cópias aleatórias, raridades/qualidades misturadas) · `demo [jogador]` (todas + duplicatas de três tipos) ·
`combo <n> [jogador]` (enche os oito encaixes com relíquias de mecânica real que a categoria de cada um aceita) · `look <slot>` (variante, cores, desvios,
modo de tinta) · `assets` (arquivos citados pelas definições existem no jar) · `clear confirm [jogador]` (só mundos de
teste) · e os de antes (`give`, `inspect`, `equip`, `activate`, `xp`, `report`, `variants`, `validate`). Etapa 4.18.1:
`progress <slot> [jogador]`, `level <slot> <n>`, `setxp <slot> <xp>`, `spec <slot> list|choose <caminho>|reset`,
`calc <slot> [stat]`, `snapshot <slot>`, `xptest <slot> <fonte> <quantidade>` (não grava), `thresholds <relíquia>`.

## Menu K (seção Relics)

**Etapa 4.18.0:** três placas primárias grandes (I–III) e uma faixa gravada de borda pontilhada com cinco encaixes
secundários menores (i–v); os grupos se distinguem por tamanho, forma e numeral (maiúsculo × minúsculo), não só pela cor.
Olho por grupo no fim de cada fileira, olho global e modo de conflito no cabeçalho, olho por slot nas ações da cópia
equipada; arrastar de um encaixe a outro move/troca (o servidor valida as duas categorias); encaixe de categoria não
aceita fica apagado com a explicação na dica. Seletor de classificação (cabe em primário/secundário e cada tipo de
material). Material só de criação: inspecionável, sem botão Equip nem aba de habilidades. Sem depósito nem retirada
(acervo exclusivo); fila pendente aparece no cabeçalho. A prateleira de favoritas divide a segunda fileira.

Até a 4.17.1: três sockets sempre visíveis (sprite, numeral, tecla, cargas/recarga, arte de vazio; clicar com uma cópia
escolhida equipa ali, ocupado pede segundo clique; arrastar uma célula até o socket equipa; arrastar o socket ao cofre
desequipa), cofre em grade (células vazias até a capacidade, ornamento por raridade, favorita ★, protegida ◆, rolagem
própria, só linhas visíveis desenhadas, ordenação/filtro em cache; filtros por favoritas, mesmo tipo, mecânica
funcionando e raridade), vitrine 3D persistente (girar arrastando, giro lento depois de 3 s) e informações em camadas
(principal + abas Lore/Stats/Skills/Growth/Origin; comparação lado a lado de duplicatas em Stats). Sem campo de texto:
o menu no mundo não captura o teclado, então a busca é pelos filtros. Placa larga (até 560) quando há espaço;
estreita = sub-vistas Vault/Inspect.

## Receitas da Arcane Forge (Etapa 4.18.2)

Receita = JSON em `data/<ns>/arcane_forge/<caminho>.json`, listada em `data/<ns>/arcane_forge/index.json` (`recipes`).
Campos: `mode` (`evolve`|`create`), `inputs` (1–6: `role`, `requirement` = `RelicRequirement`, `consume`, `xp`, `weight`,
`specializations`), `output` (`relic`, `xp_ratio`, `cross_definition`, `keep_xp`, `rolls` keep/weighted/best/new,
`missing` minimum/new, `fixed`, `specializations` keep/none/union), `allow_equipped`, `dev_only`, `name`. Nome em
`forge.<ns>.<caminho com pontos>`. Conferir com `/respectcraft forge recipes` e `/respectcraft forge plan <jogador>
<receita> <cópias…>` (só leitura). Detalhes e regras: `docs/handoffs/HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`.
