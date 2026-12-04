package com.respectcraft.relic;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Regras puras do progresso de uma copia (Etapa 4.14): nivel pela XP, patente e premio com anti-farm. */
public final class RelicProgression {
    private RelicProgression() {}

    /** XP total para chegar ao nivel {@code level} (nivel 1 = 0). */
    public static int xpToReach(RelicProgressionDef def, int level) {
        long total = 0;
        for (int k = 1; k < Math.min(level, def.maxLevel()); k++) total += Math.round(def.baseXp() * Math.pow(def.growth(), k - 1));
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public static int level(RelicProgressionDef def, int xp) {
        int level = 1;
        while (level < def.maxLevel() && xp >= xpToReach(def, level + 1)) level++;
        return level;
    }

    /** Nivel da copia; reliquia sem progresso = 1 (completa desde a descoberta). */
    public static int level(RelicDefinition def, RelicInstance instance) {
        return def.progression().map(p -> level(p, instance.xp())).orElse(1);
    }

    public static Optional<RelicProgressionDef.Rank> rank(RelicProgressionDef def, int level) {
        RelicProgressionDef.Rank best = null;
        for (RelicProgressionDef.Rank r : def.ranks()) if (r.level() <= level && (best == null || r.level() > best.level())) best = r;
        return Optional.ofNullable(best);
    }

    /** Resultado de um premio: XP ganha (0 = recusado) e o estado novo da copia. */
    public record Award(int xp, Map<String, Double> state) {}

    /**
     * Premio de XP de uma fonte, com anti-farm: abaixo do minimo, dentro do intervalo ou acima do teto por minuto nao
     * premia (ou premia so o que cabe no teto). {@code now} = relogio de jogo do servidor (ticks).
     */
    public static Award award(RelicProgressionDef def, Map<String, Double> state, String source, double amount, long now, int currentXp) {
        RelicProgressionDef.Source src = def.sources().get(source);
        if (src == null || amount < src.minAmount() || amount <= 0 || currentXp >= xpToReach(def, def.maxLevel())) return new Award(0, state);
        String last = "xp_last:" + source, winStart = "xp_win:" + source, winSum = "xp_sum:" + source;
        double lastAt = state.getOrDefault(last, -1e18);
        if (now - lastAt < src.cooldownTicks()) return new Award(0, state);
        double start = state.getOrDefault(winStart, -1e18), sum = state.getOrDefault(winSum, 0.0);
        if (now - start >= 1200) {
            start = now;
            sum = 0;
        }
        int gain = (int) Math.floor(amount * src.perUnit());
        gain = (int) Math.min(gain, Math.max(0, src.capPerMinute() - sum));
        if (gain <= 0) return new Award(0, state);
        Map<String, Double> next = new HashMap<>(state);
        next.put(last, (double) now);
        next.put(winStart, start);
        next.put(winSum, sum + gain);
        return new Award(gain, next);
    }
}
