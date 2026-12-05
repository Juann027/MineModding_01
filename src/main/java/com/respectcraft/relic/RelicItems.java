package com.respectcraft.relic;

import com.respectcraft.registry.ModDataComponents;
import com.respectcraft.registry.ModItems;
import net.minecraft.world.item.ItemStack;

/** Ponte pilha <-> copia (Etapa 4.14). A copia vive no Data Component {@code respectcraft:relic} do item {@code respectcraft:relic}. */
public final class RelicItems {
    private RelicItems() {}

    public static RelicInstance instance(ItemStack stack) {
        return stack == null || stack.isEmpty() || !stack.is(ModItems.RELIC.get()) ? null : stack.get(ModDataComponents.RELIC.get());
    }

    public static boolean isRelic(ItemStack stack) { return stack != null && !stack.isEmpty() && stack.is(ModItems.RELIC.get()); }

    public static ItemStack stack(RelicInstance instance) {
        ItemStack stack = new ItemStack(ModItems.RELIC.get());
        stack.set(ModDataComponents.RELIC.get(), instance);
        return stack;
    }

    /** Pilha ainda nao gerada (so o tipo): o servidor gera a copia quando ela chega ao jogador. */
    public static ItemStack template(net.minecraft.resources.ResourceLocation definition) {
        ItemStack stack = new ItemStack(ModItems.RELIC.get());
        stack.set(ModDataComponents.RELIC_TEMPLATE.get(), definition);
        return stack;
    }

    public static RelicDefinition definition(ItemStack stack) {
        RelicInstance r = instance(stack);
        if (r != null) return Relics.get(r.definition());
        return stack != null && !stack.isEmpty() ? Relics.get(stack.get(ModDataComponents.RELIC_TEMPLATE.get())) : null;
    }
}
