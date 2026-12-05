package com.respectcraft.relic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolucao pura de conflitos de ancora (Etapa 4.14): varios elementos de reliquias equipadas pedindo o mesmo lugar do
 * corpo. Ordem = slot (0, 1, 2) e depois a ordem dos elementos. Ancoras livres (flutuar/orbitar) nunca conflitam: cada
 * ocupante recebe um indice para se espalhar. So afeta o desenho; a jogabilidade nunca muda por conflito.
 */
public final class RelicVisualLayout {
    private RelicVisualLayout() {}

    /** Pedido de um elemento. */
    public record Request(int slot, int element, RelicAnchor anchor, String socket, RelicAnchor fallback,
                          RelicVisualDef.Conflict conflict) {}

    /** Lugar final: ancora usado, indice de empilhamento (0 = sozinho) e se e desenhado. */
    public record Placement(Request request, RelicAnchor anchor, int stackIndex, boolean visible) {}

    public static List<Placement> resolve(List<Request> requests) {
        Map<String, Integer> used = new HashMap<>();
        List<Placement> out = new ArrayList<>(requests.size());
        for (Request r : requests) {
            String key = key(r.anchor(), r.socket());
            int taken = used.getOrDefault(key, 0);
            if (r.anchor().free() || taken == 0) {
                used.put(key, taken + 1);
                out.add(new Placement(r, r.anchor(), taken, true));
                continue;
            }
            switch (r.conflict()) {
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
        return out;
    }

    private static String key(RelicAnchor anchor, String socket) {
        return anchor == RelicAnchor.SOCKET ? "socket:" + socket : anchor.name();
    }
}
