package com.respectcraft.unlock.rules;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * One player's unlock state (Stage 4.19): granted unlockables (with the source and game time of the grant) and
 * progression marks written by sources such as the boss-defeat path. Mutable, owned by the player attachment
 * {@code respectcraft:unlocks}; every operation is idempotent. Ids that the catalog no longer knows are kept (data may
 * come back), and both collections are bounded so a broken data pack cannot grow a save without limit.
 */
public final class UnlockLedger {
    public static final int MAX_GRANTS = 2048;
    public static final int MAX_MARKS = 2048;
    public static final int MAX_TEXT = 256;

    /** Who granted it ({@code admin}, {@code quest:<id>}, {@code requirements}, ...) and the game time. */
    public record Grant(String source, long time) {}

    private final LinkedHashMap<String, Grant> grants = new LinkedHashMap<>();
    private final LinkedHashSet<String> marks = new LinkedHashSet<>();

    public UnlockLedger() {}

    public UnlockLedger(Map<String, Grant> grants, Iterable<String> marks) {
        grants.forEach(this::grant0);
        for (String m : marks) mark(m);
    }

    private void grant0(String id, Grant g) { grant(id, g.source(), g.time()); }

    /** Records a grant. False when it was already granted, the id is blank or the ledger is full. */
    public boolean grant(String id, String source, long time) {
        if (id == null || id.isBlank() || id.length() > MAX_TEXT || grants.containsKey(id) || grants.size() >= MAX_GRANTS) return false;
        String s = source == null ? "" : source.length() > MAX_TEXT ? source.substring(0, MAX_TEXT) : source;
        grants.put(id, new Grant(s, time));
        return true;
    }

    /** Removes a grant. False when it was not granted. */
    public boolean revoke(String id) { return grants.remove(id) != null; }

    /** Records a progression mark. False when it was already there, blank or the ledger is full. */
    public boolean mark(String mark) {
        if (mark == null || mark.isBlank() || mark.length() > MAX_TEXT || marks.size() >= MAX_MARKS) return false;
        return marks.add(mark);
    }

    public boolean has(String id) { return grants.containsKey(id); }

    public boolean hasMark(String mark) { return marks.contains(mark); }

    public Map<String, Grant> grants() { return Collections.unmodifiableMap(grants); }

    public Set<String> marks() { return Collections.unmodifiableSet(marks); }

    public UnlockLedger copy() { return new UnlockLedger(grants, marks); }

    /** Empties the ledger (tests and the dev probe only). */
    public void clear() {
        grants.clear();
        marks.clear();
    }

    @Override public boolean equals(Object o) {
        return o instanceof UnlockLedger l && l.grants.equals(grants) && l.marks.equals(marks);
    }

    @Override public int hashCode() { return grants.hashCode() * 31 + marks.hashCode(); }
}
