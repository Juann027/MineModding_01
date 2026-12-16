package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Conjunto validado e imutavel de sinergias (Etapa 4.18.4). Trocado inteiro a cada recarga de dados: a {@link #version}
 * nova invalida todos os caches de jogador. Definicoes em ordem de id (avaliacao deterministica). Uma definicao
 * invalida e recusada INTEIRA com mensagem em {@link #problems()}; o resto carrega.
 *
 * <p>Regras entre definicoes: ids unicos; um grupo de empilhamento precisa ter UMA regra de empilhamento (a primeira
 * definicao em ordem de id fixa a regra; uma posterior que declara outra e recusada).
 */
public final class SynergyCatalog {
    private static final AtomicLong VERSIONS = new AtomicLong();

    public static final SynergyCatalog EMPTY = new SynergyCatalog(List.of(), List.of(), SynergyLimits.DEFAULT);

    private final List<SynergyDefinition> definitions;
    private final List<String> problems;
    private final SynergyLimits limits;
    private final long version;
    private final boolean anyDynamic;

    private SynergyCatalog(List<SynergyDefinition> definitions, List<String> problems, SynergyLimits limits) {
        this.definitions = List.copyOf(definitions);
        this.problems = List.copyOf(problems);
        this.limits = limits;
        this.version = VERSIONS.incrementAndGet();
        this.anyDynamic = definitions.stream().anyMatch(d -> d.when().dynamic());
    }

    /**
     * Valida e monta. {@code includeDev = false} deixa as fixtures {@code dev_only} de fora (config do servidor).
     * {@code knownAttributes}: ids de atributo da ficha aceitos em condicoes/escalas (vazio = nao conferir).
     */
    public static SynergyCatalog build(List<SynergyDefinition> candidates, SynergyLimits limits, boolean includeDev,
                                       Set<String> knownAttributes, List<String> parseProblems) {
        List<String> problems = new ArrayList<>(parseProblems);
        if (limits.problem() != null) {
            problems.add("limits: " + limits.problem() + " (using defaults)");
            limits = SynergyLimits.DEFAULT;
        }
        List<SynergyDefinition> sorted = new ArrayList<>(candidates);
        sorted.sort(Comparator.comparing(SynergyDefinition::id));
        List<SynergyDefinition> ok = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Map<String, StackingRule> groups = new HashMap<>();
        for (SynergyDefinition d : sorted) {
            if (d.devOnly() && !includeDev) continue;
            if (!ids.add(d.id())) {
                problems.add(d.id() + ": duplicate synergy id");
                continue;
            }
            if (ok.size() >= limits.maxDefinitions()) {
                problems.add(d.id() + ": more than " + limits.maxDefinitions() + " synergy definitions");
                continue;
            }
            String p = d.problem(limits);
            if (p == null) p = unknownAttribute(d, knownAttributes);
            if (p == null) p = groupConflict(d, groups);
            if (p != null) {
                problems.add(d.id() + ": " + p);
                continue;
            }
            for (int i = 0; i < d.effects().size(); i++) groups.putIfAbsent(d.groupOf(i), d.effects().get(i).stacking());
            ok.add(d);
        }
        return new SynergyCatalog(ok, problems, limits);
    }

    private static String groupConflict(SynergyDefinition d, Map<String, StackingRule> groups) {
        for (int i = 0; i < d.effects().size(); i++) {
            StackingRule existing = groups.get(d.groupOf(i));
            if (existing != null && !existing.equals(d.effects().get(i).stacking())) {
                return "effects[" + i + "]: group '" + d.groupOf(i) + "' already declared with another stacking rule";
            }
        }
        return null;
    }

    private static String unknownAttribute(SynergyDefinition d, Set<String> known) {
        if (known.isEmpty()) return null;
        for (SynergyEffect e : d.effects()) {
            for (AttributeScale s : e.scaling()) if (!known.contains(s.attribute())) return "scaling: unknown attribute " + s.attribute();
        }
        return checkAttributes(d.when(), known);
    }

    private static String checkAttributes(SynergyCondition c, Set<String> known) {
        return switch (c) {
            case SynergyCondition.Attribute a -> known.contains(a.attribute()) ? null : "attribute: unknown attribute " + a.attribute();
            case SynergyCondition.All a -> first(a.children(), known);
            case SynergyCondition.Any a -> first(a.children(), known);
            case SynergyCondition.Not n -> checkAttributes(n.condition(), known);
            default -> null;
        };
    }

    private static String first(List<SynergyCondition> list, Set<String> known) {
        for (SynergyCondition c : list) {
            String p = checkAttributes(c, known);
            if (p != null) return p;
        }
        return null;
    }

    public List<SynergyDefinition> definitions() { return definitions; }
    public List<String> problems() { return problems; }
    public SynergyLimits limits() { return limits; }
    public long version() { return version; }
    public boolean anyDynamic() { return anyDynamic; }
    public int size() { return definitions.size(); }

    public SynergyDefinition get(String id) {
        for (SynergyDefinition d : definitions) if (d.id().equals(id)) return d;
        return null;
    }
}
