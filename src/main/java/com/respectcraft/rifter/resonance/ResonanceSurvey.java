package com.respectcraft.rifter.resonance;

import com.respectcraft.rifter.destination.DestinationCodes;
import com.respectcraft.rifter.worldgen.RiftRegions;
import com.respectcraft.rifter.worldgen.RiftTerrain;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Statistical survey of one material selection (Dimension Rifter Phase 2.1). Pure: resolves the selection with
 * {@code samples} fixed seeds and measures each resulting terrain shape with {@link RiftTerrain} (the same code the
 * generator uses, on a coarse grid). Used by {@code /respectcraft rifter resonance survey} and the self-test. Measures what
 * the resolver and the terrain do; it says nothing about structures, gravity, stability or danger (not generated).
 */
public final class ResonanceSurvey {
    private ResonanceSurvey() {}

    public record Result(int samples, Map<String, Integer> archetypes, Map<String, Double> expected, double focus,
                         Map<String, Double> meanProperties, double land, double water, double floating, double meanGround,
                         double biomesPresent) {
        public double share(String archetype) { return samples == 0 ? 0 : archetypes.getOrDefault(archetype, 0) / (double) samples; }

        public double share(Set<String> group) {
            double s = 0;
            for (String a : group) s += share(a);
            return s;
        }

        public List<String> lines() {
            List<String> out = new ArrayList<>();
            StringBuilder b = new StringBuilder("archetypes (measured / expected):");
            archetypes.entrySet().stream().sorted((x, y) -> Integer.compare(y.getValue(), x.getValue())).forEach(e ->
                    b.append(String.format(Locale.ROOT, " %s %.0f%%/%.0f%%", short_(e.getKey()), 100.0 * e.getValue() / samples,
                            100 * expected.getOrDefault(e.getKey(), 0.0))));
            out.add(b.toString());
            StringBuilder p = new StringBuilder("mean properties:");
            meanProperties.forEach((k, v) -> p.append(String.format(Locale.ROOT, " %s %.2f", k, v)));
            out.add(p.toString());
            out.add(String.format(Locale.ROOT, "terrain: land %.1f%% sea %.1f%% floating %.1f%% mean ground y %.1f, biomes present %.2f",
                    land, water, floating, meanGround, biomesPresent));
            return out;
        }

        public String summary() {
            var top = archetypes.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);
            return top == null ? "no samples" : String.format(Locale.ROOT, "focus %.0f%%, most common %s %.0f%% (expected %.0f%%)", focus * 100,
                    short_(top.getKey()), 100.0 * top.getValue() / samples, 100 * expected.getOrDefault(top.getKey(), 0.0));
        }

        static String short_(String id) { return id.startsWith("respectcraft:") ? id.substring(13) : id; }
    }

    static final String[] TRACKED = {ResonanceProperty.ELEVATION, ResonanceProperty.WATER, ResonanceProperty.MOUNTAINS,
            ResonanceProperty.FLOATING, ResonanceProperty.DIVERSITY, ResonanceProperty.ORES, ResonanceProperty.DENSITY,
            ResonanceProperty.HOSTILITY, ResonanceProperty.TEMPERATURE};

    /** Seed of sample {@code i} (stable, spread over the 35-bit seed space). */
    public static long seed(int i) {
        long z = (i + 1) * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        return (z ^ (z >>> 31)) & DestinationCodes.SEED_MASK;
    }

    public static Result run(ResonanceCatalog catalog, ResonanceResolver.Analysis analysis, int samples) {
        return run(catalog, analysis, samples, 32);
    }

    public static Result run(ResonanceCatalog catalog, ResonanceResolver.Analysis analysis, int samples, int step) {
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, Double> sums = new LinkedHashMap<>();
        for (String t : TRACKED) sums.put(t, 0.0);
        double land = 0, water = 0, floating = 0, ground = 0, biomes = 0;
        int grounded = 0;
        for (int i = 0; i < samples; i++) {
            GenerationProfile p = ResonanceResolver.resolve(catalog, analysis, seed(i), GenerationProfile.ORIGIN_SEED, Optional.empty());
            counts.merge(p.archetype(), 1, Integer::sum);
            for (String t : TRACKED) sums.merge(t, p.get(t), Double::sum);
            RiftTerrain terrain = new RiftTerrain(p, 0);
            double[] sv = terrain.survey(step);
            land += sv[0];
            water += sv[1];
            floating += sv[2];
            if (sv[0] + sv[1] > 0) {
                ground += sv[3];
                grounded++;
            }
            Set<Integer> present = new HashSet<>();
            for (int dx = -RiftRegions.LAND_RADIUS; dx <= RiftRegions.LAND_RADIUS; dx += step * 2) {
                for (int dz = -RiftRegions.LAND_RADIUS; dz <= RiftRegions.LAND_RADIUS; dz += step * 2) present.add(terrain.biomeIndex(dx, dz));
            }
            biomes += present.size();
        }
        int n = Math.max(1, samples);
        Map<String, Double> means = new LinkedHashMap<>();
        sums.forEach((k, v) -> means.put(k.substring(k.indexOf('.') + 1), v / n));
        return new Result(samples, counts, analysis.odds(), analysis.focus(), means, land / n, water / n, floating / n,
                grounded == 0 ? 0 : ground / grounded, biomes / n);
    }
}
