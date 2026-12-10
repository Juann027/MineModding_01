package com.respectcraft.rifter.resonance;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;

/**
 * Pure Material Resonance resolver (Dimension Rifter Phase 2; in the self-test). Two steps:
 *
 * <ol>
 * <li>{@link #analyze}: validates the inserted materials (known, counts within limits, incompatibilities, required
 * combinations, guarantees vs restrictions) and sums their influences into property <b>modifiers</b>, archetype weights and
 * biome family bonuses. No randomness: this is what the GUI preview shows (modifiers and archetype odds).</li>
 * <li>{@link #resolve}: with a seed, draws the archetype from the odds (or the guarantee), applies the archetype base values,
 * modifiers, a small seeded variation and the constraints, then draws the biomes. The result is a {@link GenerationProfile}
 * that contains everything a generator needs and never changes afterwards.</li>
 * </ol>
 *
 * <p>Determinism: same catalog + same materials + same seed + same {@link GenerationProfile#VERSION} = the same profile, on
 * any server (only {@link SplittableRandom} and sorted iteration; no hash-order maps, no wall clock).
 */
public final class ResonanceResolver {
    private ResonanceResolver() {}

    public static final String NATIVE_PROVIDER = "respectcraft:native_experimental";
    public static final int MAX_MATERIAL_KINDS = 8;
    public static final int MAX_BIOMES = 8;
    /** Seeded variation of GENERATION terrain properties (± half of this), so seed-only profiles still differ. */
    static final double VARIATION = 0.12;
    /** Total archetype bonus at which materials and base weights count equally (resolver v2). */
    public static final double FOCUS_HALF = 1.5;
    /**
     * Salt of the seeded stream. Stays 1 when {@link GenerationProfile#VERSION} changes for a reason that does not touch
     * the draws (v2 only changed the odds), so seed-only PRC signatures keep resolving to the same archetype and numbers.
     */
    static final int STREAM_SALT = 1;

    /** Phase 1 signature archetypes (legacy {@code ProceduralSignatures.ARCHETYPES}) → Phase 2 archetypes. */
    public static final Map<String, String> LEGACY = Map.ofEntries(
            Map.entry("temperate", "respectcraft:terrestrial"), Map.entry("frozen", "respectcraft:frozen"),
            Map.entry("volcanic", "respectcraft:volcanic"), Map.entry("oceanic", "respectcraft:oceanic"),
            Map.entry("desert", "respectcraft:desert"), Map.entry("forest", "respectcraft:lush"),
            Map.entry("corrupted", "respectcraft:alien"), Map.entry("shadow", "respectcraft:barren"),
            Map.entry("blood", "respectcraft:chaotic"), Map.entry("storm", "respectcraft:mountainous"),
            Map.entry("crystalline", "respectcraft:crystalline"), Map.entry("void", "respectcraft:barren"),
            Map.entry("astral", "respectcraft:floating_islands"), Map.entry("floating_island", "respectcraft:floating_islands"),
            Map.entry("ancient_ruined", "respectcraft:archipelago"));

    /** Refusal reasons (translation key suffix {@code rifter.resonance.error.<name>}). */
    public enum Error { UNKNOWN_MATERIAL, TOO_FEW, TOO_MANY, TOO_MANY_KINDS, INCOMPATIBLE, MISSING_REQUIRED, GUARANTEE_CONFLICT, NO_ARCHETYPE }

    public record Analysis(List<GenerationProfile.MaterialAmount> materials, Map<String, Double> modifiers,
                           Map<String, Double> odds, Map<String, Double> familyBonus, Optional<String> guaranteed,
                           List<String> discovers, Error error, String errorDetail, double focus) {
        public boolean ok() { return error == null; }

        static Analysis fail(List<GenerationProfile.MaterialAmount> m, Error e, String detail) {
            return new Analysis(m, Map.of(), Map.of(), Map.of(), Optional.empty(), List.of(), e, detail, 0);
        }
    }

    /** Sums inputs into canonical amounts (sorted by material id, duplicates merged, non-positive dropped). */
    public static List<GenerationProfile.MaterialAmount> canonical(List<GenerationProfile.MaterialAmount> raw) {
        TreeMap<String, Integer> sum = new TreeMap<>();
        for (GenerationProfile.MaterialAmount m : raw) if (m.count() > 0) sum.merge(m.material(), m.count(), (a, b) -> (int) Math.min(4096L, (long) a + b));
        List<GenerationProfile.MaterialAmount> out = new ArrayList<>();
        sum.forEach((k, v) -> out.add(new GenerationProfile.MaterialAmount(k, v)));
        return List.copyOf(out);
    }

    public static Analysis analyze(ResonanceCatalog catalog, List<GenerationProfile.MaterialAmount> raw) {
        List<GenerationProfile.MaterialAmount> input = canonical(raw);
        if (input.size() > MAX_MATERIAL_KINDS) return Analysis.fail(input, Error.TOO_MANY_KINDS, String.valueOf(MAX_MATERIAL_KINDS));
        Set<String> present = new HashSet<>();
        for (GenerationProfile.MaterialAmount m : input) present.add(m.material());
        for (GenerationProfile.MaterialAmount m : input) {
            MaterialDefinition d = catalog.materials().get(m.material());
            if (d == null) return Analysis.fail(input, Error.UNKNOWN_MATERIAL, m.material());
            if (m.count() < d.quantity().min()) return Analysis.fail(input, Error.TOO_FEW, m.material() + " " + d.quantity().min());
            if (m.count() > d.quantity().max()) return Analysis.fail(input, Error.TOO_MANY, m.material() + " " + d.quantity().max());
            for (String other : d.incompatible()) if (present.contains(other)) return Analysis.fail(input, Error.INCOMPATIBLE, m.material() + " " + other);
            for (String req : d.requires()) if (!present.contains(req)) return Analysis.fail(input, Error.MISSING_REQUIRED, m.material() + " " + req);
        }
        Map<String, Double> modifiers = new TreeMap<>();
        Map<String, Double> archBonus = new TreeMap<>();
        Map<String, Double> famBonus = new TreeMap<>();
        Set<String> restrict = null;
        String guaranteed = null;
        int guaranteePriority = Integer.MIN_VALUE;
        List<String> discovers = new ArrayList<>();
        for (GenerationProfile.MaterialAmount m : input) {
            MaterialDefinition d = catalog.materials().get(m.material());
            double f = d.quantity().factor(m.count()) * d.strength();
            add(modifiers, d.influences(), f, d.contributionMin(), d.contributionMax());
            add(archBonus, d.archetypes(), f, 0, 1000);
            add(famBonus, d.biomeFamilies(), f, 0, 1000);
            for (MaterialDefinition.Synergy s : d.synergies()) {
                if (present.containsAll(s.with())) {
                    add(modifiers, s.influences(), f, d.contributionMin(), d.contributionMax());
                    add(archBonus, s.archetypes(), f, 0, 1000);
                }
            }
            if (!d.restrict().isEmpty()) {
                Set<String> r = new HashSet<>(d.restrict());
                if (restrict == null) restrict = r;
                else restrict.retainAll(r);
            }
            if (d.guarantee().isPresent() && m.count() >= d.guarantee().get().minCount()
                    && (guaranteed == null || d.priority() > guaranteePriority)) {
                guaranteed = d.guarantee().get().value();
                guaranteePriority = d.priority();
            }
            if (d.discovers().isPresent() && m.count() >= d.discovers().get().minCount()) discovers.add(d.discovers().get().value());
        }
        if (guaranteed != null && restrict != null && !restrict.contains(guaranteed)) {
            return Analysis.fail(input, Error.GUARANTEE_CONFLICT, guaranteed);
        }
        // Archetype odds (resolver v2, Phase 2.1): a mix of the base distribution (archetype weights) and the material
        // distribution (archetype bonuses of the inserted materials), weighted by the resonance focus
        // s = B / (B + FOCUS_HALF), B = total bonus. A handful of items nudges the odds; a committed recipe (B >= ~5) makes
        // its archetypes ~75–80% likely while every allowed archetype keeps a chance. v1 added the bonuses to the base
        // weights, so 64 stone + 8 obsidian still left rocky worlds at about one in three.
        Map<String, Double> base = new LinkedHashMap<>(), bonus = new LinkedHashMap<>();
        double baseTotal = 0, bonusTotal = 0;
        for (ArchetypeDefinition a : catalog.archetypes().values()) {
            if (restrict != null && !restrict.contains(a.id())) continue;
            if (guaranteed != null && !a.id().equals(guaranteed)) continue;
            double b = Math.max(0, a.weight()), x = Math.max(0, archBonus.getOrDefault(a.id(), 0.0));
            if (guaranteed != null) b = 1;
            if (b + x <= 0) continue;
            base.put(a.id(), b);
            bonus.put(a.id(), x);
            baseTotal += b;
            bonusTotal += x;
        }
        if (baseTotal + bonusTotal <= 0) return Analysis.fail(input, Error.NO_ARCHETYPE, "");
        double focus = guaranteed != null || bonusTotal <= 0 ? 0 : baseTotal <= 0 ? 1 : bonusTotal / (bonusTotal + FOCUS_HALF);
        Map<String, Double> odds = new LinkedHashMap<>();
        for (String id : base.keySet()) {
            double p = (baseTotal > 0 ? (1 - focus) * base.get(id) / baseTotal : 0) + (bonusTotal > 0 ? focus * bonus.get(id) / bonusTotal : 0);
            if (p > 0) odds.put(id, p);
        }
        return new Analysis(input, java.util.Collections.unmodifiableMap(modifiers), java.util.Collections.unmodifiableMap(odds),
                java.util.Collections.unmodifiableMap(famBonus), Optional.ofNullable(guaranteed), List.copyOf(discovers), null, "", focus);
    }

    private static void add(Map<String, Double> into, Map<String, Double> values, double factor, double lo, double hi) {
        values.forEach((k, v) -> into.merge(k, Math.max(lo, Math.min(hi, v * factor)), Double::sum));
    }

    /**
     * Resolves a profile. {@code legacyArchetype} (Phase 1 signature archetype name) applies only when no material was
     * inserted, so seed-only PRC signatures keep the archetype their Phase 1 signature showed.
     */
    public static GenerationProfile resolve(ResonanceCatalog catalog, Analysis analysis, long seed, String origin,
                                            Optional<String> legacyArchetype) {
        if (!analysis.ok()) throw new IllegalArgumentException("analysis failed: " + analysis.error());
        SplittableRandom r = new SplittableRandom(mix(seed, STREAM_SALT));
        // Always draw, so the stream position does not depend on which branch picked the archetype.
        double roll = r.nextDouble();
        String archetype = analysis.guaranteed().orElse(null);
        if (archetype == null && analysis.materials().isEmpty() && legacyArchetype.isPresent()) {
            String mapped = LEGACY.get(legacyArchetype.get());
            if (mapped != null && catalog.archetypes().containsKey(mapped)) archetype = mapped;
        }
        if (archetype == null) {
            double acc = 0;
            for (Map.Entry<String, Double> e : analysis.odds().entrySet()) {
                acc += e.getValue();
                archetype = e.getKey();
                if (roll < acc) break;
            }
        }
        ArchetypeDefinition a = catalog.archetypes().get(archetype);
        Map<String, Double> props = new TreeMap<>();
        for (ResonanceProperty p : ResonanceProperty.all()) {
            double v = a.properties().getOrDefault(p.id(), p.fallback()) + analysis.modifiers().getOrDefault(p.id(), 0.0);
            double jitter = (r.nextDouble() - 0.5) * VARIATION;
            if (p.use() == ResonanceProperty.Use.GENERATION && p.category() == ResonanceProperty.Category.TERRAIN) v += jitter;
            double[] c = a.constraints().get(p.id());
            if (c != null) v = Math.max(c[0], Math.min(c[1], v));
            props.put(p.id(), p.clamp(v));
        }
        List<GenerationProfile.BiomeEntry> biomes = pickBiomes(catalog, a, analysis.familyBonus(), props, r);
        Set<String> used = new java.util.TreeSet<>();
        used.add(a.id());
        for (GenerationProfile.MaterialAmount m : analysis.materials()) used.add(m.material());
        for (GenerationProfile.BiomeEntry b : biomes) used.add(b.family());
        return GenerationProfile.of(GenerationProfile.VERSION, seed, origin, a.id(), analysis.materials(), props, biomes, a.blocks(),
                a.nativeGeneration() ? a.provider() : "", catalog.fingerprintOf(used), Optional.empty());
    }

    static List<GenerationProfile.BiomeEntry> pickBiomes(ResonanceCatalog catalog, ArchetypeDefinition a, Map<String, Double> bonus,
                                                       Map<String, Double> props, SplittableRandom r) {
        double temp = props.getOrDefault(ResonanceProperty.TEMPERATURE, 0.5), hum = props.getOrDefault(ResonanceProperty.HUMIDITY, 0.5);
        Map<String, Double> weights = new TreeMap<>();
        Set<String> families = new java.util.TreeSet<>(a.biomeFamilies().keySet());
        families.addAll(bonus.keySet());
        for (String f : families) {
            BiomeFamily fam = catalog.families().get(f);
            if (fam == null || a.excluded().contains(f)) continue;
            double dt = temp - fam.temperature(), dh = hum - fam.humidity();
            double fit = 1.0 / (1.0 + 6.0 * (dt * dt + dh * dh));
            double w = (a.biomeFamilies().getOrDefault(f, 0.0) + bonus.getOrDefault(f, 0.0)) * fit;
            if (w > 0) weights.put(f, w);
        }
        int want = Math.max(1, Math.min(MAX_BIOMES, 1 + (int) Math.round(props.getOrDefault(ResonanceProperty.DIVERSITY, 0.3) * 7)));
        double total = 0;
        for (double w : weights.values()) total += w;
        List<GenerationProfile.BiomeEntry> out = new ArrayList<>();
        Set<String> chosen = new HashSet<>();
        for (int attempt = 0; attempt < want * 6 && out.size() < want && total > 0; attempt++) {
            double x = r.nextDouble() * total, acc = 0;
            String pick = null;
            for (Map.Entry<String, Double> e : weights.entrySet()) {
                acc += e.getValue();
                pick = e.getKey();
                if (x < acc) break;
            }
            BiomeFamily fam = catalog.families().get(pick);
            String biome = fam.biomes().get(r.nextInt(fam.biomes().size()));
            if (chosen.add(biome)) out.add(new GenerationProfile.BiomeEntry(biome, fam.id(), fam.top(), fam.filler()));
        }
        if (out.isEmpty()) out.add(new GenerationProfile.BiomeEntry("minecraft:plains", "", Optional.empty(), Optional.empty()));
        return List.copyOf(out);
    }

    static long mix(long seed, int version) {
        long h = seed * 0x9E3779B97F4A7C15L + version * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        return h ^ (h >>> 29);
    }
}
