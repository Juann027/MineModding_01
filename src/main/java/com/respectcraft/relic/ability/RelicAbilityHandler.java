package com.respectcraft.relic.ability;

import com.respectcraft.relic.RelicRules;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * Comportamento de um tipo de habilidade de reliquia (Etapa 4.14), registrado em {@link RelicAbilityTypes}. O framework
 * ({@code RelicService}/{@code RelicEffects}) decide QUANDO chamar: so para reliquias equipadas, habilidade desbloqueada,
 * condicoes valendo, fora de cena de finalizacao; recarga e cargas sao conferidas e gastas por ele. O handler so faz a
 * mecanica, le valores pelo {@link RelicAbilityContext} (ja com escala, progresso, condicionais, sinergias e empilhamento)
 * e nunca registra eventos, pacotes ou persistencia proprios.
 */
public interface RelicAbilityHandler {
    /** Modificador de atributo vanilla pedido por uma habilidade passiva/alternavel (id e limpeza sao do framework). */
    record Modifier(Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {}

    /** Passivas/alternaveis: modificadores enquanto ativa. Reavaliado ao mudar o equipamento e a cada 10 ticks se condicional. */
    default List<Modifier> modifiers(RelicAbilityContext ctx) { return List.of(); }

    /** Processamento periodico limitado (a cada 10 ticks, so reliquias equipadas). */
    default void tick(RelicAbilityContext ctx) {}

    /** Reativas: o evento do gatilho declarado. A recarga ja foi conferida; chame {@code ctx.startCooldown()} ao agir. */
    default void react(RelicAbilityContext ctx, RelicTrigger trigger) {}

    /** Ativas: a tecla. Recarga/cargas ja conferidas; devolva OK para o framework gastar a carga/iniciar a recarga. */
    default RelicRules.Result activate(RelicAbilityContext ctx) { return RelicRules.Result.NOT_ACTIVE; }

    /** Chamado quando a reliquia sai do equipamento (limpeza de estado transitorio do handler). */
    default void unequipped(RelicAbilityContext ctx) {}
}
