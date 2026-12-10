package com.respectcraft.rifter.journal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Player Dimension Journal (Dimension Rifter Phase 1): attachment {@code respectcraft:rifter_journal}, saved and copied on
 * death, independent of any workstation (breaking a Rifter never touches it). Immutable; every change returns a copy.
 *
 * <p><b>States are separate facts</b>, each with its own timestamp (epoch millis): discovered (the player knows the
 * destination), unlocked (requirements satisfied once; ON_UNLOCK costs paid), visited (count + first/last), favorite.
 * Prepared for later phases: per-entry {@code note}, the {@code return_point} (the place the last rift left from), shared
 * discoveries (future: a separate world-level record; nothing here assumes a single owner).
 *
 * <p><b>Schema</b>: {@code format} = {@link #FORMAT}. Unknown destination ids are kept (a datapack removed or disabled
 * must not erase progress). A save from a newer format is read field-by-field and keeps its format number (never
 * downgraded). Field names are persistent ids. Bounded: {@link #MAX_ENTRIES} entries, {@link #MAX_PROCEDURAL} procedural
 * signatures, notes up to {@link #MAX_NOTE} characters.
 */
public record RifterJournal(int format, Map<String, Entry> entries, Optional<ReturnPoint> returnPoint, int scans) {
    public static final int FORMAT = 1;
    public static final int MAX_ENTRIES = 256;
    public static final int MAX_PROCEDURAL = 64;
    public static final int MAX_NOTE = 64;
    public static final RifterJournal EMPTY = new RifterJournal(FORMAT, Map.of(), Optional.empty(), 0);

    public record Entry(long discoveredAt, long unlockedAt, long firstVisitAt, long lastVisitAt, int visits,
                        boolean favorite, String note) {
        public static final Entry NEW = new Entry(0, 0, 0, 0, 0, false, "");
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("discovered_at", 0L).forGetter(Entry::discoveredAt),
                Codec.LONG.optionalFieldOf("unlocked_at", 0L).forGetter(Entry::unlockedAt),
                Codec.LONG.optionalFieldOf("first_visit_at", 0L).forGetter(Entry::firstVisitAt),
                Codec.LONG.optionalFieldOf("last_visit_at", 0L).forGetter(Entry::lastVisitAt),
                Codec.INT.optionalFieldOf("visits", 0).forGetter(Entry::visits),
                Codec.BOOL.optionalFieldOf("favorite", false).forGetter(Entry::favorite),
                Codec.STRING.optionalFieldOf("note", "").forGetter(Entry::note)
        ).apply(i, Entry::new));

        public boolean discovered() { return discoveredAt > 0; }
        public boolean unlocked() { return unlockedAt > 0; }
        public boolean visited() { return visits > 0; }
    }

    /** Where the last rift left from (for the Return control and the Dimensional Key tether). */
    public record ReturnPoint(ResourceKey<Level> dimension, double x, double y, double z, float yaw, float pitch, long at) {
        public static final Codec<ReturnPoint> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(ReturnPoint::dimension),
                Codec.DOUBLE.fieldOf("x").forGetter(ReturnPoint::x),
                Codec.DOUBLE.fieldOf("y").forGetter(ReturnPoint::y),
                Codec.DOUBLE.fieldOf("z").forGetter(ReturnPoint::z),
                Codec.FLOAT.optionalFieldOf("yaw", 0F).forGetter(ReturnPoint::yaw),
                Codec.FLOAT.optionalFieldOf("pitch", 0F).forGetter(ReturnPoint::pitch),
                Codec.LONG.optionalFieldOf("at", 0L).forGetter(ReturnPoint::at)
        ).apply(i, ReturnPoint::new));
    }

    public static final Codec<RifterJournal> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("format", FORMAT).forGetter(RifterJournal::format),
            Codec.unboundedMap(Codec.STRING, Entry.CODEC).optionalFieldOf("entries", Map.of()).forGetter(RifterJournal::entries),
            ReturnPoint.CODEC.optionalFieldOf("return_point").forGetter(RifterJournal::returnPoint),
            Codec.INT.optionalFieldOf("scans", 0).forGetter(RifterJournal::scans)
    ).apply(i, RifterJournal::migrate));

    /** Read-time migration (idempotent). Format 1 is the first: older/absent formats are upgraded, newer ones kept. */
    static RifterJournal migrate(int format, Map<String, Entry> entries, Optional<ReturnPoint> ret, int scans) {
        Map<String, Entry> copy = new LinkedHashMap<>(entries);
        copy.replaceAll((k, e) -> e.note().length() > MAX_NOTE ? new Entry(e.discoveredAt(), e.unlockedAt(), e.firstVisitAt(),
                e.lastVisitAt(), e.visits(), e.favorite(), e.note().substring(0, MAX_NOTE)) : e);
        return new RifterJournal(Math.max(format, FORMAT), Map.copyOf(copy), ret, Math.max(0, scans));
    }

    public Entry entry(ResourceLocation id) { return entries.getOrDefault(id.toString(), Entry.NEW); }

    public long proceduralCount() {
        return entries.keySet().stream().filter(k -> k.startsWith("respectcraft:procedural/")).count();
    }

    private RifterJournal with(ResourceLocation id, Entry e) {
        Map<String, Entry> copy = new LinkedHashMap<>(entries);
        copy.put(id.toString(), e);
        return new RifterJournal(format, Map.copyOf(copy), returnPoint, scans);
    }

    /** Whether a new entry can be added (bounded journal). Existing entries can always change. */
    public boolean canAdd(ResourceLocation id, boolean procedural) {
        if (entries.containsKey(id.toString())) return true;
        if (entries.size() >= MAX_ENTRIES) return false;
        return !procedural || proceduralCount() < MAX_PROCEDURAL;
    }

    public RifterJournal discover(ResourceLocation id, long now) {
        Entry e = entry(id);
        if (e.discovered()) return this;
        return with(id, new Entry(now, e.unlockedAt(), e.firstVisitAt(), e.lastVisitAt(), e.visits(), e.favorite(), e.note()));
    }

    public RifterJournal unlock(ResourceLocation id, long now) {
        Entry e = entry(id);
        long discovered = e.discovered() ? e.discoveredAt() : now;
        if (e.unlocked()) return this;
        return with(id, new Entry(discovered, now, e.firstVisitAt(), e.lastVisitAt(), e.visits(), e.favorite(), e.note()));
    }

    public RifterJournal visit(ResourceLocation id, long now) {
        Entry e = entry(id);
        long discovered = e.discovered() ? e.discoveredAt() : now;
        long unlocked = e.unlocked() ? e.unlockedAt() : now;
        return with(id, new Entry(discovered, unlocked, e.firstVisitAt() > 0 ? e.firstVisitAt() : now, now,
                e.visits() == Integer.MAX_VALUE ? e.visits() : e.visits() + 1, e.favorite(), e.note()));
    }

    public RifterJournal favorite(ResourceLocation id, boolean favorite) {
        Entry e = entry(id);
        if (!e.discovered() || e.favorite() == favorite) return this;
        return with(id, new Entry(e.discoveredAt(), e.unlockedAt(), e.firstVisitAt(), e.lastVisitAt(), e.visits(), favorite, e.note()));
    }

    public RifterJournal withReturn(ReturnPoint point) {
        return new RifterJournal(format, entries, Optional.ofNullable(point), scans);
    }

    public RifterJournal scanned() {
        return new RifterJournal(format, entries, returnPoint, scans == Integer.MAX_VALUE ? scans : scans + 1);
    }

    public RifterJournal forget(ResourceLocation id) {
        Map<String, Entry> copy = new LinkedHashMap<>(entries);
        copy.remove(id.toString());
        return new RifterJournal(format, Map.copyOf(copy), returnPoint, scans);
    }
}
