package com.respectcraft.needs;

/**
 * Regras puras das necessidades, aplicadas uma vez por segundo pelo servidor.
 * Valores em unidades de {@link Needs} (10.000 = 100%).
 *
 * <p>Core Rebirth (Etapa 4.14): so a Emocao e ativa; ela caminha para um alvo definido por carisma e habilidades.
 * Hidratacao e Energia sao dados legados inativos ({@link Need#active()}): {@link #tickSecond} as devolve sem
 * mudanca.
 */
public final class NeedsRules {
    public static final int MOOD_STEP_PER_SECOND = 10;

    public static final int LOW = 1_500;        // abaixo: Emocao critica
    public static final int HAPPY = 8_000;
    /** Acima: critico, para necessidades em que cheio e urgente (nenhuma ativa hoje). */
    public static final int URGENT = 8_000;

    /** Limite de critico usado nos avisos do servidor e na interface. */
    public static boolean critical(Need need, int raw) {
        return need.highIsGood() ? raw < LOW : raw > URGENT;
    }

    /** Situacao do jogador neste segundo. {@code moodBonus} vem de habilidades e tracos (unidades de Needs). */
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
        // Hidratacao e energia (legadas) ficam como estavam no save.
        return new Needs(n.hydration(), n.energy(), mood);
    }

    /** Para onde a Emocao caminha: base 60% + carisma + habilidades. */
    public static int moodTarget(Needs n, Context c) {
        return Needs.clamp(6_000 + (c.carisma() - 3) * 250 + c.moodBonus());
    }
}
