package com.respectcraft.status;

import com.respectcraft.RespectCraft;
import com.respectcraft.consumable.ConsumableEffect;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.Element;
import com.respectcraft.profile.ElementSlot;
import com.respectcraft.profile.Elements;
import com.respectcraft.scaling.EvaluationPolicy;
import com.respectcraft.scaling.ScaledValue;
import com.respectcraft.scaling.ScaledValues;
import com.respectcraft.scaling.ScalingContext;
import com.respectcraft.scaling.ScalingRegistry;
import com.respectcraft.scaling.ScalingText;
import com.respectcraft.scaling.SkillProperties;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.skill.SkillEffect;
import com.respectcraft.skill.SkillService;
import com.respectcraft.skill.Skills;
import com.respectcraft.skill.passive.PassiveDef;
import com.respectcraft.skill.passive.PassiveEffects;
import com.respectcraft.skill.passive.PassiveRules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Provedores de status do Core (Etapa 4.16.1). Cada um le um sistema existente, sem conta propria:
 * <ul>
 *   <li>{@code passives}: {@link PassiveRules#activePassives} (as mesmas intensidades que o {@code PassiveService}
 *       usa no dano, respeitando evolucoes, espacos e troca de Element) + {@link PassiveDef#status()};</li>
 *   <li>{@code attribute_modifiers}: {@link SkillService#modifiers} (a lista que {@code refreshModifiers} aplica);</li>
 *   <li>{@code vanilla_attributes}: valores vivos de atributos vanilla de defesa (armadura, queda, queima, explosao)
 *       e coracoes de absorcao do jogador; no cliente, so atributos sincronizados;</li>
 *   <li>{@code mob_effects}: efeitos vanilla ativos (buffs/debuffs com duracao) e as defesas que o vanilla deriva
 *       deles (Fire Resistance, Resistance, Water Breathing, Slow Falling);</li>
 *   <li>{@code consumables}: consumiveis com estagio atrasado ainda por vir.</li>
 * </ul>
 */
final class CoreStatusProviders {
    private static final int GOLD = 0xFFF1D58E;
    private static final int SILVER = 0xFFC3C7CF;
    private static final int RED = 0xFFD9596A;

    private CoreStatusProviders() {}

    static void registerAll() {
        StatusProviders.register(RespectCraft.id("passives"), CoreStatusProviders::passives);
        StatusProviders.register(RespectCraft.id("attribute_modifiers"), CoreStatusProviders::modifiers);
        StatusProviders.register(RespectCraft.id("attribute_scaling"), CoreStatusProviders::scaling);
        StatusProviders.register(RespectCraft.id("vanilla_attributes"), CoreStatusProviders::vanillaAttributes);
        StatusProviders.register(RespectCraft.id("mob_effects"), CoreStatusProviders::mobEffects);
        StatusProviders.register(RespectCraft.id("consumables"), CoreStatusProviders::consumables);
    }

    // ------------------------------------------------------------------ passivas (elementais, convencionais, addons)

    static void passives(StatusContext ctx, List<StatusEntry> out) {
        CharacterProfile profile = ctx.profile();
        if (!profile.born()) return;
        List<SkillDef> effective = Skills.effectiveSkills(profile);
        Map<ResourceLocation, List<SkillDef>> bySkill = new LinkedHashMap<>();
        for (SkillDef skill : effective) {
            for (SkillEffect effect : skill.effects()) {
                effect.passiveId().ifPresent(id -> bySkill.computeIfAbsent(id, k -> new ArrayList<>()).add(skill));
            }
        }
        Map<ResourceLocation, Double> active = PassiveRules.activePassives(profile);
        ScalingContext scalingCtx = ScalingContext.of(profile);
        // Linhas mecanicas (resistencia, absorcao...), com a intensidade efetiva combinada.
        for (var entry : active.entrySet()) {
            PassiveDef def = PassiveEffects.get(entry.getKey());
            if (def == null || (def.status() == null && def.scaledStatus() == null)) continue;
            Component source = source(bySkill.getOrDefault(entry.getKey(), List.of()), profile);
            List<StatusEntry> lines = new ArrayList<>();
            if (def.status() != null) def.status().describe(def, entry.getValue(), source, lines);
            // Etapa 4.16.2: os mesmos valores escalados (cache) que o gancho de dano recebe, sem condicao de alvo.
            if (def.scaledStatus() != null) def.scaledStatus().describe(def, entry.getValue(),
                    ScalingRegistry.values(ScalingRegistry.OwnerKind.PASSIVE, def.id(), scalingCtx), source, lines);
            for (StatusEntry line : lines) out.add(def.conditional() ? conditional(line, def) : line);
        }
        // Uma linha por habilidade passiva efetiva (a "ficha" das passivas): o que ela concede.
        for (SkillDef skill : effective) {
            List<Component> grants = new ArrayList<>();
            boolean conditional = false;
            for (SkillEffect effect : skill.effects()) {
                var id = effect.passiveId().orElse(null);
                if (id == null) continue;
                PassiveDef def = PassiveEffects.get(id);
                String key = def != null ? def.translationKey() : "passive." + id.getNamespace() + "." + id.getPath().replace('/', '.');
                grants.add(Component.translatable("status.respectcraft.detail.grants", Component.translatable(key),
                        StatusRules.percent(active.getOrDefault(id, effect.amount()))));
                if (def != null && def.conditional()) {
                    conditional = true;
                    if (def.conditionKey() != null) grants.add(Component.translatable(def.conditionKey()));
                }
                // Etapa 4.16.2: base, atributos, valor efetivo, teto e condicoes da escala da passiva.
                if (def != null && !def.scaling().isEmpty()) grants.addAll(ScalingText.describe(def.scaling(), scalingCtx));
            }
            if (grants.isEmpty()) continue;
            Element element = skill.isElemental() ? Elements.get(skill.elementId()) : null;
            StatusEntry.Builder row = StatusEntry.builder(StatusCategory.PASSIVE, Component.translatable(skill.translationKey()),
                            Component.translatable(conditional ? "status.respectcraft.value.conditional" : "status.respectcraft.value.active"))
                    .source(source(List.of(skill), profile))
                    .color(element != null ? element.color() : skill.accent())
                    .conditional(conditional);
            grants.forEach(row::detail);
            SkillDef evolvedFrom = evolvedFrom(skill, profile);
            if (evolvedFrom != null) row.detail(Component.translatable("status.respectcraft.detail.replaces",
                    Component.translatable(evolvedFrom.translationKey())));
            out.add(row.build());
        }
    }

    private static SkillDef evolvedFrom(SkillDef skill, CharacterProfile profile) {
        for (ResourceLocation id : skill.replaces()) {
            SkillDef old = Skills.get(id);
            if (old != null && profile.hasSkill(id.toString())) return old;
        }
        return null;
    }

    private static StatusEntry conditional(StatusEntry line, PassiveDef def) {
        List<Component> details = new ArrayList<>(line.details());
        if (def.conditionKey() != null) details.add(Component.translatable(def.conditionKey()));
        return new StatusEntry(line.category(), line.group(), line.label(), line.value(), line.source(), line.color(),
                line.ticksLeft(), line.harmful(), true, details);
    }

    /** "Habilidade · Element (Primario)" para arvores elementais, "Habilidade · Aba" para convencionais. */
    static Component source(List<SkillDef> skills, CharacterProfile profile) {
        if (skills.isEmpty()) return Component.empty();
        SkillDef skill = skills.get(0);
        Component name = Component.translatable(skill.translationKey());
        MutableComponent text;
        if (skill.isElemental()) {
            Element element = Elements.get(skill.elementId());
            Component elementName = element == null ? Component.literal(skill.elementId())
                    : Component.translatable(element.translationKey());
            ElementSlot slot = profile.elemental().slotOf(skill.id().toString());
            text = slot == null ? Component.translatable("status.respectcraft.source.element", name, elementName)
                    : Component.translatable("status.respectcraft.source.element_slot", name, elementName,
                    Component.translatable(slot.translationKey()));
        } else if (skill.branch() != null) {
            text = Component.translatable("status.respectcraft.source.branch", name,
                    Component.translatable("skillbranch.respectcraft." + skill.branch().id()));
        } else {
            text = name.copy();
        }
        if (skills.size() > 1) text = Component.translatable("status.respectcraft.source.more", text, skills.size() - 1);
        return text;
    }

    // ------------------------------------------------------------------ escala por atributos (Etapa 4.16.2)

    /**
     * Uma linha por habilidade comprada cuja propria escala, ativa ou finalizacao escala com atributos (passivas
     * aparecem na propria linha, em {@link #passives}). Valores pela mesma avaliacao do gameplay
     * ({@link ScalingRegistry#values}); distingue ativa (valor efetivo), condicional, superada por evolucao e
     * indisponivel (ativa nao equipada).
     */
    static void scaling(StatusContext ctx, List<StatusEntry> out) {
        CharacterProfile profile = ctx.profile();
        if (!profile.born()) return;
        ScalingContext scalingCtx = ScalingContext.of(profile);
        for (String id : profile.allSkills()) {
            SkillDef skill = Skills.get(id);
            if (skill == null) continue;
            for (ScalingRegistry.Owner owner : ScalingRegistry.linkedTo(skill)) {
                if (owner.kind() == ScalingRegistry.OwnerKind.PASSIVE) continue;
                SkillDef replacedBy = Skills.replacedBy(skill, profile);
                boolean unavailable = owner.kind() == ScalingRegistry.OwnerKind.ACTIVE
                        && !profile.elemental().equipped().contains(skill.id().toString());
                ScaledValues values = ScalingRegistry.values(owner.kind(), owner.id(), scalingCtx);
                boolean conditional = false;
                for (ScaledValue v : values.all()) if (!v.applies() || v.hasInactiveConditional()) conditional = true;
                Component value;
                if (replacedBy != null) value = Component.translatable("status.respectcraft.value.superseded");
                else if (unavailable) value = Component.translatable("status.respectcraft.value.unavailable");
                else value = firstValue(values);
                Element element = skill.isElemental() ? Elements.get(skill.elementId()) : null;
                StatusEntry.Builder row = StatusEntry.builder(StatusCategory.MODIFIER, Component.translatable(skill.translationKey()), value)
                        .source(source(List.of(skill), profile))
                        .color(replacedBy != null || unavailable ? SILVER : element != null ? element.color() : skill.accent())
                        .conditional(conditional && replacedBy == null && !unavailable);
                if (replacedBy != null) row.detail(Component.translatable("status.respectcraft.detail.superseded_by",
                        Component.translatable(replacedBy.translationKey())));
                if (unavailable) row.detail(Component.translatable("status.respectcraft.detail.not_equipped"));
                ScalingText.describe(owner.scaling(), scalingCtx).forEach(row::detail);
                boolean onActivation = owner.scaling().all().stream().anyMatch(p -> p.policy() == EvaluationPolicy.ON_ACTIVATION);
                row.detail(Component.translatable(onActivation ? "status.respectcraft.detail.on_activation"
                        : "status.respectcraft.detail.dynamic"));
                out.add(row.build());
            }
        }
    }

    private static Component firstValue(ScaledValues values) {
        for (ScaledValue v : values.all()) {
            if (v.applies()) return Component.translatable("scaling.respectcraft.value", SkillProperties.label(v.property().id()), v.formatted());
        }
        return Component.empty();
    }

    // ------------------------------------------------------------------ modificadores de atributo da ficha

    static void modifiers(StatusContext ctx, List<StatusEntry> out) {
        record Sum(double[] add, double[] mult, List<Component> details) {}
        Map<ResourceLocation, Sum> sums = new LinkedHashMap<>();
        for (SkillService.Modifier m : SkillService.modifiers(ctx.profile())) {
            Sum sum = sums.computeIfAbsent(m.attribute(), k -> new Sum(new double[1], new double[1], new ArrayList<>()));
            boolean add = m.operation() == AttributeModifier.Operation.ADD_VALUE;
            if (add) sum.add()[0] += m.amount();
            else sum.mult()[0] += m.amount();
            String amount = add ? StatusRules.signed(m.amount()) : StatusRules.signed(m.amount() * 100.0) + "%";
            sum.details().add(Component.translatable("status.respectcraft.detail.modifier", amount, sourceOf(m.source())));
        }
        for (var entry : sums.entrySet()) {
            double add = entry.getValue().add()[0], mult = entry.getValue().mult()[0];
            if (add == 0 && mult == 0) continue;
            List<String> parts = new ArrayList<>();
            if (add != 0) parts.add(StatusRules.signed(add));
            if (mult != 0) parts.add(StatusRules.signed(mult * 100.0) + "%");
            Attribute attribute = BuiltInRegistries.ATTRIBUTE.get(entry.getKey());
            Component label = attribute == null ? Component.literal(entry.getKey().toString())
                    : Component.translatable(attribute.getDescriptionId());
            List<Component> details = entry.getValue().details();
            boolean harmful = add < 0 || mult < 0;
            StatusEntry.Builder row = StatusEntry.builder(StatusCategory.MODIFIER, label, Component.literal(String.join(" ", parts)))
                    .source(details.size() == 1 ? sourceOf(singleSource(ctx, entry.getKey()))
                            : Component.translatable("status.respectcraft.source.count", details.size()))
                    .color(harmful ? RED : GOLD)
                    .harmful(harmful);
            details.forEach(row::detail);
            out.add(row.build());
        }
    }

    private static Object singleSource(StatusContext ctx, ResourceLocation attribute) {
        for (SkillService.Modifier m : SkillService.modifiers(ctx.profile())) if (m.attribute().equals(attribute)) return m.source();
        return null;
    }

    private static Component sourceOf(Object source) {
        if (source instanceof CharacterAttribute attribute) {
            return Component.translatable("status.respectcraft.source.attribute",
                    Component.translatable("attribute.respectcraft." + attribute.id()));
        }
        if (source instanceof SkillDef skill) return Component.translatable(skill.translationKey());
        return Component.empty();
    }

    // ------------------------------------------------------------------ atributos vanilla de defesa (valores vivos)

    static void vanillaAttributes(StatusContext ctx, List<StatusEntry> out) {
        LivingEntity entity = ctx.entity();
        if (entity == null) return;
        Component equipment = Component.translatable("status.respectcraft.source.equipment");
        double armor = value(ctx, Attributes.ARMOR, 0), toughness = value(ctx, Attributes.ARMOR_TOUGHNESS, 0);
        if (armor > 0 || toughness > 0) {
            out.add(StatusEntry.mitigation(StatusCategory.RESISTANCE, "physical",
                            Component.translatable("status.respectcraft.value.armor", number(armor), number(toughness)))
                    .source(equipment).color(SILVER)
                    .detail(Component.translatable("status.respectcraft.detail.armor")).build());
        }
        double fall = value(ctx, Attributes.FALL_DAMAGE_MULTIPLIER, 1);
        if (fall <= 0) {
            out.add(StatusEntry.mitigation(StatusCategory.IMMUNITY, "fall", Component.translatable("status.respectcraft.value.immune"))
                    .source(equipment).color(SILVER).build());
        } else if (fall != 1) {
            out.add(StatusEntry.mitigation(StatusCategory.RESISTANCE, "fall",
                            Component.literal((fall < 1 ? "-" : "+") + StatusRules.percent(Math.abs(1 - fall))))
                    .source(equipment).color(fall < 1 ? SILVER : RED).harmful(fall > 1).build());
        }
        double safe = value(ctx, Attributes.SAFE_FALL_DISTANCE, 3);
        if (safe != 3) {
            out.add(StatusEntry.mitigation(StatusCategory.RESISTANCE, "fall",
                            Component.translatable("status.respectcraft.value.safe_fall", number(safe)))
                    .source(equipment).color(safe > 3 ? SILVER : RED).harmful(safe < 3).build());
        }
        double burning = value(ctx, Attributes.BURNING_TIME, 1);
        if (burning != 1) {
            out.add(StatusEntry.mitigation(StatusCategory.RESISTANCE, "fire",
                            Component.translatable("status.respectcraft.value.burn_time",
                                    (burning < 1 ? "-" : "+") + StatusRules.percent(Math.abs(1 - burning))))
                    .source(equipment).color(burning < 1 ? SILVER : RED).harmful(burning > 1).build());
        }
        double blast = value(ctx, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 0);
        if (blast > 0) {
            out.add(StatusEntry.mitigation(StatusCategory.RESISTANCE, "explosion",
                            Component.translatable("status.respectcraft.value.knockback", "-" + StatusRules.percent(blast)))
                    .source(equipment).color(SILVER).build());
        }
        if (entity.getAbsorptionAmount() > 0) {
            out.add(StatusEntry.builder(StatusCategory.DEFENSE, Component.translatable("status.respectcraft.label.absorption_hearts"),
                            Component.literal("+" + number(entity.getAbsorptionAmount()) + " ❤"))
                    .color(GOLD).detail(Component.translatable("status.respectcraft.detail.absorption_hearts")).build());
        }
        if (entity instanceof Player player && player.getAbilities().invulnerable) {
            out.add(StatusEntry.mitigation(StatusCategory.IMMUNITY, StatusRules.ALL, Component.translatable("status.respectcraft.value.immune"))
                    .source(Component.translatable("status.respectcraft.source.game_mode")).color(SILVER).build());
        }
    }

    /** Valor vivo do atributo; NaN-safe: no cliente, atributo nao sincronizado vale o padrao (nunca um numero falso). */
    private static double value(StatusContext ctx, Holder<Attribute> attribute, double fallback) {
        if (ctx.clientSide() && !attribute.value().isClientSyncable()) return fallback;
        AttributeInstance instance = ctx.entity().getAttribute(attribute);
        return instance == null ? fallback : instance.getValue();
    }

    private static String number(double value) {
        double rounded = Math.round(value * 10.0) / 10.0;
        return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
    }

    // ------------------------------------------------------------------ efeitos vanilla (temporarios)

    static void mobEffects(StatusContext ctx, List<StatusEntry> out) {
        LivingEntity entity = ctx.entity();
        if (entity == null) return;
        for (MobEffectInstance instance : entity.getActiveEffects()) {
            Holder<MobEffect> holder = instance.getEffect();
            MobEffect effect = holder.value();
            MutableComponent name = effect.getDisplayName().copy();
            int amplifier = instance.getAmplifier();
            if (amplifier >= 1 && amplifier <= 9) name.append(" ").append(Component.translatable("enchantment.level." + (amplifier + 1)));
            int ticks = instance.isInfiniteDuration() ? StatusEntry.INFINITE : instance.getDuration();
            boolean harmful = effect.getCategory() == MobEffectCategory.HARMFUL;
            int color = effect.getColor() | 0xFF000000;
            out.add(StatusEntry.builder(StatusCategory.TEMPORARY, name, Component.literal(StatusRules.duration(ticks)))
                    .source(Component.translatable(harmful ? "status.respectcraft.source.debuff" : "status.respectcraft.source.buff"))
                    .color(color).ticks(ticks).harmful(harmful).build());
            // Defesas que o vanilla deriva do efeito (mesmas regras do LivingEntity).
            if (instance.is(MobEffects.FIRE_RESISTANCE)) {
                out.add(derived(StatusCategory.IMMUNITY, "fire", Component.translatable("status.respectcraft.value.immune"), name, color, ticks));
            } else if (instance.is(MobEffects.DAMAGE_RESISTANCE)) {
                out.add(derived(StatusCategory.RESISTANCE, StatusRules.ALL,
                        Component.literal("-" + StatusRules.percent(StatusRules.vanillaResistanceReduction(amplifier))), name, color, ticks));
            } else if (instance.is(MobEffects.WATER_BREATHING)) {
                out.add(derived(StatusCategory.IMMUNITY, "drowning", Component.translatable("status.respectcraft.value.immune"), name, color, ticks));
            } else if (instance.is(MobEffects.SLOW_FALLING)) {
                out.add(derived(StatusCategory.IMMUNITY, "fall", Component.translatable("status.respectcraft.value.immune"), name, color, ticks));
            }
        }
    }

    private static StatusEntry derived(StatusCategory category, String group, Component value, Component source, int color, int ticks) {
        return StatusEntry.mitigation(category, group, value).source(source).color(color).ticks(ticks).build();
    }

    // ------------------------------------------------------------------ consumiveis com estagio atrasado

    static void consumables(StatusContext ctx, List<StatusEntry> out) {
        for (StatusContext.Pending pending : ctx.pending()) {
            ConsumableEffect def = pending.effect();
            if (pending.secondsLeft() <= 0 || def.delayedEffects().isEmpty() && def.delaySeconds() <= 0) continue;
            boolean harmful = false;
            StatusEntry.Builder row = StatusEntry.builder(StatusCategory.TEMPORARY, Component.translatable("item.respectcraft." + def.id()),
                    Component.literal(StatusRules.duration(pending.secondsLeft() * 20)));
            row.detail(Component.translatable("status.respectcraft.detail.consumable_later"));
            for (ConsumableEffect.Spec spec : def.delayedEffects()) {
                harmful |= spec.effect().value().getCategory() == MobEffectCategory.HARMFUL;
                row.detail(spec.effect().value().getDisplayName());
            }
            out.add(row.source(Component.translatable("status.respectcraft.source.consumable")).ticks(pending.secondsLeft() * 20)
                    .harmful(harmful).color(harmful ? RED : GOLD).build());
        }
    }
}
