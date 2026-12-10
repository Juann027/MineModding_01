package com.respectcraft.scaling;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Formula de escala (Etapa 4.16.2): transforma a entrada de atributos ({@link ScalingInput}, ja ponderada) num
 * bonus. Deve ser <b>pura</b> (so depende de {@code x}): o resultado e memorizado por {@link ScalingCache} e
 * recalculado so quando os atributos ou as condicoes mudam.
 *
 * <p>Fabricas prontas: {@link #linear}, {@link #perPointAbove}, {@link #power}, {@link #diminishing},
 * {@link #steps} (limiares) e {@link #constant}. Formulas proprias de addons: implemente a interface (lambda) ou
 * registre com nome em {@link ScalingFormulas#register} e use {@link ScalingTerm#custom}.
 */
@FunctionalInterface
public interface ScalingFormula {
    double apply(double x);

    /** Limiares relevantes para a descricao (vazio = sem limiares). */
    default List<Step> thresholds() { return List.of(); }

    /** Um degrau: a partir de {@code atLeast} o bonus passa a ser {@code value}. */
    record Step(double atLeast, double value) {}

    /** {@code per * x}. */
    static ScalingFormula linear(double per) { return new Linear(0.0, per); }

    /** {@code per * max(0, x - pivot)}: so pontos acima do pivo contam (nunca penaliza abaixo). */
    static ScalingFormula perPointAbove(double pivot, double per) { return new Linear(pivot, per); }

    /**
     * {@code per * (x - pivot)} com sinal (Etapa 4.18.1): abaixo do pivo o bonus fica negativo. E a forma das escalas
     * curtas das reliquias ({@code per_point} relativo ao atributo neutro); use {@code min}/{@code max} da propriedade.
     */
    static ScalingFormula offset(double pivot, double per) { return new Offset(pivot, per); }

    /** {@code coeff * max(0, x - pivot)^exponent} (exponent menor que 1 = retorno decrescente; maior = acelera). */
    static ScalingFormula power(double pivot, double coeff, double exponent) { return new Power(pivot, coeff, exponent); }

    /** {@code max * y / (y + half)}, {@code y = max(0, x - pivot)}: tende a {@code max} sem nunca passar. */
    static ScalingFormula diminishing(double pivot, double max, double half) { return new Diminishing(pivot, max, half); }

    /** Bonus fixo (util com condicoes). */
    static ScalingFormula constant(double value) { return new Constant(value); }

    /**
     * Degraus por limiar: o bonus e o {@code value} do maior {@code atLeast <= x} (0 abaixo do primeiro). Use
     * {@code steps(5, 1, 8, 2)} para "+1 a partir de 5, +2 a partir de 8".
     */
    static ScalingFormula steps(double... atLeastValuePairs) {
        if (atLeastValuePairs.length % 2 != 0) throw new IllegalArgumentException("steps: pares (limiar, valor)");
        List<Step> list = new ArrayList<>();
        for (int i = 0; i < atLeastValuePairs.length; i += 2) list.add(new Step(atLeastValuePairs[i], atLeastValuePairs[i + 1]));
        return new Steps(list);
    }

    record Linear(double pivot, double per) implements ScalingFormula {
        @Override public double apply(double x) { return per * Math.max(0.0, x - pivot); }
    }

    record Offset(double pivot, double per) implements ScalingFormula {
        @Override public double apply(double x) { return per * (x - pivot); }
    }

    record Power(double pivot, double coeff, double exponent) implements ScalingFormula {
        @Override public double apply(double x) { return coeff * Math.pow(Math.max(0.0, x - pivot), exponent); }
    }

    record Diminishing(double pivot, double max, double half) implements ScalingFormula {
        public Diminishing {
            if (!(half > 0.0)) throw new IllegalArgumentException("diminishing: half deve ser > 0");
        }
        @Override public double apply(double x) {
            double y = Math.max(0.0, x - pivot);
            return max * y / (y + half);
        }
    }

    record Constant(double value) implements ScalingFormula {
        @Override public double apply(double x) { return value; }
    }

    record Steps(List<Step> steps) implements ScalingFormula {
        public Steps {
            steps = new ArrayList<>(Objects.requireNonNull(steps));
            steps.sort((a, b) -> Double.compare(a.atLeast(), b.atLeast()));
            steps = List.copyOf(steps);
        }
        @Override public double apply(double x) {
            double out = 0.0;
            for (Step s : steps) if (x >= s.atLeast()) out = s.value();
            return out;
        }
        @Override public List<Step> thresholds() { return steps; }
    }
}
