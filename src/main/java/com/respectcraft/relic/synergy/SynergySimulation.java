package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Simulacao deterministica sem cliente (Etapa 4.18.4): N jogadores sinteticos, T passos do servidor (cada passo = uma
 * janela de 10 ticks, o ritmo em que o adaptador reavalia), trocas de equipamento e de estado do mundo com
 * probabilidade fixa, catalogo sintetico de K sinergias. Mede custo do motor e do cache e confere as invariantes de
 * seguranca a cada resultado. NAO e teste multiplayer real: nao ha rede, mundo nem entidades; serve para achar valores
 * invalidos, nao-determinismo e custo por avaliacao.
 */
public final class SynergySimulation {
    /** Metricas de uma execucao. */
    public record Report(long seed, int players, int steps, int definitions, int rejected, long evaluations, long cacheHits,
                         long resultChanges, long activeTotal, int maxActive, double maxStat, double maxAdd,
                         double minMultiply, double maxMultiply, double nanosPerEvaluation, double nanosPerUncached,
                         List<String> failures) {
        public boolean ok() { return failures.isEmpty(); }

        public String describe() {
            return String.format(Locale.ROOT,
                    "seed=%d players=%d steps=%d synergies=%d (rejected %d) evaluations=%d cacheHits=%d (%.1f%%) resultChanges=%d "
                            + "avgActive=%.2f maxActive=%d maxStat=%.3f maxAdd=%.3f multiply=[%.3f, %.3f] ns/eval(cache)=%.0f ns/eval(raw)=%.0f failures=%d",
                    seed, players, steps, definitions, rejected, evaluations, cacheHits,
                    100.0 * cacheHits / Math.max(1, evaluations + cacheHits), resultChanges,
                    (double) activeTotal / Math.max(1, evaluations + cacheHits), maxActive, maxStat, maxAdd, minMultiply, maxMultiply,
                    nanosPerEvaluation, nanosPerUncached, failures.size());
        }
    }

    private SynergySimulation() {}

    /**
     * @param externals   quantas condicoes externas (vida, bioma...) o catalogo sintetico usa; 0 = catalogo estatico
     * @param equipChance chance por passo de um jogador trocar o equipamento
     * @param worldChance chance por passo de o estado do mundo (condicoes externas) mudar
     */
    public static Report run(long seed, int players, int steps, int definitions, int externals, double equipChance, double worldChance) {
        SynergyFuzz fuzz = new SynergyFuzz(seed, 16, externals);
        SynergyLimits limits = SynergyLimits.DEFAULT;
        SynergyCatalog catalog = fuzz.catalog(definitions, limits);
        SynergySnapshot[] loadout = new SynergySnapshot[players];
        SynergyCondition.Externals[] world = new SynergyCondition.Externals[players];
        SynergyCache[] cache = new SynergyCache[players];
        SynergyResult[] last = new SynergyResult[players];
        for (int p = 0; p < players; p++) {
            loadout[p] = fuzz.snapshot();
            world[p] = fuzz.externals();
            cache[p] = new SynergyCache();
            last[p] = SynergyResult.NONE;
        }
        List<String> failures = new ArrayList<>();
        long changes = 0, activeTotal = 0, nanos = 0;
        int maxActive = 0;
        double maxStat = 0, maxAdd = 0, minMul = 0, maxMul = 0;
        for (int step = 0; step < steps; step++) {
            for (int p = 0; p < players; p++) {
                if (fuzz.random().nextDouble() < equipChance) loadout[p] = fuzz.snapshot();
                if (fuzz.random().nextDouble() < worldChance) world[p] = fuzz.externals();
                long t0 = System.nanoTime();
                SynergyResult r = cache[p].get(catalog, loadout[p], world[p]);
                nanos += System.nanoTime() - t0;
                if (!r.equals(last[p])) changes++;
                last[p] = r;
                activeTotal += r.active().size();
                maxActive = Math.max(maxActive, r.active().size());
                for (var per : r.statBonus().values()) for (double v : per.values()) maxStat = Math.max(maxStat, Math.abs(v));
                for (SynergyResult.AttributeChange a : r.attributes()) {
                    if (a.operation() == SynergyEffect.Operation.ADD) maxAdd = Math.max(maxAdd, Math.abs(a.amount()));
                    else {
                        minMul = Math.min(minMul, a.amount());
                        maxMul = Math.max(maxMul, a.amount());
                    }
                }
                if (failures.size() < 20) {
                    String why = SynergyRulesCheck.invariant(catalog, loadout[p], r, limits);
                    if (why != null) failures.add("step " + step + " player " + p + ": " + why);
                }
            }
        }
        long evaluations = 0, hits = 0;
        for (SynergyCache c : cache) {
            evaluations += c.evaluations();
            hits += c.hits();
        }
        // custo sem cache (mesmo catalogo, snapshots novos), para comparar
        int raw = Math.max(1000, players * 50);
        List<SynergySnapshot> samples = new ArrayList<>(raw);
        for (int i = 0; i < raw; i++) samples.add(fuzz.snapshot());
        SynergyCondition.Externals ext = fuzz.externals();
        for (int i = 0; i < Math.min(raw, 2000); i++) SynergyEngine.evaluate(catalog, samples.get(i), ext); // aquecimento
        long t0 = System.nanoTime();
        for (SynergySnapshot s : samples) SynergyEngine.evaluate(catalog, s, ext);
        double rawNs = (double) (System.nanoTime() - t0) / raw;
        return new Report(seed, players, steps, catalog.size(), catalog.problems().size(), evaluations, hits, changes, activeTotal,
                maxActive, maxStat, maxAdd, minMul, maxMul, (double) nanos / Math.max(1, (long) players * steps), rawNs, failures);
    }

    public static void main(String[] args) {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 418_4L;
        int players = args.length > 1 ? Integer.parseInt(args[1]) : 100;
        int steps = args.length > 2 ? Integer.parseInt(args[2]) : 2000;
        int defs = args.length > 3 ? Integer.parseInt(args[3]) : 64;
        boolean ok = true;
        // {externals, equipChance, worldChance}
        for (double[] mix : new double[][]{{0, 0.01, 0.0}, {4, 0.01, 0.0}, {4, 0.01, 0.2}, {4, 0.2, 0.5}}) {
            Report r = run(seed, players, steps, defs, (int) mix[0], mix[1], mix[2]);
            System.out.println(String.format(Locale.ROOT, "externals=%d equip=%.2f world=%.2f ", (int) mix[0], mix[1], mix[2]) + r.describe());
            for (String f : r.failures()) System.out.println("FAIL " + f);
            ok &= r.ok();
        }
        if (!ok) System.exit(1);
    }
}
