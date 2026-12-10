package com.respectcraft.rifter.worldgen;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * What the rift level already has on disk (Dimension Rifter Phase 2.1): reads only the 4 KiB location table at the start
 * of each {@code r.X.Z.mca} (never a chunk), so it is a short directory listing even for a large explored world. Used once
 * at level load (reserve regions whose footprint has chunks, in case {@code touched} was lost) and by the storage report.
 */
public final class RiftRegionFiles {
    private RiftRegionFiles() {}

    private static final Pattern NAME = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");

    /** Folder of the rift level inside the world ({@code dimensions/respectcraft/rift_experimental}). */
    public static Path folder(MinecraftServer server) {
        return DimensionType.getStorageFolder(RiftWorldgen.LEVEL, server.getWorldPath(LevelResource.ROOT));
    }

    /** Region file usage of the rift level: files and bytes of {@code region/}, {@code entities/} and {@code poi/}. */
    public record Usage(int files, long bytes, int chunks) {}

    public static Usage usage(MinecraftServer server) {
        Path root = folder(server);
        int files = 0, chunks = 0;
        long bytes = 0;
        for (String sub : new String[]{"region", "entities", "poi"}) {
            Path dir = root.resolve(sub);
            if (!Files.isDirectory(dir)) continue;
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.mca")) {
                for (Path p : ds) {
                    files++;
                    bytes += Files.size(p);
                    if (sub.equals("region")) chunks += present(p).length;
                }
            } catch (IOException ignored) {
                // Report what could be read.
            }
        }
        return new Usage(files, bytes, chunks);
    }

    /** Rift regions whose generation footprint contains at least one chunk saved on disk. */
    public static Set<Integer> regionsWithChunks(MinecraftServer server) {
        Set<Integer> out = new TreeSet<>();
        Path dir = folder(server).resolve("region");
        if (!Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "r.*.mca")) {
            for (Path p : ds) {
                Matcher m = NAME.matcher(p.getFileName().toString());
                if (!m.matches()) continue;
                int rx = Integer.parseInt(m.group(1)), rz = Integer.parseInt(m.group(2));
                for (int index : present(p)) {
                    int cx = rx * 32 + (index & 31), cz = rz * 32 + (index >> 5);
                    int bx = cx * 16 + 8, bz = cz * 16 + 8;
                    int region = RiftRegions.indexOf(bx, bz);
                    if (region >= 0 && RiftRegions.inFootprint(bx, bz, region)) out.add(region);
                }
            }
        } catch (IOException ignored) {
            // A listing that fails reserves nothing new; the saved touched set still applies.
        }
        return out;
    }

    /** Indices (0–1023) of the chunks present in a region file, from its location table. */
    static int[] present(Path file) {
        byte[] header = new byte[4096];
        try (InputStream in = Files.newInputStream(file)) {
            int read = in.readNBytes(header, 0, header.length);
            if (read < header.length) return new int[0];
        } catch (IOException e) {
            return new int[0];
        }
        ByteBuffer b = ByteBuffer.wrap(header);
        int[] tmp = new int[1024];
        int n = 0;
        for (int i = 0; i < 1024; i++) if (b.getInt(i * 4) != 0) tmp[n++] = i;
        return java.util.Arrays.copyOf(tmp, n);
    }
}
