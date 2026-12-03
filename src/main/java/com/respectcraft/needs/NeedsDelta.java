package com.respectcraft.needs;

/** Variacao aplicada por consumiveis e eventos (unidades de {@link Needs}). */
public record NeedsDelta(int hydration, int energy, int mood) {
    public static final NeedsDelta NONE = new NeedsDelta(0, 0, 0);

    public static NeedsDelta of(Need need, int value) {
        return NONE.with(need, value);
    }

    public int get(Need need) {
        return switch (need) {
            case HYDRATION -> hydration;
            case ENERGY -> energy;
            case MOOD -> mood;
        };
    }

    public NeedsDelta with(Need need, int value) {
        return switch (need) {
            case HYDRATION -> new NeedsDelta(value, energy, mood);
            case ENERGY -> new NeedsDelta(hydration, value, mood);
            case MOOD -> new NeedsDelta(hydration, energy, value);
        };
    }

    public NeedsDelta plus(NeedsDelta o) {
        return new NeedsDelta(hydration + o.hydration, energy + o.energy, mood + o.mood);
    }

    /** Fracao {@code num/den} de cada campo (efeito gradual dividido por segundo). */
    public NeedsDelta scaled(int num, int den) {
        if (den <= 0) return NONE;
        return new NeedsDelta(hydration * num / den, energy * num / den, mood * num / den);
    }

    public boolean isZero() { return equals(NONE); }

    /** Sem Hidratacao e Energia (dados legados inativos desde a Etapa 4.5; ver {@link Need#active()}). */
    public NeedsDelta activeOnly() {
        return new NeedsDelta(0, 0, mood);
    }
}
