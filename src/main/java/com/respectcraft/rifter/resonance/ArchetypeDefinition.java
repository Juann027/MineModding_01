package com.respectcraft.rifter.resonance;

import java.util.List;
import java.util.Map;

/**
 * A dimensional archetype (Dimension Rifter Phase 2): {@code data/<ns>/rifter_archetype/<path>.json}, id = file path.
 *
 * @param name           translation key
 * @param art            Arcane Dimensional UI kit sprite ({@code destinations/*})
 * @param weight         base selection weight (before material bonuses)
 * @param generation     {@code native} = the native experimental provider can generate it; {@code profile_only} = the
 *                       profile resolves and is saved, but no generator exists yet (shown as unavailable, never travelled)
 * @param properties     base values (missing = the property's fallback)
 * @param constraints    property id → [min, max] applied after the material influences
 * @param biomeFamilies  family id → base weight
 * @param excluded       families never used by this archetype (even if a material adds them)
 * @param blocks         surface palette: {@code top}, {@code filler}, {@code stone}, {@code deep}, {@code fluid}
 * @param creatures      descriptive creature categories (persisted, no runtime consumer)
 * @param structures     descriptive structure categories (persisted, no runtime consumer)
 * @param provider       preferred provider id
 */
public record ArchetypeDefinition(String id, String name, String art, double weight, String generation,
                                  Map<String, Double> properties, Map<String, double[]> constraints,
                                  Map<String, Double> biomeFamilies, List<String> excluded, Map<String, String> blocks,
                                  List<String> creatures, List<String> structures, String provider) {
    public static final String NATIVE = "native", PROFILE_ONLY = "profile_only";

    public boolean nativeGeneration() { return NATIVE.equals(generation); }
}
