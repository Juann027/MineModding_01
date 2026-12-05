package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * Modificador condicional (Etapa 4.14): enquanto todas as {@code conditions} valem, o stat melhora {@code bonus}
 * (fracao na direcao boa; negativo piora). E a camada "condicional" do {@link RelicMath.Breakdown}; o total fica em
 * {@code [-0,9; } {@link RelicMath#MAX_CONDITIONAL}{@code ]}.
 */
public record RelicConditionalBonus(String stat, double bonus, List<RelicCondition> conditions) {
    public static final Codec<RelicConditionalBonus> CODEC = RecordCodecBuilder.<RelicConditionalBonus>create(i -> i.group(
            Codec.STRING.fieldOf("stat").forGetter(RelicConditionalBonus::stat),
            Codec.DOUBLE.fieldOf("bonus").forGetter(RelicConditionalBonus::bonus),
            RelicCondition.CODEC.listOf().fieldOf("conditions").forGetter(RelicConditionalBonus::conditions)
    ).apply(i, RelicConditionalBonus::new)).validate(c -> c.bonus() > -0.9 && c.bonus() <= RelicMath.MAX_CONDITIONAL && !c.conditions().isEmpty()
            ? DataResult.success(c) : DataResult.error(() -> "conditional: bonus in (-0.9, " + RelicMath.MAX_CONDITIONAL + "] and at least one condition"));

    public RelicConditionalBonus { conditions = List.copyOf(conditions); }
}
