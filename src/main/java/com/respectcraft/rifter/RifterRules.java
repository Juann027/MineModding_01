package com.respectcraft.rifter;

/** Pure rules of the Dimension Rifter (no Minecraft state; covered by the self-test). */
public final class RifterRules {
    private RifterRules() {}

    /**
     * Request limiter: at least {@code minInterval} ticks between requests and at most {@code max} per {@code window}
     * ticks. Protects the server from GUI spam and destination-code brute force.
     */
    public static final class Limiter {
        private final int minInterval, window, max;
        private long last = Long.MIN_VALUE / 2, windowStart = Long.MIN_VALUE / 2;
        private int count;

        public Limiter(int minInterval, int window, int max) {
            this.minInterval = minInterval;
            this.window = window;
            this.max = max;
        }

        public boolean allow(long now) {
            if (now - last < minInterval) return false;
            if (now - windowStart >= window) {
                windowStart = now;
                count = 0;
            }
            if (count >= max) return false;
            count++;
            last = now;
            return true;
        }
    }

    /** Coordinate scale between two dimension types (vanilla teleport scale), clamped to a sane range. */
    public static double scale(double fromScale, double toScale) {
        if (fromScale <= 0 || toScale <= 0) return 1.0;
        return Math.max(1.0 / 128.0, Math.min(128.0, fromScale / toScale));
    }

    /** Clamps a horizontal coordinate inside a border (center ± half size) with a safety margin. */
    public static double clampToBorder(double v, double center, double halfSize, double margin) {
        double min = center - halfSize + margin, max = center + halfSize - margin;
        if (min > max) return center;
        return Math.max(min, Math.min(max, v));
    }

    /** Progress 0..1 of a staged action (for the GUI). */
    public static float progress(long elapsed, long total) {
        if (total <= 0) return 1F;
        return Math.max(0F, Math.min(1F, elapsed / (float) total));
    }

    /** Deterministic scan seed for (world seed, player, scan number). */
    public static long scanSeed(long worldSeed, long uuidMost, long uuidLeast, int scans) {
        long h = worldSeed ^ (uuidMost * 0x9E3779B97F4A7C15L) ^ Long.rotateLeft(uuidLeast, 21);
        h ^= (scans + 1L) * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return h;
    }
}
