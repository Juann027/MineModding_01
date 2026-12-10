package com.respectcraft.rifter.resonance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Immutable catalog of the Material Resonance data (Dimension Rifter Phase 2): materials, archetypes and biome families.
 * Pure parsing and validation (Gson trees in, records out; no Minecraft classes), used by the reload listener
 * ({@code RifterResonance}) and by the self-test with in-memory JSON.
 *
 * <p>Validation refuses a whole file (with a message) and never loads it half-broken: unknown property ids, NaN/infinite or
 * out-of-range numbers, negative weights, unknown curves, empty matchers, archetypes without biome families, unknown
 * archetype references in guarantees/restrictions. Cross references to <i>other materials</i> (incompatible/requires/
 * synergies) may name materials that are absent (addons): they are simply never satisfied.
 *
 * <p>{@link #fingerprint(String)} = hash of a definition's canonical JSON, so a profile can record exactly which definitions
 * produced it.
 */
public record ResonanceCatalog(Map<String, MaterialDefinition> materials, Map<String, ArchetypeDefinition> archetypes,
                               Map<String, BiomeFamily> families, Map<String, String> fingerprints, List<String> errors) {
    public static final ResonanceCatalog EMPTY = new ResonanceCatalog(Map.of(), Map.of(), Map.of(), Map.of(), List.of());
    static final double MAX_ABS = 10.0;
    public static final int MAX_DEFINITIONS = 1024;

    public String fingerprint(String id) { return fingerprints.getOrDefault(id, "-"); }

    public static ResonanceCatalog parse(Map<String, JsonElement> materials, Map<String, JsonElement> archetypes,
                                         Map<String, JsonElement> families) {
        List<String> errors = new ArrayList<>();
        Map<String, String> prints = new TreeMap<>();
        Map<String, BiomeFamily> fam = new TreeMap<>();
        for (String id : sorted(families)) {
            try {
                fam.put(id, family(id, families.get(id).getAsJsonObject()));
                prints.put(id, hex(GenerationProfile.hash64(canonical(families.get(id)))));
            } catch (RuntimeException e) {
                errors.add("biome family " + id + ": " + e.getMessage());
            }
        }
        Map<String, ArchetypeDefinition> arch = new TreeMap<>();
        for (String id : sorted(archetypes)) {
            try {
                ArchetypeDefinition a = archetype(id, archetypes.get(id).getAsJsonObject());
                for (String f : a.biomeFamilies().keySet()) if (!fam.containsKey(f)) throw new IllegalArgumentException("unknown biome family " + f);
                arch.put(id, a);
                prints.put(id, hex(GenerationProfile.hash64(canonical(archetypes.get(id)))));
            } catch (RuntimeException e) {
                errors.add("archetype " + id + ": " + e.getMessage());
            }
        }
        Map<String, MaterialDefinition> mats = new TreeMap<>();
        for (String id : sorted(materials)) {
            try {
                MaterialDefinition m = material(id, materials.get(id).getAsJsonObject());
                for (String a : m.archetypes().keySet()) if (!arch.containsKey(a)) throw new IllegalArgumentException("unknown archetype " + a);
                for (String a : m.restrict()) if (!arch.containsKey(a)) throw new IllegalArgumentException("unknown archetype " + a);
                if (m.guarantee().isPresent() && !arch.containsKey(m.guarantee().get().value())) {
                    throw new IllegalArgumentException("unknown guaranteed archetype " + m.guarantee().get().value());
                }
                for (String f : m.biomeFamilies().keySet()) if (!fam.containsKey(f)) throw new IllegalArgumentException("unknown biome family " + f);
                mats.put(id, m);
                prints.put(id, hex(GenerationProfile.hash64(canonical(materials.get(id)))));
            } catch (RuntimeException e) {
                errors.add("material " + id + ": " + e.getMessage());
            }
        }
        if (mats.size() + arch.size() + fam.size() > MAX_DEFINITIONS) errors.add("more than " + MAX_DEFINITIONS + " resonance definitions");
        return new ResonanceCatalog(java.util.Collections.unmodifiableMap(mats), java.util.Collections.unmodifiableMap(arch),
                java.util.Collections.unmodifiableMap(fam), java.util.Collections.unmodifiableMap(prints), List.copyOf(errors));
    }

    private static List<String> sorted(Map<String, JsonElement> m) {
        List<String> ids = new ArrayList<>(m.keySet());
        ids.sort(Comparator.naturalOrder());
        return ids;
    }

    // ---- per kind ---------------------------------------------------------------------------------------------------

    static BiomeFamily family(String id, JsonObject o) {
        List<String> biomes = strings(o, "biomes", true);
        if (biomes.isEmpty()) throw new IllegalArgumentException("biomes is empty");
        if (biomes.size() > 32) throw new IllegalArgumentException("more than 32 biomes");
        Optional<String> top = Optional.empty(), filler = Optional.empty();
        if (o.has("surface")) {
            JsonObject s = o.getAsJsonObject("surface");
            top = optString(s, "top");
            filler = optString(s, "filler");
        }
        return new BiomeFamily(id, biomes, unit(o, "temperature", 0.5), unit(o, "humidity", 0.5), top, filler);
    }

    static ArchetypeDefinition archetype(String id, JsonObject o) {
        String name = string(o, "name", "rifter.archetype." + id.substring(id.indexOf(':') + 1).replace('/', '.'));
        String art = string(o, "art", "destinations/unknown");
        double weight = number(o, "weight", 1.0, 0, 1000);
        String generation = string(o, "generation", ArchetypeDefinition.PROFILE_ONLY);
        if (!generation.equals(ArchetypeDefinition.NATIVE) && !generation.equals(ArchetypeDefinition.PROFILE_ONLY)) {
            throw new IllegalArgumentException("generation must be native or profile_only");
        }
        Map<String, Double> props = properties(o, "properties", true);
        Map<String, double[]> constraints = new TreeMap<>();
        if (o.has("constraints")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("constraints").entrySet()) {
                property(e.getKey());
                JsonArray a = e.getValue().getAsJsonArray();
                if (a.size() != 2) throw new IllegalArgumentException("constraint " + e.getKey() + " must be [min, max]");
                double lo = finite(a.get(0).getAsDouble(), e.getKey()), hi = finite(a.get(1).getAsDouble(), e.getKey());
                if (lo > hi) throw new IllegalArgumentException("constraint " + e.getKey() + " min > max");
                constraints.put(e.getKey(), new double[]{lo, hi});
            }
        }
        Map<String, Double> families = weights(o, "biome_families");
        if (families.isEmpty()) throw new IllegalArgumentException("biome_families is empty");
        Map<String, String> blocks = new TreeMap<>();
        if (o.has("blocks")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("blocks").entrySet()) {
                if (!List.of("top", "filler", "stone", "deep", "fluid").contains(e.getKey())) {
                    throw new IllegalArgumentException("unknown block slot " + e.getKey());
                }
                blocks.put(e.getKey(), e.getValue().getAsString());
            }
        }
        return new ArchetypeDefinition(id, name, art, weight, generation, props, constraints, families,
                strings(o, "excluded_families", false), blocks, strings(o, "creatures", false), strings(o, "structures", false),
                string(o, "provider", "respectcraft:native_experimental"));
    }

    static MaterialDefinition material(String id, JsonObject o) {
        List<String> items = strings(o, "items", false), tags = strings(o, "tags", false);
        if (items.isEmpty() && tags.isEmpty()) throw new IllegalArgumentException("needs items or tags");
        MaterialDefinition.Quantity q = MaterialDefinition.Quantity.DEFAULT;
        if (o.has("quantity")) {
            JsonObject qo = o.getAsJsonObject("quantity");
            MaterialDefinition.Curve curve;
            try {
                curve = MaterialDefinition.Curve.valueOf(string(qo, "curve", "diminishing").toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("unknown curve " + string(qo, "curve", ""));
            }
            double ref = number(qo, "reference", 16, 0.001, 4096);
            int min = (int) number(qo, "min", 1, 1, 4096), max = (int) number(qo, "max", 64, 1, 4096);
            if (min > max) throw new IllegalArgumentException("quantity min > max");
            q = new MaterialDefinition.Quantity(curve, ref, min, max);
        }
        double cmin = -MAX_ABS, cmax = MAX_ABS;
        if (o.has("contribution")) {
            JsonObject c = o.getAsJsonObject("contribution");
            cmin = number(c, "min", -MAX_ABS, -MAX_ABS, MAX_ABS);
            cmax = number(c, "max", MAX_ABS, -MAX_ABS, MAX_ABS);
            if (cmin > cmax) throw new IllegalArgumentException("contribution min > max");
        }
        List<MaterialDefinition.Synergy> synergies = new ArrayList<>();
        if (o.has("synergies")) {
            for (JsonElement e : o.getAsJsonArray("synergies")) {
                JsonObject s = e.getAsJsonObject();
                List<String> with = strings(s, "with", true);
                if (with.isEmpty()) throw new IllegalArgumentException("synergy without 'with'");
                synergies.add(new MaterialDefinition.Synergy(with, properties(s, "influences", false), weights(s, "archetypes")));
            }
        }
        return new MaterialDefinition(id, items, tags, string(o, "category", "misc"), (int) number(o, "priority", 0, -1000, 1000),
                number(o, "strength", 1.0, 0, 100), q, properties(o, "influences", false), weights(o, "archetypes"),
                weights(o, "biome_families"), cmin, cmax, strings(o, "incompatible", false), strings(o, "requires", false),
                List.copyOf(synergies), threshold(o, "guarantee", "archetype"), strings(o, "restrict_archetypes", false),
                threshold(o, "discovers", "destination"));
    }

    // ---- helpers ----------------------------------------------------------------------------------------------------

    static Optional<MaterialDefinition.Threshold> threshold(JsonObject o, String key, String valueKey) {
        if (!o.has(key)) return Optional.empty();
        JsonObject t = o.getAsJsonObject(key);
        String v = string(t, valueKey, "");
        if (v.isEmpty()) throw new IllegalArgumentException(key + " needs " + valueKey);
        return Optional.of(new MaterialDefinition.Threshold(v, (int) number(t, "min_count", 1, 1, 4096)));
    }

    static ResonanceProperty property(String id) {
        ResonanceProperty p = ResonanceProperty.get(id);
        if (p == null) throw new IllegalArgumentException("unknown property " + id);
        return p;
    }

    /** Property map; {@code absolute} = values are base values (inside the property range), else deltas (|v| ≤ 10). */
    static Map<String, Double> properties(JsonObject o, String key, boolean absolute) {
        Map<String, Double> out = new TreeMap<>();
        if (!o.has(key)) return out;
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject(key).entrySet()) {
            ResonanceProperty p = property(e.getKey());
            double v = finite(e.getValue().getAsDouble(), e.getKey());
            if (absolute && (v < p.min() || v > p.max())) throw new IllegalArgumentException(e.getKey() + " outside " + p.min() + ".." + p.max());
            if (!absolute && Math.abs(v) > MAX_ABS) throw new IllegalArgumentException(e.getKey() + " beyond ±" + MAX_ABS);
            out.put(e.getKey(), v);
        }
        return out;
    }

    static Map<String, Double> weights(JsonObject o, String key) {
        Map<String, Double> out = new TreeMap<>();
        if (!o.has(key)) return out;
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject(key).entrySet()) {
            double v = finite(e.getValue().getAsDouble(), e.getKey());
            if (v < 0 || v > 1000) throw new IllegalArgumentException("weight " + e.getKey() + " must be 0..1000");
            out.put(e.getKey(), v);
        }
        return out;
    }

    static double finite(double v, String what) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException(what + " is not a finite number");
        return v;
    }

    static double number(JsonObject o, String key, double fallback, double min, double max) {
        if (!o.has(key)) return fallback;
        double v = finite(o.get(key).getAsDouble(), key);
        if (v < min || v > max) throw new IllegalArgumentException(key + " must be " + min + ".." + max);
        return v;
    }

    static double unit(JsonObject o, String key, double fallback) { return number(o, key, fallback, 0, 1); }

    static String string(JsonObject o, String key, String fallback) { return o.has(key) ? o.get(key).getAsString() : fallback; }

    static Optional<String> optString(JsonObject o, String key) { return o.has(key) ? Optional.of(o.get(key).getAsString()) : Optional.empty(); }

    static List<String> strings(JsonObject o, String key, boolean required) {
        if (!o.has(key)) {
            if (required) throw new IllegalArgumentException("missing " + key);
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray(key)) out.add(e.getAsString());
        if (out.size() > 256) throw new IllegalArgumentException(key + " has more than 256 entries");
        return List.copyOf(out);
    }

    /** JSON text with object keys sorted (fingerprints do not depend on key order or whitespace). */
    static String canonical(JsonElement e) {
        if (e == null || e.isJsonNull()) return "null";
        if (e.isJsonPrimitive()) return e.getAsJsonPrimitive().toString();
        StringBuilder b = new StringBuilder();
        if (e.isJsonArray()) {
            b.append('[');
            boolean first = true;
            for (JsonElement c : e.getAsJsonArray()) {
                if (!first) b.append(',');
                b.append(canonical(c));
                first = false;
            }
            return b.append(']').toString();
        }
        Map<String, JsonElement> sorted = new TreeMap<>();
        for (Map.Entry<String, JsonElement> c : e.getAsJsonObject().entrySet()) sorted.put(c.getKey(), c.getValue());
        b.append('{');
        boolean first = true;
        for (Map.Entry<String, JsonElement> c : sorted.entrySet()) {
            if (!first) b.append(',');
            b.append('"').append(c.getKey()).append("\":").append(canonical(c.getValue()));
            first = false;
        }
        return b.append('}').toString();
    }

    static String hex(long v) { return String.format("%016x", v); }

    /** Combined fingerprint of several definitions (sorted ids). */
    public String fingerprintOf(java.util.Collection<String> ids) {
        List<String> s = new ArrayList<>(new java.util.TreeSet<>(ids));
        StringBuilder b = new StringBuilder();
        for (String id : s) b.append(id).append('=').append(fingerprint(id)).append(';');
        return hex(GenerationProfile.hash64(b.toString()));
    }

    /** Linked copy helper for callers that need insertion order. */
    static <K, V> Map<K, V> linked(Map<K, V> m) { return new LinkedHashMap<>(m); }
}
