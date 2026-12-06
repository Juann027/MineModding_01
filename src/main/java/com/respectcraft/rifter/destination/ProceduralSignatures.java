package com.respectcraft.rifter.destination;

import com.respectcraft.RespectCraft;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.SplittableRandom;
import net.minecraft.resources.ResourceLocation;

/**
 * Procedural destination <b>signatures</b> (Dimension Rifter Phase 1): a deterministic description derived only from a
 * 35-bit seed (the procedural code's payload). It picks a visual archetype among the delivered destination templates and
 * a pronounceable name; everything environmental stays unknown, and the target is a {@link RifterDestination.ProceduralTarget}
 * that cannot be travelled to until the procedural world lifecycle exists (Phase 3). This is a description generator,
 * not a terrain generator: no world, chunk or registry is touched.
 */
public final class ProceduralSignatures {
    private ProceduralSignatures() {}

    public static final String ID_PREFIX = "procedural/";

    /** Archetypes = destination templates of the UI kit that read as worlds (secret/unknown/rift/nether/end excluded). */
    public static final List<String> ARCHETYPES = List.of("temperate", "frozen", "volcanic", "oceanic", "desert", "forest",
            "corrupted", "shadow", "blood", "storm", "crystalline", "void", "astral", "floating_island", "ancient_ruined");
    static final List<String> SKIES = List.of("backgrounds/observatory", "backgrounds/violet_nebula", "backgrounds/cold_nebula");
    private static final String[] START = {"Vel", "Kor", "Ash", "Mir", "Tal", "Ost", "Rhe", "Zan", "Ul", "Eph", "Nym", "Cael", "Dra", "Syl", "Vor", "Ith"};
    private static final String[] MID = {"a", "e", "i", "o", "ae", "ia", "ou", "y"};
    private static final String[] END = {"ris", "thar", "nox", "vel", "dun", "mere", "rath", "lis", "gard", "on", "esh", "ys"};

    public static ResourceLocation idFor(String normalizedCode) {
        return RespectCraft.id(ID_PREFIX + normalizedCode.toLowerCase(Locale.ROOT));
    }

    /** Normalized code of a procedural id, or null. */
    public static String codeOf(ResourceLocation id) {
        if (!RespectCraft.MOD_ID.equals(id.getNamespace()) || !id.getPath().startsWith(ID_PREFIX)) return null;
        String code = id.getPath().substring(ID_PREFIX.length()).toUpperCase(Locale.ROOT);
        return DestinationCodes.proceduralSeed(code) >= 0 ? code : null;
    }

    public static String archetype(long seed) {
        return ARCHETYPES.get(new SplittableRandom(seed * 0x9E3779B97F4A7C15L + 17).nextInt(ARCHETYPES.size()));
    }

    public static String name(long seed) {
        SplittableRandom r = new SplittableRandom(seed ^ 0x5DEECE66DL);
        String n = START[r.nextInt(START.length)] + MID[r.nextInt(MID.length)] + END[r.nextInt(END.length)];
        return r.nextInt(4) == 0 ? n + " " + (char) ('A' + r.nextInt(8)) + "-" + (1 + r.nextInt(9)) : n;
    }

    /** Full description for a seed (masked to 35 bits). Deterministic: same seed, same signature, on every server. */
    public static RifterDestination describe(long seed) {
        seed &= DestinationCodes.SEED_MASK;
        String code = DestinationCodes.proceduralCode(seed);
        String archetype = archetype(seed);
        String sky = SKIES.get((int) (seed % SKIES.size()));
        // The name is literal text (generated), carried with a "literal:" marker the snapshot turns into Component.literal.
        RifterDestination.Display display = new RifterDestination.Display("literal:" + name(seed),
                "rifter.procedural.description", "destinations/" + archetype, sky);
        return new RifterDestination(idFor(code), RifterDestination.Kind.PROCEDURAL, display, RifterDestination.Discovery.SCAN,
                List.of(code), new RifterDestination.ProceduralTarget(seed, archetype),
                new RifterDestination.Environment(Optional.empty(), Optional.empty(), Optional.empty(),
                        Optional.of("rifter.archetype." + archetype), Optional.empty(), Optional.empty()),
                List.of(), false, 1000);
    }
}
