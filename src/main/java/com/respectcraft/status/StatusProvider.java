package com.respectcraft.status;

import java.util.List;

/**
 * Fonte de linhas do painel Body & Status (Etapa 4.16.1). Core e addons registram em {@link StatusProviders}. Um
 * provedor so traduz o estado de um sistema de gameplay existente para linhas; nunca recalcula regras por conta
 * propria (use as mesmas funcoes que o sistema usa).
 */
@FunctionalInterface
public interface StatusProvider {
    void collect(StatusContext context, List<StatusEntry> out);
}
