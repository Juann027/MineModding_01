package com.respectcraft.selftest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.relic.RelicAnchor;
import com.respectcraft.relic.RelicCommands;
import com.respectcraft.relic.RelicCooldowns;
import com.respectcraft.relic.RelicCosmeticDef;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicDistribution;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicKind;
import com.respectcraft.relic.RelicLoadout;
import com.respectcraft.relic.RelicMath;
import com.respectcraft.relic.RelicMigration;
import com.respectcraft.relic.RelicOriginDef;
import com.respectcraft.relic.RelicProgression;
import com.respectcraft.relic.RelicProgressionDef;
import com.respectcraft.relic.RelicQuality;
import com.respectcraft.relic.RelicRng;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicSlotCategory;
import com.respectcraft.relic.RelicVisibility;
import com.respectcraft.relic.RelicStatDef;
import com.respectcraft.relic.RelicVisualDef;
import com.respectcraft.relic.RelicVisualLayout;
import com.respectcraft.relic.Relics;
import com.respectcraft.relic.ability.RelicAbilityTypes;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * Regras puras das reliquias (Etapa 4.14), rodadas pelo {@code /respectcraft selftest}: definicoes carregadas, RNG
 * deterministico e dentro dos limites (inclusive "menor e melhor" e inteiros), distribuicoes com sementes fixas,
 * correlacao, origem com zeros a esquerda e ids longos, codecs, qualidade, empilhamento, regra dos tres slots,
 * cargas/recarga, progressao com anti-farm, valor efetivo com limites, aparencia deterministica, conflitos de ancora,
 * migracao sem novo sorteio e o relatorio de distribuicao.
 */
final class RelicSelfTest {
    private RelicSelfTest() {}

    static void run(List<String> f) {
        definitions(f);
        rng(f);
        distributions(f);
        origin(f);
        codecs(f);
        quality(f);
        stacking(f);
        slots(f);
        cooldowns(f);
        progression(f);
        math(f);
        cosmetic(f);
        layout(f);
        migration(f);
        rejects(f);
        packs(f);
        RelicMasterySelfTest.run(f);
        RelicSynergySelfTest.run(f); // Etapa 4.18.4
    }

    /**
     * Etapa 4.17: pacotes de conteudo, ancoras novos, estado de projeto, condicao de Element e o JSON gerado (o
     * importador) relido pelo mesmo Codec. Os ids do pacote nunca sao nomeados aqui: so o pacote.
     */
    private static void packs(List<String> f) {
        for (com.respectcraft.relic.RelicAnchor a : com.respectcraft.relic.RelicAnchor.values()) {
            check(f, a == com.respectcraft.relic.RelicAnchor.SOCKET || java.util.Set.of("", "head", "body", "left_arm", "right_arm", "left_leg", "right_leg")
                    .contains(a.part()), "ancora com parte desconhecida " + a);
        }
        for (Relics.Pack p : Relics.packs()) {
            if (!p.enabled()) continue;
            check(f, Relics.inPack(p.id()).size() == p.relics().size(), "pacote " + p.id() + " carregado pela metade: "
                    + Relics.inPack(p.id()).size() + "/" + p.relics().size());
            for (RelicDefinition d : Relics.inPack(p.id())) {
                check(f, d.acquisition().devOnly(), "reliquia de pacote fora de dev_only " + d.id());
                check(f, java.util.Set.of("functional", "prototype", "placeholder", "concept").contains(d.design().status()),
                        "estado de projeto invalido " + d.id());
                check(f, d.visual().iconTexture().isPresent() && !d.visual().elements().isEmpty(), "reliquia de pacote sem icone/modelo " + d.id());
                for (var e : d.visual().elements()) {
                    check(f, RelicSelfTest.class.getResource("/assets/" + e.model().getNamespace() + "/" + e.model().getPath()) != null,
                            "modelo ausente " + e.model());
                    e.animation().ifPresent(a -> check(f, RelicSelfTest.class.getResource("/assets/" + a.file().getNamespace() + "/" + a.file().getPath()) != null,
                            "animacao ausente " + a.file()));
                }
                // ida e volta pelo Codec (o campo extra "design" passa pelo mapPair)
                var json = RelicDefinition.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, d).result().orElse(null);
                var back = json == null ? null : RelicDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).result().orElse(null);
                check(f, back != null && back.design().status().equals(d.design().status()) && back.visual().showcase().equals(d.visual().showcase()),
                        "codec da definicao perde design/vitrine " + d.id());
            }
        }
        // condicao de Element
        var water = new com.respectcraft.relic.RelicCondition.ElementIs(net.minecraft.resources.ResourceLocation.parse("respectcraft:water"));
        com.respectcraft.relic.RelicContext ctx = new com.respectcraft.relic.RelicContext() {
            public float healthFraction() { return 1F; }
            public boolean sneaking() { return false; }
            public boolean sprinting() { return false; }
            public boolean moving() { return false; }
            public boolean airborne() { return false; }
            public boolean inWater() { return false; }
            public net.minecraft.resources.ResourceLocation dimension() { return net.minecraft.resources.ResourceLocation.parse("minecraft:overworld"); }
            public net.minecraft.resources.ResourceLocation biome() { return net.minecraft.resources.ResourceLocation.parse("minecraft:plains"); }
            public boolean biomeIn(net.minecraft.resources.ResourceLocation tag) { return false; }
            public boolean daytime() { return true; }
            public int nearbyEntities(double radius, boolean hostileOnly) { return 0; }
            public int attribute(com.respectcraft.profile.CharacterAttribute attribute) { return 5; }
            public boolean equippedWith(net.minecraft.resources.ResourceLocation relic, String classification) { return false; }
            public String element() { return "respectcraft:water"; }
        };
        check(f, water.test(ctx), "condicao de Element nao reconhece o Element da ficha");
        check(f, !new com.respectcraft.relic.RelicCondition.ElementIs(net.minecraft.resources.ResourceLocation.parse("respectcraft:fire")).test(ctx),
                "condicao de Element aceita outro Element");
        // tingimento: mesma semente, mesma aparencia (o compositor do cliente usa a Look como chave)
        for (RelicDefinition d : Relics.all()) {
            if (d.cosmetic().tintMode() != com.respectcraft.relic.RelicCosmeticDef.TintMode.COLORIZE) continue;
            check(f, d.cosmetic().resolve(99L, 0.5).equals(d.cosmetic().resolve(99L, 0.5)), "aparencia instavel " + d.id());
            break;
        }
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("relics: " + what);
    }

    static RelicDefinition parse(String json) {
        return RelicDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalArgumentException::new);
    }

    private static boolean rejected(String json) {
        return RelicDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError();
    }

    // ------------------------------------------------------------------------------------------------

    private static void definitions(List<String> f) {
        check(f, Relics.problems().isEmpty(), "definicoes com problemas: " + Relics.problems());
        for (var id : List.of(Relics.RESONANCE_PRISM, Relics.KINETIC_AEGIS, Relics.STRIDE_BAND)) {
            RelicDefinition def = Relics.get(id);
            check(f, def != null, "prototipo ausente " + id);
            if (def == null) continue;
            check(f, def.problem() == null, "prototipo invalido " + id + ": " + def.problem());
            for (var a : def.abilities()) check(f, RelicAbilityTypes.get(a.type()) != null, "tipo de habilidade desconhecido " + a.type());
            check(f, def.acquisition().devOnly(), "prototipo fora de dev " + id);
            check(f, !def.visual().elements().isEmpty(), "prototipo sem visual " + id);
        }
    }

    private static void rng(List<String> f) {
        RelicDefinition prism = Relics.get(Relics.RESONANCE_PRISM);
        if (prism == null) return;
        // mesma semente = mesmas rolagens (equipar, mover, logout, reiniciar nunca sorteiam de novo)
        check(f, RelicRng.rollAll(prism, 123456789L).equals(RelicRng.rollAll(prism, 123456789L)), "mesma semente, rolagens diferentes");
        Set<Map<String, RelicInstance.Roll>> distinct = new HashSet<>();
        for (long s = 1; s <= 20; s++) distinct.add(RelicRng.rollAll(prism, s));
        check(f, distinct.size() > 10, "sementes diferentes geram quase sempre o mesmo resultado");
        // limites e inteiros
        RelicStatDef hits = prism.stat("hits_to_burst").orElseThrow();
        Set<Double> seen = new HashSet<>();
        boolean bounded = true, integral = true;
        for (long s = 0; s < 3000; s++) {
            for (RelicStatDef stat : prism.stats()) {
                double v = RelicRng.rollAll(prism, s * 7919L).get(stat.id()).value();
                if (v < stat.min() - 1e-9 || v > stat.max() + 1e-9) bounded = false;
                if (stat.numeric() == RelicStatDef.Numeric.INTEGER && v != Math.rint(v)) integral = false;
                if (stat == hits) seen.add(v);
            }
        }
        check(f, bounded, "rolagem fora de [min, max]");
        check(f, integral, "stat inteiro com valor fracionario");
        check(f, seen.containsAll(List.of(3.0, 4.0, 5.0)) && seen.size() == 3, "inteiro discreto nao alcanca 3/4/5: " + seen);
        // menor e melhor: q = 1 e o minimo; qualidade do minimo = 1
        RelicStatDef cd = prism.stat("cooldown").orElseThrow();
        check(f, Math.abs(cd.valueOf(1.0) - cd.min()) < 1e-9 && Math.abs(cd.valueOf(0.0) - cd.max()) < 1e-9, "menor e melhor invertido");
        check(f, Math.abs(cd.qualityOf(cd.min()) - 1.0) < 1e-9 && Math.abs(hits.qualityOf(3) - 1.0) < 1e-9, "qualidade do melhor valor != 1");
        // relatorio de distribuicao (o mesmo do comando)
        for (RelicDefinition def : Relics.all()) {
            List<String> report = RelicCommands.report(def, 2000, 1234L);
            check(f, !report.isEmpty() && report.get(0).endsWith("within bounds: yes"), "relatorio fora dos limites " + def.id());
        }
    }

    private static void distributions(List<String> f) {
        SplittableRandom r = new SplittableRandom(42L);
        int n = 40_000, low = 0, top = 0;
        for (int k = 0; k < n; k++) {
            double q = RelicDistribution.STANDARD.sample(r);
            if (q < 0 || q > 1) { check(f, false, "STANDARD fora de [0,1]"); return; }
            if (q < 0.6) low++;
            if (q >= 0.97) top++;
        }
        check(f, Math.abs(low / (double) n - 0.62) < 0.015, "STANDARD: faixa baixa " + low / (double) n);
        check(f, Math.abs(top / (double) n - 0.01) < 0.004, "STANDARD: faixa alta " + top / (double) n);
        // correlacao: dois stats do mesmo grupo com correlacao 0.8
        RelicDefinition def = parse("""
                {"id":"respectcraft:selftest/corr","stats":[
                  {"id":"a","min":0,"max":1,"distribution":"uniform","group":"g","correlation":0.8},
                  {"id":"b","min":0,"max":1,"distribution":"uniform","group":"g","correlation":0.8},
                  {"id":"c","min":0,"max":1,"distribution":"uniform"}]}""");
        double[] a = new double[4000], b = new double[4000], c = new double[4000];
        for (int k = 0; k < a.length; k++) {
            var rolls = RelicRng.rollAll(def, 1000L + k);
            a[k] = rolls.get("a").value(); b[k] = rolls.get("b").value(); c[k] = rolls.get("c").value();
        }
        check(f, pearson(a, b) > 0.6, "correlacao do grupo fraca: " + pearson(a, b));
        check(f, Math.abs(pearson(a, c)) < 0.08, "stat fora do grupo correlacionado: " + pearson(a, c));
    }

    private static double pearson(double[] x, double[] y) {
        double mx = 0, my = 0;
        for (int i = 0; i < x.length; i++) { mx += x[i]; my += y[i]; }
        mx /= x.length; my /= y.length;
        double sxy = 0, sxx = 0, syy = 0;
        for (int i = 0; i < x.length; i++) {
            sxy += (x[i] - mx) * (y[i] - my); sxx += (x[i] - mx) * (x[i] - mx); syy += (y[i] - my) * (y[i] - my);
        }
        return sxy / Math.sqrt(sxx * syy);
    }

    private static void origin(List<String> f) {
        RelicOriginDef def = new RelicOriginDef(RelicOriginDef.Mode.RANDOM, 30, 40, List.of(), RelicOriginDef.DEFAULT_LABEL);
        SplittableRandom r = new SplittableRandom(9L);
        boolean ok = true, sawLeadingZero = false;
        for (int k = 0; k < 500; k++) {
            String o = def.generate(r);
            if (o.length() < 30 || o.length() > 40 || !RelicOriginDef.valid(o)) ok = false;
            if (o.startsWith("0")) sawLeadingZero = true;
        }
        check(f, ok, "origem fora do tamanho ou com nao-digitos");
        check(f, sawLeadingZero, "origem nunca comeca com zero (zeros a esquerda perdidos?)");
        check(f, RelicOriginDef.valid("0000000000000000000000000000000000000000000000000000000000000001")
                && !RelicOriginDef.valid("12a") && !RelicOriginDef.valid("1".repeat(RelicOriginDef.MAX_DIGITS + 1)), "validacao da origem");
    }

    private static RelicInstance sample(String origin) {
        return new RelicInstance(UUID.fromString("0f0e0d0c-0b0a-4908-8706-050403020100"), Relics.RESONANCE_PRISM, 1, origin,
                -42L, Long.MIN_VALUE + 7, Map.of("burst_damage", new RelicInstance.Roll(0.25, 4.75), "hits_to_burst", new RelicInstance.Roll(1.0, 3.0)),
                77, Map.of("cd:resonance", 1234.0), new RelicInstance.Acquisition("dev", 99L, "Tester"), RelicInstance.FAVORITE);
    }

    private static void codecs(List<String> f) {
        for (String origin : List.of("0000123", "0".repeat(RelicOriginDef.MAX_DIGITS - 1) + "9", "")) {
            RelicInstance in = sample(origin);
            var json = RelicInstance.CODEC.encodeStart(JsonOps.INSTANCE, in).getOrThrow(IllegalStateException::new);
            RelicInstance back = RelicInstance.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(IllegalStateException::new);
            check(f, back.equals(in), "codec da copia perde dados (origem '" + origin + "')");
            ByteBuf buf = Unpooled.buffer();
            RelicInstance.STREAM_CODEC.encode(buf, in);
            check(f, RelicInstance.STREAM_CODEC.decode(buf).equals(in), "pacote da copia perde dados (origem '" + origin + "')");
        }
        // geracao completa: semente mecanica != cosmetica, id unico, origem do tipo
        RelicDefinition prism = Relics.get(Relics.RESONANCE_PRISM);
        if (prism != null) {
            SplittableRandom src = new SplittableRandom(5L);
            RelicInstance a = RelicRng.generate(prism, src, RelicInstance.Acquisition.UNKNOWN);
            RelicInstance b = RelicRng.generate(prism, src, RelicInstance.Acquisition.UNKNOWN);
            check(f, !a.instanceId().equals(b.instanceId()) && a.seed() != a.cosmeticSeed(), "geracao: ids/sementes repetidos");
            check(f, a.rolls().equals(RelicRng.rollAll(prism, a.seed())), "geracao: rolagens nao vem da semente");
            check(f, a.rolls().keySet().equals(prism.stats().stream().map(RelicStatDef::id).collect(java.util.stream.Collectors.toSet())),
                    "geracao: stat sem rolagem");
        }
    }

    private static void quality(List<String> f) {
        RelicDefinition prism = Relics.get(Relics.RESONANCE_PRISM);
        if (prism == null) return;
        Map<String, RelicInstance.Roll> best = new HashMap<>(), worst = new HashMap<>();
        for (RelicStatDef s : prism.stats()) {
            best.put(s.id(), new RelicInstance.Roll(1.0, s.valueOf(1.0)));
            worst.put(s.id(), new RelicInstance.Roll(0.0, s.valueOf(0.0)));
        }
        check(f, Math.abs(RelicQuality.aggregate(prism, best) - 1.0) < 1e-9 && RelicQuality.aggregate(prism, worst) < 1e-9, "qualidade extremos");
        check(f, RelicQuality.band(RelicQuality.DEFAULT_BANDS, 0.98).id().equals("perfect")
                && RelicQuality.band(RelicQuality.DEFAULT_BANDS, 0.0).id().equals("flawed")
                && RelicQuality.band(RelicQuality.DEFAULT_BANDS, 0.6).id().equals("fine"), "faixas de qualidade");
        RelicDefinition band = Relics.get(Relics.STRIDE_BAND);
        if (band != null) {
            Map<String, RelicInstance.Roll> rolls = new HashMap<>(RelicRng.rollAll(band, 3L));
            double before = RelicQuality.aggregate(band, rolls);
            rolls.put("step_bonus", new RelicInstance.Roll(0.0, 0.5));
            check(f, Math.abs(RelicQuality.aggregate(band, rolls) - before) < 1e-12, "stat fixo entra na qualidade");
        }
    }

    private static void stacking(List<String> f) {
        RelicStatDef pct = RelicStatDef.of("p", 0.1, 0.4, RelicStatDef.Direction.HIGHER_BETTER);
        RelicStatDef low = RelicStatDef.of("cd", 3, 8, RelicStatDef.Direction.LOWER_BETTER);
        var add = new com.respectcraft.relic.RelicStacking(com.respectcraft.relic.RelicStacking.Policy.ADDITIVE, 3, java.util.Optional.empty(), 0.5);
        var mul = new com.respectcraft.relic.RelicStacking(com.respectcraft.relic.RelicStacking.Policy.MULTIPLICATIVE, 3, java.util.Optional.empty(), 0.5);
        var bestOnly = new com.respectcraft.relic.RelicStacking(com.respectcraft.relic.RelicStacking.Policy.BEST_ONLY, 3, java.util.Optional.empty(), 0.5);
        var dim = new com.respectcraft.relic.RelicStacking(com.respectcraft.relic.RelicStacking.Policy.DIMINISHING, 3, java.util.Optional.empty(), 0.5);
        check(f, Math.abs(add.aggregate(pct, List.of(0.2, 0.3)) - 0.5) < 1e-9, "aditivo");
        check(f, Math.abs(add.aggregate(pct, List.of(0.4, 0.4, 0.4)) - pct.clampEffective(1.2)) < 1e-9, "aditivo sem limite de seguranca");
        check(f, Math.abs(mul.aggregate(pct, List.of(0.5, 0.5)) - 0.75) < 1e-9, "multiplicativo");
        check(f, Math.abs(bestOnly.aggregate(pct, List.of(0.2, 0.35, 0.1)) - 0.35) < 1e-9, "so o melhor");
        check(f, Math.abs(dim.aggregate(pct, List.of(0.2, 0.3)) - 0.4) < 1e-9, "decrescente");
        check(f, Math.abs(add.aggregate(low, List.of(5.0, 3.5)) - 3.5) < 1e-9, "menor e melhor somado (deve ficar com o melhor)");
    }

    private static final String UNIQUE = """
            {"id":"respectcraft:selftest/u%s","stats":[{"id":"x","min":1,"max":2}]}""";

    private static void slots(List<String> f) {
        RelicDefinition u1 = parse(UNIQUE.formatted(1)), u2 = parse(UNIQUE.formatted(2)), u3 = parse(UNIQUE.formatted(3)), u4 = parse(UNIQUE.formatted(4));
        RelicDefinition stack = parse("""
                {"id":"respectcraft:selftest/stack","stacking":{"policy":"additive","max_copies":2}}""");
        RelicDefinition g1 = parse("""
                {"id":"respectcraft:selftest/g1","stacking":{"policy":"unique","exclusive_group":"aura"}}""");
        RelicDefinition g2 = parse("""
                {"id":"respectcraft:selftest/g2","stacking":{"policy":"unique","exclusive_group":"aura"}}""");
        check(f, RelicRules.EQUIP_SLOTS == 8 && RelicRules.PRIMARY_SLOTS == 3 && RelicRules.SECONDARY_SLOTS == 5, "4.18.0: 3 primarios + 5 secundarios");
        List<RelicRules.Equipped> eq = new ArrayList<>();
        eq.add(new RelicRules.Equipped(0, u1, inst(u1)));
        eq.add(new RelicRules.Equipped(1, u2, inst(u2)));
        check(f, RelicRules.canEquip(u3, inst(u3), -1, eq, true) == RelicRules.Result.OK && RelicRules.firstFree(eq) == 2, "terceiro slot");
        eq.add(new RelicRules.Equipped(2, u3, inst(u3)));
        // primarios cheios: a definicao "both" (padrao) cai no primeiro secundario
        check(f, RelicRules.resolveSlot(u4, -1, eq) == 3 && RelicRules.canEquip(u4, inst(u4), -1, eq, true) == RelicRules.Result.OK, "quarta vai ao secundario i");
        check(f, RelicRules.canEquip(u4, inst(u4), 1, eq, true) == RelicRules.Result.OK, "troca num slot ocupado recusada");
        check(f, RelicRules.canEquip(u4, inst(u4), 7, eq, true) == RelicRules.Result.OK, "secundario v recusado");
        check(f, RelicRules.canEquip(u4, inst(u4), 8, eq, true) == RelicRules.Result.BAD_SLOT, "slot 9 aceito");
        List<RelicRules.Equipped> full = new ArrayList<>(eq);
        for (int k = 3; k < 8; k++) {
            RelicDefinition d = parse(UNIQUE.formatted("f" + k));
            full.add(new RelicRules.Equipped(k, d, inst(d)));
        }
        check(f, RelicRules.canEquip(u4, inst(u4), -1, full, true) == RelicRules.Result.SLOTS_FULL && RelicRules.firstFree(full) == -1, "nona reliquia aceita");
        check(f, RelicRules.canEquip(u1, eq.get(0).instance(), 2, eq, true) == RelicRules.Result.ALREADY_EQUIPPED, "mesma copia duas vezes");
        List<RelicRules.Equipped> one = List.of(new RelicRules.Equipped(0, u1, inst(u1)));
        check(f, RelicRules.canEquip(u1, inst(u1), -1, one, true) == RelicRules.Result.UNIQUE_EQUIPPED, "duplicata de unica equipada");
        // unica vale para o equipamento inteiro (primario I x secundario i)
        check(f, RelicRules.canEquip(u1, inst(u1), 3, one, true) == RelicRules.Result.UNIQUE_EQUIPPED, "unica duplicada entre categorias");
        List<RelicRules.Equipped> two = List.of(new RelicRules.Equipped(0, stack, inst(stack)), new RelicRules.Equipped(1, stack, inst(stack)));
        check(f, RelicRules.canEquip(stack, inst(stack), 2, two, true) == RelicRules.Result.MAX_COPIES, "copias acima do maximo na categoria");
        // as outras politicas contam por categoria: duas primarias + uma secundaria cabem
        check(f, RelicRules.canEquip(stack, inst(stack), -1, two, true) == RelicRules.Result.OK
                && RelicRules.autoSlot(stack, inst(stack), two, c -> true) == 3, "empilhamento por categoria (primarias no limite -> secundaria)");
        check(f, RelicRules.canEquip(stack, inst(stack), 3, two, true) == RelicRules.Result.OK, "empilhamento secundario independente");
        check(f, RelicRules.canEquip(stack, inst(stack), -1, two.subList(0, 1), true) == RelicRules.Result.OK, "segunda copia empilhavel recusada");
        check(f, RelicRules.canEquip(g2, inst(g2), 5, List.of(new RelicRules.Equipped(0, g1, inst(g1))), true) == RelicRules.Result.EXCLUSIVE_GROUP,
                "grupo exclusivo entre categorias");
        check(f, RelicRules.canEquip(u4, inst(u4), -1, List.of(), false) == RelicRules.Result.CONDITIONS, "condicoes de equipar");
        check(f, RelicRules.canEquip(null, inst(u4), -1, List.of(), true) == RelicRules.Result.UNKNOWN_DEFINITION, "tipo desconhecido");
        categories(f);
    }

    /** Etapa 4.18.0: elegibilidade por categoria, tipos de material, movimentos, teclas, visibilidade e acervo. */
    private static void categories(List<String> f) {
        RelicDefinition secOnly = parse("""
                {"id":"respectcraft:selftest/sec","equip":"secondary"}""");
        RelicDefinition priOnly = parse("""
                {"id":"respectcraft:selftest/pri","equip":{"slots":["primary"]}}""");
        RelicDefinition prefSec = parse("""
                {"id":"respectcraft:selftest/pref","equip":{"slots":["secondary","primary"],
                 "secondary":{"stacking":{"policy":"additive","max_copies":5},"conditions":[{"type":"health_above","fraction":0.5}]}}}""");
        RelicDefinition craft = parse("""
                {"id":"respectcraft:selftest/craft","kind":"crafting_material","material":{"tags":["cosmic_gem"],"set":"stones"}}""");
        RelicDefinition frag = parse("""
                {"id":"respectcraft:selftest/frag","kind":"fragment"}""");
        RelicDefinition func = parse("""
                {"id":"respectcraft:selftest/func","kind":"functional_material"}""");
        RelicDefinition catalyst = parse("""
                {"id":"respectcraft:selftest/cat","kind":"fusion_catalyst","equip":"secondary"}""");
        check(f, Relics.problems().isEmpty() && secOnly.problem() == null && priOnly.problem() == null && prefSec.problem() == null, "definicoes de categoria");
        check(f, secOnly.slots().equals(List.of(RelicSlotCategory.SECONDARY)) && !secOnly.allows(RelicSlotCategory.PRIMARY), "atalho secondary");
        check(f, parse(UNIQUE.formatted("both")).slots().equals(List.of(RelicSlotCategory.PRIMARY, RelicSlotCategory.SECONDARY)), "padrao = as duas");
        check(f, RelicRules.canEquip(secOnly, inst(secOnly), 0, List.of(), true) == RelicRules.Result.WRONG_CATEGORY, "so secundaria num primario");
        check(f, RelicRules.resolveSlot(secOnly, -1, List.of()) == 3 && RelicRules.resolveSlot(prefSec, -1, List.of()) == 3, "preferencia de categoria");
        check(f, RelicRules.canEquip(priOnly, inst(priOnly), 4, List.of(), true) == RelicRules.Result.WRONG_CATEGORY, "so primaria num secundario");
        check(f, prefSec.stacking(RelicSlotCategory.SECONDARY).allowedCopies() == 5 && prefSec.stacking(RelicSlotCategory.PRIMARY).allowedCopies() == 1
                && prefSec.equipConditions(RelicSlotCategory.SECONDARY).size() == 1 && prefSec.equipConditions(RelicSlotCategory.PRIMARY).isEmpty(),
                "regras proprias por categoria");
        // classificacao separada da elegibilidade
        check(f, craft.kind() == RelicKind.CRAFTING_MATERIAL && !craft.equippable() && craft.problem() == null && craft.ingredient()
                && craft.material().tags().equals(List.of("cosmic_gem")) && craft.material().set().orElse("").equals("stones"), "material so de criacao");
        check(f, RelicRules.canEquip(craft, inst(craft), -1, List.of(), true) == RelicRules.Result.NOT_EQUIPPABLE
                && RelicRules.canEquip(craft, inst(craft), 0, List.of(), true) == RelicRules.Result.NOT_EQUIPPABLE, "material so de criacao equipado");
        check(f, !frag.equippable() && func.equippable() && func.slots().size() == 2 && catalyst.slots().equals(List.of(RelicSlotCategory.SECONDARY)),
                "padroes por tipo (fragmento sem encaixe, material funcional equipavel, catalisador com override)");
        check(f, rejected("""
                {"id":"respectcraft:selftest/cm2","kind":"crafting_material","equip":"primary"}"""), "material so de criacao com encaixe aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/st9","equip":{"primary":{"stacking":{"policy":"additive","max_copies":4}}}}"""),
                "max_copies acima dos 3 primarios aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/bad","equip":"tertiary"}""") && rejected("""
                {"id":"respectcraft:selftest/bad2","kind":"legendary_thing"}"""), "categoria/tipo desconhecido aceito");
        RelicDefinition back = RelicDefinition.CODEC.parse(JsonOps.INSTANCE, RelicDefinition.CODEC.encodeStart(JsonOps.INSTANCE, prefSec)
                .getOrThrow(IllegalStateException::new)).getOrThrow(IllegalStateException::new);
        check(f, back.slots().equals(prefSec.slots()) && back.stacking(RelicSlotCategory.SECONDARY).equals(prefSec.stacking(RelicSlotCategory.SECONDARY))
                && back.kind() == prefSec.kind(), "codec de equip/kind perde dados");
        // movimentos validados nas duas categorias
        RelicDefinition both = parse(UNIQUE.formatted("mv"));
        List<RelicRules.Equipped> eq = List.of(new RelicRules.Equipped(0, both, inst(both)), new RelicRules.Equipped(3, secOnly, inst(secOnly)));
        check(f, RelicRules.canMove(eq, 0, 4, true, true) == RelicRules.Result.OK, "mover para secundario livre");
        check(f, RelicRules.canMove(eq, 3, 1, true, true) == RelicRules.Result.WRONG_CATEGORY, "secundaria movida para primario");
        check(f, RelicRules.canMove(eq, 0, 3, true, true) == RelicRules.Result.WRONG_CATEGORY, "troca leva so-secundaria ao primario");
        check(f, RelicRules.canMove(eq, 5, 0, true, true) == RelicRules.Result.NOT_FOUND && RelicRules.canMove(eq, 0, 9, true, true) == RelicRules.Result.BAD_SLOT,
                "movimento de slot vazio/invalido");
        // teclas: a N-esima equipada com ativa, na ordem dos slots
        boolean[] keyed = {false, true, false, true, false, false, true, true};
        check(f, RelicRules.slotForKey(0, keyed) == 1 && RelicRules.slotForKey(1, keyed) == 3 && RelicRules.slotForKey(3, keyed) == 7
                && RelicRules.slotForKey(4, keyed) == -1 && RelicRules.keyForSlot(6, keyed) == 2 && RelicRules.keyForSlot(0, keyed) == -1, "teclas por slot");
        // visibilidade: nunca muda o que esta equipado; global > categoria > slot
        check(f, RelicVisibility.visible(0, 0, 0) && !RelicVisibility.visible(0, RelicVisibility.HIDE_ALL, 0)
                && !RelicVisibility.visible(1, RelicVisibility.HIDE_PRIMARY, 0) && RelicVisibility.visible(4, RelicVisibility.HIDE_PRIMARY, 0)
                && !RelicVisibility.visible(4, RelicVisibility.HIDE_SECONDARY, 0) && !RelicVisibility.visible(5, 0, 1 << 5)
                && !RelicVisibility.visible(8, 0, 0), "regras de visibilidade");
        // fila pendente: so cabe a sobra do acervo, nada e descartado
        check(f, RelicRules.pendingToStore(30, 36, 10) == 6 && RelicRules.pendingToStore(36, 36, 4) == 0 && RelicRules.pendingToStore(40, 36, 2) == 0,
                "fila pendente");
        RelicInstance a = inst(both);
        UUID fresh = new UUID(7L, 9L);
        RelicInstance re = a.withInstanceId(fresh);
        check(f, re.instanceId().equals(fresh) && re.rolls().equals(a.rolls()) && re.origin().equals(a.origin()) && re.seed() == a.seed()
                && re.cosmeticSeed() == a.cosmeticSeed() && re.xp() == a.xp() && re.acquired().equals(a.acquired()), "nova identidade muda as rolagens");
        loadoutCodec(f, a);
    }

    /** Acervo da 4.17.1 (3 equipadas, sem format) abre com as tres em I-III; entradas extras nunca somem. */
    private static void loadoutCodec(List<String> f, RelicInstance sample) {
        var stackCodec = net.minecraft.world.item.ItemStack.OPTIONAL_CODEC;
        java.util.function.Function<RelicInstance, com.google.gson.JsonElement> js = r ->
                stackCodec.encodeStart(JsonOps.INSTANCE, com.respectcraft.relic.RelicItems.stack(r)).getOrThrow(IllegalStateException::new);
        RelicDefinition d = parse(UNIQUE.formatted("lc"));
        List<RelicInstance> copies = new ArrayList<>();
        for (int k = 0; k < 11; k++) copies.add(k == 0 ? sample : inst(d));
        com.google.gson.JsonObject legacy = new com.google.gson.JsonObject();
        com.google.gson.JsonArray eqArr = new com.google.gson.JsonArray(), stArr = new com.google.gson.JsonArray();
        for (int k = 0; k < 3; k++) eqArr.add(js.apply(copies.get(k)));
        stArr.add(js.apply(copies.get(3)));
        legacy.add("equipped", eqArr);
        legacy.add("storage", stArr);
        legacy.addProperty("hidden", 0b101);
        RelicLoadout l = RelicLoadout.CODEC.parse(JsonOps.INSTANCE, legacy).getOrThrow(IllegalStateException::new);
        boolean order = true;
        for (int k = 0; k < 3; k++) order &= copies.get(k).equals(com.respectcraft.relic.RelicItems.instance(l.equipped(k)));
        for (int k = 3; k < 8; k++) order &= l.equipped(k).isEmpty();
        check(f, order && l.loadedFormat() == 1 && l.hiddenMask() == 0b101 && l.storage().size() == 1 && l.pending().isEmpty()
                && l.conflict() == RelicVisibility.ConflictMode.PER_RELIC && l.copies() == 4, "migracao 4.17.1 -> 4.18.0 (3 em I-III)");
        // regravado no formato 2 e relido igual
        var again = RelicLoadout.CODEC.parse(JsonOps.INSTANCE, RelicLoadout.CODEC.encodeStart(JsonOps.INSTANCE, l).getOrThrow(IllegalStateException::new))
                .getOrThrow(IllegalStateException::new);
        check(f, again.loadedFormat() == RelicLoadout.FORMAT && again.copies() == 4 && again.hiddenMask() == 0b101
                && com.respectcraft.relic.RelicItems.instance(again.equipped(2)).equals(copies.get(2)), "acervo formato 2 perde dados");
        // save adulterado com 10 equipadas: as duas extras voltam ao acervo (nada apagado)
        com.google.gson.JsonObject tamper = new com.google.gson.JsonObject();
        com.google.gson.JsonArray many = new com.google.gson.JsonArray();
        for (int k = 0; k < 10; k++) many.add(js.apply(copies.get(k)));
        tamper.add("equipped", many);
        tamper.addProperty("visibility", RelicVisibility.HIDE_ALL);
        RelicLoadout t = RelicLoadout.CODEC.parse(JsonOps.INSTANCE, tamper).getOrThrow(IllegalStateException::new);
        check(f, t.copies() == 10 && t.equippedCount() == 8 && t.storage().size() == 2, "entradas alem dos oito slots apagadas");
        // Etapa 4.18.1.1: dono no servidor. Um pedido so acha copias no acervo de quem mandou: o id de uma copia do acervo
        // de outro jogador (pacote forjado de especializacao/favorita/protecao/equipar) nao acha nada.
        java.util.UUID foreign = com.respectcraft.relic.RelicItems.instance(l.equipped(0)).instanceId();
        check(f, !com.respectcraft.relic.RelicService.stackOf(l, foreign).isEmpty()
                        && com.respectcraft.relic.RelicService.stackOf(t, copies.get(10).instanceId()).isEmpty()
                        && com.respectcraft.relic.RelicService.stackOf(new RelicLoadout(), foreign).isEmpty()
                        && com.respectcraft.relic.RelicService.stackOf(l, null).isEmpty(),
                "copia de outro jogador alcancavel por id");
        // visibilidade nunca muda a jogabilidade: a lista do motor de efeitos ignora o visual
        check(f, com.respectcraft.relic.RelicService.equipped(t).size() == 8 && !t.drawn(0) && !t.drawn(7), "visibilidade alterou o equipamento");
    }

    private static long nextSeed = 1L;

    /** Copia nova (id unico) com semente fixa e crescente: o teste e sempre o mesmo. */
    private static RelicInstance inst(RelicDefinition def) {
        return RelicRng.generate(def, new SplittableRandom(nextSeed++), RelicInstance.Acquisition.UNKNOWN);
    }

    private static void cooldowns(List<String> f) {
        long now = 1000, period = 100;
        RelicCooldowns.Charges c = RelicCooldowns.charges(null, null, 3, now, period);
        check(f, c.current() == 3, "cargas comecam cheias");
        c = RelicCooldowns.use(c, 3, now, period);
        check(f, c.current() == 2 && c.nextAt() == now + period, "gasto de carga");
        c = RelicCooldowns.use(c, 3, now + 10, period);
        check(f, c.current() == 1 && c.nextAt() == now + period, "segunda carga mudou o relogio");
        RelicCooldowns.Charges later = RelicCooldowns.charges((double) c.current(), (double) c.nextAt(), 3, now + period, period);
        check(f, later.current() == 2 && later.nextAt() == now + 2 * period, "recarga de uma carga");
        RelicCooldowns.Charges full = RelicCooldowns.charges((double) c.current(), (double) c.nextAt(), 3, now + 10 * period, period);
        check(f, full.current() == 3 && full.nextAt() == 0, "recarga completa");
        check(f, !RelicCooldowns.ready(1050.0, 1000) && RelicCooldowns.ready(1000.0, 1000) && RelicCooldowns.ready(null, 0), "recarga simples");
        check(f, RelicCooldowns.ticks(0.01) == 1 && RelicCooldowns.ticks(3.5) == 70, "segundos para ticks");
    }

    private static void progression(List<String> f) {
        RelicDefinition aegis = Relics.get(Relics.KINETIC_AEGIS);
        if (aegis == null || aegis.progression().isEmpty()) { check(f, false, "egide sem progressao"); return; }
        RelicProgressionDef p = aegis.progression().get();
        boolean mono = true;
        for (int lv = 2; lv <= p.maxLevel(); lv++) if (RelicProgression.xpToReach(p, lv) <= RelicProgression.xpToReach(p, lv - 1)) mono = false;
        check(f, mono && RelicProgression.xpToReach(p, 1) == 0, "curva de XP nao cresce");
        check(f, RelicProgression.level(p, RelicProgression.xpToReach(p, 5)) == 5 && RelicProgression.level(p, RelicProgression.xpToReach(p, 5) - 1) == 4,
                "nivel pela XP");
        check(f, RelicProgression.level(p, Integer.MAX_VALUE) == p.maxLevel(), "nivel acima do maximo");
        check(f, RelicProgression.rank(p, 4).map(r -> r.id()).orElse("").equals("attuned"), "posto pelo nivel");
        var a1 = RelicProgression.award(p, Map.of(), "damage_prevented", 3.0, 100, 0);
        check(f, a1.xp() == 6, "premio de XP: " + a1.xp());
        check(f, RelicProgression.award(p, a1.state(), "damage_prevented", 3.0, 105, 6).xp() == 0, "anti-farm: intervalo ignorado");
        check(f, RelicProgression.award(p, a1.state(), "damage_prevented", 0.5, 200, 6).xp() == 0, "anti-farm: minimo ignorado");
        check(f, RelicProgression.award(p, a1.state(), "unknown", 50, 200, 6).xp() == 0, "fonte desconhecida premiada");
        Map<String, Double> state = Map.of();
        int total = 0;
        for (int k = 0; k < 100; k++) {
            var aw = RelicProgression.award(p, state, "damage_prevented", 100.0, 1000 + k * 11L, total);
            total += aw.xp();
            state = aw.state();
        }
        check(f, total <= 80, "anti-farm: teto por minuto ignorado (" + total + ")");
        RelicDefinition band = Relics.get(Relics.STRIDE_BAND);
        if (band != null) check(f, RelicProgression.level(band, sample("1")) == 1, "reliquia sem progressao fora do nivel 1");
    }

    private static void math(List<String> f) {
        RelicDefinition prism = Relics.get(Relics.RESONANCE_PRISM);
        if (prism == null) return;
        Map<CharacterAttribute, Integer> base = new EnumMap<>(CharacterAttribute.class), strong = new EnumMap<>(CharacterAttribute.class);
        for (CharacterAttribute a : CharacterAttribute.values()) { base.put(a, CharacterAttribute.BASE); strong.put(a, CharacterAttribute.MAX); }
        RelicStatDef cd = prism.stat("cooldown").orElseThrow(), dmg = prism.stat("burst_damage").orElseThrow();
        var b0 = RelicMath.effective(cd, 5.0, 1, base, 0, 0);
        check(f, Math.abs(b0.total() - 5.0) < 1e-9 && b0.progression() == 0 && b0.scaling() == 0, "sem bonus o efetivo e o intrinseco");
        var b1 = RelicMath.effective(cd, 5.0, 1, strong, 0, 0.15);
        check(f, b1.total() < 5.0 && b1.total() >= cd.floor() - 1e-9 && b1.scaling() < 0 && b1.synergy() < 0, "recarga (menor e melhor) nao melhora");
        var b2 = RelicMath.effective(cd, 1.6, 1, strong, 2.0, 0.5);
        check(f, Math.abs(b2.total() - cd.floor()) < 1e-9 && b2.clamped(), "piso de seguranca da recarga");
        var b3 = RelicMath.effective(dmg, 6.0, 1, strong, 0.25, 0);
        check(f, b3.total() > 6.0 && b3.total() <= dmg.ceiling() + 1e-9 && b3.conditional() > 0, "dano nao escala");
        var b4 = RelicMath.effective(dmg, 6.0, 1, strong, 50, 50);
        check(f, b4.total() <= dmg.ceiling() + 1e-9, "teto de seguranca do dano");
        RelicStatDef chain = prism.stat("chain_targets").orElseThrow();
        var b5 = RelicMath.effective(chain, 2, 1, strong, 0, 0);
        check(f, b5.total() == Math.rint(b5.total()) && b5.total() <= chain.ceiling(), "inteiro efetivo fracionario");
        check(f, Math.abs(RelicMath.improve(cd, 6.0, 0.5) - 4.0) < 1e-9 && Math.abs(RelicMath.improve(dmg, 4.0, 0.5) - 6.0) < 1e-9,
                "melhoria relativa");
    }

    private static void cosmetic(List<String> f) {
        RelicDefinition prism = Relics.get(Relics.RESONANCE_PRISM);
        if (prism == null) return;
        RelicCosmeticDef c = prism.cosmetic();
        check(f, c.resolve(77L, 0.5).equals(c.resolve(77L, 0.5)), "aparencia nao deterministica");
        Set<Integer> gems = new HashSet<>();
        boolean subtle = true;
        for (long s = 0; s < 200; s++) {
            RelicCosmeticDef.Look look = c.resolve(s * 104729L, 0.5);
            gems.add(look.gem());
            if (Math.abs(look.hueShift()) > c.hueRange() + 1e-6) subtle = false;
            if ((look.gem() >>> 24) != 0xFF) subtle = false;
        }
        check(f, subtle, "tingimento passa do limite do tipo");
        check(f, gems.size() > 50, "pouca variacao de cor entre copias: " + gems.size());
        check(f, RelicCosmeticDef.shift(0xFF336699, 0F, 1F, 1F) == 0xFF336699, "HSV sem mudanca altera a cor");
    }

    private static void layout(List<String> f) {
        RelicVisualLayout.Request a = new RelicVisualLayout.Request(0, 0, RelicAnchor.CHEST, null, RelicAnchor.NECK, RelicVisualDef.Conflict.SHIFT);
        RelicVisualLayout.Request b = new RelicVisualLayout.Request(1, 0, RelicAnchor.CHEST, null, RelicAnchor.NECK, RelicVisualDef.Conflict.SHIFT);
        var shift = RelicVisualLayout.resolve(List.of(a, b));
        check(f, shift.get(0).visible() && shift.get(1).visible() && shift.get(1).stackIndex() == 1, "conflito SHIFT");
        RelicVisualLayout.Request fb = new RelicVisualLayout.Request(1, 0, RelicAnchor.CHEST, null, RelicAnchor.NECK, RelicVisualDef.Conflict.FALLBACK);
        var fall = RelicVisualLayout.resolve(List.of(a, fb));
        check(f, fall.get(1).anchor() == RelicAnchor.NECK && fall.get(1).visible(), "conflito FALLBACK");
        RelicVisualLayout.Request hide = new RelicVisualLayout.Request(1, 0, RelicAnchor.CHEST, null, null, RelicVisualDef.Conflict.HIDE);
        check(f, !RelicVisualLayout.resolve(List.of(a, hide)).get(1).visible(), "conflito HIDE");
        RelicVisualLayout.Request f1 = new RelicVisualLayout.Request(0, 0, RelicAnchor.FLOAT, null, null, RelicVisualDef.Conflict.HIDE);
        RelicVisualLayout.Request f2 = new RelicVisualLayout.Request(1, 0, RelicAnchor.FLOAT, null, null, RelicVisualDef.Conflict.HIDE);
        var floats = RelicVisualLayout.resolve(List.of(f1, f2));
        check(f, floats.get(1).visible() && floats.get(1).stackIndex() == 1, "ancoras livres nunca escondem");
        // Etapa 4.18.0: modo do dono e prioridade das primarias (a ordem da entrada nao decide)
        RelicVisualLayout.Request sec = new RelicVisualLayout.Request(6, 0, RelicAnchor.CHEST, null, null, RelicVisualDef.Conflict.SHIFT);
        RelicVisualLayout.Request pri = new RelicVisualLayout.Request(1, 0, RelicAnchor.CHEST, null, null, RelicVisualDef.Conflict.SHIFT);
        var hidden = RelicVisualLayout.resolve(List.of(sec, pri), RelicVisibility.ConflictMode.HIDE);
        check(f, hidden.get(1).visible() && !hidden.get(0).visible() && hidden.get(0).request().slot() == 6, "conflito HIDE do dono (primaria vence)");
        var shifted = RelicVisualLayout.resolve(List.of(a, hide), RelicVisibility.ConflictMode.SHIFT);
        check(f, shifted.get(1).visible() && shifted.get(1).stackIndex() == 1, "conflito SHIFT do dono sobrepoe a definicao");
        check(f, RelicVisualLayout.resolve(List.of(a, hide), RelicVisibility.ConflictMode.PER_RELIC).get(1).visible() == false, "PER_RELIC usa a definicao");
        List<RelicVisualLayout.Request> eight = new ArrayList<>();
        for (int k = 0; k < 8; k++) eight.add(new RelicVisualLayout.Request(k, 0, RelicAnchor.FLOAT, null, null, RelicVisualDef.Conflict.HIDE));
        var all8 = RelicVisualLayout.resolve(eight, RelicVisibility.ConflictMode.HIDE);
        boolean ok8 = all8.size() == 8;
        for (var p : all8) ok8 &= p.visible();
        check(f, ok8, "oito reliquias flutuantes");
    }

    private static void migration(List<String> f) {
        RelicDefinition v1 = parse("""
                {"id":"respectcraft:selftest/mig","version":1,"stats":[{"id":"a","min":1,"max":9}]}""");
        RelicDefinition v2 = parse("""
                {"id":"respectcraft:selftest/mig","version":2,"stats":[{"id":"a","min":1,"max":9},{"id":"b","min":2,"max":4}]}""");
        RelicInstance old = RelicRng.generate(v1, new SplittableRandom(3L), RelicInstance.Acquisition.UNKNOWN);
        check(f, RelicMigration.needed(v2, old) && !RelicMigration.needed(v1, old), "migracao: deteccao");
        RelicInstance now = RelicMigration.migrate(v2, old);
        check(f, now.rolls().get("a").equals(old.rolls().get("a")), "migracao sorteou de novo um stat existente");
        check(f, now.rolls().containsKey("b") && now.rolls().get("b").equals(RelicMigration.migrate(v2, old).rolls().get("b")),
                "migracao: stat novo ausente ou nao deterministico");
        check(f, now.instanceId().equals(old.instanceId()) && now.origin().equals(old.origin()) && now.seed() == old.seed(), "migracao trocou a identidade");
    }

    private static void rejects(List<String> f) {
        check(f, rejected("""
                {"id":"respectcraft:selftest/r1","stats":[{"id":"a","min":1,"max":2,"distribution":{"type":"gaussian"}}]}"""), "distribuicao desconhecida aceita");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r2","cosmetic":{"gem":"#GG0000"}}"""), "cor invalida aceita");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r3","abilities":[{"id":"x","type":"respectcraft:resonance","activation":"sometimes"}]}"""), "ativacao invalida aceita");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r4","stats":[{"id":"a","min":5,"max":1}]}"""), "min > max aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r5","stats":[{"id":"a","min":1,"max":2},{"id":"a","min":1,"max":2}]}"""), "stat repetido aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r6","conditional":[{"stat":"a","bonus":0.2,"conditions":[{"type":"phase_of_moon"}]}]}"""), "condicao desconhecida aceita");
        check(f, parse("""
                {"id":"respectcraft:selftest/ok","cosmetic":{"gem":"#12abef"}}""").cosmetic().gem() == 0xFF12ABEF, "cor #RRGGBB");
    }
}
