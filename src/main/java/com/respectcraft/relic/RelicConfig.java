package com.respectcraft.relic;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuracao do servidor das reliquias ({@code respectcraft-relics-server.toml}, por mundo; Etapa 4.14). Os tres
 * slots de equipamento NAO sao configuraveis (requisito fixo).
 */
public final class RelicConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue STORAGE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("RespectCraft relics").push("relics");
        STORAGE = b.comment("Relic storage capacity per player (the 8 equipment slots, 3 primary + 5 secondary, are separate and fixed).",
                        "Lowering it never deletes stored relics: a fuller storage just cannot take new ones.")
                .defineInRange("storage_capacity", RelicRules.DEFAULT_STORAGE, RelicRules.MIN_STORAGE, RelicRules.MAX_STORAGE);
        b.pop();
        SPEC = b.build();
    }

    private RelicConfig() {}

    public static int storageCapacity() {
        return SPEC.isLoaded() ? STORAGE.get() : RelicRules.DEFAULT_STORAGE;
    }
}
