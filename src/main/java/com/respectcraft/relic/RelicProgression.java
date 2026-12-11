package com.respectcraft.relic;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Regras puras do progresso de uma copia (Etapa 4.14; Etapa 4.18.1): curva de niveis, patente, especializacoes
 * efetivas, modificadores de stats pelo progresso, estagio visual, portoes e o premio de XP com anti-farm. Tudo
 * deterministico, sem mundo: o servidor ({@code RelicService}) e a interface usam as mesmas funcoes.
 */
public final class RelicProgression {
    private RelicProgression() {}

    // ------------------------------------------------------------------ curva

    /** XP do degrau nivel {@code k} -> {@code k+1} (k >= 1), pela curva da definicao. Nunca menor que 1. */
    public static long stepXp(RelicProgressionDef def, int k) {
        double v = switch (def.curve()) {
            case "linear" -> def.baseXp() + def.step() * (k - 1);
            case "table" -> k - 1 < def.table().size() ? def.table().get(k - 1) : def.table().isEmpty() ? def.baseXp() : def.table().get(def.table().size() - 1);
            default -> def.baseXp() * Math.pow(def.growth(), k - 1);
        };
        if (!Double.isFinite(v)) return RelicProgressionDef.MAX_TOTAL_XP;
        return Math.max(1L, Math.min(RelicProgressionDef.MAX_TOTAL_XP, Math.round(v)));
    }

    /** XP total para chegar ao nivel {@code level} (nivel 1 = 0), limitado a {@link RelicProgressionDef#MAX_TOTAL_XP}. */
    public static int xpToReach(RelicProgressionDef def, int level) {
        long total = 0;
        for (int k = 1; k < Math.min(level, def.maxLevel()); k++) {
            total += stepXp(def, k);
            if (total >= RelicProgressionDef.MAX_TOTAL_XP) return RelicProgressionDef.MAX_TOTAL_XP;
        }
        return (int) total;
    }

    /** XP total do nivel maximo (a XP de uma copia nunca passa disso). */
    public static int maxXp(RelicProgressionDef def) { return xpToReach(def, def.maxLevel()); }

    public static int level(RelicProgressionDef def, int xp) {
        long total = 0;
        int level = 1;
        while (level < def.maxLevel()) {
            total += stepXp(def, level);
            if (xp < total) break;
            level++;
        }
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

    /** Proxima patente acima do nivel (vazio = nenhuma). */
    public static Optional<RelicProgressionDef.Rank> nextRank(RelicProgressionDef def, int level) {
        RelicProgressionDef.Rank best = null;
        for (RelicProgressionDef.Rank r : def.ranks()) if (r.level() > level && (best == null || r.level() < best.level())) best = r;
        return Optional.ofNullable(best);
    }

    // ------------------------------------------------------------------ especializacao

    /** Especializacoes que valem para a copia agora (gravadas e ainda conhecidas pela definicao; uma por tier). */
    public static Set<String> specializations(RelicDefinition def, RelicInstance instance) {
        if (instance.specializations().isEmpty()) return Set.of();
        RelicSpecializationDef spec = def.progression().flatMap(RelicProgressionDef::specializations).orElse(null);
        if (spec == null) return Set.of();
        return new LinkedHashSet<>(spec.effective(instance.specializations()));
    }

    // ------------------------------------------------------------------ modificadores de stats

    /** Soma dos modificadores de progresso de um stat: relativa (melhoria na direcao boa) e aditiva. */
    public record StatProgress(double relative, double add) {
        public static final StatProgress NONE = new StatProgress(0, 0);
    }

    /** Limites da camada de progresso relativa (antes da escala do jogador). */
    public static final double MIN_RELATIVE = -0.9, MAX_RELATIVE = 5.0;

    /**
     * Camada de progresso de um stat: {@code per_level} legado do stat ({@code perLevel * (nivel-1)}) + modificadores da
     * definicao ativos neste nivel/patente/especializacao. Sem progresso = so o legado (identico a Etapa 4.14).
     */
    public static StatProgress statProgress(RelicDefinition def, RelicStatDef stat, int level, Set<String> specs) {
        double rel = stat.perLevel() * Math.max(0, level - 1), add = 0;
        RelicProgressionDef p = def.progression().orElse(null);
        if (p != null) {
            for (RelicProgressModifier m : p.modifiers()) {
                if (!m.stat().equals(stat.id())) continue;
                double a = m.amount(p, level, specs);
                if (a == 0) continue;
                if (m.mode() == RelicProgressModifier.Mode.RELATIVE) rel += a;
                else add += a;
            }
        }
        rel = Math.max(MIN_RELATIVE, Math.min(MAX_RELATIVE, rel));
        if (!Double.isFinite(add)) add = 0;
        return rel == 0 && add == 0 ? StatProgress.NONE : new StatProgress(rel, add);
    }

    // ------------------------------------------------------------------ estagio visual

    /** Indice do estagio visual da copia ({@code -1} = aparencia base). O ultimo estagio cumprido vence. */
    public static int visualStage(RelicDefinition def, RelicInstance instance) {
        RelicProgressionDef p = def.progression().orElse(null);
        if (p == null || p.visualStages().isEmpty()) return -1;
        int level = level(p, instance.xp());
        Set<String> specs = specializations(def, instance);
        int out = -1;
        for (int i = 0; i < p.visualStages().size(); i++) if (p.visualStages().get(i).reached(p, level, specs)) out = i;
        return out;
    }

    public static Optional<RelicVisualStage> stage(RelicDefinition def, int index) {
        if (def == null || index < 0) return Optional.empty();
        return def.progression().filter(p -> index < p.visualStages().size()).map(p -> p.visualStages().get(index));
    }

    // ------------------------------------------------------------------ portoes

    /**
     * Maior XP total que a copia pode ter agora pelos portoes: o primeiro portao fechado acima do nivel atual segura a
     * XP logo abaixo do nivel dele. {@code gateOpen} avalia as condicoes no portador.
     */
    public static int xpCeiling(RelicProgressionDef def, int currentXp, Set<String> specs, Predicate<RelicProgressionDef.Gate> gateOpen) {
        int max = maxXp(def), level = level(def, currentXp);
        for (RelicProgressionDef.Gate g : def.gates()) {
            if (g.level() <= level) continue;
            boolean open = (!g.requiresSpecialization() || !specs.isEmpty()) && (g.conditions().isEmpty() || gateOpen.test(g));
            if (!open) max = Math.min(max, xpToReach(def, g.level()) - 1);
        }
        return Math.max(currentXp, max);
    }

    /** Primeiro portao fechado acima do nivel (para a interface explicar por que a barra parou). */
    public static Optional<RelicProgressionDef.Gate> closedGate(RelicProgressionDef def, int currentXp, Set<String> specs,
                                                                Predicate<RelicProgressionDef.Gate> gateOpen) {
        int level = level(def, currentXp);
        RelicProgressionDef.Gate best = null;
        for (RelicProgressionDef.Gate g : def.gates()) {
            if (g.level() <= level) continue;
            boolean open = (!g.requiresSpecialization() || !specs.isEmpty()) && (g.conditions().isEmpty() || gateOpen.test(g));
            if (!open && (best == null || g.level() < best.level())) best = g;
        }
        return Optional.ofNullable(best);
    }

    // ------------------------------------------------------------------ premio de XP

    /** Por que um premio foi recusado (ou {@code OK}). Mostrado pelo {@code /respectcraft relic xp test}. */
    public enum Refusal {
        OK, UNKNOWN_SOURCE, BELOW_MINIMUM, COOLDOWN, MINUTE_CAP, HOUR_CAP, TARGET_CAP, SPAWNER, IDLE, MAX_LEVEL, GATE, ZERO, INELIGIBLE,
        /** Etapa 4.18.1.1: o portador esta em criativo/espectador (sem o override {@code creative_xp}). */
        GAME_MODE;
        public boolean ok() { return this == OK; }
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /**
     * Contexto do evento para o anti-farm (calculado no servidor): criatura de spawner, jogador parado, XP ja dada por
     * este alvo (memoria curta) e o teto de XP pelos portoes ({@link #xpCeiling}).
     */
    /** {@code targetAwarded} = XP ja dada a este alvo na janela, ou {@link #NO_TARGET} (evento sem alvo: sem teto por alvo). */
    public record XpContext(boolean fromSpawner, boolean idle, int targetAwarded, int xpCeiling) {
        public static final int NO_TARGET = -1;
        public static XpContext plain(int ceiling) { return new XpContext(false, false, NO_TARGET, ceiling); }
    }

    /** Resultado de um premio: XP ganha (0 = recusado), o estado novo da copia e o motivo. */
    public record Award(int xp, Map<String, Double> state, Refusal refusal) {
        public Award(int xp, Map<String, Double> state) { this(xp, state, xp > 0 ? Refusal.OK : Refusal.ZERO); }
    }

    /** Uma hora de jogo em ticks (janela do {@code cap_per_hour}). */
    public static final long HOUR = 72_000L, MINUTE = 1_200L;

    /** Formato da Etapa 4.14 (sem spawner/inatividade/alvo/portoes). */
    public static Award award(RelicProgressionDef def, Map<String, Double> state, String source, double amount, long now, int currentXp) {
        return award(def, state, source, amount, now, currentXp, XpContext.plain(maxXp(def)));
    }

    /**
     * Premio de XP de uma fonte, com anti-farm: fonte nao declarada, abaixo do minimo, dentro do intervalo, acima dos
     * tetos por minuto/hora/alvo, criatura de spawner (sem {@code allow_spawner}), jogador parado (sem
     * {@code allow_idle}), nivel maximo ou portao fechado nao premiam (ou premiam so o que cabe). {@code now} = relogio
     * de jogo do servidor (ticks). As janelas ficam no estado da copia (persistem: sair e voltar nao zera nada).
     */
    public static Award award(RelicProgressionDef def, Map<String, Double> state, String source, double amount, long now, int currentXp,
                              XpContext ctx) {
        RelicProgressionDef.Source src = def.sources().get(source);
        if (src == null) return new Award(0, state, Refusal.UNKNOWN_SOURCE);
        if (!Double.isFinite(amount) || amount <= 0 || amount < src.minAmount()) return new Award(0, state, Refusal.BELOW_MINIMUM);
        int max = maxXp(def);
        if (currentXp >= max) return new Award(0, state, Refusal.MAX_LEVEL);
        int ceiling = Math.min(max, Math.max(0, ctx.xpCeiling()));
        if (currentXp >= ceiling) return new Award(0, state, Refusal.GATE);
        if (ctx.fromSpawner() && !src.allowSpawner()) return new Award(0, state, Refusal.SPAWNER);
        if (ctx.idle() && !src.allowIdle()) return new Award(0, state, Refusal.IDLE);
        String last = "xp_last:" + source, winStart = "xp_win:" + source, winSum = "xp_sum:" + source;
        String hourStart = "xp_hwin:" + source, hourSum = "xp_hsum:" + source;
        double lastAt = state.getOrDefault(last, -1e18);
        if (now - lastAt < src.cooldownTicks()) return new Award(0, state, Refusal.COOLDOWN);
        double start = state.getOrDefault(winStart, -1e18), sum = state.getOrDefault(winSum, 0.0);
        if (now - start >= MINUTE || now < start) {
            start = now;
            sum = 0;
        }
        double hStart = state.getOrDefault(hourStart, -1e18), hSum = state.getOrDefault(hourSum, 0.0);
        if (now - hStart >= HOUR || now < hStart) {
            hStart = now;
            hSum = 0;
        }
        double raw = Math.floor(amount * src.perUnit() * def.xpMultiplier());
        long gain = raw >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (long) Math.max(0, raw);
        Refusal limit = Refusal.ZERO;
        long room = Math.max(0, (long) (src.capPerMinute() - sum));
        if (gain > room) { gain = room; limit = Refusal.MINUTE_CAP; }
        if (src.capPerHour() > 0) {
            long hRoom = Math.max(0, (long) (src.capPerHour() - hSum));
            if (gain > hRoom) { gain = hRoom; limit = Refusal.HOUR_CAP; }
        }
        if (src.perTargetCap() > 0 && ctx.targetAwarded() != XpContext.NO_TARGET) {
            long tRoom = Math.max(0, src.perTargetCap() - ctx.targetAwarded());
            if (gain > tRoom) { gain = tRoom; limit = Refusal.TARGET_CAP; }
        }
        if (gain > ceiling - (long) currentXp) { gain = ceiling - (long) currentXp; limit = ceiling < max ? Refusal.GATE : Refusal.MAX_LEVEL; }
        if (gain <= 0) return new Award(0, state, limit);
        Map<String, Double> next = new HashMap<>(state);
        next.put(last, (double) now);
        next.put(winStart, start);
        next.put(winSum, sum + gain);
        if (src.capPerHour() > 0) {
            next.put(hourStart, hStart);
            next.put(hourSum, hSum + gain);
        }
        return new Award((int) gain, next, Refusal.OK);
    }

    /** XP somada com limite (nunca passa do maximo nem estoura o {@code int}). */
    public static int addXp(RelicProgressionDef def, int current, long amount) {
        long max = maxXp(def), cur = Math.max(0, Math.min(max, current));
        // saturado: amount enorme (positivo ou negativo) nunca estoura o long
        if (amount >= max - cur) return (int) max;
        if (amount <= -cur) return 0;
        return (int) (cur + amount);
    }

    /** Fontes declaradas pela definicao que o framework despacha sozinho por evento (o resto vem dos handlers). */
    public static List<String> eventSources(RelicProgressionDef def) {
        return def.sources().keySet().stream().filter(RelicXpSources::isEvent).sorted().toList();
    }
}
