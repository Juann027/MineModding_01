package com.respectcraft.anomalous;

import java.util.function.Supplier;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;

/**
 * Parametros de {@code Boat.Type.RESPECTCRAFT_ANOMALOUS_OAK} (META-INF/enumextensions.json), como o barco da Madeira
 * Retorcida: classe separada que o carregador le cedo; os Suppliers so resolvem depois do registro. O nome
 * {@code respectcraft:anomalous_oak} escolhe a textura {@code textures/entity/boat/anomalous_oak.png} (servida pelo
 * pacote de texturas Anomalous do cliente, a partir do barco de carvalho da instalacao).
 */
public final class AnomalousEnumParams {
    @SuppressWarnings("unchecked")
    public static final EnumProxy<Boat.Type> BOAT = new EnumProxy<>(
            Boat.Type.class,
            (Supplier<Block>) () -> AnomalousBlocks.OAK_PLANKS.get(),
            "respectcraft:anomalous_oak",
            (Supplier<Item>) () -> AnomalousItems.OAK_BOAT.get(),
            (Supplier<Item>) () -> AnomalousItems.OAK_BOAT.get(),
            (Supplier<Item>) () -> AnomalousItems.STICK.get(),
            false);

    private AnomalousEnumParams() {}
}
