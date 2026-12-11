# Handoff — Etapa 4.18.1: Relic Mastery, Progression, Specialization & Attribute Scaling

Branch: `ccr-0df4ad63-loyta2` (a partir da `main` em `f712f367`), aceita provisoriamente pelo dono; endurecida e
consolidada na `main` pela **Etapa 4.18.1.1** (branch `claude/sweet-allen-txyjcm`, seção 11). `mod_version` continua
`0.6.0` (nenhuma release pedida). Sem dependências novas. Plano de origem: seção 2 de
[`docs/RELIC_EVOLUTION_ROADMAP.md`](../RELIC_EVOLUTION_ROADMAP.md). Guias: [`RELIC_DEVELOPMENT_GUIDE.md`](../RELIC_DEVELOPMENT_GUIDE.md)
(passo 6 reescrito) e [`ATTRIBUTE_SCALING_GUIDE.md`](../ATTRIBUTE_SCALING_GUIDE.md) (dono `RELIC`).

**Só tecnologia, conteúdo provisório.** Nenhum asset final do dono foi integrado; as quatro fixtures novas
(`respectcraft:dev/mastery/*`, pacote `respectcraft:mastery_dev`) reusam modelos/ícones existentes, são `dev_only`,
desligáveis e nenhum código do Core as conhece pelo id. Nenhuma coleção definitiva, nenhum artefato de franquia, nenhuma
economia de transferência, Forge, fusão, receita ou re-sorteio.

Commits (por assunto):

1. `Relic progression framework` — regras puras: curvas, fontes, patentes, portões, modificadores, especializações,
   estágios visuais, requisitos de habilidade, ponte de escala canônica (`RelicScaling`), contratos da 4.18.2
   (`RelicRequirement`, `RelicTransfer`).
2. `Relic progression server integration` — `RelicService` (XP por evento, anti-farm, desbloqueio/tecla, snapshot,
   especialização), `QuestCompletedEvent`, `timed_buff`, rede, `RelicStatusProvider`, comandos de desenvolvimento.
3. `Relic progression UI and visual evolution` — aba Growth, camadas na aba Stats, travas nas habilidades,
   estágios visuais no corpo/partículas, textos.
4. `Relic XP: saturating addXp and per-target cap only for events with a target` — dois erros achados pelo self-test.
5. `Relic mastery fixtures, self-tests and smoke checks` — pacote `mastery_dev`, `RelicMasterySelfTest`, smoke test.
6. `Relic XP sources and activation snapshots keep their declared order` — achado no teste de reinício (a ordem das
   fontes mudava a cada JVM por `Map.copyOf`).
7. `Docs` — este handoff, guias, roadmaps, CLAUDE.md, AGENTS.md, CHANGELOG, índice, evidências.

---

## 1. Arquitetura (o que foi estendido, nada paralelo)

| Peça | Papel | Novo/estendido |
|---|---|---|
| `RelicProgressionDef` | bloco `progression` (curva, níveis, patentes, fontes, portões, modificadores, especializações, estágios visuais) | estendido (curvas `linear`/`table`, `xp_multiplier`, `gates`, `modifiers`, `specializations`, `visual_stages`, nome de patente, `cap_per_hour`, `per_target_cap`, `allow_spawner`, `allow_idle`) |
| `RelicProgression` | regras puras: nível, patente, XP até o nível, `award` (anti-farm), teto por portão, progresso por stat, estágio visual | estendido |
| `RelicProgressModifier` | modificador de stat por progresso (contínuo, degrau, faixa, patente, caminho, expoente) | novo |
| `RelicSpecializationDef` | caminhos por tier (exclusivos no mesmo tier), requisitos, exclusões, nível/patente próprios | novo |
| `RelicUnlock` / `RelicUnlocks` | requisitos de habilidade (nível, patente, caminho, outra habilidade, condições, alternativas) e a resolução da tecla | novo |
| `RelicVisualStage` | estágio visual (elementos, emissiva, escala, giro, tinta) | novo |
| `RelicXpSources` | catálogo de fontes (evento × manipulador) e unidades | novo |
| `RelicScaling` + `RelicScalingDef` | `attribute_scaling` do stat compilado para o `ScalingRegistry` (dono **RELIC**) | novo (ponte; motor é o `scaling`) |
| `RelicMath` | valor efetivo em camadas (`Breakdown`) | estendido (progresso + escala canônica) |
| `RelicInstance` | campo `specializations` (até 8 ids) | estendido (Codec opcional; saves antigos abrem vazios) |
| `RelicService` | dono único: XP por evento, recusa de alvo, spawner/AFK, aplica nível/patente/desbloqueio, especialização, snapshot | estendido |
| `RelicRuntime` | memória transitória limitada (XP por alvo, último movimento, snapshots de ativação) | estendido |
| `relic.ability.TimedBuffHandler` (`respectcraft:timed_buff`) | ativa com valores fixados na ativação | novo tipo de habilidade |
| `RelicRequirement`, `RelicTransfer` | contratos só-leitura para a Forge (4.18.2) | novos |
| `quest.QuestCompletedEvent` | evento postado pelo `QuestService` ao concluir | novo |
| `RelicNetworking` | `StatView.next`, `AbilityView.lock`, `RelicView.maxLevel/gateLevel/visualStage/specChecks`, `VisualEntry.stage`, ação `SPECIALIZE` | estendido (versão do registrador 3) |
| `RelicsView` (menu K) | aba Growth nova (chave `tab.progress`), camadas na Stats, travas na Skills | estendido |
| `RelicRenderLayer`, `RelicLooks`, `RelicClient` | estágio visual (elementos, tinta, emissiva, escala, giro) | estendido |
| `RelicProgressCommands` | `/respectcraft relic progress|level|setxp|spec|calc|snapshot|xptest|thresholds` | novo (pendurado no ramo `relic` existente) |
| `RelicProgressText` | textos comuns (patente, caminho, fonte, requisitos, motivo da trava) | novo |
| `ScalingRegistry.OwnerKind.RELIC`, `ScalingFormula.offset` | dono e fórmula com sinal | estendido |

Ordem do valor efetivo (a mesma em jogo, menu K, Body & Status, `/respectcraft relic calc`):

1. **definição** (`min..max`, `ceiling`/`floor`) →
2. **rolagem intrínseca** (`RelicInstance.rolls`, nunca re-sorteada) →
3. **progresso** (legado `per_level` + `modifiers` do nível/patente/caminho; relativo limitado a [-0,9; 5]) →
4. **escala do jogador** (`attribute_scaling` pelo `scaling` canônico, limites `relative`/`add` obrigatórios) →
5. **condições** (bônus condicionais da definição) →
6. **sinergias** →
7. **limites finais** (`ceiling`/`floor`, arredondamento declarado para inteiros) → valor efetivo.

`RelicMath.Breakdown` carrega cada camada; a linha de camadas do menu e o `calc` leem o mesmo objeto calculado no
servidor (o cliente nunca recalcula).

### Snapshot × dinâmico

| Uso | Política |
|---|---|
| Ativas (`activation: active`) | valores fixados na ativação: o servidor guarda `ActivationSnapshot` (atributos + stats) e o `timed_buff` congela quantidade e fim; trocar atributo/equipamento durante a duração não muda o efeito. Recarga/alcance lidos na ativação. |
| Passivas e modificadores | dinâmicos: `Evaluation` por avaliação (não por tick), valores escalados pelo `ScalingCache` (chave = atributos + flags). |
| Invalidação | `refreshModifiers` em equipar/guardar/mover, nível/patente (applyXp), especialização, troca de ficha (`SkillService.refreshModifiers` já chama), login/respawn/dimensão; recarga de dados = definição nova, rolagens intactas. |

## 2. Esquemas de dados (autoria)

### 2.1 Relíquia com progressão (fixture A, resumida)

```json
"progression": {
  "max_level": 12, "curve": "geometric", "base_xp": 40, "growth": 1.25, "xp_multiplier": 1.0,
  "ranks": [ { "id": "spark", "level": 1, "name": "Spark" }, { "id": "flare", "level": 5 }, { "id": "blaze", "level": 12 } ],
  "sources": {
    "damage_dealt": { "xp_per_unit": 1.0, "min_amount": 1.0, "cooldown_ticks": 10, "cap_per_minute": 90,
                      "cap_per_hour": 2400, "per_target_cap": 40 },
    "kill": { "xp_per_unit": 6.0, "cooldown_ticks": 0, "cap_per_minute": 60 },
    "ability_used": { "xp_per_unit": 4.0, "cooldown_ticks": 100, "cap_per_minute": 12 }
  },
  "modifiers": [
    { "stat": "surge_damage", "mode": "relative", "value": 0.04, "scale": "per_level" },
    { "stat": "surge_cooldown", "mode": "relative", "value": 0.03, "scale": "per_level", "from_level": 3 },
    { "stat": "surge_duration", "mode": "add", "value": 2.0, "scale": "once", "from_level": 8 },
    { "stat": "edge_bonus", "mode": "relative", "value": 0.5, "scale": "once", "rank": "flare" }
  ]
}
```

### 2.2 Curvas

| `curve` | Campos | XP do nível *k* → *k+1* |
|---|---|---|
| `geometric` (padrão, = 4.14) | `base_xp`, `growth` | `round(base_xp · growth^(k-1))` |
| `linear` | `base_xp`, `step` | `base_xp + step · (k-1)` |
| `table` | `table: [..]` (pelo menos `max_level - 1` valores) | `table[k-1]` |

Limites (recusados no Codec): `max_level` 1–100, XP total ≤ 1 000 000 000, números finitos e não negativos, tabela com
`max_level - 1` valores, `xp_multiplier` [0; 10]. Sem bloco `progression` = nível 1 para sempre, comportamento de antes. Nível máximo:
XP fica presa no total da curva (sem estouro; `MAX_LEVEL`).

### 2.3 Fontes de XP

Só as fontes que a definição declara dão XP, e só às cópias **equipadas** que a declaram (nunca todas as equipadas).

| Fonte | Tipo | Unidade | Emissor |
|---|---|---|---|
| `damage_dealt` | evento | dano | `LivingDamageEvent.Post` (dano do portador; fora de dano de relíquia) |
| `kill` | evento | abates | `LivingDeathEvent` |
| `boss_damage` / `boss_kill` | evento | dano / abates | mesmos eventos, alvo chefe (`c:bosses`/`respectcraft:bosses`); dano limitado à vida máxima |
| `damage_taken` | evento | dano | `LivingIncomingDamageEvent` só com atacante vivo (queda/fogo não contam) |
| `ability_used` | evento | usos | ativa da própria cópia com sucesso |
| `advancement` | evento | conquistas | conquista com display |
| `dimension_entered` | evento | chegadas | `PlayerChangedDimensionEvent` |
| `quest_completed` | evento | missões | `QuestCompletedEvent` (novo) |
| `damage_prevented` | manipulador | dano | `kinetic_ward` (`ctx.awardXp`) |
| `heal_ally` | manipulador | vida curada | contrato: nenhuma habilidade do Core emite ainda |
| qualquer outro id | manipulador | `units` | `ctx.awardXp("<id>", n)` num tipo de habilidade |

Campos por fonte: `xp_per_unit`, `min_amount`, `cooldown_ticks` (padrão 20), `cap_per_minute` (60), `cap_per_hour` (0 =
sem), `per_target_cap` (0 = sem), `allow_spawner` (false), `allow_idle` (false). Fonte nova de evento: constante em
`RelicXpSources` + chamada a `RelicService.awardSource(player, fonte, quantidade, alvo)` no evento existente.

### 2.4 Patentes, portões

```json
"ranks": [ { "id": "dim", "level": 1, "name": "Dim" }, { "id": "steady", "level": 4 } ],
"gates": [ { "level": 4, "requires_specialization": true },
           { "level": 8, "conditions": [ { "type": "element", "element": "respectcraft:fire" } ] } ]
```

Patente é opcional e só nome + nível (texto em `relic.respectcraft.rank.<id>`, senão `name`). Portão segura a XP logo
abaixo do nível até ser cumprido (nada se perde: a XP não entra, a recusa é `GATE`).

### 2.5 Habilidades liberadas por progresso

```json
{ "id": "overdrive", "type": "respectcraft:timed_buff", "activation": "active", "cooldown_stat": "overdrive_cooldown",
  "requires": { "level": 6, "any_of": [ { "specialization": [ "edge_mastery" ] }, { "specialization": [ "bulwark" ], "level": 8 } ] },
  "params": { "attribute": "minecraft:generic.attack_damage", "stat": "force", "scale": "2",
              "duration_stat": "overdrive_duration", "operation": "add" } }
```

`requires`: `level`, `rank`, `specialization` (qualquer um da lista), `not_specialization`, `abilities` (outras
liberadas), `conditions` (as de relíquia), `any_of` (lista de requisitos; basta um). O `unlock_level` antigo continua
valendo. Requisitos circulares ou caminhos desconhecidos são recusados no carregamento. O servidor confere em
**toda** ativação (tecla, pacote, comando); habilidade trancada não aplica efeito, passiva trancada não entra em
`refreshModifiers`. Tecla: as ativas **liberadas** em ordem; Shift = a segunda liberada (o layout de cinco teclas não
mudou). Nada liberado → mensagem com o requisito que falta.

### 2.6 Especialização

```json
"specializations": { "unlock_level": 3, "reset": "admin", "paths": [
  { "id": "edge", "tier": 1 }, { "id": "bulwark", "tier": 1 }, { "id": "drift", "tier": 1 },
  { "id": "edge_mastery", "tier": 2, "level": 6, "requires": [ "edge" ] } ] }
```

Um caminho por tier (exclusivos no mesmo tier), `requires`/`excludes`, `level`/`rank` próprios; nenhuma categoria
fixa (ofensivo/defensivo/utilidade são só exemplos da fixture C). Escolha explícita no servidor (`Action.SPECIALIZE`
com segundo clique na UI); gravada na cópia (`specializations`), sobrevive a morte/logout/reinício. **Sem economia de
respecialização** (decisão do dono pendente): só `/respectcraft relic spec <slot> reset` (permissão 2). Caminho que sumiu
dos dados fica gravado e é ignorado (volta se o caminho voltar).

### 2.7 Modificadores de progresso

`{ "stat", "mode": relative|add, "value", "scale": per_level|once, "from_level", "to_level", "exponent", "rank",
"specialization" }` — `per_level`: `value · n^exponent` com `n` = níveis desde `from_level` (limitado por `to_level`);
`once`: degrau. `value` negativo = piora (permitido). O lado "melhor" (`better: lower` para recargas/custos) é
respeitado: `relative 0,25` numa recarga de 20 s dá 16 s.

### 2.8 Escala por atributo

```json
{ "id": "surge_damage", "min": 2.0, "max": 4.0, "ceiling": 12.0,
  "attribute_scaling": {
    "terms": [
      { "attributes": { "strength": 1.0 }, "mode": "relative", "formula": { "type": "offset", "pivot": 3, "per": 0.06 } },
      { "attributes": { "intelligence": 1.0 }, "mode": "add", "formula": { "type": "diminishing", "pivot": 3, "max": 1.5, "half": 3 } },
      { "attributes": { "vigor": 0.5, "agility": 0.5 }, "mode": "add", "formula": { "type": "constant", "value": 1 },
        "when": { "flag": "respectcraft:self_low_health" } }
    ],
    "relative": [ -0.3, 0.6 ], "add": [ 0.0, 1.5 ] } }
```

Fórmulas: `linear`, `offset` (com sinal, relação negativa), `per_point_above`, `power`, `diminishing`, `steps`,
`constant`, `registered`. Atributos: `strength`/`agility`/`vigor`/`intelligence`/`charisma`/`luck` (ou os ids
canônicos). `when`: `flag`, `attribute`+`min` ou `not`. Limites obrigatórios. Stat inteiro: `"numeric": "integer",
"rounding": "round|floor|ceil"` (arredonda só o valor final). O `scaling` per_point antigo continua igual (mesmos valores,
conferido no self-test).

### 2.9 Evolução visual

```json
"visual_stages": [
  { "id": "dim", "level": 1, "elements": [ "core" ], "emissive": 0.6, "scale": 0.9 },
  { "id": "kindled", "level": 3, "elements": [ "core" ], "emissive": 1.6, "tint": "#FFC861", "tint_strength": 0.5 },
  { "id": "radiant", "level": 6, "emissive": 2.5, "scale": 1.3, "spin": 2.0, "tint": "#FFF1B0", "tint_strength": 0.7 } ]
```

Estágio = o último cumprido (`level`, `rank`, `specialization`). Só apresentação: escolhe elementos já declarados,
emissiva [0; 3], escala [0,5; 2], giro [0; 4] e mistura de tinta (sem PNG por cópia). Vai no `VisualEntry.stage`
(depois do filtro de visibilidade: relíquia escondida continua escondida). Trocar modelo/textura depois não muda id,
semente, rolagens, XP, nível, caminho ou habilidades.

### 2.10 Relíquia sem progressão

Basta não ter `progression` (fixture E = `respectcraft:dev/resonance_prism`): nível 1, sem aba de XP, sem portões; XP
antiga gravada fica intacta.

## 3. Anti-exploit

| Cenário | Tratamento |
|---|---|
| Dano/abate de si, aliado (time), animal domado/entidade própria | `xpRefusal` (dono de partes, `ScalingConditions.isAlly`) |
| Fixtures, suportes de armadura | tag `respectcraft:no_relic_xp` |
| Entidade invulnerável, jogador **alvo** em criativo/espectador | recusado |
| Jogador **portador** em criativo/espectador (4.18.1.1) | recusado (`GAME_MODE`) salvo o override de desenvolvimento `creative_xp` em `respectcraft-relics-server.toml` (padrão `false`; comandos de admin não passam por aqui) |
| Efeitos de relíquia gerando XP (recursão) | `relicDamageDepth` (dano de relíquia nunca dá XP) |
| Spawner/trial spawner | `Mob.getSpawnType()` = `SPAWNER`/`TRIAL_SPAWNER` → recusado salvo `allow_spawner` |
| AFK | sem andar nem girar a câmera por 3 min → recusado salvo `allow_idle` |
| Pacote repetido / clique repetido | `cooldown_ticks` por fonte (mesmo tick = `COOLDOWN`); ativa ainda passa pela recarga da habilidade |
| Loop de dano/cura, mesmo alvo | `per_target_cap` (4.18.1.1: memória `RelicTargetMemory` gravada no jogador, attachment `respectcraft:relic_xp_guard`, copiada na morte; chave cópia+fonte+alvo; 64 entradas, 1 h de jogo) |
| Farm contínuo | `cap_per_minute`, `cap_per_hour` (janelas gravadas na cópia) |
| Reconectar / trocar de encaixe / reiniciar / dimensão / morte | minuto/hora ficam na cópia (`state`); o teto por alvo (4.18.1.1) fica no jogador, chaveado pelo **id da cópia** (não pelo encaixe): nada disso zera nenhum teto (validado com reinício real) |
| Dano de queda/fogo para `damage_taken` | só com atacante vivo |
| Dano de chefe absurdo | limitado à vida máxima do alvo |

**Limitações honestas (revisadas na 4.18.1.1):** AFK com corrente de água/carrinho conta como movimento; girar a
câmera num macro não é detectado (sem detecção invasiva de AFK, por decisão); a memória por alvo guarda só as 64
entradas mais recentes por jogador — alternar entre mais de 64 alvos distintos dentro de uma hora faz o mais antigo
sair (os tetos por minuto/hora da cópia continuam valendo, então o ganho total segue limitado); entidade que muda de UUID
(nova invocação) é alvo novo; XP de dimensão depende só de intervalo/teto (ida e volta repetida é limitada, não
proibida); o relógio é o tempo de jogo do servidor (o `/time` não o mexe). Nenhuma varredura de entidades nem histórico
sem limite foi criado.

## 4. Contratos para a Etapa 4.18.2 (Arcane Forge)

- `RelicRequirement` (`relic`, `kind`, `min_level`, `rank`, `min_quality`, `specialization`, `unprotected`) +
  `Result` ordenado — requisito de ingrediente de receita; `test`/`testAll`, puro.
- `RelicTransfer.plan(def, alvo, doadoras, Policy(ratio, crossDefinition, allowEquipped))` → `Plan` (XP ganha, nível
  antes/depois, excesso) ou recusa (`SAME_COPY`, `DUPLICATE_DONOR`, `DIFFERENT_DEFINITION`, `DONOR_PROTECTED`,
  `DONOR_EQUIPPED`, `NOTHING_TO_TRANSFER`...). **Só leitura**: nada é consumido, nenhuma razão decidida.
- `RelicProgression.addXp` (soma limitada), `RelicInstance.withXp/withSpecializations` (identidade intacta),
  `RelicUnlocks`, `RelicSpecializationDef.check` — a Forge reaproveita para "saída especializada"/"herança de XP".
- Falta (4.18.2): receitas, transação atômica com diário, consumo, herança de RNG, prévia determinística.

## 5. Comandos (permissão 2, ramo `/respectcraft relic`)

`progress <slot> [jogador]` (nível, XP, patente, portão, caminhos, habilidades e travas, fontes) · `level <slot> <n>` ·
`setxp <slot> <xp>` · `xp <slot> <quantidade>` (antigo) · `spec <slot> list|choose <caminho>|reset` · `calc <slot> [stat]`
(camadas) · `snapshot <slot>` (último snapshot de ativação) · `xptest <slot> <fonte> <quantidade>` (elegibilidade, sem
gravar) · `thresholds <relíquia>` (curva, patentes, portões, caminhos, estágios, níveis das habilidades).

## 6. Fixtures (pacote `respectcraft:mastery_dev`, dev_only, placeholders)

| Fixture | Id | Exercita | Assets reusados |
|---|---|---|---|
| A | `dev/mastery/ember_focus` | ativa `timed_buff` liberada no nível 3, progresso de dano/recarga, escala snapshot (Força relativa com sinal + Inteligência decrescente), patentes | `resonance_prism`, ícone `vermilion_oathseed` |
| B | `dev/mastery/still_heart` | passivas dinâmicas, escala condicional (`self_low_health`), stat inteiro com degraus e Sorte negativa, segunda passiva por patente | `kinetic_aegis`, ícone `clockwork_ventricle` |
| C | `dev/mastery/prism_path` | três caminhos tier 1 + um tier 2, habilidades por caminho, portão por especialização, `any_of`, modificador negativo por caminho | `stride_band`, ícone `threshold_fork` |
| D | `dev/mastery/dawn_lantern` | três estágios visuais (elementos, tinta, emissiva, escala, giro) | `resonance_prism` + `stride_band`, ícone `pilgrims_wick` |
| E | `dev/resonance_prism` (existente) | sem `progression` (retrocompatibilidade) | — |
| F | qualquer uma com `give … 2+` | duplicatas: rolagens e progresso independentes | — |

Os ícones vêm do pacote experimental: com ele desligado, as fixtures caem no ícone de reserva (nada quebra).

## 7. Persistência e migração

- Campo novo só `RelicInstance.specializations` (opcional; ausente = vazio). Nada mais muda no formato do acervo.
- XP, sementes, rolagens, origem, id da cópia, `state` (janelas de teto), encaixe, fila pendente, favorita/protegida e
  visibilidade ficam como estavam (Codec + `STREAM_CODEC` em ida e volta no self-test).
- Pacote desligado: cópia vira tipo desconhecido **intacta** (inclusive XP e caminhos) e volta igual ao religar.
- Recarga de dados nunca recalcula rolagem nem XP; nível é derivado da XP pela curva atual (mudar a curva muda o nível
  exibido, nunca apaga XP). Caminho renomeado/removido: fica gravado, ignorado; patente/estágio são derivados.

## 8. Validação

### 8.1 Verificações automáticas (rodadas nesta sessão, 2026-12-10)

| Verificação | Resultado |
|---|---|
| `./gradlew build` (offline, cache local) | OK — `build/libs/respectcraft-0.6.0.jar` |
| `bash .github/scripts/server-smoke-test.sh` (mundo novo em `run/smoke_worlds/`) | OK — `RespectCraft self-test: OK` (inclui `RelicSelfTest` + `RelicMasterySelfTest`, `ArcaneSelfTest`, `RifterSelfTest`, `ResonanceSelfTest`, `QuestSelfTest`, `RigSelfTest`), `Relic definitions: OK (31)`, `mastery_dev` 4/4, curva/patentes/caminhos/estágios do `prism_path` e `dawn_lantern`, relatório RNG do `ember_focus`, donos `relic:` no `/respectcraft scaling`, Rifter `probe` e censos |
| `tools/relic/import_pack.py relic_packs/experimental --check`, `make_relic_assets.py --check` | OK |
| `tools/arcane/import_kit.py --check`, `tools/holo/make_sigils.py --check`, `make_icons.py --check` | OK |
| `tools/anomalous/make_content.py --check` | OK (o `en_us.json` foi regravado pelo gerador: só acréscimos, bloco Anomalous no fim) |
| `tools/rifter/import_assets.py --check`, `tools/fx/check_shaders.py` | OK |
| `tools/player_anim/bbsync.py`, `test_export.py` | OK |
| `tools/rigkit/test_rigkit.py`, `validate_rig.py --repo` | OK |
| `tools/scenekit/test_scenekit.py`, `make_templates.py --check`, `strawberry_finishers.py --check` | OK |
| `tools/scenekit/blockbench/check_scene.sh` (Blockbench web) | **não rodado** (precisa de github.com; roda no CI) |

O `RelicMasterySelfTest` confere valores, não só ausência de exceção: XP para cada nível nas três curvas (ex.: tabela
`[7,11,13]` → nível 3 = 18, 4 = 31), recusa de curva/fonte/teto inválidos, soma de XP saturada (`Long.MAX_VALUE` →
XP máxima), teto por alvo só com alvo, intervalo/minuto/hora gravados na cópia, recusas `SELF`/`ALLY`/`SPAWNER`/`IDLE`/
`MAX_LEVEL`/`GATE`, requisitos compostos (`any_of`, caminho, outra habilidade), caminhos exclusivos por tier, ordem das
camadas (`RelicMath.effective` = valor da UI), escala com sinal/vários atributos/condicional/inteiro, ida e volta de
Codec/`STREAM_CODEC` com `specializations`, `RelicTransfer.plan`/`RelicRequirement` e as fixtures carregadas.

### 8.2 Clientes reais (servidor dedicado + 2 clientes, Xvfb 1280×720, mundo isolado `run/smoke_worlds/visual4181-20261210-224838`)

Jogadores offline `Ana` e `Bia`; telas em `docs/evidencias/stage4_18_1/`. Tudo abaixo foi **visto** no jogo ou no log do
servidor (comandos de diagnóstico como conferência).

| # | Passo pedido | Resultado | Evidência |
|---|---|---|---|
| 1–2 | Obter e equipar | `give` → cofre exclusivo; Ember Focus I, Prism Path II, Still Heart III, Dawn Lantern i, Resonance Prism ii | `14_eight_slots_after_restart.jpg` |
| 3 | Qualidade e progresso iniciais | Ember #80ba468c qualidade 64%, nível 1/12, 0/40 XP, Surge travada (nível 3) | `03_growth_tab.jpg` |
| — | Tecla de habilidade travada | G → "Surge is locked (level): Level 3", nada ativado | `01_locked_ability_key.jpg` |
| 4 | XP por jogo legítimo | golpes reais (clique do mouse) num zumbi: 29 XP; abate +6; Still Heart/Dawn Lantern só ganharam pelas próprias fontes (conquista/abate) | log |
| — | Teto por alvo | segundo boneco: 14 golpes deram exatamente 40 (`per_target_cap`) | log |
| 5–6 | Subir de nível e liberar | nível 3 → "Ember Focus unlocked Surge!" | `02_level3_unlocks_surge.jpg` |
| 7 | Usar a liberada | G ativa Surge; ataque 5,643 → 10,315 (+4,672 do buff) | log (`attribute`) |
| 8–9 | Mudar atributo e conferir | re-sorteio de admin [4,6,6,5,3,6] → [4,4,6,7,6,3]: `calc surge_damage` 4,917 → 5,174; o buff **ativo** manteve +4,672 até expirar (snapshot), depois 5,893 base | log |
| — | Camadas | `calc`: rolagem 3,771 · progresso +0,302 · atributos +0,844 = 4,917; próximo nível 5,077 (conta à mão confere); aba Stats mostra "Rolled 3.77 · Level +0.30 · Attributes…" e a prévia | `05_stats_layers.jpg`, `04_growth_next_level_preview.jpg` |
| 10–11 | Especialização | Prism Path nível 3: segundo clique armado ("permanent for this copy"), escolhido Edge; Bulwark/Drift `tier_taken`; força 1,700 → 2,551 e ataque 5,893 → 8,443; Keen pronta, Bastion travada "Path Bulwark" | `07_…`, `08_…`, `09_spec_locked_ability.jpg` |
| 12 | Evolução visual | Dawn Lantern nível 1 dim / 3 kindled / 6 radiant (faixa extra no estágio 6), 3ª pessoa | `10_visual_stages_L1_L3_L6.jpg` |
| — | Visibilidade | escondida pela UI e depois subiu de estágio: continua escondida (para o dono e para a Bia); mostrada de novo, a Bia vê | `11_hidden_stays_hidden.jpg`, `13_mp_bia_sees_ana_radiant.jpg` |
| 13 | Duas cópias | Ember #80ba468c (3,77) × #ea510fa8 (3,84) lado a lado, progresso independente | `06_compare_duplicates.jpg` |
| 14 | Reconectar | `progress` de todas as cópias idêntico antes/depois (ember 3/XP 100, prism Edge, lantern 6 radiant) | log |
| 15–16 | Reiniciar o servidor | `stop` (todos os chunks salvos) e novo `runServer` no **mesmo** mundo: `progress` dos 5 encaixes da Ana e da cópia da Bia idêntico linha a linha, exceto a **ordem** das fontes listadas → corrigido no commit 6 | log |
| — | Segundo jogador | Bia (Fire) com a própria Ember #d9eb5b43: 15 XP, nível 1, G travada; a Ana continua com 100 XP | `12_mp_bia_independent_progress.jpg` |
| — | Oito encaixes | depois do reinício, 8/8 (3 primárias + Dawn Lantern, Resonance Prism, Kinetic Aegis, Stride Band, Volt Coil); segunda cópia das fixtures recusada `UNIQUE_EQUIPPED`; um golpe deu XP só a Ember e Prism (fonte `damage_dealt`), não a Still Heart nem Dawn Lantern | `14_eight_slots_after_restart.jpg` |
| — | WORLD e SCREEN | SCREEN: todas as telas acima. WORLD (config recarregada no cliente da Bia): menu aberto no mundo, Body & Status com a passiva da relíquia ("Ember Focus [dev] · Ember Edge") e dicas | `15_world_mode_body_status_relic.jpg` |

> **Atualizado na 4.18.1.1 (seção 11):** a seção Relics no WORLD, o tooltip de camadas, o pacote desligado/religado com o
> mundo real e o desempenho foram validados/medidos. O parágrafo abaixo é o registro da 4.18.1.

**Não validado com cliente real (na 4.18.1):** a seção Relics no modo WORLD (o xdotool não entrega clique/roda com o mouse preso
pelo jogo nesta máquina, então não deu para girar o arco até ela; o desenho é o mesmo `RelicsView` das duas cascas);
o tooltip de camadas ao passar o mouse na aba Stats (a linha de camadas e a prévia aparecem, o tooltip não abriu na
captura); pacote forjado de um jogador para a cópia de outro (garantido por construção: o servidor só procura o id
no acervo de quem mandou); desligar/religar o pacote `mastery_dev` com o mundo aberto (coberto só pelo self-test);
`heal_ally`, `quest_completed`, `dimension_entered` e `boss_participation` em jogo (só pelo self-test e `xptest`).

### 8.3 Desempenho

> **Medido na 4.18.1.1** (seção 11.3). Registro original da 4.18.1:

**Não medido.** Não houve medição de MSPT/tempo de tick nesta sessão; nenhum número foi inventado. Por construção: XP
só em eventos (dano, abate, ativação, conquista, missão, dimensão), nada por tick além do que já existia; a avaliação de
escala passa pelo `ScalingCache`; memória por alvo limitada (64 entradas, 1 h); progresso vai pelo `LoadoutSync` já
existente, só ao dono e no máximo um por despacho de evento (só quando alguma cópia mudou); os outros jogadores só
recebem `VisualSync` quando o estágio visual muda. Medir com vários jogadores e 8 relíquias fica como pendência.

### 8.4 Matriz de aceitação

| Requisito | Estado |
|---|---|
| XP por cópia, curvas, nível máximo, patentes opcionais | Implementado · validado (self-test + cliente) |
| Fontes declaradas por definição, só cópias equipadas que as declaram | Implementado · validado (cliente, 8 encaixes) |
| Habilidade por nível/patente/caminho/outra habilidade/condição/composto; recusa na tecla e no pacote | Implementado · validado (tecla em cliente; composto no self-test) |
| Modificação progressiva de propriedades (contínua, por degrau, negativa, por caminho) | Implementado · validado (self-test; valores conferidos no cliente) |
| Especialização: dados, exclusiva por tier, escolha explícita, persistente, reset só admin | Implementado · validado (cliente + reinício) |
| Qualidade intrínseca separada do progresso (sem re-sorteio) | Implementado · validado (rolagem igual antes/depois de nível, caminho, reinício) |
| Escala canônica (dono `RELIC`), sinal, vários atributos, condicional, limites | Implementado · validado (self-test; mudança de atributo no cliente) |
| Snapshot nas ativas, dinâmico nas passivas | Implementado · validado (cliente: buff manteve o valor da ativação) |
| Caminho único de cálculo (servidor, Stats, Growth, Body & Status, comandos) | Implementado · validado (mesmos números no `calc` e na UI) |
| Anti-exploit | Implementado · validado em parte (teto por alvo no cliente; o resto no self-test); limitações na seção 3 |
| Transferência/duplicatas (contratos só leitura) | Implementado (puro) · validado no self-test · economia **planejada** (4.18.2) |
| Evolução visual opcional respeitando visibilidade | Implementado · validado (cliente) · arte **placeholder** |
| UI no menu K (Growth, Stats, Skills, caminhos) | Implementado · validado no SCREEN e (4.18.1.1) no WORLD |
| Fixtures A–F | **Experimental** (`mastery_dev`, `dev_only`) |
| Persistência, migração, pacote desligado | Implementado · validado (reconexão e reinício; pacote desligado no self-test) |
| Multiplayer (dois jogadores, mesma definição) | Validado (cliente) |
| Comandos de desenvolvimento (permissão 2) | Implementado · usados na validação |
| Desempenho | Medido na 4.18.1.1 (seção 11.3) |

## 9. Limitações e próximos passos

- `heal_ally` sem emissor no Core (contrato pronto); números das fixtures são de validação, não balanceamento.
- Buff do `timed_buff` termina no logout/morte/desequipar (estado transitório, sem gravação).
- Visual evolution só com o que o renderer já tem (sem troca de modelo animado por estágio além de filtrar elementos).
- Sem economia de respecialização, transferência, duplicatas como ingrediente, Forge, fusão (4.18.2+).

## 10. Ids persistentes novos

Campo `specializations` do Codec de `RelicInstance`; campos `curve`, `step`, `table`, `xp_multiplier`, `gates`,
`modifiers`, `specializations`, `visual_stages`, `cap_per_hour`, `per_target_cap`, `allow_spawner`, `allow_idle`,
`name` (patente) de `progression`; `requires` das habilidades; `attribute_scaling`, `numeric`, `rounding` dos stats;
chaves de janela `xp_last:`, `xp_win:`, `xp_sum:`, `xp_hwin:`, `xp_hsum:` + fonte na `state` da cópia; tipo de habilidade
`respectcraft:timed_buff`; tag `respectcraft:no_relic_xp`; pacote `respectcraft:mastery_dev` e ids
`respectcraft:dev/mastery/*`. Etapa 4.18.1.1: attachment `respectcraft:relic_xp_guard` (lista de entradas `k`, `xp`,
`t`; chave `<id da cópia>|<fonte>|<uuid do alvo>`), opção `creative_xp` de `respectcraft-relics-server.toml`, pacote de
rede `respectcraft:relic_equipped` (não salvo; protocolo de relíquias `"4"`).


## 11. Etapa 4.18.1.1 — Relic Mastery Final Hardening & Consolidation

Branch `claude/sweet-allen-txyjcm`, criada do head aceito `a40cf3bb` da `ccr-0df4ad63-loyta2` (preservada, como todo o
histórico). Sem feature nova, sem Forge, `mod_version` 0.6.0, sem release. Sessão de 2026-12-11.

### 11.1 Defeitos confirmados e correções

| # | Defeito (confirmado) | Correção |
|---|---|---|
| 1 | Jogador em criativo/espectador ganhava XP de jogo (só o **alvo** em criativo era recusado; espectador só no despacho por evento) | `RelicRules.gameModeEarnsXp` (puro, no self-test) em `RelicService.award` e `awardSource`; recusa `GAME_MODE`; override `creative_xp` (padrão desligado). Validado com golpes reais: sobrevivência +4 XP, criativo +0 (`xptest` → `game_mode`) |
| 2 | Teto por alvo zerava ao relogar, reiniciar, morrer **e ao trocar de encaixe** (chave usava o número do slot; memória transitória) | `RelicTargetMemory` (puro, Codec, limitado a 64, uma hora) no attachment gravado `respectcraft:relic_xp_guard` (copiado na morte), chave pelo id da cópia e pelo dono das partes. Validado: Ember no teto de 40 e Prism no de 30 contra o mesmo zumbi continuaram em 40/130 depois de `stop` + novo servidor |
| 3 | Cada golpe que dava XP reenviava o **acervo inteiro** (`LoadoutSync`): 3,4 KB com oito equipadas e cofre vazio, **13,9 KB** com 36 guardadas (e ~100 KB no limite configurável de 270) | XP só muda cópias equipadas: `flush` agora manda `RelicNetworking.EquippedSync` (só os oito encaixes, estado atual completo, nunca delta) e o cliente troca só a parte equipada (`RelicClientCache.receiveEquipped`). Mudanças de cofre, atributos e ações continuam no `LoadoutSync`. Protocolo de relíquias `"3"` → `"4"` |
| 4 | `SPECIALIZE` com sucesso mandava dois `LoadoutSync` | um só (o de `specialize`) |
| 5 | Teste visual: clique no modo cursor do menu K (Alt esquerdo + clique) nunca chegava ao jogo | **Não era defeito do menu nem da `RelicsView`:** o openbox do ambiente de teste tem o atalho padrão Alt+botão esquerdo = mover janela e engolia o clique (o hover funcionava). `tools/visual-test/openbox-rc.xml` sem esse atalho + `wclick`/`wscroll` em `helpers.sh` |

Ferramenta de diagnóstico nova (permissão 2): `/respectcraft relic netstats [reset|<jogador>]` — contagem/taxa de
`LoadoutSync`, `EquippedSync`, `VisualSync`, `Pulse` desde o reset (`RelicSyncStats`, contadores do servidor) e, com
jogador, o tamanho real em bytes dos pacotes dele (codificados pelo `STREAM_CODEC`).

Self-tests novos: regra de modo de jogo; `RelicTargetMemory` (soma, ida e volta do Codec = relogar/reiniciar, expira em
uma hora, limite de 64, teto aplicado pelo motor); `EquippedSync` em ida e volta (posição dos encaixes, sem sobras);
copia de outro jogador inalcançável por id (`RelicService.stackOf` só procura no acervo de quem mandou: pacote forjado de
especialização/favorita/proteção/equipar com id alheio vira `UNKNOWN`/`NOT_FOUND`, nada muda).

### 11.2 WORLD × SCREEN (clientes reais, Xvfb 1280×720, mundo isolado `run/smoke_worlds/hardening4181_1`)

Diagnóstico: limitação do **ambiente de entrada automatizada** (atalho do gerenciador de janelas), não defeito do
Holographic Menu nem regressão da `RelicsView`. Com o atalho removido, tudo abaixo foi feito **no modo WORLD** com
cliques/rodas reais do modo cursor. Evidências em `docs/evidencias/stage4_18_1_1/`.

| Verificação | Resultado | Evidência |
|---|---|---|
| Clique no modo cursor (criador → roleta → Hub, segundo clique do Continue na mesma janela de Alt) | OK | `01_world_cursor_click_creator_to_roulette.jpg` |
| Seção Relics pelo chip, 8/8 equipadas, cofre 0/36 e 36/36 | OK | `02_world_relics_section.jpg` |
| Aba Growth (nível, patente, barra, próxima patente) | OK | `03_world_growth_tab.jpg` |
| Tooltip de camadas da propriedade (faixa, rolagem %, Rolled, With attributes, Effective, Next level) | OK | `04_world_stat_breakdown_tooltip.jpg` |
| Habilidade travada (cadeado, título apagado) com rolagem da roda | OK | `05_world_locked_ability.jpg` |
| Requisitos de especialização (dica com nível/tier e motivo em vermelho) | OK | `06_world_specialization_requirement.jpg` |
| Escolha de caminho: 1º clique arma ("permanent for this copy"), 2º confirma; servidor grava `drift` | OK | `07_world_specialization_armed_then_chosen.jpg` |
| Layout compacto e texto de progressão no nível máximo (12/12, fontes de XP encurtadas com reticências) | OK, nada vaza da coluna | `08_world_max_level_text_fit.jpg` |
| Favorita + protegida pela UI, depois reconexão | mantidas | `09_world_favorite_protected_after_reconnect.jpg` |
| SCREEN | validado na 4.18.1 (seção 8.2); nada de UI mudou nesta etapa | — |

Observação de uso (não é defeito do mod): em ambientes de trabalho Linux cujo gerenciador de janelas usa Alt+arrastar
(XFCE, openbox padrão, alguns KDE), o clique do modo cursor também é engolido; a tecla do modo cursor é reconfigurável
nos controles (categoria RespectCraft).

### 11.3 Desempenho e sincronização (medidos)

Servidor dedicado de desenvolvimento + dois clientes com renderização por software **na mesma máquina** (CPU
disputada: MSPT tem ruído de ±1 ms entre amostras). MSPT = `/neoforge tps` (média de 100 ticks); memória = heap vivo
depois de `jcmd GC.run`; frequência/bytes = `/respectcraft relic netstats`. Ana e Bia com oito relíquias equipadas cada,
cópias independentes (mesmas definições), Ana com 0 e depois 36 guardadas.

| Cenário | MSPT | Pacotes de relíquia | Bytes por pacote | Heap vivo |
|---|---|---|---|---|
| Ocioso, menus fechados | 3,07–3,89 ms (20 TPS) | 0 em 46–51 s | — | 254 MB |
| Combate real, 2 jogadores, ~1,5 golpe/s cada, 60 s (antes da correção 3) | 3,17–3,40 ms | 98 `LoadoutSync` (0,8/s por jogador), 18 `Pulse` | 3 408 (cofre vazio) / 13 870 (36 guardadas) | 254 → 253 MB |
| Mesmo combate depois da correção 3 (Ana com 36 guardadas) | 4,26–4,59 ms* | **0** `LoadoutSync`, 99 `EquippedSync` | 3 388–3 402 | 233 → 231 MB |
| Menu K aberto na seção Relics, ocioso, 30 s | 4,82 ms* | 0 | — | — |
| Mudança de atributos (re-sorteio de admin) | — | 1 `LoadoutSync` (escala recalculada: 4,068 → 4,264; rolagem intrínseca 3,146 igual) | 13 870 | — |
| `VisualSync` | — | só ao equipar/mudar estágio/rastrear; 0 no combate | 352 | — |

\* Medições depois de reiniciar o servidor com os dois clientes recém-abertos (JIT/carregamento) e mesma CPU que eles; o
ocioso medido logo antes, na mesma sessão, deu 3,07–3,65 ms. Nenhum custo de relíquia aparece acima do ruído; o
servidor ficou em 20 TPS o tempo todo. Heap vivo estável (sem crescimento com o combate). Não houve otimização além da
correção 3 (a única com evidência: tráfego proporcional ao tamanho do cofre a cada golpe).

### 11.4 Persistência e regressão (validado nesta etapa)

| Item | Como | Resultado |
|---|---|---|
| Saves antigos | `RelicSelfTest` (4.17.1 → 4.18.0, save adulterado) + Codec sem `specializations` | OK |
| Identidade independente das cópias | Ana e Bia com as mesmas oito definições, ids diferentes, XP independente | OK |
| Qualidade intrínseca | `surge_damage` intrínseco 3,146 igual em 3 reinícios, mudança de atributos e pacote desligado/religado | OK |
| Progresso e especialização existentes | `progress` de 4 encaixes × 2 jogadores idêntico linha a linha antes/depois de desligar e religar `mastery_dev` (2 reinícios) | OK |
| Pacote desligado | as 4 cópias `dev/mastery/*` ficaram nos encaixes como "definition unknown in this version: relic kept intact"; 27 definições carregadas | OK |
| Reconexão e reinício | 3 reinícios do servidor, 2 reconexões de cliente | OK |
| Relíquias sem progressão | `resonance_prism`, `kinetic_aegis`, `stride_band`, `volt_coil` equipadas o tempo todo | OK |
| Favorita/protegida | ligadas pela UI no WORLD, mantidas depois da reconexão | OK |
| Dono no servidor | self-test (id alheio inalcançável); pacote forjado de um cliente real **não** foi enviado (exigiria cliente modificado) | por construção + self-test |
| Dimension Rifter Phases 1–2.1 e o resto do Core | teste de fumaça completo (Rifter `probe`, censos, regiões) | OK |

### 11.5 Contratos reutilizáveis para a Etapa 4.18.2 (exatos)

Todos puros ou só leitura; nenhum consome nada.

- `RelicRequirement` — `record RelicRequirement(Optional<ResourceLocation> relic, Optional<RelicKind> kind, int minLevel,
  Optional<String> rank, double minQuality, Optional<String> specialization, boolean unprotected)`, `CODEC`;
  `Result test(RelicDefinition, RelicInstance)` e `static Result testAll(List<RelicRequirement>, List<RelicDefinition>,
  List<RelicInstance>)`; `Result` = `OK`, `UNKNOWN_DEFINITION`, `WRONG_RELIC`, `WRONG_KIND`, `LEVEL`, `RANK`, `QUALITY`,
  `SPECIALIZATION`, `PROTECTED` (o primeiro motivo de recusa).
- `RelicTransfer.plan(RelicDefinition targetDef, RelicInstance target, List<Donor> donors, Policy policy)` →
  `Plan(Refusal refusal, int gained, int levelBefore, int levelAfter, long overflow, List<UUID> accepted)`;
  `Donor(RelicDefinition def, RelicInstance instance, boolean equipped)`; `Policy(double ratio /*0..1*/, boolean
  crossDefinition, boolean allowEquipped)`; `Refusal` = `OK`, `NO_TARGET`, `TARGET_UNKNOWN`, `TARGET_NO_PROGRESSION`,
  `TARGET_MAX_LEVEL`, `DONOR_UNKNOWN`, `SAME_COPY`, `DUPLICATE_DONOR`, `DIFFERENT_DEFINITION`, `DONOR_PROTECTED`,
  `DONOR_EQUIPPED`, `NOTHING_TO_TRANSFER`. A **receita** fornece a `Policy` (nenhuma razão universal; ver a direção do
  dono em `docs/RELIC_EVOLUTION_ROADMAP.md` §3).
- `RelicProgression.addXp(RelicProgressionDef, int current, long amount)` (saturado), `level(def, instance)`,
  `xpToReach(progression, level)`, `maxXp(progression)`, `specializations(def, instance)`, `visualStage(def, instance)`.
- `RelicInstance.withXp(int)`, `withSpecializations(List<String>)`, `withState(Map)`, `withInstanceId(UUID)` — mudam só o
  campo pedido (id, sementes, rolagens, origem intactos).
- `RelicUnlocks.status(RelicDefinition, RelicAbilityDef, RelicUnlock.Progress)` → `RelicUnlock.Status`;
  `RelicSpecializationDef.check(RelicProgressionDef, Collection<String> chosen, String path, int level)` → `Check`
  (`OK`, `UNKNOWN`, `ALREADY_CHOSEN`, `TIER_TAKEN`, `LEVEL`, `RANK`, `REQUIRES`, `EXCLUDED`).
- `RelicService.stackOf(RelicLoadout, UUID)` — único caminho de pedido do cliente até uma cópia (só o acervo do
  remetente). A transação da Forge deve achar ingredientes por ele.
- `RelicService.syncOwner` (acervo mudou: consumo/saída) × `RelicService.syncEquipped` (só encaixes).
- `RelicRng` (só `SplittableRandom`) para a semente determinística da prévia: derivar de ids/sementes dos ingredientes +
  id da receita.
- Flags `RelicInstance.FAVORITE`/`PROTECTED` (protegida nunca é ingrediente consumido).

### 11.6 Verificações rodadas nesta etapa

`./gradlew build` OK; `bash .github/scripts/server-smoke-test.sh` OK (`RespectCraft self-test: OK`, inclui
`RelicSelfTest` e `RelicMasterySelfTest` com os testes novos; mundo novo em `run/smoke_worlds/`); `bbsync.py`,
`test_export.py`, `make_sigils.py --check`, `make_icons.py --check`, `test_rigkit.py`, `validate_rig.py --repo`,
`strawberry_finishers.py --check`, `test_scenekit.py`, `make_templates.py --check`, `make_relic_assets.py --check`,
`import_pack.py relic_packs/experimental --check`, `import_kit.py --check`, `rifter/import_assets.py --check`,
`anomalous/make_content.py --check` OK. `check_shaders.py` e o Blockbench web ficam com o CI (sem `glslangValidator`
nem Blockbench nesta máquina). CI do GitHub: ver o PR de consolidação.

### 11.7 Limitações que continuam

- Teto por alvo: só as 64 entradas mais recentes por jogador (seção 3); AFK por corrente de água/carrinho/macro de câmera.
- `heal_ally`, `quest_completed`, `dimension_entered`, `boss_participation` só pelo self-test/`xptest` (sem emissor ou sem
  cenário real nesta etapa).
- Pacote forjado de cliente modificado não testado ao vivo (garantia por construção + self-test).
- MSPT medido em máquina com clientes de software disputando CPU; sem servidor de produção.
- Números das fixtures continuam de validação; reset de especialização continua só admin (provisório).
- Sem Forge, transferência, consumo, receitas (4.18.2 não iniciada).
