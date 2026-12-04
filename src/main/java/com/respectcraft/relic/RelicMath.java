package com.respectcraft.relic;

import com.respectcraft.profile.CharacterAttribute;
import java.util.Map;

/**
 * Valor efetivo de um stat de uma copia (Etapa 4.14), em camadas separadas para a interface e as dicas:
 * intrinseco (rolagem) -> progresso (nivel) -> escala de atributo (ficha do personagem) -> condicional (habilidade)
 * -> sinergia (outras reliquias equipadas) -> limite de seguranca. Puro. Toda melhoria e na direcao boa: para stats
 * "menor e melhor" o fator divide ({@code v / (1 + k)}), entao recarga e custo nunca chegam a zero ou ficam negativos.
 */
public final class RelicMath {
    /** Limite do total da escala de atributos (multiplicativa) e das sinergias. */
    public static final double MIN_SCALING = -0.5, MAX_SCALING = 2.0, MAX_SYNERGY = 0.5, MAX_CONDITIONAL = 2.0;

    private RelicMath() {}

    /**
     * Camadas do valor. Os deltas sao a diferenca que cada camada trouxe (com sinal); {@code total} ja com limite e,
     * para inteiros, arredondado.
     */
    public record Breakdown(double intrinsic, double progression, double scaling, double conditional, double synergy,
                            double total, boolean clamped) {}

    public static Breakdown effective(RelicStatDef stat, double intrinsic, int level, Map<CharacterAttribute, Integer> attributes,
                                      double conditionalBonus, double synergyBonus) {
        double v0 = intrinsic;
        double v1 = improve(stat, v0, stat.perLevel() * Math.max(0, level - 1));
        double mul = 0, add = 0;
        for (RelicStatDef.Scaling s : stat.scaling()) {
            int points = attributes.getOrDefault(s.attribute(), CharacterAttribute.BASE) - CharacterAttribute.BASE;
            if (s.mode() == RelicStatDef.ScalingMode.MULTIPLY) mul += s.perPoint() * points;
            else add += s.perPoint() * points;
        }
        mul = Math.max(MIN_SCALING, Math.min(MAX_SCALING, mul));
        double v2 = improve(stat, v1, mul);
        v2 = stat.direction() == RelicStatDef.Direction.HIGHER_BETTER ? v2 + add : v2 - add;
        double v3 = improve(stat, v2, Math.max(-0.9, Math.min(MAX_CONDITIONAL, conditionalBonus)));
        double v4 = improve(stat, v3, Math.max(0, Math.min(MAX_SYNERGY, synergyBonus)));
        double total = stat.clampEffective(v4);
        if (stat.numeric() == RelicStatDef.Numeric.INTEGER) total = stat.clampEffective(Math.round(total));
        boolean clamped = Math.abs(total - v4) > 1e-9 && !(stat.numeric() == RelicStatDef.Numeric.INTEGER && Math.abs(total - v4) < 0.5);
        return new Breakdown(v0, v1 - v0, v2 - v1, v3 - v2, v4 - v3, total, clamped);
    }

    /** Aplica uma melhoria relativa {@code k} na direcao boa (k negativo piora). */
    public static double improve(RelicStatDef stat, double value, double k) {
        if (k == 0) return value;
        if (stat.direction() == RelicStatDef.Direction.HIGHER_BETTER) return value * (1 + k);
        return k >= 0 ? value / (1 + k) : value * (1 - k);
    }
}
