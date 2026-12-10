package com.respectcraft.rifter.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.RespectCraft;
import com.respectcraft.rifter.resonance.GenerationProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * World-level registry of resolved procedural destinations (Dimension Rifter Phase 2): SavedData {@code
 * respectcraft_rift_profiles} of the Overworld. One immutable {@link GenerationProfile} per destination id (shared by
 * every player; journals keep only ids), plus the physical region each destination was given in the experimental rift
 * level. Server thread only, except {@link #table()} (read by chunk workers) and {@code touched} (added by workers).
 *
 * <p>Bounded ({@link #MAX_PROFILES}, regions {@link RiftRegions#MAX_REGIONS}); a full store refuses new discoveries with a
 * message, never drops anything. Unknown fields of newer formats are ignored; profiles are never rewritten after creation.
 * Field names are persistent ids.
 */
public final class RiftProfileStore extends SavedData {
    public static final String NAME = "respectcraft_rift_profiles";
    public static final int FORMAT = 1;
    public static final int MAX_PROFILES = 4096;

    public record Stored(GenerationProfile profile, int region, long created) {
        public static final Codec<Stored> CODEC = RecordCodecBuilder.create(i -> i.group(
                GenerationProfile.CODEC.fieldOf("profile").forGetter(Stored::profile),
                Codec.INT.optionalFieldOf("region", -1).forGetter(Stored::region),
                Codec.LONG.optionalFieldOf("created", 0L).forGetter(Stored::created)).apply(i, Stored::new));
    }

    record Data(int format, Map<String, Stored> profiles, List<Integer> touched) {
        static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("format", FORMAT).forGetter(Data::format),
                Codec.unboundedMap(Codec.STRING, Stored.CODEC).optionalFieldOf("profiles", Map.of()).forGetter(Data::profiles),
                Codec.INT.listOf().optionalFieldOf("touched", List.of()).forGetter(Data::touched)).apply(i, Data::new));
    }

    private final Map<String, Stored> profiles = new LinkedHashMap<>();
    private final RiftRegionTable table = new RiftRegionTable();

    public RiftProfileStore() {
        table.onTouched = this::setDirty;
    }

    public static RiftProfileStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(RiftProfileStore::new, RiftProfileStore::load), NAME);
    }

    static RiftProfileStore load(CompoundTag tag, HolderLookup.Provider provider) {
        RiftProfileStore store = new RiftProfileStore();
        Data data = Data.CODEC.parse(NbtOps.INSTANCE, tag).resultOrPartial(e -> RespectCraft.LOGGER.warn("Rift profile store: {}", e))
                .orElse(new Data(FORMAT, Map.of(), List.of()));
        store.profiles.putAll(data.profiles());
        store.table.touched.addAll(data.touched());
        for (Stored s : store.profiles.values()) if (s.region() >= 0) store.table.terrains.put(s.region(), new RiftTerrain(s.profile(), s.region()));
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        Data data = new Data(FORMAT, Map.copyOf(profiles), List.copyOf(new java.util.TreeSet<>(table.touched)));
        Tag encoded = Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return encoded instanceof CompoundTag c ? c : tag;
    }

    public RiftRegionTable table() { return table; }

    @Nullable public Stored get(String id) { return profiles.get(id); }

    public int size() { return profiles.size(); }

    public Map<String, Stored> all() { return java.util.Collections.unmodifiableMap(profiles); }

    public int regions() { return table.size(); }

    /**
     * Saves a profile under {@code id} if absent. Returns the stored entry (the existing one when the id is already taken:
     * a stored profile is never replaced), or empty when the store is full.
     */
    public Optional<Stored> putIfAbsent(String id, GenerationProfile profile, long now) {
        Stored existing = profiles.get(id);
        if (existing != null) return Optional.of(existing);
        if (profiles.size() >= MAX_PROFILES) return Optional.empty();
        Stored s = new Stored(profile, -1, now);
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
     * Gives the destination a physical region (first free index, skipping touched ones). Bookkeeping only: nothing is
     * generated here (chunks load asynchronously when someone travels). Returns the region or -1 when none is free.
     */
    public int allocate(String id, int limit) {
        Stored s = profiles.get(id);
        if (s == null) return -1;
        if (s.region() >= 0) return s.region();
        java.util.Set<Integer> used = new java.util.HashSet<>(table.terrains.keySet());
        int max = Math.min(limit, RiftRegions.MAX_REGIONS);
        for (int i = 0; i < max; i++) {
            if (used.contains(i) || table.touched(i)) continue;
            Stored next = new Stored(s.profile(), i, s.created());
            profiles.put(id, next);
            table.terrains.put(i, new RiftTerrain(s.profile(), i));
            setDirty();
            return i;
        }
        return -1;
    }

    /** Ids in creation order (for commands). */
    public List<String> ids() { return new ArrayList<>(profiles.keySet()); }
}
