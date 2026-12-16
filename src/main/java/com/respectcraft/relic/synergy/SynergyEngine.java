package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Avaliador das sinergias (Etapa 4.18.4). Puro, sem estado e deterministico:
 * <ol>
 *   <li>cada definicao (ordem de id) testa {@code when} sobre o conjunto equipado (fixtures {@code dev_only} so veem
 *       membros de desenvolvimento); sem nenhum membro na vista, nada ativa;</li>
 *   <li>cada efeito de uma sinergia ativa vira uma contribuicao num balde (alvo + grupo);</li>
 *   <li>cada balde e combinado pela regra de empilhamento do grupo ({@link StackingRule});</li>
 *   <li>os baldes do mesmo alvo sao somados e limitados de novo ({@link SynergyLimits}).</li>
 * </ol>
 * Uma passada so: condicoes leem o snapshot, nunca o resultado, entao nao ha recursao nem ponto fixo a buscar. Folhas
 * externas sao memorizadas por avaliacao (cada consulta ao mundo acontece no maximo uma vez).
 */
public final class SynergyEngine {
    private SynergyEngine() {}

    public static SynergyResult evaluate(SynergyCatalog catalog, SynergySnapshot snapshot, SynergyCondition.Externals externals) {
        if (catalog.size() == 0 || snapshot.members().isEmpty()) return SynergyResult.NONE;
        Memo memo = new Memo(externals);
        SynergySnapshot dev = null;
        List<String> active = new ArrayList<>();
        Map<String, Bucket> buckets = new TreeMap<>();
        Set<String> flags = new TreeSet<>();
        for (SynergyDefinition d : catalog.definitions()) {
            SynergySnapshot view = snapshot;
            if (d.devOnly()) {
                if (dev == null) dev = snapshot.devView();
                view = dev;
            }
            if (view.members().isEmpty() || !d.when().test(view, memo)) continue;
            active.add(d.id());
            for (int i = 0; i < d.effects().size(); i++) {
                SynergyEffect e = d.effects().get(i);
                if (e.kind() == SynergyEffect.Kind.FLAG) {
                    flags.add(e.key());
                    continue;
                }
                double v = e.value(view);
                if (!Double.isFinite(v)) continue;
                String group = d.groupOf(i);
                if (e.kind() == SynergyEffect.Kind.STAT) {
                    v = Math.max(0, v); // a camada de sinergia so melhora um stat (escala negativa nao vira penalidade)
                    for (SynergyMember m : e.target().select(view.members())) {
                        bucket(buckets, "s|" + slotKey(m.slot()) + "|" + e.key() + "|" + group, e, d.id()).values.add(v);
                    }
                } else {
                    bucket(buckets, "a|" + e.key() + "|" + e.operation().id() + "|" + group, e, d.id()).values.add(v);
                }
            }
        }
        if (active.isEmpty()) return memo.consulted ? new SynergyResult(List.of(), Map.of(), List.of(), Set.of(), true) : SynergyResult.NONE;
        SynergyLimits limits = catalog.limits();
        Map<Integer, Map<String, Double>> stats = new TreeMap<>();
        Map<String, double[]> attrTotals = new TreeMap<>();
        Map<String, Set<String>> attrSources = new HashMap<>();
        for (Bucket b : buckets.values()) {
            double combined = b.rule.combine(b.values);
            if (b.effect.kind() == SynergyEffect.Kind.STAT) {
                stats.computeIfAbsent(b.slot, k -> new TreeMap<>()).merge(b.effect.key(), combined, Double::sum);
            } else {
                String key = b.effect.key() + "|" + b.effect.operation().id();
                attrTotals.computeIfAbsent(key, k -> new double[1])[0] += combined;
                attrSources.computeIfAbsent(key, k -> new TreeSet<>()).addAll(b.sources);
            }
        }
        Map<Integer, Map<String, Double>> statOut = new TreeMap<>();
        for (Map.Entry<Integer, Map<String, Double>> e : stats.entrySet()) {
            Map<String, Double> per = new TreeMap<>();
            for (Map.Entry<String, Double> s : e.getValue().entrySet()) {
                double v = limits.clampStat(s.getValue());
                if (v != 0) per.put(s.getKey(), v);
            }
            if (!per.isEmpty()) statOut.put(e.getKey(), java.util.Collections.unmodifiableMap(per));
        }
        // tetos por ATRIBUTO (revisao de QA): add no teto do atributo; multiply_base e multiply_total presos juntos, para
        // que o fator combinado (1+b)*(1+t) fique entre 10% e 1+teto do atributo (antes cada operacao tinha o proprio teto)
        Map<String, Double> clamped = new TreeMap<>();
        Set<String> attributes = new TreeSet<>();
        for (String key : attrTotals.keySet()) attributes.add(key.substring(0, key.lastIndexOf('|')));
        for (String attr : attributes) {
            double[] add = attrTotals.get(attr + "|" + SynergyEffect.Operation.ADD.id());
            if (add != null) clamped.put(attr + "|" + SynergyEffect.Operation.ADD.id(), limits.clampAdd(attr, add[0]));
            double[] mb = attrTotals.get(attr + "|" + SynergyEffect.Operation.MULTIPLY_BASE.id());
            double[] mt = attrTotals.get(attr + "|" + SynergyEffect.Operation.MULTIPLY_TOTAL.id());
            if (mb == null && mt == null) continue;
            double[] bt = limits.clampMultipliers(attr, mb == null ? 0 : mb[0], mt == null ? 0 : mt[0]);
            if (mb != null) clamped.put(attr + "|" + SynergyEffect.Operation.MULTIPLY_BASE.id(), bt[0]);
            if (mt != null) clamped.put(attr + "|" + SynergyEffect.Operation.MULTIPLY_TOTAL.id(), bt[1]);
        }
        List<SynergyResult.AttributeChange> attrs = new ArrayList<>();
        for (Map.Entry<String, Double> e : clamped.entrySet()) {
            int bar = e.getKey().lastIndexOf('|');
            SynergyEffect.Operation op = SynergyEffect.Operation.byId(e.getKey().substring(bar + 1));
            double v = e.getValue();
            if (v != 0) attrs.add(new SynergyResult.AttributeChange(e.getKey().substring(0, bar), op, v, new ArrayList<>(attrSources.get(e.getKey()))));
        }
        return new SynergyResult(active, java.util.Collections.unmodifiableMap(statOut), attrs, flags, memo.consulted);
    }

    private static String slotKey(int slot) { return String.format("%03d", slot); }

    private static Bucket bucket(Map<String, Bucket> buckets, String key, SynergyEffect effect, String source) {
        Bucket b = buckets.computeIfAbsent(key, k -> new Bucket(effect, key.startsWith("s|") ? Integer.parseInt(key.substring(2, 5)) : -1));
        b.sources.add(source);
        return b;
    }

    private static final class Bucket {
        final SynergyEffect effect;
        final StackingRule rule;
        final int slot;
        final List<Double> values = new ArrayList<>(2);
        final Set<String> sources = new LinkedHashSet<>();

        Bucket(SynergyEffect effect, int slot) {
            this.effect = effect;
            this.rule = effect.stacking();
            this.slot = slot;
        }
    }

    /** Memoriza as folhas externas (uma consulta ao mundo por indice por avaliacao) e registra se houve consulta. */
    private static final class Memo implements SynergyCondition.Externals {
        private final SynergyCondition.Externals inner;
        private final Map<Integer, Boolean> seen = new HashMap<>();
        boolean consulted;

        Memo(SynergyCondition.Externals inner) { this.inner = inner == null ? SynergyCondition.Externals.NONE : inner; }

        @Override
        public boolean test(int index) {
            consulted = true;
            Boolean v = seen.get(index);
            if (v == null) {
                boolean r;
                try {
                    r = inner.test(index);
                } catch (RuntimeException ex) {
                    r = false; // consulta quebrada = falsa (nunca derruba a avaliacao)
                }
                seen.put(index, r);
                return r;
            }
            return v;
        }
    }
}
