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
    static final ModConfigSpec.ConfigValue<String> PROCEDURAL_TRAVEL;
    static final ModConfigSpec.ConfigValue<String> PREPARATION_ITEM;
    static final ModConfigSpec.IntValue PREPARATION_COUNT;
    static final ModConfigSpec.ConfigValue<String> VISIT_ITEM;
    static final ModConfigSpec.IntValue VISIT_COUNT;
    static final ModConfigSpec.BooleanValue CONSUME_RESONANCE;
    static final ModConfigSpec.IntValue MAX_REGIONS;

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
        b.push("resonance");
        PROCEDURAL_TRAVEL = b.comment("Travel to procedural destinations (native experimental provider, level respectcraft:rift_experimental):",
                        "everyone, operators (permission 2) or disabled. Discovery and profiles work in every mode.")
                .define("proceduralTravel", "everyone", v -> v instanceof String s && (s.equals("everyone") || s.equals("operators") || s.equals("disabled")));
        PREPARATION_ITEM = b.comment("Item paid once per player and procedural destination, when it is unlocked: by code in Authorization or on the first successful travel (empty = free).")
                .define("preparationItem", "minecraft:ender_pearl");
        PREPARATION_COUNT = b.defineInRange("preparationCount", 1, 1, 64);
        VISIT_ITEM = b.comment("Item paid on every travel to a procedural destination (empty = free).").define("visitItem", "");
        VISIT_COUNT = b.defineInRange("visitCount", 1, 1, 64);
        CONSUME_RESONANCE = b.comment("Whether a successful material discovery consumes the inserted materials (failed or cancelled ones never do).")
                .define("consumeResonanceMaterials", true);
        MAX_REGIONS = b.comment("Physical regions the experimental rift level may allocate (one per travelled procedural destination).")
                .defineInRange("maxRegions", 256, 1, 1024);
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
    public static String proceduralTravel() { return get(PROCEDURAL_TRAVEL, "everyone"); }
    public static boolean consumeResonance() { return get(CONSUME_RESONANCE, true); }
    public static int maxRegions() { return get(MAX_REGIONS, 256); }

    private static volatile java.util.List<com.respectcraft.rifter.requirement.RifterRequirement> cachedReqs;
    private static volatile String cachedKey = "";

    /**
     * Requirements of every procedural destination, from this config: the preparation item (ON_UNLOCK: once per player and
     * destination, taken when it is unlocked: a granted code authorization or the first travel that lands) and the visit item (ON_TRAVEL). Unknown item ids are ignored
     * with a log line (the destination is then free rather than impossible).
     */
    public static java.util.List<com.respectcraft.rifter.requirement.RifterRequirement> proceduralRequirements() {
        String prep = get(PREPARATION_ITEM, "minecraft:ender_pearl"), visit = get(VISIT_ITEM, "");
        int pc = get(PREPARATION_COUNT, 1), vc = get(VISIT_COUNT, 1);
        String key = prep + "|" + pc + "|" + visit + "|" + vc;
        java.util.List<com.respectcraft.rifter.requirement.RifterRequirement> c = cachedReqs;
        if (c != null && key.equals(cachedKey)) return c;
        java.util.List<com.respectcraft.rifter.requirement.RifterRequirement> out = new java.util.ArrayList<>();
        addItem(out, prep, pc, com.respectcraft.rifter.requirement.RifterRequirement.Consume.ON_UNLOCK);
        addItem(out, visit, vc, com.respectcraft.rifter.requirement.RifterRequirement.Consume.ON_TRAVEL);
        cachedReqs = java.util.List.copyOf(out);
        cachedKey = key;
        return cachedReqs;
    }

    private static void addItem(java.util.List<com.respectcraft.rifter.requirement.RifterRequirement> out, String id, int count,
                                com.respectcraft.rifter.requirement.RifterRequirement.Consume consume) {
        if (id == null || id.isBlank()) return;
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(id);
        var item = rl == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            com.respectcraft.RespectCraft.LOGGER.warn("Rifter config: unknown item '{}' ignored", id);
            return;
        }
        out.add(new com.respectcraft.rifter.requirement.RifterRequirements.ItemReq(item, count, consume));
    }
}
