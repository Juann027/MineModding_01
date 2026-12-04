package com.respectcraft.scaling;

import java.util.List;

/**
 * Resultado de uma propriedade (Etapa 4.16.2). O mesmo objeto alimenta o gameplay (servidor) e a descricao
 * (menu K, Body & Status): nao existe conta so da interface.
 *
 * @param property      a propriedade
 * @param value         valor efetivo (limitado e arredondado)
 * @param uncapped      valor antes de min/max (diagnostico e "Maximum reached")
 * @param applies       a condicao da propriedade vale (sem condicao = sempre)
 * @param contributions bonus de cada termo, na ordem dos termos
 */
public record ScaledValue(ScalableProperty property, double value, double uncapped, boolean applies,
                          List<Contribution> contributions) {
    /** Bonus de um termo: {@code delta} ja em unidades do valor (PERCENT ja multiplicado pela base). */
    public record Contribution(ScalingTerm term, double delta, boolean active) {}

    public ScaledValue {
        contributions = List.copyOf(contributions);
    }

    public double base() { return property.base(); }
    public double asDouble() { return value; }
    public float asFloat() { return (float) value; }
    public int asInt() { return (int) Math.round(value); }
    public boolean cappedAtMax() { return property.hasMax() && uncapped > property.max(); }
    public boolean flooredAtMin() { return property.hasMin() && uncapped < property.min(); }
    /** Algum termo sob condicao ficou de fora agora. */
    public boolean hasInactiveConditional() {
        for (Contribution c : contributions) if (!c.active() && c.term().condition() != null) return true;
        return false;
    }
    public String formatted() { return property.format().format(value); }
}
