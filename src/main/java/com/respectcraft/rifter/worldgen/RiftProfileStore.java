package com.respectcraft.rifter.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.RespectCraft;
import com.respectcraft.rifter.resonance.GenerationProfile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

/**
 * World-level registry of resolved procedural destinations (Dimension Rifter Phase 2, hardened in Phase 2.1): SavedData
 * {@code respectcraft_rift_profiles} of the Overworld. One immutable {@link GenerationProfile} per destination id (shared
 * by every player; journals keep only ids), the physical region each destination was given in the experimental rift level
 * and the terrain algorithm that region is generated with. Server thread only, except {@link #table()} (chunk workers).
 *
 * <p><b>Never loses or rewrites anything</b> (Phase 2.1):
 * <ul>
 * <li>Each entry is decoded on its own. An unreadable entry is kept byte for byte (saved back unchanged) and its region,
 * when it can still be read, is quarantined ({@link RiftRegionTable.Mark#CORRUPT}).</li>
 * <li>Two entries claiming one region: the region is quarantined ({@code CONFLICT}) for both; nothing new is generated
 * there and travel is refused until an administrator fixes the save.</li>
 * <li>A region stamped with an algorithm this build does not implement is quarantined ({@code UNSUPPORTED}).</li>
 * <li>A whole file that the game could not read: it is copied aside ({@code .dat.unreadable-<millis>}) before anything is
 * saved over it, and the regions whose chunks exist on disk are reserved by {@link RiftRegionFiles} at level load.</li>
 * </ul>
 * Bounded ({@link #MAX_PROFILES}, regions {@link RiftRegions#MAX_REGIONS}); a full store refuses new discoveries with a
 * message, never drops anything. Field names are persistent ids.
 */
public final class RiftProfileStore extends SavedData {
    public static final String NAME = "respectcraft_rift_profiles";
    /** 1 = Phase 2; 2 = Phase 2.1 ({@code algorithm} per entry; absent = 1, the only algorithm Phase 2 had). */
    public static final int FORMAT = 2;
    public static final int MAX_PROFILES = 4096;

    public record Stored(GenerationProfile profile, int region, long created, int algorithm) {
        public Stored(GenerationProfile profile, int region, long created) { this(profile, region, created, RiftTerrain.ALGORITHM); }

        public static final Codec<Stored> CODEC = RecordCodecBuilder.create(i -> i.group(
                GenerationProfile.CODEC.fieldOf("profile").forGetter(Stored::profile),
                Codec.INT.optionalFieldOf("region", -1).forGetter(Stored::region),
                Codec.LONG.optionalFieldOf("created", 0L).forGetter(Stored::created),
                Codec.INT.optionalFieldOf("algorithm", 1).forGetter(Stored::algorithm)).apply(i, Stored::new));
    }

    /** Diagnostics ({@code /respectcraft rifter regions}). */
    public record Report(int profiles, int allocated, int touched, Map<Integer, RiftRegionTable.Mark> quarantined, int free,
                         int limit, int unreadableEntries, boolean recoveredFile, int format) {}

    private final Map<String, Stored> profiles = new LinkedHashMap<>();
    private final Map<Integer, String> owners = new HashMap<>();
    /** Entries that could not be decoded, kept verbatim. */
    private final Map<String, CompoundTag> unreadable = new LinkedHashMap<>();
    private final RiftRegionTable table = new RiftRegionTable();
    private int format = FORMAT;
    private boolean loaded;
    private boolean checked;
    private boolean recoveredFile;

    public RiftProfileStore() {
        table.onTouched = this::setDirty;
    }

    public static RiftProfileStore get(MinecraftServer server) {
        RiftProfileStore store = server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(RiftProfileStore::new, RiftProfileStore::load), NAME);
        if (!store.checked) {
            store.checked = true;
            if (!store.loaded) store.protectUnreadableFile(server);
        }
        return store;
    }

    /**
     * Fresh store although the file exists = the game could not read it (it logs and starts empty). Copy it aside before
     * the first save can overwrite it; the region scan at level load then reserves every region that has chunks.
     */
    private void protectUnreadableFile(MinecraftServer server) {
        Path file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(NAME + ".dat");
        if (!Files.isRegularFile(file)) return;
        Path copy = file.resolveSibling(NAME + ".dat.unreadable-" + System.currentTimeMillis());
        try {
            Files.copy(file, copy, StandardCopyOption.COPY_ATTRIBUTES);
            recoveredFile = true;
            RespectCraft.LOGGER.error("Rift profile store {} could not be read; copied to {}. Regions with chunks on disk stay reserved; "
                    + "destinations stored in it are unavailable until the file is restored.", file, copy.getFileName());
        } catch (IOException e) {
            RespectCraft.LOGGER.error("Rift profile store {} could not be read and could not be copied aside", file, e);
        }
    }

    static RiftProfileStore load(CompoundTag tag, HolderLookup.Provider provider) {
        return load(tag, false);
    }

    static RiftProfileStore load(CompoundTag tag, boolean quiet) {
        org.slf4j.Logger log = quiet ? org.slf4j.helpers.NOPLogger.NOP_LOGGER : RespectCraft.LOGGER;
        RiftProfileStore store = new RiftProfileStore();
        store.loaded = true;
        store.format = Math.max(FORMAT, tag.contains("format") ? tag.getInt("format") : 1);
        CompoundTag entries = tag.getCompound("profiles");
        Map<Integer, List<String>> claims = new TreeMap<>();
        for (String id : new TreeSet<>(entries.getAllKeys())) {
            CompoundTag raw = entries.getCompound(id);
            var result = Stored.CODEC.parse(NbtOps.INSTANCE, raw);
            Optional<Stored> parsed = result.result();
            if (parsed.isEmpty()) {
                log.error("Rift profile {} unreadable ({}); kept as is", id, result.error().map(e -> e.message()).orElse("?"));
                store.unreadable.put(id, raw.copy());
                if (raw.contains("region") && raw.getInt("region") >= 0) claims.computeIfAbsent(raw.getInt("region"), k -> new ArrayList<>()).add("!" + id);
                continue;
            }
            Stored s = parsed.get();
            if (s.region() < -1 || s.region() >= RiftRegions.MAX_REGIONS) {
                // Outside the grid: no chunk can exist there, so the destination simply gets a region again on next travel.
                log.warn("Rift profile {} had invalid region {}; it will be allocated again", id, s.region());
                s = new Stored(s.profile(), -1, s.created(), s.algorithm());
                store.setDirty();
            }
            store.profiles.put(id, s);
            if (s.region() >= 0) claims.computeIfAbsent(s.region(), k -> new ArrayList<>()).add(id);
        }
        for (Map.Entry<Integer, List<String>> e : claims.entrySet()) {
            int region = e.getKey();
            List<String> ids = e.getValue();
            if (ids.size() > 1) {
                log.error("Rift region {} is claimed by {}: quarantined (no new chunks, no travel)", region, ids);
                store.table.quarantine(region, ids.stream().anyMatch(i -> i.startsWith("!")) ? RiftRegionTable.Mark.CORRUPT : RiftRegionTable.Mark.CONFLICT);
                continue;
            }
            String id = ids.get(0);
            if (id.startsWith("!")) {
                store.table.quarantine(region, RiftRegionTable.Mark.CORRUPT);
                continue;
            }
            Stored s = store.profiles.get(id);
            store.owners.put(region, id);
            if (!RiftTerrain.supported(s.algorithm())) {
                log.error("Rift region {} ({}) uses terrain algorithm {}, not available in this build: quarantined", region, id, s.algorithm());
                store.table.quarantine(region, RiftRegionTable.Mark.UNSUPPORTED);
            } else {
                store.table.assign(region, new RiftTerrain(s.profile(), region));
            }
        }
        Codec.INT.listOf().parse(NbtOps.INSTANCE, tag.get("touched")).result()
                .ifPresent(list -> list.forEach(i -> store.table.markIfFree(i, RiftRegionTable.Mark.TOUCHED)));
        return store;
    }

    /** Self-test access: the same decoding as a world load, and the tag a save would write. */
    public static RiftProfileStore fromTag(CompoundTag tag) { return load(tag, true); }

    public CompoundTag toTag() { return save(new CompoundTag(), null); }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("format", format);
        CompoundTag entries = new CompoundTag();
        unreadable.forEach((id, raw) -> entries.put(id, raw.copy()));
        profiles.forEach((id, s) -> {
            Tag encoded = Stored.CODEC.encodeStart(NbtOps.INSTANCE, s).getOrThrow();
            entries.put(id, encoded);
        });
        tag.put("profiles", entries);
        List<Integer> touched = new ArrayList<>();
        table.snapshot().forEach((i, v) -> {
            if (v == RiftRegionTable.Mark.TOUCHED) touched.add(i);
        });
        tag.put("touched", Codec.INT.listOf().encodeStart(NbtOps.INSTANCE, touched).getOrThrow());
        return tag;
    }

    public RiftRegionTable table() { return table; }

    @Nullable public Stored get(String id) { return profiles.get(id); }

    /** Destination id that owns a region (allocated or quarantined), or null. */
    @Nullable public String owner(int region) { return owners.get(region); }

    public int size() { return profiles.size() + unreadable.size(); }

    public Map<String, Stored> all() { return Collections.unmodifiableMap(profiles); }

    public int regions() { return table.size(); }

    /** Whether a destination's region can be generated and travelled to (allocated, not quarantined). */
    public boolean usable(String id) {
        Stored s = profiles.get(id);
        return s != null && s.region() >= 0 && table.terrain(s.region()) != null;
    }

    /**
     * Saves a profile under {@code id} if absent. Returns the stored entry (the existing one when the id is already taken:
     * a stored profile is never replaced), or empty when the store is full or the id is an unreadable entry.
     */
    public Optional<Stored> putIfAbsent(String id, GenerationProfile profile, long now) {
        Stored existing = profiles.get(id);
        if (existing != null) return Optional.of(existing);
        if (unreadable.containsKey(id) || size() >= MAX_PROFILES) return Optional.empty();
        Stored s = new Stored(profile, -1, now, RiftTerrain.ALGORITHM);
        profiles.put(id, s);
        setDirty();
        return Optional.of(s);
    }

    /** Undo of a {@link #putIfAbsent} in the same tick when the material transaction failed (never used for old entries). */
    public void removeUnallocated(String id) {
        Stored s = profiles.get(id);
        if (s != null && s.region() < 0) {
            profiles.remove(id);
            setDirty();
        }
    }

    /**
     * Gives the destination a physical region (first free index below {@code limit}, skipping touched and quarantined
     * ones). Bookkeeping only: nothing is generated here (chunks load asynchronously when someone travels). The slot is
     * claimed atomically against chunk workers ({@link RiftRegionTable#assign}). Returns the region (the existing one when
     * already allocated, even if quarantined: callers check {@link #usable}) or -1 when none is free.
     */
    public int allocate(String id, int limit) {
        Stored s = profiles.get(id);
        if (s == null) return -1;
        if (s.region() >= 0) return s.region();
        int max = Math.min(limit, RiftRegions.MAX_REGIONS);
        for (int i = 0; i < max; i++) {
            if (!table.free(i)) continue;
            if (!table.assign(i, new RiftTerrain(s.profile(), i))) continue; // a worker touched it a moment ago
            profiles.put(id, new Stored(s.profile(), i, s.created(), RiftTerrain.ALGORITHM));
            owners.put(i, id);
            setDirty();
            return i;
        }
        return -1;
    }

    /** Level load: reserves free regions whose footprint already has chunks on disk (lost {@code touched}, restored backup). */
    public int reserveGenerated(java.util.Set<Integer> regionsWithChunks) {
        int n = 0;
        for (int r : regionsWithChunks) {
            if (table.free(r)) {
                table.markIfFree(r, RiftRegionTable.Mark.TOUCHED);
                n++;
            }
        }
        if (n > 0) setDirty();
        return n;
    }

    public Report report(int limit) {
        int touched = 0, free = 0;
        Map<Integer, RiftRegionTable.Mark> quarantined = new TreeMap<>();
        for (Map.Entry<Integer, Object> e : table.snapshot().entrySet()) {
            if (e.getValue() == RiftRegionTable.Mark.TOUCHED) touched++;
            else if (e.getValue() instanceof RiftRegionTable.Mark m) quarantined.put(e.getKey(), m);
        }
        int max = Math.min(limit, RiftRegions.MAX_REGIONS);
        for (int i = 0; i < max; i++) if (table.free(i)) free++;
        return new Report(size(), table.size(), touched, quarantined, free, max, unreadable.size(), recoveredFile, format);
    }

    /** Ids in creation order (for commands). */
    public List<String> ids() { return new ArrayList<>(profiles.keySet()); }
}
