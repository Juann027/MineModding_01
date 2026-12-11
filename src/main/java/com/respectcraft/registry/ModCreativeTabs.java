package com.respectcraft.registry;

import com.respectcraft.RespectCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Aba do mod: ovos, consumíveis, a Madeira Retorcida (Etapa 4.9) e a expansao Anomalous do Time Warp (Etapa 4.15.6). */
public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RespectCraft.MOD_ID);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> RESPECTCRAFT = TABS.register(
            "respectcraft", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.respectcraft"))
                    .icon(() -> ModItems.AGUA_VIVA_SPAWN_EGG.get().getDefaultInstance())
                    .withTabsBefore(CreativeModeTabs.TOOLS_AND_UTILITIES)
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.AGUA_VIVA_SPAWN_EGG.get());
                        output.accept(ModItems.AGUA_VIVA_FILHOTE_SPAWN_EGG.get());
                        output.accept(ModItems.STRAWBERRY_SPAWN_EGG.get());
                        output.accept(com.respectcraft.rifter.DimensionRifter.ITEM.get());
                        output.accept(com.respectcraft.rifter.DimensionRifter.DIMENSIONAL_KEY.get());
                        output.accept(com.respectcraft.relic.forge.ArcaneForge.ITEM.get());
                        for (var item : com.respectcraft.block.wood.TwistedWoodBlocks.CREATIVE_ORDER) output.accept(item.get());
                        // Etapa 4.14: reliquias de desenvolvimento so com "Operator Items" ligado (pilhas nao geradas: o
                        // servidor sorteia a copia quando ela chega ao inventario)
                        if (parameters.hasPermissions()) {
                            for (var def : com.respectcraft.relic.Relics.all()) {
                                output.accept(com.respectcraft.relic.RelicItems.template(def.id()));
                            }
                        }
                        // Etapa 4.15.6: relogio do Time Warp e a expansao Anomalous.
                        for (var item : com.respectcraft.anomalous.AnomalousItems.creative()) output.accept(item.get());
                    }).build());
    private ModCreativeTabs() {}
}
