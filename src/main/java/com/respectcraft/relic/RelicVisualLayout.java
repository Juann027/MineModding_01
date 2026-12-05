package com.respectcraft.relic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolucao pura de conflitos de ancora (Etapa 4.14): varios elementos de reliquias equipadas pedindo o mesmo lugar do
 * corpo. Prioridade = slot (primarios 0..2 antes dos secundarios 3..7; Etapa 4.18.0) e depois a ordem dos elementos; o
 * resultado sai na MESMA ordem da entrada. O dono escolhe o modo ({@link RelicVisibility.ConflictMode}): cada definicao
 * decide, ou todos deslocam/escondem/usam o alternativo. Ancoras livres (flutuar/orbitar) nunca conflitam: cada
 * ocupante recebe um indice para se espalhar. So afeta o desenho; a jogabilidade nunca muda por conflito.
 */
public final class RelicVisualLayout {
    private RelicVisualLayout() {}

    /** Pedido de um elemento. */
    public record Request(int slot, int element, RelicAnchor anchor, String socket, RelicAnchor fallback,
                          RelicVisualDef.Conflict conflict) {}

    /** Lugar final: ancora usado, indice de empilhamento (0 = sozinho) e se e desenhado. */
    public record Placement(Request request, RelicAnchor anchor, int stackIndex, boolean visible) {}

    public static List<Placement> resolve(List<Request> requests) { return resolve(requests, RelicVisibility.ConflictMode.PER_RELIC); }

    public static List<Placement> resolve(List<Request> requests, RelicVisibility.ConflictMode mode) {
        Map<String, Integer> used = new HashMap<>();
        Integer[] order = new Integer[requests.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        // estavel: mesmo slot mantem a ordem dos elementos
        java.util.Arrays.sort(order, (a, b) -> Integer.compare(requests.get(a).slot(), requests.get(b).slot()));
        Placement[] placed = new Placement[requests.size()];
        for (int idx : order) {
            Request r = requests.get(idx);
            List<Placement> out = new ArrayList<>(1);
            place(r, mode.apply(r.conflict()), used, out);
            placed[idx] = out.get(0);
        }
        return List.of(placed);
    }

    private static void place(Request r, RelicVisualDef.Conflict conflict, Map<String, Integer> used, List<Placement> out) {
        String key = key(r.anchor(), r.socket());
        int taken = used.getOrDefault(key, 0);
        if (r.anchor().free() || taken == 0) {
            used.put(key, taken + 1);
            out.add(new Placement(r, r.anchor(), taken, true));
            return;
        }
        switch (conflict) {
            case HIDE -> out.add(new Placement(r, r.anchor(), taken, false));
            case FALLBACK -> {
                if (r.fallback() != null && used.getOrDefault(key(r.fallback(), r.socket()), 0) == 0) {
                    used.put(key(r.fallback(), r.socket()), 1);
                    out.add(new Placement(r, r.fallback(), 0, true));
                } else {
                    used.put(key, taken + 1);
                    out.add(new Placement(r, r.anchor(), taken, true));
                }
            }
            case SHIFT -> {
                used.put(key, taken + 1);
                out.add(new Placement(r, r.anchor(), taken, true));
            }
        }
    }

    private static String key(RelicAnchor anchor, String socket) {
        return anchor == RelicAnchor.SOCKET ? "socket:" + socket : anchor.name();
    }
}
