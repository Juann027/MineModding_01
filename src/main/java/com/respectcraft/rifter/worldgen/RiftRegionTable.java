package com.respectcraft.rifter.worldgen;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;

/**
 * Thread-safe state of every region of the experimental rift level (Dimension Rifter Phase 2, hardened in 2.1). Owned by
 * the world's {@link RiftProfileStore} (one per server, never static), attached to the rift level's generator and biome
 * source when the level loads.
 *
 * <p><b>One atomic slot per region</b> ({@link ConcurrentHashMap#putIfAbsent}): empty = free, a {@link RiftTerrain} =
 * allocated, {@link Mark#TOUCHED} = chunks of its footprint were generated while it was free (void), {@link Mark} other =
 * quarantined (save problem or unsupported algorithm: nothing new is generated there and travel is refused). The server
 * thread allocates with {@link #assign}; a chunk worker that finds a free slot claims it as touched with {@link #resolve}.
 * Both use {@code putIfAbsent} on the same key, so exactly one wins: a region can never get void chunks and then terrain
 * (the Phase 2 check-then-put race), and a chunk is never generated with a profile assigned halfway through.
 *
 * <p>Only chunks inside a region's <em>footprint</em> ({@link RiftRegions#inFootprint}) touch it: chunks loaded in the void
 * margin by a neighbour's view distance never use up a free region.
 */
public final class RiftRegionTable {
    /** Slot states other than an allocated terrain. Persistent names (diagnostics). */
    public enum Mark {
        /** Footprint chunks were generated while free: never allocated afterwards. */
        TOUCHED,
        /** Two stored destinations claim this region (manual edit or corrupted save): nobody gets it. */
        CONFLICT,
        /** The destination's entry could not be read: its region is kept, nothing new is generated there. */
        CORRUPT,
        /** Allocated with a terrain algorithm this build does not have: nothing new is generated there. */
        UNSUPPORTED
    }

    private final ConcurrentHashMap<Integer, Object> slots = new ConcurrentHashMap<>();
    @Nullable volatile Runnable onTouched;

    /** Allocated terrain of a region, or null (free, touched or quarantined). Never changes the table. */
    @Nullable
    public RiftTerrain terrain(int region) {
        return region < 0 ? null : slots.get(region) instanceof RiftTerrain t ? t : null;
    }

    /** Mark of a non-allocated region, or null (free or allocated). */
    @Nullable
    public Mark mark(int region) {
        return region < 0 ? null : slots.get(region) instanceof Mark m ? m : null;
    }

    /**
     * Worker path (chunk generator, biome source): the terrain to generate at block column (x, z) of {@code region}, or null
     * for void. A free region whose footprint contains (x, z) is claimed as {@link Mark#TOUCHED} atomically.
     */
    @Nullable
    public RiftTerrain resolve(int region, int x, int z) {
        if (region < 0) return null;
        Object v = slots.get(region);
        if (v == null && RiftRegions.inFootprint(x, z, region)) {
            Object prev = slots.putIfAbsent(region, Mark.TOUCHED);
            if (prev == null) {
                Runnable r = onTouched;
                if (r != null) r.run();
                return null;
            }
            v = prev;
        }
        return v instanceof RiftTerrain t ? t : null;
    }

    /** Server thread: gives a free region to a terrain. False when the slot is taken (allocated, touched or quarantined). */
    boolean assign(int region, RiftTerrain terrain) {
        return slots.putIfAbsent(region, terrain) == null;
    }

    /** Load-time marks (touched from the save or from region files, quarantine). Never replaces an allocated terrain. */
    void markIfFree(int region, Mark mark) {
        if (region >= 0 && region < RiftRegions.MAX_REGIONS) slots.putIfAbsent(region, mark);
    }

    /** Load-time quarantine: replaces whatever is there (used before any chunk is generated). */
    void quarantine(int region, Mark mark) {
        if (region >= 0 && region < RiftRegions.MAX_REGIONS) slots.put(region, mark);
    }

    public boolean free(int region) { return region >= 0 && region < RiftRegions.MAX_REGIONS && !slots.containsKey(region); }

    public boolean touched(int region) { return slots.get(region) == Mark.TOUCHED; }

    /** Number of allocated regions. */
    public int size() {
        int n = 0;
        for (Object v : slots.values()) if (v instanceof RiftTerrain) n++;
        return n;
    }

    /** Sorted copy of the non-free slots (diagnostics and saving): region → terrain or mark. */
    public Map<Integer, Object> snapshot() { return new TreeMap<>(slots); }
}
