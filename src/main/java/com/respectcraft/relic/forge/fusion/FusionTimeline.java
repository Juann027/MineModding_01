package com.respectcraft.relic.forge.fusion;

import com.respectcraft.relic.forge.fusion.FusionProfile.Beat;

/**
 * Linha do tempo de uma fusao (Etapa 4.18.3), em ticks a partir do commit: apresentacao → convergencia → ressonancia →
 * impacto → revelacao → permanencia. Pura e deterministica: servidor e cliente calculam o mesmo valor a partir do
 * perfil, da escala da receita e do numero de ingredientes, e o servidor ainda manda os tempos no pacote da cena.
 *
 * <p>A bancada usa so tres numeros: {@link #fusingTicks()} (fase {@code fusing}, ate o impacto),
 * {@link #revealTicks()} ({@code revealing}) e {@link #lingerTicks()} ({@code completed}). A transacao ja aconteceu
 * antes do tick 0: nenhum tempo daqui decide resultado.
 */
public record FusionTimeline(int present, int converge, int resonate, int impact, int reveal, int linger) {
    /** Escala aceita da receita: simples (curta) ate excepcional (longa). */
    public static final double MIN_SCALE = 0.5, MAX_SCALE = 3.0;
    /** Teto da cena inteira (30 s), qualquer que seja a escala. */
    public static final int MAX_TOTAL = 600;
    /** Ticks a mais de convergencia por ingrediente alem do primeiro. */
    public static final int PER_INGREDIENT = 3;

    public FusionTimeline {
        present = Math.max(1, present);
        converge = Math.max(1, converge);
        resonate = Math.max(1, resonate);
        impact = Math.max(1, impact);
        reveal = Math.max(1, reveal);
        linger = Math.max(1, linger);
    }

    public static FusionTimeline of(FusionProfile p, double scale, int ingredients) {
        double s = clampScale(scale);
        int extra = PER_INGREDIENT * Math.max(0, Math.min(6, ingredients) - 1);
        int[] b = {
                (int) Math.round(p.beat(Beat.PRESENT) * s),
                (int) Math.round(p.beat(Beat.CONVERGE) * s) + extra,
                (int) Math.round(p.beat(Beat.RESONATE) * s),
                p.beat(Beat.IMPACT), // o impacto e um golpe: nao se alonga
                (int) Math.round(p.beat(Beat.REVEAL) * s),
                (int) Math.round(p.beat(Beat.LINGER) * Math.max(1.0, s))};
        int total = 0;
        for (int v : b) total += Math.max(1, v);
        if (total > MAX_TOTAL) {
            double k = (double) MAX_TOTAL / total;
            for (int i = 0; i < b.length; i++) if (i != 3) b[i] = (int) Math.floor(b[i] * k);
        }
        return new FusionTimeline(b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    public static double clampScale(double scale) {
        return !Double.isFinite(scale) ? 1.0 : Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    public int length(Beat beat) {
        return switch (beat) {
            case PRESENT -> present;
            case CONVERGE -> converge;
            case RESONATE -> resonate;
            case IMPACT -> impact;
            case REVEAL -> reveal;
            case LINGER -> linger;
        };
    }

    public int start(Beat beat) {
        int t = 0;
        for (Beat b : Beat.values()) {
            if (b == beat) return t;
            t += length(b);
        }
        return t;
    }

    public int end(Beat beat) { return start(beat) + length(beat); }

    /** Tick do impacto (fim da ressonancia): a bancada passa de {@code fusing} a {@code revealing}. */
    public int impactAt() { return present + converge + resonate; }

    public int fusingTicks() { return impactAt(); }

    public int revealTicks() { return impact + reveal; }

    public int lingerTicks() { return linger; }

    public int total() { return present + converge + resonate + impact + reveal + linger; }

    /** Momento do tick {@code t} (antes de 0 = apresentacao; depois do fim = permanencia). */
    public Beat beatAt(double t) {
        double acc = 0;
        for (Beat b : Beat.values()) {
            acc += length(b);
            if (t < acc) return b;
        }
        return Beat.LINGER;
    }

    /** Progresso 0..1 dentro do momento (0 antes dele, 1 depois). */
    public double progress(Beat beat, double t) {
        double p = (t - start(beat)) / length(beat);
        return p <= 0 ? 0 : p >= 1 ? 1 : p;
    }

    public boolean finished(double t) { return t >= total(); }
}
