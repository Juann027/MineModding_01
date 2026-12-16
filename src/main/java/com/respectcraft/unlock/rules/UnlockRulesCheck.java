package com.respectcraft.unlock.rules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Self-check for the unlock rules (Stage 4.19), run in CI by {@code tools/unlock/run.sh} with plain {@code javac} and on
 * the dedicated server by {@code /respectcraft unlock rules}. Deterministic cases plus a property test with a fixed seed.
 * Prints one line per failure and a summary; exits 1 on any failure when run as a program.
 */
public final class UnlockRulesCheck {
    private int checks;
    private final List<String> failures = new ArrayList<>();

    private UnlockRulesCheck() {}

    /** Result of a run: number of checks and the failures (empty = all passed). */
    public record Result(int checks, List<String> failures) {
        public boolean ok() { return failures.isEmpty(); }
    }

    public static void main(String[] args) {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 20261216L;
        int rounds = args.length > 1 ? Integer.parseInt(args[1]) : 2000;
        Result r = run(seed, rounds);
        for (String f : r.failures()) System.out.println("FAIL " + f);
        System.out.println("Unlock rules check: " + (r.ok() ? "OK" : "FAILED") + " (" + r.checks() + " checks, "
                + r.failures().size() + " failures, seed " + seed + ", " + rounds + " rounds)");
        if (!r.ok()) System.exit(1);
    }

    public static Result run(long seed, int rounds) {
        UnlockRulesCheck c = new UnlockRulesCheck();
        c.emptyCatalogAllowsEverything();
        c.grantIsIdempotent();
        c.revokeAndRegrant();
        c.questRequirement();
        c.chainAndAnyAll();
        c.bossMarks();
        c.playersAreIsolated();
        c.validation();
        c.devFixtures();
        c.ledgerLimitsAndCopy();
        c.property(seed, rounds);
        return new Result(c.checks, List.copyOf(c.failures));
    }

    private void check(boolean ok, String what) {
        checks++;
        if (!ok) failures.add(what);
    }

    // ---- fixtures ---------------------------------------------------------------------------------------------

    private static final Set<String> FINISHERS = Set.of("t:a", "t:b", "t:c", "t:d", "t:npc");

    /** Test targets: t:npc stands for an NPC-exclusive finisher, which this stage refuses to lock. */
    private static String targetProblem(String category, String target) {
        if (!FINISHERS.contains(target)) return "unknown finisher " + target;
        if (target.equals("t:npc")) return "only common finishers can be locked in this stage";
        return null;
    }

    private static Unlockable u(String id, String target, UnlockRequirement... requires) {
        return new Unlockable(id, "finisher", target, List.of(requires), false, "");
    }

    private static UnlockCatalog catalog(Unlockable... defs) {
        return UnlockCatalog.build(List.of(defs), false, UnlockRulesCheck::targetProblem, List.of());
    }

    private static UnlockFacts facts(Set<String> skills, Set<String> quests) {
        return new UnlockFacts() {
            @Override public boolean hasSkill(String id) { return skills.contains(id); }
            @Override public boolean questDone(String id) { return quests.contains(id); }
        };
    }

    // ---- cases ------------------------------------------------------------------------------------------------

    private void emptyCatalogAllowsEverything() {
        UnlockLedger l = new UnlockLedger();
        for (String t : FINISHERS) check(UnlockRules.allowed(UnlockCatalog.EMPTY, l, "finisher", t), "empty catalog allows " + t);
        check(UnlockRules.evaluate(UnlockCatalog.EMPTY, l, UnlockFacts.NONE, 0).isEmpty(), "empty catalog grants nothing");
        check(l.grants().isEmpty() && l.marks().isEmpty(), "empty catalog leaves ledger empty");
        UnlockCatalog cat = catalog(u("x:lock_a", "t:a"));
        check(UnlockRules.allowed(cat, l, "finisher", "t:b"), "unlocked target stays free");
        check(!UnlockRules.allowed(cat, l, "finisher", "t:a"), "locked target refused without grant");
        check(UnlockRules.allowed(cat, l, "other", "t:a"), "lock is per category");
    }

    private void grantIsIdempotent() {
        UnlockCatalog cat = catalog(u("x:lock_a", "t:a"));
        UnlockLedger l = new UnlockLedger();
        check(l.grant("x:lock_a", "quest:x:q", 10), "first grant returns true");
        check(!l.grant("x:lock_a", "quest:x:q", 20), "second grant returns false");
        check(!l.grant("x:lock_a", "admin", 30), "grant from another source returns false");
        check(l.grants().size() == 1 && l.grants().get("x:lock_a").time() == 10 && l.grants().get("x:lock_a").source().equals("quest:x:q"),
                "repeat grants keep the first source and time");
        check(UnlockRules.allowed(cat, l, "finisher", "t:a"), "granted target allowed");
        check(!l.grant("", "admin", 0) && !l.grant(null, "admin", 0), "blank id refused");
    }

    private void revokeAndRegrant() {
        UnlockCatalog cat = catalog(u("x:lock_a", "t:a"));
        UnlockLedger l = new UnlockLedger();
        l.grant("x:lock_a", "admin", 1);
        check(l.revoke("x:lock_a"), "revoke returns true");
        check(!l.revoke("x:lock_a"), "second revoke returns false");
        check(!UnlockRules.allowed(cat, l, "finisher", "t:a"), "revoked target locked again");
        check(l.grant("x:lock_a", "admin", 2), "grant after revoke works");
    }

    private void questRequirement() {
        UnlockCatalog cat = catalog(u("x:lock_a", "t:a", new UnlockRequirement.Quest("x:q")));
        UnlockLedger l = new UnlockLedger();
        check(UnlockRules.evaluate(cat, l, UnlockFacts.NONE, 0).isEmpty(), "quest not done grants nothing");
        UnlockFacts done = facts(Set.of(), Set.of("x:q"));
        check(UnlockRules.evaluate(cat, l, done, 5).equals(List.of("x:lock_a")), "quest done grants the unlock");
        check(l.grants().get("x:lock_a").source().equals(UnlockRules.SOURCE_REQUIREMENTS), "requirement grant source");
        check(UnlockRules.evaluate(cat, l, done, 6).isEmpty(), "second evaluate grants nothing (idempotent)");
        check(l.grants().get("x:lock_a").time() == 5, "second evaluate keeps the first time");
        // an explicit-only unlockable is never granted by evaluate
        UnlockCatalog explicit = catalog(u("x:lock_b", "t:b"));
        UnlockLedger l2 = new UnlockLedger();
        check(UnlockRules.evaluate(explicit, l2, done, 0).isEmpty(), "unlockable without requirements is explicit-only");
    }

    private void chainAndAnyAll() {
        UnlockCatalog cat = catalog(
                u("x:c", "t:c", new UnlockRequirement.Unlock("x:b")),
                u("x:b", "t:b", new UnlockRequirement.Unlock("x:a")),
                u("x:a", "t:a", new UnlockRequirement.Skill("s:one")),
                u("x:d", "t:d", new UnlockRequirement.Any(List.of(new UnlockRequirement.Skill("s:two"),
                        new UnlockRequirement.All(List.of(new UnlockRequirement.Quest("q:1"), new UnlockRequirement.Quest("q:2")))))));
        check(cat.problems().isEmpty(), "chain catalog loads without problems: " + cat.problems());
        UnlockLedger l = new UnlockLedger();
        List<String> got = UnlockRules.evaluate(cat, l, facts(Set.of("s:one"), Set.of("q:1")), 1);
        check(got.size() == 3 && got.containsAll(List.of("x:a", "x:b", "x:c")), "chain grants to fixpoint in one call: " + got);
        check(!l.has("x:d"), "all() with one quest missing is not met");
        check(UnlockRules.evaluate(cat, l, facts(Set.of("s:one"), Set.of("q:1", "q:2")), 2).equals(List.of("x:d")), "all() met grants");
        UnlockLedger l2 = new UnlockLedger();
        UnlockRules.evaluate(cat, l2, facts(Set.of("s:two"), Set.of()), 3);
        check(l2.has("x:d") && !l2.has("x:a"), "any() met by one branch");
        List<String> lines = UnlockRules.explain(cat.get("x:d"), l2, facts(Set.of("s:two"), Set.of()));
        check(lines.size() == 1 && lines.get(0).startsWith("[x] any("), "explain marks met requirement: " + lines);
    }

    private void bossMarks() {
        UnlockCatalog cat = catalog(
                u("x:a", "t:a", new UnlockRequirement.BossDefeat("m:wither")),
                u("x:b", "t:b", new UnlockRequirement.BossExecution("m:wither")));
        UnlockLedger l = new UnlockLedger();
        check(l.mark(UnlockRequirement.bossDefeatMark("m:wither")), "first mark true");
        check(!l.mark(UnlockRequirement.bossDefeatMark("m:wither")), "repeat mark false (idempotent)");
        UnlockRules.evaluate(cat, l, UnlockFacts.NONE, 0);
        check(l.has("x:a") && !l.has("x:b"), "defeat mark satisfies boss_defeat only");
        l.mark(UnlockRequirement.bossExecutionMark("m:wither"));
        UnlockRules.evaluate(cat, l, UnlockFacts.NONE, 0);
        check(l.has("x:b"), "execution mark satisfies boss_execution");
    }

    private void playersAreIsolated() {
        UnlockCatalog cat = catalog(u("x:a", "t:a", new UnlockRequirement.Quest("x:q")), u("x:b", "t:b"));
        UnlockLedger p1 = new UnlockLedger();
        UnlockLedger p2 = new UnlockLedger();
        p1.grant("x:b", "admin", 0);
        UnlockRules.evaluate(cat, p1, facts(Set.of(), Set.of("x:q")), 0);
        UnlockRules.evaluate(cat, p2, UnlockFacts.NONE, 0);
        check(p1.has("x:a") && p1.has("x:b"), "player one holds both");
        check(p2.grants().isEmpty(), "player two holds nothing");
        check(!UnlockRules.allowed(cat, p2, "finisher", "t:a") && !UnlockRules.allowed(cat, p2, "finisher", "t:b"), "player two still locked");
    }

    private void validation() {
        List<String> early = List.of("x:bad_json: requires[0].type: unknown requirement type foo");
        UnlockCatalog cat = UnlockCatalog.build(List.of(
                new Unlockable("x:cat", "mount", "t:a", List.of(), false, ""),
                u("x:unknown_target", "t:zzz"),
                u("x:npc", "t:npc"),
                u("x:first", "t:a"),
                u("x:second", "t:a"),
                u("x:first", "t:b"),
                u("x:missing", "t:b", new UnlockRequirement.Unlock("x:nope")),
                u("x:needs_missing", "t:c", new UnlockRequirement.Unlock("x:missing"))),
                false, UnlockRulesCheck::targetProblem, early);
        List<String> p = cat.problems();
        check(p.contains(early.get(0)), "reader problems are kept");
        check(has(p, "x:cat: category: unknown category mount"), "unknown category refused: " + p);
        check(has(p, "x:unknown_target: target: unknown finisher t:zzz"), "unknown target refused");
        check(has(p, "x:npc: target: only common finishers"), "NPC-exclusive target refused");
        check(has(p, "x:second: target: t:a is already locked by x:first"), "second lock on same target refused");
        check(has(p, "x:first: duplicate id"), "duplicate id refused");
        check(has(p, "x:missing: requires: unlock x:nope is not loaded"), "missing unlock reference refused");
        check(has(p, "x:needs_missing: requires: unlock x:missing is not loaded"), "reference to a refused unlockable refused");
        // targets are few in this fixture, so cycles and shapes get their own catalog
        UnlockCatalog cyc = catalog(
                u("x:cy1", "t:a", new UnlockRequirement.Unlock("x:cy2")),
                u("x:cy2", "t:b", new UnlockRequirement.Unlock("x:cy1")),
                u("x:ok", "t:c", new UnlockRequirement.Skill("s:one")),
                u("x:empty_any", "t:d", new UnlockRequirement.Any(List.of())));
        check(has(cyc.problems(), "x:cy1: requires: circular") && has(cyc.problems(), "x:cy2: requires: circular"),
                "cycle refused: " + cyc.problems());
        check(has(cyc.problems(), "x:empty_any: requires[0].of: empty list"), "empty any refused with field path");
        check(cyc.size() == 1 && cyc.get("x:ok") != null, "only the valid definition of the cycle catalog loads");
        check(cat.get("x:first") != null && cat.lockFor("finisher", "t:a").id().equals("x:first"), "valid definition still loads");
        check(cat.get("x:second") == null && cat.get("x:npc") == null && cat.get("x:missing") == null, "refused definitions are left out");
        // depth and node limits
        UnlockRequirement deep = new UnlockRequirement.Skill("s:x");
        for (int i = 0; i < UnlockCatalog.MAX_DEPTH + 1; i++) deep = new UnlockRequirement.All(List.of(deep));
        UnlockCatalog tooDeep = catalog(u("x:deep", "t:a", deep));
        check(tooDeep.size() == 0 && has(tooDeep.problems(), "x:deep: requires[0]"), "too deep refused: " + tooDeep.problems());
        List<UnlockRequirement> many = new ArrayList<>();
        for (int i = 0; i <= UnlockCatalog.MAX_NODES; i++) many.add(new UnlockRequirement.Skill("s:" + i));
        UnlockCatalog tooMany = catalog(new Unlockable("x:many", "finisher", "t:a", many, false, ""));
        check(tooMany.size() == 0 && has(tooMany.problems(), "more than " + UnlockCatalog.MAX_NODES), "too many requirements refused");
    }

    private void devFixtures() {
        Unlockable dev = new Unlockable("x:dev", "finisher", "t:a", List.of(), true, "fixture");
        UnlockCatalog off = UnlockCatalog.build(List.of(dev), false, UnlockRulesCheck::targetProblem, List.of());
        UnlockCatalog on = UnlockCatalog.build(List.of(dev), true, UnlockRulesCheck::targetProblem, List.of());
        check(off.size() == 0 && off.problems().isEmpty(), "dev_only skipped silently when fixtures are off");
        check(on.size() == 1 && on.devCount() == 1, "dev_only loaded when fixtures are on");
        check(UnlockRules.allowed(off, new UnlockLedger(), "finisher", "t:a"), "fixtures off: target free");
        check(!UnlockRules.allowed(on, new UnlockLedger(), "finisher", "t:a"), "fixtures on: target locked");
    }

    private void ledgerLimitsAndCopy() {
        UnlockLedger l = new UnlockLedger();
        for (int i = 0; i < UnlockLedger.MAX_GRANTS + 10; i++) l.grant("g:" + i, "admin", i);
        check(l.grants().size() == UnlockLedger.MAX_GRANTS, "grants are bounded");
        for (int i = 0; i < UnlockLedger.MAX_MARKS + 10; i++) l.mark("m/" + i);
        check(l.marks().size() == UnlockLedger.MAX_MARKS, "marks are bounded");
        check(!l.grant("x".repeat(UnlockLedger.MAX_TEXT + 1), "admin", 0), "over-long id refused");
        UnlockLedger small = new UnlockLedger();
        small.grant("a:1", "s".repeat(UnlockLedger.MAX_TEXT + 50), 3);
        check(small.grants().get("a:1").source().length() == UnlockLedger.MAX_TEXT, "over-long source truncated");
        small.mark("boss_defeat/m:w");
        UnlockLedger copy = small.copy();
        check(copy.equals(small) && copy.hashCode() == small.hashCode(), "copy is equal");
        copy.grant("a:2", "admin", 4);
        check(!small.has("a:2"), "copy is independent");
        UnlockLedger rebuilt = new UnlockLedger(small.grants(), small.marks());
        check(rebuilt.equals(small), "rebuild from maps keeps state (save/load round trip)");
        small.clear();
        check(small.grants().isEmpty() && small.marks().isEmpty(), "clear empties");
    }

    /**
     * Property test on random catalogs and players: evaluate is idempotent and monotone, never grants an explicit-only
     * unlockable, everything it grants has its requirements met afterwards, and an empty catalog changes nothing.
     */
    private void property(long seed, int rounds) {
        Random rnd = new Random(seed);
        String[] targets = FINISHERS.stream().filter(t -> !t.equals("t:npc")).sorted().toArray(String[]::new);
        for (int round = 0; round < rounds; round++) {
            List<Unlockable> defs = new ArrayList<>();
            int n = 1 + rnd.nextInt(targets.length);
            for (int i = 0; i < n; i++) {
                List<UnlockRequirement> req = new ArrayList<>();
                int k = rnd.nextInt(3);
                for (int j = 0; j < k; j++) req.add(randomReq(rnd, i, 2));
                defs.add(u("p:" + i, targets[i], req.toArray(UnlockRequirement[]::new)));
            }
            UnlockCatalog cat = UnlockCatalog.build(defs, false, UnlockRulesCheck::targetProblem, List.of());
            Set<String> skills = new HashSet<>();
            Set<String> quests = new HashSet<>();
            for (int i = 0; i < 4; i++) {
                if (rnd.nextBoolean()) skills.add("s:" + i);
                if (rnd.nextBoolean()) quests.add("q:" + i);
            }
            UnlockLedger l = new UnlockLedger();
            if (rnd.nextBoolean()) l.mark(UnlockRequirement.bossDefeatMark("m:" + rnd.nextInt(2)));
            if (!cat.definitions().isEmpty() && rnd.nextInt(4) == 0) l.grant(cat.definitions().get(0).id(), "admin", 0);
            UnlockLedger before = l.copy();
            UnlockFacts f = facts(skills, quests);
            List<String> first = UnlockRules.evaluate(cat, l, f, round);
            UnlockLedger afterFirst = l.copy();
            List<String> second = UnlockRules.evaluate(cat, l, f, round + 1);
            check(second.isEmpty() && l.equals(afterFirst), "round " + round + ": evaluate is idempotent");
            check(before.grants().keySet().stream().allMatch(l::has), "round " + round + ": evaluate never removes grants");
            for (String id : first) {
                Unlockable def = cat.get(id);
                check(def != null && def.automatic(), "round " + round + ": granted only automatic unlockables (" + id + ")");
                if (def != null) check(UnlockRules.allMet(def.requires(), l, f), "round " + round + ": granted " + id + " has its requirements met");
            }
            for (Unlockable def : cat.definitions()) {
                if (def.automatic() && !l.has(def.id())) {
                    check(!UnlockRules.allMet(def.requires(), l, f), "round " + round + ": fixpoint reached (" + def.id() + " due but missing)");
                }
            }
            UnlockLedger untouched = before.copy();
            check(UnlockRules.evaluate(UnlockCatalog.EMPTY, untouched, f, 0).isEmpty() && untouched.equals(before),
                    "round " + round + ": empty catalog changes nothing");
        }
    }

    private static UnlockRequirement randomReq(Random rnd, int self, int depth) {
        int pick = rnd.nextInt(depth > 0 ? 7 : 5);
        return switch (pick) {
            case 0 -> new UnlockRequirement.Skill("s:" + rnd.nextInt(4));
            case 1 -> new UnlockRequirement.Quest("q:" + rnd.nextInt(4));
            case 2 -> new UnlockRequirement.BossDefeat("m:" + rnd.nextInt(2));
            case 3 -> new UnlockRequirement.BossExecution("m:" + rnd.nextInt(2));
            // only earlier ids, so random catalogs never contain cycles (cycles are covered by validation())
            case 4 -> self > 0 ? new UnlockRequirement.Unlock("p:" + rnd.nextInt(self)) : new UnlockRequirement.Skill("s:0");
            case 5 -> new UnlockRequirement.All(List.of(randomReq(rnd, self, depth - 1), randomReq(rnd, self, depth - 1)));
            default -> new UnlockRequirement.Any(List.of(randomReq(rnd, self, depth - 1), randomReq(rnd, self, depth - 1)));
        };
    }

    private static boolean has(List<String> problems, String prefix) {
        for (String p : problems) if (p.startsWith(prefix) || p.contains(prefix)) return true;
        return false;
    }
}
