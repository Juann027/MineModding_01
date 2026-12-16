package com.respectcraft.unlock;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.serialization.JsonOps;
import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.BossDefeatEvent;
import com.respectcraft.finisher.FinisherDef;
import com.respectcraft.finisher.FinisherParticipants;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.quest.QuestDef;
import com.respectcraft.quest.QuestRegistry;
import com.respectcraft.quest.QuestService;
import com.respectcraft.testgame.FinisherTestMechanic;
import com.respectcraft.unlock.rules.UnlockCatalog;
import com.respectcraft.unlock.rules.UnlockLedger;
import com.respectcraft.unlock.rules.UnlockRequirement;
import com.respectcraft.unlock.rules.UnlockRules;
import com.respectcraft.unlock.rules.UnlockRulesCheck;
import com.respectcraft.unlock.rules.Unlockable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * {@code /respectcraft unlock} (Stage 4.19, permission 2):
 * <ul>
 *   <li>{@code list}, {@code validate}: the catalog and its problems (plus quest references the quest catalog lacks);</li>
 *   <li>{@code check <player> [id]}: grants, marks and each unlockable's requirements for a player;</li>
 *   <li>{@code grant <player> <id>}, {@code revoke <player> <id>}: admin source (idempotent);</li>
 *   <li>{@code rules [rounds]}: the pure rules check on the server;</li>
 *   <li>{@code stats}: sync packets sent since the server started (CI checks it does not grow by itself);</li>
 *   <li>{@code probe}, {@code probe save}, {@code probe verify}: dedicated-server integration test with fake players and
 *       the dev fixtures (skipped when they are off). {@code save} writes a fake player's data to the world folder and
 *       {@code verify} reads it back after a server restart.</li>
 * </ul>
 * The dev fixture ids appear only here (test code), never in game logic.
 */
public final class UnlockCommands {
    private UnlockCommands() {}

    /** Dev fixtures (data/respectcraft/unlockable/dev/). */
    static final String FIX_COMBO = "respectcraft:dev/lock_combo";
    static final String FIX_TAKEDOWN = "respectcraft:dev/lock_takedown";
    static final String FIX_RASTEIRA = "respectcraft:dev/lock_rasteira";

    /** Fixed fake profiles (bracketed names never match a real player). */
    private static final GameProfile PROBE_A = new GameProfile(UUID.fromString("5e7e0419-4190-4190-8419-00000000a419"), "[UnlockProbeA]");
    private static final GameProfile PROBE_B = new GameProfile(UUID.fromString("5e7e0419-4190-4190-8419-00000000b419"), "[UnlockProbeB]");
    private static final GameProfile PROBE_RESPAWNED = new GameProfile(UUID.fromString("5e7e0419-4190-4190-8419-00000000c419"), "[UnlockProbeC]");
    private static final GameProfile PROBE_SAVED = new GameProfile(UUID.fromString("5e7e0419-4190-4190-8419-00000000d419"), "[UnlockProbeSaved]");
    private static final String SAVE_FILE = "respectcraft_probe/unlock_probe.dat";
    private static final String EXPECTED = "respectcraft_expected";

    private static final SuggestionProvider<CommandSourceStack> IDS = (c, b) ->
            SharedSuggestionProvider.suggest(Unlockables.catalog().definitions().stream().map(Unlockable::id), b);

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("unlock").requires(s -> s.hasPermission(2))
                .then(Commands.literal("list").executes(UnlockCommands::list))
                .then(Commands.literal("validate").executes(UnlockCommands::validate))
                .then(Commands.literal("check").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> check(c, EntityArgument.getPlayer(c, "player"), null))
                        .then(Commands.argument("id", StringArgumentType.greedyString()).suggests(IDS)
                                .executes(c -> check(c, EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "id"))))))
                .then(Commands.literal("grant").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("id", StringArgumentType.greedyString()).suggests(IDS)
                                .executes(c -> grant(c, EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "id"))))))
                .then(Commands.literal("revoke").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("id", StringArgumentType.greedyString()).suggests(IDS)
                                .executes(c -> revoke(c, EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "id"))))))
                .then(Commands.literal("rules").executes(c -> rules(c, 400))
                        .then(Commands.argument("rounds", IntegerArgumentType.integer(1, 20000))
                                .executes(c -> rules(c, IntegerArgumentType.getInteger(c, "rounds")))))
                .then(Commands.literal("stats").executes(UnlockCommands::stats))
                .then(Commands.literal("probe").executes(UnlockCommands::probe)
                        .then(Commands.literal("save").executes(UnlockCommands::probeSave))
                        .then(Commands.literal("verify").executes(UnlockCommands::probeVerify)));
    }

    private static void say(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
    }

    private static void fail(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendFailure(Component.literal(text));
    }

    // ------------------------------------------------------------------ admin and diagnostics

    private static int list(CommandContext<CommandSourceStack> c) {
        UnlockCatalog cat = Unlockables.catalog();
        say(c, "Unlockables: " + cat.size() + " loaded (" + cat.devCount() + " dev_only), " + cat.problems().size() + " refused"
                + (UnlockConfig.devFixtures() ? "; dev fixtures on" : ""));
        for (Unlockable u : cat.definitions()) {
            say(c, " - " + u.id() + (u.devOnly() ? " [dev_only]" : "") + ": " + u.category() + " " + u.target()
                    + (u.automatic() ? " requires " + String.join(", ", u.requires().stream().map(UnlockRules::describe).toList()) : " (explicit grants only)"));
        }
        List<String> locked = UnlockService.lockedFinishers(cat);
        say(c, "Locked finishers: " + (locked.isEmpty() ? "none" : String.join(", ", locked)));
        return cat.size();
    }

    private static int validate(CommandContext<CommandSourceStack> c) {
        UnlockCatalog cat = Unlockables.catalog();
        List<String> problems = new ArrayList<>(cat.problems());
        // quests reload in their own listener: their references are checked here, against the loaded quest catalog
        for (Unlockable u : cat.definitions()) {
            for (String q : quests(u.requires())) {
                ResourceLocation rl = ResourceLocation.tryParse(q);
                if (rl == null || QuestRegistry.catalog().get(rl) == null) problems.add(u.id() + ": requires: quest " + q + " is not loaded (the requirement stays unmet)");
            }
        }
        if (problems.isEmpty()) say(c, "Unlockables: OK (" + cat.size() + ")");
        else problems.forEach(p -> fail(c, "Unlockable problem: " + p));
        return problems.isEmpty() ? 1 : 0;
    }

    private static List<String> quests(List<UnlockRequirement> list) {
        List<String> out = new ArrayList<>();
        for (UnlockRequirement r : list) {
            if (r instanceof UnlockRequirement.Quest q) out.add(q.id());
            else if (r instanceof UnlockRequirement.All a) out.addAll(quests(a.of()));
            else if (r instanceof UnlockRequirement.Any a) out.addAll(quests(a.of()));
        }
        return out;
    }

    private static int check(CommandContext<CommandSourceStack> c, ServerPlayer player, String only) {
        UnlockService.evaluate(player);
        UnlockLedger l = UnlockService.ledger(player);
        String name = player.getGameProfile().getName();
        say(c, "Unlocks of " + name + ": " + l.grants().size() + " granted, " + l.marks().size() + " mark(s)");
        l.grants().forEach((id, g) -> {
            if (only == null || only.equals(id)) say(c, " granted " + id + " (" + g.source() + ", time " + g.time() + ")"
                    + (Unlockables.catalog().get(id) == null ? " [not in catalog]" : ""));
        });
        if (only == null) for (String m : l.marks()) say(c, " mark " + m);
        for (Unlockable u : Unlockables.catalog().definitions()) {
            if (only != null && !only.equals(u.id())) continue;
            say(c, " " + u.id() + ": " + (l.has(u.id()) ? "unlocked" : "locked") + " (" + u.category() + " " + u.target() + ")");
            for (String line : UnlockRules.explain(u, l, UnlockService.facts(player))) say(c, "   " + line);
        }
        return l.grants().size();
    }

    private static int grant(CommandContext<CommandSourceStack> c, ServerPlayer player, String id) {
        if (Unlockables.catalog().get(id) == null) {
            fail(c, "Unknown unlockable: " + id);
            return 0;
        }
        boolean added = UnlockService.grant(player, id, "admin");
        say(c, "Unlock " + id + (added ? " granted to " : " already granted to ") + player.getGameProfile().getName());
        return added ? 1 : 0;
    }

    private static int revoke(CommandContext<CommandSourceStack> c, ServerPlayer player, String id) {
        boolean removed = UnlockService.revoke(player, id);
        say(c, "Unlock " + id + (removed ? " revoked from " : " was not granted to ") + player.getGameProfile().getName());
        return removed ? 1 : 0;
    }

    private static int rules(CommandContext<CommandSourceStack> c, int rounds) {
        UnlockRulesCheck.Result r = UnlockRulesCheck.run(20261216L, rounds);
        r.failures().stream().limit(20).forEach(f -> fail(c, "Unlock rule failed: " + f));
        if (r.ok()) say(c, "Unlock rules: OK (" + r.checks() + " checks)");
        return r.ok() ? 1 : 0;
    }

    private static int stats(CommandContext<CommandSourceStack> c) {
        say(c, "Unlock syncs sent: " + UnlockService.syncCount());
        return 1;
    }

    // ------------------------------------------------------------------ integration probe (dedicated server)

    private static boolean fixturesLoaded() {
        UnlockCatalog cat = Unlockables.catalog();
        return UnlockConfig.devFixtures() && cat.get(FIX_COMBO) != null && cat.get(FIX_TAKEDOWN) != null && cat.get(FIX_RASTEIRA) != null;
    }

    private static int probe(CommandContext<CommandSourceStack> c) {
        if (!fixturesLoaded()) {
            say(c, "Unlock probe: skipped (dev fixtures disabled or unlockable/dev pack missing)");
            return 1;
        }
        MinecraftServer server = c.getSource().getServer();
        ServerPlayer a = FakePlayerFactory.get(server.overworld(), PROBE_A);
        ServerPlayer b = FakePlayerFactory.get(server.overworld(), PROBE_B);
        ServerPlayer respawned = FakePlayerFactory.get(server.overworld(), PROBE_RESPAWNED);
        List<String> problems = new ArrayList<>();
        int[] checks = {0};
        try {
            runProbe(server.overworld(), a, b, respawned, problems, checks);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.error("Unlock probe crashed", e);
            problems.add("crashed: " + e);
        } finally {
            for (ServerPlayer p : List.of(a, b, respawned)) UnlockService.ledger(p).clear();
        }
        problems.forEach(p -> fail(c, "Unlock probe failed: " + p));
        if (problems.isEmpty()) say(c, "Unlock probe: OK (" + checks[0] + " checks)");
        return problems.isEmpty() ? 1 : 0;
    }

    private static void check(boolean ok, String what, List<String> problems, int[] checks) {
        checks[0]++;
        if (!ok) problems.add(what);
    }

    private static void runProbe(ServerLevel level, ServerPlayer a, ServerPlayer b, ServerPlayer respawned, List<String> problems, int[] checks) {
        for (ServerPlayer p : List.of(a, b, respawned)) UnlockService.ledger(p).clear();
        UnlockCatalog cat = Unlockables.catalog();
        FinisherDef combo = Finishers.COMBO, takedown = Finishers.TAKEDOWN, rasteira = Finishers.RASTEIRA;
        ResourceLocation zombie = ResourceLocation.withDefaultNamespace("zombie");

        // 1) no locked content = identical selection (empty catalog gate vs. no gate), players and mobs, many seeds
        UnlockLedger empty = new UnlockLedger();
        Predicate<FinisherDef> emptyGate = def -> UnlockService.finisherAllowed(UnlockCatalog.EMPTY, empty, def);
        boolean same = true;
        for (long seed = 0; seed < 300; seed++) {
            for (FinisherParticipants.Kind kind : List.of(FinisherParticipants.Kind.PLAYER, FinisherParticipants.Kind.MOB)) {
                ResourceLocation type = kind == FinisherParticipants.Kind.MOB ? zombie : null;
                Optional<FinisherDef> before = Finishers.pickFor(Finishers.all(), kind, type, s -> true, e -> true, null, new Random(seed), d -> true);
                Optional<FinisherDef> after = Finishers.pickFor(Finishers.all(), kind, type, s -> true, e -> true, null, new Random(seed), d -> true, emptyGate);
                same &= before.equals(after);
            }
        }
        check(same, "an empty catalog changed the finisher selection", problems, checks);

        // 2) locked finishers are never picked or started for a player without the unlock (server-side)
        check(!UnlockService.finisherAllowed(cat, UnlockService.ledger(a), combo), "combo should be locked for a new player", problems, checks);
        Predicate<FinisherDef> gateA = UnlockService.finisherGate(a);
        boolean neverLocked = true;
        for (long seed = 0; seed < 300; seed++) {
            Optional<FinisherDef> p = Finishers.pickFor(Finishers.all(), FinisherParticipants.Kind.MOB, zombie, s -> true, e -> true,
                    combo.id(), new Random(seed), d -> true, gateA);
            if (p.isPresent() && (p.get() == combo || p.get() == takedown || p.get() == rasteira)) neverLocked = false;
        }
        check(neverLocked, "a locked finisher was picked (preferred or random) without the unlock", problems, checks);
        LivingEntity target = EntityType.ZOMBIE.create(level);
        check(target != null, "could not create a zombie for the start check", problems, checks);
        if (target != null) {
            FinisherTestMechanic.StartResult r = FinisherTestMechanic.check(a, target, combo);
            check(!r.started() && r.message().contains("is locked"), "start of a locked finisher was not refused: " + r.message(), problems, checks);
        }

        // 3) quest reward source: a synthetic quest (not in the data) granting the combo fixture, claimed twice
        long syncs = UnlockService.syncCount();
        QuestDef quest = probeQuest();
        QuestService.grantRewardsForProbe(a, quest);
        QuestService.grantRewardsForProbe(a, quest);
        UnlockLedger la = UnlockService.ledger(a);
        check(la.has(FIX_COMBO) && la.grants().get(FIX_COMBO).source().equals("quest:" + quest.id()), "quest reward did not grant the unlock", problems, checks);
        check(la.has(FIX_RASTEIRA) && la.grants().get(FIX_RASTEIRA).source().equals(UnlockRules.SOURCE_REQUIREMENTS),
                "chained unlock (requires the granted one) was not granted", problems, checks);
        check(la.grants().size() == 2, "repeated quest reward changed the grants: " + la.grants().keySet(), problems, checks);
        check(UnlockService.syncCount() - syncs == 1, "expected exactly 1 sync for the first grant and none for the repeat, got "
                + (UnlockService.syncCount() - syncs), problems, checks);
        check(UnlockService.finisherAllowed(cat, la, combo) && UnlockService.finisherAllowed(cat, la, rasteira), "granted finishers still locked", problems, checks);
        if (target != null) {
            FinisherTestMechanic.StartResult r = FinisherTestMechanic.check(a, target, combo);
            check(!r.message().contains("is locked"), "start still refused as locked after the unlock: " + r.message(), problems, checks);
        }

        // 4) boss path: a credited NORMAL defeat (twice) marks boss_defeat and grants the takedown fixture; FINISHER adds the execution mark
        LivingEntity wither = EntityType.WITHER.create(level);
        check(wither != null, "could not create a wither for the boss event", problems, checks);
        if (wither != null) {
            UnlockService.onBossDefeat(new BossDefeatEvent(wither, BossDefeatEvent.Method.NORMAL, a, null));
            UnlockService.onBossDefeat(new BossDefeatEvent(wither, BossDefeatEvent.Method.NORMAL, a, null));
            check(la.hasMark(UnlockRequirement.bossDefeatMark("minecraft:wither")) && la.marks().size() == 1, "boss defeat mark wrong: " + la.marks(), problems, checks);
            check(la.has(FIX_TAKEDOWN) && la.grants().size() == 3, "boss requirement did not grant exactly once: " + la.grants().keySet(), problems, checks);
            UnlockService.onBossDefeat(new BossDefeatEvent(wither, BossDefeatEvent.Method.FINISHER, a, Finishers.TAKEDOWN_ID));
            check(la.hasMark(UnlockRequirement.bossExecutionMark("minecraft:wither")) && la.marks().size() == 2, "boss execution mark wrong: " + la.marks(), problems, checks);
            UnlockService.onBossDefeat(new BossDefeatEvent(wither, BossDefeatEvent.Method.NORMAL, null, null));
            check(UnlockService.ledger(b).marks().isEmpty(), "a defeat with no credited player marked someone", problems, checks);
        }

        // 5) two players are isolated
        UnlockLedger lb = UnlockService.ledger(b);
        check(lb.grants().isEmpty() && !UnlockService.finisherAllowed(cat, lb, combo), "player B got player A's unlocks", problems, checks);

        // 6) admin source: grant and revoke are idempotent
        check(UnlockService.grant(b, FIX_COMBO, "admin") && !UnlockService.grant(b, FIX_COMBO, "admin"), "admin grant not idempotent", problems, checks);
        check(lb.grants().get(FIX_COMBO).source().equals("admin"), "admin grant source wrong", problems, checks);
        check(UnlockService.revoke(b, FIX_COMBO) && UnlockService.revoke(b, FIX_RASTEIRA) && !UnlockService.revoke(b, FIX_COMBO),
                "admin revoke not idempotent", problems, checks);
        check(!UnlockService.finisherAllowed(cat, lb, combo) && !UnlockService.grant(b, "respectcraft:dev/no_such_unlock", "admin"),
                "revoke or unknown-id grant wrong", problems, checks);

        // 7) save format: codec round trip through NBT
        Tag nbt = UnlockData.CODEC.encodeStart(NbtOps.INSTANCE, la).getOrThrow();
        UnlockLedger decoded = UnlockData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow();
        check(decoded.equals(la), "attachment codec round trip changed the ledger", problems, checks);

        // 8) death: NeoForge copies copyOnDeath attachments on the Clone event (posted as on a real respawn)
        UnlockLedger expected = la.copy();
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(respawned, a, true));
        check(UnlockService.ledger(respawned).equals(expected), "unlocks were not kept across death: " + UnlockService.ledger(respawned).grants().keySet(), problems, checks);

        // 9) sync only on login/respawn/dimension change (and changes), exactly one packet each
        long s0 = UnlockService.syncCount();
        UnlockService.onLogin(new PlayerEvent.PlayerLoggedInEvent(a));
        UnlockService.onRespawn(new PlayerEvent.PlayerRespawnEvent(a, false));
        UnlockService.onChangedDimension(new PlayerEvent.PlayerChangedDimensionEvent(a, Level.OVERWORLD, Level.NETHER));
        check(UnlockService.syncCount() - s0 == 3, "expected 3 syncs (login, respawn, dimension), got " + (UnlockService.syncCount() - s0), problems, checks);
        check(UnlockService.ledger(a).equals(expected), "login/respawn/dimension changed the ledger", problems, checks);

        // 10) the reader refuses broken files with the field path; dev fixtures stay out without the switch
        UnlockCatalog bad = Unlockables.parseForTest(Map.of(
                RespectCraft.id("probe/bad_category"), json("{\"category\":\"mount\",\"target\":\"respectcraft:combo\"}"),
                RespectCraft.id("probe/bad_target"), json("{\"category\":\"finisher\",\"target\":\"respectcraft:nope\"}"),
                RespectCraft.id("probe/bad_req"), json("{\"category\":\"finisher\",\"target\":\"respectcraft:combo\",\"requires\":[{\"type\":\"skill\",\"id\":\"respectcraft:nope\"}]}"),
                RespectCraft.id("probe/bad_type"), json("{\"category\":\"finisher\",\"target\":\"respectcraft:rasteira\",\"requires\":[{\"type\":\"magic\"}]}"),
                RespectCraft.id("probe/dev"), json("{\"category\":\"finisher\",\"target\":\"respectcraft:takedown\",\"dev_only\":true}")), false);
        List<String> p = bad.problems();
        check(bad.size() == 0, "broken probe files loaded: " + bad.definitions(), problems, checks);
        check(has(p, "respectcraft:probe/bad_category: category: unknown category mount"), "unknown category message: " + p, problems, checks);
        check(has(p, "respectcraft:probe/bad_target: target: unknown finisher respectcraft:nope"), "unknown target message: " + p, problems, checks);
        check(has(p, "respectcraft:probe/bad_req: requires[0].id: unknown skill respectcraft:nope"), "unknown skill message: " + p, problems, checks);
        check(has(p, "respectcraft:probe/bad_type: requires[0].type: unknown requirement type 'magic'"), "unknown type message: " + p, problems, checks);
        check(p.size() == 4, "dev_only file should be skipped silently without the switch: " + p, problems, checks);
    }

    private static boolean has(List<String> problems, String prefix) {
        for (String s : problems) if (s.startsWith(prefix)) return true;
        return false;
    }

    private static JsonElement json(String s) { return JsonParser.parseString(s); }

    /** Synthetic quest for the probe; never registered, never in the data. */
    private static QuestDef probeQuest() {
        JsonElement j = json("{\"title\":{\"text\":\"Unlock probe\"},\"description\":{\"text\":\"Unlock probe\"},"
                + "\"objectives\":[{\"id\":\"probe\",\"type\":\"kill\",\"target\":\"minecraft:zombie\"}],"
                + "\"rewards\":[{\"type\":\"unlock\",\"id\":\"" + FIX_COMBO + "\"}]}");
        return QuestDef.FILE_CODEC.parse(JsonOps.INSTANCE, j).getOrThrow().withId(RespectCraft.id("dev/unlock_probe_quest"));
    }

    // ------------------------------------------------------------------ restart persistence (save, restart, verify)

    private static Path saveFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(SAVE_FILE);
    }

    /** Grants the fixtures to a fake player and writes its full entity data (attachments included) to the world folder. */
    private static int probeSave(CommandContext<CommandSourceStack> c) {
        if (!fixturesLoaded()) {
            say(c, "Unlock probe save: skipped (dev fixtures disabled or unlockable/dev pack missing)");
            return 1;
        }
        MinecraftServer server = c.getSource().getServer();
        ServerPlayer p = FakePlayerFactory.get(server.overworld(), PROBE_SAVED);
        UnlockLedger l = UnlockService.ledger(p);
        l.clear();
        UnlockService.grant(p, FIX_COMBO, "admin");
        l.mark(UnlockRequirement.bossDefeatMark("minecraft:wither"));
        UnlockService.evaluate(p);
        CompoundTag tag = p.saveWithoutId(new CompoundTag());
        ListTag expected = new ListTag();
        for (String id : l.grants().keySet()) expected.add(StringTag.valueOf(id));
        for (String m : l.marks()) expected.add(StringTag.valueOf("mark:" + m));
        tag.put(EXPECTED, expected);
        Path file = saveFile(server);
        try {
            Files.createDirectories(file.getParent());
            NbtIo.writeCompressed(tag, file);
        } catch (IOException e) {
            fail(c, "Unlock probe save failed: " + e);
            return 0;
        } finally {
            l.clear();
        }
        say(c, "Unlock probe save: wrote " + expected.size() + " entries for " + PROBE_SAVED.getName());
        return 1;
    }

    /** After a restart: loads the saved fake player data into a fresh fake player and compares the unlocks. */
    private static int probeVerify(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        Path file = saveFile(server);
        if (!Files.exists(file)) {
            say(c, "Unlock probe verify: skipped (no saved probe data)");
            return 1;
        }
        ServerPlayer p = FakePlayerFactory.get(server.overworld(), PROBE_SAVED);
        try {
            CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            List<String> expected = new ArrayList<>();
            ListTag list = tag.getList(EXPECTED, Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) expected.add(list.getString(i));
            tag.remove(EXPECTED);
            UnlockService.ledger(p).clear();
            p.load(tag);
            UnlockLedger l = UnlockService.ledger(p);
            List<String> actual = new ArrayList<>(l.grants().keySet());
            for (String m : l.marks()) actual.add("mark:" + m);
            if (expected.isEmpty() || !expected.equals(actual)) {
                fail(c, "Unlock probe verify failed: expected " + expected + " after restart, got " + actual);
                return 0;
            }
            say(c, "Unlock probe verify: OK (" + actual.size() + " entries kept across restart)");
            return 1;
        } catch (IOException | RuntimeException e) {
            RespectCraft.LOGGER.error("Unlock probe verify crashed", e);
            fail(c, "Unlock probe verify failed: " + e);
            return 0;
        } finally {
            UnlockService.ledger(p).clear();
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                // the smoke world is thrown away anyway
            }
        }
    }
}
