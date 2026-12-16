package com.respectcraft.relic.synergy;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * O que as sinergias ativas produzem para um jogador (Etapa 4.18.4). Imutavel e comparavel por valor: o servidor so
 * recoloca modificadores e sincroniza quando o resultado MUDA.
 *
 * @param active     ids das sinergias ativas, em ordem
 * @param statBonus  slot -> stat -> fracao da camada de sinergia (ja empilhada e limitada)
 * @param attributes modificadores de atributo do jogador, um por (atributo, operacao), ja limitados
 * @param flags      marcas ativas
 * @param dynamic    a avaliacao consultou o mundo (condicao externa): pode mudar sem mudar o equipamento
 */
public record SynergyResult(List<String> active, Map<Integer, Map<String, Double>> statBonus, List<AttributeChange> attributes,
                            Set<String> flags, boolean dynamic) {
    public static final SynergyResult NONE = new SynergyResult(List.of(), Map.of(), List.of(), Set.of(), false);

    /** Um modificador de atributo resultante, com as sinergias que contribuiram (atribuicao de fonte). */
    public record AttributeChange(String attribute, SynergyEffect.Operation operation, double amount, List<String> sources) {
        public AttributeChange { sources = List.copyOf(sources); }
    }

    public SynergyResult {
        active = List.copyOf(active);
        attributes = List.copyOf(attributes);
        flags = Set.copyOf(flags);
    }

    public double statBonus(int slot, String stat) {
        Map<String, Double> m = statBonus.get(slot);
        if (m == null) return 0;
        Double v = m.get(stat);
        return v == null ? 0 : v;
    }

    public boolean isActive(String id) { return active.contains(id); }

    public boolean hasFlag(String flag) { return flags.contains(flag); }
}
