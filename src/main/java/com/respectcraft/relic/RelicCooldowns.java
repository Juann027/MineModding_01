package com.respectcraft.relic;

/**
 * Regras puras de recarga e cargas (Etapa 4.14). Tempos em ticks do relogio de jogo do servidor (o mesmo em todas as
 * dimensoes), gravados no estado da copia: a recarga continua valendo ao guardar, trocar de dono ou reiniciar.
 * Sem cargas: uma recarga simples ({@code cd = fim}). Com cargas: cada carga gasta volta depois de {@code period} ticks,
 * uma de cada vez ({@code rc} = quando a proxima volta).
 */
public final class RelicCooldowns {
    private RelicCooldowns() {}

    /** Estado das cargas agora. */
    public record Charges(int current, long nextAt) {}

    /** Cargas atuais, recuperando as que ja deviam ter voltado. Estado ausente = cheio. */
    public static Charges charges(Double stored, Double next, int max, long now, long period) {
        int current = stored == null ? max : (int) Math.round(stored);
        long nextAt = next == null ? 0L : next.longValue();
        current = Math.max(0, Math.min(max, current));
        if (period <= 0) return new Charges(max, 0L);
        while (current < max && now >= nextAt) {
            current++;
            nextAt = current < max ? nextAt + period : 0L;
        }
        return new Charges(current, current >= max ? 0L : nextAt);
    }

    /** Gasta uma carga (assume {@code before.current() > 0}). */
    public static Charges use(Charges before, int max, long now, long period) {
        int current = before.current() - 1;
        long nextAt = before.current() >= max || before.nextAt() <= 0 ? now + period : before.nextAt();
        return new Charges(current, nextAt);
    }

    public static boolean ready(Double cooldownUntil, long now) {
        return cooldownUntil == null || now >= cooldownUntil.longValue();
    }

    /** Segundos (stat) para ticks, nunca menos que 1 tick. */
    public static long ticks(double seconds) { return Math.max(1L, Math.round(seconds * 20.0)); }
}
