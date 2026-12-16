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
    public static final ModConfigSpec.BooleanValue SYNERGY_DEV;
    public static final ModConfigSpec.DoubleValue SYNERGY_MAX_STAT, SYNERGY_MAX_ADD, SYNERGY_MAX_MULTIPLY;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> SYNERGY_ATTRIBUTE_CAPS;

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
        // Etapa 4.18.4: sinergias (data/<ns>/relic_synergy). Limites de DESENVOLVIMENTO, nao balanceamento final.
        b.comment("Relic synergies (data/<ns>/relic_synergy/*.json). Safety ceilings applied after stacking; development defaults,",
                "not final balance. Changes apply on the next /reload or server start.").push("synergy");
        SYNERGY_DEV = b.comment("Load synergy definitions marked dev_only (development fixtures; they only ever match dev_only relics).",
                        "Off by default: a normal world never loads them. CI and development turn it on explicitly.")
                .define("dev_fixtures", false);
        SYNERGY_MAX_STAT = b.comment("Maximum synergy layer on one relic stat (fraction). The relic stat ceiling (0.5) still applies on top.")
                .defineInRange("max_stat_bonus", com.respectcraft.relic.synergy.SynergyLimits.DEFAULT.maxStatBonus(), 0.01, 5.0);
        SYNERGY_MAX_ADD = b.comment("Maximum total of 'add' synergy modifiers on a player attribute that has no entry in attribute_caps.")
                .defineInRange("max_attribute_add", com.respectcraft.relic.synergy.SynergyLimits.DEFAULT.maxAttributeAdd(), 0.01, 1024.0);
        SYNERGY_MAX_MULTIPLY = b.comment("Maximum combined synergy multiplier, minus 1, on a player attribute that has no entry in attribute_caps:",
                        "(1 + multiply_base) * (1 + multiply_total) stays between 0.1 and 1 + this value.")
                .defineInRange("max_attribute_multiply", com.respectcraft.relic.synergy.SynergyLimits.DEFAULT.maxAttributeMultiply(), 0.01, 10.0);
        SYNERGY_ATTRIBUTE_CAPS = b.comment("Per-attribute synergy ceilings, one entry per attribute: \"<attribute id>=<add>[,<multiply>]\".",
                        "<add> caps the total of 'add' modifiers; <multiply> caps the combined multiplier as above (default max_attribute_multiply).",
                        "Conservative development defaults, not final balance. Invalid entries are ignored and reported in the synergy log.")
                .defineListAllowEmpty("attribute_caps",
                        com.respectcraft.relic.synergy.SynergyLimits.formatCaps(com.respectcraft.relic.synergy.SynergyLimits.DEFAULT_CAPS),
                        () -> "minecraft:generic.armor=8,0.5", o -> o instanceof String);
        b.pop();
        SPEC = b.build();
    }

    private RelicConfig() {}

    /** Jogador em criativo/espectador ganha XP de reliquia por jogo? So com o override de desenvolvimento. */
    public static boolean creativeXp() {
        return SPEC.isLoaded() && CREATIVE_XP.get();
    }

    /** Fixtures dev_only de sinergia carregam? (padrao NAO desde a revisao de QA; so tocam reliquias dev_only). */
    public static boolean synergyDevFixtures() {
        return SPEC.isLoaded() && SYNERGY_DEV.get();
    }

    /** Limites de seguranca das sinergias (config ou padroes); entradas invalidas de attribute_caps vao para {@code problems}. */
    public static com.respectcraft.relic.synergy.SynergyLimits synergyLimits(java.util.List<String> problems) {
        var d = com.respectcraft.relic.synergy.SynergyLimits.DEFAULT;
        if (!SPEC.isLoaded()) return d;
        java.util.List<String> entries = new java.util.ArrayList<>();
        for (Object o : SYNERGY_ATTRIBUTE_CAPS.get()) entries.add(String.valueOf(o));
        double multiply = SYNERGY_MAX_MULTIPLY.get();
        return new com.respectcraft.relic.synergy.SynergyLimits(SYNERGY_MAX_STAT.get(), SYNERGY_MAX_ADD.get(), multiply,
                d.maxDefinitions(), d.maxEffects(), d.maxConditionNodes(), d.maxConditionDepth(), d.maxScalingTerms(),
                com.respectcraft.relic.synergy.SynergyLimits.parseCaps(entries, multiply, problems));
    }

    public static int storageCapacity() {
        return SPEC.isLoaded() ? STORAGE.get() : RelicRules.DEFAULT_STORAGE;
    }
}
