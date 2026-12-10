package com.respectcraft.rifter.resonance;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * A generation property a material or archetype can influence (Dimension Rifter Phase 2). Pure: no Minecraft classes.
 *
 * <p>Every property says honestly who uses it ({@link Use}): {@code GENERATION} = the native experimental provider reads it
 * while generating chunks; {@code PERSISTED} = resolved, shown and saved in the profile, no runtime consumer yet;
 * {@code RESERVED} = accepted in data and saved, kept for a later phase (shown as "reserved"). The GUI and the journal print
 * the use next to the value, so an unused parameter is never presented as a working mechanic.
 *
 * <p>Values are normalized to {@code [min, max]} (0..1 for every built-in). Ids are persistent (saved in profiles); new
 * properties only by {@link #register} from a mod constructor. Unknown property ids in data are a parse error.
 */
public record ResonanceProperty(String id, Category category, double min, double max, double fallback, Use use) {
    public enum Category { TERRAIN, BIOMES, RESOURCES, STRUCTURES, CREATURES, ENVIRONMENT }

    public enum Use { GENERATION, PERSISTED, RESERVED }

    private static final Map<String, ResonanceProperty> ALL = new LinkedHashMap<>();

    public static final String ELEVATION = "terrain.elevation", VERTICALITY = "terrain.verticality",
            MOUNTAINS = "terrain.mountains", ISLANDS = "terrain.islands", FLOATING = "terrain.floating",
            CAVES = "terrain.caves", WATER = "terrain.water", ROUGHNESS = "terrain.roughness",
            FRAGMENTATION = "terrain.fragmentation", DIVERSITY = "biomes.diversity", BIOME_SCALE = "biomes.scale",
            ORES = "resources.ores", RARE = "resources.rare", STRUCTURE_FREQUENCY = "structures.frequency",
            RUINS = "structures.ruins", DUNGEONS = "structures.dungeons", LANDMARKS = "structures.landmarks",
            DENSITY = "creatures.density", HOSTILITY = "creatures.hostility", CREATURE_DIVERSITY = "creatures.diversity",
            RARE_ENCOUNTERS = "creatures.rare", TEMPERATURE = "environment.temperature", HUMIDITY = "environment.humidity",
            GRAVITY = "environment.gravity", STABILITY = "environment.stability", DANGER = "environment.danger",
            DAYLIGHT = "environment.daylight";

    static {
        register(ELEVATION, Category.TERRAIN, 0.5, Use.GENERATION);
        register(VERTICALITY, Category.TERRAIN, 0.3, Use.GENERATION);
        register(MOUNTAINS, Category.TERRAIN, 0.2, Use.GENERATION);
        register(ISLANDS, Category.TERRAIN, 0.0, Use.GENERATION);
        register(FLOATING, Category.TERRAIN, 0.0, Use.GENERATION);
        register(CAVES, Category.TERRAIN, 0.3, Use.GENERATION);
        register(WATER, Category.TERRAIN, 0.35, Use.GENERATION);
        register(ROUGHNESS, Category.TERRAIN, 0.3, Use.GENERATION);
        register(FRAGMENTATION, Category.TERRAIN, 0.2, Use.GENERATION);
        register(DIVERSITY, Category.BIOMES, 0.3, Use.GENERATION);
        register(BIOME_SCALE, Category.BIOMES, 0.5, Use.GENERATION);
        register(ORES, Category.RESOURCES, 0.2, Use.GENERATION);
        register(RARE, Category.RESOURCES, 0.05, Use.GENERATION);
        register(STRUCTURE_FREQUENCY, Category.STRUCTURES, 0.2, Use.PERSISTED);
        register(RUINS, Category.STRUCTURES, 0.1, Use.PERSISTED);
        register(DUNGEONS, Category.STRUCTURES, 0.1, Use.PERSISTED);
        register(LANDMARKS, Category.STRUCTURES, 0.05, Use.RESERVED);
        register(DENSITY, Category.CREATURES, 0.4, Use.GENERATION);
        register(HOSTILITY, Category.CREATURES, 0.4, Use.GENERATION);
        register(CREATURE_DIVERSITY, Category.CREATURES, 0.3, Use.PERSISTED);
        register(RARE_ENCOUNTERS, Category.CREATURES, 0.05, Use.RESERVED);
        register(TEMPERATURE, Category.ENVIRONMENT, 0.5, Use.GENERATION);
        register(HUMIDITY, Category.ENVIRONMENT, 0.5, Use.GENERATION);
        register(GRAVITY, Category.ENVIRONMENT, 0.5, Use.RESERVED);
        register(STABILITY, Category.ENVIRONMENT, 0.7, Use.PERSISTED);
        register(DANGER, Category.ENVIRONMENT, 0.2, Use.PERSISTED);
        register(DAYLIGHT, Category.ENVIRONMENT, 0.5, Use.RESERVED);
    }

    static void register(String id, Category category, double fallback, Use use) {
        register(new ResonanceProperty(id, category, 0.0, 1.0, fallback, use));
    }

    /** Registers a property (mod constructor). Ids are unique and persistent. */
    public static synchronized void register(ResonanceProperty p) {
        if (!(p.min < p.max) || !Double.isFinite(p.min) || !Double.isFinite(p.max) || p.fallback < p.min || p.fallback > p.max) {
            throw new IllegalArgumentException("Bad resonance property range " + p.id);
        }
        if (ALL.putIfAbsent(p.id, p) != null) throw new IllegalStateException("Duplicate resonance property " + p.id);
    }

    @Nullable public static synchronized ResonanceProperty get(String id) { return ALL.get(id); }

    public static synchronized Collection<ResonanceProperty> all() { return Collections.unmodifiableCollection(new java.util.ArrayList<>(ALL.values())); }

    public double clamp(double v) { return Math.max(min, Math.min(max, v)); }
}
