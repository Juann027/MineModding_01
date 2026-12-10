package com.respectcraft.rifter.destination;

import com.respectcraft.RespectCraft;
import com.respectcraft.rifter.resonance.ArchetypeDefinition;
import com.respectcraft.rifter.resonance.GenerationProfile;
import com.respectcraft.rifter.resonance.ResonanceCatalog;
import com.respectcraft.rifter.resonance.ResonanceProperty;
import com.respectcraft.rifter.resonance.ResonanceResolver;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * Procedural destinations (Dimension Rifter Phase 1 signatures, Phase 2 profiles). Pure except {@link ResourceLocation}.
 *
 * <ul>
 * <li><b>Signature</b> {@code respectcraft:procedural/<prc code>}: the seed-only profile of a {@code PRC} seed code
 * (no materials). Phase 1 kept just a name and a visual archetype; Phase 2 resolves the full profile with the resolver,
 * forcing the archetype the Phase 1 signature showed ({@link ResonanceResolver#LEGACY}), so old journal entries keep their
 * look. Portable: same seed + same definitions = same profile on any server.</li>
 * <li><b>Resolved destination</b> {@code respectcraft:rift/<rft code>}: a profile made from materials (optionally with a
 * seed code), stored in the world registry under its {@code RFT} reference code.</li>
 * </ul>
 * Names are generated text; nothing here creates worlds.
 */
public final class ProceduralSignatures {
    private ProceduralSignatures() {}

    public static final String ID_PREFIX = "procedural/";
    public static final String RIFT_PREFIX = "rift/";

    /** Phase 1 visual archetypes (kept: they pick the legacy archetype and the name of a seed). */
    public static final List<String> ARCHETYPES = List.of("temperate", "frozen", "volcanic", "oceanic", "desert", "forest",
            "corrupted", "shadow", "blood", "storm", "crystalline", "void", "astral", "floating_island", "ancient_ruined");
    static final List<String> SKIES = List.of("backgrounds/observatory", "backgrounds/violet_nebula", "backgrounds/cold_nebula");
    private static final String[] START = {"Vel", "Kor", "Ash", "Mir", "Tal", "Ost", "Rhe", "Zan", "Ul", "Eph", "Nym", "Cael", "Dra", "Syl", "Vor", "Ith"};
    private static final String[] MID = {"a", "e", "i", "o", "ae", "ia", "ou", "y"};
    private static final String[] END = {"ris", "thar", "nox", "vel", "dun", "mere", "rath", "lis", "gard", "on", "esh", "ys"};

    public static ResourceLocation idFor(String normalizedCode) {
        if (DestinationCodes.isReferenceShape(normalizedCode)) return RespectCraft.id(RIFT_PREFIX + normalizedCode.toLowerCase(Locale.ROOT));
        return RespectCraft.id(ID_PREFIX + normalizedCode.toLowerCase(Locale.ROOT));
    }

    /** Normalized PRC code of a signature id, or null. */
    public static String codeOf(ResourceLocation id) {
        if (!RespectCraft.MOD_ID.equals(id.getNamespace()) || !id.getPath().startsWith(ID_PREFIX)) return null;
        String code = id.getPath().substring(ID_PREFIX.length()).toUpperCase(Locale.ROOT);
        return DestinationCodes.proceduralSeed(code) >= 0 ? code : null;
    }

    /** Normalized RFT code of a resolved destination id, or null. */
    public static String referenceOf(ResourceLocation id) {
        if (!RespectCraft.MOD_ID.equals(id.getNamespace()) || !id.getPath().startsWith(RIFT_PREFIX)) return null;
        String code = id.getPath().substring(RIFT_PREFIX.length()).toUpperCase(Locale.ROOT);
        return DestinationCodes.referenceBits(code) >= 0 ? code : null;
    }

    public static boolean isProfileId(ResourceLocation id) { return codeOf(id) != null || referenceOf(id) != null; }

    public static String archetype(long seed) {
        return ARCHETYPES.get(new SplittableRandom(seed * 0x9E3779B97F4A7C15L + 17).nextInt(ARCHETYPES.size()));
    }

    public static String name(long seed) {
        SplittableRandom r = new SplittableRandom(seed ^ 0x5DEECE66DL);
        String n = START[r.nextInt(START.length)] + MID[r.nextInt(MID.length)] + END[r.nextInt(END.length)];
        return r.nextInt(4) == 0 ? n + " " + (char) ('A' + r.nextInt(8)) + "-" + (1 + r.nextInt(9)) : n;
    }

    /** Seed-only profile of a PRC seed (live resolution with the given catalog). Never null. */
    public static GenerationProfile signatureProfile(long seed, ResonanceCatalog catalog) {
        seed &= DestinationCodes.SEED_MASK;
        ResonanceResolver.Analysis a = ResonanceResolver.analyze(catalog, List.of());
        if (!a.ok()) return unresolved(seed);
        return ResonanceResolver.resolve(catalog, a, seed, GenerationProfile.ORIGIN_SIGNATURE, Optional.of(archetype(seed)));
    }

    /** Placeholder when no archetype data is loaded: profile-only, every property at its fallback. */
    static GenerationProfile unresolved(long seed) {
        return GenerationProfile.of(GenerationProfile.VERSION, seed, GenerationProfile.ORIGIN_SIGNATURE, "respectcraft:unknown", List.of(),
                Map.of(), List.of(), Map.of(), "", "", Optional.empty());
    }

    /** Reference code of a profile (40 bits of its identity hash, salted on collision). */
    public static String referenceCode(GenerationProfile profile, int salt) {
        long h = salt == 0 ? profile.identityHash() : GenerationProfile.hash64(profile.canonical() + "#" + salt);
        return DestinationCodes.referenceCode(h);
    }

    /**
     * Destination description of a profile. {@code code} = normalized PRC (signature) or RFT (resolved) code; {@code region}
     * and {@code stored} come from the world registry.
     */
    public static RifterDestination describe(String code, GenerationProfile profile, int region, boolean stored,
                                             ResonanceCatalog catalog, List<com.respectcraft.rifter.requirement.RifterRequirement> requirements) {
        ResourceLocation id = idFor(code);
        boolean signature = DestinationCodes.isProceduralShape(code);
        long nameSeed = signature ? profile.seed() : DestinationCodes.referenceBits(code);
        ArchetypeDefinition arch = catalog.archetypes().get(profile.archetype());
        String art = arch != null ? arch.art() : signature ? "destinations/" + archetype(profile.seed()) : "destinations/unknown";
        String sky = SKIES.get((int) Math.floorMod(nameSeed, (long) SKIES.size()));
        RifterDestination.Display display = new RifterDestination.Display("literal:" + name(nameSeed),
                profile.provider().isEmpty() ? "rifter.procedural.description_profile_only" : "rifter.procedural.description", art, sky);
        String archName = arch != null ? arch.name() : "rifter.archetype.unknown";
        RifterDestination.Environment env = new RifterDestination.Environment(Optional.of(temperature(profile)), Optional.empty(),
                Optional.empty(), Optional.of(archName),
                // No archetype data (unresolved): nothing was measured, so no numbers are shown (never invented).
                arch == null ? Optional.empty() : Optional.of(percent(profile, ResonanceProperty.STABILITY)),
                arch == null ? Optional.empty() : Optional.of(percent(profile, ResonanceProperty.DANGER)));
        return new RifterDestination(id, RifterDestination.Kind.PROCEDURAL, display, RifterDestination.Discovery.SCAN, List.of(code),
                new RifterDestination.ProfileTarget(profile, region, stored), env, requirements, false, 1000);
    }

    static int percent(GenerationProfile p, String property) { return (int) Math.round(Math.max(0, Math.min(1, p.get(property))) * 100); }

    static String temperature(GenerationProfile p) {
        double t = p.get(ResonanceProperty.TEMPERATURE);
        return t < 0.2 ? "rifter.env.temp.frozen" : t < 0.4 ? "rifter.env.temp.cold" : t < 0.65 ? "rifter.env.temp.mild"
                : t < 0.85 ? "rifter.env.temp.warm" : "rifter.env.temp.scorching";
    }

    /** Legacy helper kept for callers that only have a seed (self-test, commands): signature with an empty catalog. */
    public static RifterDestination describe(long seed) {
        seed &= DestinationCodes.SEED_MASK;
        return describe(DestinationCodes.proceduralCode(seed), signatureProfile(seed, ResonanceCatalog.EMPTY), -1, false,
                ResonanceCatalog.EMPTY, List.of());
    }

    @Nullable
    public static String archetypeName(ResonanceCatalog catalog, String archetype) {
        ArchetypeDefinition a = catalog.archetypes().get(archetype);
        return a == null ? null : a.name();
    }
}
