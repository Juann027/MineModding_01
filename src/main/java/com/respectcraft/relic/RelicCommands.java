package com.respectcraft.relic;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /respectcraft relic} (Etapa 4.14), permissao 2: ferramentas de desenvolvimento das reliquias — gerar copias,
 * inspecionar origem/rolagens/valores efetivos, equipar/desequipar, testar habilidades, XP, variantes cosmeticas e o
 * relatorio de distribuicao com semente fixa. Mensagens em ingles (texto visivel ao jogador).
 */
public final class RelicCommands {
    private RelicCommands() {}

    private static final SuggestionProvider<CommandSourceStack> RELICS = (c, b) ->
            SharedSuggestionProvider.suggestResource(Relics.all().stream().map(RelicDefinition::id), b);

    private static final SuggestionProvider<CommandSourceStack> PACKS = (c, b) ->
            SharedSuggestionProvider.suggestResource(Relics.packs().stream().map(p -> ResourceLocation.parse(p.id())), b);

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        LiteralArgumentBuilder<CommandSourceStack> node = base();
        RelicProgressCommands.attach(node); // Etapa 4.18.1: progresso, especializacao, calculo, snapshot, limiares
        RelicSynergyCommands.attach(node); // Etapa 4.18.4: sinergias e recompensas por dados
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> base() {
        return Commands.literal("relic").requires(s -> s.hasPermission(2))
                .then(Commands.literal("list").executes(RelicCommands::list))
                .then(Commands.literal("validate").executes(RelicCommands::validate))
                .then(Commands.literal("give").then(Commands.argument("relic", ResourceLocationArgument.id()).suggests(RELICS)
                        .executes(c -> give(c, 1, c.getSource().getPlayerOrException(), true))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                .executes(c -> give(c, IntegerArgumentType.getInteger(c, "count"), c.getSource().getPlayerOrException(), true))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(c -> give(c, IntegerArgumentType.getInteger(c, "count"), EntityArgument.getPlayer(c, "player"), true))))))
                .then(Commands.literal("item").then(Commands.argument("relic", ResourceLocationArgument.id()).suggests(RELICS)
                        .executes(c -> give(c, 1, c.getSource().getPlayerOrException(), false))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> give(c, 1, EntityArgument.getPlayer(c, "player"), false)))))
                .then(Commands.literal("storage").executes(c -> storage(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> storage(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("inspect")
                        .then(Commands.literal("held").executes(c -> inspectHeld(c, c.getSource().getPlayerOrException())))
                        .then(Commands.literal("slot").then(Commands.argument("slot", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                                .executes(c -> inspectSlot(c, c.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player()).executes(c -> inspectSlot(c, EntityArgument.getPlayer(c, "player"))))))
                        .then(Commands.literal("stored").then(Commands.argument("index", IntegerArgumentType.integer(1))
                                .executes(c -> inspectStored(c, c.getSource().getPlayerOrException())))))
                // Etapa 4.18.0: acervo exclusivo (sem deposit/withdraw); mover entre slots, visibilidade e conflito
                .then(Commands.literal("move").then(Commands.argument("from", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                        .then(Commands.argument("to", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                                .executes(c -> result(c, RelicService.move(c.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(c, "from") - 1, IntegerArgumentType.getInteger(c, "to") - 1))))))
                .then(Commands.literal("visibility")
                        .then(Commands.literal("all").executes(c -> result(c, RelicService.toggleVisibility(c.getSource().getPlayerOrException(), RelicVisibility.HIDE_ALL))))
                        .then(Commands.literal("primary").executes(c -> result(c, RelicService.toggleVisibility(c.getSource().getPlayerOrException(), RelicVisibility.HIDE_PRIMARY))))
                        .then(Commands.literal("secondary").executes(c -> result(c, RelicService.toggleVisibility(c.getSource().getPlayerOrException(), RelicVisibility.HIDE_SECONDARY))))
                        .then(Commands.literal("slot").then(Commands.argument("slot", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                                .executes(c -> result(c, RelicService.toggleVisual(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "slot") - 1))))))
                .then(Commands.literal("conflict")
                        .then(Commands.literal("per_relic").executes(c -> result(c, RelicService.setConflict(c.getSource().getPlayerOrException(), RelicVisibility.ConflictMode.PER_RELIC))))
                        .then(Commands.literal("shift").executes(c -> result(c, RelicService.setConflict(c.getSource().getPlayerOrException(), RelicVisibility.ConflictMode.SHIFT))))
                        .then(Commands.literal("hide").executes(c -> result(c, RelicService.setConflict(c.getSource().getPlayerOrException(), RelicVisibility.ConflictMode.HIDE))))
                        .then(Commands.literal("fallback").executes(c -> result(c, RelicService.setConflict(c.getSource().getPlayerOrException(), RelicVisibility.ConflictMode.FALLBACK)))))
                .then(Commands.literal("migrate").executes(c -> migrate(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> migrate(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("loadout").executes(c -> loadout(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> loadout(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("equip").then(Commands.argument("index", IntegerArgumentType.integer(1))
                        .executes(c -> equip(c, -1))
                        .then(Commands.argument("slot", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                                .executes(c -> equip(c, IntegerArgumentType.getInteger(c, "slot") - 1)))))
                .then(Commands.literal("unequip").then(Commands.argument("slot", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                        .executes(c -> result(c, RelicService.unequip(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "slot") - 1)))))
                .then(Commands.literal("activate").then(Commands.argument("slot", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                        .executes(c -> result(c, RelicService.activate(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "slot") - 1, false)))
                        .then(Commands.argument("alternate", BoolArgumentType.bool())
                                .executes(c -> result(c, RelicService.activate(c.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(c, "slot") - 1, BoolArgumentType.getBool(c, "alternate")))))))
                .then(Commands.literal("xp").then(Commands.argument("slot", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 100000)).executes(RelicCommands::xp))))
                .then(Commands.literal("report").then(Commands.argument("relic", ResourceLocationArgument.id()).suggests(RELICS)
                        .then(Commands.argument("samples", IntegerArgumentType.integer(1, 200000))
                                .executes(c -> report(c, 1234L))
                                .then(Commands.argument("seed", LongArgumentType.longArg()).executes(c -> report(c, LongArgumentType.getLong(c, "seed")))))))
                // Etapa 4.17: pacotes, demonstracao, populacao, combos e validacao de assets
                .then(Commands.literal("packs").executes(RelicCommands::packs))
                .then(Commands.literal("givepack").then(Commands.argument("pack", ResourceLocationArgument.id()).suggests(PACKS)
                        .executes(c -> givePack(c, 1, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("copies", IntegerArgumentType.integer(1, 8))
                                .executes(c -> givePack(c, IntegerArgumentType.getInteger(c, "copies"), c.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(c -> givePack(c, IntegerArgumentType.getInteger(c, "copies"), EntityArgument.getPlayer(c, "player")))))))
                .then(Commands.literal("giveall").executes(c -> giveAll(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> giveAll(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("populate").then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                        .executes(c -> populate(c, c.getSource().getPlayerOrException(), 4242L))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(c -> populate(c, c.getSource().getPlayerOrException(), LongArgumentType.getLong(c, "seed"))))))
                .then(Commands.literal("demo").executes(c -> demo(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> demo(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("combo").then(Commands.argument("index", IntegerArgumentType.integer(1, 32))
                        .executes(c -> combo(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> combo(c, EntityArgument.getPlayer(c, "player"))))))
                .then(Commands.literal("look").then(Commands.argument("slot", IntegerArgumentType.integer(1, RelicRules.EQUIP_SLOTS))
                        .executes(c -> look(c, c.getSource().getPlayerOrException()))))
                .then(Commands.literal("assets").executes(RelicCommands::assets))
                .then(Commands.literal("clear").then(Commands.literal("confirm")
                        .executes(c -> clear(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> clear(c, EntityArgument.getPlayer(c, "player"))))))
                .then(Commands.literal("variants").then(Commands.argument("relic", ResourceLocationArgument.id()).suggests(RELICS)
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 16))
                                .executes(c -> variants(c, 77L))
                                .then(Commands.argument("seed", LongArgumentType.longArg()).executes(c -> variants(c, LongArgumentType.getLong(c, "seed")))))));
    }

    private static void say(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
    }

    private static RelicDefinition def(CommandContext<CommandSourceStack> c) {
        ResourceLocation id = ResourceLocationArgument.getId(c, "relic");
        RelicDefinition def = Relics.get(id);
        if (def == null) c.getSource().sendFailure(Component.literal("Unknown relic: " + id));
        return def;
    }

    private static int result(CommandContext<CommandSourceStack> c, RelicRules.Result result) {
        if (result.ok()) say(c, "Relic: OK");
        else c.getSource().sendFailure(Component.literal("Relic: " + result.name()));
        return result.ok() ? 1 : 0;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        List<String> ids = Relics.all().stream().map(d -> d.id() + " [" + d.rarity().id() + ", " + d.classification() + "]").toList();
        say(c, "Relics (" + ids.size() + "): " + String.join(", ", ids));
        return ids.size();
    }

    private static int validate(CommandContext<CommandSourceStack> c) {
        List<String> problems = new ArrayList<>(Relics.problems());
        for (RelicDefinition d : Relics.all()) {
            for (RelicAbilityDef a : d.abilities()) {
                if (com.respectcraft.relic.ability.RelicAbilityTypes.get(a.type()) == null) problems.add(d.id() + ": ability " + a.id() + " has unknown type " + a.type());
            }
        }
        if (problems.isEmpty()) say(c, "Relic definitions: OK (" + Relics.all().size() + ")");
        else problems.forEach(p -> c.getSource().sendFailure(Component.literal("Relic problem: " + p)));
        return problems.isEmpty() ? 1 : 0;
    }

    private static int give(CommandContext<CommandSourceStack> c, int count, ServerPlayer player, boolean toStorage) {
        RelicDefinition def = def(c);
        if (def == null) return 0;
        if (toStorage) {
            int stored = RelicService.giveNew(player, def, count, "command");
            say(c, "Generated " + count + "× " + def.id() + " for " + player.getGameProfile().getName() + " (" + stored + " in relic storage)");
        } else {
            ItemStack stack = RelicAcquisition.create(player.serverLevel(), def, "command", player);
            RelicInstance r = RelicItems.instance(stack);
            if (!player.getInventory().add(stack)) player.drop(stack, false);
            say(c, "Generated " + def.id() + " #" + r.shortId() + " as an inventory item for " + player.getGameProfile().getName()
                    + " (Stage 4.18.0: the exclusive vault absorbs it on the next tick; tests the 4.17 migration)");
        }
        return count;
    }

    private static int storage(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        RelicLoadout l = RelicService.get(player);
        say(c, "Relic storage of " + player.getGameProfile().getName() + ": " + l.storage.size() + "/" + RelicService.capacity()
                + ", equipped " + l.equippedCount() + "/" + RelicRules.EQUIP_SLOTS + ", pending " + l.pending.size());
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicInstance r = RelicItems.instance(l.equipped[k]);
            if (r != null) say(c, " [slot " + (k + 1) + " " + RelicSlotCategory.of(k).id() + " " + RelicSlotCategory.label(k) + "] " + line(r));
        }
        for (int k = 0; k < l.pending.size(); k++) {
            RelicInstance r = RelicItems.instance(l.pending.get(k));
            if (r != null) say(c, " [pending " + (k + 1) + "] " + line(r));
        }
        for (int k = 0; k < l.storage.size(); k++) {
            RelicInstance r = RelicItems.instance(l.storage.get(k));
            if (r != null) say(c, " " + (k + 1) + ". " + line(r));
        }
        return l.storage.size();
    }

    private static String line(RelicInstance r) {
        RelicDefinition def = Relics.get(r.definition());
        String quality = def == null ? "?" : RelicQuality.percent(RelicQuality.aggregate(def, r.rolls())) + "%";
        String kind = def == null ? "" : " " + def.kind().id() + (def.equippable() ? "" : " (not equippable)");
        return r.definition() + " #" + r.shortId() + kind + " quality " + quality + " origin #" + r.origin();
    }

    private static int inspectHeld(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        RelicInstance r = RelicItems.instance(player.getMainHandItem());
        if (r == null) {
            c.getSource().sendFailure(Component.literal("Hold a generated relic"));
            return 0;
        }
        return inspect(c, player, r);
    }

    private static int inspectSlot(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        RelicInstance r = RelicService.equippedInstance(player, IntegerArgumentType.getInteger(c, "slot") - 1);
        if (r == null) {
            c.getSource().sendFailure(Component.literal("Empty relic slot"));
            return 0;
        }
        return inspect(c, player, r);
    }

    private static int inspectStored(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        RelicLoadout l = RelicService.get(player);
        int index = IntegerArgumentType.getInteger(c, "index") - 1;
        RelicInstance r = index < l.storage.size() ? RelicItems.instance(l.storage.get(index)) : null;
        if (r == null) {
            c.getSource().sendFailure(Component.literal("No stored relic #" + (index + 1)));
            return 0;
        }
        return inspect(c, player, r);
    }

    private static int inspect(CommandContext<CommandSourceStack> c, ServerPlayer player, RelicInstance r) {
        RelicDefinition def = Relics.get(r.definition());
        say(c, "Relic " + r.definition() + " instance " + r.instanceId() + " (definition v" + r.defVersion() + ")");
        say(c, " origin reality #" + r.origin() + " (" + r.origin().length() + " digits), seed " + r.seed() + ", cosmetic seed " + r.cosmeticSeed());
        say(c, " acquired: " + r.acquired().source() + " at tick " + r.acquired().gameTime() + " by " + r.acquired().finder() + ", xp " + r.xp());
        if (def == null) {
            say(c, " (definition unknown in this version: relic kept intact)");
            return 1;
        }
        double q = RelicQuality.aggregate(def, r.rolls());
        int level = RelicProgression.level(def, r);
        say(c, " rarity " + def.rarity().id() + ", quality " + RelicQuality.percent(q) + "% (" + RelicQuality.band(def.qualityBands(), q).id()
                + "), level " + level);
        RelicService.Evaluation eval = RelicService.evaluate(player);
        for (RelicStatDef s : def.stats()) {
            RelicInstance.Roll roll = r.rolls().get(s.id());
            RelicMath.Breakdown b = eval.effective(def, r, s);
            say(c, String.format(Locale.ROOT, "  %s: rolled %s (q %.2f, %s) -> effective %s [prog %+.3f, attr %+.3f, cond %+.3f, syn %+.3f%s]",
                    s.id(), roll == null ? "?" : RelicItem.format(s, roll.value()), roll == null ? 0 : roll.q(),
                    s.direction() == RelicStatDef.Direction.HIGHER_BETTER ? "higher better" : "lower better", RelicItem.format(s, b.total()),
                    b.progression(), b.scaling(), b.conditional(), b.synergy(), b.clamped() ? ", clamped" : ""));
        }
        RelicCosmeticDef.Look look = def.cosmetic().resolve(r.cosmeticSeed(), q);
        say(c, String.format(Locale.ROOT, " cosmetic: gem #%06X secondary #%06X hue %+.1f° variant '%s'", look.gem() & 0xFFFFFF,
                look.secondary() & 0xFFFFFF, look.hueShift(), look.variant()));
        for (Map.Entry<String, Double> e : r.state().entrySet()) say(c, "  state " + e.getKey() + " = " + e.getValue());
        return 1;
    }

    /** Roda de novo a migracao do login (idempotente): ids unicos, categorias e varredura do inventario. */
    private static int migrate(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        RelicService.Migration m = RelicService.migrateLoadout(player);
        RelicService.changed(player, true);
        say(c, "Relic migration of " + player.getGameProfile().getName() + ": " + m);
        return 1;
    }

    /** Estado dos oito encaixes, visibilidade e conflito (teste de multiplayer/visual). */
    private static int loadout(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        RelicLoadout l = RelicService.get(player);
        say(c, "Relic loadout of " + player.getGameProfile().getName() + " (format " + RelicLoadout.FORMAT + "): visibility "
                + ((l.visibility & RelicVisibility.HIDE_ALL) != 0 ? "all hidden" : ((l.visibility & RelicVisibility.HIDE_PRIMARY) != 0 ? "primary hidden " : "")
                + ((l.visibility & RelicVisibility.HIDE_SECONDARY) != 0 ? "secondary hidden" : "")) + ", conflict " + l.conflict.name().toLowerCase(Locale.ROOT)
                + ", pending " + l.pending.size());
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicInstance r = RelicItems.instance(l.equipped[k]);
            say(c, " " + RelicSlotCategory.of(k).id() + " " + RelicSlotCategory.label(k) + (l.drawn(k) ? "" : " (hidden)") + ": "
                    + (r == null ? "-" : line(r)));
        }
        return l.equippedCount();
    }

    private static int equip(CommandContext<CommandSourceStack> c, int slot) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        RelicLoadout l = RelicService.get(player);
        int index = IntegerArgumentType.getInteger(c, "index") - 1;
        RelicInstance r = index < l.storage.size() ? RelicItems.instance(l.storage.get(index)) : null;
        return result(c, r == null ? RelicRules.Result.NOT_FOUND : RelicService.equip(player, r.instanceId(), slot));
    }

    private static int xp(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        boolean ok = RelicService.addXp(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "slot") - 1,
                IntegerArgumentType.getInteger(c, "amount"));
        return result(c, ok ? RelicRules.Result.OK : RelicRules.Result.NOT_FOUND);
    }

    /** Relatorio de distribuicao deterministico (mesma semente = mesmo relatorio). */
    private static int report(CommandContext<CommandSourceStack> c, long seed) {
        RelicDefinition def = def(c);
        if (def == null) return 0;
        int samples = IntegerArgumentType.getInteger(c, "samples");
        for (String line : report(def, samples, seed)) say(c, line);
        return samples;
    }

    /** Linhas do relatorio (tambem usado pelo SelfTest). */
    public static List<String> report(RelicDefinition def, int samples, long seed) {
        SplittableRandom source = new SplittableRandom(seed);
        int n = def.stats().size();
        double[][] values = new double[n][samples];
        int[] bands = new int[def.qualityBands().size()];
        boolean inBounds = true;
        for (int k = 0; k < samples; k++) {
            Map<String, RelicInstance.Roll> rolls = RelicRng.rollAll(def, source.nextLong());
            for (int s = 0; s < n; s++) {
                RelicStatDef stat = def.stats().get(s);
                double v = rolls.get(stat.id()).value();
                values[s][k] = v;
                if (v < stat.min() - 1e-9 || v > stat.max() + 1e-9) inBounds = false;
            }
            RelicQuality.Band band = RelicQuality.band(def.qualityBands(), RelicQuality.aggregate(def, rolls));
            bands[def.qualityBands().indexOf(band)]++;
        }
        List<String> out = new ArrayList<>();
        out.add("Relic RNG report " + def.id() + ": " + samples + " samples, seed " + seed + ", all rolls within bounds: " + (inBounds ? "yes" : "NO"));
        for (int s = 0; s < n; s++) {
            RelicStatDef stat = def.stats().get(s);
            double[] v = values[s];
            Arrays.sort(v);
            double mean = Arrays.stream(v).average().orElse(0);
            out.add(String.format(Locale.ROOT, " %s [%s..%s, %s]: min %s p10 %s median %s p90 %s max %s mean %.3f", stat.id(),
                    RelicItem.format(stat, stat.min()), RelicItem.format(stat, stat.max()),
                    stat.direction() == RelicStatDef.Direction.HIGHER_BETTER ? "higher better" : "lower better",
                    RelicItem.format(stat, v[0]), RelicItem.format(stat, v[(int) (samples * 0.1)]), RelicItem.format(stat, v[samples / 2]),
                    RelicItem.format(stat, v[Math.min(samples - 1, (int) (samples * 0.9))]), RelicItem.format(stat, v[samples - 1]), mean));
        }
        StringBuilder sb = new StringBuilder(" quality bands:");
        for (int b = 0; b < bands.length; b++) {
            sb.append(String.format(Locale.ROOT, " %s %.2f%%", def.qualityBands().get(b).id(), 100.0 * bands[b] / samples));
        }
        out.add(sb.toString());
        return out;
    }

    private static int variants(CommandContext<CommandSourceStack> c, long seed) {
        RelicDefinition def = def(c);
        if (def == null) return 0;
        int count = IntegerArgumentType.getInteger(c, "count");
        SplittableRandom source = new SplittableRandom(seed);
        for (int k = 0; k < count; k++) {
            long cs = source.nextLong();
            RelicCosmeticDef.Look look = def.cosmetic().resolve(cs, 0.5);
            say(c, String.format(Locale.ROOT, " cosmetic seed %d: gem #%06X secondary #%06X hue %+.1f° sat ×%.2f bright ×%.2f particles ×%.2f variant '%s'",
                    cs, look.gem() & 0xFFFFFF, look.secondary() & 0xFFFFFF, look.hueShift(), look.saturation(), look.brightness(),
                    look.particleScale(), look.variant()));
        }
        return count;
    }

    // ------------------------------------------------------------------------------------------------ Etapa 4.17

    private static int packs(CommandContext<CommandSourceStack> c) {
        say(c, "Relic packs (" + Relics.packs().size() + "):");
        for (Relics.Pack p : Relics.packs()) {
            say(c, " " + p.id() + " — " + p.name() + ": " + (p.enabled() ? "enabled, " + Relics.inPack(p.id()).size() + "/" + p.relics().size() + " loaded"
                    : "DISABLED (respectcraft-relics-startup.toml), " + p.relics().size() + " relics left out"));
        }
        long core = Relics.all().stream().filter(d -> d.design().pack().isEmpty()).count();
        say(c, " (core/dev definitions outside packs: " + core + ")");
        return Relics.packs().size();
    }

    private static int givePack(CommandContext<CommandSourceStack> c, int copies, ServerPlayer player) {
        String pack = ResourceLocationArgument.getId(c, "pack").toString();
        List<RelicDefinition> defs = Relics.inPack(pack);
        if (defs.isEmpty()) {
            c.getSource().sendFailure(Component.literal("Pack " + pack + " is unknown, disabled or empty"));
            return 0;
        }
        int stored = 0;
        for (RelicDefinition d : defs) stored += RelicService.giveNew(player, d, copies, "command");
        int total = defs.size() * copies;
        say(c, "Generated " + total + " relics from " + pack + " for " + player.getGameProfile().getName() + " (" + stored
                + " in storage, the rest in the inventory)");
        return total;
    }

    private static int giveAll(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        int n = 0, stored = 0;
        for (RelicDefinition d : List.copyOf(Relics.all())) {
            stored += RelicService.giveNew(player, d, 1, "command");
            n++;
        }
        say(c, "Generated one copy of each of the " + n + " relic types (" + stored + " in storage)");
        return n;
    }

    /** Copias aleatorias de tipos aleatorios (semente fixa: o mesmo comando escolhe os mesmos tipos; rolagens sempre novas). */
    private static int populate(CommandContext<CommandSourceStack> c, ServerPlayer player, long seed) {
        int count = IntegerArgumentType.getInteger(c, "count");
        List<RelicDefinition> defs = List.copyOf(Relics.all());
        if (defs.isEmpty()) return 0;
        SplittableRandom r = new SplittableRandom(seed);
        Map<String, Integer> picked = new java.util.TreeMap<>();
        for (int k = 0; k < count; k++) {
            RelicDefinition d = defs.get(r.nextInt(defs.size()));
            RelicService.giveNew(player, d, 1, "command");
            picked.merge(d.id().getPath(), 1, Integer::sum);
        }
        say(c, "Generated " + count + " random relics: " + picked);
        return count;
    }

    /** Uma copia de cada tipo + duplicatas de tres tipos (comparacao) + o primeiro combo equipado. */
    private static int demo(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        List<RelicDefinition> defs = List.copyOf(Relics.all());
        int n = 0;
        for (RelicDefinition d : defs) n += RelicService.giveNew(player, d, 1, "command") > 0 ? 1 : 0;
        List<RelicDefinition> working = defs.stream().filter(d -> d.design().implemented() && !d.design().pack().isEmpty()).toList();
        List<RelicDefinition> dupes = (working.isEmpty() ? defs : working).stream().limit(3).toList();
        for (RelicDefinition d : dupes) RelicService.giveNew(player, d, 2, "command");
        say(c, "Relic demo: " + n + " types stored, plus two extra copies of " + dupes.stream().map(d -> d.id().getPath()).toList()
                + " for comparison. Open the K menu (Relics).");
        return n;
    }

    /**
     * Combo de tres reliquias com mecanica real: o grupo {@code index} (1, 2, ...) das definicoes implementadas, na ordem
     * do catalogo. Nenhum id e nomeado aqui: um pacote novo entra sozinho.
     */
    private static int combo(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        int index = IntegerArgumentType.getInteger(c, "index") - 1;
        List<RelicDefinition> working = Relics.all().stream().filter(d -> d.design().implemented()).toList();
        working = working.stream().filter(RelicDefinition::equippable).toList();
        if (working.size() < RelicRules.EQUIP_SLOTS) {
            c.getSource().sendFailure(Component.literal("Not enough implemented relics for a combo"));
            return 0;
        }
        for (int s = 0; s < RelicRules.EQUIP_SLOTS; s++) RelicService.unequip(player, s);
        List<String> names = new ArrayList<>();
        // Etapa 4.18.0: oito encaixes; cada slot recebe a proxima definicao que a categoria dele aceita
        int cursor = index * RelicRules.EQUIP_SLOTS;
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicSlotCategory cat = RelicSlotCategory.of(k);
            RelicDefinition d = null;
            for (int tries = 0; tries < working.size() && d == null; tries++) {
                RelicDefinition cand = working.get(cursor++ % working.size());
                if (cand.allows(cat)) d = cand;
            }
            if (d == null) continue;
            RelicLoadout l = RelicService.get(player);
            java.util.UUID id = null;
            for (ItemStack st : l.storage) {
                RelicInstance r = RelicItems.instance(st);
                if (r != null && r.definition().equals(d.id())) { id = r.instanceId(); break; }
            }
            if (id == null) {
                RelicService.giveNew(player, d, 1, "command");
                for (ItemStack st : RelicService.get(player).storage) {
                    RelicInstance r = RelicItems.instance(st);
                    if (r != null && r.definition().equals(d.id())) id = r.instanceId();
                }
            }
            RelicRules.Result res = id == null ? RelicRules.Result.NOT_FOUND : RelicService.equip(player, id, k);
            names.add(d.id().getPath() + (res.ok() ? "" : " (" + res.name() + ")"));
        }
        say(c, "Combo " + (index + 1) + " equipped: " + names);
        return 1;
    }

    private static int look(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        int slot = IntegerArgumentType.getInteger(c, "slot") - 1;
        RelicInstance r = RelicItems.instance(RelicService.get(player).equipped[slot]);
        RelicDefinition d = r == null ? null : Relics.get(r.definition());
        if (r == null || d == null) {
            c.getSource().sendFailure(Component.literal("No known relic in slot " + (slot + 1)));
            return 0;
        }
        RelicCosmeticDef.Look look = d.cosmetic().resolve(r.cosmeticSeed(), RelicQuality.aggregate(d, r.rolls()));
        say(c, d.id() + " #" + r.shortId() + " cosmetic seed " + Long.toHexString(r.cosmeticSeed()) + ": variant '"
                + (look.variant().isEmpty() ? "-" : look.variant()) + "', gem " + String.format(Locale.ROOT, "#%06X", look.gem() & 0xFFFFFF)
                + ", secondary " + String.format(Locale.ROOT, "#%06X", look.secondary() & 0xFFFFFF)
                + String.format(Locale.ROOT, ", hue %+.1f°, sat ×%.2f, bri ×%.2f, particles ×%.2f", look.hueShift(), look.saturation(),
                look.brightness(), look.particleScale()) + ", tint mode " + d.cosmetic().tintMode().name().toLowerCase(Locale.ROOT));
        return 1;
    }

    /** Confere no jar os arquivos que as definicoes citam (modelo, texturas, mascaras, animacao, icone). */
    private static int assets(CommandContext<CommandSourceStack> c) {
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (RelicDefinition d : Relics.all()) {
            for (RelicVisualDef.Element e : d.visual().elements()) {
                List<ResourceLocation> files = new ArrayList<>(List.of(e.model(), e.texture()));
                e.tintMask().ifPresent(files::add);
                e.secondaryMask().ifPresent(files::add);
                e.emissive().ifPresent(files::add);
                e.animation().ifPresent(a -> files.add(a.file()));
                for (ResourceLocation f : files) {
                    checked++;
                    if (RelicCommands.class.getResource("/assets/" + f.getNamespace() + "/" + f.getPath()) == null) missing.add(d.id() + ": " + f);
                }
            }
            d.visual().iconTexture().ifPresent(icon -> {
                for (String path : List.of("textures/" + icon.getPath() + ".png", "models/" + icon.getPath() + ".json")) {
                    if (RelicCommands.class.getResource("/assets/" + icon.getNamespace() + "/" + path) == null) missing.add(d.id() + ": " + path);
                }
            });
        }
        if (missing.isEmpty()) say(c, "Relic assets: OK (" + checked + " files for " + Relics.all().size() + " relics)");
        else missing.forEach(m -> c.getSource().sendFailure(Component.literal("Relic asset missing: " + m)));
        return missing.isEmpty() ? 1 : 0;
    }

    /** So para mundos de teste: esvazia acervo e slots (o comando exige "confirm"). */
    private static int clear(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        for (int s = 0; s < RelicRules.EQUIP_SLOTS; s++) RelicService.unequip(player, s);
        RelicLoadout l = RelicService.get(player);
        int n = l.storage.size() + l.pending.size();
        l.storage.clear();
        l.pending.clear();
        RelicService.changed(player, true);
        say(c, "Cleared " + n + " stored relics of " + player.getGameProfile().getName() + " (test worlds only)");
        return n;
    }
}
