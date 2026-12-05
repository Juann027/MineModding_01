package com.respectcraft.network;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Cache local (so exibicao) dos cooldowns de habilidades ativas sincronizados pelo servidor (Etapa 4.16).
 * Usa relogio local desde o ultimo pacote (sem precisar de tick); limpo no logout.
 */
public final class ActiveSkillClientCache {
    private static Map<ResourceLocation, Integer> cooldownTicks = Map.of();
    private static long receivedAtMs;

    private ActiveSkillClientCache() {}

    static void receive(Map<ResourceLocation, Integer> remainingTicks) {
        cooldownTicks = remainingTicks == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(remainingTicks));
        receivedAtMs = System.currentTimeMillis();
    }

    /** Ticks restantes estimados de cooldown (0 = pronta). */
    public static int remainingTicks(ResourceLocation activeSkillId) {
        if (activeSkillId == null) return 0;
        Integer base = cooldownTicks.get(activeSkillId);
        if (base == null || base <= 0) return 0;
        int elapsedTicks = (int) ((System.currentTimeMillis() - receivedAtMs) / 50L);
        return Math.max(0, base - elapsedTicks);
    }

    /** Segundos restantes arredondados para cima (0 = pronta). */
    public static int remainingSeconds(ResourceLocation activeSkillId) {
        int ticks = remainingTicks(activeSkillId);
        return ticks <= 0 ? 0 : (ticks + 19) / 20;
    }

    public static void clear() {
        cooldownTicks = Map.of();
        receivedAtMs = 0L;
    }
}
