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

    private static RelicNetworking.LoadoutSync loadout = RelicNetworking.LoadoutSync.empty();
    private static boolean received;
    private static int version;
    private static final Map<Integer, List<VisualEntry>> VISUALS = new HashMap<>();
    /** Modo de conflito de ancora escolhido por cada dono (Etapa 4.18.0; ordinal de {@code RelicVisibility.ConflictMode}). */
    private static final Map<Integer, Integer> CONFLICTS = new HashMap<>();
    /** Ultimo pulso por (entidade, slot): hora local em ms e tipo. */
    private static final Map<Long, long[]> PULSES = new HashMap<>();
    private static final java.util.ArrayList<int[]> HIDDEN_PULSES = new java.util.ArrayList<>();

    public static synchronized void receive(RelicNetworking.LoadoutSync sync) {
        loadout = sync;
        received = true;
        version++;
    }

    /** So os encaixes mudaram (XP/nivel): mantem cofre, fila, visibilidade e capacidade do ultimo {@code LoadoutSync}. */
    public static synchronized void receiveEquipped(List<Optional<RelicView>> equipped) {
        RelicNetworking.LoadoutSync l = loadout;
        loadout = new RelicNetworking.LoadoutSync(l.storage(), List.copyOf(equipped), l.hiddenMask(), l.capacity(), l.pending(),
                l.visibility(), l.conflict());
        version++;
    }

    public static synchronized void receiveVisual(int entityId, List<VisualEntry> entries, int conflict) {
        if (entries.isEmpty()) VISUALS.remove(entityId);
        else VISUALS.put(entityId, List.copyOf(entries));
        CONFLICTS.put(entityId, conflict);
    }

    public static synchronized com.respectcraft.relic.RelicVisibility.ConflictMode conflict(int entityId) {
        return com.respectcraft.relic.RelicVisibility.ConflictMode.byOrdinal(CONFLICTS.getOrDefault(entityId, 0));
    }

    /** O slot da entidade tem visual publicado (equipado e visivel)? Sem ele, o pulso vira faisca no jogador. */
    public static synchronized boolean shown(int entityId, int slot) {
        for (VisualEntry e : VISUALS.getOrDefault(entityId, List.of())) if (e.slot() == slot) return true;
        return false;
    }

    public static synchronized void pulse(int entityId, int slot, int kind) {
        PULSES.put(((long) entityId << 8) | (slot & 0xFF), new long[]{Util.getMillis(), kind});
        // Etapa 4.18.0: reliquia escondida (ou sem modelo) ainda da o retorno de combate — uma faisca no jogador
        if (!shown(entityId, slot) && HIDDEN_PULSES.size() < 64) HIDDEN_PULSES.add(new int[]{entityId, kind});
    }

    /** Pulsos de slots sem visual publicado desde a ultima chamada (o cliente desenha a faisca de retorno). */
    public static synchronized List<int[]> drainHiddenPulses() {
        if (HIDDEN_PULSES.isEmpty()) return List.of();
        List<int[]> out = List.copyOf(HIDDEN_PULSES);
        HIDDEN_PULSES.clear();
        return out;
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
        CONFLICTS.remove(entityId);
        PULSES.keySet().removeIf(k -> (k >> 8) == entityId);
    }

    public static synchronized void clear() {
        loadout = RelicNetworking.LoadoutSync.empty();
        received = false;
        version++;
        VISUALS.clear();
        CONFLICTS.clear();
        PULSES.clear();
        HIDDEN_PULSES.clear();
    }
}
