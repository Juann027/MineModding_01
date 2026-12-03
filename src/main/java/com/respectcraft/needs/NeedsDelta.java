package com.respectcraft.needs;

/** Variacao aplicada por consumiveis e eventos (unidades de {@link Needs}). */
public record NeedsDelta(int mood) {
    public static final NeedsDelta NONE = new NeedsDelta(0);

    public static NeedsDelta of(Need need, int value) {
        return NONE.with(need, value);
    }

    public int get(Need need) {
        return switch (need) {
            case MOOD -> mood;
        };
    }

    public NeedsDelta with(Need need, int value) {
        return switch (need) {
            case MOOD -> new NeedsDelta(value);
        };
    }

    public NeedsDelta plus(NeedsDelta o) {
        return new NeedsDelta(mood + o.mood);
    }

    /** Fracao {@code num/den} de cada campo (efeito gradual dividido por segundo). */
    public NeedsDelta scaled(int num, int den) {
        if (den <= 0) return NONE;
        return new NeedsDelta(mood * num / den);
    }

    public boolean isZero() { return equals(NONE); }
}
