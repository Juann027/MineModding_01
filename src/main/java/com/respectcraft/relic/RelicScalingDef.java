package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.scaling.ScalingCondition;
import com.respectcraft.scaling.ScalingFormula;
import com.respectcraft.scaling.ScalingFormulas;
import com.respectcraft.scaling.ScalingInput;
import com.respectcraft.scaling.ScalingTerm;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Forma de DADOS da escala canonica ({@code com.respectcraft.scaling}) para um stat de reliquia (Etapa 4.18.1), campo
 * {@code attribute_scaling} de {@link RelicStatDef}. Nao e um segundo motor: cada termo vira um
 * {@link ScalingTerm} com {@link ScalingInput}, {@link ScalingFormula} e {@link ScalingCondition} canonicos, avaliado
 * por {@code ScalingEvaluator}/{@code ScalingCache} e registrado no {@code ScalingRegistry} (dono {@code RELIC}) por
 * {@link RelicScaling}.
 *
 * <pre>
 * "attribute_scaling": {
 *   "terms": [
 *     { "attributes": { "intelligence": 1.0, "strength": 0.5 }, "mode": "relative",
 *       "formula": { "type": "diminishing", "pivot": 3, "max": 0.6, "half": 4 } },
 *     { "attributes": { "vigor": 1 }, "mode": "add", "formula": { "type": "offset", "pivot": 3, "per": -0.2 },
 *       "when": { "flag": "respectcraft:self_low_health" } }
 *   ],
 *   "relative": [ -0.5, 1.0 ],
 *   "add": [ -2.0, 3.0 ]
 * }
 * </pre>
 * Qualquer atributo em qualquer stat; relacoes crescentes e decrescentes (valores negativos), varios atributos por termo
 * e varios termos por stat; formulas {@code linear}, {@code offset} (com sinal), {@code per_point_above}, {@code power},
 * {@code diminishing}, {@code steps}, {@code constant} e {@code registered} (formula de addon por id); condicoes
 * {@code flag} (de {@code ScalingConditions}: {@code respectcraft:self_low_health}, {@code self_burning}...),
 * {@code attribute} + {@code min} e {@code not}. {@code relative} = melhoria relativa na direcao boa; {@code add} = soma
 * na direcao boa. Os limites {@code relative}/{@code add} sao obrigatorios quando ha termos daquele modo (contrato da
 * escala canonica: propriedade escalada declara min/max).
 */
public record RelicScalingDef(List<Term> terms, Optional<List<Double>> relative, Optional<List<Double>> add) {
    /** Limites absolutos dos totais (alem dos declarados). */
    public static final double REL_MIN = -0.9, REL_MAX = 5.0, ADD_LIMIT = 100_000.0;

    public record Formula(String type, double per, double pivot, double coeff, double exponent, double max, double half, double value,
                          List<List<Double>> steps, Optional<ResourceLocation> id) {
        public static final Codec<Formula> CODEC = RecordCodecBuilder.<Formula>create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Formula::type),
                Codec.DOUBLE.optionalFieldOf("per", 0.0).forGetter(Formula::per),
                Codec.DOUBLE.optionalFieldOf("pivot", 0.0).forGetter(Formula::pivot),
                Codec.DOUBLE.optionalFieldOf("coeff", 0.0).forGetter(Formula::coeff),
                Codec.DOUBLE.optionalFieldOf("exponent", 1.0).forGetter(Formula::exponent),
                Codec.DOUBLE.optionalFieldOf("max", 0.0).forGetter(Formula::max),
                Codec.DOUBLE.optionalFieldOf("half", 1.0).forGetter(Formula::half),
                Codec.DOUBLE.optionalFieldOf("value", 0.0).forGetter(Formula::value),
                Codec.DOUBLE.listOf().listOf().optionalFieldOf("steps", List.of()).forGetter(Formula::steps),
                ResourceLocation.CODEC.optionalFieldOf("id").forGetter(Formula::id)
        ).apply(i, Formula::new)).validate(f -> f.problem() == null ? DataResult.success(f) : DataResult.error(f::problem));

        String problem() {
            for (double d : new double[]{per, pivot, coeff, exponent, max, half, value}) if (!Double.isFinite(d)) return "scaling formula: values must be finite";
            return switch (type.toLowerCase(Locale.ROOT)) {
                case "linear", "offset", "per_point_above", "constant" -> null;
                case "power" -> exponent > 0 && exponent <= 4 ? null : "scaling formula power: exponent must be in (0, 4]";
                case "diminishing" -> half > 0 ? null : "scaling formula diminishing: half must be > 0";
                case "steps" -> {
                    if (steps.isEmpty()) yield "scaling formula steps: at least one [at_least, value] pair";
                    for (List<Double> s : steps) if (s.size() != 2 || !Double.isFinite(s.get(0)) || !Double.isFinite(s.get(1))) yield "scaling formula steps: pairs [at_least, value]";
                    yield null;
                }
                case "registered" -> id.isPresent() ? null : "scaling formula registered: needs 'id'";
                default -> "unknown scaling formula type '" + type + "' (linear, offset, per_point_above, power, diminishing, steps, constant, registered)";
            };
        }

        /** Formula canonica (registrada = null aqui; o termo leva o id). */
        ScalingFormula build() {
            return switch (type.toLowerCase(Locale.ROOT)) {
                case "linear" -> ScalingFormula.linear(per);
                case "offset" -> ScalingFormula.offset(pivot, per);
                case "per_point_above" -> ScalingFormula.perPointAbove(pivot, per);
                case "power" -> ScalingFormula.power(pivot, coeff, exponent);
                case "diminishing" -> ScalingFormula.diminishing(pivot, max, half);
                case "constant" -> ScalingFormula.constant(value);
                case "steps" -> {
                    double[] pairs = new double[steps.size() * 2];
                    for (int k = 0; k < steps.size(); k++) {
                        pairs[2 * k] = steps.get(k).get(0);
                        pairs[2 * k + 1] = steps.get(k).get(1);
                    }
                    yield ScalingFormula.steps(pairs);
                }
                default -> null;
            };
        }
    }

    /** Condicao de um termo: flag do {@code ScalingConditions}, limiar de atributo ou negacao. */
    public record When(Optional<ResourceLocation> flag, Optional<CharacterAttribute> attribute, int min, Optional<When> not) {
        public static final Codec<When> CODEC = Codec.recursive("relic_scaling_when", self -> RecordCodecBuilder.<When>create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("flag").forGetter(When::flag),
                RelicStatDef.Scaling.ATTRIBUTE_CODEC.optionalFieldOf("attribute").forGetter(When::attribute),
                Codec.INT.optionalFieldOf("min", 0).forGetter(When::min),
                self.optionalFieldOf("not").forGetter(When::not)
        ).apply(i, When::new)).validate(w -> {
            int n = (w.flag().isPresent() ? 1 : 0) + (w.attribute().isPresent() ? 1 : 0) + (w.not().isPresent() ? 1 : 0);
            return n == 1 ? DataResult.success(w) : DataResult.error(() -> "scaling 'when' needs exactly one of flag, attribute, not");
        }));

        ScalingCondition build() {
            if (flag.isPresent()) return ScalingCondition.flag(flag.get());
            if (attribute.isPresent()) return ScalingCondition.attributeAtLeast(attribute.get(), min);
            return ScalingCondition.not(not.orElseThrow().build());
        }
    }

    public enum Mode { RELATIVE, ADD }

    private static final Codec<Mode> MODE_CODEC = Codec.STRING.comapFlatMap(s -> switch (s.toLowerCase(Locale.ROOT)) {
        case "relative", "multiply" -> DataResult.success(Mode.RELATIVE);
        case "add" -> DataResult.success(Mode.ADD);
        default -> DataResult.error(() -> "unknown attribute_scaling mode '" + s + "' (relative, add)");
    }, m -> m.name().toLowerCase(Locale.ROOT));

    public record Term(Map<CharacterAttribute, Double> attributes, Formula formula, Mode mode, Optional<When> when) {
        public static final Codec<Term> CODEC = RecordCodecBuilder.<Term>create(i -> i.group(
                Codec.unboundedMap(RelicStatDef.Scaling.ATTRIBUTE_CODEC, Codec.DOUBLE).fieldOf("attributes").forGetter(Term::attributes),
                Formula.CODEC.fieldOf("formula").forGetter(Term::formula),
                MODE_CODEC.optionalFieldOf("mode", Mode.RELATIVE).forGetter(Term::mode),
                When.CODEC.optionalFieldOf("when").forGetter(Term::when)
        ).apply(i, Term::new)).validate(t -> {
            if (t.attributes().isEmpty()) return DataResult.error(() -> "attribute_scaling term without attributes");
            for (double w : t.attributes().values()) if (!Double.isFinite(w) || Math.abs(w) > 100) return DataResult.error(() -> "attribute weight must be finite, |w| <= 100");
            return DataResult.success(t);
        });

        /** Termo canonico (sempre FLAT: o modo relativo/aditivo e a propriedade em que ele entra). */
        public ScalingTerm build() {
            ScalingInput input = new ScalingInput(attributes);
            ScalingFormula f = formula.build();
            ScalingTerm t = f != null ? ScalingTerm.flat(input, f) : ScalingTerm.custom(input, formula.id().orElseThrow(), ScalingTerm.Mode.FLAT);
            return when.map(w -> t.when(w.build())).orElse(t);
        }
    }

    private static final Codec<List<Double>> BOUNDS = Codec.DOUBLE.listOf().validate(l -> l.size() == 2 && Double.isFinite(l.get(0))
            && Double.isFinite(l.get(1)) && l.get(0) <= l.get(1) ? DataResult.success(l) : DataResult.error(() -> "bounds must be [min, max] with min <= max"));

    public static final Codec<RelicScalingDef> CODEC = RecordCodecBuilder.<RelicScalingDef>create(i -> i.group(
            Term.CODEC.listOf().optionalFieldOf("terms", List.of()).forGetter(RelicScalingDef::terms),
            BOUNDS.optionalFieldOf("relative").forGetter(RelicScalingDef::relative),
            BOUNDS.optionalFieldOf("add").forGetter(RelicScalingDef::add)
    ).apply(i, RelicScalingDef::new)).validate(d -> d.problem() == null ? DataResult.success(d) : DataResult.error(d::problem));

    public RelicScalingDef {
        terms = List.copyOf(terms);
        if (relative == null) relative = Optional.empty();
        if (add == null) add = Optional.empty();
    }

    String problem() {
        if (terms.size() > 16) return "attribute_scaling: at most 16 terms";
        boolean rel = terms.stream().anyMatch(t -> t.mode() == Mode.RELATIVE), ad = terms.stream().anyMatch(t -> t.mode() == Mode.ADD);
        if (rel && relative.isEmpty()) return "attribute_scaling: relative terms need \"relative\": [min, max]";
        if (ad && add.isEmpty()) return "attribute_scaling: add terms need \"add\": [min, max]";
        if (relative.isPresent() && (relative.get().get(0) < REL_MIN || relative.get().get(1) > REL_MAX)) {
            return "attribute_scaling: relative bounds must stay within [" + REL_MIN + ", " + REL_MAX + "]";
        }
        if (add.isPresent() && (Math.abs(add.get().get(0)) > ADD_LIMIT || Math.abs(add.get().get(1)) > ADD_LIMIT)) {
            return "attribute_scaling: add bounds must stay within +/-" + ADD_LIMIT;
        }
        for (Term t : terms) {
            if (t.formula().type().equalsIgnoreCase("registered") && ScalingFormulas.get(t.formula().id().orElseThrow()) == null) {
                // formulas de addon podem ser registradas depois: o avaliador trata a desconhecida como 0 (com aviso)
                continue;
            }
        }
        return null;
    }

    /** Termos de um modo, ja canonicos. */
    public List<ScalingTerm> build(Mode mode) {
        List<ScalingTerm> out = new ArrayList<>();
        for (Term t : terms) if (t.mode() == mode) out.add(t.build());
        return out;
    }
}
