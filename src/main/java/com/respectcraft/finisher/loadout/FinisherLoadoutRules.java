package com.respectcraft.finisher.loadout;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.random.RandomGenerator;

/**
 * Pure rules of the finisher loadout (roadmap item 4). No world access: the server passes the finishers the permanent
 * policy already allows against this target ({@code FinisherSelection} + unlock gate + skill/Element/rig checks), and
 * these rules only choose inside that list. Checked by {@code selftest.FinisherLoadoutSelfTest}.
 */
public final class FinisherLoadoutRules {
    private FinisherLoadoutRules() {}

    /** Time the attacker has to choose on the Manual carousel (ticks). The fight keeps going meanwhile. */
    public static final int CHOICE_TICKS = 200;
    /** Most options one Manual offer carries. */
    public static final int MAX_OPTIONS = 12;

    /**
     * {@code PICK}: use this finisher. {@code ASK}: Manual with two or more options. {@code RANDOM}: the loadout does not
     * choose, the caller runs the normal draw ({@code Finishers.pickFor}, the Element's preferred finisher included), so
     * Random mode and a Preset with nothing allowed in it are exactly the draw of before. {@code NONE}: nothing allowed.
     */
    public enum Kind { PICK, ASK, RANDOM, NONE }

    /** Where a pick came from (logs, messages and the self-test). */
    public enum Source { RANDOM, PRESET, PRESET_FALLBACK, MANUAL_SINGLE, MANUAL }

    /**
     * Outcome of {@link #decide}: a finisher to use now ({@code PICK}), options for the attacker ({@code ASK}, Manual
     * with two or more), the normal draw ({@code RANDOM}) or nothing allowed ({@code NONE}, refuse before touching the
     * world).
     */
    public record Decision<T>(Kind kind, T pick, List<T> options, Source source) {
        static <T> Decision<T> none() { return new Decision<>(Kind.NONE, null, List.of(), null); }
        static <T> Decision<T> random(Source source) { return new Decision<>(Kind.RANDOM, null, List.of(), source); }
        static <T> Decision<T> pick(T def, Source source) { return new Decision<>(Kind.PICK, def, List.of(), source); }
        static <T> Decision<T> ask(List<T> options) { return new Decision<>(Kind.ASK, null, List.copyOf(options), Source.MANUAL); }
    }

    public static <T> Decision<T> decide(FinisherLoadout loadout, List<T> candidates, Function<T, String> id,
                                         ToIntFunction<T> weight, RandomGenerator random) {
        if (candidates == null || candidates.isEmpty()) return Decision.none();
        FinisherLoadout l = loadout == null ? FinisherLoadout.DEFAULT : loadout;
        return switch (l.mode()) {
            case RANDOM -> Decision.random(Source.RANDOM);
            case PRESET -> {
                List<T> chosen = inPreset(l, candidates, id);
                yield chosen.isEmpty() ? Decision.random(Source.PRESET_FALLBACK)
                        : Decision.pick(weighted(chosen, weight, random), Source.PRESET);
            }
            case MANUAL -> {
                List<T> options = manualOptions(l, candidates, id);
                yield options.size() == 1 ? Decision.pick(options.get(0), Source.MANUAL_SINGLE) : Decision.ask(options);
            }
        };
    }

    /** Preset entries that are candidates, in preset order. */
    public static <T> List<T> inPreset(FinisherLoadout loadout, List<T> candidates, Function<T, String> id) {
        List<T> out = new ArrayList<>();
        for (String wanted : loadout.preset()) {
            for (T def : candidates) {
                if (wanted.equals(id.apply(def)) && !out.contains(def)) out.add(def);
            }
        }
        return out;
    }

    /** Manual carousel order: preset entries first (preset order), then the other candidates in catalog order; capped. */
    public static <T> List<T> manualOptions(FinisherLoadout loadout, List<T> candidates, Function<T, String> id) {
        List<T> out = new ArrayList<>(inPreset(loadout, candidates, id));
        for (T def : candidates) if (!out.contains(def)) out.add(def);
        return out.size() > MAX_OPTIONS ? List.copyOf(out.subList(0, MAX_OPTIONS)) : out;
    }

    /** Weighted pick (weights below 1 count as 1, like the catalog pick); empty list = null. */
    public static <T> T weighted(List<T> options, ToIntFunction<T> weight, RandomGenerator random) {
        if (options.isEmpty()) return null;
        int total = 0;
        for (T def : options) total += Math.max(1, weight.applyAsInt(def));
        int roll = random.nextInt(Math.max(1, total));
        for (T def : options) {
            roll -= Math.max(1, weight.applyAsInt(def));
            if (roll < 0) return def;
        }
        return options.get(0);
    }

    /**
     * The attacker's answer to an offer: the chosen id must be one the server offered <b>and</b> still be allowed now
     * (unlocks, skills, Element and rigs are checked again by the caller's fresh candidate list). Anything else = null.
     */
    public static <T> T acceptChoice(String chosen, List<String> offered, List<T> candidatesNow, Function<T, String> id) {
        if (chosen == null || chosen.isEmpty() || offered == null || !offered.contains(chosen)) return null;
        for (T def : candidatesNow) if (chosen.equals(id.apply(def))) return def;
        return null;
    }

    public static boolean expired(long now, long until) { return now >= until; }

    // ------------------------------------------------------------------ preset editing

    public enum Refusal { NONE, UNKNOWN, NOT_ALLOWED, FULL }

    public record Change(FinisherLoadout loadout, Refusal refusal) {
        public boolean ok() { return refusal == Refusal.NONE; }
    }

    /**
     * Adds or removes one preset entry. Removing always works (even an id the catalog lost). Adding needs a known
     * finisher that may enter a loadout ({@code known}, {@code allowed}) and a free place.
     */
    public static Change toggle(FinisherLoadout loadout, String id, boolean known, boolean allowed) {
        List<String> preset = new ArrayList<>(loadout.preset());
        if (preset.remove(id)) return new Change(loadout.withPreset(preset), Refusal.NONE);
        if (!known) return new Change(loadout, Refusal.UNKNOWN);
        if (!allowed) return new Change(loadout, Refusal.NOT_ALLOWED);
        if (preset.size() >= FinisherLoadout.MAX_PRESET) return new Change(loadout, Refusal.FULL);
        preset.add(id);
        return new Change(loadout.withPreset(preset), Refusal.NONE);
    }

    /** Save/packet guard: no blanks, no duplicates, at most {@link FinisherLoadout#MAX_PRESET} (order kept). */
    public static List<String> sanitize(List<String> raw) {
        Set<String> out = new LinkedHashSet<>();
        if (raw != null) {
            for (String s : raw) {
                if (s == null || s.isBlank() || s.length() > 256) continue;
                out.add(s);
                if (out.size() >= FinisherLoadout.MAX_PRESET) break;
            }
        }
        return List.copyOf(out);
    }
}
