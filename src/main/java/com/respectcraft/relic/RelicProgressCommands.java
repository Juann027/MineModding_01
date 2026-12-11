package com.respectcraft.relic;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Ramos de progresso do {@code /respectcraft relic} (Etapa 4.18.1), permissao 2 herdada do no {@code relic}: inspecionar
 * progresso/patente/especializacao/portoes, dar e fixar XP ou nivel, escolher e limpar especializacao (limpar so existe
 * aqui: nao ha economia de troca nesta etapa), calculo camada por camada, snapshot da ultima ativacao, teste de
 * elegibilidade de fonte de XP (sem gravar) e a tabela de limiares de uma definicao. Slots 1..8 (I-III, i-v).
 */
final class RelicProgressCommands {
    private RelicProgressCommands() {}

    private static final SuggestionProvider<CommandSourceStack> SOURCES = (c, b) ->
            SharedSuggestionProvider.suggest(RelicXpSources.all().keySet(), b);

    private static final SuggestionProvider<CommandSourceStack> RELICS = (c, b) ->
            SharedSuggestionProvider.suggestResource(Relics.all().stream().map(RelicDefinition::id), b);

    /** Caminhos da copia no slot (para a sugestao do {@code spec choose}). */
    private static final SuggestionProvider<CommandSourceStack> PATHS = (c, b) -> {
        try {
            RelicInstance r = RelicService.equippedInstance(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "slot") - 1);
            RelicDefinition def = r == null ? null : Relics.get(r.definition());
            if (def != null) def.progression().flatMap(RelicProgressionDef::specializations)
                    .ifPresent(s -> s.paths().forEach(p -> b.suggest(p.id())));
        } catch (CommandSyntaxException | IllegalArgumentException ignored) {
            // sem jogador/slot: sem sugestao
        }
        return b.buildFuture();
    };

    static void attach(LiteralArgumentBuilder<CommandSourceStack> relic) {
        relic.then(Commands.literal("progress").then(slot()
                        .executes(c -> progress(c, self(c)))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> progress(c, EntityArgument.getPlayer(c, "player"))))))
                .then(Commands.literal("level").then(slot().then(Commands.argument("level", IntegerArgumentType.integer(1, RelicProgressionDef.MAX_LEVEL))
                        .executes(RelicProgressCommands::setLevel))))
                .then(Commands.literal("setxp").then(slot().then(Commands.argument("xp", IntegerArgumentType.integer(0, RelicProgressionDef.MAX_TOTAL_XP))
                        .executes(c -> result(c, RelicService.setXp(self(c), slotArg(c), IntegerArgumentType.getInteger(c, "xp")))))))
                .then(Commands.literal("spec").then(slot()
                        .then(Commands.literal("list").executes(RelicProgressCommands::specList))
                        .then(Commands.literal("choose").then(Commands.argument("path", StringArgumentType.word()).suggests(PATHS)
                                .executes(RelicProgressCommands::specChoose)))
                        .then(Commands.literal("reset").executes(RelicProgressCommands::specReset))))
                .then(Commands.literal("calc").then(slot().executes(c -> calc(c, null))
                        .then(Commands.argument("stat", StringArgumentType.word()).executes(c -> calc(c, StringArgumentType.getString(c, "stat"))))))
                .then(Commands.literal("snapshot").then(slot().executes(RelicProgressCommands::snapshot)))
                .then(Commands.literal("xptest").then(slot().then(Commands.argument("source", StringArgumentType.word()).suggests(SOURCES)
                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0, 100000)).executes(RelicProgressCommands::xpTest)))))
                .then(Commands.literal("netstats").executes(c -> netstats(c, null))
                        .then(Commands.literal("reset").executes(c -> { RelicSyncStats.reset(); c.getSource().sendSuccess(() -> Component.literal("Relic sync counters reset."), false); return 1; }))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> netstats(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("thresholds").then(Commands.argument("relic", ResourceLocationArgument.id()).suggests(RELICS)
                        .executes(RelicProgressCommands::thresholds)));
    }

    // ------------------------------------------------------------------ diagnostico de rede (Etapa 4.18.1.1)

    /** Contadores de envio desde o reset e, com jogador, o tamanho real (bytes) do LoadoutSync e do VisualSync dele. */
    private static int netstats(CommandContext<CommandSourceStack> c, ServerPlayer target) {
        double s = RelicSyncStats.seconds();
        long lo = RelicSyncStats.LOADOUT.get(), eq = RelicSyncStats.EQUIPPED.get(), vi = RelicSyncStats.VISUAL.get(), pu = RelicSyncStats.PULSE.get();
        c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "Relic sync in %.1fs: LoadoutSync %d (%.2f/s) · EquippedSync %d (%.2f/s) · VisualSync %d (%.2f/s) · Pulse %d (%.2f/s)",
                s, lo, lo / s, eq, eq / s, vi, vi / s, pu, pu / s)), false);
        if (target != null) {
            var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), target.registryAccess());
            try {
                com.respectcraft.network.RelicNetworking.LoadoutSync.STREAM_CODEC.encode(buf, RelicService.loadoutPayload(target));
                int loadout = buf.writerIndex();
                buf.clear();
                com.respectcraft.network.RelicNetworking.VisualSync.STREAM_CODEC.encode(buf, RelicService.visualOf(target));
                int visual = buf.writerIndex();
                buf.clear();
                com.respectcraft.network.RelicNetworking.EquippedSync.STREAM_CODEC.encode(buf,
                        new com.respectcraft.network.RelicNetworking.EquippedSync(RelicService.loadoutPayload(target).equipped()));
                int equippedBytes = buf.writerIndex();
                RelicLoadout l = RelicService.get(target);
                c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                        "%s: LoadoutSync %d bytes (%d equipped, %d stored, %d pending) · EquippedSync %d bytes · VisualSync %d bytes",
                        target.getGameProfile().getName(), loadout, l.equippedCount(), l.storage.size(), l.pending.size(), equippedBytes, visual)), false);
            } finally {
                buf.release();
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, lo);
    }

    // ------------------------------------------------------------------ utilidades

    private static ArgumentBuilder<CommandSourceStack, ?> slot() {
        return Commands.argument("slot", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS));
    }

    private static ServerPlayer self(CommandContext<CommandSourceStack> c) throws CommandSyntaxException { return c.getSource().getPlayerOrException(); }

    private static int slotArg(CommandContext<CommandSourceStack> c) { return IntegerArgumentType.getInteger(c, "slot") - 1; }

    private static void say(CommandContext<CommandSourceStack> c, String text) { c.getSource().sendSuccess(() -> Component.literal(text), false); }

    private static void say(CommandContext<CommandSourceStack> c, Component text) { c.getSource().sendSuccess(() -> text, false); }

    private static int fail(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendFailure(Component.literal(text));
        return 0;
    }

    private static int result(CommandContext<CommandSourceStack> c, boolean ok) {
        if (ok) say(c, "Relic: OK");
        else c.getSource().sendFailure(Component.literal("Relic: NOT_FOUND"));
        return ok ? 1 : 0;
    }

    private static String num(double v) {
        if (!Double.isFinite(v)) return "-";
        return Math.abs(v - Math.rint(v)) < 1e-9 ? String.valueOf((long) Math.rint(v)) : String.format(Locale.ROOT, "%.3f", v);
    }

    private record Slot(RelicInstance instance, RelicDefinition def) {}

    private static Slot slotOf(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        RelicInstance r = RelicService.equippedInstance(player, slotArg(c));
        RelicDefinition def = r == null ? null : Relics.get(r.definition());
        if (def == null) {
            fail(c, r == null ? "Empty relic slot" : "Unknown relic type " + r.definition());
            return null;
        }
        return new Slot(r, def);
    }

    // ------------------------------------------------------------------ comandos

    private static int progress(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        Slot s = slotOf(c, player);
        if (s == null) return 0;
        RelicProgressionDef p = s.def.progression().orElse(null);
        say(c, s.def.id() + " #" + s.instance.instanceId().toString().substring(0, 8) + " (slot " + (slotArg(c) + 1) + ", "
                + RelicSlotCategory.of(slotArg(c)).name().toLowerCase(Locale.ROOT) + ")");
        if (p == null) {
            say(c, "  no progression block: level 1, XP " + s.instance.xp() + " kept as stored");
            return 1;
        }
        int level = RelicProgression.level(p, s.instance.xp());
        int next = level >= p.maxLevel() ? -1 : RelicProgression.xpToReach(p, level + 1);
        say(c, "  level " + level + "/" + p.maxLevel() + "  XP " + s.instance.xp() + (next < 0 ? " (max)" : " / " + next)
                + "  curve " + p.curve() + " x" + num(p.xpMultiplier()));
        RelicProgression.rank(p, level).ifPresent(r -> say(c, Component.literal("  rank ").append(RelicProgressText.rank(r))));
        RelicProgression.nextRank(p, level).ifPresent(r -> say(c, Component.literal("  next rank ").append(RelicProgressText.rank(r))
                .append(" at level " + r.level())));
        Set<String> specs = RelicProgression.specializations(s.def, s.instance);
        say(c, "  specializations " + (specs.isEmpty() ? "(none)" : String.join(", ", specs))
                + (s.instance.specializations().size() > specs.size() ? "  stored but inactive: " + s.instance.specializations() : ""));
        RelicService.Evaluation eval = RelicService.evaluate(player);
        RelicContext ctx = eval.context(s.instance);
        RelicProgression.closedGate(p, s.instance.xp(), specs, g -> RelicCondition.all(g.conditions(), ctx))
                .ifPresent(g -> say(c, "  gate closed at level " + g.level() + (g.requiresSpecialization() ? " (needs a specialization)" : " (conditions)")));
        int stage = RelicProgression.visualStage(s.def, s.instance);
        say(c, "  visual stage " + (stage < 0 ? "base" : p.visualStages().get(stage).id()));
        RelicUnlock.Progress progress = eval.progress(s.def, s.instance);
        for (RelicAbilityDef a : s.def.abilities()) {
            RelicUnlock.Status st = RelicUnlocks.status(s.def, a, progress);
            say(c, Component.literal("  ability " + a.id() + " [" + a.activation().name().toLowerCase(Locale.ROOT) + "] "
                    + st.name().toLowerCase(Locale.ROOT) + " — ").append(RelicProgressText.requirements(s.def, a)));
        }
        for (Map.Entry<String, RelicProgressionDef.Source> e : p.sources().entrySet()) {
            RelicProgressionDef.Source src = e.getValue();
            say(c, "  source " + e.getKey() + " (" + RelicXpSources.info(e.getKey()).kind().name().toLowerCase(Locale.ROOT) + "): "
                    + num(src.perUnit()) + "/unit, min " + num(src.minAmount()) + ", every " + src.cooldownTicks() + "t, "
                    + src.capPerMinute() + "/min" + (src.capPerHour() > 0 ? ", " + src.capPerHour() + "/h" : "")
                    + (src.perTargetCap() > 0 ? ", " + src.perTargetCap() + "/target" : "")
                    + (src.allowSpawner() ? ", spawner ok" : "") + (src.allowIdle() ? ", idle ok" : ""));
        }
        return 1;
    }

    private static int setLevel(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = self(c);
        Slot s = slotOf(c, player);
        if (s == null) return 0;
        RelicProgressionDef p = s.def.progression().orElse(null);
        if (p == null) return fail(c, "This relic has no progression");
        int level = Math.min(p.maxLevel(), IntegerArgumentType.getInteger(c, "level"));
        return result(c, RelicService.setXp(player, slotArg(c), RelicProgression.xpToReach(p, level)));
    }

    private static int specList(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = self(c);
        Slot s = slotOf(c, player);
        if (s == null) return 0;
        RelicSpecializationDef spec = s.def.progression().flatMap(RelicProgressionDef::specializations).orElse(null);
        if (spec == null) return fail(c, "This relic has no specialization paths");
        List<String> chosen = spec.effective(s.instance.specializations());
        int level = RelicProgression.level(s.def, s.instance);
        say(c, "Specializations from level " + spec.unlockLevel() + " (reset: " + spec.reset() + "), chosen " + chosen);
        for (RelicSpecializationDef.Path path : spec.paths()) {
            RelicSpecializationDef.Check check = spec.check(s.def.progression().get(), chosen, path.id(), level);
            say(c, Component.literal("  " + path.id() + " tier " + path.tier() + " level " + spec.levelOf(path) + " -> " + check.name().toLowerCase(Locale.ROOT)
                    + "  ").append(RelicProgressText.spec(s.def, path.id())));
        }
        return 1;
    }

    private static int specChoose(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = self(c);
        Slot s = slotOf(c, player);
        if (s == null) return 0;
        RelicSpecializationDef.Check check = RelicService.specialize(player, s.instance.instanceId(), StringArgumentType.getString(c, "path"));
        if (!check.ok()) return fail(c, "Specialization: " + check.name());
        say(c, "Specialization: OK");
        return 1;
    }

    private static int specReset(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = self(c);
        Slot s = slotOf(c, player);
        if (s == null) return 0;
        return result(c, RelicService.resetSpecializations(player, s.instance.instanceId()));
    }

    /** Calculo camada por camada, pela MESMA avaliacao do jogo ({@code RelicService.Evaluation}). */
    private static int calc(CommandContext<CommandSourceStack> c, String only) throws CommandSyntaxException {
        ServerPlayer player = self(c);
        Slot s = slotOf(c, player);
        if (s == null) return 0;
        RelicService.Evaluation eval = RelicService.evaluate(player);
        say(c, s.def.id() + " level " + eval.level(s.def, s.instance) + ", attributes " + eval.scalingContext().attributes()
                + ", flags " + eval.scalingContext().flags());
        int shown = 0;
        for (RelicStatDef stat : s.def.stats()) {
            if (only != null && !only.equals(stat.id())) continue;
            RelicMath.Breakdown b = eval.effective(s.def, s.instance, stat);
            RelicScaling.Scaled sc = eval.scaling(s.def, stat);
            RelicProgression.StatProgress pr = RelicProgression.statProgress(s.def, stat, eval.level(s.def, s.instance),
                    RelicProgression.specializations(s.def, s.instance));
            say(c, "  " + stat.id() + ": intrinsic " + num(b.intrinsic())
                    + " | progression " + sign(b.progression()) + " (rel " + num(pr.relative()) + ", add " + num(pr.add()) + ")"
                    + " | scaling " + sign(b.scaling()) + " (rel " + num(sc.relative()) + ", add " + num(sc.add()) + ")"
                    + " | conditional " + sign(b.conditional()) + " | synergy " + sign(b.synergy())
                    + " | = " + num(b.total()) + (b.clamped() ? " (clamped)" : "")
                    + " | next level " + num(eval.nextLevel(s.def, s.instance, stat)));
            shown++;
        }
        return shown == 0 ? fail(c, "No such stat") : shown;
    }

    private static String sign(double v) { return (v >= 0 ? "+" : "") + num(v); }

    private static int snapshot(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = self(c);
        RelicRuntime.ActivationSnapshot snap = RelicService.runtime(player).snapshots.get(slotArg(c));
        if (snap == null) return fail(c, "No activation recorded for this slot since login");
        say(c, "Snapshot of " + snap.ability() + " at tick " + snap.at() + " (now " + player.level().getGameTime() + "), attributes " + snap.attributes());
        snap.stats().forEach((k, v) -> say(c, "  " + k + " = " + num(v)));
        return 1;
    }

    private static int xpTest(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = self(c);
        String source = StringArgumentType.getString(c, "source");
        double amount = DoubleArgumentType.getDouble(c, "amount");
        RelicProgression.Award a = RelicService.previewAward(player, slotArg(c), source, amount, null);
        say(c, "XP test " + source + " x" + num(amount) + " -> " + a.xp() + " XP (" + a.refusal().id() + "), nothing written");
        return a.xp();
    }

    private static int thresholds(CommandContext<CommandSourceStack> c) {
        RelicDefinition def = Relics.get(ResourceLocationArgument.getId(c, "relic"));
        if (def == null) return fail(c, "Unknown relic");
        RelicProgressionDef p = def.progression().orElse(null);
        if (p == null) return fail(c, def.id() + " has no progression block");
        StringBuilder sb = new StringBuilder("XP to reach: ");
        for (int l = 2; l <= p.maxLevel(); l++) {
            if (l > 2) sb.append(", ");
            sb.append(l).append('=').append(RelicProgression.xpToReach(p, l));
        }
        say(c, def.id() + " max level " + p.maxLevel() + ", curve " + p.curve());
        say(c, sb.toString());
        for (RelicProgressionDef.Rank r : p.ranks()) say(c, "  rank " + r.id() + " at level " + r.level());
        for (RelicProgressionDef.Gate g : p.gates()) say(c, "  gate at level " + g.level() + (g.requiresSpecialization() ? " (specialization)" : "")
                + (g.conditions().isEmpty() ? "" : " (" + g.conditions().size() + " conditions)"));
        p.specializations().ifPresent(sp -> sp.paths().forEach(path ->
                say(c, "  path " + path.id() + " tier " + path.tier() + " from level " + sp.levelOf(path))));
        for (RelicVisualStage v : p.visualStages()) say(c, "  visual " + v.id() + " at level " + v.level()
                + v.rank().map(r -> " rank " + r).orElse("") + v.specialization().map(sp -> " path " + sp).orElse(""));
        for (RelicAbilityDef a : def.abilities()) say(c, "  ability " + a.id() + " from level " + RelicUnlocks.minLevel(a)
                + (a.requires().trivial() ? "" : " + requirements"));
        return p.maxLevel();
    }
}
