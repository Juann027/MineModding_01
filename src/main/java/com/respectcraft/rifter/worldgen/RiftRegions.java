package com.respectcraft.rifter.worldgen;

/**
 * Region layout of the experimental rift level (Dimension Rifter Phase 2). Pure. Each allocated procedural destination
 * owns one square region of {@link #SIZE} blocks on a {@link #GRID}×{@link #GRID} grid; its terrain fills the inner
 * {@link #LAND_RADIUS} blocks around the region centre and fades to void by {@link #VOID_RADIUS}, so neighbouring regions
 * never touch (≥ {@code SIZE - 2·VOID_RADIUS} blocks of void between them). Index 0 is centred at (0, 0).
 */
public final class RiftRegions {
    private RiftRegions() {}

    public static final int SIZE = 2048;
    public static final int GRID = 32;
    public static final int MAX_REGIONS = GRID * GRID;
    public static final int LAND_RADIUS = 640;
    public static final int VOID_RADIUS = 760;

    public static int centerX(int index) { return (index % GRID) * SIZE; }

    public static int centerZ(int index) { return (index / GRID) * SIZE; }

    /** Region index of a block column, or -1 outside the grid. */
    public static int indexOf(int blockX, int blockZ) {
        int rx = Math.floorDiv(blockX + SIZE / 2, SIZE), rz = Math.floorDiv(blockZ + SIZE / 2, SIZE);
        if (rx < 0 || rz < 0 || rx >= GRID || rz >= GRID) return -1;
        return rz * GRID + rx;
    }

    /** 1 inside the land radius, 0 beyond the void radius, smooth in between (square distance). */
    public static double falloff(int blockX, int blockZ, int index) {
        double d = Math.max(Math.abs(blockX - centerX(index)), Math.abs(blockZ - centerZ(index)));
        if (d <= LAND_RADIUS) return 1;
        if (d >= VOID_RADIUS) return 0;
        double t = (VOID_RADIUS - d) / (VOID_RADIUS - LAND_RADIUS);
        return t * t * (3 - 2 * t);
    }
}
