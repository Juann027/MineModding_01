package com.respectcraft.selftest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.respectcraft.RespectCraft;
import com.respectcraft.network.ForgeNetworking;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicRng;
import com.respectcraft.relic.Relics;
import com.respectcraft.fx.ForgeFusionFx;
import com.respectcraft.fx.ForgeFusionScenes;
import com.respectcraft.relic.forge.ForgeAnchors;
import com.respectcraft.relic.forge.ForgeFusion;
import com.respectcraft.relic.forge.ForgeFusion.Beat;
import com.respectcraft.relic.forge.ForgeFusion.Family;
import com.respectcraft.relic.forge.ForgeFusion.Tier;
import com.respectcraft.relic.forge.ForgeShow;
import com.respectcraft.relic.forge.ForgeJournal;
import com.respectcraft.relic.forge.ForgePhase;
import com.respectcraft.relic.forge.ForgePlanner;
import com.respectcraft.relic.forge.ForgePlanner.Refusal;
import com.respectcraft.relic.forge.ForgePlanner.Slot;
import com.respectcraft.relic.forge.ForgeRecipe;
import com.respectcraft.relic.forge.ForgeRecipes;
import io.netty.buffer.Unpooled;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/**
 * Etapa 4.18.2: Arcane Forge — receitas (Codec e catalogo), plano puro (identidade, rolagens, XP, especializacoes,
 * consumo, recusas de seguranca, determinismo e impressao), diario, pacote de pedido, fases e ancoras do modelo
 * placeholder. Valores esperados calculados a mao. Etapa 4.18.3: cinematica da fusao (portes, marcas e batidas, perfil
 * das receitas, cena salva, pulo e os 27 roteiros do Calamidade conferidos pelos validadores do proprio motor).
 */
final class ArcaneForgeSelfTest {
    private ArcaneForgeSelfTest() {}

    static void run(List<String> f) {
        codec(f);
        catalog(f);
        evolve(f);
        refusals(f);
        create(f);
        specializations(f);
        journal(f);
        network(f);
        presentation(f);
        cinematic(f);
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("arcane forge: " + what);
    }

    private static RelicDefinition def(String json) {
        return RelicDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalArgumentException::new);
    }

    private static ForgeRecipe recipe(String json) {
        return ForgeRecipe.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalArgumentException::new);
    }

    private static boolean rejected(String json) {
        try {
            return ForgeRecipe.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).isError();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static RelicInstance inst(RelicDefinition def, long seed) {
        return RelicRng.generate(def, new SplittableRandom(seed), RelicInstance.Acquisition.UNKNOWN);
    }

    private static final RelicDefinition A = def("""
            {"id":"respectcraft:selftest/f_a","stats":[{"id":"x","min":0,"max":10},{"id":"y","min":0,"max":10}],
             "progression":{"max_level":3,"base_xp":100,"growth":1,
               "specializations":{"unlock_level":1,"paths":[{"id":"p1","tier":1},{"id":"p2","tier":1},{"id":"q1","tier":2}]}}}""");
    private static final RelicDefinition B = def("""
            {"id":"respectcraft:selftest/f_b","stats":[{"id":"x","min":0,"max":10}],"progression":{"max_level":3}}""");
    private static final RelicDefinition C = def("""
            {"id":"respectcraft:selftest/f_c","stats":[{"id":"x","min":0,"max":10},{"id":"z","min":0,"max":10}]}""");

    private static RelicDefinition lookup(ResourceLocation id) {
        for (RelicDefinition d : List.of(A, B, C)) if (d.id().equals(id)) return d;
        return null;
    }

    private static final Function<ResourceLocation, RelicDefinition> DEFS = ArcaneForgeSelfTest::lookup;

    private static RelicInstance withQ(RelicDefinition def, RelicInstance r, double... qs) {
        Map<String, RelicInstance.Roll> rolls = new java.util.LinkedHashMap<>();
        for (int k = 0; k < def.stats().size(); k++) {
            var stat = def.stats().get(k);
            double v = stat.valueOf(qs[k]);
            rolls.put(stat.id(), new RelicInstance.Roll(stat.qualityOf(v), v));
        }
        return r.withRolls(r.defVersion(), rolls);
    }

    private static final String EVOLVE = """
            {"id":"respectcraft:selftest/evolve","mode":"evolve","inputs":[
              {"role":"primary","requirement":{"relic":"respectcraft:selftest/f_a","unprotected":false},"weight":1},
              {"role":"donor","requirement":{"relic":"respectcraft:selftest/f_a"},"consume":true,"xp":true,"weight":1}],
             "output":{"xp_ratio":0.5,"rolls":"%s"}}""";

    private static void codec(List<String> f) {
        check(f, rejected("""
                {"id":"respectcraft:selftest/r","mode":"evolve","inputs":[{"role":"donor"}]}"""), "evolve sem primario aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r","mode":"evolve","inputs":[{"role":"primary","consume":true}]}"""), "primario consumido aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r","mode":"evolve","inputs":[{"role":"donor"},{"role":"primary"}]}"""), "primario fora do inicio aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r","mode":"create","inputs":[{"role":"material"}]}"""), "create sem output.relic aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r","mode":"evolve","inputs":[{"role":"primary"}],"output":{"xp_ratio":1.5}}"""), "xp_ratio > 1 aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r","mode":"fuse","inputs":[{"role":"primary"}]}"""), "modo desconhecido aceito");
        check(f, rejected("""
                {"id":"respectcraft:selftest/r","mode":"evolve","inputs":[{"role":"primary"}],"output":{"fixed":{"x":2}}}"""), "qualidade fixa > 1 aceita");
        ForgeRecipe r = recipe(EVOLVE.formatted("keep"));
        check(f, r.inputs().size() == 2 && !r.inputs().get(0).consume() && r.inputs().get(1).consume() && r.output().xpRatio() == 0.5
                && r.output().keepXp() && !r.allowEquipped(), "leitura da receita");
    }

    private static void catalog(List<String> f) {
        check(f, ForgeRecipes.problems().isEmpty(), "problemas no catalogo: " + ForgeRecipes.problems());
        for (String id : List.of("dev/forge/mastery_infusion", "dev/forge/ember_refinement", "dev/forge/starlit_synthesis")) {
            ForgeRecipe r = ForgeRecipes.get(RespectCraft.id(id));
            check(f, r != null && r.devOnly(), "fixture " + id + " carregada e dev_only");
            if (r == null) continue;
            for (ForgeRecipe.Input in : r.inputs()) {
                in.requirement().relic().ifPresent(rel -> check(f, Relics.get(rel) != null || disabled(rel), id + ": ingrediente desconhecido " + rel));
            }
            r.output().relic().ifPresent(rel -> check(f, Relics.get(rel) != null || disabled(rel), id + ": resultado desconhecido " + rel));
        }
    }

    private static boolean disabled(ResourceLocation relic) {
        Relics.Pack pack = Relics.packOf(relic);
        return pack != null && !pack.enabled();
    }

    private static void evolve(List<String> f) {
        ForgeRecipe keep = recipe(EVOLVE.formatted("keep"));
        RelicInstance primary = withQ(A, inst(A, 1L), 0.2, 0.9).withXp(50).withSpecializations(List.of("p1"))
                .withFlags(RelicInstance.FAVORITE | RelicInstance.PROTECTED).withState("xp_last:kill", 7.0);
        RelicInstance donor = withQ(A, inst(A, 2L), 0.8, 0.1).withXp(101);
        List<Slot> slots = List.of(new Slot(A, primary, true), new Slot(A, donor, false));
        var plan = ForgePlanner.plan(keep, slots, 0L, true, DEFS, "tester");
        check(f, plan.ok(), "evolucao recusada: " + plan.refusal());
        if (!plan.ok()) return;
        RelicInstance out = plan.result();
        check(f, out.instanceId().equals(primary.instanceId()) && out.seed() == primary.seed() && out.cosmeticSeed() == primary.cosmeticSeed()
                && out.origin().equals(primary.origin()) && out.flags() == primary.flags() && out.state().equals(primary.state())
                && out.acquired().equals(primary.acquired()), "evolucao mudou a identidade");
        check(f, out.rolls().equals(primary.rolls()), "rolls=keep mudou as rolagens intrinsecas");
        check(f, out.specializations().equals(List.of("p1")), "especializacoes do primario");
        // 50 + floor(101 * 0.5) = 100 -> nivel 2 (100 XP por nivel)
        check(f, out.xp() == 100 && plan.xpGained() == 50 && plan.levelBefore() == 1 && plan.levelAfter() == 2, "XP transferida: " + plan);
        check(f, plan.consumed().equals(List.of(donor.instanceId())) && plan.retained().equals(List.of(primary.instanceId())), "consumidas/retidas");
        check(f, !plan.newIdentity(), "evolucao marcada como copia nova");
        // deterministico: mesma entrada = mesmo plano; serial novo = impressao nova; as copias de entrada nao mudam
        var again = ForgePlanner.plan(keep, slots, 0L, true, DEFS, "tester");
        check(f, again.digest() == plan.digest() && again.result().equals(out), "previa nao deterministica");
        check(f, ForgePlanner.plan(keep, slots, 1L, true, DEFS, "tester").digest() != plan.digest(), "serial nao muda a impressao");
        check(f, primary.xp() == 50 && donor.xp() == 101, "plano alterou as entradas");
        // best: maior qualidade por stat entre os com peso
        var best = ForgePlanner.plan(recipe(EVOLVE.formatted("best")), slots, 0L, true, DEFS, "tester");
        check(f, best.ok() && Math.abs(best.result().rolls().get("x").q() - 0.8) < 1e-9 && Math.abs(best.result().rolls().get("y").q() - 0.9) < 1e-9,
                "rolls=best");
        var weighted = ForgePlanner.plan(recipe(EVOLVE.formatted("weighted")), slots, 0L, true, DEFS, "tester");
        check(f, weighted.ok() && Math.abs(weighted.result().rolls().get("x").q() - 0.5) < 1e-9 && Math.abs(weighted.result().rolls().get("y").q() - 0.5) < 1e-9,
                "rolls=weighted");
        // nivel maximo: excesso informado, nunca passa do teto (max_level 3 = 200 XP): 190 + 500 -> 200, excesso 490
        var capped = ForgePlanner.plan(keep, List.of(new Slot(A, primary.withXp(190), false), new Slot(A, donor.withXp(1000), false)), 0L, true, DEFS, "t");
        check(f, capped.ok() && capped.result().xp() == 200 && capped.overflow() == 490 && capped.levelAfter() == 3, "teto de XP: " + capped);
        // qualidade fixa sobrepoe a heranca
        ForgeRecipe fixed = recipe("""
                {"id":"respectcraft:selftest/fixed","mode":"evolve","inputs":[{"role":"primary"}],"output":{"fixed":{"x":1.0}}}""");
        var fx = ForgePlanner.plan(fixed, List.of(new Slot(A, primary, false)), 0L, true, DEFS, "t");
        check(f, fx.ok() && Math.abs(fx.result().rolls().get("x").q() - 1.0) < 1e-9 && fx.result().rolls().get("y").equals(primary.rolls().get("y")),
                "qualidade fixa");
        // evolucao que nao muda nada e recusada
        ForgeRecipe noop = recipe("""
                {"id":"respectcraft:selftest/noop","mode":"evolve","inputs":[{"role":"primary"}]}""");
        check(f, ForgePlanner.plan(noop, List.of(new Slot(A, primary, false)), 0L, true, DEFS, "t").refusal() == Refusal.NO_EFFECT, "evolucao sem efeito");
    }

    private static void refusals(List<String> f) {
        ForgeRecipe keep = recipe(EVOLVE.formatted("keep"));
        RelicInstance primary = inst(A, 11L).withXp(10), donor = inst(A, 12L).withXp(40);
        check(f, ForgePlanner.plan(keep, List.of(new Slot(A, primary, false), new Slot(A, donor.withFlags(RelicInstance.PROTECTED), false)), 0, true, DEFS, "t")
                .refusal() == Refusal.REQUIREMENT, "doadora protegida (requisito unprotected padrao)");
        ForgeRecipe loose = recipe("""
                {"id":"respectcraft:selftest/loose","mode":"evolve","inputs":[{"role":"primary","requirement":{"unprotected":false}},
                 {"role":"donor","requirement":{"unprotected":false},"consume":true,"xp":true}],"output":{"xp_ratio":1}}""");
        var prot = ForgePlanner.plan(loose, List.of(new Slot(A, primary, false), new Slot(A, donor.withFlags(RelicInstance.PROTECTED), false)), 0, true, DEFS, "t");
        check(f, prot.refusal() == Refusal.PROTECTED && prot.input() == 1, "protegida consumida mesmo com requisito frouxo");
        check(f, ForgePlanner.plan(loose, List.of(new Slot(A, primary, false), new Slot(A, donor, true)), 0, true, DEFS, "t").refusal() == Refusal.EQUIPPED,
                "equipada consumida sem allow_equipped");
        ForgeRecipe equippedOk = recipe("""
                {"id":"respectcraft:selftest/eq","mode":"evolve","allow_equipped":true,"inputs":[{"role":"primary"},
                 {"role":"donor","consume":true,"xp":true}],"output":{"xp_ratio":1}}""");
        check(f, ForgePlanner.plan(equippedOk, List.of(new Slot(A, primary, false), new Slot(A, donor, true)), 0, true, DEFS, "t").ok(),
                "allow_equipped recusado");
        check(f, ForgePlanner.plan(loose, List.of(new Slot(A, primary, false), new Slot(A, primary, false)), 0, true, DEFS, "t").refusal()
                == Refusal.DUPLICATE_INPUT, "mesma copia duas vezes");
        List<Slot> missing = new ArrayList<>();
        missing.add(new Slot(A, primary, false));
        missing.add(null);
        check(f, ForgePlanner.plan(loose, missing, 0, true, DEFS, "t").refusal() == Refusal.MISSING_INPUT,
                "id de copia fora do acervo de quem pediu (slot nulo) aceito");
        check(f, ForgePlanner.plan(loose, List.of(new Slot(A, primary, false)), 0, true, DEFS, "t").refusal() == Refusal.WRONG_COUNT, "contagem errada");
        check(f, ForgePlanner.plan(loose, List.of(new Slot(A, primary, false), new Slot(null, donor, false)), 0, true, DEFS, "t").refusal()
                == Refusal.UNKNOWN_DEFINITION, "definicao desconhecida (pacote desligado)");
        var wrong = ForgePlanner.plan(keep, List.of(new Slot(A, primary, false), new Slot(B, inst(B, 13L), false)), 0, true, DEFS, "t");
        check(f, wrong.refusal() == Refusal.REQUIREMENT && wrong.input() == 1
                && wrong.detail() == com.respectcraft.relic.RelicRequirement.Result.WRONG_RELIC, "requisito de tipo: " + wrong);
        check(f, ForgePlanner.plan(loose, List.of(new Slot(A, primary, false), new Slot(B, inst(B, 13L).withXp(5), false)), 0, true, DEFS, "t").refusal()
                == Refusal.CROSS_DEFINITION, "XP de outro tipo sem cross_definition");
        check(f, ForgePlanner.plan(null, List.of(), 0, true, DEFS, "t").refusal() == Refusal.UNKNOWN_RECIPE, "receita nula");
        ForgeRecipe dev = recipe("""
                {"id":"respectcraft:selftest/dev","mode":"evolve","dev_only":true,"inputs":[{"role":"primary"}],"output":{"fixed":{"x":1}}}""");
        check(f, ForgePlanner.plan(dev, List.of(new Slot(A, primary, false)), 0, false, DEFS, "t").refusal() == Refusal.DEV_ONLY, "receita dev");
        // primario protegido e evoluido (nao e consumido)
        check(f, ForgePlanner.plan(loose, List.of(new Slot(A, primary.withFlags(RelicInstance.PROTECTED), false), new Slot(A, donor, false)), 0, true, DEFS, "t")
                .ok(), "primario protegido recusado");
    }

    private static void create(List<String> f) {
        ForgeRecipe make = recipe("""
                {"id":"respectcraft:selftest/make","mode":"create","inputs":[
                  {"role":"material","requirement":{"relic":"respectcraft:selftest/f_a"},"consume":true,"weight":3},
                  {"role":"material","requirement":{"relic":"respectcraft:selftest/f_b"},"consume":true,"weight":1},
                  {"role":"catalyst","requirement":{"relic":"respectcraft:selftest/f_b","unprotected":false}}],
                 "output":{"relic":"respectcraft:selftest/f_c","rolls":"weighted","missing":"new","specializations":"none"}}""");
        RelicInstance a = withQ(A, inst(A, 21L), 0.8, 0.5), b = withQ(B, inst(B, 22L), 0.4), cat = inst(B, 23L).withFlags(RelicInstance.PROTECTED);
        List<Slot> slots = List.of(new Slot(A, a, false), new Slot(B, b, false), new Slot(B, cat, true));
        var plan = ForgePlanner.plan(make, slots, 5L, true, DEFS, "tester");
        check(f, plan.ok(), "criacao recusada: " + plan.refusal());
        if (!plan.ok()) return;
        RelicInstance out = plan.result();
        check(f, plan.newIdentity() && out.definition().equals(C.id()) && out.xp() == 0 && out.flags() == 0 && out.specializations().isEmpty()
                && !Set.of(a.instanceId(), b.instanceId(), cat.instanceId()).contains(out.instanceId()), "copia nova");
        // x: (0.8*3 + 0.4*1) / 4 = 0.7 ; z: nenhum ingrediente tem -> rolagem nova pela semente do plano
        check(f, Math.abs(out.rolls().get("x").q() - 0.7) < 1e-9, "media ponderada: " + out.rolls().get("x"));
        check(f, out.rolls().containsKey("z"), "stat sem ingrediente");
        var again = ForgePlanner.plan(make, slots, 5L, true, DEFS, "tester");
        check(f, again.result().equals(out) && again.digest() == plan.digest(), "criacao nao deterministica (id/rolagens)");
        var next = ForgePlanner.plan(make, slots, 6L, true, DEFS, "tester");
        check(f, !next.result().instanceId().equals(out.instanceId()), "serial novo repetiu a identidade");
        check(f, plan.consumed().equals(List.of(a.instanceId(), b.instanceId())) && plan.retained().equals(List.of(cat.instanceId())),
                "catalisador retido (protegido e equipado podem ser retidos)");
        ForgeRecipe minimum = recipe("""
                {"id":"respectcraft:selftest/min","mode":"create","inputs":[{"role":"material","consume":true,"weight":1}],
                 "output":{"relic":"respectcraft:selftest/f_c","rolls":"weighted"}}""");
        var min = ForgePlanner.plan(minimum, List.of(new Slot(B, b, false)), 0, true, DEFS, "t");
        check(f, min.ok() && min.result().rolls().get("z").q() == 0.0, "stat sem ingrediente sem pedido de rolagem nova sorteou");
        ForgeRecipe unknownOut = recipe("""
                {"id":"respectcraft:selftest/uo","mode":"create","inputs":[{"role":"material","consume":true}],
                 "output":{"relic":"respectcraft:selftest/none"}}""");
        check(f, ForgePlanner.plan(unknownOut, List.of(new Slot(B, b, false)), 0, true, DEFS, "t").refusal() == Refusal.OUTPUT_UNKNOWN, "resultado desconhecido");
    }

    private static void specializations(List<String> f) {
        ForgeRecipe union = recipe("""
                {"id":"respectcraft:selftest/union","mode":"evolve","inputs":[{"role":"primary"},
                 {"role":"donor","consume":true,"specializations":true}],"output":{"specializations":"union"}}""");
        RelicInstance primary = inst(A, 31L).withXp(250).withSpecializations(List.of("p1"));
        RelicInstance donor = inst(A, 32L).withXp(250).withSpecializations(List.of("p2", "q1"));
        var plan = ForgePlanner.plan(union, List.of(new Slot(A, primary, false), new Slot(A, donor, false)), 0, true, DEFS, "t");
        // p2 tem o mesmo tier de p1 (recusado); q1 (tier 2) entra
        check(f, plan.ok() && plan.result().specializations().equals(List.of("p1", "q1")), "heranca de especializacoes: "
                + (plan.ok() ? plan.result().specializations() : plan.refusal()));
        ForgeRecipe none = recipe("""
                {"id":"respectcraft:selftest/none","mode":"evolve","inputs":[{"role":"primary"}],"output":{"specializations":"none"}}""");
        var cleared = ForgePlanner.plan(none, List.of(new Slot(A, primary, false)), 0, true, DEFS, "t");
        check(f, cleared.ok() && cleared.result().specializations().isEmpty() && cleared.result().rolls().equals(primary.rolls()),
                "specializations=none");
    }

    private static void journal(List<String> f) {
        ForgeJournal j = new ForgeJournal();
        check(f, j.serial() == 0 && !j.applied(42L), "diario novo");
        // record e package-private: o self-test passa pelo Codec com um diario cheio
        List<ForgeJournal.Entry> entries = new ArrayList<>();
        for (int k = 0; k < ForgeJournal.LIMIT + 4; k++) {
            entries.add(new ForgeJournal.Entry(k, RespectCraft.id("selftest/r"), new UUID(0, k), List.of(new UUID(1, k)), k));
        }
        JsonObject json = new JsonObject();
        json.addProperty("serial", 20L);
        json.add("recent", ForgeJournal.Entry.CODEC.listOf().encodeStart(JsonOps.INSTANCE, entries).getOrThrow());
        ForgeJournal loaded = ForgeJournal.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(IllegalArgumentException::new);
        check(f, loaded.serial() == 20 && loaded.recent().size() == ForgeJournal.LIMIT && loaded.applied(19L) && !loaded.applied(0L),
                "diario limitado e lido");
        JsonElement round = ForgeJournal.CODEC.encodeStart(JsonOps.INSTANCE, loaded).getOrThrow();
        ForgeJournal back = ForgeJournal.CODEC.parse(JsonOps.INSTANCE, round).getOrThrow(IllegalArgumentException::new);
        check(f, back.serial() == loaded.serial() && back.recent().equals(loaded.recent()), "ida e volta do diario");
    }

    private static void network(List<String> f) {
        List<UUID> ids = List.of(new UUID(1, 2), new UUID(3, 4));
        var req = new ForgeNetworking.Request(new BlockPos(1, 64, -3), ForgeNetworking.ACTION_CONFIRM, "respectcraft:dev/forge/x", ids, -77L);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ForgeNetworking.Request.STREAM_CODEC.encode(buf, req);
        check(f, ForgeNetworking.Request.STREAM_CODEC.decode(buf).equals(req), "pacote de pedido ida e volta");
        FriendlyByteBuf bad = new FriendlyByteBuf(Unpooled.buffer());
        bad.writeBlockPos(BlockPos.ZERO);
        bad.writeVarInt(1);
        bad.writeUtf("x", 256);
        bad.writeVarInt(ForgeRecipe.MAX_INPUTS + 1);
        boolean refused;
        try {
            ForgeNetworking.Request.STREAM_CODEC.decode(bad);
            refused = false;
        } catch (RuntimeException e) {
            refused = true;
        }
        check(f, refused, "pedido com ingredientes demais aceito");
    }

    private static void presentation(List<String> f) {
        check(f, ForgePhase.PREPARING.next() == ForgePhase.RESONATING && ForgePhase.FUSING.next() == ForgePhase.REVEALING
                && ForgePhase.REVEALING.next() == ForgePhase.COMPLETED && ForgePhase.COMPLETED.next() == ForgePhase.IDLE
                && ForgePhase.CANCELLED.next() == ForgePhase.IDLE, "cadeia de fases");
        for (ForgePhase p : ForgePhase.values()) {
            check(f, !(p.needsOwner() && p.presenting()), "fase " + p + " precisa de dono e apresenta commit ao mesmo tempo");
            check(f, ForgePhase.byOrdinal(p.ordinal()) == p && ForgePhase.byClip(p.clip()) == p, "fase " + p + " por ordinal/clip");
        }
        JsonObject geo = resource("geo/block/arcane_forge.geo.json"), anim = resource("animations/block/arcane_forge.animation.json");
        check(f, geo != null && anim != null, "modelo/animacoes placeholder presentes");
        Set<String> bones = new HashSet<>();
        if (geo != null) {
            for (JsonElement g : geo.getAsJsonArray("minecraft:geometry")) {
                for (JsonElement b : g.getAsJsonObject().getAsJsonArray("bones")) bones.add(b.getAsJsonObject().get("name").getAsString());
            }
        }
        if (anim != null) {
            JsonObject anims = anim.getAsJsonObject("animations");
            for (ForgePhase p : ForgePhase.values()) check(f, anims.has(p.animation()), "clip " + p.animation());
        }
        Map<String, ForgeAnchors.Anchor> anchors = new HashMap<>(ForgeAnchors.all());
        for (String a : ForgeAnchors.REQUIRED) {
            ForgeAnchors.Anchor anchor = anchors.get(a);
            check(f, anchor != null, "ancora " + a + " no manifesto");
            if (anchor != null) check(f, bones.contains(anchor.bone()), "osso " + anchor.bone() + " da ancora " + a + " no modelo");
        }
        var p = ForgeAnchors.point("fx_ingredient_origin", net.minecraft.core.Direction.SOUTH);
        var n = ForgeAnchors.point("fx_ingredient_origin", net.minecraft.core.Direction.NORTH);
        check(f, p != null && n != null && Math.abs((p.z - 0.5) + (n.z - 0.5)) < 1e-9 && Math.abs(p.y - n.y) < 1e-9, "ancora girada pela frente");
    }

    private static JsonObject resource(String path) {
        try (InputStream in = RespectCraft.class.getResourceAsStream("/assets/respectcraft/" + path)) {
            if (in == null) return null;
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------------------------------------ Etapa 4.18.3

    private static void cinematic(List<String> f) {
        // Portes: o curto e exatamente a 4.18.2; as marcas sao calculadas a mao (fusing x 0,35 / x 0,65, revealing x 0,5).
        for (ForgePhase p : List.of(ForgePhase.FUSING, ForgePhase.REVEALING, ForgePhase.COMPLETED)) {
            check(f, ForgeFusion.ticks(p, Tier.SHORT) == p.ticks(), "porte curto muda a duracao de " + p);
        }
        check(f, ForgeFusion.ticks(ForgePhase.IDLE, Tier.GRAND) == ForgePhase.IDLE.ticks(), "porte muda fase fora da apresentacao");
        check(f, ForgeFusion.Marks.of(Tier.SHORT).equals(new ForgeFusion.Marks(14, 26, 40, 60, 80, 110)), "marcas do porte curto");
        check(f, ForgeFusion.Marks.of(Tier.STANDARD).equals(new ForgeFusion.Marks(22, 42, 64, 88, 112, 142)), "marcas do porte padrao");
        check(f, ForgeFusion.Marks.of(Tier.GRAND).equals(new ForgeFusion.Marks(35, 65, 100, 130, 160, 200)), "marcas do porte grandioso");
        for (Tier t : Tier.values()) {
            ForgeFusion.Marks m = ForgeFusion.Marks.of(t);
            check(f, 0 < m.resonance() && m.resonance() < m.accumulation() && m.accumulation() < m.impact() && m.impact() < m.revelation()
                    && m.revelation() < m.completion() && m.completion() < m.end() && m.end() == t.total(), "marcas crescentes em " + t);
            check(f, Tier.byId(t.id()) == t && Tier.byOrdinal(t.ordinal()) == t, "porte " + t + " por id/ordinal");
        }
        check(f, Tier.byId("huge") == null && Family.byId("holy") == null && Family.byId(null) == null, "nome desconhecido aceito");
        // Batidas (os oito conceitos sobre as fases existentes, sem maquina nova).
        check(f, ForgeFusion.beat(ForgePhase.PREPARING, Tier.SHORT, 0) == Beat.PREPARATION
                && ForgeFusion.beat(ForgePhase.RESONATING, Tier.SHORT, 99) == Beat.PREPARATION, "batida da previa");
        check(f, ForgeFusion.beat(ForgePhase.FUSING, Tier.SHORT, 0) == Beat.CONVERGENCE
                && ForgeFusion.beat(ForgePhase.FUSING, Tier.SHORT, 14) == Beat.RESONANCE
                && ForgeFusion.beat(ForgePhase.FUSING, Tier.SHORT, 26) == Beat.ACCUMULATION
                && ForgeFusion.beat(ForgePhase.FUSING, Tier.GRAND, 40) == Beat.RESONANCE, "batidas da fusao");
        check(f, ForgeFusion.beat(ForgePhase.REVEALING, Tier.SHORT, 0) == Beat.IMPACT
                && ForgeFusion.beat(ForgePhase.REVEALING, Tier.SHORT, 6) == Beat.MATERIALIZATION
                && ForgeFusion.beat(ForgePhase.REVEALING, Tier.SHORT, 20) == Beat.REVELATION
                && ForgeFusion.beat(ForgePhase.COMPLETED, Tier.GRAND, 0) == Beat.COMPLETION
                && ForgeFusion.beat(ForgePhase.IDLE, Tier.SHORT, 0) == null, "batidas da revelacao");
        check(f, ForgeFusion.progress(ForgePhase.FUSING, Tier.STANDARD, 32) == 0.5F
                && ForgeFusion.progress(ForgePhase.FUSING, Tier.STANDARD, 999) == 1F
                && ForgeFusion.progress(ForgePhase.FUSING, Tier.STANDARD, -5) == 0F, "progresso limitado");
        // Perfil: declarado vence; senao voto das tags (resultado primeiro); sem tag, arcana; porte pela raridade.
        check(f, ForgeFusion.family("demonic", List.of(List.of("cosmic_gem"))) == Family.DEMONIC, "familia declarada nao vence");
        check(f, ForgeFusion.family(null, List.of(List.of("cosmic_gem"), List.of("ember"), List.of("catalyst"))) == Family.COSMIC,
                "familia pelas tags");
        check(f, ForgeFusion.family(null, List.of(List.of("natural"), List.of("abyssal_ink", "abyssal")))
                == Family.ABYSSAL, "mais votos nao vence");
        check(f, ForgeFusion.family(null, List.of(List.of("divine"), List.of("temporal"))) == Family.DIVINE, "empate nao fica com a primeira");
        check(f, ForgeFusion.family(null, List.of(List.of("ember"))) == Family.ARCANE
                && ForgeFusion.family("nope", java.util.Collections.singletonList(null)) == Family.ARCANE, "familia padrao");
        check(f, ForgeFusion.tier(null, "COMMON") == Tier.SHORT && ForgeFusion.tier(null, "RARE") == Tier.STANDARD
                && ForgeFusion.tier(null, "MYTHIC") == Tier.GRAND && ForgeFusion.tier("grand", "COMMON") == Tier.GRAND
                && ForgeFusion.tier(null, null) == Tier.SHORT, "porte pela raridade");
        // Receita: o campo "presentation" e opcional e so aceita nomes conhecidos.
        ForgeRecipe plain = recipe("""
                {"id":"respectcraft:selftest/p","mode":"evolve","inputs":[{"role":"primary"}]}""");
        check(f, plain.presentation().family().isEmpty() && plain.presentation().tier().isEmpty(), "receita sem perfil ganhou perfil");
        ForgeRecipe declared = recipe("""
                {"id":"respectcraft:selftest/p","mode":"evolve","inputs":[{"role":"primary"}],
                 "presentation":{"family":"temporal","tier":"standard"}}""");
        check(f, declared.presentation().family().orElse("").equals("temporal")
                && declared.presentation().tier().orElse("").equals("standard"), "leitura do perfil da receita");
        check(f, rejected("""
                {"id":"respectcraft:selftest/p","mode":"evolve","inputs":[{"role":"primary"}],"presentation":{"family":"holy"}}"""),
                "familia desconhecida aceita");
        check(f, rejected("""
                {"id":"respectcraft:selftest/p","mode":"evolve","inputs":[{"role":"primary"}],"presentation":{"tier":"epic"}}"""),
                "porte desconhecido aceito");
        ForgeRecipe starlit = ForgeRecipes.get(RespectCraft.id("dev/forge/starlit_synthesis"));
        ForgeRecipe mastery = ForgeRecipes.get(RespectCraft.id("dev/forge/mastery_infusion"));
        check(f, starlit != null && "cosmic".equals(starlit.presentation().family().orElse(null))
                && "grand".equals(starlit.presentation().tier().orElse(null)), "perfil da fixture starlit_synthesis");
        check(f, mastery != null && "arcane".equals(mastery.presentation().family().orElse(null)), "perfil da fixture mastery_infusion");
        // Cena salva: ida e volta pelo NBT; leitura tolerante.
        UUID who = new UUID(7L, 9L);
        ForgeShow show = new ForgeShow(Family.TEMPORAL, Tier.STANDARD, true, List.of(
                new ForgeShow.Piece(RespectCraft.id("dev/a"), 5L, 0.75F, 2, false, true),
                new ForgeShow.Piece(RespectCraft.id("dev/b"), -3L, 0.25F, -1, true, false)),
                new ForgeShow.Piece(RespectCraft.id("dev/a"), 5L, 0.8F, 3, false, true), who);
        check(f, show.equals(ForgeShow.load(show.save())), "cena muda na ida e volta pelo NBT");
        check(f, ForgeShow.load(new net.minecraft.nbt.CompoundTag()) == null, "cena vazia lida como valida");
        net.minecraft.nbt.CompoundTag bent = show.save();
        bent.putString("family", "holy");
        check(f, ForgeShow.load(bent) == null, "cena com familia desconhecida lida como valida");
        // Pulo: so quem confirmou, so na sequencia longa.
        check(f, ForgeFusion.canSkip(ForgePhase.FUSING, true) && ForgeFusion.canSkip(ForgePhase.REVEALING, true)
                && !ForgeFusion.canSkip(ForgePhase.FUSING, false) && !ForgeFusion.canSkip(ForgePhase.COMPLETED, true)
                && !ForgeFusion.canSkip(ForgePhase.RESONATING, true), "regra do pulo");
        // Revisao de QA: clique comum de quem confirmou nao pula; so Shift + clique (mesma regra do botao Skip).
        check(f, ForgeFusion.clickSkips(ForgePhase.FUSING, true, true) && !ForgeFusion.clickSkips(ForgePhase.FUSING, true, false)
                && !ForgeFusion.clickSkips(ForgePhase.FUSING, false, true) && !ForgeFusion.clickSkips(ForgePhase.IDLE, true, true),
                "regra do pulo por clique");
        // Recarga: previa vira cancelada, cena no meio vira concluida, o resto fica como esta.
        for (ForgePhase p : ForgePhase.values()) {
            ForgePhase want = p.needsOwner() ? ForgePhase.CANCELLED
                    : p == ForgePhase.FUSING || p == ForgePhase.REVEALING ? ForgePhase.COMPLETED : null;
            check(f, ForgeFusion.afterLoad(p) == want, "fase depois da recarga para " + p);
        }
        check(f, ForgeFusion.afterLoad(null) == null, "recarga sem fase");
        check(f, ForgeNetworking.ACTION_SKIP == 4 && ForgeNetworking.ACTION_CANCEL == 3, "acao de pular no pacote");
        // Efeitos: os 27 perfis registrados no Calamidade e cada roteiro aceito pelos validadores do motor 0.16.9.
        int expected = Family.values().length * Tier.values().length;
        check(f, ForgeFusionFx.profiles() == expected, "perfis da cinematica registrados: " + ForgeFusionFx.profiles() + "/" + expected);
        for (Family family : Family.values()) {
            for (Tier tier : Tier.values()) {
                try {
                    ForgeFusionScenes.Scene scene = ForgeFusionScenes.build(family, tier, name -> {
                        ForgeAnchors.Anchor a = ForgeAnchors.get(name);
                        return a == null ? null : new double[]{a.x(), a.y(), a.z()};
                    });
                    var tl = scene.timeline();
                    for (var d : scene.decals()) d.validate(tl);
                    for (var p : scene.primitives()) p.validate(tl);
                    for (var e : scene.particles()) e.validate(tl);
                    for (var l : scene.lights()) l.validate(tl);
                    ForgeFusion.Marks m = ForgeFusion.Marks.of(tier);
                    check(f, scene.ticks() == tier.total() && tl.hasMarker("impact") && tl.hasMarker("complete")
                            && scene.particles().length <= 3 && scene.primitives().length <= 6 && scene.lights().length <= 4
                            && scene.decals().length <= 1 && m.end() == ForgeFusionFx.ticks(family, tier),
                            "roteiro " + family.id() + "/" + tier.id() + " fora do orcamento");
                } catch (RuntimeException e) {
                    f.add("arcane forge: roteiro " + family.id() + "/" + tier.id() + " recusado: " + e.getMessage());
                }
            }
        }
    }
}
