package com.respectcraft.network;

import com.respectcraft.finisher.loadout.FinisherLoadout;
import java.util.List;

/**
 * Client copy of the player's own finisher loadout (roadmap item 4). Read-only, cleared on logout; the server decides
 * every finisher. {@link #revision()} lets views notice a new sync.
 */
public final class FinisherLoadoutClientCache {
    private FinisherLoadoutClientCache() {}

    private static FinisherLoadout.Mode mode = FinisherLoadout.Mode.RANDOM;
    private static List<String> preset = List.of();
    private static List<FinisherLoadoutNetworking.Entry> entries = List.of();
    private static boolean received;
    private static int revision;

    public static synchronized void set(FinisherLoadoutNetworking.Sync sync) {
        mode = FinisherLoadout.Mode.byOrdinal(sync.mode());
        preset = List.copyOf(sync.preset());
        entries = List.copyOf(sync.entries());
        received = true;
        revision++;
    }

    public static synchronized FinisherLoadout.Mode mode() { return mode; }

    public static synchronized List<String> preset() { return preset; }

    public static synchronized List<FinisherLoadoutNetworking.Entry> entries() { return entries; }

    public static synchronized boolean received() { return received; }

    public static synchronized int revision() { return revision; }

    public static synchronized void clear() {
        mode = FinisherLoadout.Mode.RANDOM;
        preset = List.of();
        entries = List.of();
        received = false;
        revision++;
    }
}
