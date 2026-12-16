package com.respectcraft.network;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Client copy of the player's own unlocks (Stage 4.19). Read-only, cleared on logout, never decides anything: the server
 * validates every finisher. Kept for the future selector/UI (out of scope of this stage).
 */
public final class UnlockClientCache {
    private UnlockClientCache() {}

    private static final Set<String> GRANTED = new LinkedHashSet<>();
    private static int revision;

    public static synchronized void set(List<String> granted) {
        GRANTED.clear();
        GRANTED.addAll(granted);
        revision++;
    }

    public static synchronized boolean has(String id) { return GRANTED.contains(id); }

    public static synchronized Set<String> granted() { return Set.copyOf(GRANTED); }

    public static synchronized int revision() { return revision; }

    public static synchronized void clear() {
        GRANTED.clear();
        revision++;
    }
}
