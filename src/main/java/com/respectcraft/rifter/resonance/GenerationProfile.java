package com.respectcraft.rifter.resonance;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The resolved, immutable instructions for one procedural destination (Dimension Rifter Phase 2). Everything a provider
 * needs is <b>inside</b> the profile (seed, archetype, numeric properties, chosen biomes, surface palette): generation never
 * reads the current material or archetype data again, so a datapack that rebalances materials can never change an
 * existing destination. Saved once in the world registry ({@code RiftProfileStore}); journals keep only the id.
 *
 * <p>Separate from the raw player input ({@link #materials} is a copy kept for the journal and the recipe), from the
 * material definitions ({@link #fingerprint} = hash of the definitions that were used, to tell whether a recipe would
 * resolve the same elsewhere), from the destination identity (its code/id) and from the physical region (allocated later).
 *
 * <p>{@link #version} is the <b>resolver</b> version: how player inputs became these numbers (1 = Phase 2; 2 = Phase 2.1,
 * archetype odds weighted by the resonance focus). It never changes a stored profile, only how a portable recipe (PRC seed
 * + materials) resolves. The <b>terrain</b> algorithm that turns a profile into blocks is versioned separately, per
 * allocated region ({@code RiftProfileStore.Stored#algorithm}, {@code RiftTerrain#ALGORITHM}). Field names are persistent ids.
 */
public record GenerationProfile(int version, long seed, String origin, String archetype, List<MaterialAmount> materials,
                                Map<String, Double> properties, List<BiomeEntry> biomes, Map<String, String> blocks,
                                String provider, String fingerprint, Optional<String> preset) {
    public static final int VERSION = 2;
    public static final String ORIGIN_RANDOM = "random", ORIGIN_SEED = "seed", ORIGIN_SIGNATURE = "signature";

    public record MaterialAmount(String material, int count) {
        public static final Codec<MaterialAmount> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("material").forGetter(MaterialAmount::material),
                Codec.intRange(1, 4096).fieldOf("count").forGetter(MaterialAmount::count)).apply(i, MaterialAmount::new));
    }

    /** A chosen biome with the surface override of its family (empty = the archetype palette). */
    public record BiomeEntry(String biome, String family, Optional<String> top, Optional<String> filler) {
        public static final Codec<BiomeEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("biome").forGetter(BiomeEntry::biome),
                Codec.STRING.optionalFieldOf("family", "").forGetter(BiomeEntry::family),
                Codec.STRING.optionalFieldOf("top").forGetter(BiomeEntry::top),
                Codec.STRING.optionalFieldOf("filler").forGetter(BiomeEntry::filler)).apply(i, BiomeEntry::new));
    }

    public static final Codec<GenerationProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("version").forGetter(GenerationProfile::version),
            Codec.LONG.fieldOf("seed").forGetter(GenerationProfile::seed),
            Codec.STRING.optionalFieldOf("origin", ORIGIN_RANDOM).forGetter(GenerationProfile::origin),
            Codec.STRING.fieldOf("archetype").forGetter(GenerationProfile::archetype),
            MaterialAmount.CODEC.listOf().optionalFieldOf("materials", List.of()).forGetter(GenerationProfile::materials),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("properties", Map.of()).forGetter(GenerationProfile::properties),
            BiomeEntry.CODEC.listOf().optionalFieldOf("biomes", List.of()).forGetter(GenerationProfile::biomes),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("blocks", Map.of()).forGetter(GenerationProfile::blocks),
            Codec.STRING.optionalFieldOf("provider", "").forGetter(GenerationProfile::provider),
            Codec.STRING.optionalFieldOf("fingerprint", "").forGetter(GenerationProfile::fingerprint),
            Codec.STRING.optionalFieldOf("preset").forGetter(GenerationProfile::preset)
    ).apply(i, GenerationProfile::of));

    /** Canonical constructor path: sorted maps, immutable lists, finite clamped numbers. */
    public static GenerationProfile of(int version, long seed, String origin, String archetype, List<MaterialAmount> materials,
                                       Map<String, Double> properties, List<BiomeEntry> biomes, Map<String, String> blocks,
                                       String provider, String fingerprint, Optional<String> preset) {
        TreeMap<String, Double> props = new TreeMap<>();
        properties.forEach((k, v) -> props.put(k, v == null || !Double.isFinite(v) ? 0.0 : round(v)));
        List<MaterialAmount> mats = new ArrayList<>(materials);
        mats.sort(java.util.Comparator.comparing(MaterialAmount::material));
        return new GenerationProfile(version, seed, origin, archetype, List.copyOf(mats), java.util.Collections.unmodifiableMap(props),
                List.copyOf(biomes), java.util.Collections.unmodifiableMap(new TreeMap<>(blocks)), provider, fingerprint, preset);
    }

    /** Four decimals: every stored number is already rounded, so a save/load round trip is exact. */
    public static double round(double v) { return Math.round(v * 10000.0) / 10000.0; }

    public double get(String property) {
        Double v = properties.get(property);
        if (v != null) return v;
        ResonanceProperty p = ResonanceProperty.get(property);
        return p == null ? 0 : p.fallback();
    }

    public String block(String slot, String fallback) { return blocks.getOrDefault(slot, fallback); }

    /** Deterministic text of everything that defines the destination (identity hash input). */
    public String canonical() {
        StringBuilder b = new StringBuilder(256);
        b.append(version).append('|').append(seed).append('|').append(origin).append('|').append(archetype).append('|');
        for (MaterialAmount m : materials) b.append(m.material()).append('*').append(m.count()).append(',');
        b.append('|');
        properties.forEach((k, v) -> b.append(k).append('=').append(String.format(Locale.ROOT, "%.4f", v)).append(','));
        b.append('|');
        for (BiomeEntry e : biomes) b.append(e.biome()).append('/').append(e.family()).append('/').append(e.top().orElse(""))
                .append('/').append(e.filler().orElse("")).append(',');
        b.append('|');
        blocks.forEach((k, v) -> b.append(k).append('=').append(v).append(','));
        b.append('|').append(provider).append('|').append(fingerprint).append('|').append(preset.orElse(""));
        return b.toString();
    }

    /** 64-bit FNV-1a + finalizer of {@link #canonical()}. Stable across JVMs (no String.hashCode). */
    public long identityHash() { return hash64(canonical()); }

    public static long hash64(String s) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x100000001b3L;
        }
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return h;
    }
}
