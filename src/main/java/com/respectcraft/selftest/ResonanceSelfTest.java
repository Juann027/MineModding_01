package com.respectcraft.selftest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.respectcraft.rifter.destination.DestinationCodes;
import com.respectcraft.rifter.destination.ProceduralSignatures;
import com.respectcraft.rifter.destination.RifterDestination;
import com.respectcraft.rifter.journal.RifterJournal;
import com.respectcraft.rifter.requirement.RifterRequirement;
import com.respectcraft.rifter.resonance.GenerationProfile;
import com.respectcraft.rifter.resonance.MaterialDefinition;
import com.respectcraft.rifter.resonance.ResonanceCatalog;
import com.respectcraft.rifter.resonance.ResonanceProperty;
import com.respectcraft.rifter.resonance.ResonanceResolver;
import com.respectcraft.rifter.worldgen.RiftProfileStore;
import com.respectcraft.rifter.worldgen.RiftRegions;
import com.respectcraft.rifter.worldgen.RiftTerrain;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Material Resonance (Dimension Rifter Phase 2), pure parts: data parsing and refusals, quantity curves, combination rules,
 * archetype odds, deterministic profiles, codes (PRC seeds, RFT references), codecs, stability of stored profiles across
 * data changes, region math and the terrain shape actually differing between profiles. Uses the real data shipped in the
 * jar (read by name, like the other self-tests) plus small synthetic catalogs for the refusals.
 */
final class ResonanceSelfTest {
    private ResonanceSelfTest() {}

    static final List<String> MATERIALS = List.of("amethyst_shard", "blaze_powder", "diamond", "dirt", "echo_shard", "emerald", "end_stone",
            "ender_pearl", "grass_block", "ice", "magma_block", "moss_block", "nether_star", "obsidian", "packed_ice", "prismarine", "sand",
            "sculk", "soul_sand", "stone");
    static final List<String> ARCHETYPES = List.of("terrestrial", "mountainous", "oceanic", "archipelago", "floating_islands", "volcanic",
            "subterranean", "crystalline", "frozen", "desert", "lush", "barren", "alien", "chaotic");
    static final List<String> FAMILIES = List.of("temperate", "lush", "arid", "badlands", "frozen", "peaks", "ocean", "alien", "sculk",
            "crystal", "volcanic", "barren");

    static void run(List<String> f) {
        ResonanceCatalog cat = shipped(f);
        if (cat == null) return;
        curves(f);
        rules(f, cat);
        determinism(f, cat);
        codes(f, cat);
        stability(f, cat);
        terrain(f, cat);
        refusals(f);
        journal(f);
        hardening(f, cat);
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("rifter resonance: " + what);
    }

    private static GenerationProfile.MaterialAmount m(String id, int n) { return new GenerationProfile.MaterialAmount("respectcraft:" + id, n); }

    private static JsonElement read(String path) {
        try (InputStream in = ResonanceSelfTest.class.getResourceAsStream("/data/respectcraft/" + path)) {
            return in == null ? null : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }

    private static Map<String, JsonElement> load(String dir, List<String> names, List<String> f) {
        Map<String, JsonElement> out = new HashMap<>();
        for (String n : names) {
            JsonElement e = read(dir + "/" + n + ".json");
            check(f, e != null, "missing shipped file " + dir + "/" + n);
            if (e != null) out.put("respectcraft:" + n, e);
        }
        return out;
    }

    static ResonanceCatalog shipped(List<String> f) {
        ResonanceCatalog c = ResonanceCatalog.parse(load("rifter_material", MATERIALS, f), load("rifter_archetype", ARCHETYPES, f),
                load("rifter_biome_family", FAMILIES, f));
        check(f, c.errors().isEmpty(), "shipped resonance data has errors: " + c.errors());
        check(f, c.materials().size() == MATERIALS.size() && c.archetypes().size() == ARCHETYPES.size() && c.families().size() == FAMILIES.size(),
                "shipped catalog sizes " + c.materials().size() + "/" + c.archetypes().size() + "/" + c.families().size());
        long nativeCount = c.archetypes().values().stream().filter(a -> a.nativeGeneration()).count();
        check(f, nativeCount == 12 && !c.archetypes().get("respectcraft:subterranean").nativeGeneration()
                && !c.archetypes().get("respectcraft:chaotic").nativeGeneration(), "12 native archetypes, subterranean/chaotic profile-only");
        return c.errors().isEmpty() ? c : null;
    }

    private static void curves(List<String> f) {
        for (MaterialDefinition.Curve curve : MaterialDefinition.Curve.values()) {
            MaterialDefinition.Quantity q = new MaterialDefinition.Quantity(curve, 16, 1, 64);
            check(f, Math.abs(q.factor(16) - 1.0) < 1e-9, curve + " curve is 1 at the reference");
            check(f, q.factor(1) < q.factor(8) && q.factor(8) < q.factor(16) && q.factor(16) <= q.factor(64), curve + " curve grows");
            check(f, Double.isFinite(q.factor(64)) && q.factor(0) == 0, curve + " curve finite, 0 for nothing");
        }
        MaterialDefinition.Quantity lin = new MaterialDefinition.Quantity(MaterialDefinition.Curve.LINEAR, 16, 1, 64);
        MaterialDefinition.Quantity dim = new MaterialDefinition.Quantity(MaterialDefinition.Curve.DIMINISHING, 16, 1, 64);
        check(f, dim.factor(64) < lin.factor(64) && dim.factor(64) > 1.0, "diminishing returns above the reference");
    }

    private static void rules(List<String> f, ResonanceCatalog cat) {
        var empty = ResonanceResolver.analyze(cat, List.of());
        check(f, empty.ok() && Math.abs(empty.odds().values().stream().mapToDouble(Double::doubleValue).sum() - 1.0) < 1e-9, "odds sum to 1");
        var ice = ResonanceResolver.analyze(cat, List.of(m("sand", 8), m("ice", 8)));
        check(f, ice.error() == ResonanceResolver.Error.INCOMPATIBLE, "sand + ice refused as incompatible");
        var soul = ResonanceResolver.analyze(cat, List.of(m("soul_sand", 8)));
        check(f, soul.error() == ResonanceResolver.Error.MISSING_REQUIRED, "soul sand needs obsidian");
        check(f, ResonanceResolver.analyze(cat, List.of(m("soul_sand", 8), m("obsidian", 4))).ok(), "soul sand + obsidian accepted");
        check(f, ResonanceResolver.analyze(cat, List.of(m("nether_star", 2))).error() == ResonanceResolver.Error.TOO_MANY, "quantity maximum");
        check(f, ResonanceResolver.analyze(cat, List.of(new GenerationProfile.MaterialAmount("respectcraft:nope", 1))).error()
                == ResonanceResolver.Error.UNKNOWN_MATERIAL, "unknown material refused");
        var guar = ResonanceResolver.analyze(cat, List.of(m("packed_ice", 32)));
        check(f, guar.ok() && guar.guaranteed().orElse("").equals("respectcraft:frozen"), "32 packed ice guarantees frozen");
        var under = ResonanceResolver.analyze(cat, List.of(m("packed_ice", 31)));
        check(f, under.ok() && under.guaranteed().isEmpty(), "31 packed ice is only a weight");
        for (long seed = 1; seed < 40; seed++) {
            check(f, ResonanceResolver.resolve(cat, guar, seed, GenerationProfile.ORIGIN_SEED, Optional.empty()).archetype().equals("respectcraft:frozen"),
                    "guarantee holds for seed " + seed);
        }
        var star = ResonanceResolver.analyze(cat, List.of(m("nether_star", 1)));
        check(f, star.ok() && star.odds().keySet().stream().allMatch(a -> Set.of("respectcraft:chaotic", "respectcraft:alien",
                "respectcraft:floating_islands").contains(a)), "nether star restricts archetypes");
        check(f, star.discovers().contains("respectcraft:dev/resonance_vault"), "nether star attunes the resonance vault");
        // Composition: pearls + amethyst push floating land; magma + blaze push temperature (and volcanic odds).
        var pearls = ResonanceResolver.analyze(cat, List.of(m("ender_pearl", 16), m("amethyst_shard", 16), m("moss_block", 16)));
        check(f, pearls.ok() && pearls.modifiers().getOrDefault(ResonanceProperty.FLOATING, 0.0) > 0.3, "pearls + amethyst raise floating land");
        check(f, pearls.odds().getOrDefault("respectcraft:floating_islands", 0.0) > empty.odds().getOrDefault("respectcraft:floating_islands", 0.0) * 3,
                "pearl synergy raises floating-island odds");
        var heat = ResonanceResolver.analyze(cat, List.of(m("magma_block", 16), m("blaze_powder", 16)));
        String top = heat.odds().entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
        check(f, heat.ok() && heat.modifiers().getOrDefault(ResonanceProperty.TEMPERATURE, 0.0) > 0.3 && top.equals("respectcraft:volcanic")
                && heat.odds().get(top) > empty.odds().getOrDefault(top, 0.0) * 3, "magma + blaze push heat and make volcanic the likeliest ("
                + top + " " + heat.odds().get(top) + ")");
        var order1 = ResonanceResolver.analyze(cat, List.of(m("stone", 4), m("dirt", 4), m("stone", 4)));
        var order2 = ResonanceResolver.analyze(cat, List.of(m("dirt", 4), m("stone", 8)));
        check(f, order1.materials().equals(order2.materials()) && order1.odds().equals(order2.odds()), "selection order and splitting do not matter");
        check(f, ResonanceResolver.analyze(cat, List.of(m("stone", 1), m("dirt", 1), m("sand", 1), m("grass_block", 1), m("moss_block", 1),
                m("diamond", 1), m("emerald", 1), m("obsidian", 1), m("end_stone", 1))).error() == ResonanceResolver.Error.TOO_MANY_KINDS, "at most 8 kinds");
        // Every resolved property is finite and inside its declared range.
        for (long seed = 0; seed < 25; seed++) {
            GenerationProfile p = ResonanceResolver.resolve(cat, heat, seed, GenerationProfile.ORIGIN_RANDOM, Optional.empty());
            for (ResonanceProperty prop : ResonanceProperty.all()) {
                double v = p.get(prop.id());
                check(f, Double.isFinite(v) && v >= prop.min() && v <= prop.max(), "property " + prop.id() + " in range");
            }
            check(f, !p.biomes().isEmpty() && p.biomes().size() <= ResonanceResolver.MAX_BIOMES, "biome count bounded");
        }
    }

    private static void determinism(List<String> f, ResonanceCatalog cat) {
        var a = ResonanceResolver.analyze(cat, List.of(m("ender_pearl", 12), m("moss_block", 6)));
        GenerationProfile p1 = ResonanceResolver.resolve(cat, a, 123456789L, GenerationProfile.ORIGIN_SEED, Optional.empty());
        GenerationProfile p2 = ResonanceResolver.resolve(cat, ResonanceResolver.analyze(cat, List.of(m("moss_block", 6), m("ender_pearl", 12))),
                123456789L, GenerationProfile.ORIGIN_SEED, Optional.empty());
        check(f, p1.equals(p2) && p1.canonical().equals(p2.canonical()) && p1.identityHash() == p2.identityHash(), "same seed + materials = same profile");
        GenerationProfile p3 = ResonanceResolver.resolve(cat, a, 123456790L, GenerationProfile.ORIGIN_SEED, Optional.empty());
        check(f, !p3.canonical().equals(p1.canonical()), "another seed gives another profile");
        Set<String> archetypes = new HashSet<>();
        var plain = ResonanceResolver.analyze(cat, List.of());
        for (long seed = 0; seed < 300; seed++) archetypes.add(ResonanceResolver.resolve(cat, plain, seed, GenerationProfile.ORIGIN_RANDOM, Optional.empty()).archetype());
        check(f, archetypes.size() >= 10, "weighted pick reaches most archetypes (" + archetypes.size() + ")");
        // Seed-only signatures keep their Phase 1 archetype (legacy mapping).
        for (long seed = 1; seed < 60; seed += 7) {
            GenerationProfile sig = ProceduralSignatures.signatureProfile(seed, cat);
            String legacy = ResonanceResolver.LEGACY.get(ProceduralSignatures.archetype(seed));
            check(f, legacy == null || sig.archetype().equals(legacy), "signature keeps its Phase 1 archetype for seed " + seed);
        }
        // Codec round trip.
        var enc = GenerationProfile.CODEC.encodeStart(JsonOps.INSTANCE, p1).result();
        check(f, enc.isPresent() && GenerationProfile.CODEC.parse(JsonOps.INSTANCE, enc.get()).result().map(p1::equals).orElse(false), "profile codec round trip");
        RiftProfileStore.Stored st = new RiftProfileStore.Stored(p1, 7, 1000L);
        var se = RiftProfileStore.Stored.CODEC.encodeStart(JsonOps.INSTANCE, st).result();
        check(f, se.isPresent() && RiftProfileStore.Stored.CODEC.parse(JsonOps.INSTANCE, se.get()).result().map(st::equals).orElse(false), "stored profile codec round trip");
    }

    private static void codes(List<String> f, ResonanceCatalog cat) {
        for (long bits : new long[]{0, 1, 0xFFFFFFFFFFL, 0x123456789AL, 0x5A5A5A5A5AL}) {
            String c = DestinationCodes.referenceCode(bits);
            check(f, c.startsWith("RFT") && DestinationCodes.isReferenceShape(c) && DestinationCodes.referenceBits(c) == (bits & DestinationCodes.REFERENCE_MASK),
                    "RFT code round trip " + c);
            char last = c.charAt(c.length() - 1);
            String bad = c.substring(0, c.length() - 1) + (last == '0' ? '1' : '0');
            check(f, DestinationCodes.referenceBits(bad) == -1, "RFT check character catches " + c);
            check(f, DestinationCodes.proceduralSeed(c) == -1, "an RFT code is never a PRC seed");
        }
        String prc = DestinationCodes.proceduralCode(42);
        check(f, DestinationCodes.referenceBits(prc) == -1, "a PRC code is never an RFT reference");
        check(f, DestinationCodes.reservedPrefix("PRCABCDEF") && DestinationCodes.reservedPrefix("RFTABCDEFGH") && !DestinationCodes.reservedPrefix("VRTX7Q2M"),
                "PRC/RFT prefixes reserved");
        check(f, ProceduralSignatures.idFor(DestinationCodes.referenceCode(77)).getPath().startsWith("rift/"), "RFT code -> rift/ id");
        check(f, ProceduralSignatures.idFor(prc).getPath().startsWith("procedural/"), "PRC code -> procedural/ id (Phase 1 ids kept)");
        var a = ResonanceResolver.analyze(cat, List.of(m("stone", 16)));
        GenerationProfile p = ResonanceResolver.resolve(cat, a, 99, GenerationProfile.ORIGIN_SEED, Optional.empty());
        check(f, ProceduralSignatures.referenceCode(p, 0).equals(ProceduralSignatures.referenceCode(p, 0))
                && !ProceduralSignatures.referenceCode(p, 0).equals(ProceduralSignatures.referenceCode(p, 1)), "reference codes deterministic, salt changes them");
        RifterDestination d = ProceduralSignatures.describe(ProceduralSignatures.referenceCode(p, 0), p, -1, true, cat, List.of());
        check(f, d.kind() == RifterDestination.Kind.PROCEDURAL && d.travelCapable() && d.id().getPath().startsWith("rift/"), "native profile is travel-capable");
        GenerationProfile chaos = ResonanceResolver.resolve(cat, ResonanceResolver.analyze(cat, List.of(m("nether_star", 1))), 5,
                GenerationProfile.ORIGIN_SEED, Optional.empty());
        boolean profileOnly = !cat.archetypes().get(chaos.archetype()).nativeGeneration();
        check(f, profileOnly == chaos.provider().isEmpty(), "profile-only archetype has no provider");
    }

    /** A stored profile is the record: changing the material data afterwards changes new resolutions, never the stored one. */
    private static void stability(List<String> f, ResonanceCatalog cat) {
        var a = ResonanceResolver.analyze(cat, List.of(m("stone", 16)));
        GenerationProfile stored = ResonanceResolver.resolve(cat, a, 4242, GenerationProfile.ORIGIN_SEED, Optional.empty());
        String before = stored.canonical();
        Map<String, JsonElement> mats = load("rifter_material", MATERIALS, f);
        var stone = mats.get("respectcraft:stone").deepCopy().getAsJsonObject();
        stone.getAsJsonObject("influences").addProperty("terrain.mountains", 1.5);
        mats.put("respectcraft:stone", stone);
        ResonanceCatalog changed = ResonanceCatalog.parse(mats, load("rifter_archetype", ARCHETYPES, f), load("rifter_biome_family", FAMILIES, f));
        GenerationProfile fresh = ResonanceResolver.resolve(changed, ResonanceResolver.analyze(changed, List.of(m("stone", 16))), 4242,
                GenerationProfile.ORIGIN_SEED, Optional.empty());
        check(f, stored.canonical().equals(before), "stored profile unchanged");
        check(f, !fresh.canonical().equals(before), "new data changes new resolutions");
        check(f, !changed.fingerprint("respectcraft:stone").equals(cat.fingerprint("respectcraft:stone")), "data fingerprint follows the definition");
        // A stored profile keeps its terrain: the generator reads only the profile.
        check(f, java.util.Arrays.equals(new RiftTerrain(stored, 3).survey(48), new RiftTerrain(GenerationProfile.CODEC.parse(JsonOps.INSTANCE,
                GenerationProfile.CODEC.encodeStart(JsonOps.INSTANCE, stored).result().orElseThrow()).result().orElseThrow(), 3).survey(48)),
                "terrain identical after save/load");
    }

    /** Different profiles produce measurably different terrain (the generator really consumes the values). */
    private static void terrain(List<String> f, ResonanceCatalog cat) {
        GenerationProfile ocean = ResonanceResolver.resolve(cat, ResonanceResolver.analyze(cat, List.of(m("prismarine", 32))), 11,
                GenerationProfile.ORIGIN_SEED, Optional.of("oceanic"));
        GenerationProfile sky = ResonanceResolver.resolve(cat, ResonanceResolver.analyze(cat, List.of(m("ender_pearl", 16), m("amethyst_shard", 16))), 11,
                GenerationProfile.ORIGIN_SEED, Optional.empty());
        GenerationProfile peaks = ResonanceResolver.resolve(cat, ResonanceResolver.analyze(cat, List.of(m("stone", 64), m("obsidian", 8))), 11,
                GenerationProfile.ORIGIN_SEED, Optional.empty());
        double[] so = new RiftTerrain(ocean, 1).survey(32), ss = new RiftTerrain(sky, 1).survey(32), sp = new RiftTerrain(peaks, 1).survey(32);
        double wo = ocean.get(ResonanceProperty.WATER), wp = peaks.get(ResonanceProperty.WATER);
        check(f, Math.abs(so[1] - wo * 100) < 15, "sea share follows terrain.water (" + (int) so[1] + "% for " + wo + ")");
        check(f, wo > wp ? so[1] > sp[1] : so[1] <= sp[1] + 5, "more water value, more sea (" + (int) so[1] + "% vs " + (int) sp[1] + "%)");
        check(f, ss[2] > so[2] + 5, "pearl profile has more floating land (" + (int) ss[2] + "% vs " + (int) so[2] + "%)");
        check(f, sp[4] > so[4], "stone profile reaches higher ground (" + (int) sp[4] + " vs " + (int) so[4] + ")");
        RiftTerrain t = new RiftTerrain(peaks, 2);
        int[] land = t.landing();
        check(f, land != null && RiftRegions.indexOf(land[0], land[1]) == 2, "landing column inside its region");
        for (int region : new int[]{0, 1, 31, 32, 1023}) {
            check(f, RiftRegions.indexOf(RiftRegions.centerX(region), RiftRegions.centerZ(region)) == region, "region center maps back " + region);
        }
        check(f, RiftRegions.indexOf(RiftRegions.centerX(5) + RiftRegions.SIZE / 2 + 1, RiftRegions.centerZ(5)) != 5, "region boundary");
        check(f, new RiftTerrain(peaks, 4).column(RiftRegions.centerX(4) + RiftRegions.VOID_RADIUS + 20, RiftRegions.centerZ(4)).hasGround() == false,
                "void between regions");
        Set<Integer> biomes = new HashSet<>();
        GenerationProfile diverse = ResonanceResolver.resolve(cat, ResonanceResolver.analyze(cat, List.of(m("grass_block", 32), m("moss_block", 32))), 3,
                GenerationProfile.ORIGIN_SEED, Optional.empty());
        RiftTerrain dt = new RiftTerrain(diverse, 6);
        for (int dx = -600; dx <= 600; dx += 40) for (int dz = -600; dz <= 600; dz += 40) biomes.add(dt.biomeIndex(RiftRegions.centerX(6) + dx, RiftRegions.centerZ(6) + dz));
        check(f, diverse.biomes().size() >= 3 && biomes.size() >= Math.min(3, diverse.biomes().size()), "diverse profile places several biomes ("
                + biomes.size() + " of " + diverse.biomes().size() + ")");
    }

    /** Malformed definitions are refused with a reason, never loaded half-way. */
    private static void refusals(List<String> f) {
        Map<String, JsonElement> fam = Map.of("t:f", JsonParser.parseString("{\"biomes\":[\"minecraft:plains\"]}"));
        Map<String, JsonElement> arch = Map.of("t:a", JsonParser.parseString("{\"weight\":1,\"generation\":\"native\",\"biome_families\":{\"t:f\":1}}"));
        String[] bad = {
                "{\"items\":[\"minecraft:stone\"],\"influences\":{\"terrain.nonexistent\":0.1}}",
                "{\"items\":[\"minecraft:stone\"],\"influences\":{\"terrain.water\":\"NaN\"}}",
                "{\"items\":[\"minecraft:stone\"],\"influences\":{\"terrain.water\":99}}",
                "{\"items\":[\"minecraft:stone\"],\"archetypes\":{\"t:a\":-1}}",
                "{\"items\":[\"minecraft:stone\"],\"quantity\":{\"curve\":\"cubic\"}}",
                "{\"influences\":{\"terrain.water\":0.1}}",
                "{\"items\":[\"minecraft:stone\"],\"archetypes\":{\"t:missing\":1}}",
                "{\"items\":[\"minecraft:stone\"],\"quantity\":{\"min\":10,\"max\":2}}",
        };
        for (int i = 0; i < bad.length; i++) {
            ResonanceCatalog c = ResonanceCatalog.parse(Map.of("t:m", JsonParser.parseString(bad[i])), arch, fam);
            check(f, c.materials().isEmpty() && c.errors().size() == 1, "malformed material #" + i + " refused");
        }
        ResonanceCatalog ok = ResonanceCatalog.parse(Map.of("t:m", JsonParser.parseString("{\"items\":[\"minecraft:stone\"],\"influences\":{\"terrain.water\":0.1}}")),
                arch, fam);
        check(f, ok.errors().isEmpty() && ok.materials().size() == 1, "minimal material accepted: " + ok.errors());
        ResonanceCatalog noFam = ResonanceCatalog.parse(Map.of(), Map.of("t:a", JsonParser.parseString("{\"weight\":1}")), fam);
        check(f, noFam.archetypes().isEmpty() && noFam.errors().size() == 1, "archetype without biome families refused");
    }

    private static void journal(List<String> f) {
        RifterJournal j = RifterJournal.EMPTY.discover(ResourceLocation.parse("respectcraft:dev/gate_code_only"), 5).coded(
                ResourceLocation.parse("respectcraft:dev/gate_code_only"), 6).resonated().resonated();
        var enc = RifterJournal.CODEC.encodeStart(JsonOps.INSTANCE, j).result();
        RifterJournal back = enc.flatMap(e -> RifterJournal.CODEC.parse(JsonOps.INSTANCE, e).result()).orElse(null);
        check(f, back != null && back.resonances() == 2 && back.entry(ResourceLocation.parse("respectcraft:dev/gate_code_only")).coded(),
                "journal format 2 keeps codes and the resonance counter");
        var old = JsonParser.parseString("{\"format\":1,\"entries\":{\"respectcraft:overworld\":{\"discovered_at\":1}},\"scans\":3}");
        RifterJournal migrated = RifterJournal.CODEC.parse(JsonOps.INSTANCE, old).result().orElse(null);
        check(f, migrated != null && migrated.scans() == 3 && migrated.resonances() == 0
                && !migrated.entry(ResourceLocation.parse("respectcraft:overworld")).coded(), "format 1 journal opens (no codes, no resonances)");
        // The "code" requirement follows the journal, not the player's inventory.
        RifterRequirement code = RifterRequirement.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"code\"}")).result().orElse(null);
        check(f, code != null, "code requirement parses");
    }

    /**
     * Terrain algorithm v1 golden values: a fixed profile (independent of the shipped data) must keep producing exactly
     * these fingerprints. A change to RiftTerrain/ore veins that moves a block fails here: add a new algorithm instead.
     */
    static final long GOLDEN_V1_A = 0xcf9b5f7da688989fL, GOLDEN_V1_B = 0x9329a685ce8a83b3L;

    static GenerationProfile goldenProfile(long seed, double water, double floating, double temperature) {
        Map<String, Double> props = new java.util.TreeMap<>(Map.of(ResonanceProperty.ELEVATION, 0.55, ResonanceProperty.WATER, water,
                ResonanceProperty.MOUNTAINS, 0.6, ResonanceProperty.FLOATING, floating, ResonanceProperty.CAVES, 0.4,
                ResonanceProperty.ORES, 0.5, ResonanceProperty.RARE, 0.3, ResonanceProperty.TEMPERATURE, temperature,
                ResonanceProperty.DIVERSITY, 0.5, ResonanceProperty.BIOME_SCALE, 0.4));
        List<GenerationProfile.BiomeEntry> biomes = List.of(
                new GenerationProfile.BiomeEntry("minecraft:plains", "respectcraft:temperate", Optional.empty(), Optional.empty()),
                new GenerationProfile.BiomeEntry("minecraft:forest", "respectcraft:temperate", Optional.empty(), Optional.empty()),
                new GenerationProfile.BiomeEntry("minecraft:stony_peaks", "respectcraft:peaks", Optional.of("minecraft:stone"), Optional.empty()));
        return GenerationProfile.of(1, seed, GenerationProfile.ORIGIN_SEED, "respectcraft:terrestrial", List.of(), props, biomes, Map.of(),
                ResonanceResolver.NATIVE_PROVIDER, "", Optional.empty());
    }

    /** Phase 2.1: region slots, save robustness, isolation rule, algorithm versioning, material influence statistics. */
    private static void hardening(List<String> f, ResonanceCatalog cat) {
        // -- golden terrain fingerprints (algorithm v1)
        long ga = new RiftTerrain(goldenProfile(123456789L, 0.35, 0.0, 0.5), 3).fingerprint();
        long gb = new RiftTerrain(goldenProfile(987654321L, 0.6, 0.8, 0.9), 40).fingerprint();
        check(f, ga == new RiftTerrain(goldenProfile(123456789L, 0.35, 0.0, 0.5), 3).fingerprint(), "terrain fingerprint deterministic");
        check(f, ga == GOLDEN_V1_A && gb == GOLDEN_V1_B, "terrain algorithm v1 changed without a new algorithm number (fingerprints "
                + Long.toHexString(ga) + "L / " + Long.toHexString(gb) + "L)");
        check(f, RiftTerrain.supported(RiftTerrain.ALGORITHM) && !RiftTerrain.supported(RiftTerrain.ALGORITHM + 1), "only implemented algorithms are supported");

        // -- region slots: first claim wins, footprint only
        RiftTerrain t = new RiftTerrain(goldenProfile(5, 0.4, 0, 0.5), 3);
        com.respectcraft.rifter.worldgen.RiftRegionTable table = new com.respectcraft.rifter.worldgen.RiftRegionTable();
        check(f, table.resolve(3, RiftRegions.centerX(3), RiftRegions.centerZ(3)) == null && table.touched(3), "void chunk of a free region touches it");
        check(f, table.resolve(4, RiftRegions.centerX(4) + RiftRegions.VOID_RADIUS + 120, RiftRegions.centerZ(4)) == null && table.free(4),
                "margin chunk never uses up a free region");
        check(f, RiftRegions.SAFE_VIEW_CHUNKS >= 16, "isolation bound leaves room for view distance 16 (" + RiftRegions.SAFE_VIEW_CHUNKS + ")");
        com.respectcraft.rifter.worldgen.RiftProfileStore race = new com.respectcraft.rifter.worldgen.RiftProfileStore();
        race.putIfAbsent("respectcraft:rift/a", goldenProfile(1, 0.4, 0, 0.5), 1);
        race.table().resolve(0, 0, 0);
        check(f, race.allocate("respectcraft:rift/a", 8) == 1, "allocation skips a touched region");
        // Concurrent claim: a worker resolving while the server assigns. Exactly one wins every time.
        int bad = 0;
        for (int i = 0; i < 200; i++) {
            com.respectcraft.rifter.worldgen.RiftProfileStore st = new com.respectcraft.rifter.worldgen.RiftProfileStore();
            st.putIfAbsent("respectcraft:rift/x", goldenProfile(i, 0.4, 0, 0.5), 1);
            RiftTerrain[] seen = new RiftTerrain[1];
            java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            Thread w = new Thread(() -> {
                try { go.await(); } catch (InterruptedException ignored) { }
                seen[0] = st.table().resolve(0, 8, 8);
            });
            w.start();
            go.countDown();
            int region = st.allocate("respectcraft:rift/x", 1);
            try { w.join(2000); } catch (InterruptedException ignored) { }
            RiftTerrain after = st.table().resolve(0, 8, 8);
            // Either the server allocated first (the worker generated that terrain) or the worker touched first (no terrain).
            boolean ok = region == 0 ? after != null && seen[0] == after : region == -1 && seen[0] == null && after == null && st.table().touched(0);
            if (!ok) bad++;
        }
        check(f, bad == 0, "allocation and chunk workers never disagree (" + bad + " of 200)");

        // -- save robustness
        com.respectcraft.rifter.worldgen.RiftProfileStore src = new com.respectcraft.rifter.worldgen.RiftProfileStore();
        src.putIfAbsent("respectcraft:rift/good", goldenProfile(11, 0.4, 0, 0.5), 1);
        src.allocate("respectcraft:rift/good", 8);
        net.minecraft.nbt.CompoundTag tag = src.toTag();
        net.minecraft.nbt.CompoundTag entries = tag.getCompound("profiles");
        net.minecraft.nbt.CompoundTag good = entries.getCompound("respectcraft:rift/good");
        net.minecraft.nbt.CompoundTag broken = new net.minecraft.nbt.CompoundTag();
        broken.putString("profile", "garbage");
        broken.putInt("region", 5);
        entries.put("respectcraft:rift/broken", broken);
        net.minecraft.nbt.CompoundTag dupA = good.copy(), dupB = good.copy(), future = good.copy(), outside = good.copy(), legacy = good.copy();
        dupA.putInt("region", 7);
        dupB.putInt("region", 7);
        future.putInt("region", 9);
        future.putInt("algorithm", 99);
        outside.putInt("region", 5000);
        legacy.putInt("region", 12);
        legacy.remove("algorithm");
        entries.put("respectcraft:rift/dup_a", dupA);
        entries.put("respectcraft:rift/dup_b", dupB);
        entries.put("respectcraft:rift/future", future);
        entries.put("respectcraft:rift/outside", outside);
        entries.put("respectcraft:rift/legacy", legacy);
        tag.put("touched", new net.minecraft.nbt.IntArrayTag(new int[]{11}));
        com.respectcraft.rifter.worldgen.RiftProfileStore loaded = com.respectcraft.rifter.worldgen.RiftProfileStore.fromTag(tag);
        var tb = loaded.table();
        check(f, loaded.usable("respectcraft:rift/good") && tb.terrain(0) != null, "readable entry keeps its region");
        check(f, tb.mark(5) == com.respectcraft.rifter.worldgen.RiftRegionTable.Mark.CORRUPT && loaded.size() == 7, "unreadable entry kept, its region quarantined");
        check(f, tb.mark(7) == com.respectcraft.rifter.worldgen.RiftRegionTable.Mark.CONFLICT && !loaded.usable("respectcraft:rift/dup_a"),
                "two claims on one region quarantine it");
        check(f, tb.mark(9) == com.respectcraft.rifter.worldgen.RiftRegionTable.Mark.UNSUPPORTED && !loaded.usable("respectcraft:rift/future"),
                "unknown terrain algorithm quarantined");
        check(f, loaded.get("respectcraft:rift/outside").region() == -1, "region outside the grid released");
        check(f, loaded.get("respectcraft:rift/legacy").algorithm() == 1 && loaded.usable("respectcraft:rift/legacy"), "Phase 2 entry = algorithm 1");
        check(f, tb.touched(11), "touched regions survive a save");
        int fresh = loaded.allocate("respectcraft:rift/outside", 16);
        check(f, fresh >= 0 && fresh != 5 && fresh != 7 && fresh != 9 && fresh != 11 && fresh != 12 && fresh != 0, "allocation avoids every taken region (" + fresh + ")");
        net.minecraft.nbt.CompoundTag again = loaded.toTag();
        check(f, again.getCompound("profiles").getCompound("respectcraft:rift/broken").equals(broken), "unreadable entry saved back unchanged");
        check(f, com.respectcraft.rifter.worldgen.RiftProfileStore.fromTag(again).table().mark(7) == com.respectcraft.rifter.worldgen.RiftRegionTable.Mark.CONFLICT,
                "quarantine is recomputed after a save");

        // -- isolation rule
        java.util.function.IntPredicate only2 = r -> r == 2;
        check(f, com.respectcraft.rifter.RiftIsolation.allowed(RiftRegions.centerX(2), RiftRegions.centerZ(2), only2), "own region allowed");
        check(f, !com.respectcraft.rifter.RiftIsolation.allowed(RiftRegions.centerX(2) + RiftRegions.BOUND + 1, RiftRegions.centerZ(2), only2),
                "beyond the bound not allowed");
        check(f, !com.respectcraft.rifter.RiftIsolation.allowed(RiftRegions.centerX(3), RiftRegions.centerZ(3), only2), "another destination not allowed");
        check(f, !com.respectcraft.rifter.RiftIsolation.allowed(-5000, -5000, r -> true), "outside the grid not allowed");

        // -- material influence (resolver v2): committed recipes mostly give their own archetypes, small amounts only nudge
        Set<String> rocky = Set.of("respectcraft:mountainous", "respectcraft:barren", "respectcraft:volcanic");
        var heavy = ResonanceResolver.analyze(cat, List.of(m("stone", 64), m("obsidian", 8)));
        var s = com.respectcraft.rifter.resonance.ResonanceSurvey.run(cat, heavy, 96, 64);
        double expected = rocky.stream().mapToDouble(a -> heavy.odds().getOrDefault(a, 0.0)).sum();
        check(f, expected >= 0.7 && s.share(rocky) >= 0.6, "stone + obsidian mostly rocky (expected " + (int) (expected * 100) + "%, measured "
                + (int) (s.share(rocky) * 100) + "%)");
        var light = ResonanceResolver.analyze(cat, List.of(m("stone", 2)));
        check(f, light.focus() > 0 && light.focus() < 0.25, "a few items only nudge the odds (focus " + light.focus() + ")");
        check(f, ResonanceResolver.analyze(cat, List.of()).focus() == 0, "no materials, base odds");
        var sea = com.respectcraft.rifter.resonance.ResonanceSurvey.run(cat, ResonanceResolver.analyze(cat, List.of(m("prismarine", 32))), 48, 64);
        var dry = com.respectcraft.rifter.resonance.ResonanceSurvey.run(cat, ResonanceResolver.analyze(cat, List.of(m("sand", 32))), 48, 64);
        check(f, sea.water() > dry.water() + 15, "prismarine gives more sea than sand (" + (int) sea.water() + "% vs " + (int) dry.water() + "%)");
        var sky = com.respectcraft.rifter.resonance.ResonanceSurvey.run(cat, ResonanceResolver.analyze(cat, List.of(m("ender_pearl", 16), m("amethyst_shard", 16))), 48, 64);
        check(f, sky.floating() > sea.floating() + 5, "pearls give floating land (" + (int) sky.floating() + "% vs " + (int) sea.floating() + "%)");
    }
}
