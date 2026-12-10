package com.respectcraft.rifter;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server config {@code respectcraft-rifter-server.toml} (Dimension Rifter Phase 1). */
public final class RifterConfig {
    private RifterConfig() {}

    public static final ModConfigSpec SPEC;
    static final ModConfigSpec.DoubleValue INTERACTION_RANGE;
    static final ModConfigSpec.IntValue PREPARE_TIMEOUT;
    static final ModConfigSpec.IntValue SCAN_SECONDS;
    static final ModConfigSpec.IntValue RIFT_ACTIVE_SECONDS;
    static final ModConfigSpec.IntValue TRAVEL_COOLDOWN;
    static final ModConfigSpec.IntValue TETHER_CHARGE;
    static final ModConfigSpec.IntValue TETHER_COOLDOWN;
    static final ModConfigSpec.BooleanValue CONSUME_ITEMS;
    static final ModConfigSpec.BooleanValue DEV_DESTINATIONS;
    static final ModConfigSpec.IntValue SCAN_FIND_PERCENT;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("rifter");
        INTERACTION_RANGE = b.comment("Max distance (blocks) between a player and the workstation for any action and at the moment of travel.")
                .defineInRange("interactionRange", 6.0, 2.0, 16.0);
        PREPARE_TIMEOUT = b.comment("Seconds the destination chunks may take to load before the rift is refused (nothing is consumed).")
                .defineInRange("prepareTimeoutSeconds", 20, 5, 120);
        SCAN_SECONDS = b.comment("Length of a discovery scan.").defineInRange("scanSeconds", 4, 1, 30);
        RIFT_ACTIVE_SECONDS = b.comment("How long the rift stays open on the workstation after a traveler went through.")
                .defineInRange("riftActiveSeconds", 6, 1, 60);
        TRAVEL_COOLDOWN = b.comment("Seconds between two travels of the same player.").defineInRange("travelCooldownSeconds", 5, 0, 600);
        TETHER_CHARGE = b.comment("Seconds a Dimensional Key return tether charges (the player must stay still).")
                .defineInRange("tetherChargeSeconds", 5, 1, 60);
        TETHER_COOLDOWN = b.comment("Cooldown of the Dimensional Key return tether, in seconds.").defineInRange("tetherCooldownSeconds", 30, 0, 3600);
        CONSUME_ITEMS = b.comment("Consumption policy switch. true = each destination's own policy (never/on_unlock/on_travel);",
                        "false = requirements are only checked, nothing is ever consumed.")
                .define("consumeItems", true);
        DEV_DESTINATIONS = b.comment("Lets non-operators resolve dev_only destinations (test codes). Operators (permission 2) always can.")
                .define("devDestinationsForEveryone", false);
        SCAN_FIND_PERCENT = b.comment("Chance (%) that a scan reveals an undiscovered scannable destination instead of a procedural signature.")
                .defineInRange("scanFindPercent", 40, 0, 100);
        b.pop();
        SPEC = b.build();
    }

    private static <T> T get(ModConfigSpec.ConfigValue<T> v, T fallback) {
        try { return SPEC.isLoaded() ? v.get() : fallback; } catch (IllegalStateException e) { return fallback; }
    }

    public static double interactionRange() { return get(INTERACTION_RANGE, 6.0); }
    public static int prepareTimeoutTicks() { return get(PREPARE_TIMEOUT, 20) * 20; }
    public static int scanTicks() { return get(SCAN_SECONDS, 4) * 20; }
    public static int riftActiveTicks() { return get(RIFT_ACTIVE_SECONDS, 6) * 20; }
    public static int travelCooldownTicks() { return get(TRAVEL_COOLDOWN, 5) * 20; }
    public static int tetherChargeTicks() { return get(TETHER_CHARGE, 5) * 20; }
    public static int tetherCooldownTicks() { return get(TETHER_COOLDOWN, 30) * 20; }
    public static boolean consumeItems() { return get(CONSUME_ITEMS, true); }
    public static boolean devDestinationsForEveryone() { return get(DEV_DESTINATIONS, false); }
    public static int scanFindPercent() { return get(SCAN_FIND_PERCENT, 40); }
}
