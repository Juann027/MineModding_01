package com.respectcraft.scaling;

import java.util.Collection;
import net.minecraft.resources.ResourceLocation;

/**
 * Valores fixados na ativacao ({@link EvaluationPolicy#ON_ACTIVATION}, Etapa 4.16.2): os atributos sao lidos uma vez
 * quando a ativa/finalizacao comeca; depois so as condicoes do alvo mudam ({@link #against}), sobre os mesmos
 * atributos. Assim nada muda no meio da conjuracao e nenhum bonus e aplicado duas vezes.
 */
public record ScalingSnapshot(String owner, SkillScaling scaling, ScalingContext context) {
    public static final ScalingSnapshot NONE = new ScalingSnapshot("none", SkillScaling.NONE, ScalingContext.EMPTY);

    /** Valores sem condicao de alvo. */
    public ScaledValues values() { return ScalingCache.values(owner, scaling, context); }

    /** Valores com as condicoes de um alvo (ex.: {@link ScalingConditions#TARGET_ALLY}) sobre os atributos da ativacao. */
    public ScaledValues against(Collection<ResourceLocation> targetFlags) {
        if (targetFlags == null || targetFlags.isEmpty()) return values();
        return ScalingCache.values(owner, scaling, context.with(targetFlags));
    }

    public double value(ResourceLocation property, double fallback) { return values().value(property, fallback); }

    public int intValue(ResourceLocation property, int fallback) { return values().intValue(property, fallback); }
}
