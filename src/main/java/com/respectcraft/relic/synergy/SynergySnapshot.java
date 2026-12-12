package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * O que as sinergias leem de um jogador num instante (Etapa 4.18.4): o conjunto EQUIPADO, os atributos da ficha e o
 * Element ativo. Imutavel e comparavel por valor (chave do cache). Membros sempre em ordem de slot: a avaliacao e
 * deterministica independentemente da ordem em que o adaptador os montou.
 *
 * <p>Estado do mundo (vida, bioma, combate, efeitos) NAO entra aqui: e consultado sob demanda pelas condicoes externas
 * ({@link SynergyCondition.External}), o que deixa o cache valido enquanto o equipamento e a ficha nao mudam.
 */
public record SynergySnapshot(List<SynergyMember> members, Map<String, Integer> attributes, String element) {
    public static final SynergySnapshot EMPTY = new SynergySnapshot(List.of(), Map.of(), "");

    public SynergySnapshot {
        List<SynergyMember> sorted = new ArrayList<>(members);
        sorted.sort(Comparator.comparingInt(SynergyMember::slot).thenComparing(SynergyMember::instance));
        members = List.copyOf(sorted);
        attributes = java.util.Collections.unmodifiableMap(new TreeMap<>(attributes));
        element = element == null ? "" : element;
    }

    public int attribute(String id, int fallback) { return attributes.getOrDefault(id, fallback); }

    /** So os membros de desenvolvimento (vista das sinergias {@code dev_only}). */
    public SynergySnapshot devView() {
        List<SynergyMember> dev = new ArrayList<>();
        for (SynergyMember m : members) if (m.devOnly()) dev.add(m);
        return dev.size() == members.size() ? this : new SynergySnapshot(dev, attributes, element);
    }
}
