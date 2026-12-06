package com.respectcraft.rifter;

/**
 * Presentation phase of a Dimension Rifter workstation (Dimension Rifter Phase 1). One phase = one GeckoLib clip of the
 * delivered asset ({@code animation.dimension_rifter.<clip>}, exact ids). The phase is server data stored in the block
 * entity and synced in its update tag, so chunk reloads and late observers see the right clip; it never decides
 * gameplay (the {@link RifterService} does). The ordinal goes over the network and into the save: new phases only at the
 * <b>end</b>.
 *
 * <p>{@code ticks}: length of a one-shot (or the hold of {@code RIFT_OPENING}); {@code -1} = loop until something else
 * changes it. {@code next}: phase the block entity moves to by itself when a timed phase ends.
 */
public enum RifterPhase {
    DORMANT("dormant", -1, true),
    IDLE("idle", -1, true),
    INTERACT("interact", 24, false),
    SCANNING("scanning", -1, true),
    ACCESS_GRANTED("access_granted", 40, false),
    ACCESS_DENIED("access_denied", 20, false),
    RIFT_OPENING("rift_opening", 100, false),
    RIFT_ACTIVE("rift_active", -1, true),
    RIFT_CLOSING("rift_closing", 60, false);

    private final String clip;
    private final int ticks;
    private final boolean loop;

    RifterPhase(String clip, int ticks, boolean loop) {
        this.clip = clip;
        this.ticks = ticks;
        this.loop = loop;
    }

    /** Short id ({@code idle}); also the dev command argument. */
    public String clip() { return clip; }

    /** Full GeckoLib animation name from the asset package. */
    public String animation() { return "animation.dimension_rifter." + clip; }

    public int ticks() { return ticks; }

    public boolean loop() { return loop; }

    /** Phase reached when a timed phase ends without the service deciding something else. */
    public RifterPhase next() {
        return switch (this) {
            case RIFT_OPENING -> RIFT_ACTIVE;
            case RIFT_ACTIVE -> RIFT_CLOSING;
            default -> IDLE;
        };
    }

    /** A rest phase: the workstation is free and may idle/doze. */
    public boolean resting() { return this == DORMANT || this == IDLE; }

    /** Phases that only make sense while a session owns the workstation (watchdog closes them if the owner is gone). */
    public boolean needsOwner() {
        return this == SCANNING || this == ACCESS_GRANTED || this == RIFT_OPENING;
    }

    public static RifterPhase byOrdinal(int ordinal) {
        RifterPhase[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : IDLE;
    }

    public static RifterPhase byClip(String clip) {
        for (RifterPhase p : values()) if (p.clip.equals(clip)) return p;
        return null;
    }
}
