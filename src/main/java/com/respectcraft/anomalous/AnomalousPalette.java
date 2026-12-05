package com.respectcraft.anomalous;

import com.respectcraft.RespectCraft;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Paleta do Time Warp (Etapa 4.15.6): bloco vanilla -> bloco Anomalous equivalente ({@code minecraft:X} ->
 * {@code respectcraft:anomalous_X}; {@code snow_block} -> {@code anomalous_snow}), copiando as propriedades do estado
 * que existirem nos dois (porta, cama, tocha, escada...). Sem par = o proprio vanilla. Usada pelas construcoes em codigo
 * e pelo processador de estruturas {@code respectcraft:anomalous_palette} (estruturas {@code .nbt} futuras podem ser
 * feitas com blocos vanilla e saem Anomalous no Time Warp).
 */
public final class AnomalousPalette {
    private AnomalousPalette() {}

    /** Tag dos blocos proprios do Time Warp (todos os Anomalous). */
    public static final TagKey<Block> NATIVE = TagKey.create(Registries.BLOCK, RespectCraft.id("time_warp_native"));

    private static final Map<Block, Block> CACHE = new ConcurrentHashMap<>();

    public static Block block(Block vanilla) {
        return CACHE.computeIfAbsent(vanilla, v -> {
            if (v == Blocks.WATER) return AnomalousFluids.WATER_BLOCK.get();
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(v);
            if (!"minecraft".equals(id.getNamespace())) return v;
            String path = id.getPath().equals("snow_block") ? "snow" : id.getPath();
            ResourceLocation target = RespectCraft.id("anomalous_" + path);
            return BuiltInRegistries.BLOCK.containsKey(target) ? BuiltInRegistries.BLOCK.get(target) : v;
        });
    }

    public static BlockState state(Block vanilla) {
        return block(vanilla).defaultBlockState();
    }

    /** Estado vanilla -> Anomalous com as mesmas propriedades (as que existirem no bloco Anomalous). */
    public static BlockState convert(BlockState vanilla) {
        Block target = block(vanilla.getBlock());
        if (target == vanilla.getBlock()) return vanilla;
        BlockState out = target.defaultBlockState();
        for (Property<?> p : vanilla.getProperties()) out = copy(vanilla, out, p);
        return out;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
        return to.hasProperty(p) ? to.setValue(p, from.getValue(p)) : to;
    }
}
