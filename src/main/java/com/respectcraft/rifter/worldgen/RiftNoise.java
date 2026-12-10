package com.respectcraft.rifter.worldgen;

import java.util.SplittableRandom;

/**
 * Classic gradient (Perlin) noise, 2D and 3D, owned by the mod (Dimension Rifter Phase 2). Deliberately not Minecraft's
 * noise classes: profile generation version 1 must produce the same terrain forever, whatever a future Minecraft changes.
 * Pure and immutable (thread-safe: chunk generation runs on worker threads). Output roughly in [-1, 1].
 */
public final class RiftNoise {
    private final int[] perm = new int[512];
    private final double ox, oy, oz;

    public RiftNoise(long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) p[i] = i;
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) perm[i] = p[i & 255];
        ox = r.nextDouble() * 256;
        oy = r.nextDouble() * 256;
        oz = r.nextDouble() * 256;
    }

    private static double fade(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }

    private static double lerp(double t, double a, double b) { return a + t * (b - a); }

    private static double grad3(int h, double x, double y, double z) {
        int g = h & 15;
        double u = g < 8 ? x : y, v = g < 4 ? y : g == 12 || g == 14 ? x : z;
        return ((g & 1) == 0 ? u : -u) + ((g & 2) == 0 ? v : -v);
    }

    private static double grad2(int h, double x, double y) {
        return switch (h & 7) {
            case 0 -> x + y;
            case 1 -> -x + y;
            case 2 -> x - y;
            case 3 -> -x - y;
            case 4 -> x;
            case 5 -> -x;
            case 6 -> y;
            default -> -y;
        };
    }

    public double noise2(double x, double y) {
        x += ox;
        y += oy;
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        double xf = x - xi, yf = y - yi;
        int X = xi & 255, Y = yi & 255;
        double u = fade(xf), v = fade(yf);
        int aa = perm[perm[X] + Y], ab = perm[perm[X] + Y + 1], ba = perm[perm[X + 1] + Y], bb = perm[perm[X + 1] + Y + 1];
        return lerp(v, lerp(u, grad2(aa, xf, yf), grad2(ba, xf - 1, yf)), lerp(u, grad2(ab, xf, yf - 1), grad2(bb, xf - 1, yf - 1))) * 0.7;
    }

    public double noise3(double x, double y, double z) {
        x += ox;
        y += oy;
        z += oz;
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double xf = x - xi, yf = y - yi, zf = z - zi;
        int X = xi & 255, Y = yi & 255, Z = zi & 255;
        double u = fade(xf), v = fade(yf), w = fade(zf);
        int A = perm[X] + Y, AA = perm[A] + Z, AB = perm[A + 1] + Z, B = perm[X + 1] + Y, BA = perm[B] + Z, BB = perm[B + 1] + Z;
        return lerp(w,
                lerp(v, lerp(u, grad3(perm[AA], xf, yf, zf), grad3(perm[BA], xf - 1, yf, zf)),
                        lerp(u, grad3(perm[AB], xf, yf - 1, zf), grad3(perm[BB], xf - 1, yf - 1, zf))),
                lerp(v, lerp(u, grad3(perm[AA + 1], xf, yf, zf - 1), grad3(perm[BA + 1], xf - 1, yf, zf - 1)),
                        lerp(u, grad3(perm[AB + 1], xf, yf - 1, zf - 1), grad3(perm[BB + 1], xf - 1, yf - 1, zf - 1))));
    }

    /** Fractal sum of {@code octaves} 2D octaves (lacunarity 2, gain 0.5), normalized to about [-1, 1]. */
    public double fbm2(double x, double y, int octaves) {
        double sum = 0, amp = 1, norm = 0, f = 1;
        for (int i = 0; i < octaves; i++) {
            sum += noise2(x * f, y * f) * amp;
            norm += amp;
            amp *= 0.5;
            f *= 2;
        }
        return sum / norm;
    }
}
