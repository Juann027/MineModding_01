package com.respectcraft.selftest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.respectcraft.RespectCraft;
import com.respectcraft.rifter.DimensionRifter;
import com.respectcraft.rifter.RifterPhase;
import com.respectcraft.rifter.RifterPresentationEvent;
import com.respectcraft.rifter.RifterRules;
import com.respectcraft.rifter.destination.DestinationCodes;
import com.respectcraft.rifter.destination.DestinationRegistry;
import com.respectcraft.rifter.destination.ProceduralSignatures;
import com.respectcraft.rifter.destination.RifterDestination;
import com.respectcraft.rifter.journal.RifterJournal;
import com.respectcraft.rifter.requirement.ItemTransaction;
import com.respectcraft.rifter.requirement.RifterRequirement;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * Pure rules of the Dimension Rifter (Phase 1): codes (normalization, limits, procedural checksum), procedural
 * signatures (determinism), destination parsing refusals, journal operations and codec round trip, the rate limiter,
 * the transactional item consumption, the animation state machine, and the delivered model/animation contract read from
 * the jar (nine clips, six FX anchors) plus the GUI kit manifests.
 */
final class RifterSelfTest {
    private RifterSelfTest() {}

    static void run(List<String> f) {
        codes(f);
        procedural(f);
        registry(f);
        journal(f);
        rules(f);
        items(f);
        phases(f);
        assets(f);
        phaseOneOneRegressions(f);
    }

    /** Phase 1.1 regressions: chunk tickets of concurrent sessions are distinct; refresh and actions have separate budgets. */
    private static void phaseOneOneRegressions(List<String> f) {
        java.util.UUID a = new java.util.UUID(1, 2), b = new java.util.UUID(1, 3);
        // Vanilla merges tickets whose values compare equal: two players aimed at one chunk must never compare equal.
        check(f, com.respectcraft.rifter.RifterArrival.TICKET.getComparator().compare(a, b) != 0,
                "two sessions on the same chunk share one chunk ticket");
        check(f, com.respectcraft.rifter.RifterArrival.TICKET.getComparator().compare(a, new java.util.UUID(1, 2)) == 0,
                "the same session's ticket is not recognised on release");
        // A refresh at tick 0 must not make an action at tick 2 "too fast" (separate limiters).
        RifterRules.Limiter actions = new RifterRules.Limiter(4, 1200, 40), refresh = new RifterRules.Limiter(10, 1200, 30);
        check(f, refresh.allow(100) && actions.allow(102), "an automatic refresh blocks the next action");
        check(f, !refresh.allow(105), "refresh limiter no longer limits");
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("rifter: " + what);
    }

    private static void codes(List<String> f) {
        DestinationCodes.Normalized n = DestinationCodes.normalize(" vrtx – 7q2m ");
        check(f, n.ok() && n.code().equals("VRTX7Q2M"), "normalization of separators, case and spaces");
        check(f, DestinationCodes.normalize("ECHO").code().equals("ECH0") && DestinationCodes.normalize("IL").failure() == DestinationCodes.Failure.TOO_SHORT,
                "O folds to 0, I/L to 1");
        check(f, DestinationCodes.normalize("").failure() == DestinationCodes.Failure.EMPTY, "empty code refused");
        check(f, DestinationCodes.normalize("---").failure() == DestinationCodes.Failure.EMPTY, "separators only refused");
        check(f, DestinationCodes.normalize("ABC").failure() == DestinationCodes.Failure.TOO_SHORT, "too short refused");
        check(f, DestinationCodes.normalize("ABCDEFGHJKMNPQRST").failure() == DestinationCodes.Failure.TOO_LONG, "too long refused");
        check(f, DestinationCodes.normalize("A".repeat(DestinationCodes.MAX_INPUT + 1)).failure() == DestinationCodes.Failure.TOO_LONG, "input limit");
        check(f, DestinationCodes.normalize("AB$D").failure() == DestinationCodes.Failure.INVALID_CHARACTERS, "symbols refused");
        check(f, DestinationCodes.normalize("ÀBCD").failure() == DestinationCodes.Failure.INVALID_CHARACTERS, "non-ASCII refused");
        check(f, DestinationCodes.normalize("ABC\u0000D").failure() == DestinationCodes.Failure.INVALID_CHARACTERS, "control characters refused");
        check(f, DestinationCodes.display("VRTX7Q2M").equals("VRTX-7Q2M"), "display grouping");
    }

    private static void procedural(List<String> f) {
        long[] seeds = {0, 1, 42, 123456789L, DestinationCodes.SEED_MASK};
        for (long seed : seeds) {
            String code = DestinationCodes.proceduralCode(seed);
            check(f, DestinationCodes.isProceduralShape(code) && DestinationCodes.proceduralSeed(code) == (seed & DestinationCodes.SEED_MASK),
                    "procedural code round trip for " + seed);
            check(f, DestinationCodes.display(code).startsWith("PRC-") && DestinationCodes.normalize(DestinationCodes.display(code)).code().equals(code),
                    "procedural display round trip");
            // one substitution in the data part must break the check (except the 31-apart pair 0/Z)
            char c = code.charAt(5);
            char other = c == '7' ? '8' : '7';
            String bad = code.substring(0, 5) + other + code.substring(6);
            check(f, DestinationCodes.proceduralSeed(bad) == -1, "checksum catches a substitution in " + code);
        }
        RifterDestination a = ProceduralSignatures.describe(42), b = ProceduralSignatures.describe(42);
        check(f, a.id().equals(b.id()) && a.display().equals(b.display()) && a.environment().equals(b.environment()), "procedural signature deterministic");
        check(f, a.kind() == RifterDestination.Kind.PROCEDURAL && !a.travelCapable(), "procedural signature is not travel-capable in Phase 1");
        check(f, a.environment().stability().isEmpty() && a.environment().danger().isEmpty(), "procedural signature invents no stats");
        String code = DestinationCodes.proceduralCode(42);
        check(f, ProceduralSignatures.codeOf(ProceduralSignatures.idFor(code)).equals(code), "procedural id <-> code");
    }

    private static JsonElement json(String s) { return JsonParser.parseString(s); }

    private static void registry(List<String> f) {
        String target = "\"target\":{\"type\":\"dimension\",\"dimension\":\"minecraft:overworld\"}";
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        files.put(RespectCraft.id("t/good"), json("{\"kind\":\"authored\",\"display\":{\"name\":\"x\"},\"codes\":[\"GOOD-1234\"]," + target + "}"));
        files.put(RespectCraft.id("t/dupe"), json("{\"kind\":\"authored\",\"display\":{\"name\":\"x\"},\"codes\":[\"good1234\"]," + target + "}"));
        files.put(RespectCraft.id("t/prc"), json("{\"kind\":\"authored\",\"display\":{\"name\":\"x\"},\"codes\":[\"PRC-ABCD\"]," + target + "}"));
        files.put(RespectCraft.id("t/proc"), json("{\"kind\":\"procedural\",\"display\":{\"name\":\"x\"}," + target + "}"));
        files.put(RespectCraft.id("t/badcode"), json("{\"kind\":\"authored\",\"display\":{\"name\":\"x\"},\"codes\":[\"!!\"]," + target + "}"));
        files.put(RespectCraft.id("t/badtype"), json("{\"kind\":\"authored\",\"display\":{\"name\":\"x\"},\"target\":{\"type\":\"command\",\"run\":\"op @a\"}}"));
        files.put(RespectCraft.id("t/badreq"), json("{\"kind\":\"authored\",\"display\":{\"name\":\"x\"}," + target
                + ",\"requirements\":[{\"type\":\"item\",\"item\":\"minecraft:stone\",\"count\":999}]}"));
        DestinationRegistry.Catalog cat = DestinationRegistry.parse(files);
        // "dupe" sorts before "good": whichever comes first keeps the code, the other is refused.
        check(f, cat.byId().size() == 1 && cat.byCode().size() == 1 && cat.byCode().containsKey("G00D1234"), "only one of two files sharing a code loads");
        check(f, cat.errors().size() == 6, "six invalid destination files refused (got " + cat.errors().size() + ")");
        check(f, !cat.byId().containsKey(RespectCraft.id("t/badtype")), "unknown target type (no command execution) refused");
    }

    private static void journal(List<String> f) {
        ResourceLocation id = RespectCraft.id("test/dest");
        RifterJournal j = RifterJournal.EMPTY.discover(id, 10).discover(id, 99);
        check(f, j.entry(id).discoveredAt() == 10, "discovery keeps the first timestamp");
        j = j.unlock(id, 20).visit(id, 30).visit(id, 40).favorite(id, true).scanned();
        RifterJournal.Entry e = j.entry(id);
        check(f, e.unlocked() && e.visits() == 2 && e.firstVisitAt() == 30 && e.lastVisitAt() == 40 && e.favorite() && j.scans() == 1,
                "journal unlock/visit/favorite/scan");
        RifterJournal.ReturnPoint rp = new RifterJournal.ReturnPoint(Level.NETHER, 1.5, 64, -3.5, 90F, 0F, 50);
        j = j.withReturn(rp);
        var encoded = RifterJournal.CODEC.encodeStart(JsonOps.INSTANCE, j).getOrThrow();
        RifterJournal back = RifterJournal.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        check(f, back.equals(j), "journal codec round trip");
        JsonObject legacy = encoded.getAsJsonObject().deepCopy();
        legacy.addProperty("format", 0);
        legacy.getAsJsonObject("entries").getAsJsonObject(id.toString()).addProperty("note", "x".repeat(200));
        RifterJournal migrated = RifterJournal.CODEC.parse(JsonOps.INSTANCE, legacy).getOrThrow();
        check(f, migrated.format() == RifterJournal.FORMAT && migrated.entry(id).note().length() == RifterJournal.MAX_NOTE,
                "journal migration (format, note limit)");
        RifterJournal full = RifterJournal.EMPTY;
        for (int i = 0; i < RifterJournal.MAX_PROCEDURAL; i++) full = full.discover(ProceduralSignatures.idFor(DestinationCodes.proceduralCode(i)), 1);
        check(f, !full.canAdd(ProceduralSignatures.idFor(DestinationCodes.proceduralCode(999)), true)
                && full.canAdd(id, false) && full.canAdd(ProceduralSignatures.idFor(DestinationCodes.proceduralCode(3)), true),
                "procedural journal cap (known entries still update)");
        check(f, j.forget(id).entry(id).equals(RifterJournal.Entry.NEW), "forget");
    }

    private static void rules(List<String> f) {
        RifterRules.Limiter l = new RifterRules.Limiter(4, 100, 3);
        check(f, l.allow(0) && !l.allow(2) && l.allow(4) && l.allow(8) && !l.allow(12) && l.allow(100), "rate limiter (interval and window)");
        check(f, RifterRules.scale(1, 8) == 0.125 && RifterRules.scale(8, 1) == 8 && RifterRules.scale(0, 1) == 1, "coordinate scale");
        check(f, RifterRules.clampToBorder(1e9, 0, 1000, 32) == 968 && RifterRules.clampToBorder(5, 0, 10, 32) == 0, "border clamp");
        check(f, RifterRules.progress(50, 100) == 0.5F && RifterRules.progress(5, 0) == 1F, "progress");
        long a = RifterRules.scanSeed(1, 2, 3, 0), b = RifterRules.scanSeed(1, 2, 3, 0), c = RifterRules.scanSeed(1, 2, 3, 1);
        check(f, a == b && a != c, "scan seed deterministic per scan count");
        Set<String> anchors = new HashSet<>();
        for (String anchor : DimensionRifter.FX_ANCHORS) if (RifterPresentationEvent.anchorOffset(anchor) != null) anchors.add(anchor);
        check(f, anchors.size() == 6, "FX anchor rest offsets for all six anchors");
    }

    private static void items(List<String> f) {
        SimpleContainer inv = new SimpleContainer(4);
        inv.setItem(0, new ItemStack(Items.ENDER_PEARL, 1));
        inv.setItem(2, new ItemStack(Items.ENDER_PEARL, 2));
        inv.setItem(3, new ItemStack(Items.DIAMOND, 1));
        RifterRequirement.Cost pearls = new RifterRequirement.Cost(s -> s.is(Items.ENDER_PEARL), 3, RifterRequirement.Consume.ON_TRAVEL, Component.empty());
        RifterRequirement.Cost diamond = new RifterRequirement.Cost(s -> s.is(Items.DIAMOND), 1, RifterRequirement.Consume.ON_UNLOCK, Component.empty());
        ItemTransaction.Plan plan = ItemTransaction.plan(inv, List.of(pearls, diamond));
        check(f, plan.complete(), "item plan over several stacks");
        check(f, ItemTransaction.commit(inv, List.of(pearls, diamond), plan) && inv.isEmpty(), "item commit consumes exactly the plan");
        inv.setItem(0, new ItemStack(Items.ENDER_PEARL, 2));
        ItemTransaction.Plan short_ = ItemTransaction.plan(inv, List.of(pearls));
        check(f, !short_.complete() && inv.getItem(0).getCount() == 2, "incomplete plan consumes nothing");
        inv.setItem(0, new ItemStack(Items.ENDER_PEARL, 3));
        ItemTransaction.Plan ok = ItemTransaction.plan(inv, List.of(pearls));
        inv.setItem(0, new ItemStack(Items.ENDER_PEARL, 1)); // inventory changed between plan and commit
        check(f, !ItemTransaction.commit(inv, List.of(pearls), ok) && inv.getItem(0).getCount() == 1, "commit re-verifies and refuses a stale plan");
        RifterRequirement.Cost shared = new RifterRequirement.Cost(s -> s.is(Items.ENDER_PEARL), 1, RifterRequirement.Consume.ON_TRAVEL, Component.empty());
        check(f, !ItemTransaction.plan(inv, List.of(shared, shared)).complete(), "two costs never count the same item twice");
        check(f, ItemTransaction.phase(List.of(pearls, diamond), RifterRequirement.Consume.ON_UNLOCK).equals(List.of(diamond)), "cost phase filter");
    }

    private static void phases(List<String> f) {
        Set<String> clips = new HashSet<>();
        for (RifterPhase p : RifterPhase.values()) {
            clips.add(p.clip());
            check(f, RifterPhase.byClip(p.clip()) == p && RifterPhase.byOrdinal(p.ordinal()) == p, "phase lookup " + p);
            check(f, p.loop() == (p.ticks() < 0), "phase " + p + " is either a loop or timed");
            check(f, p.animation().equals("animation.dimension_rifter." + p.clip()), "phase " + p + " animation id");
        }
        check(f, clips.size() == 9 && clips.containsAll(List.of("dormant", "idle", "interact", "scanning", "access_granted",
                "access_denied", "rift_opening", "rift_active", "rift_closing")), "nine exact clip ids");
        check(f, RifterPhase.RIFT_OPENING.next() == RifterPhase.RIFT_ACTIVE && RifterPhase.RIFT_ACTIVE.next() == RifterPhase.RIFT_CLOSING
                && RifterPhase.RIFT_CLOSING.next() == RifterPhase.IDLE && RifterPhase.ACCESS_DENIED.next() == RifterPhase.IDLE, "phase transitions");
        check(f, RifterPhase.byOrdinal(99) == RifterPhase.IDLE || RifterPhase.byOrdinal(99) == RifterPhase.DORMANT, "unknown phase ordinal is safe");
    }

    private static JsonObject resource(String path) {
        try (InputStream in = RespectCraft.class.getResourceAsStream("/assets/respectcraft/" + path)) {
            if (in == null) return null;
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }

    private static void assets(List<String> f) {
        JsonObject geo = resource("geo/block/dimension_rifter.geo.json");
        JsonObject anim = resource("animations/block/dimension_rifter.animation.json");
        check(f, geo != null && anim != null, "model and animation files present");
        if (geo != null) {
            Set<String> bones = new HashSet<>();
            for (JsonElement g : geo.getAsJsonArray("minecraft:geometry")) {
                for (JsonElement b : g.getAsJsonObject().getAsJsonArray("bones")) bones.add(b.getAsJsonObject().get("name").getAsString());
            }
            for (String a : DimensionRifter.FX_ANCHORS) check(f, bones.contains(a), "FX anchor bone " + a + " in the model");
        }
        if (anim != null) {
            JsonObject anims = anim.getAsJsonObject("animations");
            for (RifterPhase p : RifterPhase.values()) check(f, anims.has(p.animation()), "animation " + p.animation() + " in the file");
        }
        JsonObject kitAssets = resource("dimension_rifter/assets.json"), layouts = resource("dimension_rifter/layouts.json"),
                animations = resource("dimension_rifter/animations.json");
        check(f, kitAssets != null && layouts != null && animations != null, "GUI kit manifests present");
        if (kitAssets == null || layouts == null || animations == null) return;
        JsonObject known = kitAssets.getAsJsonObject("assets");
        int missing = 0;
        for (String section : List.of("navigation", "discovery", "journal", "authorization")) {
            JsonObject sec = layouts.getAsJsonObject("layouts").getAsJsonObject(section);
            check(f, sec != null && sec.has("standard") && sec.has("compact"), "layout " + section + " standard+compact");
            if (sec == null) continue;
            for (String variant : List.of("standard", "compact")) {
                if (!sec.has(variant)) continue;
                for (var e : sec.getAsJsonObject(variant).getAsJsonObject("elements").entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    if (o.has("asset") && !known.has(o.get("asset").getAsString())) missing++;
                    if (o.has("animation") && !animations.getAsJsonObject("animations").has(o.get("animation").getAsString())) missing++;
                }
            }
        }
        check(f, missing == 0, missing + " layout references without an asset/animation");
    }
}
