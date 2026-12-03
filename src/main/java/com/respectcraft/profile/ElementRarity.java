package com.respectcraft.profile;

import java.util.Locale;

/**
 * Raridades dos Elements (Etapa 4.7; MYTHIC era BONER ate a Etapa 4.14, mesma chance), da mais comum para a mais alta. A ordem do enum e o ranking:
 * {@link #MYTHIC} e a mais alta, acima de {@link #LEGENDARY}. Os ids aparecem em config e comandos: nao renomeie.
 *
 * <p>{@code defaultPermille} e a chance padrao em milesimos (1000 = 100%, resolucao de 0,1%); a distribuicao
 * ativa fica em {@link ElementOdds} (configuravel). Puro: sem classes do Minecraft.
 */
public enum ElementRarity {
    //       chance padrao (milesimos)  cor
    COMMON(415, 0xFFB8C0C8),     // 41,5%
    UNCOMMON(250, 0xFF6BD37E),   // 25,0%
    RARE(200, 0xFF5C9DE0),       // 20,0%
    EPIC(100, 0xFFA66BE0),       // 10,0%
    LEGENDARY(30, 0xFFF2B84A),   //  3,0%
    MYTHIC(5, 0xFFFF4FA3);        //  0,5%

    private final int defaultPermille;
    private final int color;

    ElementRarity(int defaultPermille, int color) {
        this.defaultPermille = defaultPermille;
        this.color = color;
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public int defaultPermille() { return defaultPermille; }
    public int color() { return color; }
    /** 0 = Common ... 5 = MYTHIC (mais alta). */
    public int rank() { return ordinal(); }
    public boolean isHigherThan(ElementRarity other) { return rank() > other.rank(); }
    public String translationKey() { return "element.respectcraft.rarity." + id(); }

    public static ElementRarity highest() { return MYTHIC; }

    /**
     * Null se o id nao existe. Aceita o id aposentado {@code boner} (ate a 0.5.7) como {@link #MYTHIC}, para configs e
     * fichas antigas; o id gravado daqui em diante e sempre {@code mythic}.
     */
    public static ElementRarity byId(String id) {
        if (LEGACY_MYTHIC_ID.equals(id)) return MYTHIC;
        for (ElementRarity rarity : values()) if (rarity.id().equals(id)) return rarity;
        return null;
    }

    /** Id da raridade mais alta antes da Etapa 4.14 (so leitura de dados antigos). */
    public static final String LEGACY_MYTHIC_ID = "boner";
}
