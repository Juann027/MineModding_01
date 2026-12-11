package com.respectcraft.selftest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.respectcraft.network.RelicNetworking;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.relic.RelicAbilityDef;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicMath;
import com.respectcraft.relic.RelicProgression;
import com.respectcraft.relic.RelicProgressionDef;
import com.respectcraft.relic.RelicRequirement;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicTargetMemory;
import com.respectcraft.relic.RelicRng;
import com.respectcraft.relic.RelicScaling;
import com.respectcraft.relic.RelicSpecializationDef;
import com.respectcraft.relic.RelicStatDef;
import com.respectcraft.relic.RelicTransfer;
import com.respectcraft.relic.RelicUnlock;
import com.respectcraft.relic.RelicUnlocks;
import com.respectcraft.relic.RelicXpSources;
import com.respectcraft.relic.Relics;
import com.respectcraft.scaling.ScalingConditions;
import com.respectcraft.scaling.ScalingContext;
import com.respectcraft.scaling.ScalingRegistry;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import net.minecraft.resources.ResourceLocation;

/**
 * Relic Mastery &amp; Progression (Etapa 4.18.1), rodado pelo {@code /respectcraft selftest}: curvas (geometrica, linear,
 * tabela), limites e estouro, recusas de dados malformados, desbloqueio de habilidades (nivel, patente, especializacao,
 * outra habilidade, condicoes, alternativas, tecla), especializacao (tiers exclusivos, requisitos, exclusoes, idempotencia),
 * modificadores de progresso (continuos, degraus, por patente, nao lineares, negativos, por caminho), escala canonica
 * (varios atributos, relacao negativa, condicional, retornos decrescentes, limites, arredondamento inteiro, equivalencia
 * com o formato antigo, cache e snapshot), anti-farm (spawner, AFK, teto por alvo/minuto/hora, portao, nivel maximo,
 * pacote repetido), qualidade intrinseca preservada, persistencia/rede e o planejamento de transferencia (so leitura).
 * Valores esperados calculados a mao: nunca so "rodou sem excecao".
 */
final class RelicMasterySelfTest {
    private RelicMasterySelfTest() {}

    static void run(List<String> f) {
        curves(f);
        rejects(f);
        unlocks(f);
        specializations(f);
        modifiers(f);
        scaling(f);
        antiFarm(f);
        persistence(f);
        network(f);
        planning(f);
        fixtures(f);
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("relic mastery: " + what);
    }

    private static RelicDefinition parse(String json) {
        return RelicDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalArgumentException::new);
    }

    private static boolean rejected(String json) {
        try {
            return RelicDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-6; }

    private static RelicInstance inst(RelicDefinition def, long seed) {
        return RelicRng.generate(def, new SplittableRandom(seed), RelicInstance.Acquisition.UNKNOWN);
    }

    private static RelicUnlock.Progress progress(int level, String... specs) {
        return new RelicUnlock.Progress(level, Set.of(specs), null);
    }

    // ------------------------------------------------------------------ curvas

    private static void curves(List<String> f) {
        RelicProgressionDef lin = parse("""
                {"id":"respectcraft:selftest/m_lin","progression":{"max_level":4,"curve":"linear","base_xp":10,"step":5}}""").progression().orElseThrow();
        check(f, RelicProgression.xpToReach(lin, 1) == 0 && RelicProgression.xpToReach(lin, 2) == 10 && RelicProgression.xpToReach(lin, 3) == 25
                && RelicProgression.xpToReach(lin, 4) == 45, "curva linear 10/25/45");
        check(f, RelicProgression.level(lin, 9) == 1 && RelicProgression.level(lin, 10) == 2 && RelicProgression.level(lin, 44) == 3
                && RelicProgression.level(lin, 45) == 4, "nivel na fronteira da curva linear");
        check(f, RelicProgression.level(lin, Integer.MAX_VALUE) == 4 && RelicProgression.maxXp(lin) == 45, "nivel maximo da curva linear");
        RelicProgressionDef tab = parse("""
                {"id":"respectcraft:selftest/m_tab","progression":{"max_level":4,"curve":"table","table":[7,11,13]}}""").progression().orElseThrow();
        check(f, RelicProgression.xpToReach(tab, 3) == 18 && RelicProgression.xpToReach(tab, 4) == 31, "curva em tabela: " + RelicProgression.xpToReach(tab, 4));
        check(f, rejected("""
                {"id":"respectcraft:selftest/m_tab","progression":{"max_level":4,"curve":"table","table":[7,11]}}"""), "tabela curta aceita");
        RelicProgressionDef geo = parse("""
                {"id":"respectcraft:selftest/m_geo","progression":{"max_level":5,"base_xp":100,"growth":2}}""").progression().orElseThrow();
        check(f, RelicProgression.xpToReach(geo, 5) == 100 + 200 + 400 + 800, "curva geometrica");
        check(f, RelicProgression.addXp(geo, RelicProgression.maxXp(geo) - 1, Long.MAX_VALUE) == RelicProgression.maxXp(geo)
                && RelicProgression.addXp(geo, 5, -100) == 0, "soma de XP sem estouro nem negativo");
        // curva legada (Etapa 4.14) inalterada: kinetic_aegis base 60, growth 1.3
        RelicDefinition aegis = Relics.get(Relics.KINETIC_AEGIS);
        if (aegis != null && aegis.progression().isPresent()) {
            RelicProgressionDef p = aegis.progression().get();
            long expected = 0;
            for (int k = 1; k < 5; k++) expected += Math.max(1, Math.round(60 * Math.pow(1.3, k - 1)));
            check(f, RelicProgression.xpToReach(p, 5) == expected && "geometric".equals(p.curve()), "curva legada mudou");
        }
    }

    // ------------------------------------------------------------------ dados malformados

    private static void rejects(List<String> f) {
        String head = "{\"id\":\"respectcraft:selftest/m_bad\",";
        check(f, rejected(head + "\"progression\":{\"max_level\":0}}"), "max_level 0 aceito");
        check(f, rejected(head + "\"progression\":{\"max_level\":101}}"), "max_level acima de 100 aceito");
        check(f, rejected(head + "\"progression\":{\"base_xp\":-5}}"), "base_xp negativa aceita");
        check(f, rejected(head + "\"progression\":{\"growth\":1e400}}"), "crescimento infinito aceito");
        check(f, rejected(head + "\"progression\":{\"max_level\":100,\"base_xp\":1000000,\"growth\":3}}"), "XP total absurda aceita");
        check(f, rejected(head + "\"progression\":{\"curve\":\"spiral\"}}"), "curva desconhecida aceita");
        check(f, rejected(head + "\"progression\":{\"curve\":\"table\"}}"), "tabela vazia aceita");
        check(f, rejected(head + "\"progression\":{\"sources\":{\"kill\":{\"xp_per_unit\":-1}}}}"), "XP negativa por fonte aceita");
        check(f, rejected(head + "\"progression\":{\"ranks\":[{\"id\":\"a\",\"level\":1},{\"id\":\"a\",\"level\":2}]}}"), "patente repetida aceita");
        check(f, rejected(head + "\"progression\":{\"modifiers\":[{\"stat\":\"nope\",\"value\":0.1}]}}"), "modificador de stat desconhecido aceito");
        check(f, rejected(head + "\"stats\":[{\"id\":\"a\",\"min\":1,\"max\":2}],\"progression\":{\"modifiers\":[{\"stat\":\"a\",\"value\":50}]}}"),
                "modificador relativo absurdo aceito");
        check(f, rejected(head + "\"progression\":{\"visual_stages\":[{\"id\":\"s\",\"level\":2,\"elements\":[\"ghost\"]}]}}"), "estagio com elemento desconhecido aceito");
        check(f, rejected(head + "\"abilities\":[{\"id\":\"x\",\"type\":\"respectcraft:attribute_bonus\",\"activation\":\"passive\","
                + "\"requires\":{\"specialization\":[\"nope\"]}}]}"), "habilidade exigindo caminho desconhecido aceita");
        check(f, rejected(head + "\"abilities\":[{\"id\":\"x\",\"type\":\"respectcraft:attribute_bonus\",\"activation\":\"passive\",\"requires\":{\"abilities\":[\"y\"]}},"
                + "{\"id\":\"y\",\"type\":\"respectcraft:attribute_bonus\",\"activation\":\"passive\",\"requires\":{\"abilities\":[\"x\"]}}]}"), "requisito circular aceito");
        check(f, rejected(head + "\"progression\":{\"specializations\":{\"paths\":[{\"id\":\"a\",\"tier\":1,\"requires\":[\"b\"]},{\"id\":\"b\",\"tier\":2}]}}}"),
                "caminho exigindo tier posterior aceito");
        check(f, rejected(head + "\"stats\":[{\"id\":\"a\",\"min\":1,\"max\":2,\"attribute_scaling\":{\"terms\":[{\"attributes\":{\"strength\":1},"
                + "\"formula\":{\"type\":\"linear\",\"per\":0.1}}]}}]}"), "escala sem limites aceita");
        check(f, rejected(head + "\"stats\":[{\"id\":\"a\",\"min\":1,\"max\":2,\"rounding\":\"floor\"}]}"), "arredondamento em stat decimal aceito");
        check(f, rejected(head + "\"stats\":[{\"id\":\"a\",\"min\":1,\"max\":2,\"numeric\":\"complex\"}]}"), "tipo numerico desconhecido aceito");
    }

    // ------------------------------------------------------------------ desbloqueios

    private static final String UNLOCK_DEF = """
            {"id":"respectcraft:selftest/m_unlock",
             "abilities":[
               {"id":"a","type":"respectcraft:attribute_bonus","activation":"active","requires":{"level":3}},
               {"id":"b","type":"respectcraft:attribute_bonus","activation":"active","requires":{"specialization":["x"]}},
               {"id":"c","type":"respectcraft:attribute_bonus","activation":"passive","requires":{"abilities":["a"],"rank":"r2"}},
               {"id":"d","type":"respectcraft:attribute_bonus","activation":"passive","requires":{"any_of":[{"specialization":["x"]},{"level":5}]}},
               {"id":"e","type":"respectcraft:attribute_bonus","activation":"passive","requires":{"conditions":[{"type":"health_below","fraction":0.5}]}},
               {"id":"g","type":"respectcraft:attribute_bonus","activation":"passive","requires":{"not_specialization":["y"]}}
             ],
             "progression":{"max_level":6,"base_xp":10,"growth":1,
               "ranks":[{"id":"r1","level":1},{"id":"r2","level":4}],
               "specializations":{"unlock_level":2,"paths":[{"id":"x","tier":1},{"id":"y","tier":1},{"id":"z","tier":2,"level":3,"requires":["x"]},
                 {"id":"w","tier":2,"excludes":["y"]}]}}}""";

    private static void unlocks(List<String> f) {
        RelicDefinition def = parse(UNLOCK_DEF);
        RelicAbilityDef a = def.ability("a").orElseThrow(), b = def.ability("b").orElseThrow(), c = def.ability("c").orElseThrow();
        RelicAbilityDef d = def.ability("d").orElseThrow(), e = def.ability("e").orElseThrow(), g = def.ability("g").orElseThrow();
        check(f, RelicUnlocks.status(def, a, progress(2)) == RelicUnlock.Status.LEVEL
                && RelicUnlocks.status(def, a, progress(3)) == RelicUnlock.Status.UNLOCKED, "desbloqueio por nivel");
        check(f, RelicUnlocks.status(def, b, progress(6)) == RelicUnlock.Status.SPECIALIZATION
                && RelicUnlocks.unlocked(def, b, progress(2, "x")), "desbloqueio por especializacao");
        check(f, RelicUnlocks.status(def, c, progress(3)) == RelicUnlock.Status.RANK && RelicUnlocks.unlocked(def, c, progress(4)),
                "desbloqueio por patente (e pela habilidade exigida)");
        check(f, RelicUnlocks.status(def, d, progress(1)) == RelicUnlock.Status.ANY_OF && RelicUnlocks.unlocked(def, d, progress(5))
                && RelicUnlocks.unlocked(def, d, progress(1, "x")), "desbloqueio por alternativas");
        check(f, RelicUnlocks.status(def, e, new RelicUnlock.Progress(6, Set.of(), conds -> false)) == RelicUnlock.Status.CONDITIONS
                && RelicUnlocks.unlocked(def, e, new RelicUnlock.Progress(6, Set.of(), conds -> true)), "desbloqueio por condicoes");
        check(f, RelicUnlocks.unlocked(def, g, progress(3)) && RelicUnlocks.status(def, g, progress(3, "y")) == RelicUnlock.Status.SPECIALIZATION,
                "restricao por especializacao");
        // tecla: so habilidades liberadas, ordem da definicao; nenhuma liberada = null (servidor responde LOCKED)
        check(f, RelicUnlocks.keyed(def, progress(1), false) == null && RelicUnlocks.firstLockedKeyed(def, progress(1)) == a,
                "tecla usou habilidade trancada");
        check(f, RelicUnlocks.keyed(def, progress(3), false) == a && RelicUnlocks.keyed(def, progress(3), true) == a, "tecla com uma liberada");
        check(f, RelicUnlocks.keyed(def, progress(3, "x"), false) == a && RelicUnlocks.keyed(def, progress(3, "x"), true) == b,
                "Shift nao pega a segunda liberada");
        check(f, RelicUnlocks.keyed(def, progress(1, "x"), false) == b, "primeira liberada nao vira a tecla normal");
        check(f, RelicUnlocks.minLevel(a) == 3 && RelicUnlocks.minLevel(b) == 1, "nivel minimo declarado");
        // definicao sem requisitos: tudo liberado como antes (unlock_level legado continua valendo)
        RelicDefinition aegis = Relics.get(Relics.KINETIC_AEGIS);
        if (aegis != null) {
            RelicAbilityDef release = aegis.ability("release").orElseThrow();
            check(f, RelicUnlocks.status(aegis, release, progress(2)) == RelicUnlock.Status.LEVEL && RelicUnlocks.unlocked(aegis, release, progress(3)),
                    "unlock_level legado deixou de valer");
        }
    }

    // ------------------------------------------------------------------ especializacao

    private static void specializations(List<String> f) {
        RelicDefinition def = parse(UNLOCK_DEF);
        RelicProgressionDef p = def.progression().orElseThrow();
        RelicSpecializationDef s = p.specializations().orElseThrow();
        check(f, s.check(p, List.of(), "x", 1) == RelicSpecializationDef.Check.LEVEL, "caminho antes do nivel");
        check(f, s.check(p, List.of(), "x", 2).ok(), "caminho no nivel");
        check(f, s.check(p, List.of("x"), "x", 6) == RelicSpecializationDef.Check.ALREADY_CHOSEN, "pedido repetido nao e idempotente");
        check(f, s.check(p, List.of("x"), "y", 6) == RelicSpecializationDef.Check.TIER_TAKEN, "caminhos do mesmo tier nao sao exclusivos");
        check(f, s.check(p, List.of("x"), "z", 2) == RelicSpecializationDef.Check.LEVEL, "nivel proprio do caminho");
        check(f, s.check(p, List.of(), "z", 6) == RelicSpecializationDef.Check.REQUIRES, "requisito de caminho");
        check(f, s.check(p, List.of("x"), "z", 3).ok(), "segundo tier com requisito");
        check(f, s.check(p, List.of("y"), "w", 6) == RelicSpecializationDef.Check.EXCLUDED, "exclusao de caminho");
        check(f, s.check(p, List.of(), "nope", 6) == RelicSpecializationDef.Check.UNKNOWN, "caminho desconhecido");
        check(f, s.effective(List.of("y", "x", "gone", "z")).equals(List.of("y", "z")), "escolhas efetivas: " + s.effective(List.of("y", "x", "gone", "z")));
        // escolher nao sorteia nada: rolagens, sementes, origem e XP ficam iguais
        RelicDefinition prismDef = parse("""
                {"id":"respectcraft:selftest/m_spec","stats":[{"id":"a","min":1,"max":9},{"id":"b","min":2,"max":4}],
                 "progression":{"max_level":5,"specializations":{"unlock_level":1,"paths":[{"id":"x","tier":1}]}}}""");
        RelicInstance r = inst(prismDef, 9L).withXp(123);
        RelicInstance chosen = r.withSpecializations(List.of("x"));
        check(f, chosen.rolls().equals(r.rolls()) && chosen.seed() == r.seed() && chosen.cosmeticSeed() == r.cosmeticSeed()
                && chosen.origin().equals(r.origin()) && chosen.instanceId().equals(r.instanceId()) && chosen.xp() == 123,
                "especializacao mudou a identidade ou as rolagens");
        check(f, RelicProgression.specializations(prismDef, chosen).equals(Set.of("x")), "especializacao efetiva");
    }

    // ------------------------------------------------------------------ modificadores de progresso

    private static void modifiers(List<String> f) {
        RelicDefinition def = parse("""
                {"id":"respectcraft:selftest/m_mod",
                 "stats":[{"id":"p","min":10,"max":10,"ceiling":100},{"id":"cd","min":20,"max":20,"better":"lower","floor":1,"unit":"s"},
                          {"id":"n","min":10,"max":10,"ceiling":100}],
                 "progression":{"max_level":10,"base_xp":10,"growth":1,
                   "ranks":[{"id":"r1","level":1},{"id":"r2","level":4}],
                   "modifiers":[
                     {"stat":"p","mode":"relative","value":0.1,"scale":"per_level"},
                     {"stat":"p","mode":"add","value":5,"scale":"once","from_level":3},
                     {"stat":"p","mode":"relative","value":-0.2,"scale":"once","rank":"r2"},
                     {"stat":"p","mode":"relative","value":0.5,"scale":"once","specialization":"x"},
                     {"stat":"cd","mode":"relative","value":0.25,"scale":"once","from_level":2},
                     {"stat":"n","mode":"relative","value":0.1,"scale":"per_level","exponent":2,"to_level":5}
                   ],
                   "specializations":{"unlock_level":1,"paths":[{"id":"x","tier":1}]}}}""");
        RelicStatDef p = def.stat("p").orElseThrow(), cd = def.stat("cd").orElseThrow(), n = def.stat("n").orElseThrow();
        var l1 = RelicProgression.statProgress(def, p, 1, Set.of());
        check(f, l1.relative() == 0 && l1.add() == 0, "nivel 1 sem progresso");
        var l3 = RelicProgression.statProgress(def, p, 3, Set.of());
        check(f, near(l3.relative(), 0.2) && near(l3.add(), 5), "progresso no nivel 3: " + l3);
        var l4 = RelicProgression.statProgress(def, p, 4, Set.of());
        check(f, near(l4.relative(), 0.1), "bonus negativo por patente: " + l4);
        var l4x = RelicProgression.statProgress(def, p, 4, Set.of("x"));
        check(f, near(l4x.relative(), 0.6), "bonus por caminho: " + l4x);
        double v3 = RelicMath.effective(p, 10, l3, RelicScaling.Scaled.NONE, 0, 0).total();
        check(f, near(v3, 17.0), "valor efetivo com progresso (10*1.2+5): " + v3);
        double c2 = RelicMath.effective(cd, 20, RelicProgression.statProgress(def, cd, 2, Set.of()), RelicScaling.Scaled.NONE, 0, 0).total();
        check(f, near(c2, 16.0), "recarga (menor e melhor) 20/1.25: " + c2);
        // nao linear: 0.1 * n^2 com n = niveis desde 2 (ate 5)
        check(f, near(RelicProgression.statProgress(def, n, 4, Set.of()).relative(), 0.1 * 9)
                && near(RelicProgression.statProgress(def, n, 9, Set.of()).relative(), 0.1 * 16), "progresso nao linear/limitado por to_level");
        // intrinseca continua importando: copia ruim desenvolvida x copia boa nova
        RelicStatDef rolled = parse("""
                {"id":"respectcraft:selftest/m_q","stats":[{"id":"q","min":10,"max":20,"ceiling":100}],
                 "progression":{"max_level":10,"modifiers":[{"stat":"q","mode":"relative","value":0.05,"scale":"per_level"}]}}""").stat("q").orElseThrow();
        RelicDefinition qd = parse("""
                {"id":"respectcraft:selftest/m_q","stats":[{"id":"q","min":10,"max":20,"ceiling":100}],
                 "progression":{"max_level":10,"modifiers":[{"stat":"q","mode":"relative","value":0.05,"scale":"per_level"}]}}""");
        double lowDeveloped = RelicMath.effective(rolled, 10, RelicProgression.statProgress(qd, rolled, 10, Set.of()), RelicScaling.Scaled.NONE, 0, 0).total();
        double highNew = RelicMath.effective(rolled, 20, RelicProgression.statProgress(qd, rolled, 1, Set.of()), RelicScaling.Scaled.NONE, 0, 0).total();
        double highDeveloped = RelicMath.effective(rolled, 20, RelicProgression.statProgress(qd, rolled, 10, Set.of()), RelicScaling.Scaled.NONE, 0, 0).total();
        check(f, near(lowDeveloped, 14.5) && near(highNew, 20) && highDeveloped > lowDeveloped && highDeveloped > highNew,
                "qualidade intrinseca x progresso: " + lowDeveloped + " / " + highNew + " / " + highDeveloped);
    }

    // ------------------------------------------------------------------ escala canonica

    private static Map<CharacterAttribute, Integer> attrs(int all, Object... overrides) {
        Map<CharacterAttribute, Integer> m = new EnumMap<>(CharacterAttribute.class);
        for (CharacterAttribute a : CharacterAttribute.values()) m.put(a, all);
        for (int i = 0; i + 1 < overrides.length; i += 2) m.put((CharacterAttribute) overrides[i], (Integer) overrides[i + 1]);
        return m;
    }

    private static void scaling(List<String> f) {
        check(f, java.util.Arrays.asList(ScalingRegistry.OwnerKind.values()).contains(ScalingRegistry.OwnerKind.RELIC), "dono RELIC ausente");
        RelicDefinition def = parse("""
                {"id":"respectcraft:selftest/m_scale",
                 "stats":[
                   {"id":"p","min":10,"max":10,"ceiling":100,"attribute_scaling":{"terms":[
                      {"attributes":{"strength":1},"mode":"relative","formula":{"type":"offset","pivot":3,"per":0.1}},
                      {"attributes":{"luck":1},"mode":"add","formula":{"type":"offset","pivot":3,"per":-1}},
                      {"attributes":{"vigor":0.5,"agility":0.5},"mode":"add","formula":{"type":"constant","value":3},"when":{"flag":"respectcraft:self_low_health"}}
                    ],"relative":[-0.5,1.0],"add":[-5,5]}},
                   {"id":"d","min":0,"max":0,"ceiling":100,"attribute_scaling":{"terms":[
                      {"attributes":{"intelligence":1},"mode":"add","formula":{"type":"diminishing","pivot":0,"max":4,"half":2}}],"add":[0,4]}},
                   {"id":"i","numeric":"integer","rounding":"floor","min":3,"max":3,"ceiling":20,"attribute_scaling":{"terms":[
                      {"attributes":{"charisma":1},"mode":"add","formula":{"type":"constant","value":1.7}}],"add":[0,2]}},
                   {"id":"j","numeric":"integer","rounding":"ceil","min":3,"max":3,"ceiling":20,"attribute_scaling":{"terms":[
                      {"attributes":{"charisma":1},"mode":"add","formula":{"type":"constant","value":1.2}}],"add":[0,2]}}
                 ]}""");
        RelicStatDef p = def.stat("p").orElseThrow(), d = def.stat("d").orElseThrow(), i = def.stat("i").orElseThrow(), j = def.stat("j").orElseThrow();
        ScalingContext c55 = RelicScaling.context(attrs(3, CharacterAttribute.FORCA, 5, CharacterAttribute.SORTE, 5), Set.of());
        var vals = RelicScaling.values(def, c55);
        RelicScaling.Scaled sp = RelicScaling.of(def.id(), p, vals);
        check(f, near(sp.relative(), 0.2) && near(sp.add(), -2), "escala positiva e negativa: " + sp.relative() + " " + sp.add());
        double total = RelicMath.effective(p, 10, RelicProgression.StatProgress.NONE, sp, 0, 0).total();
        check(f, near(total, 10.0), "valor com escala (10*1.2-2): " + total);
        // condicional (flag) com dois atributos
        ScalingContext low = RelicScaling.context(attrs(3, CharacterAttribute.FORCA, 5, CharacterAttribute.SORTE, 5), Set.of(ScalingConditions.SELF_LOW_HEALTH));
        check(f, near(RelicScaling.of(def.id(), p, RelicScaling.values(def, low)).add(), 1.0), "termo condicional nao entrou");
        // limites: atributo absurdo nunca passa do limite declarado
        ScalingContext huge = RelicScaling.context(attrs(3, CharacterAttribute.FORCA, 1000, CharacterAttribute.SORTE, 0), Set.of());
        RelicScaling.Scaled sh = RelicScaling.of(def.id(), p, RelicScaling.values(def, huge));
        check(f, near(sh.relative(), 1.0) && near(sh.add(), 3.0), "limite da escala: " + sh.relative() + " " + sh.add());
        // retorno decrescente: max * y / (y + half)
        ScalingContext int6 = RelicScaling.context(attrs(3, CharacterAttribute.INTELIGENCIA, 6), Set.of());
        check(f, near(RelicScaling.of(def.id(), d, RelicScaling.values(def, int6)).add(), 4.0 * 6 / 8.0), "retorno decrescente");
        // arredondamento inteiro declarado
        double fi = RelicMath.effective(i, 3, RelicProgression.StatProgress.NONE, RelicScaling.of(def.id(), i, vals), 0, 0).total();
        double fj = RelicMath.effective(j, 3, RelicProgression.StatProgress.NONE, RelicScaling.of(def.id(), j, vals), 0, 0).total();
        check(f, fi == 4.0 && fj == 5.0, "arredondamento floor/ceil: " + fi + " " + fj);
        // avaliacao deterministica (definicao de teste, compilada na hora: sem cache)
        RelicScaling.Scaled again = RelicScaling.of(def.id(), p, RelicScaling.values(def, c55));
        check(f, near(again.relative(), sp.relative()) && near(again.add(), sp.add()), "avaliacao nao deterministica");
        // snapshot: fixado no contexto da ativacao
        var snap = RelicScaling.snapshot(def, c55);
        check(f, near(snap.value(RelicScaling.relativeId(def.id(), "p"), 0), 0.2), "snapshot de ativacao");
        // formato antigo (scaling per_point) == caminho novo, valor por valor
        RelicDefinition aegis = Relics.get(Relics.KINETIC_AEGIS);
        if (aegis != null) {
            RelicStatDef mit = aegis.stat("mitigation").orElseThrow();
            for (int v : new int[]{1, 3, 7, 10}) {
                Map<CharacterAttribute, Integer> a = attrs(3, CharacterAttribute.VIGOR, v);
                double legacy = RelicMath.effective(mit, 0.2, 4, a, 0, 0).total();
                double now = RelicMath.effective(mit, 0.2, RelicProgression.statProgress(aegis, mit, 4, Set.of()),
                        RelicScaling.of(aegis.id(), mit, RelicScaling.values(aegis, RelicScaling.context(a, Set.of()))), 0, 0).total();
                check(f, near(legacy, now), "escala legada divergiu com vigor " + v + ": " + legacy + " x " + now);
            }
            check(f, ScalingRegistry.get(ScalingRegistry.OwnerKind.RELIC, aegis.id()) != null, "escala da reliquia nao registrada no dono RELIC");
            // cache canonico da definicao registrada: mesmo contexto = mesmo objeto; contexto novo = entrada nova
            ScalingContext v4 = RelicScaling.context(attrs(3, CharacterAttribute.VIGOR, 4), Set.of());
            ScalingContext v9 = RelicScaling.context(attrs(3, CharacterAttribute.VIGOR, 9), Set.of());
            var first = RelicScaling.values(aegis, v4);
            check(f, RelicScaling.values(aegis, v4) == first, "cache canonico nao reaproveitou a avaliacao");
            check(f, RelicScaling.values(aegis, v9) != first
                    && RelicScaling.of(aegis.id(), mit, RelicScaling.values(aegis, v9)).relative() > RelicScaling.of(aegis.id(), mit, first).relative(),
                    "contexto novo nao invalidou o cache");
        }
        check(f, ScalingRegistry.validate().isEmpty(), "escalas registradas invalidas: " + ScalingRegistry.validate());
    }

    // ------------------------------------------------------------------ anti-farm

    private static void antiFarm(List<String> f) {
        RelicProgressionDef p = parse("""
                {"id":"respectcraft:selftest/m_farm","progression":{"max_level":10,"base_xp":100,"growth":1,"xp_multiplier":1.5,
                 "gates":[{"level":4,"requires_specialization":true}],
                 "specializations":{"unlock_level":2,"paths":[{"id":"x","tier":1}]},
                 "sources":{
                   "s":{"xp_per_unit":2,"min_amount":1,"cooldown_ticks":10,"cap_per_minute":20,"cap_per_hour":30,"per_target_cap":8},
                   "open":{"xp_per_unit":1,"cooldown_ticks":0,"cap_per_minute":1000,"allow_spawner":true,"allow_idle":true}}}}""")
                .progression().orElseThrow();
        int max = RelicProgression.maxXp(p);
        var plain = RelicProgression.XpContext.plain(max);
        var a = RelicProgression.award(p, Map.of(), "s", 2.0, 100, 0, plain);
        check(f, a.xp() == 6 && a.refusal().ok(), "multiplicador de XP (floor(2*2*1.5)): " + a.xp());
        check(f, RelicProgression.award(p, a.state(), "s", 2.0, 100, 6, plain).refusal() == RelicProgression.Refusal.COOLDOWN,
                "pacote repetido no mesmo tick premiado");
        check(f, RelicProgression.award(p, Map.of(), "s", 2.0, 100, 0, new RelicProgression.XpContext(true, false, 0, max)).refusal()
                == RelicProgression.Refusal.SPAWNER, "criatura de spawner premiada");
        check(f, RelicProgression.award(p, Map.of(), "s", 2.0, 100, 0, new RelicProgression.XpContext(false, true, 0, max)).refusal()
                == RelicProgression.Refusal.IDLE, "jogador parado premiado");
        check(f, RelicProgression.award(p, Map.of(), "open", 2.0, 100, 0, new RelicProgression.XpContext(true, true, 0, max)).xp() == 3,
                "allow_spawner/allow_idle ignorados");
        var t = RelicProgression.award(p, Map.of(), "s", 5.0, 100, 0, new RelicProgression.XpContext(false, false, 6, max));
        check(f, t.xp() == 2 && t.refusal().ok(), "teto por alvo nao limitou: " + t.xp());
        check(f, RelicProgression.award(p, Map.of(), "s", 5.0, 100, 0, new RelicProgression.XpContext(false, false, 8, max)).refusal()
                == RelicProgression.Refusal.TARGET_CAP, "teto por alvo esgotado premiado");
        check(f, RelicProgression.award(p, Map.of(), "s", 0.5, 100, 0, plain).refusal() == RelicProgression.Refusal.BELOW_MINIMUM, "abaixo do minimo");
        check(f, RelicProgression.award(p, Map.of(), "nope", 5.0, 100, 0, plain).refusal() == RelicProgression.Refusal.UNKNOWN_SOURCE, "fonte nao declarada");
        check(f, RelicProgression.award(p, Map.of(), "s", 1e300, 100, 0, plain).xp() == 20, "quantidade enorme passou do teto por minuto");
        check(f, RelicProgression.award(p, Map.of(), "s", 1e300, 100, 0, new RelicProgression.XpContext(false, false, 0, max)).xp() == 8,
                "teto por alvo ignorado com alvo");
        // teto por hora: ao longo de uma hora de jogo, no maximo 30
        Map<String, Double> state = Map.of();
        int total = 0;
        for (int k = 0; k < 60; k++) {
            var aw = RelicProgression.award(p, state, "s", 50.0, 1000 + k * 1200L, total, plain);
            total += aw.xp();
            state = aw.state();
        }
        check(f, total == 30, "teto por hora: " + total);
        var next = RelicProgression.award(p, state, "s", 50.0, 1000 + RelicProgression.HOUR + 60 * 1200L, total, plain);
        check(f, next.xp() > 0, "janela de uma hora nao reabriu");
        // portao: sem caminho a XP para logo abaixo do nivel 4
        int ceilingNo = RelicProgression.xpCeiling(p, 250, Set.of(), g -> true);
        int ceilingYes = RelicProgression.xpCeiling(p, 250, Set.of("x"), g -> true);
        check(f, ceilingNo == RelicProgression.xpToReach(p, 4) - 1 && ceilingYes == max, "portao por especializacao: " + ceilingNo + " " + ceilingYes);
        var gate = RelicProgression.award(p, Map.of(), "open", 500.0, 100, ceilingNo - 1, RelicProgression.XpContext.plain(ceilingNo));
        check(f, gate.xp() == 1 && RelicProgression.award(p, Map.of(), "open", 5.0, 100, ceilingNo, RelicProgression.XpContext.plain(ceilingNo)).refusal()
                == RelicProgression.Refusal.GATE, "portao nao segurou a XP");
        check(f, RelicProgression.award(p, Map.of(), "open", 5.0, 100, max, plain).refusal() == RelicProgression.Refusal.MAX_LEVEL, "XP no nivel maximo");
        // Etapa 4.18.1.1: criativo/espectador nao ganham XP, salvo o override de desenvolvimento
        check(f, RelicRules.gameModeEarnsXp(false, false, false) && !RelicRules.gameModeEarnsXp(true, false, false)
                && !RelicRules.gameModeEarnsXp(false, true, false) && RelicRules.gameModeEarnsXp(true, false, true),
                "modo de jogo e XP de reliquia");
        // memoria por alvo: chave pela copia (encaixe nao conta), sobrevive a ida e volta do Codec, uma hora, limitada
        java.util.UUID copy = new java.util.UUID(1, 2), mob = new java.util.UUID(3, 4);
        RelicTargetMemory mem = new RelicTargetMemory();
        String key = RelicTargetMemory.key(copy, "s", mob);
        mem.add(key, 1000, 5);
        mem.add(key, 1100, 3);
        check(f, mem.awarded(key, 1200) == 8, "memoria por alvo nao somou");
        var memJson = RelicTargetMemory.CODEC.encodeStart(JsonOps.INSTANCE, mem).getOrThrow();
        RelicTargetMemory memBack = RelicTargetMemory.CODEC.parse(JsonOps.INSTANCE, memJson).getOrThrow();
        check(f, memBack.awarded(key, 1200) == 8, "teto por alvo zerou ao gravar/ler (relogar/reiniciar)");
        check(f, memBack.awarded(key, 1000 + RelicProgression.HOUR) == 0, "janela por alvo nao expirou em uma hora");
        RelicTargetMemory full = new RelicTargetMemory();
        for (int k = 0; k < RelicTargetMemory.CAPACITY * 3; k++) full.add(RelicTargetMemory.key(copy, "s", new java.util.UUID(9, k)), 50, 1);
        check(f, full.size() == RelicTargetMemory.CAPACITY, "memoria por alvo sem limite: " + full.size());
        // o teto por alvo segue a memoria no motor puro
        int seen = mem.awarded(key, 1200);
        check(f, RelicProgression.award(p, Map.of(), "s", 50.0, 1200, 0, new RelicProgression.XpContext(false, false, seen, max)).refusal()
                == RelicProgression.Refusal.TARGET_CAP, "teto por alvo da memoria gravada ignorado");
        // fontes de evento conhecidas pelo framework
        check(f, RelicXpSources.isEvent(RelicXpSources.KILL) && RelicXpSources.isEvent(RelicXpSources.QUEST_COMPLETED)
                && !RelicXpSources.isEvent(RelicXpSources.HEAL_ALLY) && !RelicXpSources.isEvent("dash"), "classificacao das fontes de XP");
    }

    // ------------------------------------------------------------------ persistencia

    private static void persistence(List<String> f) {
        RelicDefinition def = parse("""
                {"id":"respectcraft:selftest/m_save","stats":[{"id":"a","min":1,"max":9}],
                 "progression":{"max_level":5,"specializations":{"unlock_level":1,"paths":[{"id":"x","tier":1}]}}}""");
        RelicInstance r = inst(def, 33L).withXp(77).withSpecializations(List.of("x"));
        var json = RelicInstance.CODEC.encodeStart(JsonOps.INSTANCE, r).getOrThrow();
        RelicInstance back = RelicInstance.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        check(f, back.equals(r) && back.specializations().equals(List.of("x")) && back.xp() == 77, "codec da copia perde progresso");
        // save antigo (sem o campo novo) abre sem especializacao e com tudo o mais intacto
        var old = json.getAsJsonObject().deepCopy();
        old.remove("specializations");
        RelicInstance legacy = RelicInstance.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
        check(f, legacy.specializations().isEmpty() && legacy.rolls().equals(r.rolls()) && legacy.xp() == 77, "save antigo nao abre");
        // rede: ida e volta
        ByteBuf buf = Unpooled.buffer();
        RelicInstance.STREAM_CODEC.encode(buf, r);
        RelicInstance net = RelicInstance.STREAM_CODEC.decode(buf);
        check(f, net.equals(r), "stream codec da copia perde progresso");
        // caminho que sumiu dos dados: gravado, ignorado, nunca apagado
        RelicDefinition renamed = parse("""
                {"id":"respectcraft:selftest/m_save","stats":[{"id":"a","min":1,"max":9}],
                 "progression":{"max_level":5,"specializations":{"unlock_level":1,"paths":[{"id":"y","tier":1}]}}}""");
        check(f, RelicProgression.specializations(renamed, r).isEmpty() && r.specializations().equals(List.of("x")), "caminho removido apagado ou ativo");
        // definicao sem progresso: XP guardada intacta, nivel 1
        RelicDefinition flat = parse("""
                {"id":"respectcraft:selftest/m_save","stats":[{"id":"a","min":1,"max":9}]}""");
        check(f, RelicProgression.level(flat, r) == 1 && r.xp() == 77, "XP de definicao sem progresso descartada");
        // duplicatas: copias independentes da mesma definicao
        RelicInstance c1 = inst(def, 101L), c2 = inst(def, 102L);
        RelicInstance c1x = c1.withXp(40);
        check(f, !c1.instanceId().equals(c2.instanceId()) && c2.xp() == 0 && c1x.xp() == 40 && c1x.rolls().equals(c1.rolls()),
                "duplicatas nao sao independentes");
    }

    // ------------------------------------------------------------------ rede (camadas e travas vao como o servidor calculou)

    private static void network(List<String> f) {
        RelicDefinition def = parse("""
                {"id":"respectcraft:selftest/m_net","stats":[{"id":"a","min":1,"max":9}]}""");
        RelicInstance r = inst(def, 7L).withSpecializations(List.of("x"));
        var stat = new RelicNetworking.StatView("a", 1F, 2F, 3F, 4F, 5F, 6F, true, 7.5F);
        var ability = new RelicNetworking.AbilityView("q", false, true, 10L, 1, 2, 0, false, RelicUnlock.Status.RANK.ordinal());
        var view = new RelicNetworking.RelicView(r, true, 0.5F, 3, 10, 20, List.of(stat), List.of(ability), 10, 4, 2, List.of(0, 3, 6));
        ByteBuf buf = Unpooled.buffer();
        RelicNetworking.LoadoutSync sync = new RelicNetworking.LoadoutSync(List.of(view), java.util.Collections.nCopies(8, Optional.empty()), 0, 36,
                List.of(), 0, 0);
        var rb = new net.minecraft.network.RegistryFriendlyByteBuf(buf, net.minecraft.core.RegistryAccess.EMPTY);
        RelicNetworking.LoadoutSync.STREAM_CODEC.encode(rb, sync);
        RelicNetworking.LoadoutSync back = RelicNetworking.LoadoutSync.STREAM_CODEC.decode(rb);
        RelicNetworking.RelicView v = back.storage().get(0);
        check(f, v.maxLevel() == 10 && v.gateLevel() == 4 && v.visualStage() == 2 && v.specChecks().equals(List.of(0, 3, 6))
                && v.specCheck(1) == RelicSpecializationDef.Check.TIER_TAKEN, "vista de progresso perdida na rede");
        check(f, v.stats().get(0).next() == 7.5F && v.stats().get(0).hasNext(), "previsao do proximo nivel perdida na rede");
        check(f, v.abilities().get(0).lockStatus() == RelicUnlock.Status.RANK, "trava da habilidade perdida na rede");
        var noNext = new RelicNetworking.StatView("a", 1F, 1F, 1F, 1F, 1F, 1F, false);
        check(f, !noNext.hasNext(), "sem previsao virou previsao");
        var entry = new RelicNetworking.VisualEntry(3, def.id(), 5L, 0.5F, -1);
        var vs = new RelicNetworking.VisualSync(1, List.of(entry, new RelicNetworking.VisualEntry(4, def.id(), 6L, 0.5F, 2)), 0);
        ByteBuf b2 = Unpooled.buffer();
        var rb2 = new net.minecraft.network.RegistryFriendlyByteBuf(b2, net.minecraft.core.RegistryAccess.EMPTY);
        RelicNetworking.VisualSync.STREAM_CODEC.encode(rb2, vs);
        var vb = RelicNetworking.VisualSync.STREAM_CODEC.decode(rb2);
        check(f, vb.entries().get(0).stage() == -1 && vb.entries().get(1).stage() == 2, "estagio visual perdido na rede");
        // Etapa 4.18.1.1: so os encaixes (XP de combate), na posicao certa, sem o cofre
        List<Optional<RelicNetworking.RelicView>> slots = new java.util.ArrayList<>(java.util.Collections.nCopies(8, Optional.empty()));
        slots.set(5, Optional.of(view));
        ByteBuf b3 = Unpooled.buffer();
        var rb3 = new net.minecraft.network.RegistryFriendlyByteBuf(b3, net.minecraft.core.RegistryAccess.EMPTY);
        RelicNetworking.EquippedSync.STREAM_CODEC.encode(rb3, new RelicNetworking.EquippedSync(slots));
        var eb = RelicNetworking.EquippedSync.STREAM_CODEC.decode(rb3);
        check(f, eb.equipped().size() == 8 && eb.equipped().get(5).isPresent() && eb.equipped().get(4).isEmpty()
                && eb.equipped().get(5).get().specChecks().equals(List.of(0, 3, 6)) && rb3.readableBytes() == 0, "EquippedSync perdeu encaixes");
    }

    // ------------------------------------------------------------------ contratos da Etapa 4.18.2 (so leitura)

    private static void planning(List<String> f) {
        RelicDefinition def = parse("""
                {"id":"respectcraft:selftest/m_plan","stats":[{"id":"a","min":1,"max":9}],
                 "progression":{"max_level":3,"base_xp":100,"growth":1,"ranks":[{"id":"r1","level":1},{"id":"r2","level":3}],
                   "specializations":{"unlock_level":1,"paths":[{"id":"x","tier":1}]}}}""");
        RelicDefinition other = parse("""
                {"id":"respectcraft:selftest/m_plan2","stats":[{"id":"a","min":1,"max":9}],"progression":{"max_level":3}}""");
        RelicInstance target = inst(def, 1L).withXp(50);
        RelicInstance donorA = inst(def, 2L).withXp(100), donorB = inst(def, 3L).withXp(400);
        RelicTransfer.Policy half = new RelicTransfer.Policy(0.5, false, false);
        var plan = RelicTransfer.plan(def, target, List.of(new RelicTransfer.Donor(def, donorA, false)), half);
        check(f, plan.ok() && plan.gained() == 50 && plan.levelBefore() == 1 && plan.levelAfter() == 2 && plan.overflow() == 0, "plano simples: " + plan);
        var over = RelicTransfer.plan(def, target, List.of(new RelicTransfer.Donor(def, donorB, false)), new RelicTransfer.Policy(1.0, false, false));
        check(f, over.ok() && over.gained() == 150 && over.overflow() == 250 && over.levelAfter() == 3, "plano com excesso: " + over);
        check(f, RelicTransfer.plan(def, target, List.of(new RelicTransfer.Donor(def, target, false)), half).refusal() == RelicTransfer.Refusal.SAME_COPY,
                "doar para si mesma");
        check(f, RelicTransfer.plan(def, target, List.of(new RelicTransfer.Donor(def, donorA, false), new RelicTransfer.Donor(def, donorA, false)), half).refusal()
                == RelicTransfer.Refusal.DUPLICATE_DONOR, "doadora repetida");
        check(f, RelicTransfer.plan(def, target, List.of(new RelicTransfer.Donor(other, inst(other, 4L).withXp(10), false)), half).refusal()
                == RelicTransfer.Refusal.DIFFERENT_DEFINITION, "doadora de outro tipo");
        check(f, RelicTransfer.plan(def, target, List.of(new RelicTransfer.Donor(def, donorA.withFlags(RelicInstance.PROTECTED), false)), half).refusal()
                == RelicTransfer.Refusal.DONOR_PROTECTED, "doadora protegida");
        check(f, RelicTransfer.plan(def, target, List.of(new RelicTransfer.Donor(def, donorA, true)), half).refusal() == RelicTransfer.Refusal.DONOR_EQUIPPED,
                "doadora equipada");
        check(f, donorA.xp() == 100 && target.xp() == 50, "planejamento alterou as copias");
        // requisitos de receita futura
        RelicRequirement req = new RelicRequirement(Optional.of(def.id()), Optional.empty(), 2, Optional.of("r2"), 0, Optional.of("x"), true);
        check(f, req.test(def, target) == RelicRequirement.Result.LEVEL, "requisito de nivel");
        check(f, req.test(def, target.withXp(200)) == RelicRequirement.Result.SPECIALIZATION, "requisito de patente/caminho na ordem");
        check(f, req.test(def, target.withXp(200).withSpecializations(List.of("x"))).ok(), "requisito cumprido recusado");
        check(f, req.test(def, target.withXp(200).withSpecializations(List.of("x")).withFlags(RelicInstance.PROTECTED)) == RelicRequirement.Result.PROTECTED,
                "copia protegida como ingrediente");
        check(f, req.test(other, inst(other, 5L)) == RelicRequirement.Result.WRONG_RELIC, "requisito de tipo");
    }

    // ------------------------------------------------------------------ fixtures (so se o pacote mastery_dev estiver ligado)

    private static void fixtures(List<String> f) {
        Relics.Pack pack = Relics.packs().stream().filter(p -> p.id().equals("respectcraft:mastery_dev")).findFirst().orElse(null);
        if (pack == null || !pack.enabled()) return;
        check(f, Relics.inPack(pack.id()).size() == pack.relics().size(), "pacote mastery_dev incompleto: " + Relics.inPack(pack.id()).size());
        for (ResourceLocation id : pack.relics()) {
            RelicDefinition d = Relics.get(id);
            check(f, d != null && d.problem() == null && d.acquisition().devOnly(), "fixture de progresso invalida " + id);
        }
        RelicDefinition prism = Relics.get(ResourceLocation.parse("respectcraft:dev/mastery/prism_path"));
        if (prism != null) {
            RelicAbilityDef keen = prism.ability("keen").orElseThrow(), bastion = prism.ability("bastion").orElseThrow();
            check(f, RelicUnlocks.unlocked(prism, keen, progress(3, "edge")) && !RelicUnlocks.unlocked(prism, bastion, progress(3, "edge")),
                    "fixture C: caminho nao muda as habilidades");
            RelicStatDef force = prism.stat("force").orElseThrow();
            check(f, RelicProgression.statProgress(prism, force, 3, Set.of("edge")).relative() > 0
                    && RelicProgression.statProgress(prism, force, 3, Set.of("bulwark")).relative() < 0, "fixture C: caminhos nao mudam os stats");
        }
        RelicDefinition lantern = Relics.get(ResourceLocation.parse("respectcraft:dev/mastery/dawn_lantern"));
        if (lantern != null) {
            RelicProgressionDef lp = lantern.progression().orElseThrow();
            RelicInstance r = inst(lantern, 11L);
            check(f, RelicProgression.visualStage(lantern, r) == 0 && RelicProgression.visualStage(lantern, r.withXp(RelicProgression.xpToReach(lp, 3))) == 1
                    && RelicProgression.visualStage(lantern, r.withXp(RelicProgression.maxXp(lp))) == 2, "fixture D: estagios visuais");
            RelicInstance leveled = r.withXp(RelicProgression.maxXp(lp));
            check(f, leveled.rolls().equals(r.rolls()) && leveled.cosmeticSeed() == r.cosmeticSeed(), "estagio visual mudou a identidade");
        }
    }
}
