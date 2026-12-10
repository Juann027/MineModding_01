package com.respectcraft.rifter.resonance;

import java.util.List;
import java.util.Optional;

/**
 * A biome family (Dimension Rifter Phase 2): {@code data/<ns>/rifter_biome_family/<path>.json}. Groups biomes the native
 * provider can place together, with a climate point used to weight the family by the profile's temperature/humidity and an
 * optional surface override ({@code top}/{@code filler} block ids) for columns of these biomes.
 */
public record BiomeFamily(String id, List<String> biomes, double temperature, double humidity, Optional<String> top,
                          Optional<String> filler) {}
