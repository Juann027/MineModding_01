package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Testes automatizados das regras puras de sinergia (Etapa 4.18.4). Sem Minecraft: rodam com {@code javac}/{@code java}
 * no CI ({@code tools/relic_synergy/run.sh}) e tambem dentro de {@code /respectcraft selftest} no servidor dedicado.
 * {@link #run()} devolve a lista de falhas (vazia = ok). Ids {@code test:*}: nenhum e conteudo de jogo.
 */
public final class SynergyRulesCheck {
    private final List<String> failures = new ArrayList<>();
    private int checks;

    private SynergyRulesCheck() {}

    /** Resultado: falhas (vazia = ok) e quantas verificacoes rodaram. */
    public record Report(List<String> failures, int checks) {
        public boolean ok() { return failures.isEmpty(); }
    }

    public static Report run() { return run(20260412L, 400); }

    public static Report run(long seed, int rounds) {
        SynergyRulesCheck c = new SynergyRulesCheck();
        c.activation();
        c.composition();
        c.externals();
        c.stacking();
        c.limits();
        c.validation();
        c.lifecycle();
        c.isolation();
        c.properties(seed, rounds);
        return new Report(List.copyOf(c.failures), c.checks);
    }

    public static void main(String[] args) {
        Report r = run(args.length > 0 ? Long.parseLong(args[0]) : 20260412L, args.length > 1 ? Integer.parseInt(args[1]) : 400);
        for (String f : r.failures()) System.out.println("FAIL " + f);
        System.out.println("synergy rules: " + r.checks() + " checks, " + r.failures().size() + " failures");
        if (!r.ok()) System.exit(1);
    }

    // ---------------------------------------------------------------- ferramentas

    private void check(boolean ok, String what) {
        checks++;
        if (!ok) failures.add(what);
    }

    private void near(double actual, double expected, String what) {
        check(Math.abs(actual - expected) < 1e-9, what + " (expected " + expected + ", got " + actual + ")");
    }

    static SynergyMember m(int slot, String relic, String inst, String cls, Set<String> tags, int rarity, int level, int stage, boolean dev) {
        return new SynergyMember(slot, slot < 2 ? SlotRole.PRIMARY : SlotRole.SECONDARY, relic, inst, cls, tags, rarity, level, stage, Set.of(), dev);
    }

    static SynergyMember m(int slot, String relic, String inst, Set<String> tags) { return m(slot, relic, inst, "offense", tags, 1, 1, 0, false); }

    static SynergySnapshot snap(List<SynergyMember> ms) { return new SynergySnapshot(ms, Map.of("strength", 3, "intelligence", 3), ""); }

    static SynergySnapshot snap(List<SynergyMember> ms, Map<String, Integer> attrs, String element) { return new SynergySnapshot(ms, attrs, element); }

    static SynergyEffect stat(MemberSelector target, String stat, double v) {
        return new SynergyEffect(SynergyEffect.Kind.STAT, target, stat, null, v, List.of(), "", null);
    }

    static SynergyEffect attr(String attribute, SynergyEffect.Operation op, double v, String group, StackingRule rule) {
        return new SynergyEffect(SynergyEffect.Kind.ATTRIBUTE, null, attribute, op, v, List.of(), group, rule);
    }

    static SynergyEffect flag(String f) { return new SynergyEffect(SynergyEffect.Kind.FLAG, null, f, null, 0, List.of(), "", null); }

    static SynergyDefinition def(String id, SynergyCondition when, SynergyEffect... effects) { return new SynergyDefinition(id, false, when, List.of(effects)); }

    static SynergyCatalog cat(SynergyDefinition... defs) { return SynergyCatalog.build(List.of(defs), SynergyLimits.DEFAULT, true, Set.of(), List.of()); }

    static SynergyResult eval(SynergyCatalog c, SynergySnapshot s) { return SynergyEngine.evaluate(c, s, SynergyCondition.Externals.NONE); }

    static final String ARMOR = "minecraft:generic.armor";

    // ---------------------------------------------------------------- ativacao basica

    private void activation() {
        SynergyMember sword = m(0, "test:sword", "a", Set.of("fire"));
        SynergyMember ring = m(2, "test:ring", "b", Set.of("fire"));
        SynergyMember ringPrimary = m(1, "test:ring", "c", Set.of("fire"));
        SynergyMember swordSecondary = m(3, "test:sword", "d", Set.of("fire"));

        // primaria x secundaria
        SynergyCatalog pair = cat(def("test:pair", new SynergyCondition.Pair(MemberSelector.relic("test:sword"), MemberSelector.relic("test:ring")),
                stat(MemberSelector.relic("test:sword").in(SlotRole.PRIMARY), "damage", 0.2)));
        SynergyResult r = eval(pair, snap(List.of(sword, ring)));
        check(r.isActive("test:pair"), "pair: primary sword + secondary ring activates");
        near(r.statBonus(0, "damage"), 0.2, "pair: bonus lands on the primary slot");
        near(r.statBonus(2, "damage"), 0, "pair: secondary ring gets nothing (target filter)");
        check(!eval(pair, snap(List.of(ringPrimary, swordSecondary))).isActive("test:pair"), "pair: swapped roles do not activate");
        check(!eval(pair, snap(List.of(sword))).isActive("test:pair"), "pair: missing secondary does not activate");
        check(!eval(pair, snap(List.of(ring))).isActive("test:pair"), "pair: missing primary does not activate");
        // mesma copia nao forma par consigo mesma
        SynergyCatalog self = cat(def("test:self", new SynergyCondition.Pair(MemberSelector.tag("fire"), MemberSelector.tag("fire")), flag("test:f")));
        check(!eval(self, snap(List.of(sword))).isActive("test:self"), "pair: one copy never pairs with itself");
        check(eval(self, snap(List.of(sword, ring))).hasFlag("test:f"), "pair: tag pair activates with two copies");

        // categoria / classificacao
        SynergyCatalog cls = cat(def("test:cls", new SynergyCondition.Count(MemberSelector.classification("defense"), 2, -1), attr(ARMOR, SynergyEffect.Operation.ADD, 2, "", null)));
        SynergyMember d1 = m(0, "test:shield", "s1", "defense", Set.of(), 1, 1, 0, false);
        SynergyMember d2 = m(2, "test:plate", "s2", "defense", Set.of(), 1, 1, 0, false);
        check(!eval(cls, snap(List.of(d1))).isActive("test:cls"), "category: one defense relic is not enough");
        SynergyResult cr = eval(cls, snap(List.of(d1, d2)));
        check(cr.attributes().size() == 1 && cr.attributes().get(0).amount() == 2.0, "category: two defense relics give +2 armor");

        // duplicatas: Count conta copias, Distinct nao
        SynergyMember dup1 = m(0, "test:sword", "x1", Set.of("fire"));
        SynergyMember dup2 = m(2, "test:sword", "x2", Set.of("fire"));
        SynergyCatalog count = cat(def("test:count", new SynergyCondition.Count(MemberSelector.relic("test:sword"), 2, -1), flag("test:two")));
        SynergyCatalog distinct = cat(def("test:distinct", new SynergyCondition.Distinct(MemberSelector.tag("fire"), 2), flag("test:set")));
        check(eval(count, snap(List.of(dup1, dup2))).hasFlag("test:two"), "duplicates: two copies count twice in 'equipped'");
        check(!eval(distinct, snap(List.of(dup1, dup2))).hasFlag("test:set"), "duplicates: two copies count once in 'distinct'");
        check(eval(distinct, snap(List.of(dup1, ring))).hasFlag("test:set"), "distinct: two different fire relics complete the set");
        SynergyCatalog cap = cat(def("test:cap", new SynergyCondition.Count(MemberSelector.relic("test:sword"), 1, 1), flag("test:one")));
        check(!eval(cap, snap(List.of(dup1, dup2))).hasFlag("test:one"), "count max: a third copy can switch a synergy off");
        // duplicatas: efeito de stat alcanca cada copia no seu slot
        SynergyCatalog each = cat(def("test:each", SynergyCondition.TRUE, stat(MemberSelector.relic("test:sword"), "range", 0.1)));
        SynergyResult er = eval(each, snap(List.of(dup1, dup2)));
        near(er.statBonus(0, "range"), 0.1, "duplicates: first copy gets its bonus");
        near(er.statBonus(2, "range"), 0.1, "duplicates: second copy gets its own bonus (not doubled on one)");

        // maestria / evolucao / raridade / especializacao no seletor
        SynergyMember low = m(0, "test:sword", "l", "offense", Set.of("fire"), 1, 2, 0, false);
        SynergyMember high = m(0, "test:sword", "h", "offense", Set.of("fire"), 3, 7, 2, false);
        SynergyCatalog mastery = cat(def("test:mastery", new SynergyCondition.Count(MemberSelector.relic("test:sword").atLeast(2, 5, 1), 1, -1), flag("test:m")));
        check(!eval(mastery, snap(List.of(low))).hasFlag("test:m"), "mastery: level 2 / stage 0 / rarity 1 below thresholds");
        check(eval(mastery, snap(List.of(high))).hasFlag("test:m"), "mastery: level 7 / stage 2 / rarity 3 meets thresholds");
        SynergyMember spec = new SynergyMember(0, SlotRole.PRIMARY, "test:sword", "sp", "offense", Set.of(), 1, 5, 0, Set.of("test:path_a"), false);
        SynergyCatalog specC = cat(def("test:spec", new SynergyCondition.Count(new MemberSelector(List.of(), List.of(), List.of(), Optional.empty(), -1, 0, 0, Optional.of("test:path_a")), 1, -1), flag("test:s")));
        check(eval(specC, snap(List.of(spec))).hasFlag("test:s") && !eval(specC, snap(List.of(high))).hasFlag("test:s"), "specialization: only the chosen path matches");

        // elemento
        SynergyCatalog elem = cat(def("test:elem", new SynergyCondition.All(List.of(new SynergyCondition.Count(MemberSelector.tag("fire"), 1, -1),
                new SynergyCondition.Element(List.of("test:fire")))), stat(MemberSelector.tag("fire"), "damage", 0.15)));
        check(eval(elem, snap(List.of(sword), Map.of(), "test:fire")).isActive("test:elem"), "element: fire relic + fire element activates");
        check(!eval(elem, snap(List.of(sword), Map.of(), "test:ice")).isActive("test:elem"), "element: other element does not activate");
        check(!eval(elem, snap(List.of(sword), Map.of(), "")).isActive("test:elem"), "element: no element does not activate");

        // atributo da ficha: limiar e escala
        SynergyCatalog attrC = cat(def("test:int", new SynergyCondition.Attribute("intelligence", 6, 10),
                new SynergyEffect(SynergyEffect.Kind.STAT, MemberSelector.ANY, "cooldown", null, 0.05, List.of(new AttributeScale("intelligence", 0.02, 6)), "", null)));
        check(!eval(attrC, snap(List.of(sword), Map.of("intelligence", 5), "")).isActive("test:int"), "attribute: 5 below threshold 6");
        near(eval(attrC, snap(List.of(sword), Map.of("intelligence", 6), "")).statBonus(0, "cooldown"), 0.05, "attribute scale at threshold");
        near(eval(attrC, snap(List.of(sword), Map.of("intelligence", 10), "")).statBonus(0, "cooldown"), 0.13, "attribute scale +0.02 per point above 6");
        check(!eval(attrC, snap(List.of(sword), Map.of(), "")).isActive("test:int"), "attribute: missing attribute never matches");
        // escala que fica negativa (atributo abaixo do "from") nao vira penalidade num stat: a camada fica em 0
        SynergyCatalog below = cat(def("test:below", SynergyCondition.TRUE,
                new SynergyEffect(SynergyEffect.Kind.STAT, MemberSelector.ANY, "cooldown", null, 0.05, List.of(new AttributeScale("intelligence", 0.1, 6)), "", null)));
        SynergyResult neg = eval(below, snap(List.of(sword), Map.of("intelligence", 1), ""));
        check(neg.isActive("test:below") && neg.statBonus(0, "cooldown") == 0, "stat layer never negative: " + neg.statBonus(0, "cooldown"));
        // reliquia sem estagio visual (o servidor ja soma 1; -1 cru vira 0) continua visivel para seletores sem min_stage
        SynergyMember noStage = new SynergyMember(0, SlotRole.PRIMARY, "test:sword", "ns", "offense", Set.of("t"), 0, 1, -1, Set.of(), false);
        check(noStage.stage() == 0 && MemberSelector.ANY.matches(noStage) && MemberSelector.relic("test:sword").matches(noStage)
                && !MemberSelector.ANY.atLeast(-1, 0, 1).matches(noStage), "member without visual stage: stage 0, matched unless min_stage >= 1");

        // nada equipado: nada ativa (nem sinergia incondicional)
        SynergyCatalog always = cat(def("test:always", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 1, "", null)));
        check(eval(always, SynergySnapshot.EMPTY).equals(SynergyResult.NONE), "empty loadout: no synergy, not even unconditional ones");
    }

    // ---------------------------------------------------------------- ALL / ANY / NOT, varias sinergias, ordem

    private void composition() {
        SynergyMember a = m(0, "test:a", "1", Set.of("fire"));
        SynergyMember b = m(2, "test:b", "2", Set.of("ice"));
        SynergyCondition fire = new SynergyCondition.Count(MemberSelector.tag("fire"), 1, -1);
        SynergyCondition ice = new SynergyCondition.Count(MemberSelector.tag("ice"), 1, -1);
        SynergyCatalog c = cat(
                def("test:all", new SynergyCondition.All(List.of(fire, ice)), flag("test:all")),
                def("test:any", new SynergyCondition.Any(List.of(fire, ice)), flag("test:any")),
                def("test:not", new SynergyCondition.Not(ice), flag("test:not")));
        SynergyResult onlyFire = eval(c, snap(List.of(a)));
        check(!onlyFire.hasFlag("test:all") && onlyFire.hasFlag("test:any") && onlyFire.hasFlag("test:not"), "all/any/not with fire only");
        SynergyResult both = eval(c, snap(List.of(a, b)));
        check(both.hasFlag("test:all") && both.hasFlag("test:any") && !both.hasFlag("test:not"), "all/any/not with fire and ice");
        check(both.active().equals(List.of("test:all", "test:any")), "active list sorted by id: " + both.active());

        // ordem de entrada (definicoes e membros) nao muda o resultado
        List<SynergyDefinition> defs = new ArrayList<>(c.definitions());
        Collections.reverse(defs);
        SynergyCatalog reversed = SynergyCatalog.build(defs, SynergyLimits.DEFAULT, true, Set.of(), List.of());
        check(eval(reversed, snap(List.of(b, a))).equals(eval(c, snap(List.of(a, b)))), "determinism: definition and member order do not matter");

        // independencia: tirar uma sinergia nao muda o que as outras produzem (sem dependencia entre sinergias = sem ciclos)
        SynergyCatalog withoutAll = cat(c.get("test:any"), c.get("test:not"));
        SynergyResult w = eval(withoutAll, snap(List.of(a, b)));
        check(w.hasFlag("test:any") && !w.hasFlag("test:all"), "independence: removing one synergy leaves the others unchanged");
    }

    // ---------------------------------------------------------------- condicoes externas (vida, combate...)

    private void externals() {
        SynergyMember a = m(0, "test:a", "1", Set.of("fire"));
        AtomicInteger calls = new AtomicInteger();
        boolean[] low = {false};
        SynergyCondition.Externals world = i -> {
            calls.incrementAndGet();
            return i == 0 && low[0];
        };
        SynergyCondition healthLow = new SynergyCondition.External(0, "health_below 0.3");
        SynergyCatalog c = cat(
                def("test:low_a", new SynergyCondition.All(List.of(healthLow, new SynergyCondition.Count(MemberSelector.tag("fire"), 1, -1))), attr(ARMOR, SynergyEffect.Operation.ADD, 4, "", null)),
                def("test:low_b", healthLow, flag("test:low")),
                def("test:ice", new SynergyCondition.All(List.of(healthLow, new SynergyCondition.Count(MemberSelector.tag("ice"), 1, -1))), flag("test:ice")));
        SynergyResult off = SynergyEngine.evaluate(c, snap(List.of(a)), world);
        check(off.active().isEmpty() && off.dynamic(), "conditional: inactive above threshold, result marked dynamic");
        check(calls.get() == 1, "externals memoized: one world query per index per evaluation (got " + calls.get() + ")");
        low[0] = true;
        calls.set(0);
        SynergyResult on = SynergyEngine.evaluate(c, snap(List.of(a)), world);
        check(on.isActive("test:low_a") && on.isActive("test:low_b") && !on.isActive("test:ice"), "conditional: active below threshold");
        check(calls.get() == 1, "static-first: the ice synergy never queried the world (equipment failed first)");
        // consulta quebrada = falsa, nunca excecao
        SynergyResult broken = SynergyEngine.evaluate(c, snap(List.of(a)), i -> { throw new IllegalStateException("boom"); });
        check(broken.active().isEmpty(), "external query that throws counts as false");
        // sem consultas: resultado estatico
        SynergyCatalog st = cat(def("test:st", new SynergyCondition.Count(MemberSelector.tag("fire"), 1, -1), flag("test:st")));
        check(!eval(st, snap(List.of(a))).dynamic(), "static synergy: result not dynamic");
        check(c.anyDynamic() && !st.anyDynamic(), "catalog knows if any synergy reads the world");
    }

    // ---------------------------------------------------------------- empilhamento

    private void stacking() {
        List<Double> v = List.of(0.1, 0.3, 0.2);
        near(StackingRule.of(StackingRule.Policy.ADDITIVE).combine(v), 0.6, "additive");
        near(StackingRule.of(StackingRule.Policy.HIGHEST).combine(v), 0.3, "highest only");
        near(StackingRule.of(StackingRule.Policy.MULTIPLICATIVE).combine(v), 1 - 0.9 * 0.7 * 0.8, "multiplicative 1-prod(1-v)");
        near(StackingRule.of(StackingRule.Policy.DIMINISHING).withFalloff(0.5).combine(v), 0.3 + 0.2 * 0.5 + 0.1 * 0.25, "diminishing sorted desc with falloff 0.5");
        near(StackingRule.of(StackingRule.Policy.ADDITIVE).withSoftCap(0.4, 0.5).combine(v), 0.4 + 0.2 * 0.5, "soft cap halves the excess");
        near(StackingRule.of(StackingRule.Policy.ADDITIVE).withBounds(-0.1, 0.25).combine(v), 0.25, "hard cap");
        near(StackingRule.of(StackingRule.Policy.ADDITIVE).withBounds(-0.1, 0.25).combine(List.of(-0.5)), -0.1, "hard floor");
        near(StackingRule.of(StackingRule.Policy.ADDITIVE).combine(List.of()), 0, "empty = 0");
        near(StackingRule.of(StackingRule.Policy.ADDITIVE).combine(List.of(Double.NaN, Double.POSITIVE_INFINITY, 0.2)), 0.2, "non-finite inputs dropped");
        near(StackingRule.of(StackingRule.Policy.MULTIPLICATIVE).combine(List.of(5.0, 5.0)), 1 - 0.05 * 0.05, "multiplicative never reaches 1 (inputs capped at 0.95)");
        StackingRule dim = StackingRule.of(StackingRule.Policy.DIMINISHING).withFalloff(0.5);
        double prev = 0, total = 0;
        boolean shrinking = true;
        for (int i = 1; i <= 12; i++) {
            List<Double> copies = Collections.nCopies(i, 0.1);
            double next = dim.combine(copies);
            if (i > 1 && next - total > prev + 1e-12) shrinking = false;
            prev = next - total;
            total = next;
        }
        check(shrinking && total < 0.2 + 1e-9, "diminishing: each extra copy adds less, total bounded by v/(1-f) = 0.2 (got " + total + ")");

        // grupo: mesma regra em sinergias diferentes; maior valor vence
        StackingRule highest = StackingRule.of(StackingRule.Policy.HIGHEST);
        SynergyMember a = m(0, "test:a", "1", Set.of("fire"));
        SynergyCatalog g = cat(
                def("test:g1", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 2, "test:aura", highest)),
                def("test:g2", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 5, "test:aura", highest)),
                def("test:g3", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 1, "", null)));
        SynergyResult r = eval(g, snap(List.of(a)));
        check(r.attributes().size() == 1, "one modifier per (attribute, operation)");
        near(r.attributes().get(0).amount(), 6, "group 'highest' keeps 5, ungrouped adds 1");
        check(r.attributes().get(0).sources().equals(List.of("test:g1", "test:g2", "test:g3")), "source attribution lists contributing synergies: " + r.attributes().get(0).sources());
        // operacoes diferentes nao se misturam
        SynergyCatalog ops = cat(def("test:ops", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 1, "", null), attr(ARMOR, SynergyEffect.Operation.MULTIPLY_TOTAL, 0.1, "", null)));
        check(eval(ops, snap(List.of(a))).attributes().size() == 2, "add and multiply_total stay separate modifiers");
        // stats de alvos diferentes ficam separados
        SynergyCatalog two = cat(def("test:two", SynergyCondition.TRUE, stat(MemberSelector.ANY, "damage", 0.1), stat(MemberSelector.ANY, "cooldown", 0.2)));
        SynergyResult tr = eval(two, snap(List.of(a, m(3, "test:b", "2", Set.of()))));
        check(tr.statBonus().size() == 2 && tr.statBonus(3, "cooldown") == 0.2 && tr.statBonus(0, "damage") == 0.1, "stat bonuses per slot and per stat");
    }

    // ---------------------------------------------------------------- tetos de seguranca

    private void limits() {
        SynergyMember a = m(0, "test:a", "1", Set.of("fire"));
        List<SynergyDefinition> many = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            many.add(def("test:big_" + i, SynergyCondition.TRUE, stat(MemberSelector.ANY, "cooldown", 0.5),
                    attr(ARMOR, SynergyEffect.Operation.ADD, 8, "", null),
                    attr("minecraft:generic.movement_speed", SynergyEffect.Operation.MULTIPLY_TOTAL, -0.3, "", null),
                    attr("minecraft:generic.attack_damage", SynergyEffect.Operation.MULTIPLY_BASE, 0.5, "", null)));
        }
        SynergyCatalog c = SynergyCatalog.build(many, SynergyLimits.DEFAULT, true, Set.of(), List.of());
        check(c.size() == 40, "40 in-cap definitions load: " + c.problems());
        SynergyResult r = eval(c, snap(List.of(a)));
        near(r.statBonus(0, "cooldown"), 0.5, "40 stacked stat bonuses capped at max_stat_bonus");
        for (SynergyResult.AttributeChange ch : r.attributes()) {
            if (ch.attribute().equals(ARMOR)) near(ch.amount(), 8, "armor add capped at the armor cap (8)");
            if (ch.attribute().endsWith("movement_speed")) near(ch.amount(), SynergyLimits.MIN_MULTIPLY, "speed multiplier floored at -0.9 (never zero or negative speed)");
            if (ch.attribute().endsWith("attack_damage")) near(ch.amount(), 0.5, "multiplier capped at the attack_damage cap (0.5)");
        }
        attributeCaps(a);
        // escala enorme vira o teto, infinito vira descarte
        SynergyCatalog huge = cat(def("test:huge", SynergyCondition.TRUE, new SynergyEffect(SynergyEffect.Kind.STAT, MemberSelector.ANY, "damage", null, 0.1,
                List.of(new AttributeScale("strength", 1e308, 0), new AttributeScale("strength", 1e308, 0)), "", null)));
        SynergyResult hr = eval(huge, snap(List.of(a), Map.of("strength", 10), ""));
        check(hr.statBonus().isEmpty(), "overflowing scale (infinite) is dropped, never applied: " + hr.statBonus());
        SynergyCatalog big = cat(def("test:bigscale", SynergyCondition.TRUE, new SynergyEffect(SynergyEffect.Kind.STAT, MemberSelector.ANY, "damage", null, 0.1,
                List.of(new AttributeScale("strength", 5, 0)), "", null)));
        near(eval(big, snap(List.of(a), Map.of("strength", 10), "")).statBonus(0, "damage"), 0.5, "large finite scale clamped to max_stat_bonus");
        // nenhum valor nao finito sai do motor
        for (double x : new double[]{Double.NaN, Double.NEGATIVE_INFINITY, Double.MAX_VALUE}) {
            near(SynergyLimits.DEFAULT.clampStat(x), Double.isNaN(x) || Double.isInfinite(x) ? 0 : 0.5, "clampStat(" + x + ")");
        }
    }

    /** Revisao de QA: tetos por atributo e fator multiplicativo combinado (multiply_base x multiply_total). */
    private void attributeCaps(SynergyMember a) {
        String dmg = "minecraft:generic.attack_damage";
        String spd = "minecraft:generic.movement_speed";
        // +1,0 base e +1,0 total chegavam a 4x; agora o fator combinado para em 1 + teto (1,5x no padrao)
        List<SynergyDefinition> up = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            up.add(def("test:up_" + i, SynergyCondition.TRUE,
                    attr(dmg, SynergyEffect.Operation.MULTIPLY_BASE, 0.5, "", null),
                    attr(dmg, SynergyEffect.Operation.MULTIPLY_TOTAL, 0.5, "", null)));
        }
        SynergyResult ru = eval(SynergyCatalog.build(up, SynergyLimits.DEFAULT, true, Set.of(), List.of()), snap(List.of(a)));
        near(factor(ru, dmg), 1.5, "multiply_base + multiply_total together capped at 1 + cap (was up to 4x)");
        // -0,9 base e -0,9 total chegavam a 1%; agora o fator combinado nunca cai abaixo de 10%
        List<SynergyDefinition> down = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            down.add(def("test:down_" + i, SynergyCondition.TRUE,
                    attr(spd, SynergyEffect.Operation.MULTIPLY_BASE, -0.3, "", null),
                    attr(spd, SynergyEffect.Operation.MULTIPLY_TOTAL, -0.3, "", null)));
        }
        SynergyResult rd = eval(SynergyCatalog.build(down, SynergyLimits.DEFAULT, true, Set.of(), List.of()), snap(List.of(a)));
        near(factor(rd, spd), 1 + SynergyLimits.MIN_MULTIPLY, "combined multiplier floored at 10% (was down to 1%)");
        // base dentro do teto e total oposto: nada e cortado sem necessidade
        SynergyResult mix = eval(cat(def("test:mix", SynergyCondition.TRUE,
                attr(dmg, SynergyEffect.Operation.MULTIPLY_BASE, 0.4, "", null),
                attr(dmg, SynergyEffect.Operation.MULTIPLY_TOTAL, -0.2, "", null))), snap(List.of(a)));
        near(factor(mix, dmg), 1.4 * 0.8, "combined multiplier inside the cap is untouched");
        // cada atributo tem o proprio teto de add; atributo sem entrada usa o teto geral
        SynergyLimits lim = SynergyLimits.DEFAULT;
        near(lim.maxAdd(ARMOR), 8, "armor add cap");
        near(lim.maxAdd(spd), 0.03, "movement_speed add cap is small (a +20 speed add was possible before)");
        near(lim.maxAdd("minecraft:unknown_attribute"), lim.maxAttributeAdd(), "attribute without its own cap uses max_attribute_add");
        rejects(def("test:fastadd", SynergyCondition.TRUE, attr(spd, SynergyEffect.Operation.ADD, 0.5, "", null)), "above 0.03");
        // configuracao: id=add[,multiply]; entradas invalidas sao relatadas e ignoradas
        List<String> problems = new ArrayList<>();
        Map<String, SynergyLimits.AttributeCap> caps = SynergyLimits.parseCaps(List.of("minecraft:generic.armor=4,0.25",
                "minecraft:generic.luck=1", "bad", "minecraft:generic.scale=-1,0.2", "minecraft:x=1,2,3"), 0.5, problems);
        check(caps.size() == 2 && caps.get(ARMOR).add() == 4 && caps.get(ARMOR).multiply() == 0.25
                && caps.get("minecraft:generic.luck").multiply() == 0.5, "attribute_caps parsed: " + caps);
        check(problems.size() == 3, "attribute_caps problems reported: " + problems);
        check(SynergyLimits.parseCaps(SynergyLimits.formatCaps(SynergyLimits.DEFAULT_CAPS), 0.5, new ArrayList<>()).equals(SynergyLimits.DEFAULT_CAPS),
                "default caps survive the config round trip");
        SynergyCatalog strict = SynergyCatalog.build(List.of(def("test:a4", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 3, "", null))),
                SynergyLimits.DEFAULT.withAttributeCaps(caps), true, Set.of(), List.of());
        SynergyResult sr = eval(strict, snap(List.of(a)));
        check(sr.attributes().size() == 1 && sr.attributes().get(0).amount() == 3, "configured armor cap 4 accepts +3");
        check(SynergyLimits.DEFAULT.withAttributeCaps(Map.of(ARMOR, new SynergyLimits.AttributeCap(0, 1))).problem() != null, "invalid per-attribute cap rejected");
    }

    /** Fator multiplicativo combinado da camada de sinergia num atributo. */
    private static double factor(SynergyResult r, String attribute) {
        double b = 0, t = 0;
        for (SynergyResult.AttributeChange ch : r.attributes()) {
            if (!ch.attribute().equals(attribute)) continue;
            if (ch.operation() == SynergyEffect.Operation.MULTIPLY_BASE) b += ch.amount();
            if (ch.operation() == SynergyEffect.Operation.MULTIPLY_TOTAL) t += ch.amount();
        }
        return (1 + b) * (1 + t);
    }

    // ---------------------------------------------------------------- validacao

    private void validation() {
        SynergyEffect ok = flag("test:ok");
        rejects(def("", SynergyCondition.TRUE, ok), "missing id");
        rejects(new SynergyDefinition("test:noeffects", false, SynergyCondition.TRUE, List.of()), "at least one effect");
        List<SynergyEffect> seventeen = new ArrayList<>(Collections.nCopies(17, ok));
        rejects(new SynergyDefinition("test:many", false, SynergyCondition.TRUE, seventeen), "more than 16 effects");
        SynergyCondition deep = new SynergyCondition.Count(MemberSelector.ANY, 1, -1);
        for (int i = 0; i < 6; i++) deep = new SynergyCondition.Not(deep);
        rejects(def("test:deep", deep, ok), "nested too deep");
        List<SynergyCondition> wide = new ArrayList<>(Collections.nCopies(48, (SynergyCondition) new SynergyCondition.Count(MemberSelector.ANY, 1, -1)));
        rejects(def("test:wide", new SynergyCondition.Any(wide), ok), "too complex");
        rejects(def("test:emptyall", new SynergyCondition.All(List.of()), ok), "all: needs");
        rejects(def("test:badcount", new SynergyCondition.Count(MemberSelector.ANY, 3, 1), ok), "min <= max");
        rejects(def("test:badattr", new SynergyCondition.Attribute("strength", 7, 2), ok), "min above max");
        rejects(def("test:blank", new SynergyCondition.Count(MemberSelector.tag(" "), 1, -1), ok), "blank tag");
        rejects(def("test:noelem", new SynergyCondition.Element(List.of()), ok), "element id");
        rejects(def("test:statcap", SynergyCondition.TRUE, stat(MemberSelector.ANY, "damage", 0.9)), "above 0.5");
        rejects(def("test:addcap", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 50, "", null)), "above 8.0");
        rejects(def("test:nan", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, Double.NaN, "", null)), "finite");
        rejects(def("test:nokey", SynergyCondition.TRUE, stat(MemberSelector.ANY, "", 0.1)), "missing stat");
        rejects(def("test:falloff", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 1, "", StackingRule.of(StackingRule.Policy.DIMINISHING).withFalloff(2))), "falloff");
        rejects(def("test:bounds", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 1, "", StackingRule.DEFAULT.withBounds(1, -1))), "min <= max");
        rejects(def("test:soft", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 1, "", StackingRule.DEFAULT.withSoftCap(Double.POSITIVE_INFINITY, 0.5))), "soft_cap");
        rejects(def("test:scale", SynergyCondition.TRUE, new SynergyEffect(SynergyEffect.Kind.STAT, MemberSelector.ANY, "damage", null, 0.1,
                List.of(new AttributeScale("a", 0, 1), new AttributeScale("a", 0, 1), new AttributeScale("a", 0, 1), new AttributeScale("a", 0, 1), new AttributeScale("a", 0, 1)), "", null)), "scaling terms");
        rejects(def("test:ext", new SynergyCondition.External(-1, "x"), ok), "without index");

        // um invalido nao derruba os outros; duplicata e conflito de grupo
        SynergyDefinition good = def("test:good", SynergyCondition.TRUE, ok);
        SynergyDefinition bad = def("test:bad", SynergyCondition.TRUE, stat(MemberSelector.ANY, "damage", 9));
        SynergyDefinition g1 = def("test:g1", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 1, "test:grp", StackingRule.of(StackingRule.Policy.HIGHEST)));
        SynergyDefinition g2 = def("test:g2", SynergyCondition.TRUE, attr(ARMOR, SynergyEffect.Operation.ADD, 1, "test:grp", StackingRule.DEFAULT));
        SynergyCatalog c = SynergyCatalog.build(List.of(good, bad, good, g2, g1), SynergyLimits.DEFAULT, true, Set.of(), List.of("test:parse: broken json"));
        check(c.size() == 2 && c.get("test:good") != null && c.get("test:g1") != null, "valid definitions load next to invalid ones: " + c.definitions().stream().map(SynergyDefinition::id).toList());
        check(has(c, "test:bad"), "invalid definition reported");
        check(has(c, "duplicate synergy id"), "duplicate id reported");
        check(has(c, "already declared with another stacking rule"), "group stacking conflict reported (first id wins)");
        check(has(c, "broken json"), "parse problems carried into the report");

        // atributos desconhecidos (ficha) recusados quando a lista e conhecida
        SynergyCatalog attrs = SynergyCatalog.build(List.of(def("test:wis", new SynergyCondition.Attribute("wizdom", 1, 10), ok)), SynergyLimits.DEFAULT, true, Set.of("wisdom"), List.of());
        check(attrs.size() == 0 && has(attrs, "unknown attribute wizdom"), "unknown character attribute rejected");

        // limites invalidos: usa os padroes e avisa
        SynergyCatalog lim = SynergyCatalog.build(List.of(good), new SynergyLimits(-1, 1, 1, 1, 1, 1, 1, 1), true, Set.of(), List.of());
        check(lim.limits().equals(SynergyLimits.DEFAULT) && has(lim, "using defaults"), "invalid limits fall back to defaults");
        // teto de definicoes
        List<SynergyDefinition> lots = new ArrayList<>();
        for (int i = 0; i < 5; i++) lots.add(def("test:n" + i, SynergyCondition.TRUE, ok));
        SynergyCatalog few = SynergyCatalog.build(lots, new SynergyLimits(0.5, 20, 1, 3, 16, 48, 6, 4), true, Set.of(), List.of());
        check(few.size() == 3 && has(few, "more than 3"), "max_definitions enforced");
    }

    private void rejects(SynergyDefinition d, String expected) {
        SynergyCatalog c = SynergyCatalog.build(List.of(d), SynergyLimits.DEFAULT, true, Set.of(), List.of());
        check(c.size() == 0 && has(c, expected), "rejects '" + d.id() + "' with '" + expected + "': " + c.problems());
    }

    private static boolean has(SynergyCatalog c, String text) {
        for (String p : c.problems()) if (p.contains(text)) return true;
        return false;
    }

    // ---------------------------------------------------------------- ciclo de vida (equipar, tirar, recarregar, cache)

    private void lifecycle() {
        SynergyMember a = m(0, "test:a", "1", Set.of("fire"));
        SynergyMember b = m(2, "test:b", "2", Set.of("fire"));
        SynergyCatalog c = cat(def("test:set", new SynergyCondition.Count(MemberSelector.tag("fire"), 2, -1), attr(ARMOR, SynergyEffect.Operation.ADD, 3, "", null), flag("test:set")));
        SynergyCache cache = new SynergyCache();
        SynergyResult on = cache.get(c, snap(List.of(a, b)), SynergyCondition.Externals.NONE);
        check(on.hasFlag("test:set") && on.attributes().size() == 1, "equip: second fire relic activates");
        SynergyResult again = cache.get(c, snap(List.of(b, a)), SynergyCondition.Externals.NONE);
        check(again == on && cache.evaluations() == 1 && cache.hits() == 1, "cache hit: same loadout (any order) is not re-evaluated");
        SynergyResult off = cache.get(c, snap(List.of(a)), SynergyCondition.Externals.NONE);
        check(off.equals(SynergyResult.NONE), "unequip: synergy and all its effects removed (nothing lingers)");
        check(cache.get(c, snap(List.of(a, b)), SynergyCondition.Externals.NONE).equals(on), "re-equip restores exactly the same result (no duplicates)");
        // morte/respawn/reconexao: cache novo, mesmo resultado
        check(new SynergyCache().get(c, snap(List.of(a, b)), SynergyCondition.Externals.NONE).equals(on), "fresh cache (respawn/reconnect) gives the same result");
        // recarga de dados: catalogo novo invalida
        long evals = cache.evaluations();
        SynergyCatalog reloaded = cat(def("test:set", new SynergyCondition.Count(MemberSelector.tag("fire"), 2, -1), attr(ARMOR, SynergyEffect.Operation.ADD, 1, "", null)));
        check(reloaded.version() != c.version(), "reload: new catalog version");
        SynergyResult re = cache.get(reloaded, snap(List.of(a, b)), SynergyCondition.Externals.NONE);
        check(cache.evaluations() == evals + 1 && re.attributes().get(0).amount() == 1 && !re.hasFlag("test:set"), "reload: cached result replaced, removed effect gone");
        SynergyResult cleared = cache.get(SynergyCatalog.EMPTY, snap(List.of(a, b)), SynergyCondition.Externals.NONE);
        check(cleared.equals(SynergyResult.NONE), "reload to empty catalog clears every synergy");
        // dinamico: sempre reavalia
        boolean[] low = {false};
        SynergyCatalog dyn = cat(def("test:dyn", new SynergyCondition.External(0, "low"), flag("test:low")));
        SynergyCache dc = new SynergyCache();
        check(!dc.get(dyn, snap(List.of(a)), i -> low[0]).hasFlag("test:low"), "dynamic: off");
        low[0] = true;
        check(dc.get(dyn, snap(List.of(a)), i -> low[0]).hasFlag("test:low"), "dynamic result re-evaluated when the world changes");
        dc.invalidate();
        check(dc.get(dyn, snap(List.of(a)), i -> low[0]).hasFlag("test:low") && dc.evaluations() == 3, "invalidate forces evaluation");
        // nivel subiu: snapshot muda
        SynergyCatalog lv = cat(def("test:lv", new SynergyCondition.Count(MemberSelector.ANY.atLeast(-1, 5, 0), 1, -1), flag("test:lv")));
        SynergyCache lc = new SynergyCache();
        check(!lc.get(lv, snap(List.of(a)), SynergyCondition.Externals.NONE).hasFlag("test:lv"), "mastery 1: off");
        SynergyMember leveled = m(0, "test:a", "1", "offense", Set.of("fire"), 1, 5, 0, false);
        check(lc.get(lv, snap(List.of(leveled)), SynergyCondition.Externals.NONE).hasFlag("test:lv"), "mastery up: snapshot changes, synergy activates");
    }

    // ---------------------------------------------------------------- isolamento (jogadores, fixtures de desenvolvimento)

    private void isolation() {
        SynergyMember prodFire = m(0, "test:prod", "p", "offense", Set.of("fire"), 1, 1, 0, false);
        SynergyMember devFire = m(2, "test:dev", "d", "offense", Set.of("fire"), 1, 1, 0, true);
        SynergyMember devFire2 = m(3, "test:dev2", "d2", "offense", Set.of("fire"), 1, 1, 0, true);
        SynergyDefinition devSyn = new SynergyDefinition("test:devsyn", true, new SynergyCondition.Count(MemberSelector.tag("fire"), 2, -1),
                List.of(stat(MemberSelector.tag("fire"), "damage", 0.1)));
        SynergyCatalog c = SynergyCatalog.build(List.of(devSyn), SynergyLimits.DEFAULT, true, Set.of(), List.of());
        check(!eval(c, snap(List.of(prodFire, devFire))).isActive("test:devsyn"), "dev fixture ignores production relics (a future real fire relic never completes it)");
        SynergyResult both = eval(c, snap(List.of(prodFire, devFire, devFire2)));
        check(both.isActive("test:devsyn") && both.statBonus(0, "damage") == 0 && both.statBonus(2, "damage") == 0.1, "dev fixture only touches dev relics");
        check(SynergyCatalog.build(List.of(devSyn), SynergyLimits.DEFAULT, false, Set.of(), List.of()).size() == 0, "dev fixtures off: dev synergies not loaded");

        // dois jogadores: caches e resultados independentes
        SynergyCatalog set = cat(def("test:set", new SynergyCondition.Count(MemberSelector.tag("fire"), 2, -1), flag("test:set")));
        SynergyCache p1 = new SynergyCache(), p2 = new SynergyCache();
        SynergyResult r1 = p1.get(set, snap(List.of(prodFire, m(2, "test:x", "x", Set.of("fire")))), SynergyCondition.Externals.NONE);
        SynergyResult r2 = p2.get(set, snap(List.of(prodFire)), SynergyCondition.Externals.NONE);
        check(r1.hasFlag("test:set") && !r2.hasFlag("test:set") && p1.last().hasFlag("test:set") && !p2.last().hasFlag("test:set"), "multiplayer: one player's set never leaks to another");
    }

    // ---------------------------------------------------------------- propriedades (aleatorio com semente fixa)

    private void properties(long seed, int rounds) {
        SynergyFuzz fuzz = new SynergyFuzz(seed, 12, 4);
        SynergyLimits limits = SynergyLimits.DEFAULT;
        int bad = 0;
        for (int round = 0; round < rounds && bad < 10; round++) {
            SynergyCatalog c = fuzz.catalog(1 + fuzz.random().nextInt(20), limits);
            SynergySnapshot s = fuzz.snapshot();
            SynergyCondition.Externals ext = fuzz.externals();
            SynergyResult r = SynergyEngine.evaluate(c, s, ext);
            String why = invariant(c, s, r, limits);
            if (why == null) {
                // mesma entrada embaralhada = mesmo resultado
                List<SynergyMember> shuffled = new ArrayList<>(s.members());
                Collections.shuffle(shuffled, new Random(round));
                List<SynergyDefinition> defs = new ArrayList<>(c.definitions());
                Collections.shuffle(defs, new Random(round + 1));
                SynergyCatalog c2 = SynergyCatalog.build(defs, limits, true, Set.of(), List.of());
                if (!SynergyEngine.evaluate(c2, new SynergySnapshot(shuffled, s.attributes(), s.element()), ext).equals(r)) why = "order changed the result";
                else if (!SynergyEngine.evaluate(c, s, ext).equals(r)) why = "second evaluation differs";
            }
            checks++;
            if (why != null) {
                bad++;
                failures.add("property seed " + seed + " round " + round + ": " + why);
            }
        }
    }

    /** Invariantes de seguranca de um resultado; {@code null} = ok. */
    static String invariant(SynergyCatalog c, SynergySnapshot s, SynergyResult r, SynergyLimits limits) {
        for (String id : r.active()) if (c.get(id) == null) return "active synergy not in catalog: " + id;
        for (int i = 1; i < r.active().size(); i++) if (r.active().get(i - 1).compareTo(r.active().get(i)) >= 0) return "active list not sorted";
        Set<Integer> slots = new java.util.HashSet<>();
        for (SynergyMember m : s.members()) slots.add(m.slot());
        for (Map.Entry<Integer, Map<String, Double>> e : r.statBonus().entrySet()) {
            if (!slots.contains(e.getKey())) return "stat bonus on an empty slot " + e.getKey();
            for (double v : e.getValue().values()) {
                if (!Double.isFinite(v) || Math.abs(v) > limits.maxStatBonus() + 1e-12) return "stat bonus out of bounds: " + v;
            }
        }
        Set<String> seen = new java.util.HashSet<>();
        Map<String, double[]> factors = new java.util.HashMap<>();
        for (SynergyResult.AttributeChange a : r.attributes()) {
            if (!seen.add(a.attribute() + "|" + a.operation())) return "duplicate attribute modifier " + a.attribute();
            if (!Double.isFinite(a.amount()) || a.amount() == 0) return "attribute amount invalid: " + a.amount();
            if (a.operation() == SynergyEffect.Operation.ADD && Math.abs(a.amount()) > limits.maxAdd(a.attribute()) + 1e-12) return "add out of bounds: " + a.attribute() + " " + a.amount();
            if (a.operation() != SynergyEffect.Operation.ADD && (a.amount() < SynergyLimits.MIN_MULTIPLY - 1e-12 || a.amount() > limits.maxMultiply(a.attribute()) + 1e-12)) return "multiplier out of bounds: " + a.amount();
            if (a.operation() != SynergyEffect.Operation.ADD) factors.computeIfAbsent(a.attribute(), k -> new double[]{1})[0] *= 1 + a.amount();
            if (a.sources().isEmpty()) return "attribute modifier without source";
            for (String src : a.sources()) if (!r.active().contains(src)) return "source not active: " + src;
        }
        for (Map.Entry<String, double[]> e : factors.entrySet()) {
            double f = e.getValue()[0];
            if (f < 1 + SynergyLimits.MIN_MULTIPLY - 1e-9 || f > 1 + limits.maxMultiply(e.getKey()) + 1e-9) return "combined multiplier out of bounds: " + e.getKey() + " x" + f;
        }
        if (s.members().isEmpty() && !r.equals(SynergyResult.NONE)) return "empty loadout produced effects";
        return null;
    }
}
