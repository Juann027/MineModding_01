# Elemental Skill Trees — Creation & Addon Guide (Stage 4.16)

This guide explains how to add new Elements, elemental Skill Trees, conditional passives, active skills, and exclusive finishers — both inside RespectCraft Core and in external addons.

All registries accept namespaced IDs (`namespace:path`). Register everything in your mod constructor (common side — both client and server must see the same definitions).

---

## 1. Registering an Element

```java
public static final Element STEAM = Elements.register(
        Element.of("myaddon:steam", ElementRarity.RARE, 0xFFE2F1F8));
```

Add English translations in `assets/<ns>/lang/en_us.json`:
- `element.<ns>.<path>`
- `element.<ns>.<path>.desc`

---

## 2. Registering Conditional Passives

Use `PassiveEffects.register(PassiveDef)` for event-driven mechanics (no per-tick overhead).

```java
public static final ResourceLocation STEAM_SHIELD_ID = ResourceLocation.fromNamespaceAndPath("myaddon", "steam_shield");

public static final PassiveDef STEAM_SHIELD = PassiveEffects.register(PassiveDef.builder(STEAM_SHIELD_ID)
        .stacking(PassiveStacking.MULTIPLICATIVE) // HIGHEST | ADDITIVE | MULTIPLICATIVE | OVERRIDE
        .priority(20)
        .maxAmount(0.8)
        .environment(player -> player.isInWaterOrRain()) // optional predicate
        .onIncomingDamage(ctx -> {
            if (ctx.source.is(DamageTypeTags.IS_PROJECTILE)) {
                ctx.setDamage((float) (ctx.damage() * (1.0 - ctx.amount)));
            }
        })
        .build());
```

- `PassiveStacking` controls how two active Elements coexist when Dual Element is unlocked.
- Evolutionary passives use `.replaces(previousSkillDef)` on `SkillDef` so the old passive is automatically suppressed (never applied simultaneously).
- Translation key: `passive.<ns>.<path>`.

---

## 3. Registering an Active Skill

1. (Optional) Register a Calamidade_Awakening VFX in your mod constructor (e.g. via `SkillFx.registerBurst(...)` or `Effects.register(...)` directly — never use `film` or `shake`).
2. Register the `ActiveSkillDef` in `ActiveSkills`:

```java
public static final ResourceLocation STEAM_VENT_ID = ResourceLocation.fromNamespaceAndPath("myaddon", "steam_vent");
public static final ResourceLocation STEAM_VENT_SKILL_ID = ResourceLocation.fromNamespaceAndPath("myaddon", "element/steam/steam_vent");

public static final ActiveSkillDef STEAM_VENT = ActiveSkills.register(ActiveSkillDef.builder(STEAM_VENT_ID)
        .element(STEAM)
        .requiredSkill(STEAM_VENT_SKILL_ID)
        .cooldownTicks(100)            // 5s individual cooldown
        .castTicks(12, 6)              // 12-tick timeline, executes at tick 6
        .interruptOnHurt(false)
        .targeting(ActiveSkillDef.Targeting.RADIUS_AOE, 4.5, 4.5)
        .animation(PlayerAnimations.PUNCH.id()) // optional player animation
        .fx(MY_FX_ID)                  // optional Calamidade FX
        .condition(ActiveSkillDef.Condition.ON_GROUND) // optional condition
        .handler((ctx, targets) -> {
            for (LivingEntity target : targets) {
                target.hurt(ctx.caster().serverLevel().damageSources().playerAttack(ctx.caster()), 5.0F);
            }
        })
        .build());
```

Translation key: `activeskill.<ns>.<path>`.

---

## 4. Registering an Elemental Finisher

Reuse the existing `Finishers.register(FinisherDef)` API and call `.withElement(element)`:

```java
public static final FinisherDef STEAM_FINISH = Finishers.register(
        new FinisherDef(MY_FINISHER_ID, attackerAnim, victimAnim, cameraTrack, MY_FINISHER_SKILL_ID, 3)
                .withElement(STEAM)
                .withFx(myFinisherFxDef));
```

`FinisherTestMechanic` automatically enforces both the equipped Element and the unlocked skill before starting any scene, and respects the player's selected elemental finisher (`ElementLoadout.finisher`).

---

## 5. Building the Elemental Skill Tree

Register each node with `Skills.register(SkillDef.elemental(...))`:

```java
public static final SkillDef ROOT = Skills.register(
        SkillDef.elemental(id("element/steam/vapor_skin"), STEAM, SkillKind.PASSIVE)
                .cost(1).pos(0, 0).iconName("sertao")
                .effect(SkillEffect.passive(STEAM_SHIELD_ID, 0.30))
                .build());

public static final SkillDef EVOLVED = Skills.register(
        SkillDef.elemental(id("element/steam/boiling_cloak"), STEAM, SkillKind.PASSIVE)
                .cost(2).pos(1, -1).iconName("montanha")
                .parent(ROOT)
                .replaces(ROOT) // supersedes ROOT's effects automatically
                .prerequisite(SkillPrerequisite.minLevel(10)) // optional custom prerequisite
                .effect(SkillEffect.passive(STEAM_SHIELD_ID, 0.60))
                .build());

public static final SkillDef ACTIVE = Skills.register(
        SkillDef.elemental(STEAM_VENT_SKILL_ID, STEAM, SkillKind.ACTIVE)
                .cost(2).pos(1, 1).iconName("estadio")
                .parent(ROOT)
                .effect(SkillEffect.activeSkill(STEAM_VENT_ID))
                .build());

public static final SkillDef FINISHER = Skills.register(
        SkillDef.elemental(MY_FINISHER_SKILL_ID, STEAM, SkillKind.FINISHER)
                .cost(3).pos(2, 0).iconName("caveira")
                .parent(EVOLVED).parent(ACTIVE)
                .effect(SkillEffect.finisher(MY_FINISHER_ID))
                .build());
```

Tree layout rules (validated automatically by `Skills.validate()`):
- Every tree with at least one node must have at least one root (`parents` empty).
- Every parent must exist in the same tree and have `parent.x() < child.x()`.
- No two nodes in the same tree may share `(x, y)`.
- Every `replaces` target must exist in the same tree and not be self.
- Translation keys: `skill.<ns>.<path_dots>` and `skill.<ns>.<path_dots>.desc`.
