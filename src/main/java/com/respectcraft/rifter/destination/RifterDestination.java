package com.respectcraft.rifter.destination;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.rifter.requirement.RifterRequirement;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * A destination <b>description</b> (Dimension Rifter Phase 1): what the Rifter can point at, how it is shown, found and
 * unlocked. It is never a world instance: {@link Target} says how a destination resolves to a level at travel time, so
 * many destinations may share one level and a destination may resolve to nothing yet (sealed, procedural, WorldForge
 * export not installed). Loaded from {@code data/<ns>/rifter_destination/<path>.json} (id = file path) or produced by a
 * {@link DestinationProvider} (procedural signatures). Format in {@code docs/DIMENSION_RIFTER.md}.
 *
 * @param order sort key in the journal (lower first)
 */
public record RifterDestination(ResourceLocation id, Kind kind, Display display, Discovery discovery, List<String> codes,
                                Target target, Environment environment, List<RifterRequirement> requirements,
                                boolean devOnly, int order) {

    /** Category of a destination. The ordinal goes over the network: new kinds only at the end. */
    public enum Kind {
        /** An existing registered dimension (vanilla or another mod). */
        REGISTERED,
        /** A handcrafted RespectCraft dimension. */
        AUTHORED,
        /** A procedural signature (seed + archetype); its world lifecycle is Phase 3. */
        PROCEDURAL,
        /** Hidden until its code is entered. */
        SECRET,
        /** Event-bound (reserved). */
        EVENT,
        /** Temporary (reserved). */
        TEMPORARY;

        public static final Codec<Kind> CODEC = lowerEnum(Kind.class);
    }

    /** How a player learns about the destination. */
    public enum Discovery {
        /** Known by everyone from the start. */
        PUBLIC,
        /** Listed as an unresolved signal until its code is entered. */
        CODE,
        /** Listed as an unresolved signal; found by scanning or by its code. */
        SCAN,
        /** Not listed at all until its code is entered. */
        SECRET;

        public static final Codec<Discovery> CODEC = lowerEnum(Discovery.class);
    }

    /**
     * Display metadata. {@code name}/{@code description} are translation keys; {@code art}/{@code sky} are sprite ids of
     * the Arcane Dimensional UI kit ({@code destinations/*}, {@code backgrounds/*}).
     */
    public record Display(String name, String description, String art, String sky) {
        public static final Codec<Display> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Display::name),
                Codec.STRING.optionalFieldOf("description", "").forGetter(Display::description),
                Codec.STRING.optionalFieldOf("art", "destinations/unknown").forGetter(Display::art),
                Codec.STRING.optionalFieldOf("sky", "backgrounds/observatory").forGetter(Display::sky)
        ).apply(i, Display::new));
    }

    /**
     * Optional environmental properties. Absent = shown as "Unknown": the Rifter never invents values. Text fields are
     * translation keys; {@code stability}/{@code danger} are 0..100 when an authored destination states them.
     */
    public record Environment(Optional<String> temperature, Optional<String> gravity, Optional<String> atmosphere,
                              Optional<String> summary, Optional<Integer> stability, Optional<Integer> danger) {
        public static final Environment UNKNOWN = new Environment(Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty());
        public static final Codec<Environment> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("temperature").forGetter(Environment::temperature),
                Codec.STRING.optionalFieldOf("gravity").forGetter(Environment::gravity),
                Codec.STRING.optionalFieldOf("atmosphere").forGetter(Environment::atmosphere),
                Codec.STRING.optionalFieldOf("summary").forGetter(Environment::summary),
                Codec.intRange(0, 100).optionalFieldOf("stability").forGetter(Environment::stability),
                Codec.intRange(0, 100).optionalFieldOf("danger").forGetter(Environment::danger)
        ).apply(i, Environment::new));
    }

    /** Safe-arrival strategy of a dimension target. */
    public record Arrival(Mode mode, int maxY, int radius) {
        public enum Mode {
            /** Top solid block of the column (heightmap), no liquids or hazards. */
            SURFACE,
            /** First standable air pocket scanning down from {@code max_y} (Nether-like roofs, floating layers above). */
            CAVERN,
            /** World spawn of the level, then like SURFACE around it. */
            SPAWN;

            public static final Codec<Mode> CODEC = lowerEnum(Mode.class);
        }

        public static final Arrival DEFAULT = new Arrival(Mode.SURFACE, 320, 16);
        public static final Codec<Arrival> CODEC = RecordCodecBuilder.create(i -> i.group(
                Mode.CODEC.optionalFieldOf("mode", Mode.SURFACE).forGetter(Arrival::mode),
                Codec.intRange(-64, 320).optionalFieldOf("max_y", 320).forGetter(Arrival::maxY),
                Codec.intRange(0, 24).optionalFieldOf("radius", 16).forGetter(Arrival::radius)
        ).apply(i, Arrival::new));
    }

    /** How a destination resolves to a world at travel time. */
    public sealed interface Target permits DimensionTarget, SealedTarget, WorldForgeTarget, ProfileTarget {
        String type();

        /** Unknown types (there is no command type) are a parse error of that file, never an exception. */
        Codec<Target> CODEC = Codec.STRING.partialDispatch("type", t -> com.mojang.serialization.DataResult.success(t.type()),
                t -> switch (t) {
                    case "dimension" -> com.mojang.serialization.DataResult.success(DimensionTarget.CODEC);
                    case "sealed" -> com.mojang.serialization.DataResult.success(SealedTarget.CODEC);
                    case "worldforge" -> com.mojang.serialization.DataResult.success(WorldForgeTarget.CODEC);
                    default -> com.mojang.serialization.DataResult.error(() -> "Unknown rifter target type " + t
                            + " (procedural targets come from providers, not data)");
                });
    }

    /** A registered level. {@code scale}: arrive at the player's position scaled by the two dimension types (vanilla style). */
    public record DimensionTarget(ResourceKey<Level> dimension, Arrival arrival, boolean scale) implements Target {
        public static final MapCodec<DimensionTarget> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(DimensionTarget::dimension),
                Arrival.CODEC.optionalFieldOf("arrival", Arrival.DEFAULT).forGetter(DimensionTarget::arrival),
                Codec.BOOL.optionalFieldOf("scale", true).forGetter(DimensionTarget::scale)
        ).apply(i, DimensionTarget::new));
        @Override public String type() { return "dimension"; }
    }

    /** Listed, but the Rifter cannot open it (reason = translation key). Ex.: the Time Warp keeps its own pocket-watch travel. */
    public record SealedTarget(String reason) implements Target {
        public static final MapCodec<SealedTarget> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("reason").forGetter(SealedTarget::reason)).apply(i, SealedTarget::new));
        @Override public String type() { return "sealed"; }
    }

    /**
     * Reference to a WorldForge Studio export (adapter boundary, see {@code integration.WorldForgeAdapter}). Minecraft
     * 1.21.1 cannot register dimensions at runtime: an export works only once its datapack is installed in the world, which
     * pre-registers {@code dimension}. Until then the destination resolves to "not installed". Nothing is generated here.
     */
    public record WorldForgeTarget(String exportId, ResourceKey<Level> dimension, Optional<String> seed, Optional<String> preset,
                                   Arrival arrival) implements Target {
        public static final MapCodec<WorldForgeTarget> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("export").forGetter(WorldForgeTarget::exportId),
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(WorldForgeTarget::dimension),
                Codec.STRING.optionalFieldOf("seed").forGetter(WorldForgeTarget::seed),
                Codec.STRING.optionalFieldOf("preset").forGetter(WorldForgeTarget::preset),
                Arrival.CODEC.optionalFieldOf("arrival", Arrival.DEFAULT).forGetter(WorldForgeTarget::arrival)
        ).apply(i, WorldForgeTarget::new));
        @Override public String type() { return "worldforge"; }
    }

    /**
     * A procedural destination backed by a resolved generation profile (Phase 2; Phase 1 had a seed+archetype signature
     * here). {@code region} = physical region in the experimental rift level, -1 until first travel; {@code stored} = the
     * profile is frozen in the world registry (otherwise resolved live from a seed code and not yet saved). Never created
     * from destination data.
     */
    public record ProfileTarget(com.respectcraft.rifter.resonance.GenerationProfile profile, int region, boolean stored) implements Target {
        @Override public String type() { return "procedural"; }
    }

    public static final Codec<List<String>> CODES_CODEC = Codec.STRING.listOf();

    /** Codec of the JSON body (the id comes from the file path). */
    public static Codec<RifterDestination> codec(ResourceLocation id) {
        return RecordCodecBuilder.create(i -> i.group(
                Kind.CODEC.fieldOf("kind").forGetter(RifterDestination::kind),
                Display.CODEC.fieldOf("display").forGetter(RifterDestination::display),
                Discovery.CODEC.optionalFieldOf("discovery", Discovery.PUBLIC).forGetter(RifterDestination::discovery),
                CODES_CODEC.optionalFieldOf("codes", List.of()).forGetter(RifterDestination::codes),
                Target.CODEC.fieldOf("target").forGetter(RifterDestination::target),
                Environment.CODEC.optionalFieldOf("environment", Environment.UNKNOWN).forGetter(RifterDestination::environment),
                RifterRequirement.CODEC.listOf().optionalFieldOf("requirements", List.of()).forGetter(RifterDestination::requirements),
                Codec.BOOL.optionalFieldOf("dev_only", false).forGetter(RifterDestination::devOnly),
                Codec.INT.optionalFieldOf("order", 100).forGetter(RifterDestination::order)
        ).apply(i, (kind, display, discovery, codes, target, env, reqs, dev, order) ->
                new RifterDestination(id, kind, display, discovery, codes, target, env, reqs, dev, order)));
    }

    public boolean secret() { return discovery == Discovery.SECRET || kind == Kind.SECRET; }

    /**
     * Whether the description can ever lead to a world through the Rifter: registered/WorldForge levels, and procedural
     * profiles that name a provider (Phase 2: the native experimental provider). Sealed and profile-only cannot.
     */
    public boolean travelCapable() {
        return target instanceof DimensionTarget || target instanceof WorldForgeTarget
                || (target instanceof ProfileTarget p && !p.profile().provider().isEmpty());
    }

    public static <E extends Enum<E>> Codec<E> lowerEnum(Class<E> type) {
        return Codec.STRING.comapFlatMap(s -> {
            try {
                return com.mojang.serialization.DataResult.success(Enum.valueOf(type, s.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return com.mojang.serialization.DataResult.error(() -> "Unknown " + type.getSimpleName() + " " + s);
            }
        }, e -> e.name().toLowerCase(Locale.ROOT));
    }
}
