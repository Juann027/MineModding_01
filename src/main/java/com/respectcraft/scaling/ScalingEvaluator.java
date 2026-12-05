package com.respectcraft.scaling;

import com.respectcraft.RespectCraft;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/**
 * Avaliacao pura de uma {@link ScalableProperty} (Etapa 4.16.2). Mesma funcao no servidor (gameplay) e no cliente
 * (descricao). Protecoes:
 * <ul>
 *   <li>resultado de formula {@code NaN}/infinito vira bonus 0 (aviso unico no log);</li>
 *   <li>valor final limitado a {@code [min, max]} e sempre a {@code [-HARD_LIMIT, HARD_LIMIT]} (nunca sem limite);</li>
 *   <li>formula que chama o avaliador de novo (recursao) acima de {@link #MAX_DEPTH} recebe so a base.</li>
 * </ul>
 */
public final class ScalingEvaluator {
    public static final int MAX_DEPTH = 4;
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);
    private static final Set<ResourceLocation> WARNED = ConcurrentHashMap.newKeySet();

    private ScalingEvaluator() {}

    public static ScaledValue evaluate(ScalableProperty p, ScalingContext ctx) {
        int[] depth = DEPTH.get();
        if (depth[0] >= MAX_DEPTH) {
            if (WARNED.add(p.id())) RespectCraft.LOGGER.warn("Escala recursiva bloqueada em {}", p.id());
            return new ScaledValue(p, clamp(p, p.base()), p.base(), false, List.of());
        }
        depth[0]++;
        try {
            return compute(p, ctx);
        } finally {
            depth[0]--;
        }
    }

    private static ScaledValue compute(ScalableProperty p, ScalingContext ctx) {
        boolean applies = p.condition() == null || p.condition().test(ctx);
        List<ScaledValue.Contribution> contributions = new ArrayList<>(p.terms().size());
        double flat = 0.0, percent = 0.0;
        for (ScalingTerm term : p.terms()) {
            boolean active = applies && (term.condition() == null || term.condition().test(ctx));
            double raw = 0.0;
            ScalingFormula formula = term.resolvedFormula();
            if (formula != null) {
                raw = formula.apply(term.input().value(ctx));
                if (!Double.isFinite(raw)) {
                    if (WARNED.add(p.id())) RespectCraft.LOGGER.warn("Formula de escala devolveu {} em {}", raw, p.id());
                    raw = 0.0;
                }
            }
            double delta = term.mode() == ScalingTerm.Mode.PERCENT ? p.base() * raw : raw;
            if (!Double.isFinite(delta)) delta = 0.0;
            contributions.add(new ScaledValue.Contribution(term, delta, active));
            if (!active) continue;
            if (term.mode() == ScalingTerm.Mode.PERCENT) percent += raw;
            else flat += raw;
        }
        double uncapped = p.base() + flat + p.base() * percent;
        if (!Double.isFinite(uncapped)) uncapped = p.base();
        uncapped = Math.max(-ScalableProperty.HARD_LIMIT, Math.min(ScalableProperty.HARD_LIMIT, uncapped));
        return new ScaledValue(p, clamp(p, uncapped), uncapped, applies, contributions);
    }

    /** Aplica min/max, limite absoluto e o arredondamento dos inteiros. */
    public static double clamp(ScalableProperty p, double v) {
        double out = v;
        if (p.hasMin()) out = Math.max(p.min(), out);
        if (p.hasMax()) out = Math.min(p.max(), out);
        out = Math.max(-ScalableProperty.HARD_LIMIT, Math.min(ScalableProperty.HARD_LIMIT, out));
        if (p.integer()) {
            // Tolerancia: 2.9999999 conta como 3 no FLOOR (somas de fracoes).
            out = switch (p.rounding()) {
                case FLOOR -> Math.floor(out + 1e-9);
                case CEIL -> Math.ceil(out - 1e-9);
                case ROUND -> Math.rint(out);
            };
            // O arredondamento nunca pode furar os limites declarados.
            if (p.hasMax() && out > p.max()) out = Math.floor(p.max() + 1e-9);
            if (p.hasMin() && out < p.min()) out = Math.ceil(p.min() - 1e-9);
        }
        return out;
    }
}
