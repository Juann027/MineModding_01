package com.respectcraft.unlock;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server config of the Unlock & Progression Framework ({@code respectcraft-unlocks-server.toml}, per world; Stage 4.19).
 * Server configs load after the data packs, so the catalog is rebuilt on server start ({@link Unlockables#onServerStarted}).
 */
public final class UnlockConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue DEV_FIXTURES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("RespectCraft unlocks (data/<ns>/unlockable/*.json)").push("unlocks");
        DEV_FIXTURES = b.comment("Load unlockables marked dev_only (development fixtures that lock existing finishers for tests).",
                        "Off by default: a normal world never loads them. CI and development turn it on explicitly.",
                        "Changes apply on the next /reload or server start.")
                .define("dev_fixtures", false);
        b.pop();
        SPEC = b.build();
    }

    private UnlockConfig() {}

    /** Are dev_only unlockables loaded? Off by default. */
    public static boolean devFixtures() {
        return SPEC.isLoaded() && DEV_FIXTURES.get();
    }
}
