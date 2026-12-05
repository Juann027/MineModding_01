package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import java.util.Locale;

/**
 * Quao dificil e conseguir um TIPO de reliquia (Etapa 4.14). Nao diz nada sobre a qualidade de uma copia
 * ({@link RelicQuality}) nem sobre o progresso dela ({@link RelicProgression}): uma reliquia rara pode ter rolagens
 * fracas e uma comum pode ter rolagens excelentes. As chances de aquisicao NAO estao definidas aqui (ficam nos pools
 * de {@link RelicAcquisitionDef}, ainda so de desenvolvimento). Ids gravados nas definicoes: nao renomear.
 */
public enum RelicRarity {
    COMMON(0xFFB8C4CF),
    UNCOMMON(0xFF6BE3A0),
    RARE(0xFF4FA8FF),
    EPIC(0xFFB07CFF),
    LEGENDARY(0xFFFFB347),
    MYTHIC(0xFFFF5F7A);

    public static final Codec<RelicRarity> CODEC = Codec.STRING.xmap(RelicRarity::byId, RelicRarity::id);

    private final int color;

    RelicRarity(int color) { this.color = color; }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public int color() { return color; }
    public String translationKey() { return "relic.respectcraft.rarity." + id(); }

    public static RelicRarity byId(String id) {
        for (RelicRarity r : values()) if (r.id().equalsIgnoreCase(id)) return r;
        return COMMON;
    }
}
