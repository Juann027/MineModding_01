package com.respectcraft.relic;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Pacotes de conteudo de reliquias ligados ({@code respectcraft-relics-startup.toml}, Etapa 4.17). Config STARTUP: lida
 * no registro, antes de {@link Relics#bootstrap()}, nos dois lados; mude com o jogo fechado e use o mesmo valor no
 * servidor e nos clientes. Pacote desligado = as definicoes dele nao existem; copias ja salvas continuam intactas no
 * acervo como "tipo desconhecido" (sem efeito, sem visual, nunca apagadas nem sorteadas de novo) e voltam ao normal
 * quando o pacote e ligado de novo.
 */
public final class RelicPackConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DISABLED;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("RespectCraft relic content packs (read at startup, on server AND clients: keep both the same)").push("packs");
        DISABLED = b.comment("Relic packs to leave out, by id (e.g. \"respectcraft:experimental\").",
                        "Saved copies of their relics are kept untouched and come back when the pack is enabled again.")
                .defineListAllowEmpty("disabled_packs", List.of(), () -> "respectcraft:experimental", o -> o instanceof String);
        b.pop();
        SPEC = b.build();
    }

    private RelicPackConfig() {}

    public static boolean enabled(String packId) {
        if (!SPEC.isLoaded()) return true;
        for (String s : DISABLED.get()) if (s.equals(packId)) return false;
        return true;
    }
}
