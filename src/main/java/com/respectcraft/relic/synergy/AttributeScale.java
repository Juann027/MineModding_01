package com.respectcraft.relic.synergy;

/**
 * Escala linear de um efeito de sinergia por um atributo da ficha (Etapa 4.18.4): soma {@code perPoint} por ponto acima
 * (ou abaixo) de {@code from}. E deliberadamente simples; o valor final sempre passa pelos limites do efeito e do alvo.
 * Escala de STATS de reliquia continua no Attribute Scaling Framework canonico (o efeito {@code stat} so soma uma
 * camada de sinergia sobre o valor ja escalado).
 */
public record AttributeScale(String attribute, double perPoint, int from) {
    public double apply(SynergySnapshot s) {
        int v = s.attribute(attribute, from);
        return perPoint * (v - from);
    }

    public String problem() {
        if (attribute == null || attribute.isBlank()) return "scaling: attribute required";
        if (!Double.isFinite(perPoint)) return "scaling: per_point must be finite";
        return null;
    }
}
