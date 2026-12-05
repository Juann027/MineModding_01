package com.respectcraft.scaling;

import com.respectcraft.profile.CharacterAttribute;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Descricao das propriedades escaladas (Etapa 4.16.2), comum ao menu K (dica do no da arvore), ao Body & Status e ao
 * {@code /respectcraft scaling}. Todo numero vem de {@link ScalingEvaluator} (o mesmo do gameplay); aqui so ha
 * formatacao. Exemplo:
 * <pre>
 * Damage Reduction: 18% (base 10%)
 *   Scales with Charisma
 *   Maximum: 25%
 * </pre>
 */
public final class ScalingText {
    private static final String KEY = "scaling.respectcraft.";

    private ScalingText() {}

    /** Linhas de todas as propriedades de uma escala no contexto dado. */
    public static List<Component> describe(SkillScaling scaling, ScalingContext ctx) {
        List<Component> out = new ArrayList<>();
        for (ScalableProperty p : scaling.all()) out.addAll(describe(p, ctx));
        return out;
    }

    public static List<Component> describe(ScalableProperty p, ScalingContext ctx) {
        List<Component> out = new ArrayList<>();
        ScaledValue now = ScalingEvaluator.evaluate(p, ctx);
        // 1) Valor efetivo (ou o valor sob a condicao da propriedade, quando ela nao vale agora).
        ScaledValue shown = now;
        if (!now.applies() && p.condition() != null && p.condition().flag() != null) {
            shown = ScalingEvaluator.evaluate(p, ctx.with(p.condition().flag()));
        }
        MutableComponent head = Component.translatable(KEY + (shown.value() != p.base() ? "value_base" : "value"),
                SkillProperties.label(p.id()), shown.formatted(), p.format().format(ScalingEvaluator.clamp(p, p.base())));
        out.add(head.withStyle(ChatFormatting.AQUA));
        if (p.condition() != null) {
            out.add(indent(Component.translatable(KEY + (now.applies() ? "only_when" : "only_when_inactive"),
                    p.condition().describe()).withStyle(now.applies() ? ChatFormatting.GREEN : ChatFormatting.GOLD)));
        }
        // 2) Atributos responsaveis.
        Set<CharacterAttribute> attrs = p.attributes();
        if (!attrs.isEmpty()) out.add(indent(Component.translatable(KEY + "scales_with", attributeList(attrs)).withStyle(ChatFormatting.GRAY)));
        // 3) Limites.
        if (p.hasMax() && !p.terms().isEmpty()) {
            out.add(indent(Component.translatable(KEY + (shown.cappedAtMax() ? "maximum_reached" : "maximum"),
                    p.format().format(p.max())).withStyle(shown.cappedAtMax() ? ChatFormatting.YELLOW : ChatFormatting.GRAY)));
        }
        if (shown.flooredAtMin()) {
            out.add(indent(Component.translatable(KEY + "minimum_reached", p.format().format(p.min())).withStyle(ChatFormatting.YELLOW)));
        }
        // 4) Limiares e termos condicionais.
        for (ScaledValue.Contribution c : shown.contributions()) {
            ScalingTerm term = c.term();
            ScalingFormula formula = term.resolvedFormula();
            if (formula != null && !formula.thresholds().isEmpty()) {
                double x = term.input().value(ctx);
                for (ScalingFormula.Step step : formula.thresholds()) {
                    boolean reached = x >= step.atLeast();
                    double delta = term.mode() == ScalingTerm.Mode.PERCENT ? p.base() * step.value() : step.value();
                    out.add(indent(Component.translatable(KEY + (reached ? "threshold_reached" : "threshold"),
                            inputLabel(term.input()), PropertyFormat.number(step.atLeast()), p.format().formatDelta(delta))
                            .withStyle(reached ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)));
                }
            }
            if (term.condition() != null) {
                double delta = c.delta();
                if (!c.active() && term.condition().flag() != null) {
                    ScaledValue with = ScalingEvaluator.evaluate(p, ctx.with(term.condition().flag()));
                    for (ScaledValue.Contribution wc : with.contributions()) if (wc.term() == term) delta = wc.delta();
                }
                out.add(indent(Component.translatable(KEY + (c.active() ? "conditional_active" : "conditional"),
                        term.condition().describe(), p.format().formatDelta(delta))
                        .withStyle(c.active() ? ChatFormatting.GREEN : ChatFormatting.GOLD)));
            }
        }
        return out;
    }

    /** Valor curto ("18%", "3", "7.5") para linhas resumidas. */
    public static String shortValue(ScaledValue v) { return v.formatted(); }

    public static Component attributeList(Set<CharacterAttribute> attrs) {
        MutableComponent list = Component.empty();
        boolean first = true;
        for (CharacterAttribute a : attrs) {
            if (!first) list.append(", ");
            list.append(attributeName(a));
            first = false;
        }
        return list;
    }

    public static Component attributeName(CharacterAttribute a) {
        return Component.translatable("attribute.respectcraft." + a.id());
    }

    private static Component inputLabel(ScalingInput input) {
        if (input.weights().size() == 1) return attributeName(input.weights().keySet().iterator().next());
        return Component.translatable(KEY + "mixed_score", attributeList(input.attributes()));
    }

    private static Component indent(MutableComponent c) { return Component.literal("  ").append(c).withStyle(c.getStyle()); }
}
