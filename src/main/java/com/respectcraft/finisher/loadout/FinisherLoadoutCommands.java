package com.respectcraft.finisher.loadout;

import com.google.gson.JsonElement;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.serialization.JsonOps;
import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.FinisherDef;
import com.respectcraft.finisher.FinisherSelection;
import com.respectcraft.finisher.FinisherTargeting;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.network.FinisherLoadoutNetworking;
import com.respectcraft.registry.ModAttachments;
import com.respectcraft.testgame.FinisherTestMechanic;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * {@code /respectcraft loadout} (roadmap item 4, Finisher Selection &amp; Loadout). Without permission: the player's own
 * loadout (show, mode, preset entry, clear, answer an open Manual offer — the chat way to the same server checks as the
 * carousel). With permission 2: {@code show <player>} and {@code probe} (fake players on the dedicated server, used by
 * the smoke test).
 */
public final class FinisherLoadoutCommands {
    private FinisherLoadoutCommands() {}

    private static final GameProfile PROBE_A = new GameProfile(UUID.fromString("5e7e0419-0004-4004-8004-00000000a004"), "[LoadoutProbeA]");
    private static final GameProfile PROBE_B = new GameProfile(UUID.fromString("5e7e0419-0004-4004-8004-00000000b004"), "[LoadoutProbeB]");

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("loadout")
                .executes(c -> show(c, c.getSource().getPlayerOrException()))
                .then(Commands.literal("mode").then(Commands.argument("mode", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(FinisherLoadout.Mode.values()).map(FinisherLoadout.Mode::id), b))
                        .executes(FinisherLoadoutCommands::mode)))
                .then(Commands.literal("preset").then(Commands.argument("id", ResourceLocationArgument.id())
                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                Finishers.all().stream().filter(FinisherSelection::pvpLoadoutAllowed).map(FinisherDef::id), b))
                        .executes(FinisherLoadoutCommands::toggle)))
                .then(Commands.literal("clear").executes(c -> {
                    FinisherLoadoutService.clearPreset(c.getSource().getPlayerOrException());
                    return show(c, c.getSource().getPlayerOrException());
                }))
                .then(Commands.literal("choose").then(Commands.argument("id", StringArgumentType.greedyString())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(choices(c.getSource()), b))
                        .executes(FinisherLoadoutCommands::choose)))
                .then(Commands.literal("show").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> show(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("probe").requires(s -> s.hasPermission(2)).executes(FinisherLoadoutCommands::probe));
    }

    private static void say(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
    }

    private static int show(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        FinisherLoadout l = FinisherLoadoutService.get(player);
        StringBuilder sb = new StringBuilder("Finisher loadout of ").append(player.getGameProfile().getName())
                .append(": mode ").append(l.mode().id()).append(", preset ").append(l.preset().isEmpty() ? "(empty)" : l.preset());
        for (FinisherLoadoutNetworking.Entry e : FinisherLoadoutService.entries(player)) {
            sb.append("\n ").append(l.inPreset(e.id()) ? "[x] " : "[ ] ").append(e.id()).append(" - ").append(switch (e.status()) {
                case FinisherLoadoutNetworking.STATUS_LOCKED -> "locked";
                case FinisherLoadoutNetworking.STATUS_NEEDS_SKILL -> "needs its skill";
                case FinisherLoadoutNetworking.STATUS_NEEDS_ELEMENT -> "needs its Element";
                default -> "available";
            });
        }
        for (String id : l.preset()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null || Finishers.get(rl) == null) sb.append("\n [x] ").append(id).append(" - not in the catalog (ignored)");
        }
        say(c, sb.toString());
        return 1;
    }

    private static int mode(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        String raw = StringArgumentType.getString(c, "mode");
        FinisherLoadout.Mode mode = FinisherLoadout.Mode.byId(raw);
        if (!mode.id().equals(raw)) {
            c.getSource().sendFailure(Component.literal("Unknown mode " + raw + " (random, preset, manual)."));
            return 0;
        }
        FinisherLoadoutService.setMode(player, mode);
        return show(c, player);
    }

    private static int toggle(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        String id = ResourceLocationArgument.getId(c, "id").toString();
        FinisherLoadoutRules.Refusal refusal = FinisherLoadoutService.toggle(player, id);
        if (refusal != FinisherLoadoutRules.Refusal.NONE) {
            c.getSource().sendFailure(Component.translatable(FinisherLoadoutService.refusalKey(refusal)));
            return 0;
        }
        return show(c, player);
    }

    private static List<String> choices(CommandSourceStack source) {
        List<String> out = new ArrayList<>(List.of("cancel"));
        if (source.getEntity() instanceof ServerPlayer p) out.addAll(FinisherLoadoutService.openOffer(p));
        return out;
    }

    private static int choose(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "id").trim();
        if (FinisherLoadoutService.openOffer(player).isEmpty()) {
            c.getSource().sendFailure(Component.literal("There is no finisher choice open."));
            return 0;
        }
        FinisherLoadoutService.choice(player, new FinisherLoadoutNetworking.Choice(FinisherLoadoutService.offerToken(player),
                "cancel".equals(id) ? "" : id));
        return 1;
    }

    // ------------------------------------------------------------------ probe (dedicated server, fake players)

    private static int probe(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        ServerPlayer a = FakePlayerFactory.get(server.overworld(), PROBE_A);
        ServerPlayer b = FakePlayerFactory.get(server.overworld(), PROBE_B);
        List<String> problems = new ArrayList<>();
        int[] checks = {0};
        try {
            runProbe(a, b, problems, checks);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.error("Finisher loadout probe crashed", e);
            problems.add("crashed: " + e);
        } finally {
            for (ServerPlayer p : List.of(a, b)) {
                p.setData(ModAttachments.FINISHER_LOADOUT, FinisherLoadout.DEFAULT);
                p.getData(ModAttachments.FINISHER_CHOICE).victim = null;
            }
            FinisherTestMechanic.deny(b);
            for (ServerPlayer p : List.of(a, b)) com.respectcraft.unlock.UnlockService.ledger(p).clear();
        }
        problems.forEach(p -> c.getSource().sendFailure(Component.literal("Finisher loadout probe failed: " + p)));
        if (problems.isEmpty()) say(c, "Finisher loadout probe: OK (" + checks[0] + " checks)");
        return problems.isEmpty() ? 1 : 0;
    }

    private static void check(boolean ok, String what, List<String> problems, int[] checks) {
        checks[0]++;
        if (!ok) problems.add(what);
    }

    private static void runProbe(ServerPlayer a, ServerPlayer b, List<String> problems, int[] checks) {
        for (ServerPlayer p : List.of(a, b)) {
            p.setData(ModAttachments.FINISHER_LOADOUT, FinisherLoadout.DEFAULT);
            p.setHealth(p.getMaxHealth());
        }
        b.moveTo(a.getX() + 1.5, a.getY(), a.getZ(), 0F, 0F);
        FinisherTestMechanic.deny(b);

        // 1) default and the codec (mode, preset; unknown mode = random; unknown ids kept; duplicates/excess dropped)
        check(FinisherLoadoutService.mode(a) == FinisherLoadout.Mode.RANDOM, "default mode is random", problems, checks);
        FinisherLoadout sample = new FinisherLoadout(FinisherLoadout.Mode.MANUAL, List.of("respectcraft:takedown", "other:gone"));
        JsonElement json = FinisherLoadout.CODEC.encodeStart(JsonOps.INSTANCE, sample).getOrThrow();
        check(sample.equals(FinisherLoadout.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow()), "codec round trip", problems, checks);
        JsonElement odd = com.google.gson.JsonParser.parseString(
                "{\"mode\":\"sideways\",\"preset\":[\"a:a\",\"a:a\",\"b:b\",\"c:c\",\"d:d\",\"e:e\"]}");
        FinisherLoadout read = FinisherLoadout.CODEC.parse(JsonOps.INSTANCE, odd).getOrThrow();
        check(read.mode() == FinisherLoadout.Mode.RANDOM && read.preset().equals(List.of("a:a", "b:b", "c:c", "d:d")),
                "unknown mode reads as random; duplicates and excess dropped", problems, checks);

        // 2) preset editing against the real catalog
        List<FinisherDef> loadoutable = Finishers.all().stream().filter(FinisherSelection::pvpLoadoutAllowed).toList();
        check(!loadoutable.isEmpty(), "the catalog has loadout finishers", problems, checks);
        check(FinisherLoadoutService.toggle(a, "respectcraft:not_a_finisher") == FinisherLoadoutRules.Refusal.UNKNOWN,
                "unknown finisher refused", problems, checks);
        FinisherDef npc = Finishers.all().stream().filter(d -> d.targeting().category() == FinisherTargeting.Category.NPC_EXCLUSIVE)
                .findFirst().orElse(null);
        if (npc != null) check(FinisherLoadoutService.toggle(a, npc.id().toString()) == FinisherLoadoutRules.Refusal.NOT_ALLOWED,
                "NPC-exclusive finisher never enters a loadout", problems, checks);
        for (FinisherDef def : loadoutable) {
            if (FinisherLoadoutService.get(a).preset().size() < FinisherLoadout.MAX_PRESET) FinisherLoadoutService.toggle(a, def.id().toString());
        }
        check(FinisherLoadoutService.get(a).preset().size() == Math.min(loadoutable.size(), FinisherLoadout.MAX_PRESET),
                "preset filled with loadout finishers", problems, checks);
        if (loadoutable.size() > FinisherLoadout.MAX_PRESET) {
            check(FinisherLoadoutService.toggle(a, loadoutable.get(FinisherLoadout.MAX_PRESET).id().toString())
                    == FinisherLoadoutRules.Refusal.FULL, "full preset refuses another entry", problems, checks);
        }
        FinisherLoadoutService.clearPreset(a);
        check(FinisherLoadoutService.get(a).preset().isEmpty(), "clear empties the preset", problems, checks);

        // 3) unlock gate (the smoke runs with the 4.19 dev fixtures, which lock the common finishers): a locked finisher is
        //    shown as locked and is never a candidate; the probe then grants the locks to its own fake attacker only.
        List<FinisherDef> locked = loadoutable.stream().filter(d -> com.respectcraft.unlock.UnlockService.finisherLock(a, d) != null).toList();
        List<FinisherDef> beforeGrant = FinisherLoadoutService.candidates(a, b);
        check(beforeGrant.stream().noneMatch(locked::contains), "locked finishers are never candidates", problems, checks);
        check(FinisherLoadoutService.entries(a).stream().filter(e -> e.status() == FinisherLoadoutNetworking.STATUS_LOCKED).count() == locked.size(),
                "locked finishers are listed as locked", problems, checks);
        for (FinisherDef d : locked) {
            var lock = com.respectcraft.unlock.UnlockService.finisherLock(a, d);
            if (lock != null) com.respectcraft.unlock.UnlockService.grant(a, lock.id(), "loadout_probe");
        }

        // 4) selection against a player victim: candidates are common finishers the start would accept
        List<FinisherDef> candidates = FinisherLoadoutService.candidates(a, b);
        check(candidates.stream().allMatch(FinisherSelection::pvpLoadoutAllowed), "player-victim candidates are loadout finishers", problems, checks);
        check(FinisherLoadoutService.applies(b) && !FinisherLoadoutService.applies(new net.minecraft.world.entity.monster.Zombie(a.serverLevel())),
                "loadout applies to players only", problems, checks);
        if (candidates.isEmpty()) {
            problems.add("no finisher can execute a probe player (rigs/catalog changed?)");
            return;
        }
        FinisherDef wanted = candidates.get(candidates.size() - 1);
        FinisherLoadoutService.setMode(a, FinisherLoadout.Mode.PRESET);
        FinisherLoadoutService.toggle(a, wanted.id().toString());
        boolean always = true;
        for (long seed = 0; seed < 64; seed++) always &= FinisherLoadoutService.pickPreset(a, b, new Random(seed)).orElse(null) == wanted;
        check(always, "preset pick stays inside the preset", problems, checks);
        FinisherLoadoutService.clearPreset(a);
        a.setData(ModAttachments.FINISHER_LOADOUT, FinisherLoadoutService.get(a).withPreset(List.of("other:gone")));
        boolean fallback = true;
        for (long seed = 0; seed < 64; seed++) fallback &= candidates.contains(FinisherLoadoutService.pickPreset(a, b, new Random(seed)).orElse(null));
        check(fallback, "preset without an allowed entry falls back to random among the allowed", problems, checks);

        // 5) Manual: offer, wrong token, id not offered, valid answer bound to the invite, repeated answer, expiry
        a.setData(ModAttachments.FINISHER_LOADOUT, new FinisherLoadout(FinisherLoadout.Mode.MANUAL, List.of(wanted.id().toString())));
        var decision = FinisherLoadoutService.manual(a, b);
        if (candidates.size() == 1) {
            check(decision.kind() == FinisherLoadoutRules.Kind.PICK && decision.pick() == wanted, "single option picks directly", problems, checks);
            return;
        }
        check(decision.kind() == FinisherLoadoutRules.Kind.ASK && decision.options().get(0) == wanted,
                "manual asks with the preset first", problems, checks);
        FinisherLoadoutService.offer(a, b, decision.options());
        List<String> offered = FinisherLoadoutService.openOffer(a);
        check(offered.size() == decision.options().size(), "offer is open", problems, checks);
        int token = FinisherLoadoutService.offerToken(a);
        FinisherLoadoutService.choice(a, new FinisherLoadoutNetworking.Choice(token + 7, wanted.id().toString()));
        check(!FinisherLoadoutService.openOffer(a).isEmpty() && FinisherTestMechanic.pendingInvite(b.getUUID()) == null,
                "wrong token is ignored", problems, checks);
        FinisherLoadoutService.choice(a, new FinisherLoadoutNetworking.Choice(token, "respectcraft:not_offered"));
        check(FinisherLoadoutService.openOffer(a).isEmpty() && FinisherTestMechanic.pendingInvite(b.getUUID()) == null,
                "id not offered closes the offer without an invite", problems, checks);

        b.setHealth(b.getMaxHealth() * 0.1F); // vulnerable, so the answer can turn into an invite
        FinisherLoadoutService.offer(a, b, decision.options());
        FinisherDef second = decision.options().get(1);
        FinisherLoadoutService.choice(a, new FinisherLoadoutNetworking.Choice(FinisherLoadoutService.offerToken(a), second.id().toString()));
        String pending = FinisherTestMechanic.pendingInvite(b.getUUID());
        boolean pvp = b.canHarmPlayer(a);
        check(!pvp || second.id().toString().equals(pending), "valid answer sends the invite bound to the choice (got " + pending + ")",
                problems, checks);
        FinisherLoadoutService.choice(a, new FinisherLoadoutNetworking.Choice(FinisherLoadoutService.offerToken(a), wanted.id().toString()));
        check(!pvp || second.id().toString().equals(FinisherTestMechanic.pendingInvite(b.getUUID())),
                "a repeated answer changes nothing", problems, checks);
        FinisherTestMechanic.deny(b);

        FinisherLoadoutService.offer(a, b, decision.options());
        a.getData(ModAttachments.FINISHER_CHOICE).until = a.serverLevel().getGameTime() - 1;
        check(FinisherLoadoutService.openOffer(a).isEmpty(), "offer expires", problems, checks);
        FinisherLoadoutService.choice(a, new FinisherLoadoutNetworking.Choice(FinisherLoadoutService.offerToken(a), wanted.id().toString()));
        check(FinisherTestMechanic.pendingInvite(b.getUUID()) == null, "expired answer sends no invite", problems, checks);
        b.setHealth(b.getMaxHealth());
    }
}
