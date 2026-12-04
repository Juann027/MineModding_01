package com.respectcraft.skill;

import static com.respectcraft.profile.CharacterAttribute.AGILIDADE;
import static com.respectcraft.profile.CharacterAttribute.BASE;
import static com.respectcraft.profile.CharacterAttribute.CARISMA;
import static com.respectcraft.profile.CharacterAttribute.FORCA;
import static com.respectcraft.profile.CharacterAttribute.INTELIGENCIA;

import com.respectcraft.scaling.EvaluationPolicy;
import com.respectcraft.scaling.PropertyFormat;
import com.respectcraft.scaling.ScalableProperty;
import com.respectcraft.scaling.ScalingConditions;
import com.respectcraft.scaling.ScalingFormula;
import com.respectcraft.scaling.ScalingTerm;
import com.respectcraft.scaling.SkillProperties;
import com.respectcraft.scaling.SkillScaling;

/**
 * Escalas <b>experimentais</b> da arvore de Fire (Etapa 4.16.2). Conteudo de validacao do Attribute Scaling
 * Framework, nao balanceamento definitivo. Heat Resistance (50% fixo) e Flame Absorption (evolucao) nao escalam.
 *
 * <ul>
 *   <li>Flame Burst: dano com dois atributos (Forca + Inteligencia), alvos extras inteiros por limiar de Carisma,
 *       recarga com retorno decrescente de Inteligencia, alcance por Agilidade e reducao condicional do dano contra
 *       aliados (Carisma).</li>
 *   <li>Ember Ward: reducao de dano percentual por Carisma (teto 25%), com protecao extra contra aliados.</li>
 *   <li>Inferno Verdict: brasas depois da execucao (raio, queima e alvos) — propriedades proprias da finalizacao.</li>
 * </ul>
 * Todos os termos usam {@code perPointAbove(BASE, ...)}: atributo no valor neutro (3) ou abaixo nao penaliza.
 */
public final class FireScaling {
    private FireScaling() {}

    public static final SkillScaling FLAME_BURST = SkillScaling.builder()
            .property(ScalableProperty.builder(SkillProperties.DAMAGE)
                    .base(6.0).range(3.0, 12.0).policy(EvaluationPolicy.ON_ACTIVATION)
                    .term(ScalingTerm.flat(FORCA, ScalingFormula.perPointAbove(BASE, 0.5)))
                    .term(ScalingTerm.flat(INTELIGENCIA, ScalingFormula.perPointAbove(BASE, 0.35)))
                    .build())
            .property(ScalableProperty.builder(SkillProperties.MAX_TARGETS)
                    .format(PropertyFormat.COUNT).base(3).range(1, 5).integer().policy(EvaluationPolicy.ON_ACTIVATION)
                    .term(ScalingTerm.flat(CARISMA, ScalingFormula.steps(5, 1, 8, 2)))
                    .build())
            .property(ScalableProperty.builder(SkillProperties.COOLDOWN)
                    .format(PropertyFormat.TICKS_AS_SECONDS).base(100).range(60, 100).integer()
                    .rounding(ScalableProperty.Rounding.ROUND).policy(EvaluationPolicy.ON_ACTIVATION)
                    .term(ScalingTerm.percent(INTELIGENCIA, ScalingFormula.diminishing(BASE, -0.30, 4.0)))
                    .build())
            .property(ScalableProperty.builder(SkillProperties.RANGE)
                    .format(PropertyFormat.BLOCKS).base(5.0).range(5.0, 7.0).policy(EvaluationPolicy.ON_ACTIVATION)
                    .term(ScalingTerm.flat(AGILIDADE, ScalingFormula.perPointAbove(BASE, 0.25)))
                    .build())
            .property(ScalableProperty.builder(SkillProperties.ALLY_DAMAGE_REDUCTION)
                    .format(PropertyFormat.PERCENT).base(0.5).range(0.5, 1.0).policy(EvaluationPolicy.ON_ACTIVATION)
                    .when(ScalingConditions.ALLY)
                    .term(ScalingTerm.flat(CARISMA, ScalingFormula.perPointAbove(BASE, 0.07)))
                    .build())
            .property(ScalableProperty.builder(SkillProperties.BURN_DURATION)
                    .format(PropertyFormat.SECONDS).base(4.0).policy(EvaluationPolicy.ON_ACTIVATION)
                    .build())
            .build();

    public static final SkillScaling EMBER_WARD = SkillScaling.builder()
            .property(ScalableProperty.builder(SkillProperties.DAMAGE_REDUCTION)
                    .format(PropertyFormat.PERCENT).base(0.10).range(0.10, 0.25)
                    .term(ScalingTerm.flat(CARISMA, ScalingFormula.perPointAbove(BASE, 0.02)))
                    .build())
            // Protecao extra (somada a reducao acima) contra dano vindo de aliados: so com a condicao.
            .property(ScalableProperty.builder(SkillProperties.ALLY_DAMAGE_REDUCTION)
                    .format(PropertyFormat.PERCENT).base(0.15).range(0.15, 0.50)
                    .when(ScalingConditions.ALLY)
                    .term(ScalingTerm.flat(CARISMA, ScalingFormula.perPointAbove(BASE, 0.03)))
                    .build())
            .build();

    public static final SkillScaling INFERNO_VERDICT = SkillScaling.builder()
            .property(ScalableProperty.builder(SkillProperties.RADIUS)
                    .format(PropertyFormat.BLOCKS).base(2.5).range(2.5, 5.0).policy(EvaluationPolicy.ON_ACTIVATION)
                    .term(ScalingTerm.flat(INTELIGENCIA, ScalingFormula.perPointAbove(BASE, 0.35)))
                    .build())
            .property(ScalableProperty.builder(SkillProperties.BURN_DURATION)
                    .format(PropertyFormat.SECONDS).base(3).range(3, 7).integer().policy(EvaluationPolicy.ON_ACTIVATION)
                    .term(ScalingTerm.flat(FORCA, ScalingFormula.steps(6, 2, 9, 4)))
                    .build())
            .property(ScalableProperty.builder(SkillProperties.MAX_TARGETS)
                    .format(PropertyFormat.COUNT).base(2).range(0, 4).integer().policy(EvaluationPolicy.ON_ACTIVATION)
                    .term(ScalingTerm.flat(CARISMA, ScalingFormula.steps(5, 1, 8, 2)))
                    .build())
            .build();
}
