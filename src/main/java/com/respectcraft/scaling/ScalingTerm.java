package com.respectcraft.scaling;

import com.respectcraft.RespectCraft;
import com.respectcraft.profile.CharacterAttribute;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/**
 * Um bonus de uma propriedade (Etapa 4.16.2): entrada de atributos -> formula -> bonus, somado como valor fixo
 * ({@link Mode#FLAT}) ou como fracao da base ({@link Mode#PERCENT}: {@code 0.10} = +10% da base), opcionalmente sob
 * uma condicao. Uma propriedade pode ter quantos termos quiser (atributos diferentes, curvas diferentes).
 *
 * @param input     atributos (com pesos)
 * @param formula   curva; null quando {@code formulaId} aponta para uma formula registrada
 * @param formulaId formula registrada em {@link ScalingFormulas} (addons), ou null
 * @param mode      como o bonus entra no valor
 * @param condition so vale sob esta condicao (null = sempre)
 */
public record ScalingTerm(ScalingInput input, ScalingFormula formula, ResourceLocation formulaId, Mode mode,
                          ScalingCondition condition) {
    /** Como o resultado da formula entra no valor da propriedade. */
    public enum Mode {
        /** Soma direta: {@code valor += bonus}. */
        FLAT,
        /** Fracao da base: {@code valor += base * bonus}. */
        PERCENT
    }

    private static final Set<ResourceLocation> WARNED = ConcurrentHashMap.newKeySet();

    public ScalingTerm {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(mode, "mode");
        if (formula == null && formulaId == null) throw new IllegalArgumentException("ScalingTerm sem formula");
    }

    public static ScalingTerm flat(ScalingInput input, ScalingFormula formula) {
        return new ScalingTerm(input, formula, null, Mode.FLAT, null);
    }

    public static ScalingTerm flat(CharacterAttribute attribute, ScalingFormula formula) { return flat(ScalingInput.of(attribute), formula); }

    public static ScalingTerm percent(ScalingInput input, ScalingFormula formula) {
        return new ScalingTerm(input, formula, null, Mode.PERCENT, null);
    }

    public static ScalingTerm percent(CharacterAttribute attribute, ScalingFormula formula) { return percent(ScalingInput.of(attribute), formula); }

    /** Termo com uma formula registrada por addon ({@link ScalingFormulas#register}). */
    public static ScalingTerm custom(ScalingInput input, ResourceLocation formulaId, Mode mode) {
        return new ScalingTerm(input, null, formulaId, mode, null);
    }

    /** Copia que so vale sob {@code condition}. */
    public ScalingTerm when(ScalingCondition condition) { return new ScalingTerm(input, formula, formulaId, mode, condition); }

    /** Formula efetiva (resolvida no registro quando por id; null = desconhecida). */
    public ScalingFormula resolvedFormula() {
        if (formula != null) return formula;
        ScalingFormula f = ScalingFormulas.get(formulaId);
        if (f == null && WARNED.add(formulaId)) RespectCraft.LOGGER.warn("Formula de escala desconhecida: {}", formulaId);
        return f;
    }
}
