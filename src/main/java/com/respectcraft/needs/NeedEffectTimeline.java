package com.respectcraft.needs;

/** Regras puras da linha do tempo de um efeito de consumivel (um passo por segundo, no servidor). */
public final class NeedEffectTimeline {
    private NeedEffectTimeline() {}

    /** Variacao gradual do segundo {@code elapsed} (0-based). A soma dos segundos fecha exatamente o total. */
    public static NeedsDelta gradualStep(NeedEffectDef def, int elapsed) {
        int d = def.durationSeconds();
        if (d <= 0 || elapsed < 0 || elapsed >= d || def.gradual().isZero()) return NeedsDelta.NONE;
        NeedsDelta total = def.gradual();
        NeedsDelta upTo = total.scaled(elapsed + 1, d);
        NeedsDelta before = total.scaled(elapsed, d);
        return upTo.plus(before.scaled(-1, 1));
    }

    /** O estagio atrasado dispara exatamente quando o segundo {@code elapsed} alcanca o atraso. */
    public static boolean delayedFires(NeedEffectDef def, int elapsed) {
        return def.delaySeconds() > 0 && elapsed + 1 == def.delaySeconds();
    }

    public static boolean expired(NeedEffectDef def, int elapsed) {
        return elapsed >= def.lifetimeSeconds();
    }
}
