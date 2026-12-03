package com.respectcraft.profile;

import com.respectcraft.RespectCraft;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Configuracao do servidor para as chances de raridade das Elements
 * ({@code config/respectcraft-element-server.toml}, por mundo). Porcentagens com no maximo uma casa decimal,
 * somando exatamente 100.0. Uma configuracao invalida nunca e normalizada: o servidor registra o erro e usa a
 * distribuicao aprovada ({@link ElementOdds#DEFAULT}). Unica classe do pacote que depende do NeoForge.
 */
public final class ElementConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.DoubleValue[] PERCENT = new ModConfigSpec.DoubleValue[ElementRarity.values().length];

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Element rarity chances for the Birth Roulette (percent, one decimal place at most,",
                "must add up to exactly 100.0). Invalid values are reported in the log and the approved defaults",
                "are used instead. The roll picks the rarity first, then a Element of that rarity.")
                .push("element_rarity");
        for (ElementRarity rarity : ElementRarity.values()) {
            PERCENT[rarity.ordinal()] = b.defineInRange(rarity.id(), rarity.defaultPermille() / 10.0, 0.0, 100.0);
        }
        b.pop();
        SPEC = b.build();
    }

    private ElementConfig() {}

    /** Distribuicao ativa; a padrao enquanto a config nao carregou ou se ela for invalida. */
    public static ElementOdds odds() {
        String error = error();
        if (error != null) {
            RespectCraft.LOGGER.error("Invalid Element rarity config ({}); using defaults: {}", error, ElementOdds.DEFAULT);
            return ElementOdds.DEFAULT;
        }
        return SPEC.isLoaded() ? ElementOdds.ofPercent(configured()) : ElementOdds.DEFAULT;
    }

    /** Null se a config esta valida (ou ainda nao carregou); senao, o problema. */
    public static String error() {
        if (!SPEC.isLoaded()) return null;
        try {
            ElementOdds.ofPercent(configured());
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    private static double[] configured() {
        double[] values = new double[PERCENT.length];
        for (int i = 0; i < PERCENT.length; i++) values[i] = PERCENT[i].get();
        return values;
    }
}
