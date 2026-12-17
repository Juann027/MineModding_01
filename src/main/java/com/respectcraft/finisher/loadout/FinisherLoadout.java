package com.respectcraft.finisher.loadout;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A player's finisher loadout (roadmap item 4, Finisher Selection &amp; Loadout). Persisted in the attachment
 * {@code respectcraft:finisher_loadout} (fields {@code mode} and {@code preset}, kept on death).
 *
 * <p>The loadout only chooses <b>inside</b> the list the permanent selection policy already allows
 * ({@code finisher.FinisherSelection}): common finishers against a PLAYER victim, unlocked, with their skill, Element and
 * rigs. Mobs, NPC pools and bosses keep the server's own choice. {@link Mode#RANDOM} is exactly the pick from before this
 * stage (also the default and what an unreadable mode becomes).
 *
 * <p>Preset ids are kept as written: an id the catalog no longer has, or one that became ineligible, stays in the list
 * (shown as unavailable) and is ignored by the pick. Nothing is removed silently.
 */
public record FinisherLoadout(Mode mode, List<String> preset) {
    /** Most finishers a preset holds. */
    public static final int MAX_PRESET = 4;

    public static final FinisherLoadout DEFAULT = new FinisherLoadout(Mode.RANDOM, List.of());

    public enum Mode {
        /** The server's own draw ({@code Finishers.pickFor}, the Element's preferred finisher included): as before. */
        RANDOM,
        /** Weighted pick among the preset entries that can execute this target; none = that same Random draw. */
        PRESET,
        /** The attacker chooses on a holographic carousel before the invite goes out; the server re-checks the choice. */
        MANUAL;

        public String id() { return name().toLowerCase(Locale.ROOT); }

        /** Unknown or missing = {@link #RANDOM}. */
        public static Mode byId(String id) {
            if (id != null) for (Mode m : values()) if (m.id().equals(id.toLowerCase(Locale.ROOT))) return m;
            return RANDOM;
        }

        public static Mode byOrdinal(int ordinal) {
            Mode[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : RANDOM;
        }
    }

    public FinisherLoadout {
        mode = mode == null ? Mode.RANDOM : mode;
        preset = preset == null ? List.of() : List.copyOf(preset);
    }

    public FinisherLoadout withMode(Mode next) { return new FinisherLoadout(next, preset); }

    public FinisherLoadout withPreset(List<String> next) { return new FinisherLoadout(mode, next); }

    public boolean inPreset(String id) { return preset.contains(id); }

    public static final Codec<FinisherLoadout> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("mode", Mode.RANDOM.id()).forGetter(l -> l.mode().id()),
            Codec.STRING.listOf().optionalFieldOf("preset", List.of()).forGetter(FinisherLoadout::preset)
    ).apply(i, (mode, preset) -> new FinisherLoadout(Mode.byId(mode), FinisherLoadoutRules.sanitize(new ArrayList<>(preset)))));
}
