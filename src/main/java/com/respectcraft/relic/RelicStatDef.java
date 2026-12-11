package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.profile.CharacterAttribute;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Uma propriedade sorteavel de uma reliquia (Etapa 4.14): dano, alcance, recarga, cargas, alvos, chance... Puro.
 *
 * <p>Separacao das camadas do valor efetivo ({@link RelicMath}): <b>intrinseco</b> (a rolagem gravada na instancia),
 * <b>progresso</b> ({@link #perLevel} por nivel da instancia), <b>escala de atributo</b> ({@link #scaling}, a partir dos
 * atributos do jogador), <b>condicional</b> e <b>sinergia</b> (multiplicadores das habilidades/combinacoes) e o limite
 * de seguranca ({@link #floor}/{@link #ceiling}). Toda melhoria e "na direcao boa": para {@link Direction#LOWER_BETTER}
 * (recarga, custo) melhorar = diminuir.
 *
 * @param id          id estavel dentro da reliquia (gravado nas rolagens; nao renomear)
 * @param numeric     inteiro (cargas, alvos) ou decimal
 * @param min         menor valor do intervalo sorteavel
 * @param max         maior valor do intervalo sorteavel (igual a {@code min} = fixo)
 * @param direction   se o valor bom e o maior ou o menor
 * @param distribution forma da rolagem ({@link RelicDistribution})
 * @param weight      importancia na qualidade agregada (0 = nao conta)
 * @param group       grupo de correlacao opcional: stats do mesmo grupo puxam a rolagem para um valor comum
 * @param correlation 0 = independente, 1 = igual ao valor do grupo
 * @param floor       limite de seguranca inferior do valor EFETIVO (depois de escala/progresso/sinergia)
 * @param ceiling     limite de seguranca superior do valor EFETIVO
 * @param scaling     escalas por atributo do personagem
 * @param perLevel    melhoria relativa por nivel acima do 1 (0,05 = +5% por nivel na direcao boa)
 * @param unit        unidade exibida ({@code ""}, {@code "s"}, {@code "blocks"}, {@code "hp"}, {@code "%"})
 * @param attributeScaling Etapa 4.18.1: escala canonica por dados ({@link RelicScalingDef}); soma-se a {@link #scaling}
 * @param rounding    Etapa 4.18.1: arredondamento do valor efetivo dos inteiros ({@code round}, {@code floor}, {@code ceil})
 */
public record RelicStatDef(String id, Numeric numeric, double min, double max, Direction direction,
                           RelicDistribution distribution, double weight, Optional<String> group, double correlation,
                           double floor, double ceiling, List<Scaling> scaling, double perLevel, String unit,
                           Optional<RelicScalingDef> attributeScaling, Rounding rounding) {
    /** Etapa 4.18.1: tipo numerico estrito (tipo desconhecido e recusado, nunca vira decimal em silencio). */
    public enum Numeric {
        INTEGER, DECIMAL;
        public static final Codec<Numeric> CODEC = Codec.STRING.comapFlatMap(s -> switch (s.toLowerCase(Locale.ROOT)) {
            case "integer", "int" -> DataResult.success(INTEGER);
            case "decimal", "float", "double" -> DataResult.success(DECIMAL);
            default -> DataResult.error(() -> "unsupported stat numeric type '" + s + "' (integer, decimal)");
        }, n -> n.name().toLowerCase(Locale.ROOT));
    }

    /** Arredondamento dos stats inteiros (Etapa 4.18.1). */
    public enum Rounding {
        ROUND, FLOOR, CEIL;
        public static final Codec<Rounding> CODEC = Codec.STRING.comapFlatMap(s -> switch (s.toLowerCase(Locale.ROOT)) {
            case "round" -> DataResult.success(ROUND);
            case "floor" -> DataResult.success(FLOOR);
            case "ceil" -> DataResult.success(CEIL);
            default -> DataResult.error(() -> "unknown rounding '" + s + "' (round, floor, ceil)");
        }, r -> r.name().toLowerCase(Locale.ROOT));

        public double apply(double v) {
            return switch (this) {
                case ROUND -> Math.round(v);
                case FLOOR -> Math.floor(v + 1e-9);
                case CEIL -> Math.ceil(v - 1e-9);
            };
        }
    }

    public RelicStatDef(String id, Numeric numeric, double min, double max, Direction direction,
                        RelicDistribution distribution, double weight, Optional<String> group, double correlation,
                        double floor, double ceiling, List<Scaling> scaling, double perLevel, String unit) {
        this(id, numeric, min, max, direction, distribution, weight, group, correlation, floor, ceiling, scaling, perLevel, unit,
                Optional.empty(), Rounding.ROUND);
    }

    public enum Direction {
        HIGHER_BETTER, LOWER_BETTER;
        public static final Codec<Direction> CODEC = Codec.STRING.xmap(s -> s.toLowerCase(Locale.ROOT).startsWith("lower")
                ? LOWER_BETTER : HIGHER_BETTER, d -> d == LOWER_BETTER ? "lower" : "higher");
        public boolean better(double a, double b) { return this == HIGHER_BETTER ? a > b : a < b; }
    }

    /** Como o bonus de atributo entra: multiplica o valor ou soma a ele (sempre na direcao boa). */
    public enum ScalingMode {
        MULTIPLY, ADD;
        public static final Codec<ScalingMode> CODEC = Codec.STRING.xmap(s -> s.equalsIgnoreCase("add") ? ADD : MULTIPLY,
                m -> m.name().toLowerCase(Locale.ROOT));
    }

    /**
     * Escala por atributo: {@code perPoint} por ponto acima do neutro ({@link CharacterAttribute#BASE}; abaixo dele
     * piora). Varias escalas somam; o total multiplicativo fica em {@code [-0,5; +2]} ({@link RelicMath}).
     */
    public record Scaling(CharacterAttribute attribute, double perPoint, ScalingMode mode) {
        public static final Codec<CharacterAttribute> ATTRIBUTE_CODEC = Codec.STRING.comapFlatMap(s -> {
            for (CharacterAttribute a : CharacterAttribute.values()) {
                if (a.id().equalsIgnoreCase(s) || a.name().equalsIgnoreCase(s)) return DataResult.success(a);
            }
            // nomes em ingles da interface
            return switch (s.toLowerCase(Locale.ROOT)) {
                case "strength" -> DataResult.success(CharacterAttribute.FORCA);
                case "agility" -> DataResult.success(CharacterAttribute.AGILIDADE);
                case "vigor", "vitality" -> DataResult.success(CharacterAttribute.VIGOR);
                case "intelligence" -> DataResult.success(CharacterAttribute.INTELIGENCIA);
                case "charisma" -> DataResult.success(CharacterAttribute.CARISMA);
                case "luck" -> DataResult.success(CharacterAttribute.SORTE);
                default -> DataResult.error(() -> "unknown character attribute '" + s + "'");
            };
        }, CharacterAttribute::id);
        public static final Codec<Scaling> CODEC = RecordCodecBuilder.create(i -> i.group(
                ATTRIBUTE_CODEC.fieldOf("attribute").forGetter(Scaling::attribute),
                Codec.DOUBLE.fieldOf("per_point").forGetter(Scaling::perPoint),
                ScalingMode.CODEC.optionalFieldOf("mode", ScalingMode.MULTIPLY).forGetter(Scaling::mode)
        ).apply(i, Scaling::new));
    }

    public static final Codec<RelicStatDef> CODEC = RecordCodecBuilder.<RelicStatDef>create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(RelicStatDef::id),
            Numeric.CODEC.optionalFieldOf("numeric", Numeric.DECIMAL).forGetter(RelicStatDef::numeric),
            Codec.DOUBLE.fieldOf("min").forGetter(RelicStatDef::min),
            Codec.DOUBLE.fieldOf("max").forGetter(RelicStatDef::max),
            Direction.CODEC.optionalFieldOf("better", Direction.HIGHER_BETTER).forGetter(RelicStatDef::direction),
            RelicDistribution.CODEC.optionalFieldOf("distribution", RelicDistribution.STANDARD).forGetter(RelicStatDef::distribution),
            Codec.DOUBLE.optionalFieldOf("weight", 1.0).forGetter(RelicStatDef::weight),
            Codec.STRING.optionalFieldOf("group").forGetter(RelicStatDef::group),
            Codec.DOUBLE.optionalFieldOf("correlation", 0.0).forGetter(RelicStatDef::correlation),
            Codec.DOUBLE.optionalFieldOf("floor", Double.NaN).forGetter(RelicStatDef::floor),
            Codec.DOUBLE.optionalFieldOf("ceiling", Double.NaN).forGetter(RelicStatDef::ceiling),
            Scaling.CODEC.listOf().optionalFieldOf("scaling", List.of()).forGetter(RelicStatDef::scaling),
            Codec.DOUBLE.optionalFieldOf("per_level", 0.0).forGetter(RelicStatDef::perLevel),
            Codec.STRING.optionalFieldOf("unit", "").forGetter(RelicStatDef::unit),
            RelicScalingDef.CODEC.optionalFieldOf("attribute_scaling").forGetter(RelicStatDef::attributeScaling),
            Rounding.CODEC.optionalFieldOf("rounding", Rounding.ROUND).forGetter(RelicStatDef::rounding)
    ).apply(i, RelicStatDef::new)).validate(s -> s.problem() == null ? DataResult.success(s) : DataResult.error(s::problem));

    public RelicStatDef {
        scaling = List.copyOf(scaling);
        if (attributeScaling == null) attributeScaling = Optional.empty();
        if (rounding == null) rounding = Rounding.ROUND;
        // min > max nao e corrigido em silencio: problem() recusa a definicao
        double lo = Math.min(min, max), hi = Math.max(min, max);
        // Limites padrao explicitos: metade do menor e o dobro do maior valor sorteavel (nunca negativos se o
        // intervalo nao for). Cada definicao pode (e deve, para stats perigosos) declarar os proprios.
        if (Double.isNaN(floor)) floor = lo >= 0 ? lo * 0.5 : lo * 2;
        if (Double.isNaN(ceiling)) ceiling = hi >= 0 ? hi * 2 : hi * 0.5;
    }

    /** Construtor curto para codigo e testes (decimal, distribuicao padrao, peso 1, sem escala). */
    public static RelicStatDef of(String id, double min, double max, Direction direction) {
        return new RelicStatDef(id, Numeric.DECIMAL, min, max, direction, RelicDistribution.STANDARD, 1.0,
                Optional.empty(), 0.0, Double.NaN, Double.NaN, List.of(), 0.0, "");
    }

    public String problem() {
        if (id.isBlank() || !id.matches("[a-z0-9_]+")) return "stat id '" + id + "' must be [a-z0-9_]+";
        if (!Double.isFinite(min) || !Double.isFinite(max)) return "stat " + id + ": min/max must be finite";
        if (min > max) return "stat " + id + ": min must be <= max (use \"better\": \"lower\" for stats where less is better)";
        if (weight < 0) return "stat " + id + ": weight must be >= 0";
        if (correlation < 0 || correlation > 1) return "stat " + id + ": correlation must be in [0,1]";
        if (floor > min || ceiling < max) return "stat " + id + ": safety limits [floor, ceiling] must contain [min, max]";
        if (perLevel < 0 || perLevel > 0.5) return "stat " + id + ": per_level must be in [0, 0.5]";
        if (!Double.isFinite(floor) || !Double.isFinite(ceiling)) return "stat " + id + ": floor/ceiling must be finite";
        for (Scaling sc : scaling) if (!Double.isFinite(sc.perPoint()) || Math.abs(sc.perPoint()) > 10) return "stat " + id + ": scaling per_point must be finite, |p| <= 10";
        if (numeric == Numeric.DECIMAL && rounding != Rounding.ROUND) return "stat " + id + ": rounding only applies to integer stats";
        String d = distribution.problem();
        return d == null ? null : "stat " + id + ": " + d;
    }

    public boolean fixed() { return min == max; }

    /** Valor sorteado para a qualidade bruta {@code q} (0 = pior, 1 = melhor). Inteiros: cada inteiro com a mesma faixa. */
    public double valueOf(double q) {
        q = Math.max(0, Math.min(1, q));
        double span = max - min;
        if (numeric == Numeric.INTEGER) {
            long lo = Math.round(min), hi = Math.round(max);
            long steps = hi - lo;
            long k = Math.min(steps, (long) Math.floor(q * (steps + 1)));
            return direction == Direction.HIGHER_BETTER ? lo + k : hi - k;
        }
        return direction == Direction.HIGHER_BETTER ? min + q * span : max - q * span;
    }

    /** Qualidade (0..1) de um valor intrinseco, na direcao boa (1 = melhor possivel). */
    public double qualityOf(double value) {
        if (fixed()) return 1;
        double t = (value - min) / (max - min);
        t = Math.max(0, Math.min(1, t));
        return direction == Direction.HIGHER_BETTER ? t : 1 - t;
    }

    public double clampEffective(double value) {
        return Math.max(floor, Math.min(ceiling, value));
    }

    public String translationKey() { return "relic.respectcraft.stat." + id; }
}
