package com.respectcraft.relic.ability;

import com.respectcraft.relic.RelicCooldowns;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicService;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * {@code respectcraft:timed_buff} (Etapa 4.18.1): tipo generico, so por dados, e o exemplo do SNAPSHOT de ativacao. Na
 * tecla, le UMA vez o valor efetivo de {@code stat} (todas as camadas: rolagem, progresso, especializacao, escala pelos
 * atributos, condicionais, sinergias) e a duracao de {@code duration_stat} (segundos) e os fixa; enquanto dura, o
 * modificador do atributo vanilla usa o valor fixado — trocar equipamento ou atributos no meio NAO muda o efeito (o
 * equipamento so o encerra: desequipar a reliquia tira o modificador). Parametros: {@code attribute}, {@code stat},
 * {@code duration_stat}, {@code operation} ({@code add}/{@code multiply_base}/{@code multiply_total}), {@code scale}.
 * Estado transitorio (some no logout/morte, como o resto do {@code RelicRuntime}).
 */
final class TimedBuffHandler implements RelicAbilityHandler {
    @Override
    public RelicRules.Result activate(RelicAbilityContext ctx) {
        double amount = ctx.stat(ctx.ability.param("stat", "")) * ctx.ability.param("scale", 1.0);
        double seconds = ctx.stat(ctx.ability.param("duration_stat", ""));
        if (!Double.isFinite(amount) || !Double.isFinite(seconds) || seconds <= 0) return RelicRules.Result.NOT_ACTIVE;
        ctx.runtime().put(ctx.key("amount"), amount);
        ctx.runtime().put(ctx.key("until"), (double) (ctx.now() + RelicCooldowns.ticks(seconds)));
        RelicService.refreshModifiers(ctx.player);
        return RelicRules.Result.OK;
    }

    @Override
    public List<Modifier> modifiers(RelicAbilityContext ctx) {
        double until = ctx.runtime().get(ctx.key("until"), 0);
        if (until <= ctx.now()) return List.of();
        double amount = ctx.runtime().get(ctx.key("amount"), 0);
        ResourceLocation id = ResourceLocation.tryParse(ctx.ability.param("attribute", ""));
        var holder = id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
        if (holder == null || amount == 0) return List.of();
        AttributeModifier.Operation op = switch (ctx.ability.param("operation", "add")) {
            case "multiply_base" -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case "multiply_total" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> AttributeModifier.Operation.ADD_VALUE;
        };
        return List.of(new Modifier(holder, amount, op));
    }

    @Override
    public void tick(RelicAbilityContext ctx) {
        double until = ctx.runtime().get(ctx.key("until"), 0);
        if (until > 0 && until <= ctx.now()) {
            ctx.runtime().values.remove(ctx.key("until"));
            ctx.runtime().values.remove(ctx.key("amount"));
            RelicService.refreshModifiers(ctx.player);
        }
    }

    @Override
    public void unequipped(RelicAbilityContext ctx) {
        ctx.runtime().values.remove(ctx.key("until"));
        ctx.runtime().values.remove(ctx.key("amount"));
    }
}
