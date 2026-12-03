package com.respectcraft.status;

import com.respectcraft.RespectCraft;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/**
 * Registro aberto dos provedores do painel Body & Status (Etapa 4.16.1). O Core registra os seus em
 * {@link CoreStatusProviders}; addons chamam {@link #register} no construtor do mod (nos dois lados, como os
 * Elements) para mostrar efeitos proprios. A ordem de registro so desempata linhas da mesma categoria.
 */
public final class StatusProviders {
    private static final Map<ResourceLocation, StatusProvider> REGISTRY = new LinkedHashMap<>();
    /** Provedores que ja falharam (o erro vai ao log uma vez; o painel continua com os outros). */
    private static final Set<ResourceLocation> FAILED = ConcurrentHashMap.newKeySet();

    static {
        CoreStatusProviders.registerAll();
    }

    private StatusProviders() {}

    public static synchronized void register(ResourceLocation id, StatusProvider provider) {
        if (REGISTRY.putIfAbsent(id, provider) != null) throw new IllegalStateException("Provedor de status duplicado: " + id);
    }

    public static synchronized Map<ResourceLocation, StatusProvider> all() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(REGISTRY));
    }

    /** Todas as linhas de status, ja com a precedencia de mitigacao aplicada ({@link StatusRules#resolve}). */
    public static List<StatusEntry> collect(StatusContext context) {
        List<StatusEntry> out = new ArrayList<>();
        for (var entry : all().entrySet()) {
            try {
                entry.getValue().collect(context, out);
            } catch (RuntimeException e) {
                if (FAILED.add(entry.getKey())) RespectCraft.LOGGER.error("Provedor de status {} falhou", entry.getKey(), e);
            }
        }
        return StatusRules.resolve(out);
    }

    public static void bootstrap() {}
}
