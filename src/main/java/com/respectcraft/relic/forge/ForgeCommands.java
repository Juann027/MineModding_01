package com.respectcraft.relic.forge;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.respectcraft.registry.ModAttachments;
import com.respectcraft.relic.RelicItems;
import com.respectcraft.relic.RelicService;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /respectcraft forge} (permissao 2; Etapa 4.18.2): diagnostico da Arcane Forge. {@code check} (catalogo, ancoras;
 * usado no teste de fumaca), {@code recipes}, {@code plan <jogador> <receita> <ids...>} (o MESMO plano da tela, so leitura:
 * nada e consumido), {@code journal <jogador>} e {@code anim <pos> <fase>} (ver cada clip placeholder). Nao ha comando
 * que aplique uma receita: o commit so passa pela bancada.
 */
public final class ForgeCommands {
    private ForgeCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("forge")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("check").executes(ForgeCommands::check))
                .then(Commands.literal("recipes").executes(ForgeCommands::recipes))
                .then(Commands.literal("journal")
                        .then(Commands.argument("player", EntityArgument.player()).executes(ForgeCommands::journal)))
                .then(Commands.literal("plan")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("recipe", StringArgumentType.string())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                ForgeRecipes.all().stream().map(r -> "\"" + r.id() + "\""), b))
                                        .then(Commands.argument("copies", StringArgumentType.greedyString()).executes(ForgeCommands::plan)))))
                .then(Commands.literal("anim")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("phase", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                java.util.Arrays.stream(ForgePhase.values()).map(ForgePhase::clip), b))
                                        .executes(ForgeCommands::anim))));
    }

    private static int check(CommandContext<CommandSourceStack> c) {
        List<String> problems = new ArrayList<>(ForgeRecipes.problems());
        for (String a : ForgeAnchors.REQUIRED) if (ForgeAnchors.get(a) == null) problems.add("anchor " + a + " missing");
        int n = ForgeRecipes.all().size();
        c.getSource().sendSuccess(() -> Component.literal("Arcane Forge: " + n + " recipes, " + ForgeAnchors.all().size() + " anchors, "
                + ForgePhase.values().length + " phases" + (problems.isEmpty() ? " — OK" : " — problems: " + problems)), false);
        return problems.isEmpty() ? 1 : 0;
    }

    private static int recipes(CommandContext<CommandSourceStack> c) {
        for (ForgeRecipe r : ForgeRecipes.all()) {
            c.getSource().sendSuccess(() -> Component.literal(r.id() + " [" + r.mode().name().toLowerCase(java.util.Locale.ROOT) + "]"
                    + (r.devOnly() ? " dev" : "") + " inputs=" + r.inputs().size() + " xp_ratio=" + r.output().xpRatio()
                    + " rolls=" + r.output().rolls() + " specs=" + r.output().specializations()), false);
        }
        return ForgeRecipes.all().size();
    }

    private static int journal(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        ForgeJournal j = p.getData(ModAttachments.ARCANE_FORGE);
        c.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().getName() + ": serial " + j.serial() + ", "
                + j.recent().size() + " recent transactions"), false);
        for (ForgeJournal.Entry e : j.recent()) {
            c.getSource().sendSuccess(() -> Component.literal("  " + e.recipe() + " -> #" + e.result().toString().substring(0, 8)
                    + " consumed " + e.consumed().size() + " at " + e.time() + " digest " + Long.toHexString(e.digest())), false);
        }
        return j.recent().size();
    }

    private static int plan(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(c, "recipe"));
        ForgeRecipe recipe = id == null ? null : ForgeRecipes.get(id);
        List<UUID> ids = new ArrayList<>();
        for (String s : StringArgumentType.getString(c, "copies").trim().split("\\s+")) {
            UUID full = resolve(p, s);
            if (full == null) {
                c.getSource().sendFailure(Component.literal("No relic copy '" + s + "' in " + p.getGameProfile().getName() + "'s vault"));
                return 0;
            }
            ids.add(full);
        }
        ForgePlanner.Plan plan = ForgeService.plan(p, recipe, ids);
        if (!plan.ok()) {
            c.getSource().sendFailure(Component.literal("Refused: " + plan.refusal() + (plan.input() >= 0 ? " (input " + plan.input() + ", "
                    + plan.detail() + ")" : "")));
            return 0;
        }
        var r = plan.result();
        c.getSource().sendSuccess(() -> Component.literal((plan.newIdentity() ? "new " : "evolved ") + r.definition() + " #" + r.shortId()
                + " xp " + r.xp() + " (+" + plan.xpGained() + ", lv " + plan.levelBefore() + "->" + plan.levelAfter() + ", overflow "
                + plan.overflow() + ") rolls " + r.rolls() + " specs " + r.specializations() + " consumed " + plan.consumed().size()
                + " retained " + plan.retained().size() + " digest " + Long.toHexString(plan.digest())), false);
        return 1;
    }

    /** Id completo ou prefixo (o "#abcd1234" da tela) de uma copia do acervo do jogador. */
    private static UUID resolve(ServerPlayer p, String text) {
        String s = text.startsWith("#") ? text.substring(1) : text;
        try {
            if (s.length() == 36) return UUID.fromString(s);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
        var l = RelicService.get(p);
        List<net.minecraft.world.item.ItemStack> all = new ArrayList<>(l.storage());
        for (int k = 0; k < com.respectcraft.relic.RelicRules.EQUIP_SLOTS; k++) all.add(l.equipped(k));
        for (var stack : all) {
            var inst = RelicItems.instance(stack);
            if (inst != null && inst.instanceId().toString().startsWith(s)) return inst.instanceId();
        }
        return null;
    }

    private static int anim(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        ForgePhase phase = ForgePhase.byClip(StringArgumentType.getString(c, "phase"));
        if (phase == null || !(c.getSource().getLevel().getBlockEntity(pos) instanceof ArcaneForgeBlockEntity be)) {
            c.getSource().sendFailure(Component.literal("No Arcane Forge (lower half) at " + pos.toShortString() + " or unknown phase"));
            return 0;
        }
        be.setPhase(phase);
        c.getSource().sendSuccess(() -> Component.literal("Arcane Forge at " + pos.toShortString() + " -> " + phase.animation()), false);
        return 1;
    }
}
