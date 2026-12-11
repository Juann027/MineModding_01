package com.respectcraft.relic.forge;

/**
 * Fase de apresentacao da Arcane Forge (Etapa 4.18.2). Uma fase = um clip GeckoLib
 * ({@code animation.arcane_forge.<clip>}). Dado do servidor gravado no block entity e enviado no pacote vanilla dele
 * (nunca um pacote por clip); <b>nunca decide gameplay</b>: o commit ja aconteceu antes de {@code FUSING} e destruir a
 * bancada ou interromper a apresentacao nao muda o resultado. Ordinal na rede e no save: novas fases so no <b>fim</b>.
 *
 * <p>Ganchos para a Etapa 4.18.3 (cinematica): os clipes atuais sao placeholders simples; a sequencia final troca o
 * modelo/animacoes sem mudar estes ids.
 */
public enum ForgePhase {
    DORMANT("dormant", -1, true),
    IDLE("idle", -1, true),
    INTERACT("interact", 20, false),
    PREPARING("preparing", 30, false),
    RESONATING("resonating", -1, true),
    FUSING("fusing", 40, false),
    REVEALING("revealing", 40, false),
    COMPLETED("completed", 30, false),
    CANCELLED("cancelled", 20, false);

    private final String clip;
    private final int ticks;
    private final boolean loop;

    ForgePhase(String clip, int ticks, boolean loop) {
        this.clip = clip;
        this.ticks = ticks;
        this.loop = loop;
    }

    public String clip() { return clip; }

    public String animation() { return "animation.arcane_forge." + clip; }

    public int ticks() { return ticks; }

    public boolean loop() { return loop; }

    /** Proxima fase quando uma fase com tempo termina sozinha. */
    public ForgePhase next() {
        return switch (this) {
            case PREPARING -> RESONATING;
            case FUSING -> REVEALING;
            case REVEALING -> COMPLETED;
            default -> IDLE;
        };
    }

    public boolean resting() { return this == DORMANT || this == IDLE; }

    /** Fases que so existem com um operador (selecao/previa): sem ele, viram {@code CANCELLED}. */
    public boolean needsOwner() { return this == PREPARING || this == RESONATING; }

    /** Apresentacao de um commit ja aplicado: corre sozinha, sem dono, e so termina em {@code COMPLETED}. */
    public boolean presenting() { return this == FUSING || this == REVEALING || this == COMPLETED; }

    public static ForgePhase byOrdinal(int ordinal) {
        ForgePhase[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : IDLE;
    }

    public static ForgePhase byClip(String clip) {
        for (ForgePhase p : values()) if (p.clip.equals(clip)) return p;
        return null;
    }
}
