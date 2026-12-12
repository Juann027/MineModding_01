package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Como varias contribuicoes para o MESMO alvo e grupo se combinam (Etapa 4.18.4). Etapas, sempre nesta ordem:
 * <ol>
 *   <li>valores nao finitos sao descartados;</li>
 *   <li>politica ({@link Policy}) sobre os valores ordenados do maior para o menor;</li>
 *   <li>teto suave: acima de {@code softAt} o excesso vale {@code softFactor} (0..1);</li>
 *   <li>limites rigidos {@code [min, max]}.</li>
 * </ol>
 * Funcao pura e deterministica (a ordem de entrada nao importa). Valores provisorios de desenvolvimento: nenhum numero
 * daqui e balanceamento de producao.
 *
 * @param policy     politica
 * @param falloff    fator do retorno decrescente ({@code diminishing}): 1o valor inteiro, 2o * f, 3o * f^2...
 * @param softAt     inicio do teto suave ({@code NaN} = sem teto suave)
 * @param softFactor quanto do excesso acima de {@code softAt} conta
 * @param min        limite rigido inferior
 * @param max        limite rigido superior
 */
public record StackingRule(Policy policy, double falloff, double softAt, double softFactor, double min, double max) {
    public enum Policy {
        /** Soma. */
        ADDITIVE,
        /** Probabilidades/reducoes independentes: {@code 1 - prod(1 - v)} (cada v limitado a [-1; 0,95]). */
        MULTIPLICATIVE,
        /** So o maior valor (grupo de efeito unico entre fontes). */
        HIGHEST,
        /** Soma com retorno decrescente: {@code v1 + v2*f + v3*f^2 ...}. */
        DIMINISHING;

        public String id() { return name().toLowerCase(Locale.ROOT); }

        public static Policy byId(String id) {
            for (Policy p : values()) if (p.id().equals(id)) return p;
            return null;
        }
    }

    /** Padrao conservador: soma, sem teto suave, limites amplos (o limite global do alvo ainda vale). */
    public static final StackingRule DEFAULT = new StackingRule(Policy.ADDITIVE, 0.5, Double.NaN, 0.5, -1e9, 1e9);

    public static StackingRule of(Policy policy) { return new StackingRule(policy, 0.5, Double.NaN, 0.5, -1e9, 1e9); }

    public StackingRule withSoftCap(double at, double factor) { return new StackingRule(policy, falloff, at, factor, min, max); }
    public StackingRule withBounds(double lo, double hi) { return new StackingRule(policy, falloff, softAt, softFactor, lo, hi); }
    public StackingRule withFalloff(double f) { return new StackingRule(policy, f, softAt, softFactor, min, max); }

    public String problem() {
        if (policy == null) return "stacking: unknown policy";
        if (!(falloff >= 0 && falloff <= 1)) return "stacking.falloff must be in [0,1]";
        if (!Double.isNaN(softAt) && !Double.isFinite(softAt)) return "stacking.soft_cap.at must be finite";
        if (!(softFactor >= 0 && softFactor <= 1)) return "stacking.soft_cap.factor must be in [0,1]";
        if (!Double.isFinite(min) || !Double.isFinite(max) || min > max) return "stacking: need finite min <= max";
        if (!Double.isNaN(softAt) && (softAt < min || softAt > max)) return "stacking.soft_cap.at must be within [min, max]";
        return null;
    }

    /** Combina; lista vazia (ou so nao finitos) = 0. */
    public double combine(List<Double> values) {
        List<Double> v = new ArrayList<>(values.size());
        for (Double d : values) if (d != null && Double.isFinite(d)) v.add(d);
        if (v.isEmpty()) return 0;
        v.sort((a, b) -> Double.compare(b, a));
        double total = switch (policy) {
            case ADDITIVE -> {
                double s = 0;
                for (double d : v) s += d;
                yield s;
            }
            case HIGHEST -> v.get(0);
            case MULTIPLICATIVE -> {
                double keep = 1;
                for (double d : v) keep *= 1 - Math.max(-1, Math.min(0.95, d));
                yield 1 - keep;
            }
            case DIMINISHING -> {
                double s = 0, f = 1;
                for (double d : v) {
                    s += d * f;
                    f *= falloff;
                }
                yield s;
            }
        };
        if (!Double.isNaN(softAt) && total > softAt) total = softAt + (total - softAt) * softFactor;
        if (!Double.isFinite(total)) return 0;
        return Math.max(min, Math.min(max, total));
    }
}
