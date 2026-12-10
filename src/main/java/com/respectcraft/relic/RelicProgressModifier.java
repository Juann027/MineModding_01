package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Modificador de um stat pelo progresso da copia (Etapa 4.18.1). Entra na camada <b>progresso</b> do valor efetivo
 * ({@link RelicMath}), depois da rolagem intrinseca e antes da escala do jogador. Puro e por dados: cada reliquia diz
 * como as proprias propriedades evoluem (nada e fixo no Core).
 *
 * <p>JSON:
 * <pre>
 * { "stat": "burst_damage", "mode": "add", "value": 0.4, "scale": "per_level", "from_level": 2, "to_level": 10,
 *   "exponent": 1.0, "rank": "adept", "specialization": "offense" }
 * </pre>
 * <ul>
 *   <li>{@code mode}: {@code relative} (melhoria relativa na direcao boa, como {@code per_level}: 0,05 = 5% melhor) ou
 *       {@code add} (soma na direcao boa: em stats "menor e melhor" diminui). Valor negativo = piora (permitido: uma
 *       propriedade pode cair enquanto a reliquia se desenvolve).</li>
 *   <li>{@code scale}: {@code per_level} (vale {@code value * n^exponent}, {@code n} = niveis contados entre
 *       {@code from_level} e {@code to_level}; com o padrao {@code from_level} 2 o nivel 1 nao conta) ou {@code once}
 *       (degrau: {@code value} inteiro a partir de {@code from_level}).</li>
 *   <li>{@code rank}: so a partir dessa patente (o degrau/os niveis contam a partir do nivel dela).</li>
 *   <li>{@code specialization}: so com esse caminho escolhido.</li>
 * </ul>
 */
public record RelicProgressModifier(String stat, Mode mode, double value, Scale scale, int fromLevel, int toLevel, double exponent,
                                    Optional<String> rank, Optional<String> specialization) {
    /** Limite do valor bruto de um modificador (protege contra dados absurdos). */
    public static final double MAX_VALUE = 1000.0;

    public enum Mode {
        RELATIVE, ADD;
        public static final Codec<Mode> CODEC = Codec.STRING.comapFlatMap(s -> switch (s.toLowerCase(Locale.ROOT)) {
            case "relative", "multiply" -> DataResult.success(RELATIVE);
            case "add" -> DataResult.success(ADD);
            default -> DataResult.error(() -> "unknown progression modifier mode '" + s + "' (relative, add)");
        }, m -> m.name().toLowerCase(Locale.ROOT));
    }

    public enum Scale {
        PER_LEVEL, ONCE;
        public static final Codec<Scale> CODEC = Codec.STRING.comapFlatMap(s -> switch (s.toLowerCase(Locale.ROOT)) {
            case "per_level" -> DataResult.success(PER_LEVEL);
            case "once", "at_level" -> DataResult.success(ONCE);
            default -> DataResult.error(() -> "unknown progression modifier scale '" + s + "' (per_level, once)");
        }, s -> s.name().toLowerCase(Locale.ROOT));
    }

    public static final Codec<RelicProgressModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("stat").forGetter(RelicProgressModifier::stat),
            Mode.CODEC.optionalFieldOf("mode", Mode.RELATIVE).forGetter(RelicProgressModifier::mode),
            Codec.DOUBLE.fieldOf("value").forGetter(RelicProgressModifier::value),
            Scale.CODEC.optionalFieldOf("scale", Scale.PER_LEVEL).forGetter(RelicProgressModifier::scale),
            Codec.INT.optionalFieldOf("from_level", 0).forGetter(RelicProgressModifier::fromLevel),
            Codec.INT.optionalFieldOf("to_level", RelicProgressionDef.MAX_LEVEL).forGetter(RelicProgressModifier::toLevel),
            Codec.DOUBLE.optionalFieldOf("exponent", 1.0).forGetter(RelicProgressModifier::exponent),
            Codec.STRING.optionalFieldOf("rank").forGetter(RelicProgressModifier::rank),
            Codec.STRING.optionalFieldOf("specialization").forGetter(RelicProgressModifier::specialization)
    ).apply(i, RelicProgressModifier::new));

    public RelicProgressModifier {
        if (rank == null) rank = Optional.empty();
        if (specialization == null) specialization = Optional.empty();
    }

    String problem(int maxLevel, Set<String> ranks, Set<String> specs) {
        String w = "progression modifier on " + stat + ": ";
        if (!Double.isFinite(value) || Math.abs(value) > MAX_VALUE) return w + "value must be finite and within +/-" + MAX_VALUE;
        if (!Double.isFinite(exponent) || exponent < 0.25 || exponent > 4) return w + "exponent must be in [0.25, 4]";
        if (fromLevel < 0 || fromLevel > maxLevel) return w + "from_level must be in [1, max_level]";
        if (toLevel < 1) return w + "to_level must be >= 1";
        if (fromLevel > 0 && toLevel < fromLevel) return w + "to_level must be >= from_level";
        if (mode == Mode.RELATIVE && Math.abs(value) > 5) return w + "relative values must stay within +/-5 (500%)";
        if (rank.isPresent() && !ranks.contains(rank.get())) return w + "unknown rank " + rank.get();
        if (specialization.isPresent() && !specs.contains(specialization.get())) return w + "unknown specialization " + specialization.get();
        return null;
    }

    /** Primeiro nivel em que o modificador age (padrao: 2 para {@code per_level}, 1 para {@code once}), contando a patente. */
    public int start(RelicProgressionDef def) {
        int from = fromLevel > 0 ? fromLevel : scale == Scale.PER_LEVEL ? 2 : 1;
        if (rank.isPresent()) from = Math.max(from, def.rankLevel(rank.get()));
        return from;
    }

    /**
     * Quanto este modificador vale no nivel dado (0 = nao age): {@code per_level} = {@code value * n^exponent} com
     * {@code n} = niveis contados; {@code once} = {@code value} a partir do inicio.
     */
    public double amount(RelicProgressionDef def, int level, Set<String> chosen) {
        if (specialization.isPresent() && !chosen.contains(specialization.get())) return 0;
        int from = start(def);
        if (from == Integer.MAX_VALUE || level < from) return 0;
        if (scale == Scale.ONCE) return value;
        int n = Math.min(level, toLevel) - from + 1;
        if (n <= 0) return 0;
        return exponent == 1.0 ? value * n : value * Math.pow(n, exponent);
    }
}
