package com.respectcraft.anomalous;

import com.respectcraft.RespectCraft;
import com.respectcraft.registry.ModBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Agua Anomalous (Etapa 4.15.6): o mar do Time Warp. Fluido proprio (a textura classica nao cabe no tipo de fluido da
 * agua vanilla) com as propriedades da agua: nada, afoga, apaga fogo, hidrata plantas/terra arada, barcos flutuam,
 * vira fonte, espalha como a agua (4 blocos, tick 5). Esta na tag {@code minecraft:water} (pesca, cana, neblina
 * debaixo d'agua, chegada segura do Time Warp e o resto do vanilla que pergunta pela tag). O balde vazio vanilla e o
 * Anomalous pegam a fonte e devolvem o balde de agua Anomalous.
 */
public final class AnomalousFluids {
    private AnomalousFluids() {}

    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, RespectCraft.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, RespectCraft.MOD_ID);

    public static final DeferredHolder<FluidType, FluidType> WATER_TYPE = FLUID_TYPES.register("anomalous_water",
            () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid_type.respectcraft.anomalous_water")
                    .fallDistanceModifier(0F)
                    .canExtinguish(true)
                    .canConvertToSource(true)
                    .supportsBoating(true)
                    .canHydrate(true)
                    .canSwim(true)
                    .canDrown(true)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)
                    .sound(SoundActions.FLUID_VAPORIZE, SoundEvents.FIRE_EXTINGUISH)));

    public static final DeferredHolder<Fluid, FlowingFluid> WATER = FLUIDS.register("anomalous_water",
            () -> new BaseFlowingFluid.Source(properties()));
    public static final DeferredHolder<Fluid, FlowingFluid> FLOWING_WATER = FLUIDS.register("flowing_anomalous_water",
            () -> new BaseFlowingFluid.Flowing(properties()));

    public static final DeferredBlock<LiquidBlock> WATER_BLOCK = ModBlocks.BLOCKS.register("anomalous_water",
            () -> new LiquidBlock(WATER.get(), BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)));

    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(WATER_TYPE, WATER, FLOWING_WATER)
                .bucket(AnomalousItems.WATER_BUCKET)
                .block(WATER_BLOCK)
                .slopeFindDistance(4)
                .levelDecreasePerBlock(1)
                .tickRate(5)
                .explosionResistance(100F);
    }

    static void bootstrap() {}
}
