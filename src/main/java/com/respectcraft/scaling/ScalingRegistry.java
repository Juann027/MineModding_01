package com.respectcraft.scaling;

import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.skill.SkillEffect;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Registro aberto de escalas por dono (Etapa 4.16.2): habilidade ({@code SkillDef}), passiva ({@code PassiveDef}),
 * ativa ({@code ActiveSkillDef}), finalizacao ({@code FinisherDef}) ou reliquia ({@code RelicDefinition}, Etapa 4.18.1). Os builders do Core registram por
 * {@code .scaling(...)}; addons podem chamar {@link #register} direto (no construtor do mod, nos dois lados: o
 * cliente descreve os valores com as mesmas definicoes).
 *
 * <p>Um dono tem uma escala so: uma passiva concedida pelos dois espacos elementais e avaliada uma vez (sem bonus
 * duplicado).
 */
public final class ScalingRegistry {
    /**
     * Tipo do dono (ids de tipos diferentes podem coincidir). {@code RELIC} (Etapa 4.18.1): um tipo de reliquia
     * ({@code RelicDefinition}); as propriedades sao as camadas de escala de cada stat ({@code relic.RelicScaling}).
     */
    public enum OwnerKind { SKILL, PASSIVE, ACTIVE, FINISHER, RELIC }

    /** Um dono com escala. */
    public record Owner(OwnerKind kind, ResourceLocation id, SkillScaling scaling) {
        public String key() { return ScalingRegistry.key(kind, id); }
    }

    private static final Map<String, Owner> REGISTRY = new LinkedHashMap<>();

    private ScalingRegistry() {}

    static String key(OwnerKind kind, ResourceLocation id) { return kind.name().toLowerCase(java.util.Locale.ROOT) + ":" + id; }

    public static synchronized SkillScaling register(OwnerKind kind, ResourceLocation id, SkillScaling scaling) {
        if (scaling == null || scaling.isEmpty()) return SkillScaling.NONE;
        Owner owner = new Owner(kind, id, scaling);
        if (REGISTRY.putIfAbsent(owner.key(), owner) != null) {
            throw new IllegalStateException("Escala duplicada para " + owner.key());
        }
        return scaling;
    }

    public static synchronized SkillScaling get(OwnerKind kind, ResourceLocation id) {
        if (id == null) return SkillScaling.NONE;
        Owner owner = REGISTRY.get(key(kind, id));
        return owner == null ? SkillScaling.NONE : owner.scaling();
    }

    public static synchronized List<Owner> all() { return Collections.unmodifiableList(new ArrayList<>(REGISTRY.values())); }

    /** Valores efetivos (cache) do dono para a ficha, sem condicoes. */
    public static ScaledValues values(OwnerKind kind, ResourceLocation id, CharacterProfile profile) {
        return values(kind, id, ScalingContext.of(profile));
    }

    public static ScaledValues values(OwnerKind kind, ResourceLocation id, ScalingContext ctx) {
        SkillScaling scaling = get(kind, id);
        return scaling.isEmpty() ? ScaledValues.EMPTY : ScalingCache.values(key(kind, id), scaling, ctx);
    }

    /** Snapshot de ativacao ({@link EvaluationPolicy#ON_ACTIVATION}). */
    public static ScalingSnapshot snapshot(OwnerKind kind, ResourceLocation id, ScalingContext ctx) {
        SkillScaling scaling = get(kind, id);
        return scaling.isEmpty() ? ScalingSnapshot.NONE : new ScalingSnapshot(key(kind, id), scaling, ctx);
    }

    /**
     * Donos com escala ligados a um no de arvore: a propria habilidade, as passivas e a ativa que ela concede e a
     * finalizacao que ela libera. Usado pelas descricoes (menu K, Body & Status).
     */
    public static List<Owner> linkedTo(SkillDef def) {
        List<Owner> out = new ArrayList<>();
        addIf(out, OwnerKind.SKILL, def.id());
        for (SkillEffect effect : def.effects()) {
            effect.passiveId().ifPresent(id -> addIf(out, OwnerKind.PASSIVE, id));
            effect.activeSkillId().ifPresent(id -> addIf(out, OwnerKind.ACTIVE, id));
            effect.finisherId().ifPresent(id -> addIf(out, OwnerKind.FINISHER, id));
        }
        return out;
    }

    private static void addIf(List<Owner> out, OwnerKind kind, ResourceLocation id) {
        SkillScaling scaling = get(kind, id);
        if (!scaling.isEmpty()) out.add(new Owner(kind, id, scaling));
    }

    /** Problemas de todas as escalas registradas (autoteste). */
    public static List<String> validate() {
        List<String> problems = new ArrayList<>();
        for (Owner owner : all()) problems.addAll(owner.scaling().validate(owner.key()));
        return problems;
    }
}
