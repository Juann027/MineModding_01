package com.respectcraft.consumable;

/** Regras puras da linha do tempo de um efeito de consumivel (um passo por segundo, no servidor). */
public final class ConsumableTimeline {
    private ConsumableTimeline() {}

    /** O estagio atrasado dispara exatamente quando o segundo {@code elapsed} alcanca o atraso. */
    public static boolean delayedFires(ConsumableEffect def, int elapsed) {
        return def.delaySeconds() > 0 && elapsed + 1 == def.delaySeconds();
    }

    public static boolean expired(ConsumableEffect def, int elapsed) {
        return elapsed >= def.lifetimeSeconds();
    }
}
