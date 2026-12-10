# Attribute Scaling Guide (Etapa 4.16.2; relíquias na 4.18.1)

O **Attribute Scaling Framework** (`com.respectcraft.scaling`) faz os atributos do personagem (Força, Agilidade,
Vigor, Inteligência, Carisma, Sorte — os mesmos da ficha, `CharacterProfile.attribute`) mudarem **qualquer
propriedade** de uma habilidade: dano, cura, resistência, recarga, alcance, número de alvos, chance, duração… Nenhuma
relação atributo → propriedade é fixa no Core: cada habilidade declara as próprias regras. Carisma pode reduzir dano
numa habilidade, dar alvos extras em outra e proteger aliados numa terceira.

## Conceitos

| Classe | O que é |
|---|---|
| `ScalingFormula` | Curva pura `x -> bônus`: `linear`, `offset(pivô, por)` (com sinal: abaixo do pivô fica negativo; 4.18.1), `perPointAbove(pivô, por)`, `power`, `diminishing`, `steps` (limiares), `constant`, ou lambda própria. |
| `ScalingFormulas` | Registro de fórmulas com nome (addons): `register(id, f)` + `ScalingTerm.custom(input, id, mode)`. |
| `ScalingInput` | Um ou mais atributos com peso: `of(CARISMA)`, `weighted(FORCA, 0.6, INTELIGENCIA, 0.4)`. |
| `ScalingTerm` | Entrada → fórmula → bônus `FLAT` (soma) ou `PERCENT` (fração da base), com `when(condição)` opcional. |
| `ScalableProperty` | Uma propriedade: base, termos, `min`/`max`, inteiro (`integer()` + `Rounding`), condição da propriedade (`when`), `EvaluationPolicy`, formato de exibição (`PropertyFormat`). |
| `SkillScaling` | Todas as propriedades de um dono (várias independentes). |
| `ScalingRegistry` | Escalas por dono: `SKILL`, `PASSIVE`, `ACTIVE`, `FINISHER`, `RELIC` (Etapa 4.18.1). |
| `ScalingContext` | Atributos da ficha + condições ativas (flags). Chave do cache. |
| `ScalingConditions` | Flags padrão (`TARGET_ALLY`, `TARGET_PLAYER`, `SELF_BURNING`, `SELF_LOW_HEALTH`), `flagsFor(self, other)` no servidor e `registerProvider` para flags de addons. |
| `ScaledValue(s)` | Resultado: valor efetivo, sem teto, se a condição vale, contribuição de cada termo. |
| `ScalingSnapshot` | Valores fixados na ativação (ativas e finalizações). |
| `ScalingText` | Descrição (menu K, Body & Status, `/respectcraft scaling`) a partir do mesmo resultado. |
| `SkillProperties` | Ids padrão (`damage`, `cooldown`, `max_targets`, `ally_damage_reduction`…) e `effect(i)`. Só nomes. |

**Valor:** `base + Σ FLAT + base × Σ PERCENT` → limitado a `[min, max]` (e sempre a ±`HARD_LIMIT`) → arredondado se
inteiro. `NaN`/infinito de uma fórmula vira bônus 0; fórmula que reavalia a si mesma é cortada em `MAX_DEPTH`.

## Políticas de avaliação

- **`ON_ACTIVATION`** (ativas, finalizações): `ActiveSkillService` e `FinisherTestMechanic` tiram um `ScalingSnapshot`
  ao começar. Mudar atributos no meio da conjuração/cena não muda nada. Por alvo, só as condições mudam:
  `ctx.against(target)`.
- **`DYNAMIC`** (passivas, modificadores de atributo): lidas no uso, sempre pelo `ScalingCache` (chave = dono +
  atributos + flags). Nada é recalculado por tick; os modificadores de atributo só são refeitos quando a ficha muda
  (`SkillService.refreshModifiers`).
- **Sem recursão nem duplicação:** a avaliação lê só a ficha (nunca atributos vanilla já modificados nem outro valor
  escalado). Um dono é avaliado uma vez — a mesma passiva concedida pelos dois espaços elementais não soma duas vezes.
- **Servidor autoritativo:** o gameplay usa só valores calculados no servidor; o cliente usa a mesma função pura sobre
  a ficha sincronizada apenas para **exibir**. O cliente nunca envia valores.

## Integração

| Dono | Como declarar | Quem lê |
|---|---|---|
| Habilidade (`SkillDef`) | `SkillDef.elemental(...).scaling(s)` ou `ScalingRegistry.register(SKILL, id, s)` | `SkillService.effectAmount`: `SkillProperties.effect(i)` substitui o `amount` do efeito `i` (modificadores de atributo, convencionais ou elementais) |
| Passiva (`PassiveDef`) | `PassiveDef.builder(id).scaling(s).scaledStatus(...)` | `ctx.values` nos ganchos de dano (com as flags do par); Body & Status por `scaledStatus` |
| Ativa (`ActiveSkillDef`) | `ActiveSkillDef.builder(id).scaling(s)` | Motor: `COOLDOWN`, `RANGE`, `RADIUS`, `MAX_TARGETS`; o resto no `Handler` por `ctx.scaling()` / `ctx.against(alvo)` |
| Finalização (`FinisherDef`) | `ScalingRegistry.register(FINISHER, id, s)` + `FinisherScalingHooks.register(id, hook)` | O gancho roda só depois de execução `SUCCESS`, com o snapshot do início da cena |

| Relíquia (`RelicStatDef`, Etapa 4.18.1) | JSON: `"attribute_scaling"` no stat (termos, fórmulas por nome, `when`, limites `relative`/`add` obrigatórios); `Relics` registra no dono `RELIC` (id da definição) | `RelicService.Evaluation` → `RelicScaling.of` → `RelicMath.effective` (camada "atributos"); ativas guardam o contexto da ativação (`ActivationSnapshot`, `timed_buff`), passivas leem pelo `ScalingCache` |

### Relíquias (Etapa 4.18.1)

Cada stat de relíquia vira até duas propriedades canônicas: `<relíquia>/<stat>/relative` (PERCENT, aplicada pelo lado
"melhor" do stat: recarga `better: lower` divide) e `<relíquia>/<stat>/add` (FLAT, na direção boa). O `scaling`
`per_point` antigo vira termos `offset` com pivô `CharacterAttribute.BASE` (mesmos números, conferido no
`RelicMasterySelfTest`). Qualquer atributo em qualquer stat, sinal negativo, vários atributos com peso
(`{"vigor": 0.5, "agility": 0.5}`), fórmulas `linear`/`offset`/`per_point_above`/`power`/`diminishing`/`steps`/
`constant`/`registered`, condições `when` (`flag`, `attribute`+`min`, `not`). O valor escalado entra **depois** do
progresso e **antes** de condições/sinergias/limites da relíquia (`RelicMath.Breakdown`); a mesma avaliação alimenta o
servidor, o menu K, o Body & Status e `/respectcraft relic calc`. `/respectcraft scaling registry` lista os donos
`relic:*`.

O menu K (dica do nó em `SkillsView`) e o Body & Status (`CoreStatusProviders`: linha da passiva + provedor
`attribute_scaling`) mostram base, atributos, valor efetivo, teto, limiares (✔ atingido) e condições, e distinguem
ativo, condicional, superado por evolução e indisponível (ativa não equipada).

## Exemplos (Java)

Propriedade percentual com teto, por Carisma:

```java
ScalableProperty reduction = ScalableProperty.builder(SkillProperties.DAMAGE_REDUCTION)
        .format(PropertyFormat.PERCENT).base(0.10).range(0.10, 0.25)
        .term(ScalingTerm.flat(CharacterAttribute.CARISMA, ScalingFormula.perPointAbove(CharacterAttribute.BASE, 0.02)))
        .build();
// Carisma 7 -> "Damage Reduction: 18% (base 10%) · Scales with Charisma · Maximum: 25%"
```

Dano com dois atributos, alvos inteiros por limiar e redução contra aliados numa ativa de addon:

```java
SkillScaling scaling = SkillScaling.builder()
        .property(ScalableProperty.builder(SkillProperties.DAMAGE).base(6).range(3, 12)
                .policy(EvaluationPolicy.ON_ACTIVATION)
                .term(ScalingTerm.flat(CharacterAttribute.FORCA, ScalingFormula.perPointAbove(3, 0.5)))
                .term(ScalingTerm.flat(CharacterAttribute.INTELIGENCIA, ScalingFormula.perPointAbove(3, 0.35)))
                .build())
        .property(ScalableProperty.builder(SkillProperties.MAX_TARGETS).format(PropertyFormat.COUNT)
                .base(3).range(1, 5).integer()
                .term(ScalingTerm.flat(CharacterAttribute.CARISMA, ScalingFormula.steps(5, 1, 8, 2)))
                .build())
        .property(ScalableProperty.builder(SkillProperties.ALLY_DAMAGE_REDUCTION).format(PropertyFormat.PERCENT)
                .base(0.5).range(0.5, 1.0).when(ScalingConditions.ALLY)
                .term(ScalingTerm.flat(CharacterAttribute.CARISMA, ScalingFormula.perPointAbove(3, 0.07)))
                .build())
        .build();

ActiveSkills.register(ActiveSkillDef.builder(MyAddon.id("storm_lash"))
        .element("myaddon:storm").requiredSkill(MyAddon.id("element/storm/storm_lash"))
        .targeting(ActiveSkillDef.Targeting.CONE, 5, 50)
        .scaling(scaling)                       // MAX_TARGETS limita os alvos automaticamente
        .handler((ActiveSkillDef.Handler) (ctx, targets) -> {
            float damage = ctx.scaling().values().floatValue(SkillProperties.DAMAGE, 6F);
            for (LivingEntity t : targets) {
                double ally = ctx.against(t).applied(SkillProperties.ALLY_DAMAGE_REDUCTION, 0);
                t.hurt(ctx.caster().damageSources().playerAttack(ctx.caster()),
                        (float) (damage * PassiveRules.keepAfterReduction(ally)));
            }
        }).build());
```

Fórmula própria, flag própria e propriedade própria:

```java
ResourceLocation SQRT = MyAddon.id("sqrt");
ScalingFormulas.register(SQRT, x -> Math.sqrt(Math.max(0, x)));
ResourceLocation RAINING = MyAddon.id("raining");
ScalingConditions.registerProvider((self, other, out) -> { if (self.level().isRaining()) out.add(RAINING); });

ScalableProperty freeze = ScalableProperty.builder(MyAddon.id("freeze_chance"))      // texto: scaling.property.myaddon.freeze_chance
        .format(PropertyFormat.PERCENT).base(0.05).range(0, 0.4)
        .term(ScalingTerm.custom(ScalingInput.weighted(CharacterAttribute.INTELIGENCIA, 1, CharacterAttribute.SORTE, 0.5),
                SQRT, ScalingTerm.Mode.FLAT))
        .term(ScalingTerm.percent(CharacterAttribute.SORTE, ScalingFormula.constant(0.5))
                .when(ScalingCondition.flag(RAINING)))                                   // texto: scaling.condition.myaddon.raining
        .build();
```

Passiva com escala e linha no Body & Status (mesmos valores do gancho):

```java
PassiveEffects.register(PassiveDef.builder(MyAddon.id("stone_skin"))
        .scaling(SkillScaling.of(reduction))
        .scaledStatus((def, amount, values, source, out) -> out.add(StatusEntry.mitigation(StatusCategory.RESISTANCE,
                "physical", Component.literal("-" + StatusRules.percent(values.value(SkillProperties.DAMAGE_REDUCTION, 0))))
                .source(source).build()))
        .onIncomingDamage(ctx -> ctx.setDamage((float) (ctx.damage()
                * PassiveRules.keepAfterReduction(ctx.values.value(SkillProperties.DAMAGE_REDUCTION, 0)))))
        .build());
```

Valor efetivo em qualquer lugar (servidor) e provedor de status de addon:

```java
ScaledValues v = ScalingRegistry.values(ScalingRegistry.OwnerKind.ACTIVE, MyAddon.id("storm_lash"), ProfileService.get(player));
StatusProviders.register(MyAddon.id("storm_status"), (ctx, out) -> {
    ScaledValues sv = ScalingRegistry.values(ScalingRegistry.OwnerKind.ACTIVE, MyAddon.id("storm_lash"), ctx.profile());
    // ScalingText.describe(scaling, ScalingContext.of(ctx.profile())) dá as linhas prontas.
});
```

Registre tudo no construtor do mod, **nos dois lados** (o cliente descreve com as mesmas definições). Propriedades com
termos devem declarar `min`/`max` (o autoteste confere `ScalingRegistry.validate()`).

## Diagnóstico

- `/respectcraft scaling [player]` — linhas de escala das habilidades compradas (outro jogador: permissão 2).
- `/respectcraft scaling registry` — donos registrados e valores com todos os atributos em 3 (usado no teste de fumaça).
- `/respectcraft selftest` — `ScalingSelfTest` (fórmulas, limites, limiares, condições, cache, snapshot, passivas,
  troca de Element, dois espaços, textos, Lábia).
