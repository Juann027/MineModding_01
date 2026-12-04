package com.respectcraft.scaling;

import com.respectcraft.profile.CharacterAttribute;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Uma propriedade escalavel de uma habilidade (Etapa 4.16.2): dano, cura, resistencia, recarga, alcance, numero de
 * alvos, chance, intensidade... ou qualquer coisa que a habilidade definir. Nenhuma relacao atributo -> propriedade
 * e fixa no Core: cada habilidade escolhe os proprios termos.
 *
 * <p>Valor: {@code base + soma(FLAT) + base * soma(PERCENT)}, depois limitado a {@code [min, max]} e arredondado
 * quando {@link #integer()}. Uma propriedade com {@link #condition()} so vale sob a condicao (fora dela o valor e a
 * base sem bonus e o resultado vem marcado como inativo).
 *
 * @param id        id da propriedade (padroes em {@link SkillProperties}; addons usam o proprio namespace)
 * @param format    como o valor aparece
 * @param base      valor sem atributos
 * @param terms     bonus
 * @param min       piso ({@code NaN} = sem piso)
 * @param max       teto ({@code NaN} = sem teto; a descricao mostra "Maximum")
 * @param integer   resultado inteiro (alvos, projeteis, ticks)
 * @param rounding  arredondamento dos inteiros
 * @param condition a propriedade inteira so vale sob esta condicao (null = sempre)
 * @param policy    quando o valor e calculado
 */
public record ScalableProperty(ResourceLocation id, PropertyFormat format, double base, List<ScalingTerm> terms,
                               double min, double max, boolean integer, Rounding rounding,
                               ScalingCondition condition, EvaluationPolicy policy) {
    /** Teto absoluto de qualquer valor (protege contra escala sem limite e numeros invalidos). */
    public static final double HARD_LIMIT = 1_000_000.0;

    public enum Rounding { FLOOR, ROUND, CEIL }

    public ScalableProperty {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(format, "format");
        if (!Double.isFinite(base)) throw new IllegalArgumentException("Base invalida em " + id);
        terms = List.copyOf(terms);
        if (!Double.isNaN(min) && !Double.isNaN(max) && min > max) throw new IllegalArgumentException("min > max em " + id);
        if (rounding == null) rounding = Rounding.FLOOR;
        if (policy == null) policy = EvaluationPolicy.DYNAMIC;
    }

    public boolean hasMin() { return !Double.isNaN(min); }
    public boolean hasMax() { return !Double.isNaN(max); }

    /** Atributos de todos os termos (para "Scales with ..."). */
    public Set<CharacterAttribute> attributes() {
        Set<CharacterAttribute> set = EnumSet.noneOf(CharacterAttribute.class);
        for (ScalingTerm t : terms) set.addAll(t.input().attributes());
        return set;
    }

    public static Builder builder(ResourceLocation id) { return new Builder(id); }

    public static final class Builder {
        private final ResourceLocation id;
        private PropertyFormat format = PropertyFormat.NUMBER;
        private double base;
        private final List<ScalingTerm> terms = new ArrayList<>();
        private double min = Double.NaN, max = Double.NaN;
        private boolean integer;
        private Rounding rounding = Rounding.FLOOR;
        private ScalingCondition condition;
        private EvaluationPolicy policy = EvaluationPolicy.DYNAMIC;

        private Builder(ResourceLocation id) { this.id = id; }

        public Builder format(PropertyFormat format) { this.format = format; return this; }
        public Builder base(double base) { this.base = base; return this; }
        public Builder term(ScalingTerm term) { this.terms.add(term); return this; }
        public Builder min(double min) { this.min = min; return this; }
        public Builder max(double max) { this.max = max; return this; }
        public Builder range(double min, double max) { this.min = min; this.max = max; return this; }
        /** Resultado inteiro (arredondamento para baixo, salvo {@link #rounding}). */
        public Builder integer() { this.integer = true; return this; }
        public Builder rounding(Rounding rounding) { this.rounding = rounding; return this; }
        public Builder when(ScalingCondition condition) { this.condition = condition; return this; }
        public Builder policy(EvaluationPolicy policy) { this.policy = policy; return this; }

        public ScalableProperty build() {
            return new ScalableProperty(id, format, base, terms, min, max, integer, rounding, condition, policy);
        }
    }
}
