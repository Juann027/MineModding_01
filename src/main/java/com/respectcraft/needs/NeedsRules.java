package com.respectcraft.needs;

/**
 * Regras puras das necessidades, aplicadas uma vez por segundo pelo servidor.
 * Valores em unidades de {@link Needs} (10.000 = 100%).
 *
 * <p>Core Rebirth (Etapas 4.14 e 4.14.1): a Emocao e a unica necessidade; ela caminha para um alvo definido por
 * carisma e habilidades.
 */
public final class NeedsRules {
    public static final int MOOD_STEP_PER_SECOND = 10;

    public static final int LOW = 1_500;        // abaixo: Emocao critica
    public static final int HAPPY = 8_000;

    /** Limite de critico usado nos avisos do servidor e na interface (cheio e bom em todas as necessidades). */
    public static boolean critical(Need need, int raw) {
        return raw < LOW;
    }

    /** Situacao do jogador neste segundo. {@code moodBonus} vem das habilidades (unidades de Needs). */
    public record Context(boolean sprinting, boolean sleeping, boolean hot, boolean night, boolean swimming,
                          int vigor, int carisma, int moodBonus) {
        public static Context neutral() {
            return new Context(false, false, false, false, false, 3, 3, 0);
        }
    }

    private NeedsRules() {}

    public static Needs tickSecond(Needs n, Context c) {
        int target = moodTarget(n, c);
        int step = MOOD_STEP_PER_SECOND + Math.max(0, c.carisma() - 3) * 2;
        int mood = n.mood() < target ? Math.min(target, n.mood() + step) : Math.max(target, n.mood() - step);
        return new Needs(mood);
    }

    /** Para onde a Emocao caminha: base 60% + carisma + habilidades. */
    public static int moodTarget(Needs n, Context c) {
        return Needs.clamp(6_000 + (c.carisma() - 3) * 250 + c.moodBonus());
    }
}
