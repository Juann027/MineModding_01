package com.respectcraft.relic;

import java.util.HashMap;
import java.util.Map;

/**
 * Estado TRANSITORIO das reliquias de um jogador (Etapa 4.14), attachment sem serializador: contadores de combo,
 * protecoes de queda, ultima posicao. Some no logout/morte. O estado persistente (recargas, cargas, energia) fica na
 * copia ({@link RelicInstance#state}).
 */
public final class RelicRuntime {
    /** Valores numericos por chave ({@code <relic>/<habilidade>/<nome>}). */
    public final Map<String, Double> values = new HashMap<>();
    /** Alvo atual de habilidades de combo (id da entidade). */
    public final Map<String, java.util.UUID> targets = new HashMap<>();
    double lastX, lastY, lastZ;
    boolean moving;

    public double get(String key, double fallback) { return values.getOrDefault(key, fallback); }
    public void put(String key, double value) { values.put(key, value); }
}
