package com.respectcraft.rifter.resonance;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A material that resonates in the Dimension Rifter (Dimension Rifter Phase 2): {@code data/<ns>/rifter_material/<path>.json},
 * id = file path. Pure data (item and tag ids as text); matching against real stacks lives in {@code RifterResonance}.
 *
 * @param items          item ids this definition matches
 * @param tags           item tag ids this definition matches (an item id match wins over a tag match)
 * @param category       free grouping label (shown in the GUI)
 * @param priority       when several definitions match one item, the highest priority wins (then the id); an item is
 *                       always counted by exactly one definition, so a stack can never be counted twice
 * @param strength       multiplier of every contribution
 * @param quantity       how the count turns into a contribution factor, and the per-request limits
 * @param influences     property id → delta at factor 1
 * @param archetypes     archetype id → selection weight bonus at factor 1
 * @param biomeFamilies  biome family id → weight bonus at factor 1
 * @param contribution   clamp of every scaled influence of this material ({@code [min, max]})
 * @param incompatible   material ids that cannot be combined with this one (the request is refused)
 * @param requires       material ids that must be present for this one to be accepted (the request is refused otherwise)
 * @param synergies      extra influences applied when every listed material is present too
 * @param guarantee      archetype forced when at least {@code minCount} of this material are inserted
 * @param restrict       when non-empty, the archetype can only be one of these
 * @param discovers      authored destination recorded in the journal when at least {@code minCount} are inserted
 */
public record MaterialDefinition(String id, List<String> items, List<String> tags, String category, int priority,
                                 double strength, Quantity quantity, Map<String, Double> influences,
                                 Map<String, Double> archetypes, Map<String, Double> biomeFamilies, double contributionMin,
                                 double contributionMax, List<String> incompatible, List<String> requires,
                                 List<Synergy> synergies, Optional<Threshold> guarantee, List<String> restrict,
                                 Optional<Threshold> discovers) {

    public enum Curve { LINEAR, DIMINISHING, SQRT, LOG }

    /** {@code factor(count)} (0 at 0, 1 at {@code reference}; see {@link #factor}); {@code min}/{@code max} per request. */
    public record Quantity(Curve curve, double reference, int min, int max) {
        public static final Quantity DEFAULT = new Quantity(Curve.DIMINISHING, 16, 1, 64);

        /**
         * Contribution factor of {@code count} items. LINEAR = count/ref; DIMINISHING = (1-e^(-count/ref))/(1-e^-1)
         * (1 at ref, approaches 1.58); SQRT = sqrt(count/ref); LOG = ln(1+count)/ln(1+ref). Every curve is 0 at 0 and 1 at ref.
         */
        public double factor(int count) {
            if (count <= 0) return 0;
            double c = count, r = reference;
            return switch (curve) {
                case LINEAR -> c / r;
                case DIMINISHING -> (1 - Math.exp(-c / r)) / (1 - Math.exp(-1));
                case SQRT -> Math.sqrt(c / r);
                case LOG -> Math.log1p(c) / Math.log1p(r);
            };
        }
    }

    public record Synergy(List<String> with, Map<String, Double> influences, Map<String, Double> archetypes) {}

    /** {@code value} = archetype id (guarantee) or destination id (discovers). */
    public record Threshold(String value, int minCount) {}
}
