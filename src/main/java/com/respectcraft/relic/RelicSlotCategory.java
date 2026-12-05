package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;

/**
 * Categoria de encaixe (Etapa 4.18.0): tres PRIMARIOS (slots 0..2, numerais I-III) e cinco SECUNDARIOS (slots 3..7,
 * numerais i-v). Indice plano: tudo que fala de "slot" (teclas, pulsos, XP, comandos) continua um inteiro 0..7, e a
 * categoria sai daqui. Primaria tende a efeitos fortes/ativas; secundaria a passivas/complementos — tendencia, nunca
 * restricao: quem decide e a definicao ({@link RelicEquipDef}).
 */
public enum RelicSlotCategory {
    PRIMARY(0, 3), SECONDARY(3, 5);

    /** Primeiro slot plano e quantidade de slots da categoria. */
    public final int first, count;

    RelicSlotCategory(int first, int count) {
        this.first = first;
        this.count = count;
    }

    public static final Codec<RelicSlotCategory> CODEC = Codec.STRING.comapFlatMap(s -> {
        for (RelicSlotCategory c : values()) if (c.id().equalsIgnoreCase(s)) return DataResult.success(c);
        return DataResult.error(() -> "unknown relic slot category '" + s + "' (primary or secondary)");
    }, RelicSlotCategory::id);

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public String translationKey() { return "relic.respectcraft.slot." + id(); }

    public boolean contains(int slot) { return slot >= first && slot < first + count; }

    /** Categoria do slot plano, ou null fora de 0..7. */
    public static RelicSlotCategory of(int slot) {
        for (RelicSlotCategory c : values()) if (c.contains(slot)) return c;
        return null;
    }

    /** Posicao do slot dentro da categoria (0-based). */
    public static int indexInCategory(int slot) {
        RelicSlotCategory c = of(slot);
        return c == null ? -1 : slot - c.first;
    }

    /** Rotulo visivel do slot: I, II, III (primarios) e i..v (secundarios) — distingue sem depender de cor. */
    public static String label(int slot) {
        RelicSlotCategory c = of(slot);
        if (c == null) return "?";
        String roman = roman(slot - c.first + 1);
        return c == PRIMARY ? roman : roman.toLowerCase(Locale.ROOT);
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }
}
