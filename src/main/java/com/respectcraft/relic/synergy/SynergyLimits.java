package com.respectcraft.relic.synergy;

/**
 * Limites de seguranca do motor (Etapa 4.18.4). Os padroes sao de DESENVOLVIMENTO, documentados e configuraveis no
 * servidor; nao sao balanceamento de producao. Eles valem DEPOIS do empilhamento de cada grupo e de novo no total do
 * alvo, entao nenhuma combinacao de definicoes ultrapassa estes valores (nada de multiplicador sem limite, recarga
 * negativa, velocidade invalida, NaN/infinito).
 *
 * @param maxStatBonus         total da camada de sinergia num stat (fracao, simetrico). O {@code RelicMath} ainda aplica
 *                             o proprio teto e os limites do stat.
 * @param maxAttributeAdd      |soma| de modificadores {@code add} num atributo
 * @param maxAttributeMultiply |soma| de modificadores multiplicativos num atributo (o minimo e sempre -0,9: nunca zera
 *                             nem inverte o atributo)
 * @param maxDefinitions       definicoes no catalogo
 * @param maxEffects           efeitos por definicao
 * @param maxConditionNodes    nos de condicao por definicao
 * @param maxConditionDepth    profundidade da arvore de condicoes
 * @param maxScalingTerms      escalas por efeito
 */
public record SynergyLimits(double maxStatBonus, double maxAttributeAdd, double maxAttributeMultiply, int maxDefinitions,
                            int maxEffects, int maxConditionNodes, int maxConditionDepth, int maxScalingTerms) {
    public static final SynergyLimits DEFAULT = new SynergyLimits(0.5, 20.0, 1.0, 1024, 16, 48, 6, 4);

    /** Piso dos multiplicativos: o atributo nunca cai a zero ou abaixo por sinergia. */
    public static final double MIN_MULTIPLY = -0.9;

    public String problem() {
        if (!(maxStatBonus > 0 && maxStatBonus <= 5)) return "max_stat_bonus must be in (0, 5]";
        if (!(maxAttributeAdd > 0 && maxAttributeAdd <= 1024)) return "max_attribute_add must be in (0, 1024]";
        if (!(maxAttributeMultiply > 0 && maxAttributeMultiply <= 10)) return "max_attribute_multiply must be in (0, 10]";
        if (maxDefinitions < 1 || maxEffects < 1 || maxConditionNodes < 1 || maxConditionDepth < 1 || maxScalingTerms < 0) return "limits must be positive";
        return null;
    }

    public double clampStat(double v) { return Double.isFinite(v) ? Math.max(-maxStatBonus, Math.min(maxStatBonus, v)) : 0; }

    public double clampAttribute(SynergyEffect.Operation op, double v) {
        if (!Double.isFinite(v)) return 0;
        if (op == SynergyEffect.Operation.ADD) return Math.max(-maxAttributeAdd, Math.min(maxAttributeAdd, v));
        return Math.max(MIN_MULTIPLY, Math.min(maxAttributeMultiply, v));
    }
}
