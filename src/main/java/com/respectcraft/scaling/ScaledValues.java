package com.respectcraft.scaling;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Valores de todas as propriedades de uma {@link SkillScaling} para um contexto (Etapa 4.16.2). Imutavel. */
public record ScaledValues(Map<ResourceLocation, ScaledValue> values) {
    public static final ScaledValues EMPTY = new ScaledValues(Map.of());

    public ScaledValues {
        values = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public ScaledValue get(ResourceLocation property) { return values.get(property); }

    public boolean has(ResourceLocation property) { return values.containsKey(property); }

    /** Valor efetivo, ou {@code fallback} quando a habilidade nao escala esta propriedade. */
    public double value(ResourceLocation property, double fallback) {
        ScaledValue v = values.get(property);
        return v == null ? fallback : v.value();
    }

    public int intValue(ResourceLocation property, int fallback) {
        ScaledValue v = values.get(property);
        return v == null ? fallback : v.asInt();
    }

    public float floatValue(ResourceLocation property, float fallback) {
        ScaledValue v = values.get(property);
        return v == null ? fallback : v.asFloat();
    }

    /**
     * Valor so quando a condicao da propriedade vale agora; senao {@code fallback}. Use para propriedades com
     * {@code when(...)} (ex.: reducao de dano contra aliados), que fora da condicao nao devem agir.
     */
    public double applied(ResourceLocation property, double fallback) {
        ScaledValue v = values.get(property);
        return v == null || !v.applies() ? fallback : v.value();
    }

    public Collection<ScaledValue> all() { return values.values(); }

    public boolean isEmpty() { return values.isEmpty(); }
}
