package com.respectcraft.needs;

/**
 * Necessidades do corpo. Ids estaveis (Codec, comandos, traducoes).
 *
 * <p>Core Rebirth (Etapa 4.14): a unica necessidade ativa e a Emocao ({@link #ACTIVE}). Hidratacao e Energia
 * (Etapa 3) sao <b>dados legados inativos</b> desde a Etapa 4.5: continuam no enum e no save para nao quebrar mundos
 * antigos, mas nao mudam com o tempo, nao recebem efeitos de consumiveis, nao afetam a Emocao, nao dao avisos nem
 * penalidades e nao aparecem na interface. Necessidades novas entram aqui e em {@link Needs}.
 */
public enum Need {
    HYDRATION("hidratacao", 0xFF4FB3E8, true, false),
    ENERGY("energia", 0xFFF2CF4A, true, false),
    MOOD("humor", 0xFF79C8D9, true, true);

    /** Necessidades ativas, na ordem em que a interface as mostra. */
    public static final Need[] ACTIVE = {MOOD};

    private final String id;
    private final int color;
    private final boolean highIsGood;
    private final boolean active;

    Need(String id, int color, boolean highIsGood, boolean active) {
        this.id = id;
        this.color = color;
        this.highIsGood = highIsGood;
        this.active = active;
    }

    public String id() { return id; }
    public int color() { return color; }
    /** Cheio e bom (todas as necessidades atuais). */
    public boolean highIsGood() { return highIsGood; }
    /** Falso para Hidratacao e Energia (dados legados inativos). */
    public boolean active() { return active; }

    public static Need byId(String id) {
        for (Need need : values()) if (need.id.equals(id)) return need;
        return null;
    }
}
