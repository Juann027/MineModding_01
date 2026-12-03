package com.respectcraft.needs;

/**
 * Necessidades do personagem. Ids estaveis (Codec, comandos, traducoes).
 *
 * <p>Core Rebirth (Etapas 4.14 e 4.14.1): a unica necessidade do Core e a Emocao (id {@code humor}). Hidratacao e
 * Energia, inativas desde a Etapa 4.5, sairam do codigo; os campos {@code hidratacao}/{@code energia} de saves antigos
 * sao ignorados na leitura de {@link Needs}. Uma necessidade nova entra aqui, em {@link Needs} e em
 * {@link NeedsDelta} (cheio = bom, como a Emocao).
 */
public enum Need {
    MOOD("humor", 0xFF79C8D9);

    /** Necessidades exibidas, na ordem da interface. */
    public static final Need[] ACTIVE = values();

    private final String id;
    private final int color;

    Need(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public String id() { return id; }
    public int color() { return color; }

    public static Need byId(String id) {
        for (Need need : values()) if (need.id.equals(id)) return need;
        return null;
    }
}
