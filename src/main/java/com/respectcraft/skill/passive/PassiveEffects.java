package com.respectcraft.skill.passive;

import com.respectcraft.RespectCraft;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import com.respectcraft.status.StatusCategory;
import com.respectcraft.status.StatusEntry;
import com.respectcraft.status.StatusRules;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;

/**
 * Registro aberto de passivas condicionais e modificadores de mecanica (Etapa 4.16). Addons registram passivas
 * proprias por {@link #register(PassiveDef)} no construtor do mod e as referenciam via
 * {@link com.respectcraft.skill.SkillEffect#passive}.
 */
public final class PassiveEffects {
    private static final Map<ResourceLocation, PassiveDef> REGISTRY = new LinkedHashMap<>();

    public static final ResourceLocation FIRE_RESISTANCE_ID = RespectCraft.id("fire_damage_resistance");
    public static final ResourceLocation FIRE_ABSORPTION_ID = RespectCraft.id("fire_damage_absorption");
    private static final int FIRE_COLOR = com.respectcraft.profile.Elements.FIRE.color();

    /** Passiva inicial de Fire: reduz em {@code amount} (50%) o dano de fontes de fogo aplicaveis. */
    public static final PassiveDef FIRE_RESISTANCE = register(PassiveDef.builder(FIRE_RESISTANCE_ID)
            .stacking(PassiveStacking.MULTIPLICATIVE)
            .priority(10)
            .maxAmount(0.9)
            .status((def, amount, source, out) -> out.add(StatusEntry.mitigation(StatusCategory.RESISTANCE, "fire",
                            Component.literal("-" + StatusRules.percent(PassiveRules.resistanceReduction(amount))))
                    .source(source).color(FIRE_COLOR)
                    .detail(Component.translatable("status.respectcraft.detail.fire_resistance",
                            StatusRules.percent(PassiveRules.resistanceReduction(amount))))
                    .build()))
            .onIncomingDamage(ctx -> {
                if (!ctx.source.is(DamageTypeTags.IS_FIRE)) return;
                if (ctx.source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
                var outcome = PassiveRules.resolveFireDamage(ctx.damage(), ctx.amount, 0.0, false);
                if (outcome.cancelDamage()) ctx.cancel();
                else ctx.setDamage(outcome.finalDamage());
            }).build());

    /**
     * Passiva evolutiva de Fire: substitui Heat Resistance, cancelando dano de fogo aplicavel e convertendo-o em
     * cura (com cadencia controlada em {@link PassiveService} para evitar loops de cura).
     */
    public static final PassiveDef FIRE_ABSORPTION = register(PassiveDef.builder(FIRE_ABSORPTION_ID)
            .stacking(PassiveStacking.HIGHEST)
            .priority(50)
            .maxAmount(1.5)
            .status((def, amount, source, out) -> out.add(StatusEntry.mitigation(StatusCategory.ABSORPTION, "fire",
                            Component.translatable("status.respectcraft.value.absorbs_heals",
                                    StatusRules.percent(PassiveRules.absorptionHealRatio(amount))))
                    .source(source).color(FIRE_COLOR)
                    .detail(Component.translatable("status.respectcraft.detail.fire_absorption",
                            StatusRules.percent(PassiveRules.absorptionHealRatio(amount))))
                    .detail(Component.translatable("status.respectcraft.detail.absorption_cadence",
                            PassiveRules.ABSORPTION_COOLDOWN_TICKS / 20.0))
                    .build()))
            .onIncomingDamage(ctx -> {
                if (!ctx.source.is(DamageTypeTags.IS_FIRE)) return;
                if (ctx.source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
                boolean ready = PassiveService.consumeAbsorptionReady(ctx.player);
                var outcome = PassiveRules.resolveFireDamage(ctx.damage(), 0.0, ctx.amount, ready);
                if (outcome.cancelDamage()) ctx.cancel();
                if (outcome.healAmount() > 0F) ctx.addHeal(outcome.healAmount());
            }).build());

    public static final ResourceLocation EMBER_WARD_ID = RespectCraft.id("ember_ward");

    /**
     * Etapa 4.16.2 (experimental, validacao do Attribute Scaling Framework): enquanto o jogador esta pegando fogo,
     * reduz o dano que nao e de fogo em {@link com.respectcraft.scaling.SkillProperties#DAMAGE_REDUCTION} (escala com
     * Carisma, teto 25%) e, contra dano vindo de um aliado, tambem em
     * {@link com.respectcraft.scaling.SkillProperties#ALLY_DAMAGE_REDUCTION}. Valores em
     * {@link com.respectcraft.skill.FireScaling#EMBER_WARD} (DYNAMIC, memorizados).
     */
    public static final PassiveDef EMBER_WARD = register(PassiveDef.builder(EMBER_WARD_ID)
            .stacking(PassiveStacking.HIGHEST)
            .priority(5)
            .maxAmount(1.0)
            .environment(net.minecraft.world.entity.Entity::isOnFire)
            .condition("status.respectcraft.condition.burning")
            .scaling(com.respectcraft.skill.FireScaling.EMBER_WARD)
            .scaledStatus((def, amount, values, source, out) -> {
                double reduction = values.value(com.respectcraft.scaling.SkillProperties.DAMAGE_REDUCTION, 0.0);
                var ally = values.get(com.respectcraft.scaling.SkillProperties.ALLY_DAMAGE_REDUCTION);
                StatusEntry.Builder row = StatusEntry.mitigation(StatusCategory.RESISTANCE, "all",
                                Component.literal("-" + StatusRules.percent(reduction)))
                        .source(source).color(FIRE_COLOR)
                        .detail(Component.translatable("status.respectcraft.detail.ember_ward", StatusRules.percent(reduction)));
                if (ally != null) row.detail(Component.translatable("status.respectcraft.detail.ember_ward_ally",
                        StatusRules.percent(ally.value())));
                out.add(row.build());
            })
            .onIncomingDamage(ctx -> {
                if (ctx.source.is(DamageTypeTags.IS_FIRE) || ctx.source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
                double keep = PassiveRules.keepAfterReduction(
                        ctx.values.value(com.respectcraft.scaling.SkillProperties.DAMAGE_REDUCTION, 0.0),
                        ctx.values.applied(com.respectcraft.scaling.SkillProperties.ALLY_DAMAGE_REDUCTION, 0.0));
                ctx.setDamage((float) (ctx.damage() * keep));
            }).build());

    private PassiveEffects() {}

    public static synchronized PassiveDef register(PassiveDef def) {
        if (REGISTRY.putIfAbsent(def.id(), def) != null) {
            throw new IllegalStateException("Passiva duplicada: " + def.id());
        }
        return def;
    }

    public static PassiveDef get(ResourceLocation id) { return REGISTRY.get(id); }

    public static Collection<PassiveDef> all() { return Collections.unmodifiableCollection(REGISTRY.values()); }

    public static void bootstrap() {}
}
