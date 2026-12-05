package com.respectcraft.anomalous;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.dispenser.BoatDispenseItemBehavior;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Expansao Anomalous do Time Warp (Etapa 4.15.6), parte comum: registros, fornalha no tipo vanilla, enxada na terra
 * Anomalous, inflamabilidade e barco no dispensador. Receitas, drops, tags e combustiveis sao dados
 * ({@code tools/anomalous/make_content.py}); texturas sao geradas no cliente ({@code client.anomalous}).
 */
public final class Anomalous {
    private Anomalous() {}

    public static void register(IEventBus modBus) {
        AnomalousBlocks.bootstrap();
        AnomalousFluids.bootstrap();
        AnomalousItems.bootstrap();
        AnomalousFluids.FLUID_TYPES.register(modBus);
        AnomalousFluids.FLUIDS.register(modBus);
        AnomalousMaterials.ARMOR_MATERIALS.register(modBus);
        modBus.addListener(Anomalous::onBlockEntityValidBlocks);
        modBus.addListener(Anomalous::onCommonSetup);
        NeoForge.EVENT_BUS.addListener(Anomalous::onToolModification);
    }

    private static void onBlockEntityValidBlocks(BlockEntityTypeAddBlocksEvent event) {
        event.modify(BlockEntityType.FURNACE, AnomalousBlocks.FURNACE.get());
    }

    /** Qualquer enxada: terra/grama Anomalous -> terra arada Anomalous (o mapa vanilla so conhece os blocos vanilla). */
    private static void onToolModification(BlockEvent.BlockToolModificationEvent event) {
        if (event.getItemAbility() != ItemAbilities.HOE_TILL) return;
        BlockState state = event.getState();
        if (!state.is(AnomalousBlocks.DIRT.get()) && !state.is(AnomalousBlocks.GRASS_BLOCK.get())) return;
        if (!event.getLevel().getBlockState(event.getPos().above()).isAir()) return;
        event.setFinalState(AnomalousBlocks.FARMLAND.get().defaultBlockState());
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            FireBlock fire = (FireBlock) Blocks.FIRE;
            for (Supplier<? extends Block> b : List.<Supplier<? extends Block>>of(AnomalousBlocks.OAK_LOG, AnomalousBlocks.OAK_WOOD)) {
                fire.setFlammable(b.get(), 5, 5);
            }
            for (Supplier<? extends Block> b : List.<Supplier<? extends Block>>of(AnomalousBlocks.OAK_PLANKS, AnomalousBlocks.OAK_STAIRS,
                    AnomalousBlocks.OAK_SLAB, AnomalousBlocks.OAK_FENCE, AnomalousBlocks.OAK_FENCE_GATE)) {
                fire.setFlammable(b.get(), 5, 20);
            }
            fire.setFlammable(AnomalousBlocks.OAK_LEAVES.get(), 30, 60);
            fire.setFlammable(AnomalousBlocks.RED_WOOL.get(), 30, 60);
            fire.setFlammable(AnomalousBlocks.COAL_BLOCK.get(), 5, 5);
            for (Supplier<? extends Block> b : List.<Supplier<? extends Block>>of(AnomalousBlocks.SHORT_GRASS, AnomalousBlocks.TALL_GRASS,
                    AnomalousBlocks.DANDELION, AnomalousBlocks.POPPY, AnomalousBlocks.DEAD_BUSH)) {
                fire.setFlammable(b.get(), 60, 100);
            }
            DispenserBlock.registerBehavior(AnomalousItems.OAK_BOAT.get(), new BoatDispenseItemBehavior(AnomalousEnumParams.BOAT.getValue()));
        });
    }
}
