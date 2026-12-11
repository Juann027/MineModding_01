package com.respectcraft.relic;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuracao do servidor das reliquias ({@code respectcraft-relics-server.toml}, por mundo; Etapa 4.14). Os tres
 * slots de equipamento NAO sao configuraveis (requisito fixo).
 */
public final class RelicConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue STORAGE;
    public static final ModConfigSpec.BooleanValue CREATIVE_XP;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("RespectCraft relics").push("relics");
        STORAGE = b.comment("Relic storage capacity per player (the 8 equipment slots, 3 primary + 5 secondary, are separate and fixed).",
                        "Lowering it never deletes stored relics: a fuller storage just cannot take new ones.")
                .defineInRange("storage_capacity", RelicRules.DEFAULT_STORAGE, RelicRules.MIN_STORAGE, RelicRules.MAX_STORAGE);
        CREATIVE_XP = b.comment("Development override: let players in Creative or Spectator earn relic progression XP from gameplay",
                        "events (combat, kills, abilities, advancements, quests, dimensions). Off by default: Creative play never",
                        "levels relics. Admin commands (/respectcraft relic level|setxp|xp) are not affected.")
                .define("creative_xp", false);
        b.pop();
        SPEC = b.build();
    }

    private RelicConfig() {}

    /** Jogador em criativo/espectador ganha XP de reliquia por jogo? So com o override de desenvolvimento. */
    public static boolean creativeXp() {
        return SPEC.isLoaded() && CREATIVE_XP.get();
    }

    public static int storageCapacity() {
        return SPEC.isLoaded() ? STORAGE.get() : RelicRules.DEFAULT_STORAGE;
    }
}
