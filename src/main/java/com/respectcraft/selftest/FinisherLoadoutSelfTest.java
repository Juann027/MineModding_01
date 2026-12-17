package com.respectcraft.selftest;

import com.respectcraft.finisher.FinisherDef;
import com.respectcraft.finisher.FinisherParticipants;
import com.respectcraft.finisher.FinisherSelection;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.finisher.loadout.FinisherLoadout;
import com.respectcraft.finisher.loadout.FinisherLoadoutRules;
import com.respectcraft.finisher.loadout.FinisherLoadoutRules.Decision;
import com.respectcraft.finisher.loadout.FinisherLoadoutRules.Kind;
import com.respectcraft.finisher.loadout.FinisherLoadoutRules.Refusal;
import com.respectcraft.finisher.loadout.FinisherLoadoutRules.Source;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Pure rules of the finisher loadout (roadmap item 4, Finisher Selection &amp; Loadout). */
final class FinisherLoadoutSelfTest {
    private FinisherLoadoutSelfTest() {}

    private static final Function<String, String> ID = s -> s;
    private static final ToIntFunction<String> W = s -> 1;

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("finisher loadout: " + what);
    }

    static void run(List<String> f) {
        List<String> cands = List.of("a", "b", "c", "d", "e");

        // empty list = NONE in every mode (refuse before touching the world)
        for (FinisherLoadout.Mode m : FinisherLoadout.Mode.values()) {
            check(f, FinisherLoadoutRules.decide(new FinisherLoadout(m, List.of("a")), List.<String>of(), ID, W, new Random(1)).kind() == Kind.NONE,
                    "no candidate = none (" + m.id() + ")");
        }

        // RANDOM: the loadout does not choose; the caller runs the normal draw (the same pickFor as before)
        Decision<String> random = FinisherLoadoutRules.decide(FinisherLoadout.DEFAULT, cands, ID, W, null);
        check(f, random.kind() == Kind.RANDOM && random.pick() == null && random.source() == Source.RANDOM, "random = the normal draw");

        // PRESET: only preset entries that are candidates (every one reachable); unknown entries ignored; none fits =
        // the normal draw
        FinisherLoadout preset = new FinisherLoadout(FinisherLoadout.Mode.PRESET, List.of("zz", "d", "b"));
        List<String> seen = new ArrayList<>();
        // one generator for every draw: the first nextInt(2) of a fresh java.util.Random is the same for small
        // consecutive seeds, so a new Random(seed) per draw would never reach the second entry
        Random draws = new Random(20261217L);
        for (int i = 0; i < 200; i++) {
            Decision<String> d = FinisherLoadoutRules.decide(preset, cands, ID, W, draws);
            check(f, d.kind() == Kind.PICK && d.source() == Source.PRESET && (d.pick().equals("d") || d.pick().equals("b")),
                    "preset stays inside the preset");
            if (d.pick() != null && !seen.contains(d.pick())) seen.add(d.pick());
        }
        check(f, seen.size() == 2, "preset reaches every allowed entry");
        FinisherLoadout stale = new FinisherLoadout(FinisherLoadout.Mode.PRESET, List.of("zz", "yy"));
        Decision<String> fb = FinisherLoadoutRules.decide(stale, cands, ID, W, new Random(3));
        check(f, fb.kind() == Kind.RANDOM && fb.source() == Source.PRESET_FALLBACK, "preset with nothing allowed = the normal draw");
        check(f, FinisherLoadoutRules.inPreset(preset, cands, ID).equals(List.of("d", "b")), "preset order kept");

        // weights: zero/negative weights count as 1, heavier entries win more often
        int heavy = 0;
        for (long seed = 0; seed < 1000; seed++) {
            if ("b".equals(FinisherLoadoutRules.weighted(List.of("a", "b"), s -> s.equals("b") ? 9 : 0, new Random(seed)))) heavy++;
        }
        check(f, heavy > 800 && heavy < 990, "weighted pick follows the weights (" + heavy + ")");

        // MANUAL: preset first, then catalog order; single option picks; capped options
        FinisherLoadout manual = new FinisherLoadout(FinisherLoadout.Mode.MANUAL, List.of("d"));
        Decision<String> ask = FinisherLoadoutRules.decide(manual, cands, ID, W, null);
        check(f, ask.kind() == Kind.ASK && ask.options().equals(List.of("d", "a", "b", "c", "e")), "manual order: preset first");
        Decision<String> single = FinisherLoadoutRules.decide(manual, List.of("c"), ID, W, null);
        check(f, single.kind() == Kind.PICK && "c".equals(single.pick()) && single.source() == Source.MANUAL_SINGLE, "manual with one option picks it");
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 30; i++) many.add("x" + i);
        check(f, FinisherLoadoutRules.manualOptions(manual, many, ID).size() == FinisherLoadoutRules.MAX_OPTIONS, "manual options capped");

        // answers: must be offered AND still a candidate
        List<String> offered = List.of("a", "b");
        check(f, "b".equals(FinisherLoadoutRules.acceptChoice("b", offered, cands, ID)), "offered and allowed = accepted");
        check(f, FinisherLoadoutRules.acceptChoice("c", offered, cands, ID) == null, "not offered = refused");
        check(f, FinisherLoadoutRules.acceptChoice("b", offered, List.of("a"), ID) == null, "no longer allowed = refused");
        check(f, FinisherLoadoutRules.acceptChoice("", offered, cands, ID) == null, "empty answer = refused");
        check(f, FinisherLoadoutRules.expired(10, 10) && !FinisherLoadoutRules.expired(9, 10), "offer expiry");

        // preset editing
        FinisherLoadout l = FinisherLoadout.DEFAULT;
        var add = FinisherLoadoutRules.toggle(l, "a", true, true);
        check(f, add.ok() && add.loadout().preset().equals(List.of("a")), "toggle adds");
        var remove = FinisherLoadoutRules.toggle(add.loadout(), "a", false, false);
        check(f, remove.ok() && remove.loadout().preset().isEmpty(), "toggle removes even an unknown id");
        check(f, FinisherLoadoutRules.toggle(l, "q", false, false).refusal() == Refusal.UNKNOWN, "unknown refused");
        check(f, FinisherLoadoutRules.toggle(l, "q", true, false).refusal() == Refusal.NOT_ALLOWED, "not loadout-eligible refused");
        FinisherLoadout full = l.withPreset(List.of("1", "2", "3", "4"));
        check(f, FinisherLoadoutRules.toggle(full, "5", true, true).refusal() == Refusal.FULL, "full refused");
        check(f, FinisherLoadoutRules.sanitize(java.util.Arrays.asList("a", null, "", "a", "b", "c", "d", "e")).equals(List.of("a", "b", "c", "d")),
                "sanitize: blanks, duplicates and excess");
        check(f, FinisherLoadout.Mode.byId("MANUAL") == FinisherLoadout.Mode.MANUAL && FinisherLoadout.Mode.byId("?") == FinisherLoadout.Mode.RANDOM
                && FinisherLoadout.Mode.byOrdinal(99) == FinisherLoadout.Mode.RANDOM, "mode ids");

        // real catalog: options() is the list pickFor draws from (same picks for the same seed), and only common
        // finishers ever reach a player-victim loadout
        for (long seed = 0; seed < 100; seed++) {
            Optional<FinisherDef> pick = Finishers.pickFor(Finishers.all(), FinisherParticipants.Kind.PLAYER, null, s -> true, e -> true,
                    null, new Random(seed), d -> true, d -> true);
            List<FinisherDef> options = Finishers.options(Finishers.all(), FinisherParticipants.Kind.PLAYER, null, s -> true, e -> true,
                    d -> true, d -> true);
            check(f, pick.isEmpty() == options.isEmpty() && pick.map(options::contains).orElse(true), "pickFor draws from options()");
            check(f, options.stream().allMatch(FinisherSelection::pvpLoadoutAllowed), "player-victim options are loadout finishers");
        }
    }
}
