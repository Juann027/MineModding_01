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
                                        .executes(ForgeCommands::anim))))
                // Etapa 4.18.3: previa da cinematica (familia × porte) sem transacao nenhuma: so a cena e o efeito.
                .then(Commands.literal("cinematic")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("family", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                java.util.Arrays.stream(ForgeFusion.Family.values()).map(ForgeFusion.Family::id), b))
                                        .then(Commands.argument("tier", StringArgumentType.word())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                        java.util.Arrays.stream(ForgeFusion.Tier.values()).map(ForgeFusion.Tier::id), b))
                                                .executes(ForgeCommands::cinematic)))))
                // Revisao de QA da 4.18.3: teste do caminho real (pulo, quebra, recarga, transacao) no servidor dedicado.
                .then(Commands.literal("verify")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ForgeVerify::run)));
    }

    private static int check(CommandContext<CommandSourceStack> c) {
        List<String> problems = new ArrayList<>(ForgeRecipes.problems());
        for (String a : ForgeAnchors.REQUIRED) if (ForgeAnchors.get(a) == null) problems.add("anchor " + a + " missing");
        int cinematics = com.respectcraft.fx.ForgeFusionFx.profiles();
        int expected = ForgeFusion.Family.values().length * ForgeFusion.Tier.values().length;
        if (cinematics != expected) problems.add("cinematics " + cinematics + "/" + expected + " registered");
        int n = ForgeRecipes.all().size();
        c.getSource().sendSuccess(() -> Component.literal("Arcane Forge: " + n + " recipes, " + ForgeAnchors.all().size() + " anchors, "
                + ForgePhase.values().length + " phases, " + cinematics + " cinematics"
                + (problems.isEmpty() ? " — OK" : " — problems: " + problems)), false);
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

    /**
     * Cena de exemplo do comando: as tres primeiras definicoes carregadas (ordem do id), sem nenhum id fixo — com o
     * catalogo vazio sai so o efeito (resultado com id inexistente, que o desenho ignora). Nenhuma copia de jogador e
     * lida, criada ou consumida.
     */
    static ForgeShow sampleShow(ForgeFusion.Family family, ForgeFusion.Tier tier, UUID presenter) {
        List<ResourceLocation> defs = com.respectcraft.relic.Relics.all().stream().map(com.respectcraft.relic.RelicDefinition::id)
                .sorted(java.util.Comparator.comparing(ResourceLocation::toString)).limit(3).toList();
        ResourceLocation none = com.respectcraft.RespectCraft.id("forge_preview/none");
        List<ForgeShow.Piece> inputs = new ArrayList<>();
        for (int k = 1; k < defs.size(); k++) inputs.add(new ForgeShow.Piece(defs.get(k), 11L * k, 0.5F, -1, true, false));
        return new ForgeShow(family, tier, false, inputs,
                new ForgeShow.Piece(defs.isEmpty() ? none : defs.get(0), 33L, 0.9F, -1, false, false), presenter);
    }

    private static int cinematic(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        ForgeFusion.Family family = ForgeFusion.Family.byId(StringArgumentType.getString(c, "family"));
        ForgeFusion.Tier tier = ForgeFusion.Tier.byId(StringArgumentType.getString(c, "tier"));
        if (family == null || tier == null || !(c.getSource().getLevel().getBlockEntity(pos) instanceof ArcaneForgeBlockEntity be)) {
            c.getSource().sendFailure(Component.literal("No Arcane Forge (lower half) at " + pos.toShortString() + " or unknown family/tier"));
            return 0;
        }
        // Revisao de QA: nunca por cima de uma previa com operador nem de uma apresentacao (real ou deste comando).
        if (be.operator() != null || be.phase().presenting()) {
            c.getSource().sendFailure(Component.literal("Arcane Forge at " + pos.toShortString() + " is in use ("
                    + be.phase().clip() + ")"));
            return 0;
        }
        UUID presenter = c.getSource().getEntity() != null ? c.getSource().getEntity().getUUID() : new UUID(0L, 0L);
        ForgeShow show = sampleShow(family, tier, presenter);
        be.present(show, b -> com.respectcraft.fx.ForgeFusionFx.start(c.getSource().getLevel(), b, show).orElse(null));
        boolean alive = be.fxAlive();
        c.getSource().sendSuccess(() -> Component.literal("Arcane Forge cinematic " + family.id() + "/" + tier.id() + " at "
                + pos.toShortString() + " started (" + tier.total() + " ticks, fx alive=" + alive + ")"), false);
        return 1;
    }
}
