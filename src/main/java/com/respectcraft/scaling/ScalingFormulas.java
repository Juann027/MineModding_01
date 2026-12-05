package com.respectcraft.scaling;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Registro de formulas com nome (Etapa 4.16.2), para addons que querem uma curva propria reutilizavel e referenciada
 * por id ({@link ScalingTerm#custom}). Registre no construtor do mod, nos dois lados (o cliente usa a mesma formula
 * para descrever o valor efetivo). Formula desconhecida na avaliacao = bonus 0 (com um aviso no log).
 */
public final class ScalingFormulas {
    private static final Map<ResourceLocation, ScalingFormula> REGISTRY = new LinkedHashMap<>();

    private ScalingFormulas() {}

    public static synchronized ScalingFormula register(ResourceLocation id, ScalingFormula formula) {
        if (REGISTRY.putIfAbsent(id, formula) != null) throw new IllegalStateException("Formula de escala duplicada: " + id);
        return formula;
    }

    public static synchronized ScalingFormula get(ResourceLocation id) { return REGISTRY.get(id); }

    public static synchronized Map<ResourceLocation, ScalingFormula> all() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(REGISTRY));
    }
}
