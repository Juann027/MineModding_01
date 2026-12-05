package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Politica de copias equipadas do mesmo tipo (Etapa 4.14). Ter duplicatas guardadas e sempre permitido; equipar mais de
 * uma depende daqui. Padrao conservador: {@link Policy#UNIQUE} (uma copia equipada por tipo).
 *
 * <p>Agregacao de um stat entre as copias equipadas ({@link #aggregate}): para stats "menor e melhor" (recarga, custo)
 * toda politica usa a MELHOR copia (somar recargas nao faz sentido). Para "maior e melhor": {@code additive} soma,
 * {@code multiplicative} combina como reducoes/chances independentes ({@code 1 - prod(1 - v)}, para fracoes),
 * {@code diminishing} soma com retorno decrescente ({@code melhor + v2*f + v3*f^2}), {@code best_only}/{@code unique}
 * usam a melhor; {@code custom} deixa o handler da habilidade decidir (padrao: a melhor). O resultado SEMPRE passa pelo
 * limite de seguranca do stat ({@link RelicStatDef#clampEffective}): nada de dano/cura sem limite nem invulnerabilidade.
 *
 * @param policy         politica
 * @param maxCopies      maximo de copias equipadas ao mesmo tempo (1 para unique)
 * @param exclusiveGroup grupo exclusivo: reliquias do mesmo grupo nao podem ser equipadas juntas
 * @param falloff        fator do retorno decrescente (0..1)
 */
public record RelicStacking(Policy policy, int maxCopies, Optional<String> exclusiveGroup, double falloff) {
    public enum Policy {
        UNIQUE, ADDITIVE, MULTIPLICATIVE, BEST_ONLY, DIMINISHING, CUSTOM;
        public static final Codec<Policy> CODEC = Codec.STRING.comapFlatMap(s -> {
            for (Policy p : values()) if (p.name().equalsIgnoreCase(s)) return DataResult.success(p);
            return DataResult.error(() -> "unknown stacking policy '" + s + "'");
        }, p -> p.name().toLowerCase(Locale.ROOT));
    }

    public static final RelicStacking DEFAULT = new RelicStacking(Policy.UNIQUE, 1, Optional.empty(), 0.5);

    public static final Codec<RelicStacking> CODEC = RecordCodecBuilder.<RelicStacking>create(i -> i.group(
            Policy.CODEC.optionalFieldOf("policy", Policy.UNIQUE).forGetter(RelicStacking::policy),
            Codec.INT.optionalFieldOf("max_copies", 1).forGetter(RelicStacking::maxCopies),
            Codec.STRING.optionalFieldOf("exclusive_group").forGetter(RelicStacking::exclusiveGroup),
            Codec.DOUBLE.optionalFieldOf("falloff", 0.5).forGetter(RelicStacking::falloff)
    ).apply(i, RelicStacking::new)).validate(s -> s.problem() == null ? DataResult.success(s) : DataResult.error(s::problem));

    public String problem() {
        if (maxCopies < 1 || maxCopies > RelicRules.EQUIP_SLOTS) return "stacking.max_copies must be in [1, " + RelicRules.EQUIP_SLOTS + "] (primary at most " + RelicRules.PRIMARY_SLOTS + ", secondary at most " + RelicRules.SECONDARY_SLOTS + ")";
        if (policy == Policy.UNIQUE && maxCopies != 1) return "stacking: policy unique needs max_copies 1";
        if (falloff < 0 || falloff > 1) return "stacking.falloff must be in [0,1]";
        return null;
    }

    /** Quantas copias deste tipo podem ficar equipadas juntas. */
    public int allowedCopies() { return policy == Policy.UNIQUE ? 1 : maxCopies; }

    /** Valor combinado de um stat entre as copias equipadas (ja com o limite de seguranca). Lista vazia = NaN. */
    public double aggregate(RelicStatDef stat, List<Double> values) {
        if (values.isEmpty()) return Double.NaN;
        List<Double> sorted = new ArrayList<>(values);
        // melhor primeiro
        sorted.sort((a, b) -> stat.direction() == RelicStatDef.Direction.HIGHER_BETTER ? Double.compare(b, a) : Double.compare(a, b));
        double best = sorted.get(0);
        if (stat.direction() == RelicStatDef.Direction.LOWER_BETTER) return stat.clampEffective(best);
        double result = switch (policy) {
            case UNIQUE, BEST_ONLY, CUSTOM -> best;
            case ADDITIVE -> sorted.stream().mapToDouble(Double::doubleValue).sum();
            case MULTIPLICATIVE -> {
                double keep = 1;
                for (double v : sorted) keep *= 1 - Math.max(0, Math.min(0.95, v));
                yield 1 - keep;
            }
            case DIMINISHING -> {
                double total = 0, f = 1;
                for (double v : sorted) {
                    total += v * f;
                    f *= falloff;
                }
                yield total;
            }
        };
        return stat.clampEffective(result);
    }
}
