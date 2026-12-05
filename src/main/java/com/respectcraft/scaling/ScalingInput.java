package com.respectcraft.scaling;

import com.respectcraft.profile.CharacterAttribute;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Entrada de um termo de escala (Etapa 4.16.2): um ou mais atributos do personagem, cada um com peso.
 * {@code x = soma(peso * atributo)}. Varios atributos no mesmo termo = uma curva sobre a mistura; varios termos na
 * mesma propriedade = bonus independentes somados.
 */
public record ScalingInput(Map<CharacterAttribute, Double> weights) {
    public ScalingInput {
        if (weights == null || weights.isEmpty()) throw new IllegalArgumentException("ScalingInput sem atributos");
        Map<CharacterAttribute, Double> copy = new EnumMap<>(CharacterAttribute.class);
        for (var e : weights.entrySet()) {
            double w = e.getValue() == null ? 0.0 : e.getValue();
            if (!Double.isFinite(w)) throw new IllegalArgumentException("Peso invalido para " + e.getKey());
            copy.put(e.getKey(), w);
        }
        weights = java.util.Collections.unmodifiableMap(copy);
    }

    public static ScalingInput of(CharacterAttribute attribute) { return new ScalingInput(Map.of(attribute, 1.0)); }

    /** Pares (atributo, peso): {@code weighted(FORCA, 0.6, INTELIGENCIA, 0.4)}. */
    public static ScalingInput weighted(Object... attributeWeightPairs) {
        if (attributeWeightPairs.length % 2 != 0) throw new IllegalArgumentException("weighted: pares (atributo, peso)");
        Map<CharacterAttribute, Double> map = new LinkedHashMap<>();
        for (int i = 0; i < attributeWeightPairs.length; i += 2) {
            map.put((CharacterAttribute) attributeWeightPairs[i], ((Number) attributeWeightPairs[i + 1]).doubleValue());
        }
        return new ScalingInput(map);
    }

    public double value(ScalingContext ctx) {
        double x = 0.0;
        for (var e : weights.entrySet()) x += e.getValue() * ctx.attribute(e.getKey());
        return x;
    }

    public Set<CharacterAttribute> attributes() { return weights.keySet(); }
}
