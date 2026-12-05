package com.respectcraft.ui.arcane;

/**
 * What an ability card shows (Stage 4.17.1), derived only from the values the server synced for that ability
 * ({@code RelicNetworking.AbilityView}) and the client clock. Pure: no fake numbers. When the server sent no state for
 * an ability (definition known, copy not synced yet) the card is {@link Phase#UNKNOWN} and shows no cooldown or charges.
 *
 * @param fill progress shown on the card bar: charges / max charges; -1 = no bar (no charges and no known total)
 */
public record AbilityCardState(Phase phase, int charges, int maxCharges, float fill, long cooldownTicks) {
    public enum Phase {
        /** Not unlocked yet (the card shows the unlock level). */
        LOCKED,
        /** Unlocked, but its conditions are not met right now. */
        DORMANT,
        /** Waiting for its cooldown (remaining ticks in {@code cooldownTicks}). */
        COOLDOWN,
        /** Toggle ability switched on. */
        ACTIVE,
        /** Ready to use / passive working. */
        READY,
        /** No synced state. */
        UNKNOWN
    }

    public static AbilityCardState of(boolean synced, boolean unlocked, boolean conditionsMet, long cooldownUntil, long now,
                                      int charges, int maxCharges, boolean toggled) {
        if (!synced) return new AbilityCardState(Phase.UNKNOWN, 0, 0, -1F, 0L);
        if (!unlocked) return new AbilityCardState(Phase.LOCKED, 0, maxCharges, -1F, 0L);
        long left = Math.max(0L, cooldownUntil - now);
        float fill = maxCharges > 0 ? Math.max(0F, Math.min(1F, charges / (float) maxCharges)) : -1F;
        Phase p;
        if (!conditionsMet) p = Phase.DORMANT;
        else if (left > 0L && (maxCharges <= 0 || charges <= 0)) p = Phase.COOLDOWN;
        else if (toggled) p = Phase.ACTIVE;
        else p = Phase.READY;
        return new AbilityCardState(p, Math.max(0, charges), Math.max(0, maxCharges), fill, left);
    }

    /** The card uses the theme glow only for these (selective emphasis, never everything at once). */
    public boolean glows() { return phase == Phase.READY || phase == Phase.ACTIVE; }
}
