package com.respectcraft.relic.synergy;

import java.util.List;

/**
 * Uma sinergia de reliquias (Etapa 4.18.4): quando {@code when} vale sobre o conjunto EQUIPADO, os {@code effects} ficam
 * ativos. Dados puros (JSON em {@code data/<ns>/relic_synergy/<caminho>.json}, convertidos pelo adaptador do servidor).
 *
 * @param id      id estavel ({@code ns:caminho})
 * @param devOnly fixture de desenvolvimento: so enxerga membros {@code dev_only} e pode ser desligada pela config
 * @param when    condicao de ativacao
 * @param effects efeitos enquanto ativa
 */
public record SynergyDefinition(String id, boolean devOnly, SynergyCondition when, List<SynergyEffect> effects) {
    public SynergyDefinition {
        effects = List.copyOf(effects);
        if (when == null) when = SynergyCondition.TRUE;
    }

    /** Erro de configuracao; {@code null} = ok. */
    public String problem(SynergyLimits limits) {
        if (id == null || id.isBlank()) return "missing id";
        if (effects.isEmpty()) return "needs at least one effect";
        if (effects.size() > limits.maxEffects()) return "more than " + limits.maxEffects() + " effects";
        if (when.size() > limits.maxConditionNodes()) return "condition too complex (" + when.size() + " nodes, max " + limits.maxConditionNodes() + ")";
        if (when.depth() > limits.maxConditionDepth()) return "condition nested too deep (" + when.depth() + ", max " + limits.maxConditionDepth() + ")";
        String c = when.problem();
        if (c != null) return "when: " + c;
        for (int i = 0; i < effects.size(); i++) {
            String p = effects.get(i).problem(limits);
            if (p != null) return "effects[" + i + "]: " + p;
        }
        return null;
    }

    /** Chave do grupo de empilhamento de um efeito: o declarado, senao um grupo so deste efeito. */
    public String groupOf(int effect) {
        String g = effects.get(effect).group();
        return g.isEmpty() ? id + "#" + effect : g;
    }
}
