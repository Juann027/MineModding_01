package com.respectcraft.relic;

import com.respectcraft.profile.CharacterAttribute;
import java.util.Map;
import java.util.Set;

/**
 * Valor efetivo de um stat de uma copia (Etapa 4.14; Etapa 4.18.1), em camadas separadas para a interface e as dicas:
 * <ol>
 *   <li><b>intrinseco</b> — a rolagem gravada na copia (nunca sorteada de novo);</li>
 *   <li><b>progresso</b> — {@code per_level} do stat + modificadores de nivel/patente/especializacao
 *       ({@link RelicProgression#statProgress}, limitado a {@code [-0,9; +5]} relativo);</li>
 *   <li><b>escala do jogador</b> — escala canonica pelos atributos da ficha ({@link RelicScaling}, dono {@code RELIC});</li>
 *   <li><b>condicional</b> — bonus de condicoes da reliquia ({@code conditional});</li>
 *   <li><b>sinergia</b> — outras reliquias equipadas;</li>
 *   <li><b>limite</b> — {@code floor}/{@code ceiling} do stat e arredondamento dos inteiros.</li>
 * </ol>
 * Puro. Toda melhoria e na direcao boa: para stats "menor e melhor" o fator divide ({@code v / (1 + k)}), entao recarga e
 * custo nunca chegam a zero ou ficam negativos. A qualidade intrinseca continua importando em qualquer nivel: as camadas
 * relativas multiplicam a rolagem (uma copia melhor continua melhor no mesmo nivel), e as aditivas somam igual nas duas.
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
                            double total, boolean clamped) {
        /** Valor depois de cada camada (a interface mostra estes; o Breakdown guarda os deltas). */
        public double afterProgression() { return intrinsic + progression; }
        public double afterScaling() { return afterProgression() + scaling; }
        public double afterConditional() { return afterScaling() + conditional; }
        public double afterSynergy() { return afterConditional() + synergy; }
    }

    /**
     * Formato da Etapa 4.14 (sem definicao): progresso so pelo {@code per_level}, escala pelas regras canonicas do stat
     * avaliadas na hora. Mesmo resultado numerico de antes.
     */
    public static Breakdown effective(RelicStatDef stat, double intrinsic, int level, Map<CharacterAttribute, Integer> attributes,
                                      double conditionalBonus, double synergyBonus) {
        RelicProgression.StatProgress prog = new RelicProgression.StatProgress(
                Math.max(RelicProgression.MIN_RELATIVE, Math.min(RelicProgression.MAX_RELATIVE, stat.perLevel() * Math.max(0, level - 1))), 0);
        RelicScaling.Scaled scaled = RelicScaling.direct(stat, RelicScaling.context(attributes, Set.of()));
        return effective(stat, intrinsic, prog, scaled, conditionalBonus, synergyBonus);
    }

    /** Valor efetivo com as camadas ja resolvidas (servidor: {@code RelicService.Evaluation}). */
    public static Breakdown effective(RelicStatDef stat, double intrinsic, RelicProgression.StatProgress progress, RelicScaling.Scaled scaled,
                                      double conditionalBonus, double synergyBonus) {
        double v0 = intrinsic;
        double v1 = toward(stat, improve(stat, v0, progress.relative()), progress.add());
        double v2 = toward(stat, improve(stat, v1, scaled.relative()), scaled.add());
        double v3 = improve(stat, v2, Math.max(-0.9, Math.min(MAX_CONDITIONAL, conditionalBonus)));
        double v4 = improve(stat, v3, Math.max(0, Math.min(MAX_SYNERGY, synergyBonus)));
        if (!Double.isFinite(v4)) v4 = intrinsic;
        double total = stat.clampEffective(v4);
        boolean integer = stat.numeric() == RelicStatDef.Numeric.INTEGER;
        if (integer) total = stat.clampEffective(stat.rounding().apply(total));
        boolean clamped = Math.abs(total - v4) > 1e-9 && !(integer && Math.abs(total - v4) < 1.0 && stat.clampEffective(v4) == v4);
        return new Breakdown(v0, v1 - v0, v2 - v1, v3 - v2, v4 - v3, total, clamped);
    }

    /** Aplica uma melhoria relativa {@code k} na direcao boa (k negativo piora). */
    public static double improve(RelicStatDef stat, double value, double k) {
        if (k == 0) return value;
        if (stat.direction() == RelicStatDef.Direction.HIGHER_BETTER) return value * (1 + k);
        return k >= 0 ? value / (1 + k) : value * (1 - k);
    }

    /** Soma {@code add} na direcao boa (em "menor e melhor" melhorar = diminuir). */
    public static double toward(RelicStatDef stat, double value, double add) {
        if (add == 0) return value;
        return stat.direction() == RelicStatDef.Direction.HIGHER_BETTER ? value + add : value - add;
    }
}
