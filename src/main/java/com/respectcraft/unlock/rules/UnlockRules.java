package com.respectcraft.unlock.rules;

import java.util.ArrayList;
import java.util.List;

/**
 * The unlock rules (Stage 4.19), pure and deterministic. Only the server calls them; the client never decides.
 * <ul>
 *   <li>{@link #allowed}: content without an unlockable is always allowed; locked content needs the grant.</li>
 *   <li>{@link #evaluate}: grants every automatic unlockable whose requirements hold, repeating until nothing changes
 *       (an unlock may satisfy another's {@code unlock} requirement). Idempotent: a second call grants nothing.</li>
 * </ul>
 */
public final class UnlockRules {
    /** Source written on grants made by {@link #evaluate}. */
    public static final String SOURCE_REQUIREMENTS = "requirements";

    private UnlockRules() {}

    public static boolean allowed(UnlockCatalog catalog, UnlockLedger ledger, String category, String target) {
        Unlockable lock = catalog.lockFor(category, target);
        return lock == null || ledger.has(lock.id());
    }

    public static boolean met(UnlockRequirement r, UnlockLedger ledger, UnlockFacts facts) {
        if (r instanceof UnlockRequirement.Skill s) return facts.hasSkill(s.id());
        if (r instanceof UnlockRequirement.Quest q) return facts.questDone(q.id());
        if (r instanceof UnlockRequirement.BossDefeat b) return ledger.hasMark(UnlockRequirement.bossDefeatMark(b.entity()));
        if (r instanceof UnlockRequirement.BossExecution b) return ledger.hasMark(UnlockRequirement.bossExecutionMark(b.entity()));
        if (r instanceof UnlockRequirement.Unlock u) return ledger.has(u.id());
        if (r instanceof UnlockRequirement.All a) return allMet(a.of(), ledger, facts);
        if (r instanceof UnlockRequirement.Any a) {
            for (UnlockRequirement c : a.of()) if (met(c, ledger, facts)) return true;
            return false;
        }
        return false;
    }

    public static boolean allMet(List<UnlockRequirement> list, UnlockLedger ledger, UnlockFacts facts) {
        for (UnlockRequirement r : list) if (!met(r, ledger, facts)) return false;
        return true;
    }

    /** Grants every due automatic unlockable; returns the ids granted now, in grant order. */
    public static List<String> evaluate(UnlockCatalog catalog, UnlockLedger ledger, UnlockFacts facts, long time) {
        List<String> granted = new ArrayList<>();
        List<Unlockable> defs = catalog.definitions();
        boolean changed = true;
        // each pass grants at least one or stops; bounded by the catalog size
        for (int pass = 0; changed && pass <= defs.size(); pass++) {
            changed = false;
            for (Unlockable u : defs) {
                if (!u.automatic() || ledger.has(u.id())) continue;
                if (allMet(u.requires(), ledger, facts) && ledger.grant(u.id(), SOURCE_REQUIREMENTS, time)) {
                    granted.add(u.id());
                    changed = true;
                }
            }
        }
        return granted;
    }

    /** One readable line per top-level requirement, for admin diagnostics ({@code [x]} = met). */
    public static List<String> explain(Unlockable u, UnlockLedger ledger, UnlockFacts facts) {
        List<String> out = new ArrayList<>();
        for (UnlockRequirement r : u.requires()) out.add((met(r, ledger, facts) ? "[x] " : "[ ] ") + describe(r));
        return out;
    }

    public static String describe(UnlockRequirement r) {
        if (r instanceof UnlockRequirement.Skill s) return "skill " + s.id();
        if (r instanceof UnlockRequirement.Quest q) return "quest " + q.id();
        if (r instanceof UnlockRequirement.BossDefeat b) return "boss_defeat " + b.entity();
        if (r instanceof UnlockRequirement.BossExecution b) return "boss_execution " + b.entity();
        if (r instanceof UnlockRequirement.Unlock u) return "unlock " + u.id();
        if (r instanceof UnlockRequirement.All a) return "all(" + String.join(", ", a.of().stream().map(UnlockRules::describe).toList()) + ")";
        if (r instanceof UnlockRequirement.Any a) return "any(" + String.join(", ", a.of().stream().map(UnlockRules::describe).toList()) + ")";
        return r.type();
    }
}
