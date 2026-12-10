package com.respectcraft.rifter.worldgen;

import com.respectcraft.rifter.resonance.GenerationProfile;
import com.respectcraft.rifter.resonance.ResonanceProperty;
import javax.annotation.Nullable;

/**
 * Terrain shape of one generation profile, algorithm version 1 (Dimension Rifter Phase 2). Pure and immutable (built once
 * per region, read by chunk-generation worker threads). It turns the profile's numbers into columns; the chunk generator
 * only writes blocks. Covered by the self-test (determinism, and two profiles giving measurably different terrain).
 *
 * <p>Properties consumed (everything else in the profile is not read here): seed, {@code terrain.elevation},
 * {@code verticality}, {@code mountains}, {@code islands}, {@code floating}, {@code caves}, {@code water},
 * {@code roughness}, {@code fragmentation}, {@code biomes.diversity} (number of biomes, already in the profile),
 * {@code biomes.scale}, {@code environment.temperature} (lava seas when hot, frozen seas when cold),
 * {@code resources.ores}/{@code resources.rare} (extra ore veins, see {@code RiftChunkGenerator}).
 */
public final class RiftTerrain {
    public static final int MIN_Y = 0, HEIGHT = 320, MAX_Y = MIN_Y + HEIGHT - 1;
    public static final int ISLAND_BASE = 150;

    /** {@code ground}/{@code islandTop} = top solid block, or {@link Integer#MIN_VALUE} when absent. */
    public record Column(int ground, int sea, int islandTop, int islandBottom) {
        public boolean hasGround() { return ground != Integer.MIN_VALUE; }
        public boolean hasIsland() { return islandTop != Integer.MIN_VALUE; }
    }

    public final GenerationProfile profile;
    public final int region;
    final RiftNoise continent, detail, ridge, islands, islandHeight, caves, cells;
    final double elevation, verticality, mountains, islandAmount, floating, caveAmount, water, roughness, fragmentation;
    final double temperature, biomeCell;
    public final int sea;
    final boolean groundPresent;
    /** Measured spread of a 4-octave {@link RiftNoise#fbm2} (part of algorithm v1: do not change for existing profiles). */
    static final double NOISE_SD = 0.115;
    final double waterCut;

    public RiftTerrain(GenerationProfile profile, int region) {
        this.profile = profile;
        this.region = region;
        long s = profile.seed() * 0x9E3779B97F4A7C15L + 0x1F;
        continent = new RiftNoise(s + 1);
        detail = new RiftNoise(s + 2);
        ridge = new RiftNoise(s + 3);
        islands = new RiftNoise(s + 4);
        islandHeight = new RiftNoise(s + 5);
        caves = new RiftNoise(s + 6);
        cells = new RiftNoise(s + 7);
        elevation = profile.get(ResonanceProperty.ELEVATION);
        verticality = profile.get(ResonanceProperty.VERTICALITY);
        mountains = profile.get(ResonanceProperty.MOUNTAINS);
        islandAmount = profile.get(ResonanceProperty.ISLANDS);
        floating = profile.get(ResonanceProperty.FLOATING);
        caveAmount = profile.get(ResonanceProperty.CAVES);
        water = profile.get(ResonanceProperty.WATER);
        roughness = profile.get(ResonanceProperty.ROUGHNESS);
        fragmentation = profile.get(ResonanceProperty.FRAGMENTATION);
        temperature = profile.get(ResonanceProperty.TEMPERATURE);
        biomeCell = 64 + profile.get(ResonanceProperty.BIOME_SCALE) * 448;
        sea = 32 + (int) Math.round(water * 56);
        groundPresent = floating < 0.7;
        waterCut = probit(Math.max(0.02, Math.min(0.98, water)));
    }

    /** Inverse normal CDF (Acklam's rational approximation; pure arithmetic, deterministic). */
    static double probit(double p) {
        double[] a = {-39.69683028665376, 220.9460984245205, -275.9285104469687, 138.3577518672690, -30.66479806614716, 2.506628277459239};
        double[] b = {-54.47609879822406, 161.5858368580409, -155.6989798598866, 66.80131188771972, -13.28068155288572};
        double[] c = {-0.007784894002430293, -0.3223964580411365, -2.400758277161838, -2.549732539343734, 4.374664141464968, 2.938163982698783};
        double[] d = {0.007784695709041462, 0.3224671290700398, 2.445134137142996, 3.754408661907416};
        if (p < 0.02425) {
            double q = Math.sqrt(-2 * Math.log(p));
            return (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1);
        }
        if (p > 1 - 0.02425) return -probit(1 - p);
        double q = p - 0.5, r = q * q;
        return (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q
                / (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1);
    }

    /** Column at a world position (the caller passes columns of this terrain's region). */
    public Column column(int x, int z) {
        double fall = RiftRegions.falloff(x, z, region);
        if (fall <= 0) return new Column(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
        int ground = Integer.MIN_VALUE;
        if (groundPresent) {
            // Land/sea split: the continent noise is normalised (its spread is measured: sd ~0.115) and cut at the quantile
            // of terrain.water, so the share of sea follows the profile's water value instead of the other knobs.
            double cs = 420 - fragmentation * 300;
            double a = islandAmount * 0.7;
            double c = continent.fbm2(x / cs, z / cs, 4) * (1 - a) + islands.fbm2(x / 70.0, z / 70.0, 3) * a;
            double land = c / (NOISE_SD * Math.sqrt((1 - a) * (1 - a) + a * a)) - waterCut;
            land -= (1 - fall) * 6;
            double h;
            if (land >= 0) {
                double s = Math.min(1, land / 0.8);
                h = sea + 1 + land * (5 + elevation * 18) + elevation * 18 * s;
                double rr = 1 - Math.abs(ridge.fbm2(x / 230.0, z / 230.0, 4));
                h += mountains * rr * rr * rr * (24 + verticality * 140) * s * s;
            } else {
                h = sea - 1 + land * (8 + (1 - elevation) * 10);
            }
            h += detail.fbm2(x / 48.0, z / 48.0, 3) * (1 + roughness * 10) * Math.min(1, Math.abs(land) * 2 + 0.2);
            int g = (int) Math.floor(Math.min(MAX_Y - 40, h));
            if (g >= MIN_Y + 6) ground = g;
        }
        int top = Integer.MIN_VALUE, bottom = Integer.MIN_VALUE;
        if (floating > 0.1 && fall > 0.4) {
            double n = islands.fbm2(x / 80.0 + 31.7, z / 80.0 - 12.3, 3) / NOISE_SD;
            double t = 1.8 - floating * 2.0;
            if (n > t) {
                double k = Math.min(1, (n - t) / 2.0);
                int tp = ISLAND_BASE + (int) Math.round(islandHeight.fbm2(x / 110.0, z / 110.0, 2) / NOISE_SD * 8 + verticality * 40);
                int thick = (int) Math.round(3 + k * (24 + verticality * 50) * fall);
                top = Math.min(MAX_Y - 8, tp);
                bottom = top - thick;
                if (ground != Integer.MIN_VALUE && bottom <= ground + 12) {
                    top = Integer.MIN_VALUE;
                    bottom = Integer.MIN_VALUE;
                }
            }
        }
        return new Column(ground, groundPresent && fall > 0.05 ? sea : Integer.MIN_VALUE, top, bottom);
    }

    /** Cave carving inside the ground (spaghetti-like tunnels). */
    public boolean cave(int x, int y, int z, int ground) {
        if (caveAmount < 0.05 || y < MIN_Y + 5 || y > ground - 5) return false;
        double n = caves.noise3(x / 28.0, y / 16.0, z / 28.0);
        return Math.abs(n) < caveAmount * 0.09;
    }

    /** Whether the sea is lava (hot) / gets an ice cap (cold). */
    public boolean lavaSea() { return temperature >= 0.85; }

    public boolean frozenSea() { return temperature <= 0.15; }

    /** Index into {@code profile.biomes()} for a world column (jittered Voronoi cells, deterministic). */
    public int biomeIndex(int x, int z) {
        int n = profile.biomes().size();
        if (n <= 1) return 0;
        double fx = x / biomeCell, fz = z / biomeCell;
        int cx = (int) Math.floor(fx), cz = (int) Math.floor(fz);
        double best = Double.MAX_VALUE;
        long bestHash = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                long h = hash(profile.seed(), cx + dx, cz + dz);
                double px = cx + dx + ((h & 0xFFFF) / 65536.0), pz = cz + dz + (((h >>> 16) & 0xFFFF) / 65536.0);
                double d = (px - fx) * (px - fx) + (pz - fz) * (pz - fz);
                if (d < best) {
                    best = d;
                    bestHash = h;
                }
            }
        }
        return (int) Long.remainderUnsigned(bestHash >>> 32, n);
    }

    static long hash(long seed, int a, int b) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        return h ^ (h >>> 33);
    }

    /**
     * Landing column near the region centre: spiral search (16-block steps, up to the land radius) for dry ground above
     * the sea, else the top of a floating island. Pure; returns {x, z, surfaceY} or null (no landing: the destination
     * refuses travel instead of dropping the player into a sea or the void).
     */
    @Nullable
    public int[] landing() {
        int cx = RiftRegions.centerX(region), cz = RiftRegions.centerZ(region);
        for (int r = 0; r <= RiftRegions.LAND_RADIUS - 64; r += 16) {
            for (int dx = -r; dx <= r; dx += 16) {
                for (int dz = -r; dz <= r; dz += 16) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    Column c = column(cx + dx, cz + dz);
                    if (c.hasGround() && c.ground >= c.sea + 1 && !(lavaSea() && c.ground <= c.sea + 1)) {
                        return new int[]{cx + dx, cz + dz, c.ground};
                    }
                    if (c.hasIsland() && c.islandTop - c.islandBottom >= 4) return new int[]{cx + dx, cz + dz, c.islandTop};
                }
            }
        }
        return null;
    }

    /** Summary numbers for tests and the survey command: {land %, water %, island %, mean ground, max ground} on a grid. */
    public double[] survey(int step) {
        int cx = RiftRegions.centerX(region), cz = RiftRegions.centerZ(region);
        int land = 0, wet = 0, isl = 0, n = 0;
        long sum = 0;
        int max = Integer.MIN_VALUE;
        for (int dx = -RiftRegions.LAND_RADIUS; dx <= RiftRegions.LAND_RADIUS; dx += step) {
            for (int dz = -RiftRegions.LAND_RADIUS; dz <= RiftRegions.LAND_RADIUS; dz += step) {
                Column c = column(cx + dx, cz + dz);
                n++;
                if (c.hasIsland()) isl++;
                if (!c.hasGround()) continue;
                if (c.ground >= c.sea) land++;
                else wet++;
                sum += c.ground;
                max = Math.max(max, c.ground);
            }
        }
        int g = land + wet;
        return new double[]{100.0 * land / n, 100.0 * wet / n, 100.0 * isl / n, g == 0 ? 0 : (double) sum / g, g == 0 ? 0 : max};
    }
}
