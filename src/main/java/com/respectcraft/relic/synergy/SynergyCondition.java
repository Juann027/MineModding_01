package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Condicao de ativacao de uma sinergia (Etapa 4.18.4). Pura e sem efeitos colaterais: le so o {@link SynergySnapshot}
 * (conjunto equipado, atributos, Element) e, nas folhas {@link External}, uma consulta do servidor (vida, bioma, combate,
 * efeitos...: as condicoes de reliquia que ja existem). Nao existe condicao que leia o RESULTADO de outra sinergia:
 * sinergias nunca dependem umas das outras, entao ciclos e recursao sao impossiveis por construcao.
 *
 * <p>Composicao: {@link All} (E), {@link Any} (OU), {@link Not}. Limites de tamanho/profundidade em
 * {@link SynergyLimits}; o catalogo recusa definicoes maiores (sem linguagem de script).
 */
public sealed interface SynergyCondition {
    /** Avalia; {@code external} responde as folhas externas (memorizadas por avaliacao). */
    boolean test(SynergySnapshot s, Externals external);

    /** Le estado do mundo (precisa reavaliar sem mudanca de equipamento)? */
    boolean dynamic();

    /** Nos na arvore (limite de complexidade). */
    int size();

    /** Profundidade da arvore. */
    int depth();

    /** Erro de configuracao; {@code null} = ok. */
    default String problem() { return null; }

    /** Resolve folhas externas pelo indice (dado pelo adaptador). */
    @FunctionalInterface
    interface Externals {
        boolean test(int index);

        Externals NONE = i -> false;
    }

    /** Verdadeira (lista {@code when} vazia). */
    record True() implements SynergyCondition {
        public boolean test(SynergySnapshot s, Externals e) { return true; }
        public boolean dynamic() { return false; }
        public int size() { return 1; }
        public int depth() { return 1; }
    }

    SynergyCondition TRUE = new True();

    /** Todas valem. As estaticas sao testadas antes ({@link #ordered}): o mundo so e consultado se o equipamento ja bate. */
    record All(List<SynergyCondition> children) implements SynergyCondition {
        public All { children = ordered(children); }
        public boolean test(SynergySnapshot s, Externals e) {
            for (SynergyCondition c : children) if (!c.test(s, e)) return false;
            return true;
        }
        public boolean dynamic() { return children.stream().anyMatch(SynergyCondition::dynamic); }
        public int size() { return 1 + children.stream().mapToInt(SynergyCondition::size).sum(); }
        public int depth() { return 1 + children.stream().mapToInt(SynergyCondition::depth).max().orElse(0); }
        public String problem() { return children.isEmpty() ? "all: needs at least one condition" : firstProblem(children); }
    }

    /** Alguma vale (estaticas antes). */
    record Any(List<SynergyCondition> children) implements SynergyCondition {
        public Any { children = ordered(children); }
        public boolean test(SynergySnapshot s, Externals e) {
            for (SynergyCondition c : children) if (c.test(s, e)) return true;
            return false;
        }
        public boolean dynamic() { return children.stream().anyMatch(SynergyCondition::dynamic); }
        public int size() { return 1 + children.stream().mapToInt(SynergyCondition::size).sum(); }
        public int depth() { return 1 + children.stream().mapToInt(SynergyCondition::depth).max().orElse(0); }
        public String problem() { return children.isEmpty() ? "any: needs at least one condition" : firstProblem(children); }
    }

    record Not(SynergyCondition condition) implements SynergyCondition {
        public boolean test(SynergySnapshot s, Externals e) { return !condition.test(s, e); }
        public boolean dynamic() { return condition.dynamic(); }
        public int size() { return 1 + condition.size(); }
        public int depth() { return 1 + condition.depth(); }
        public String problem() { return condition.problem(); }
    }

    /** Quantos membros equipados batem o seletor ({@code max < 0} = sem teto). Duplicatas contam separadas. */
    record Count(MemberSelector selector, int min, int max) implements SynergyCondition {
        public boolean test(SynergySnapshot s, Externals e) {
            int n = selector.count(s.members());
            return n >= min && (max < 0 || n <= max);
        }
        public boolean dynamic() { return false; }
        public int size() { return 1; }
        public int depth() { return 1; }
        public String problem() {
            if (min < 0 || (max >= 0 && max < min)) return "equipped: need 0 <= min <= max";
            return selector.problem();
        }
    }

    /** Quantas definicoes DIFERENTES batem o seletor (conjuntos/colecoes: copias repetidas contam uma vez). */
    record Distinct(MemberSelector selector, int min) implements SynergyCondition {
        public boolean test(SynergySnapshot s, Externals e) {
            Set<String> ids = new HashSet<>();
            for (SynergyMember m : s.members()) if (selector.matches(m)) ids.add(m.relic());
            return ids.size() >= min;
        }
        public boolean dynamic() { return false; }
        public int size() { return 1; }
        public int depth() { return 1; }
        public String problem() { return min < 1 ? "distinct: min must be >= 1" : selector.problem(); }
    }

    /**
     * Relacao primaria x secundaria: existe um membro PRIMARIO que bate {@code primary} e um membro SECUNDARIO (outra
     * copia) que bate {@code secondary}.
     */
    record Pair(MemberSelector primary, MemberSelector secondary) implements SynergyCondition {
        public boolean test(SynergySnapshot s, Externals e) {
            for (SynergyMember p : s.members()) {
                if (p.role() != SlotRole.PRIMARY || !primary.matches(p)) continue;
                for (SynergyMember q : s.members()) {
                    if (q.role() == SlotRole.SECONDARY && !q.instance().equals(p.instance()) && secondary.matches(q)) return true;
                }
            }
            return false;
        }
        public boolean dynamic() { return false; }
        public int size() { return 1; }
        public int depth() { return 1; }
        public String problem() {
            String p = primary.problem();
            return p != null ? p : secondary.problem();
        }
    }

    /** Atributo da ficha em {@code [min, max]} (construcoes dependentes de atributo). */
    record Attribute(String attribute, int min, int max) implements SynergyCondition {
        public boolean test(SynergySnapshot s, Externals e) {
            int v = s.attribute(attribute, Integer.MIN_VALUE);
            return v != Integer.MIN_VALUE && v >= min && v <= max;
        }
        public boolean dynamic() { return false; }
        public int size() { return 1; }
        public int depth() { return 1; }
        public String problem() { return min > max ? "attribute: min above max" : null; }
    }

    /** Element ativo do portador e um destes (ids completos). */
    record Element(List<String> elements) implements SynergyCondition {
        public Element { elements = List.copyOf(elements); }
        public boolean test(SynergySnapshot s, Externals e) { return elements.contains(s.element()); }
        public boolean dynamic() { return false; }
        public int size() { return 1; }
        public int depth() { return 1; }
        public String problem() { return elements.isEmpty() ? "element: needs at least one element id" : null; }
    }

    /**
     * Folha consultada no servidor pelo indice (vida, bioma, combate, efeitos ativos... as condicoes de reliquia
     * existentes). Sempre dinamica.
     *
     * @param index   indice na tabela do catalogo
     * @param label   texto para diagnostico
     */
    record External(int index, String label) implements SynergyCondition {
        public boolean test(SynergySnapshot s, Externals e) { return e.test(index); }
        public boolean dynamic() { return true; }
        public int size() { return 1; }
        public int depth() { return 1; }
        public String problem() { return index < 0 ? "external condition without index" : null; }
    }

    /** Ordem estavel: estaticas antes das dinamicas (o resultado logico nao muda; so evita consultas ao mundo). */
    static List<SynergyCondition> ordered(List<SynergyCondition> in) {
        List<SynergyCondition> out = new ArrayList<>(in.size());
        for (SynergyCondition c : in) if (!c.dynamic()) out.add(c);
        for (SynergyCondition c : in) if (c.dynamic()) out.add(c);
        return List.copyOf(out);
    }

    static String firstProblem(List<SynergyCondition> list) {
        for (SynergyCondition c : list) {
            String p = c.problem();
            if (p != null) return p;
        }
        return null;
    }

    static SynergyCondition all(List<SynergyCondition> list) {
        if (list.isEmpty()) return TRUE;
        return list.size() == 1 ? list.get(0) : new All(list);
    }
}
