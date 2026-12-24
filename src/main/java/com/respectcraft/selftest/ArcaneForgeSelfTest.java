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
import com.respectcraft.relic.forge.ForgeAnchors;
import com.respectcraft.relic.forge.ForgeJournal;
import com.respectcraft.relic.forge.ForgePhase;
import com.respectcraft.relic.forge.ForgePlanner;
import com.respectcraft.relic.forge.ForgePlanner.Refusal;
import com.respectcraft.relic.forge.ForgePlanner.Slot;
import com.respectcraft.relic.forge.ForgeRecipe;
import com.respectcraft.relic.forge.ForgeRecipes;
import com.respectcraft.relic.forge.fusion.FusionChoreography;
import com.respectcraft.relic.forge.fusion.FusionProfile;
import com.respectcraft.relic.forge.fusion.FusionProfiles;
import com.respectcraft.relic.forge.fusion.FusionScene;
import com.respectcraft.relic.forge.fusion.FusionTimeline;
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
 * placeholder. Valores esperados calculados a mao.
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
        fusion(f);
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

    // ------------------------------------------------------------------------------------------------ 4.18.3: fusao

    /** Etapa 4.18.3: perfis de fusao (dados, ids vanilla), linha do tempo, coreografia, receitas e pacote da cena. */
    private static void fusion(List<String> f) {
        check(f, FusionProfiles.problems().isEmpty(), "perfis de fusao sem erro de leitura: " + FusionProfiles.problems());
        for (FusionProfile.Family fam : FusionProfile.Family.values()) {
            ResourceLocation id = RespectCraft.id(fam.id());
            check(f, FusionProfiles.has(id) && FusionProfiles.get(id).family() == fam, "perfil da familia " + fam.id());
        }
        check(f, FusionProfiles.get(RespectCraft.id("nao_existe")).id().equals(FusionProfiles.DEFAULT), "perfil desconhecido = padrao");
        Set<FusionProfile.Pattern> patterns = new HashSet<>();
        for (FusionProfile p : FusionProfiles.values()) {
            patterns.add(p.pattern());
            for (FusionProfile.Sound snd : p.sounds().values()) {
                check(f, net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(snd.id()), p.id() + ": som " + snd.id());
            }
            for (String part : List.of(p.particle(), p.particleAccent())) {
                ResourceLocation pid = ResourceLocation.tryParse(part);
                var type = pid == null ? null : net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.get(pid);
                check(f, type instanceof net.minecraft.core.particles.SimpleParticleType, p.id() + ": particula simples " + part);
            }
            check(f, p.sounds().keySet().containsAll(List.of(FusionProfile.Beat.PRESENT, FusionProfile.Beat.IMPACT, FusionProfile.Beat.REVEAL)),
                    p.id() + ": sons de apresentacao, impacto e revelacao");
            choreography(f, p);
        }
        check(f, patterns.size() == FusionProfile.Pattern.values().length, "toda coreografia usada por alguma familia");

        // linha do tempo: soma, impacto, escalas e teto
        FusionProfile arcane = FusionProfiles.get(RespectCraft.id("arcane"));
        FusionTimeline one = FusionTimeline.of(arcane, 1.0, 1);
        check(f, one.total() == arcane.total() && one.impactAt() == 16 + 30 + 24 && one.fusingTicks() + one.revealTicks() + one.lingerTicks()
                == one.total(), "linha do tempo arcana (16+30+24 ate o impacto)");
        check(f, FusionTimeline.of(arcane, 1.0, 3).converge() == one.converge() + 2 * FusionTimeline.PER_INGREDIENT, "convergencia por ingrediente");
        FusionTimeline small = FusionTimeline.of(arcane, 0.5, 2), big = FusionTimeline.of(arcane, 2.0, 2);
        check(f, small.total() < FusionTimeline.of(arcane, 1.0, 2).total() && big.total() > FusionTimeline.of(arcane, 1.0, 2).total(),
                "receita simples curta, excepcional longa");
        check(f, small.impact() == big.impact(), "o impacto nao se alonga");
        for (FusionProfile p : FusionProfiles.values()) {
            check(f, FusionTimeline.of(p, FusionTimeline.MAX_SCALE, 6).total() <= FusionTimeline.MAX_TOTAL, p.id() + ": teto de 30 s");
        }
        check(f, one.beatAt(0) == FusionProfile.Beat.PRESENT && one.beatAt(one.impactAt()) == FusionProfile.Beat.IMPACT
                && one.beatAt(one.impactAt() - 0.01) == FusionProfile.Beat.RESONATE && one.beatAt(one.total() + 5) == FusionProfile.Beat.LINGER,
                "momento por tick");
        check(f, FusionTimeline.clampScale(Double.NaN) == 1.0 && FusionTimeline.clampScale(9) == FusionTimeline.MAX_SCALE, "escala limitada");
        check(f, FusionChoreography.core(one, one.impactAt()) == 1.0 && FusionChoreography.core(one, one.total()) == 0
                && FusionChoreography.shock(one, one.impactAt() - 1) < 0 && FusionChoreography.shock(one, one.impactAt() + 1) >= 0,
                "nucleo e onda de choque no impacto");

        // parse: familia nova traz a coreografia dela; valores fora do limite sao recusados
        JsonObject fam = JsonParser.parseString("{\"family\":\"comedic\",\"radius\":1.2}").getAsJsonObject();
        FusionProfile parsed = FusionProfile.parse(RespectCraft.id("t"), fam, FusionProfile.neutral(RespectCraft.id("t")));
        check(f, parsed.pattern() == FusionProfile.Pattern.BOUNCE && parsed.sigil() == FusionProfile.Family.COMEDIC.sigil
                && Math.abs(parsed.radius() - 1.2) < 1e-9, "familia no parse traz padrao e sigilo");
        boolean refused;
        try {
            FusionProfile.parse(RespectCraft.id("t"), JsonParser.parseString("{\"beats\":{\"impact\":0}}").getAsJsonObject(),
                    FusionProfile.neutral(RespectCraft.id("t")));
            refused = false;
        } catch (IllegalArgumentException e) {
            refused = true;
        }
        check(f, refused, "tempo zero recusado");

        // receitas: presentation com padrao e perfis existentes
        JsonObject bare = JsonParser.parseString("{\"id\":\"respectcraft:t\",\"mode\":\"create\",\"inputs\":[{\"role\":\"material\"}],"
                + "\"output\":{\"relic\":\"respectcraft:dev/resonance_prism\"}}").getAsJsonObject();
        var decoded = ForgeRecipe.CODEC.parse(JsonOps.INSTANCE, bare).result();
        check(f, decoded.isPresent() && decoded.get().presentation().equals(ForgeRecipe.Presentation.DEFAULT), "receita sem presentation = padrao");
        bare.add("presentation", JsonParser.parseString("{\"profile\":\"respectcraft:cosmic\",\"scale\":9}"));
        check(f, ForgeRecipe.CODEC.parse(JsonOps.INSTANCE, bare).result().isEmpty(), "escala da apresentacao fora do limite recusada");
        for (ForgeRecipe r : ForgeRecipes.all()) {
            check(f, FusionProfiles.has(r.presentation().profile()), r.id() + ": perfil de fusao " + r.presentation().profile());
        }

        // pacote da cena
        FusionScene scene = new FusionScene(new BlockPos(3, 70, -9), RespectCraft.id("cosmic"), 1.6, 12345L,
                FusionTimeline.of(FusionProfiles.get(RespectCraft.id("cosmic")), 1.6, 3), FusionScene.phaseOf(0x1234_5678_9ABCL),
                List.of(new FusionScene.Part(RespectCraft.id("dev/materials/starlit_shard"), 7L, 0.4F, -1, true),
                        new FusionScene.Part(RespectCraft.id("dev/materials/binding_catalyst"), -3L, 0.9F, 2, false)),
                new FusionScene.Part(RespectCraft.id("dev/resonance_prism"), 99L, 0.61F, 1, false), 1, false);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        FusionScene.CODEC.encode(buf, scene);
        FusionScene back = FusionScene.CODEC.decode(buf);
        check(f, back.equals(scene) && buf.readableBytes() == 0, "pacote da cena ida e volta");
        check(f, FusionScene.phaseOf(1L) >= 0 && FusionScene.phaseOf(-1L) < Math.PI * 2, "fase da cena em [0, 2pi)");
    }

    /** Coreografia de um perfil: comeca na origem, termina na convergencia (consumidas) ou na origem (retidas), sem NaN. */
    private static void choreography(List<String> f, FusionProfile p) {
        FusionChoreography.Frame fr = FusionChoreography.forgeFrame();
        int n = 3;
        FusionTimeline tl = FusionTimeline.of(p, 1.0, n);
        for (double motion : new double[]{0, 1}) {
            for (int i = 0; i < n; i++) {
                boolean consumed = i < 2;
                FusionChoreography.Pose start = FusionChoreography.ingredient(p, tl, fr, i, n, consumed, 0, motion, 0.3);
                check(f, dist(start, fr.origin()) < 1e-6, p.id() + ": ingrediente nasce na origem");
                for (double t = 0; t <= tl.total(); t += 0.5) {
                    FusionChoreography.Pose q = FusionChoreography.ingredient(p, tl, fr, i, n, consumed, t, motion, 0.3);
                    if (!(Double.isFinite(q.x()) && Double.isFinite(q.y()) && Double.isFinite(q.z()) && Double.isFinite(q.scale())
                            && q.alpha() >= 0 && q.alpha() <= 1 && Math.abs(q.x()) < 4 && q.y() > -2 && q.y() < 5 && Math.abs(q.z()) < 4)) {
                        f.add("arcane forge: " + p.id() + ": pose fora do palco em t=" + t);
                        return;
                    }
                }
                double justBefore = tl.end(FusionProfile.Beat.IMPACT) - 0.01;
                FusionChoreography.Pose atImpact = FusionChoreography.ingredient(p, tl, fr, i, n, consumed, justBefore, motion, 0.3);
                if (consumed) {
                    check(f, dist(atImpact, fr.convergence()) < 0.02, p.id() + ": consumida chega a convergencia");
                    check(f, !FusionChoreography.ingredient(p, tl, fr, i, n, true, tl.end(FusionProfile.Beat.IMPACT), motion, 0.3).visible(),
                            p.id() + ": consumida some depois do impacto");
                } else {
                    check(f, !FusionChoreography.ingredient(p, tl, fr, i, n, false, tl.total(), motion, 0.3).visible(),
                            p.id() + ": retida some no fim");
                }
            }
            check(f, !FusionChoreography.result(p, tl, fr, tl.impactAt() - 1, motion).visible()
                    && FusionChoreography.result(p, tl, fr, tl.start(FusionProfile.Beat.LINGER), motion).visible()
                    && !FusionChoreography.result(p, tl, fr, tl.total(), motion).visible(), p.id() + ": resultado so depois do impacto");
            FusionChoreography.Pose shown = FusionChoreography.result(p, tl, fr, tl.start(FusionProfile.Beat.LINGER), motion);
            check(f, dist(shown, fr.result()) < 0.05, p.id() + ": resultado em fx_result");
        }
    }

    private static double dist(FusionChoreography.Pose p, double[] at) {
        double dx = p.x() - at[0], dy = p.y() - at[1], dz = p.z() - at[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static JsonObject resource(String path) {
        try (InputStream in = RespectCraft.class.getResourceAsStream("/assets/respectcraft/" + path)) {
            if (in == null) return null;
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }
}
