# Attribute Scaling Guide (Stage 4.16.2; relics in 4.18.1)

The **Attribute Scaling Framework** (`com.respectcraft.scaling`) lets the character's attributes (Strength, Agility,
Vigor, Intelligence, Charisma, Luck — the same ones on the character sheet, `CharacterProfile.attribute`) change **any
property** of an ability: damage, healing, resistance, cooldown, range, number of targets, chance, duration… No
attribute → property relation is fixed in the Core: each ability declares its own rules. Charisma can reduce damage
in one ability, grant extra targets in another and protect allies in a third.

## Concepts

| Class | What it is |
|---|---|
| `ScalingFormula` | Pure curve `x -> bonus`: `linear`, `offset(pivot, per)` (signed: below the pivot it goes negative; 4.18.1), `perPointAbove(pivot, per)`, `power`, `diminishing`, `steps` (thresholds), `constant`, or a custom lambda. |
| `ScalingFormulas` | Registry of named formulas (addons): `register(id, f)` + `ScalingTerm.custom(input, id, mode)`. |
| `ScalingInput` | One or more weighted attributes: `of(CARISMA)`, `weighted(FORCA, 0.6, INTELIGENCIA, 0.4)`. |
| `ScalingTerm` | Input → formula → `FLAT` bonus (added) or `PERCENT` bonus (fraction of the base), with an optional `when(condition)`. |
| `ScalableProperty` | One property: base, terms, `min`/`max`, integer (`integer()` + `Rounding`), property condition (`when`), `EvaluationPolicy`, display format (`PropertyFormat`). |
| `SkillScaling` | All properties of one owner (several independent ones). |
| `ScalingRegistry` | Scalings per owner: `SKILL`, `PASSIVE`, `ACTIVE`, `FINISHER`, `RELIC` (Stage 4.18.1). |
| `ScalingContext` | Character sheet attributes + active conditions (flags). Cache key. |
| `ScalingConditions` | Standard flags (`TARGET_ALLY`, `TARGET_PLAYER`, `SELF_BURNING`, `SELF_LOW_HEALTH`), `flagsFor(self, other)` on the server and `registerProvider` for addon flags. |
| `ScaledValue(s)` | Result: effective value, uncapped value, whether the condition holds, contribution of each term. |
| `ScalingSnapshot` | Values fixed at activation (active skills and finishers). |
| `ScalingText` | Description (K menu, Body & Status, `/respectcraft scaling`) built from the same result. |
| `SkillProperties` | Standard ids (`damage`, `cooldown`, `max_targets`, `ally_damage_reduction`…) and `effect(i)`. Names only. |

**Value:** `base + Σ FLAT + base × Σ PERCENT` → clamped to `[min, max]` (and always to ±`HARD_LIMIT`) → rounded if
integer. `NaN`/infinity from a formula becomes a 0 bonus; a formula that re-evaluates itself is cut off at `MAX_DEPTH`.

## Evaluation policies

- **`ON_ACTIVATION`** (active skills, finishers): `ActiveSkillService` and `FinisherTestMechanic` take a
  `ScalingSnapshot` when they start. Changing attributes in the middle of the cast/scene changes nothing. Per target,
  only the conditions change: `ctx.against(target)`.
- **`DYNAMIC`** (passives, attribute modifiers): read on use, always through the `ScalingCache` (key = owner +
  attributes + flags). Nothing is recalculated per tick; attribute modifiers are only rebuilt when the character sheet
  changes (`SkillService.refreshModifiers`).
- **No recursion or duplication:** evaluation reads only the character sheet (never vanilla attributes that are already
  modified, nor another scaled value). An owner is evaluated once — the same passive granted by both elemental slots
  does not stack twice.
- **Server-authoritative:** gameplay uses only values calculated on the server; the client uses the same pure function
  on the synced character sheet only to **display**. The client never sends values.

## Integration

| Owner | How to declare | Who reads it |
|---|---|---|
| Skill (`SkillDef`) | `SkillDef.elemental(...).scaling(s)` or `ScalingRegistry.register(SKILL, id, s)` | `SkillService.effectAmount`: `SkillProperties.effect(i)` replaces the `amount` of effect `i` (attribute modifiers, conventional or elemental) |
| Passive (`PassiveDef`) | `PassiveDef.builder(id).scaling(s).scaledStatus(...)` | `ctx.values` in the damage hooks (with the pair's flags); Body & Status via `scaledStatus` |
| Active (`ActiveSkillDef`) | `ActiveSkillDef.builder(id).scaling(s)` | Engine: `COOLDOWN`, `RANGE`, `RADIUS`, `MAX_TARGETS`; the rest in the `Handler` via `ctx.scaling()` / `ctx.against(target)` |
| Finisher (`FinisherDef`) | `ScalingRegistry.register(FINISHER, id, s)` + `FinisherScalingHooks.register(id, hook)` | The hook runs only after a `SUCCESS` execution, with the snapshot from the start of the scene |

| Relic (`RelicStatDef`, Stage 4.18.1) | JSON: `"attribute_scaling"` in the stat (terms, named formulas, `when`, required `relative`/`add` limits); `Relics` registers it under the `RELIC` owner (definition id) | `RelicService.Evaluation` → `RelicScaling.of` → `RelicMath.effective` ("attributes" layer); active skills keep the activation context (`ActivationSnapshot`, `timed_buff`), passives read through the `ScalingCache` |

### Relics (Stage 4.18.1)

Each relic stat becomes up to two canonical properties: `<relic>/<stat>/relative` (PERCENT, applied on the stat's
"better" side: cooldown `better: lower` divides) and `<relic>/<stat>/add` (FLAT, in the good direction). The old
`per_point` `scaling` becomes `offset` terms with pivot `CharacterAttribute.BASE` (same numbers, checked in
`RelicMasterySelfTest`). Any attribute on any stat, negative sign, several weighted attributes
(`{"vigor": 0.5, "agility": 0.5}`), formulas `linear`/`offset`/`per_point_above`/`power`/`diminishing`/`steps`/
`constant`/`registered`, `when` conditions (`flag`, `attribute`+`min`, `not`). The scaled value comes in **after**
progression and **before** the relic's conditions/synergies/limits (`RelicMath.Breakdown`); the same evaluation feeds
the server, the K menu, Body & Status and `/respectcraft relic calc`. `/respectcraft scaling registry` lists the
`relic:*` owners.

The K menu (node tooltip in `SkillsView`) and Body & Status (`CoreStatusProviders`: the passive's line + the
`attribute_scaling` provider) show base, attributes, effective value, cap, thresholds (✔ reached) and conditions, and
distinguish active, conditional, superseded by evolution and unavailable (active skill not equipped).

## Examples (Java)

Percentage property with a cap, by Charisma:

```java
ScalableProperty reduction = ScalableProperty.builder(SkillProperties.DAMAGE_REDUCTION)
        .format(PropertyFormat.PERCENT).base(0.10).range(0.10, 0.25)
        .term(ScalingTerm.flat(CharacterAttribute.CARISMA, ScalingFormula.perPointAbove(CharacterAttribute.BASE, 0.02)))
        .build();
// Charisma 7 -> "Damage Reduction: 18% (base 10%) · Scales with Charisma · Maximum: 25%"
```

Damage from two attributes, integer targets by threshold and reduction against allies in an addon active skill:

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
        .scaling(scaling)                       // MAX_TARGETS caps the targets automatically
        .handler((ActiveSkillDef.Handler) (ctx, targets) -> {
            float damage = ctx.scaling().values().floatValue(SkillProperties.DAMAGE, 6F);
            for (LivingEntity t : targets) {
                double ally = ctx.against(t).applied(SkillProperties.ALLY_DAMAGE_REDUCTION, 0);
                t.hurt(ctx.caster().damageSources().playerAttack(ctx.caster()),
                        (float) (damage * PassiveRules.keepAfterReduction(ally)));
            }
        }).build());
```

Custom formula, custom flag and custom property:

```java
ResourceLocation SQRT = MyAddon.id("sqrt");
ScalingFormulas.register(SQRT, x -> Math.sqrt(Math.max(0, x)));
ResourceLocation RAINING = MyAddon.id("raining");
ScalingConditions.registerProvider((self, other, out) -> { if (self.level().isRaining()) out.add(RAINING); });

ScalableProperty freeze = ScalableProperty.builder(MyAddon.id("freeze_chance"))      // text: scaling.property.myaddon.freeze_chance
        .format(PropertyFormat.PERCENT).base(0.05).range(0, 0.4)
        .term(ScalingTerm.custom(ScalingInput.weighted(CharacterAttribute.INTELIGENCIA, 1, CharacterAttribute.SORTE, 0.5),
                SQRT, ScalingTerm.Mode.FLAT))
        .term(ScalingTerm.percent(CharacterAttribute.SORTE, ScalingFormula.constant(0.5))
                .when(ScalingCondition.flag(RAINING)))                                   // text: scaling.condition.myaddon.raining
        .build();
```

Scaled passive with a line in Body & Status (same values as the hook):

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

Effective value anywhere (server) and an addon status provider:

```java
ScaledValues v = ScalingRegistry.values(ScalingRegistry.OwnerKind.ACTIVE, MyAddon.id("storm_lash"), ProfileService.get(player));
StatusProviders.register(MyAddon.id("storm_status"), (ctx, out) -> {
    ScaledValues sv = ScalingRegistry.values(ScalingRegistry.OwnerKind.ACTIVE, MyAddon.id("storm_lash"), ctx.profile());
    // ScalingText.describe(scaling, ScalingContext.of(ctx.profile())) gives the ready-made lines.
});
```

Register everything in the mod constructor, **on both sides** (the client describes with the same definitions).
Properties with terms must declare `min`/`max` (the self-test checks `ScalingRegistry.validate()`).

## Diagnostics

- `/respectcraft scaling [player]` — scaling lines of the purchased skills (another player: permission 2).
- `/respectcraft scaling registry` — registered owners and values with every attribute at 3 (used in the smoke test).
- `/respectcraft selftest` — `ScalingSelfTest` (formulas, limits, thresholds, conditions, cache, snapshot, passives,
  Element swap, two slots, texts, migration of the removed Lábia skill).
