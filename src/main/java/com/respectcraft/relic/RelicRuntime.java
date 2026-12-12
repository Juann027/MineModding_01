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
    // o teto por alvo saiu daqui na Etapa 4.18.1.1: RelicTargetMemory (gravado no jogador, chave pela copia)

    /** Valores fixados na ultima ativacao por slot (Etapa 4.18.1, inspecao pelo {@code /respectcraft relic snapshot}). */
    public record ActivationSnapshot(String ability, long at, java.util.List<Integer> attributes, Map<String, Double> stats) {}
    public final Map<Integer, ActivationSnapshot> snapshots = new HashMap<>();

    /** Etapa 4.18.4: cache das sinergias deste jogador (transitorio; some na morte/logout) e o ultimo resultado APLICADO. */
    public final com.respectcraft.relic.synergy.SynergyCache synergy = new com.respectcraft.relic.synergy.SynergyCache();
    public com.respectcraft.relic.synergy.SynergyResult synergyApplied = com.respectcraft.relic.synergy.SynergyResult.NONE;
    /**
     * Camada de stats de sinergia que o dono JA recebeu (marcada so quando um pacote sai) e o tick do ultimo envio causado
     * por mudanca dinamica (limite de ritmo: condicoes de mundo que oscilam nao mandam um pacote a cada 10 ticks).
     */
    public Map<Integer, Map<String, Double>> synergySynced = Map.of();
    public long synergySyncTick = Long.MIN_VALUE;

    public double get(String key, double fallback) { return values.getOrDefault(key, fallback); }
    public void put(String key, double value) { values.put(key, value); }
}
