package com.respectcraft.finisher;

import com.respectcraft.RespectCraft;
import com.respectcraft.scaling.ScalingSnapshot;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * Propriedades de gameplay proprias de finalizacoes (Etapa 4.16.2). A escala da finalizacao fica em
 * {@code ScalingRegistry} (dono {@code FINISHER}, id da finalizacao) e e fixada quando a cena comeca
 * ({@code EvaluationPolicy.ON_ACTIVATION}, snapshot da sessao em {@code FinisherTestMechanic}); o gancho daqui roda
 * so depois de uma execucao {@code SUCCESS} confirmada (nunca em {@code FAILED}/{@code CANCELLED}), no servidor.
 */
public final class FinisherScalingHooks {
    /** O que a finalizacao faz depois da execucao confirmada, com os valores fixados no inicio da cena. */
    @FunctionalInterface
    public interface ExecutedHook {
        void onExecuted(LivingEntity attacker, LivingEntity target, ScalingSnapshot scaling);
    }

    private static final Map<ResourceLocation, ExecutedHook> HOOKS = new LinkedHashMap<>();

    private FinisherScalingHooks() {}

    public static synchronized void register(ResourceLocation finisherId, ExecutedHook hook) {
        if (HOOKS.putIfAbsent(finisherId, hook) != null) throw new IllegalStateException("Gancho de finalizacao duplicado: " + finisherId);
    }

    /** Chamado por {@code FinisherTestMechanic.complete} so com morte confirmada. Excecao vira log (a cena ja acabou). */
    public static void fireExecuted(FinisherDef finisher, LivingEntity attacker, LivingEntity target, ScalingSnapshot scaling) {
        ExecutedHook hook;
        synchronized (FinisherScalingHooks.class) {
            hook = HOOKS.get(finisher.id());
        }
        if (hook == null) return;
        try {
            hook.onExecuted(attacker, target, scaling == null ? ScalingSnapshot.NONE : scaling);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.error("Gancho pos-execucao de {} falhou", finisher.id(), e);
        }
    }
}
