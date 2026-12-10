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
    float lastYaw, lastPitch;
    boolean moving;
    /** Ultimo tick de jogo em que o jogador se moveu ou girou a camera (anti-AFK das fontes de XP; Etapa 4.18.1). */
    long lastActive = Long.MIN_VALUE;

    /**
     * XP ja dada por alvo (chave {@code slot|fonte|uuid}), memoria curta e LIMITADA para o {@code per_target_cap}: no
     * maximo {@link #TARGET_MEMORY} entradas (a mais antiga sai), cada uma vale uma hora de jogo. Transitoria: sair e
     * voltar zera so este teto (os tetos por minuto/hora ficam na copia).
     */
    public static final int TARGET_MEMORY = 64;
    final java.util.LinkedHashMap<String, long[]> targetXp = new java.util.LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, long[]> eldest) { return size() > TARGET_MEMORY; }
    };

    /** Valores fixados na ultima ativacao por slot (Etapa 4.18.1, inspecao pelo {@code /respectcraft relic snapshot}). */
    public record ActivationSnapshot(String ability, long at, java.util.List<Integer> attributes, Map<String, Double> stats) {}
    public final Map<Integer, ActivationSnapshot> snapshots = new HashMap<>();

    int targetAwarded(String key, long now) {
        long[] e = targetXp.get(key);
        if (e == null) return 0;
        if (now - e[1] >= com.respectcraft.relic.RelicProgression.HOUR || now < e[1]) {
            targetXp.remove(key);
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, e[0]);
    }

    void addTargetXp(String key, long now, int xp) {
        long[] e = targetXp.get(key);
        if (e == null || now - e[1] >= com.respectcraft.relic.RelicProgression.HOUR || now < e[1]) targetXp.put(key, new long[]{xp, now});
        else e[0] += xp;
    }

    public double get(String key, double fallback) { return values.getOrDefault(key, fallback); }
    public void put(String key, double value) { values.put(key, value); }
}
