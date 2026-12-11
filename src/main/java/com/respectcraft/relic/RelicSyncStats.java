package com.respectcraft.relic;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Contadores de diagnostico da sincronizacao de reliquias (Etapa 4.18.1.1): quantos {@code LoadoutSync} e {@code EquippedSync} (dono),
 * {@code VisualSync} (dono + quem rastreia) e {@code Pulse} sairam desde o inicio do servidor ou do ultimo
 * {@code /respectcraft relic netstats reset}. So numeros do servidor inteiro (nao e estado de mundo nem de jogador);
 * custa um incremento por envio. Lido pelo comando de desenvolvimento para medir a frequencia real.
 */
public final class RelicSyncStats {
    static final AtomicLong LOADOUT = new AtomicLong(), EQUIPPED = new AtomicLong(), VISUAL = new AtomicLong(), PULSE = new AtomicLong();
    static final AtomicLong SINCE = new AtomicLong(System.nanoTime());

    private RelicSyncStats() {}

    static void reset() {
        LOADOUT.set(0);
        EQUIPPED.set(0);
        VISUAL.set(0);
        PULSE.set(0);
        SINCE.set(System.nanoTime());
    }

    static double seconds() { return Math.max(1e-9, (System.nanoTime() - SINCE.get()) / 1e9); }
}
