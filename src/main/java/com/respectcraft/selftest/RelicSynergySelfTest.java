package com.respectcraft.selftest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.quest.QuestReward;
import com.respectcraft.relic.RelicCondition;
import com.respectcraft.relic.RelicContext;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicRewards;
import com.respectcraft.relic.RelicSynergies;
import com.respectcraft.relic.Relics;
import com.respectcraft.relic.synergy.SlotRole;
import com.respectcraft.relic.synergy.SynergyCondition;
import com.respectcraft.relic.synergy.SynergyEngine;
import com.respectcraft.relic.synergy.SynergyMember;
import com.respectcraft.relic.synergy.SynergyResult;
import com.respectcraft.relic.synergy.SynergyRulesCheck;
import com.respectcraft.relic.synergy.SynergySnapshot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;

/**
 * Sinergias de reliquias (Etapa 4.18.4), rodadas pelo {@code /respectcraft selftest}: as regras do motor puro
 * ({@link SynergyRulesCheck}), o leitor JSON de verdade ({@link RelicSynergies#parseForTest}) com definicoes boas e
 * ruins (cada recusa sozinha, o resto carrega), a ponte para condicoes de reliquia existentes, a condicao
 * {@code synergy} das habilidades, tags de reliquia, regras de recompensa e recompensas de missao. Reliquias
 * sinteticas {@code respectcraft:selftest/*}: nenhum id de conteudo e nomeado. Valores esperados calculados a mao.
 */
final class RelicSynergySelfTest {
    private RelicSynergySelfTest() {}

    static void run(List<String> f) {
        rules(f);
        tags(f);
        reader(f);
        refusals(f);
        conditions(f);
        rewards(f);
        quests(f);
        fixtures(f);
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("relic synergy: " + what);
    }

    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-9; }

    private static RelicDefinition relic(String json) {
        return RelicDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalArgumentException::new);
    }

    private static boolean rejected(String json) {
        try {
            return RelicDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Reliquias sinteticas para o leitor: duas de jogo (A, B) e uma dev_only (D). */
    private static final RelicDefinition A = relic("""
            {"id":"respectcraft:selftest/syn_a","classification":"offense","rarity":"rare","tags":["syn.flame","syn.blade"],
             "acquisition":{"dev_only":false}}""");
    private static final RelicDefinition B = relic("""
            {"id":"respectcraft:selftest/syn_b","classification":"defense","tags":["syn.frost"],"acquisition":{"dev_only":false}}""");
    private static final RelicDefinition D = relic("""
            {"id":"respectcraft:selftest/syn_d","classification":"defense","acquisition":{"dev_only":true}}""");
    private static final Function<ResourceLocation, RelicDefinition> RELICS = id ->
            id.equals(A.id()) ? A : id.equals(B.id()) ? B : id.equals(D.id()) ? D : null;

    private static Map<ResourceLocation, JsonElement> files(String... pairs) {
        Map<ResourceLocation, JsonElement> m = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put(ResourceLocation.parse(pairs[i]), JsonParser.parseString(pairs[i + 1]));
        return m;
    }

    private static SynergyMember member(int slot, RelicDefinition d, String instance) {
        return new SynergyMember(slot, slot < 3 ? SlotRole.PRIMARY : SlotRole.SECONDARY, d.id().toString(), instance, d.classification(),
                Set.copyOf(d.tags()), d.rarity().ordinal(), 1, 0, Set.of(), false);
    }

    private static void rules(List<String> f) {
        SynergyRulesCheck.Report r = SynergyRulesCheck.run(20260412L, 200);
        for (String x : r.failures()) check(f, false, "engine rule: " + x);
        check(f, r.checks() > 300, "engine rule check ran too few checks: " + r.checks());
    }

    private static void tags(List<String> f) {
        check(f, A.tags().equals(List.of("syn.flame", "syn.blade")), "relic tags read in order: " + A.tags());
        check(f, relic("{\"id\":\"respectcraft:selftest/syn_c\"}").tags().isEmpty(), "relic without tags has an empty list");
        check(f, rejected("{\"id\":\"respectcraft:selftest/syn_bad\",\"tags\":[\"Upper Case\"]}"), "invalid tag accepted");
        check(f, rejected("{\"id\":\"respectcraft:selftest/syn_bad\",\"tags\":[\"a\",\"a\"]}"), "duplicate tag accepted");
        StringBuilder many = new StringBuilder("{\"id\":\"respectcraft:selftest/syn_bad\",\"tags\":[");
        for (int i = 0; i < 33; i++) many.append(i == 0 ? "" : ",").append("\"t").append(i).append('"');
        check(f, rejected(many.append("]}").toString()), "33 tags accepted (limit 32)");
        check(f, RelicDefinition.validTag("ns:path/a.b-c_d") && !RelicDefinition.validTag("") && !RelicDefinition.validTag("x".repeat(65)),
                "tag syntax rule");
    }

    private static final String PAIR = """
            {"when":{"type":"pair","primary":{"relic":"respectcraft:selftest/syn_a"},"secondary":{"tag":"syn.frost"}},
             "effects":[{"type":"stat","target":{"tag":"syn.blade"},"stat":"edge","amount":0.1},
                        {"type":"attribute","attribute":"minecraft:generic.armor","amount":2}]}""";
    private static final String LOW = """
            {"when":[{"type":"equipped","classification":"defense"},{"type":"health_below","fraction":0.5}],
             "effects":[{"type":"attribute","attribute":"minecraft:generic.armor","amount":1,"group":"g",
                         "stacking":{"policy":"diminishing","falloff":0.5}}]}""";
    private static final String LOW2 = """
            {"when":{"type":"all","conditions":[{"type":"health_below","fraction":0.5},
                     {"type":"character_attribute","attribute":"intelligence","min":5}]},
             "effects":[{"type":"attribute","attribute":"minecraft:generic.armor","amount":1,"group":"g",
                         "stacking":{"policy":"diminishing","falloff":0.5}},
                        {"type":"flag","flag":"respectcraft:selftest/low"}]}""";
    private static final String DEV = """
            {"dev_only":true,"when":{"type":"equipped","tag":"syn.flame"},
             "effects":[{"type":"attribute","attribute":"minecraft:generic.luck","amount":1}]}""";

    private static void reader(List<String> f) {
        var files = files("respectcraft:t/pair", PAIR, "respectcraft:t/low", LOW, "respectcraft:t/low2", LOW2, "respectcraft:t/dev", DEV);
        RelicSynergies.Active all = RelicSynergies.parseForTest(files, RELICS, true);
        check(f, all.catalog().problems().isEmpty(), "valid synergies refused: " + all.catalog().problems());
        check(f, all.catalog().size() == 4, "4 synergies expected, got " + all.catalog().size());
        check(f, all.externals().size() == 1, "the same world condition used twice is one table entry, got " + all.externals().size());
        check(f, all.catalog().anyDynamic(), "a catalog with a world condition is dynamic");
        RelicSynergies.Active noDev = RelicSynergies.parseForTest(files, RELICS, false);
        check(f, noDev.catalog().size() == 3 && noDev.catalog().get("respectcraft:t/dev") == null, "dev_only synergy kept with fixtures off");

        // avaliacao: par + condicao externa respondida pela condicao de reliquia de verdade
        List<SynergyMember> ms = List.of(member(0, A, "a1"), member(3, B, "b1"));
        Map<String, Integer> attrs = Map.of(CharacterAttribute.INTELIGENCIA.id(), 6);
        SynergySnapshot snap = new SynergySnapshot(ms, attrs, "");
        TestContext healthy = new TestContext(1.0F), hurt = new TestContext(0.25F);
        SynergyResult up = SynergyEngine.evaluate(all.catalog(), snap, RelicSynergies.externals(all.externals(), healthy));
        check(f, up.isActive("respectcraft:t/pair") && !up.isActive("respectcraft:t/low"), "healthy: only the pair is active, got " + up.active());
        check(f, near(up.statBonus(0, "edge"), 0.1) && near(up.statBonus(3, "edge"), 0), "stat bonus only on the targeted blade");
        check(f, armor(up) == 2.0, "healthy armor = 2, got " + armor(up));
        SynergyResult down = SynergyEngine.evaluate(all.catalog(), snap, RelicSynergies.externals(all.externals(), hurt));
        // grupo g: 1 + 1*0.5 = 1.5 (retorno decrescente) somado ao +2 sem grupo
        check(f, near(armor(down), 3.5), "hurt armor = 2 + (1 + 0.5) = 3.5, got " + armor(down));
        check(f, down.dynamic() && down.hasFlag("respectcraft:selftest/low"), "hurt result reads the world and sets the flag");
        check(f, !down.isActive("respectcraft:t/dev"), "dev_only synergy ignores non-dev relics");
        SynergyResult lowInt = SynergyEngine.evaluate(all.catalog(), new SynergySnapshot(ms, Map.of(CharacterAttribute.INTELIGENCIA.id(), 4), ""),
                RelicSynergies.externals(all.externals(), hurt));
        check(f, near(armor(lowInt), 3.0) && !lowInt.hasFlag("respectcraft:selftest/low"), "attribute gate: intelligence 4 < 5 drops the second source");
        // par de chama com chama: a MESMA copia nas duas categorias nao fecha par consigo; duas copias fecham
        RelicSynergies.Active twin = RelicSynergies.parseForTest(files("respectcraft:t/twin", """
                {"when":{"type":"pair","primary":{"tag":"syn.flame"},"secondary":{"tag":"syn.flame"}},
                 "effects":[{"type":"flag","flag":"respectcraft:selftest/twin"}]}"""), RELICS, true);
        SynergyResult same = SynergyEngine.evaluate(twin.catalog(), new SynergySnapshot(List.of(member(0, A, "a1"), member(3, A, "a1")), attrs, ""),
                SynergyCondition.Externals.NONE);
        SynergyResult two = SynergyEngine.evaluate(twin.catalog(), new SynergySnapshot(List.of(member(0, A, "a1"), member(3, A, "a2")), attrs, ""),
                SynergyCondition.Externals.NONE);
        check(f, !same.isActive("respectcraft:t/twin") && two.isActive("respectcraft:t/twin"), "a pair needs two different copies");
        check(f, SynergyEngine.evaluate(all.catalog(), new SynergySnapshot(List.of(), attrs, ""), SynergyCondition.Externals.NONE) == SynergyResult.NONE,
                "empty loadout gives no synergy");
    }

    private static double armor(SynergyResult r) {
        double t = 0;
        for (SynergyResult.AttributeChange c : r.attributes()) if (c.attribute().equals("minecraft:generic.armor")) t += c.amount();
        return t;
    }

    /** Cada definicao ruim e recusada sozinha, com mensagem, e as boas continuam. */
    private static void refusals(List<String> f) {
        String[][] bad = {
                {"unknown field", "{\"when\":[],\"effects\":[],\"surprise\":1}"},
                {"unknown relic", "{\"when\":{\"type\":\"equipped\",\"relic\":\"respectcraft:selftest/missing\"},\"effects\":[]}"},
                {"gameplay synergy naming a dev_only relic", "{\"when\":{\"type\":\"equipped\",\"relic\":\"respectcraft:selftest/syn_d\"},"
                        + "\"effects\":[{\"type\":\"flag\",\"flag\":\"respectcraft:t/x\"}]}"},
                {"dev_only relic through equipped_with", "{\"when\":{\"type\":\"not\",\"condition\":{\"type\":\"equipped_with\",\"relic\":\"respectcraft:selftest/syn_d\"}},"
                        + "\"effects\":[{\"type\":\"flag\",\"flag\":\"respectcraft:t/x\"}]}"},
                {"unknown relic through equipped_with", "{\"when\":{\"type\":\"equipped_with\",\"relic\":\"respectcraft:selftest/missing\"},"
                        + "\"effects\":[{\"type\":\"flag\",\"flag\":\"respectcraft:t/x\"}]}"},
                {"synergy reading a synergy", "{\"when\":{\"type\":\"synergy\",\"flag\":\"respectcraft:x\"},\"effects\":[]}"},
                {"synergy reading a synergy under not", "{\"when\":{\"type\":\"not\",\"condition\":{\"type\":\"synergy\",\"id\":\"respectcraft:x\"}},\"effects\":[]}"},
                {"negative stat", "{\"effects\":[{\"type\":\"stat\",\"stat\":\"edge\",\"amount\":-0.1}]}"},
                {"unknown vanilla attribute", "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:nope\",\"amount\":1}]}"},
                {"unknown character attribute", "{\"when\":{\"type\":\"character_attribute\",\"attribute\":\"mana\",\"min\":2},\"effects\":[]}"},
                {"unknown operation", "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.armor\",\"operation\":\"pow\",\"amount\":1}]}"},
                {"unknown effect", "{\"effects\":[{\"type\":\"teleport\"}]}"},
                {"unknown condition", "{\"when\":{\"type\":\"moon_phase\"},\"effects\":[]}"},
                {"not without condition", "{\"when\":{\"type\":\"not\"},\"effects\":[]}"},
                {"invalid tag", "{\"when\":{\"type\":\"equipped\",\"tag\":\"Bad Tag\"},\"effects\":[]}"},
                {"unknown role", "{\"when\":{\"type\":\"equipped\",\"role\":\"tertiary\"},\"effects\":[]}"},
                {"unknown rarity", "{\"when\":{\"type\":\"equipped\",\"min_rarity\":\"cosmic\"},\"effects\":[]}"},
                {"infinite number", "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.armor\",\"amount\":1e400}]}"},
                {"bad stacking policy", "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.armor\",\"amount\":1,\"stacking\":{\"policy\":\"chaos\"}}]}"},
                {"soft cap outside bounds", "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.armor\",\"amount\":1,"
                        + "\"stacking\":{\"soft_cap\":{\"at\":5},\"max\":2}}]}"},
                {"max_health gated by health_below (feeds itself)", "{\"when\":{\"type\":\"health_below\",\"fraction\":0.5},"
                        + "\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.max_health\",\"amount\":4}]}"},
                {"max_health gated by health_above under not", "{\"when\":[{\"type\":\"sneaking\"},{\"type\":\"not\",\"condition\":{\"type\":\"health_above\",\"fraction\":0.8}}],"
                        + "\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.max_health\",\"operation\":\"multiply_total\",\"amount\":0.1}]}"},
                {"attribute above its own cap", "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.movement_speed\",\"amount\":0.5}]}"},
                {"not a list", "{\"effects\":{}}"},
                {"not an object", "[1,2]"},
        };
        for (String[] b : bad) {
            var r = RelicSynergies.parseForTest(files("respectcraft:t/good", PAIR, "respectcraft:t/bad", b[1]), RELICS, true);
            check(f, r.catalog().size() == 1 && r.catalog().get("respectcraft:t/good") != null, b[0] + ": the valid synergy did not survive");
            check(f, r.catalog().problems().size() == 1 && r.catalog().problems().get(0).contains("respectcraft:t/bad"),
                    b[0] + ": expected one refusal naming the file, got " + r.catalog().problems());
        }
        // a mesma referencia vale numa sinergia dev_only
        var dv = RelicSynergies.parseForTest(files("respectcraft:t/dev_ref",
                "{\"dev_only\":true,\"when\":{\"type\":\"equipped\",\"relic\":\"respectcraft:selftest/syn_d\"},\"effects\":[{\"type\":\"flag\",\"flag\":\"respectcraft:t/d\"}]}"),
                RELICS, true);
        check(f, dv.catalog().size() == 1 && dv.catalog().problems().isEmpty(), "a dev_only synergy may name a dev_only relic: " + dv.catalog().problems());
        // grupo com regras de empilhamento diferentes: a segunda definicao (por id) e recusada
        String g1 = "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.armor\",\"amount\":1,\"group\":\"x\",\"stacking\":{\"policy\":\"highest\"}}]}";
        String g2 = "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.armor\",\"amount\":1,\"group\":\"x\",\"stacking\":{\"policy\":\"additive\"}}]}";
        var g = RelicSynergies.parseForTest(files("respectcraft:t/g1", g1, "respectcraft:t/g2", g2), RELICS, true);
        check(f, g.catalog().size() == 1 && g.catalog().get("respectcraft:t/g1") != null, "conflicting group rules: the first id must win");
        // vida maxima sem condicao de vida, ou outro atributo com condicao de vida, continuam valendo
        var hp = RelicSynergies.parseForTest(files("respectcraft:t/hp", "{\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.max_health\",\"amount\":2}]}",
                "respectcraft:t/low_armor", "{\"when\":{\"type\":\"health_below\",\"fraction\":0.4},\"effects\":[{\"type\":\"attribute\",\"attribute\":\"minecraft:generic.armor\",\"amount\":2}]}"),
                RELICS, true);
        check(f, hp.catalog().size() == 2 && hp.catalog().problems().isEmpty(), "max_health without a health condition and armor under health_below load: " + hp.catalog().problems());
        // a mensagem de erro aponta o campo (revisao: caminho do campo nas mensagens)
        var path = RelicSynergies.parseForTest(files("respectcraft:t/path", "{\"when\":{\"type\":\"all\",\"conditions\":[{\"type\":\"equipped\",\"min\":\"two\"}]},\"effects\":[]}"), RELICS, true);
        check(f, path.catalog().problems().size() == 1 && path.catalog().problems().get(0).contains("when.conditions[0]"),
                "refusal names the field path: " + path.catalog().problems());
        // uma recusa nao deixa lixo na tabela de condicoes externas
        var e = RelicSynergies.parseForTest(files("respectcraft:t/a", "{\"when\":[{\"type\":\"sneaking\"},{\"type\":\"teleport\"}],\"effects\":[]}"), RELICS, true);
        check(f, e.externals().isEmpty(), "refused synergy left a world condition behind");
    }

    private static void conditions(List<String> f) {
        var ok = RelicCondition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"synergy\",\"id\":\"respectcraft:t/pair\"}"));
        check(f, ok.isSuccess() && ok.getOrThrow().type().equals("synergy"), "synergy condition by id did not parse");
        check(f, RelicCondition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"synergy\",\"flag\":\"respectcraft:x\"}")).isSuccess(),
                "synergy condition by flag did not parse");
        check(f, RelicCondition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"synergy\"}")).isError(), "empty synergy condition accepted");
        check(f, RelicCondition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"synergy\",\"id\":\"respectcraft:a\",\"flag\":\"respectcraft:b\"}")).isError(),
                "synergy condition with both id and flag accepted");
        RelicCondition flag = RelicCondition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"synergy\",\"flag\":\"respectcraft:x\"}")).getOrThrow();
        TestContext ctx = new TestContext(1.0F);
        check(f, !flag.test(ctx), "synergy condition true without the flag");
        ctx.flags = Set.of("respectcraft:x");
        check(f, flag.test(ctx), "synergy condition false with the flag");
        // definicao de reliquia com habilidade condicionada a sinergia carrega (integracao por evento)
        check(f, !rejected("""
                {"id":"respectcraft:selftest/syn_event","abilities":[{"id":"x","type":"respectcraft:attribute_bonus","activation":"passive",
                  "requires":{"conditions":[{"type":"synergy","flag":"respectcraft:selftest/low"}]}}]}"""), "ability gated by a synergy flag refused");
    }

    private static void rewards(List<String> f) {
        RelicDefinition dev = relic("{\"id\":\"respectcraft:selftest/syn_dev\",\"acquisition\":{\"dev_only\":true}}");
        RelicDefinition game = relic("{\"id\":\"respectcraft:selftest/syn_game\",\"acquisition\":{\"dev_only\":false}}");
        Function<ResourceLocation, RelicDefinition> relics = id -> id.equals(dev.id()) ? dev : id.equals(game.id()) ? game : null;
        var c = RelicRewards.parse(files(
                "respectcraft:r/ok", "{\"source\":{\"type\":\"boss_defeat\",\"id\":\"minecraft:wither\"},\"relic\":\"respectcraft:selftest/syn_game\",\"chance\":0.25}",
                "respectcraft:r/dev_example", "{\"source\":{\"type\":\"boss_defeat\"},\"relic\":\"respectcraft:selftest/syn_dev\",\"dev_only\":true}",
                "respectcraft:r/pool", "{\"source\":{\"type\":\"advancement\",\"id\":\"minecraft:story/root\"},\"pool\":\"respectcraft:dev\"}",
                "respectcraft:r/leak", "{\"source\":{\"type\":\"boss_defeat\"},\"relic\":\"respectcraft:selftest/syn_dev\"}",
                "respectcraft:r/both", "{\"source\":{\"type\":\"boss_defeat\"},\"relic\":\"respectcraft:selftest/syn_game\",\"pool\":\"respectcraft:dev\"}",
                "respectcraft:r/none", "{\"source\":{\"type\":\"boss_defeat\"}}",
                "respectcraft:r/chance", "{\"source\":{\"type\":\"boss_defeat\"},\"relic\":\"respectcraft:selftest/syn_game\",\"chance\":2}",
                "respectcraft:r/source", "{\"source\":{\"type\":\"sunrise\"},\"relic\":\"respectcraft:selftest/syn_game\"}",
                "respectcraft:r/adv", "{\"source\":{\"type\":\"advancement\"},\"relic\":\"respectcraft:selftest/syn_game\"}",
                "respectcraft:r/missing", "{\"source\":{\"type\":\"boss_defeat\"},\"relic\":\"respectcraft:selftest/nope\"}"), relics);
        check(f, c.rules().size() == 3, "3 valid reward rules expected, got " + c.rules().size() + " " + c.problems());
        check(f, c.problems().size() == 7, "7 refused reward rules expected, got " + c.problems());
        check(f, c.problems().stream().anyMatch(p -> p.contains("r/leak") && p.contains("dev_only")), "gameplay rule giving a dev_only relic not refused");
        Optional<RelicRewards.Rule> ok = c.rules().stream().filter(r -> r.id().getPath().equals("r/ok")).findFirst();
        check(f, ok.isPresent() && near(ok.get().chance(), 0.25) && !ok.get().devOnly(), "reward rule fields");
    }

    private static void quests(List<String> f) {
        check(f, new QuestReward("relic", 1, Optional.of(ResourceLocation.parse("respectcraft:x"))).validate() == null, "relic quest reward refused");
        check(f, new QuestReward("relic_pool", 1, Optional.of(ResourceLocation.parse("respectcraft:x"))).validate() == null, "relic_pool quest reward refused");
        check(f, new QuestReward("relic", 2, Optional.of(ResourceLocation.parse("respectcraft:x"))).validate() != null, "relic quest reward with amount 2 accepted");
        check(f, new QuestReward("relic", 1, Optional.empty()).validate() != null, "relic quest reward without id accepted");
        check(f, !com.respectcraft.relic.RelicAcquisition.hasEligible(ResourceLocation.parse("respectcraft:synergy_dev"), false),
                "the dev_only fixture pool counts as a gameplay reward pool");
    }

    /** As fixtures dev_only que vem com o mod carregaram inteiras (se o pacote estiver ligado) e nenhuma e de jogo. */
    private static void fixtures(List<String> f) {
        for (RelicDefinition d : Relics.all()) {
            if (d.id().getPath().startsWith("dev/synergy/")) check(f, d.acquisition().devOnly(), d.id() + " is a synergy fixture but not dev_only");
        }
        for (var d : RelicSynergies.catalog().definitions()) {
            if (d.id().startsWith("respectcraft:dev/")) check(f, d.devOnly(), d.id() + " is a synergy fixture but not dev_only");
        }
        // com o pacote synergy_dev desligado (respectcraft-relics-startup.toml), as fixtures que citam as quatro reliquias
        // pelo id sao recusadas por "unknown relic": isso e esperado e nao e falha
        boolean packOn = Relics.packs().stream().anyMatch(p -> p.id().equals("respectcraft:synergy_dev") && p.enabled());
        java.util.function.Predicate<String> expected = p -> !packOn && p.startsWith("respectcraft:dev/");
        List<String> synergyProblems = RelicSynergies.catalog().problems().stream().filter(expected.negate()).toList();
        List<String> rewardProblems = RelicRewards.catalog().problems().stream().filter(expected.negate()).toList();
        check(f, synergyProblems.isEmpty(), "shipped synergies refused: " + synergyProblems);
        check(f, rewardProblems.isEmpty(), "shipped reward rules refused: " + rewardProblems);
        for (RelicRewards.Rule r : RelicRewards.catalog().rules()) check(f, r.devOnly(), "the mod ships a gameplay reward rule: " + r.id());
    }

    /** Contexto fixo (sem mundo): so vida e marcas de sinergia variam. */
    private static final class TestContext implements RelicContext {
        final float health;
        Set<String> flags = Set.of();

        TestContext(float health) { this.health = health; }

        public float healthFraction() { return health; }
        public boolean sneaking() { return false; }
        public boolean sprinting() { return false; }
        public boolean moving() { return false; }
        public boolean airborne() { return false; }
        public boolean inWater() { return false; }
        public ResourceLocation dimension() { return ResourceLocation.parse("minecraft:overworld"); }
        public ResourceLocation biome() { return ResourceLocation.parse("minecraft:plains"); }
        public boolean biomeIn(ResourceLocation tag) { return false; }
        public boolean daytime() { return true; }
        public int nearbyEntities(double radius, boolean hostileOnly) { return 0; }
        public int attribute(CharacterAttribute attribute) { return CharacterAttribute.BASE; }
        public boolean equippedWith(ResourceLocation relic, String classification) { return false; }
        @Override public boolean synergy(ResourceLocation id, String flag) { return flag != null && flags.contains(flag); }
    }
}
