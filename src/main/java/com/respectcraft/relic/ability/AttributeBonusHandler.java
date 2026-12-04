package com.respectcraft.relic.ability;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * {@code respectcraft:attribute_bonus} (Etapa 4.14): tipo generico, so por dados. Enquanto a habilidade (passiva ou
 * alternavel) esta ativa, soma o valor efetivo de um stat a um atributo vanilla. Parametros: {@code attribute} (id do
 * atributo vanilla), {@code stat} (stat da reliquia), {@code operation} ({@code add}, {@code multiply_base},
 * {@code multiply_total}) e {@code scale} (multiplicador opcional do valor, padrao 1).
 */
final class AttributeBonusHandler implements RelicAbilityHandler {
    @Override
    public List<Modifier> modifiers(RelicAbilityContext ctx) {
        ResourceLocation id = ResourceLocation.tryParse(ctx.ability.param("attribute", ""));
        var holder = id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
        double value = ctx.stat(ctx.ability.param("stat", "")) * ctx.ability.param("scale", 1.0);
        if (holder == null || !Double.isFinite(value) || value == 0) return List.of();
        AttributeModifier.Operation op = switch (ctx.ability.param("operation", "add")) {
            case "multiply_base" -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case "multiply_total" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> AttributeModifier.Operation.ADD_VALUE;
        };
        return List.of(new Modifier(holder, value, op));
    }
}
