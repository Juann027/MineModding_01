package com.respectcraft.network;

import com.respectcraft.network.RelicNetworking.RelicView;
import com.respectcraft.network.RelicNetworking.VisualEntry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.Util;

/**
 * Copias do cliente das reliquias (Etapa 4.14): o acervo do proprio jogador (como o servidor o mandou) e o visual publico
 * de cada jogador visivel. So exibicao; limpo no logout; visual de entidade que saiu do nivel e esquecido.
 */
public final class RelicClientCache {
    private RelicClientCache() {}

    private static RelicNetworking.LoadoutSync loadout = new RelicNetworking.LoadoutSync(List.of(),
            List.of(Optional.empty(), Optional.empty(), Optional.empty()), 0, 0);
    private static boolean received;
    private static int version;
    private static final Map<Integer, List<VisualEntry>> VISUALS = new HashMap<>();
    /** Ultimo pulso por (entidade, slot): hora local em ms e tipo. */
    private static final Map<Long, long[]> PULSES = new HashMap<>();

    public static synchronized void receive(RelicNetworking.LoadoutSync sync) {
        loadout = sync;
        received = true;
        version++;
    }

    public static synchronized void receiveVisual(int entityId, List<VisualEntry> entries) {
        if (entries.isEmpty()) VISUALS.remove(entityId);
        else VISUALS.put(entityId, List.copyOf(entries));
    }

    public static synchronized void pulse(int entityId, int slot, int kind) {
        PULSES.put(((long) entityId << 8) | (slot & 0xFF), new long[]{Util.getMillis(), kind});
    }

    /** Milissegundos desde o ultimo pulso do slot (ou um numero grande). */
    public static synchronized long sincePulse(int entityId, int slot) {
        long[] p = PULSES.get(((long) entityId << 8) | (slot & 0xFF));
        return p == null ? Long.MAX_VALUE : Util.getMillis() - p[0];
    }

    public static synchronized RelicNetworking.LoadoutSync loadout() { return loadout; }
    public static synchronized boolean received() { return received; }
    /** Muda a cada sincronizacao (telas recalculam listas ordenadas so quando muda). */
    public static synchronized int version() { return version; }
    public static synchronized List<VisualEntry> visuals(int entityId) { return VISUALS.getOrDefault(entityId, List.of()); }
    public static synchronized boolean anyVisuals() { return !VISUALS.isEmpty(); }
    public static synchronized java.util.Set<Integer> visualEntities() { return java.util.Set.copyOf(VISUALS.keySet()); }

    public static synchronized Optional<RelicView> equipped(int slot) {
        return slot >= 0 && slot < loadout.equipped().size() ? loadout.equipped().get(slot) : Optional.empty();
    }

    public static synchronized void forget(int entityId) {
        VISUALS.remove(entityId);
        PULSES.keySet().removeIf(k -> (k >> 8) == entityId);
    }

    public static synchronized void clear() {
        loadout = new RelicNetworking.LoadoutSync(List.of(), List.of(Optional.empty(), Optional.empty(), Optional.empty()), 0, 0);
        received = false;
        version++;
        VISUALS.clear();
        PULSES.clear();
    }
}
