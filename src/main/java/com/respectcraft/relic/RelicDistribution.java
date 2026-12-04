package com.respectcraft.relic;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Forma de uma rolagem individual (Etapa 4.14). Toda distribuicao devolve a <b>qualidade bruta</b> {@code q} em
 * {@code [0, 1]} — 0 = pior valor do intervalo, 1 = melhor —, nunca o valor final: quem converte {@code q} em numero
 * e {@link RelicStatDef} (que sabe o intervalo e se "maior e melhor" ou "menor e melhor"). Puro, sem classes do jogo.
 *
 * <p>JSON: um nome de preset ({@code "standard"}, {@code "uniform"}, {@code "generous"}, {@code "steady"}) ou um objeto
 * com {@code type}: {@code uniform}, {@code skewed} ({@code exponent} &gt; 1 puxa para rolagens comuns), {@code banded}
 * ({@code bands: [{from, to, weight}]}), {@code discrete} ({@code steps: [{q, weight}]}) ou {@code fixed} ({@code q}).
 */
public sealed interface RelicDistribution {
    double sample(SplittableRandom random);

    String type();

    /** Erro de validacao, ou {@code null}. */
    default String problem() { return null; }

    record Uniform() implements RelicDistribution {
        public double sample(SplittableRandom random) { return random.nextDouble(); }
        public String type() { return "uniform"; }
    }

    /** {@code q = u^exponent}: expoente 2 deixa a mediana em 0,25 e o topo raro, mas ainda continuo. */
    record Skewed(double exponent) implements RelicDistribution {
        public double sample(SplittableRandom random) { return Math.pow(random.nextDouble(), exponent); }
        public String type() { return "skewed"; }
        public String problem() { return exponent > 0 && exponent <= 16 ? null : "skewed.exponent must be in (0, 16]"; }
    }

    record Band(double from, double to, double weight) {
        static final Codec<Band> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("from").forGetter(Band::from),
                Codec.DOUBLE.fieldOf("to").forGetter(Band::to),
                Codec.DOUBLE.fieldOf("weight").forGetter(Band::weight)).apply(i, Band::new));
    }

    /** Faixas de qualidade com pesos: escolhe a faixa pelo peso, depois um ponto uniforme dentro dela. */
    record Banded(List<Band> bands) implements RelicDistribution {
        public Banded { bands = List.copyOf(bands); }
        public double sample(SplittableRandom random) {
            double total = 0;
            for (Band b : bands) total += b.weight();
            double pick = random.nextDouble() * total;
            for (Band b : bands) {
                pick -= b.weight();
                if (pick < 0) return b.from() + random.nextDouble() * (b.to() - b.from());
            }
            Band last = bands.get(bands.size() - 1);
            return last.to();
        }
        public String type() { return "banded"; }
        public String problem() {
            if (bands.isEmpty()) return "banded.bands is empty";
            for (Band b : bands) {
                if (b.from() < 0 || b.to() > 1 || b.from() > b.to()) return "banded: band outside [0,1] or from > to";
                if (!(b.weight() > 0)) return "banded: weight must be > 0";
            }
            return null;
        }
        /** Chance (0..1) de uma faixa, para relatorios e o self-test. */
        public double chance(int index) {
            double total = 0;
            for (Band b : bands) total += b.weight();
            return bands.get(index).weight() / total;
        }
    }

    record Step(double q, double weight) {
        static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("q").forGetter(Step::q),
                Codec.DOUBLE.fieldOf("weight").forGetter(Step::weight)).apply(i, Step::new));
    }

    /** Resultados discretos (ex.: 2, 3 ou 4 cargas): cada passo e uma qualidade exata com peso. */
    record Discrete(List<Step> steps) implements RelicDistribution {
        public Discrete { steps = List.copyOf(steps); }
        public double sample(SplittableRandom random) {
            double total = 0;
            for (Step s : steps) total += s.weight();
            double pick = random.nextDouble() * total;
            for (Step s : steps) {
                pick -= s.weight();
                if (pick < 0) return s.q();
            }
            return steps.get(steps.size() - 1).q();
        }
        public String type() { return "discrete"; }
        public String problem() {
            if (steps.isEmpty()) return "discrete.steps is empty";
            for (Step s : steps) if (s.q() < 0 || s.q() > 1 || !(s.weight() > 0)) return "discrete: q outside [0,1] or weight <= 0";
            return null;
        }
    }

    /** Propriedade fixa (sem rolagem). */
    record Fixed(double q) implements RelicDistribution {
        public double sample(SplittableRandom random) { return q; }
        public String type() { return "fixed"; }
        public String problem() { return q >= 0 && q <= 1 ? null : "fixed.q must be in [0,1]"; }
    }

    /**
     * Configuracao inicial representativa (NAO final): rolagens comuns frequentes, fortes menos frequentes e quase
     * perfeitas raras, com o maximo sempre limitado pelo intervalo do stat.
     */
    Banded STANDARD = new Banded(List.of(new Band(0.0, 0.6, 62), new Band(0.6, 0.85, 28),
            new Band(0.85, 0.97, 9), new Band(0.97, 1.0, 1)));
    /** Como STANDARD, mas com mais chance de faixas boas (para stats secundarios). */
    Banded GENEROUS = new Banded(List.of(new Band(0.0, 0.5, 45), new Band(0.5, 0.85, 40),
            new Band(0.85, 0.97, 12), new Band(0.97, 1.0, 3)));
    /** Pouca variacao: fica perto do meio (stats que nao devem decidir a reliquia). */
    Banded STEADY = new Banded(List.of(new Band(0.35, 0.65, 80), new Band(0.2, 0.8, 20)));

    Map<String, RelicDistribution> PRESETS = presets();

    private static Map<String, RelicDistribution> presets() {
        Map<String, RelicDistribution> map = new LinkedHashMap<>();
        map.put("standard", STANDARD);
        map.put("uniform", new Uniform());
        map.put("generous", GENEROUS);
        map.put("steady", STEADY);
        return Map.copyOf(map);
    }

    private static MapCodec<? extends RelicDistribution> codecFor(String type) {
        return switch (type) {
            case "uniform" -> MapCodec.unit(new Uniform());
            case "skewed" -> Codec.DOUBLE.fieldOf("exponent").xmap(Skewed::new, Skewed::exponent);
            case "banded" -> Band.CODEC.listOf().fieldOf("bands").xmap(Banded::new, Banded::bands);
            case "discrete" -> Step.CODEC.listOf().fieldOf("steps").xmap(Discrete::new, Discrete::steps);
            case "fixed" -> Codec.DOUBLE.optionalFieldOf("q", 1.0).xmap(Fixed::new, Fixed::q);
            default -> null;
        };
    }

    Codec<String> TYPE_CODEC = Codec.STRING.validate(t -> codecFor(t) != null ? DataResult.success(t)
            : DataResult.error(() -> "unknown distribution type '" + t + "'"));

    Codec<RelicDistribution> OBJECT_CODEC = TYPE_CODEC.<RelicDistribution>dispatch("type", RelicDistribution::type,
            RelicDistribution::codecFor).validate(d -> d.problem() == null ? DataResult.success(d) : DataResult.error(d::problem));

    Codec<RelicDistribution> PRESET_CODEC = Codec.STRING.comapFlatMap(
            name -> PRESETS.containsKey(name) ? DataResult.success(PRESETS.get(name))
                    : DataResult.error(() -> "unknown distribution preset '" + name + "' (known: " + PRESETS.keySet() + ")"),
            d -> PRESETS.entrySet().stream().filter(e -> e.getValue().equals(d)).map(Map.Entry::getKey).findFirst().orElse("standard"));

    /** Aceita preset (texto) ou objeto; grava como preset quando for um. */
    Codec<RelicDistribution> CODEC = Codec.either(PRESET_CODEC, OBJECT_CODEC).xmap(
            e -> e.map(d -> d, d -> d),
            d -> PRESETS.containsValue(d) ? Either.left(d) : Either.right(d));
}
