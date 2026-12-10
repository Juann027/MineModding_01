package com.respectcraft.rifter.worldgen;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;

/**
 * Thread-safe view of the allocated regions for the chunk generator and biome source (Dimension Rifter Phase 2). Owned by
 * the world's {@link RiftProfileStore} (one per server, never static), attached to the rift level's generator when the
 * level loads. Workers only read {@link #terrain} and add to {@link #touched}: a region whose chunks were generated before
 * it was allocated (somebody flew into empty void) is never allocated afterwards, so a destination never gets a void patch.
 */
public final class RiftRegionTable {
    final Map<Integer, RiftTerrain> terrains = new ConcurrentHashMap<>();
    final Set<Integer> touched = ConcurrentHashMap.newKeySet();
    @Nullable volatile Runnable onTouched;

    @Nullable public RiftTerrain terrain(int region) { return region < 0 ? null : terrains.get(region); }

    /** Called by a worker that generated a chunk of an unallocated region. */
    public void touch(int region) {
        if (region >= 0 && touched.add(region)) {
            Runnable r = onTouched;
            if (r != null) r.run();
        }
    }

    public boolean touched(int region) { return touched.contains(region); }

    public int size() { return terrains.size(); }
}
