package com.respectcraft.rifter.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Biome source of the experimental rift level (Dimension Rifter Phase 2): each allocated region shows the biomes its
 * profile chose, laid out by {@link RiftTerrain#biomeIndex}; everything else is {@code default} (an empty biome). The set
 * of possible biomes is fixed in the dimension JSON ({@code biomes}); a profile biome outside that set falls back to the
 * first listed biome instead of failing. Region data comes from the attached {@link RiftRegionTable}.
 */
public final class RiftBiomeSource extends BiomeSource {
    public static final MapCodec<RiftBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("biomes").forGetter(s -> s.biomes),
            Biome.CODEC.fieldOf("default").forGetter(s -> s.fallback)).apply(i, RiftBiomeSource::new));

    final HolderSet<Biome> biomes;
    final Holder<Biome> fallback;
    private final Map<String, Holder<Biome>> byId = new HashMap<>();
    private volatile RiftRegionTable table = new RiftRegionTable();

    public RiftBiomeSource(HolderSet<Biome> biomes, Holder<Biome> fallback) {
        this.biomes = biomes;
        this.fallback = fallback;
        for (Holder<Biome> h : biomes) h.unwrapKey().ifPresent(k -> byId.put(k.location().toString(), h));
    }

    void attach(RiftRegionTable table) { this.table = table; }

    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(Stream.of(fallback), biomes.stream()).distinct();
    }

    /** Biome holder of a profile entry (first listed biome when the id is not in the dimension's set). */
    Holder<Biome> holder(String id) {
        Holder<Biome> h = byId.get(id);
        if (h != null) return h;
        return biomes.size() > 0 ? biomes.get(0) : fallback;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, Climate.Sampler sampler) {
        int x = qx << 2, z = qz << 2;
        // Same atomic resolution as the chunk generator: biomes are computed before the noise step, so a region allocated in
        // between could otherwise give one chunk void biomes and terrain blocks.
        RiftTerrain t = table.resolve(RiftRegions.indexOf(x, z), x, z);
        if (t == null || RiftRegions.falloff(x, z, t.region) <= 0) return fallback;
        return holder(t.profile.biomes().get(t.biomeIndex(x, z)).biome());
    }
}
