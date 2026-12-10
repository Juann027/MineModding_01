package com.respectcraft.network;

import java.util.ArrayDeque;
import java.util.Deque;
import javax.annotation.Nullable;

/**
 * Client view of the Dimension Rifter (Phase 1): the latest snapshot and the pending results, read by the screen. Visual
 * cache only (no client classes here), bounded, cleared on logout.
 */
public final class RifterClientCache {
    private RifterClientCache() {}

    private static final int MAX_RESULTS = 8;
    @Nullable private static RifterNetworking.Snapshot snapshot;
    private static int revision;
    private static long snapshotAt;
    private static final Deque<RifterNetworking.Result> RESULTS = new ArrayDeque<>();

    public static synchronized void accept(RifterNetworking.Snapshot s) {
        snapshot = s;
        snapshotAt = System.currentTimeMillis();
        revision++;
    }

    public static synchronized void accept(RifterNetworking.Result r) {
        if (RESULTS.size() >= MAX_RESULTS) RESULTS.pollFirst();
        RESULTS.addLast(r);
    }

    @Nullable public static synchronized RifterNetworking.Snapshot snapshot() { return snapshot; }

    private static java.util.List<RifterNetworking.MaterialView> materials = java.util.List.of();
    @Nullable private static RifterNetworking.ResonancePreview preview;
    private static int previewRevision;

    public static synchronized void accept(RifterNetworking.ResonanceCatalogSync s) { materials = s.materials(); }

    public static synchronized void accept(RifterNetworking.ResonancePreview p) {
        preview = p;
        previewRevision++;
    }

    public static synchronized java.util.List<RifterNetworking.MaterialView> materials() { return materials; }

    @Nullable public static synchronized RifterNetworking.ResonancePreview preview() { return preview; }

    public static synchronized int previewRevision() { return previewRevision; }

    public static synchronized int revision() { return revision; }

    /** Wall-clock millis when the current snapshot arrived (progress bars time the stage from here). */
    public static synchronized long snapshotAt() { return snapshotAt; }

    @Nullable public static synchronized RifterNetworking.Result pollResult() { return RESULTS.pollFirst(); }

    public static synchronized void clear() {
        snapshot = null;
        RESULTS.clear();
        materials = java.util.List.of();
        preview = null;
        revision++;
    }
}
