package com.respectcraft.rifter.worldgen;

import com.mojang.serialization.MapCodec;
import com.respectcraft.RespectCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registration and lifecycle of the native experimental provider (Dimension Rifter Phase 2). The level
 * {@code respectcraft:rift_experimental} is ordinary data ({@code data/respectcraft/dimension/rift_experimental.json});
 * only the generator/biome-source codecs are registered here (standard registries, before world load). When the level
 * loads, its generator is attached to the world's {@link RiftProfileStore} region table.
 */
public final class RiftWorldgen {
    private RiftWorldgen() {}

    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, RespectCraft.id("rift_experimental"));

    static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, RespectCraft.MOD_ID);
    static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, RespectCraft.MOD_ID);

    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<RiftChunkGenerator>> GENERATOR =
            GENERATORS.register("rift", () -> RiftChunkGenerator.CODEC);
    public static final DeferredHolder<MapCodec<? extends BiomeSource>, MapCodec<RiftBiomeSource>> BIOME_SOURCE =
            BIOME_SOURCES.register("rift", () -> RiftBiomeSource.CODEC);

    public static void register(IEventBus modBus) {
        GENERATORS.register(modBus);
        BIOME_SOURCES.register(modBus);
    }

    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.getChunkSource().getGenerator() instanceof RiftChunkGenerator gen) {
            RiftProfileStore store = RiftProfileStore.get(level.getServer());
            // Before any chunk of the level is generated: regions whose footprint already has chunks on disk are never
            // handed out again, even if the saved touched set was lost (unreadable store, restored backup).
            int reserved = store.reserveGenerated(RiftRegionFiles.regionsWithChunks(level.getServer()));
            gen.attach(store.table());
            RiftProfileStore.Report r = store.report(Integer.MAX_VALUE);
            RespectCraft.LOGGER.info("RespectCraft rift level {} attached: {} profiles, {} allocated, {} touched ({} reserved from region files), {} quarantined",
                    level.dimension().location(), r.profiles(), r.allocated(), r.touched(), reserved, r.quarantined().size());
        }
    }
}
