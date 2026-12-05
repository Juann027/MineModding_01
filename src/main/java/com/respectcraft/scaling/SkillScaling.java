package com.respectcraft.scaling;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * As propriedades escalaveis de uma habilidade, passiva, ativa ou finalizacao (Etapa 4.16.2): varias propriedades
 * independentes por dono, cada uma com os proprios termos. Imutavel; registre em {@link ScalingRegistry} (os
 * builders de {@code SkillDef}, {@code PassiveDef} e {@code ActiveSkillDef} fazem isso por {@code .scaling(...)}).
 */
public record SkillScaling(Map<ResourceLocation, ScalableProperty> properties) {
    public static final SkillScaling NONE = new SkillScaling(Map.of());

    public SkillScaling {
        properties = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(properties));
    }

    public static Builder builder() { return new Builder(); }

    public static SkillScaling of(ScalableProperty... properties) {
        Builder b = builder();
        for (ScalableProperty p : properties) b.property(p);
        return b.build();
    }

    public ScalableProperty get(ResourceLocation id) { return properties.get(id); }

    public Collection<ScalableProperty> all() { return properties.values(); }

    public boolean isEmpty() { return properties.isEmpty(); }

    /** Avaliacao direta (sem cache). Prefira {@link ScalingRegistry#values} / {@link ScalingCache}. */
    public ScaledValues evaluate(ScalingContext ctx) {
        Map<ResourceLocation, ScaledValue> out = new LinkedHashMap<>();
        for (ScalableProperty p : properties.values()) out.put(p.id(), ScalingEvaluator.evaluate(p, ctx));
        return new ScaledValues(out);
    }

    /** Problemas de definicao (vazio = ok). Conferido pelo autoteste para tudo que esta registrado. */
    public List<String> validate(String owner) {
        List<String> problems = new ArrayList<>();
        for (ScalableProperty p : properties.values()) {
            if (p.integer() && p.format() == PropertyFormat.PERCENT) problems.add(owner + "/" + p.id() + ": inteiro com formato de porcentagem");
            for (ScalingTerm t : p.terms()) {
                if (t.formula() == null && ScalingFormulas.get(t.formulaId()) == null) {
                    problems.add(owner + "/" + p.id() + ": formula desconhecida " + t.formulaId());
                }
            }
            if (!p.terms().isEmpty() && !p.hasMax() && !p.hasMin()) {
                // Sem limites o valor ainda e contido por HARD_LIMIT, mas propriedades de gameplay devem declarar teto.
                problems.add(owner + "/" + p.id() + ": propriedade escalada sem min/max");
            }
        }
        return problems;
    }

    public static final class Builder {
        private final Map<ResourceLocation, ScalableProperty> properties = new LinkedHashMap<>();

        private Builder() {}

        public Builder property(ScalableProperty property) {
            if (properties.putIfAbsent(property.id(), property) != null) {
                throw new IllegalArgumentException("Propriedade repetida: " + property.id());
            }
            return this;
        }

        public SkillScaling build() { return new SkillScaling(properties); }
    }
}
