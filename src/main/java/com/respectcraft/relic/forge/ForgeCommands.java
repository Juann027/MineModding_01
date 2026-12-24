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
 * nada e consumido), {@code journal <jogador>}, {@code anim <pos> <fase>} (ver cada clip placeholder) e
 * {@code scene <pos> <perfil> [n] [escala]} (4.18.3: cena de fusao de demonstracao, so apresentacao). Nao ha comando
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
                // Etapa 4.18.3: toca uma cena de fusao de DEMONSTRACAO (so apresentacao: nenhuma copia e lida, criada ou consumida).
                .then(Commands.literal("scene")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("profile", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                                com.respectcraft.relic.forge.fusion.FusionProfiles.all().keySet(), b))
                                        .executes(c -> scene(c, 3, 1.0))
                                        .then(Commands.argument("count", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, ForgeRecipe.MAX_INPUTS))
                                                .executes(c -> scene(c, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "count"), 1.0))
                                                .then(Commands.argument("scale", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(
                                                                com.respectcraft.relic.forge.fusion.FusionTimeline.MIN_SCALE,
                                                                com.respectcraft.relic.forge.fusion.FusionTimeline.MAX_SCALE))
                                                        .executes(c -> scene(c, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "count"),
                                                                com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "scale"))))))));
    }

    /** Definicoes de desenvolvimento usadas pela cena de demonstracao (na ordem; a ultima de 3+ fica retida, como um catalisador). */
    private static final List<String> DEMO_PARTS = List.of("dev/materials/starlit_shard", "dev/materials/ember_fragment",
            "dev/materials/volt_coil", "dev/stride_band", "dev/kinetic_aegis", "dev/materials/binding_catalyst");

    private static int scene(CommandContext<CommandSourceStack> c, int count, double scale) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        ResourceLocation profileId = net.minecraft.commands.arguments.ResourceLocationArgument.getId(c, "profile");
        if (!(c.getSource().getLevel().getBlockEntity(pos) instanceof ArcaneForgeBlockEntity be)) {
            c.getSource().sendFailure(Component.literal("No Arcane Forge (lower half) at " + pos.toShortString()));
            return 0;
        }
        if (be.operator() != null || be.phase().presenting()) {
            c.getSource().sendFailure(Component.literal("This Arcane Forge is busy"));
            return 0;
        }
        if (!com.respectcraft.relic.forge.fusion.FusionProfiles.has(profileId)) {
            c.getSource().sendFailure(Component.literal("Unknown fusion profile " + profileId));
            return 0;
        }
        var profile = com.respectcraft.relic.forge.fusion.FusionProfiles.get(profileId);
        List<com.respectcraft.relic.forge.fusion.FusionScene.Part> parts = new ArrayList<>();
        for (int k = 0; k < count; k++) {
            String path = k == count - 1 && count >= 3 ? DEMO_PARTS.get(DEMO_PARTS.size() - 1) : DEMO_PARTS.get(k % (DEMO_PARTS.size() - 1));
            parts.add(new com.respectcraft.relic.forge.fusion.FusionScene.Part(com.respectcraft.RespectCraft.id(path), 0x5EEDL * (k + 1),
                    0.35F + 0.1F * k, -1, !(k == count - 1 && count >= 3)));
        }
        var timeline = com.respectcraft.relic.forge.fusion.FusionTimeline.of(profile, scale, parts.size());
        long now = c.getSource().getLevel().getGameTime();
        var scene = new com.respectcraft.relic.forge.fusion.FusionScene(pos, profile.id(), scale, now, timeline,
                com.respectcraft.relic.forge.fusion.FusionScene.phaseOf(now * 31 + count), parts,
                new com.respectcraft.relic.forge.fusion.FusionScene.Part(com.respectcraft.RespectCraft.id("dev/resonance_prism"), 0xC0FFEEL,
                        0.61F, -1, false), 1, false);
        be.beginFusion(timeline, profile.id());
        be.setPhase(ForgePhase.FUSING);
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(c.getSource().getLevel(),
                new net.minecraft.world.level.ChunkPos(pos), new com.respectcraft.network.ForgeNetworking.Scene(scene));
        c.getSource().sendSuccess(() -> Component.literal("Arcane Forge fusion scene " + profile.id() + " at " + pos.toShortString() + ": "
                + parts.size() + " relics, " + timeline.total() + " ticks (impact at " + timeline.impactAt() + ")"), false);
        return 1;
    }

    private static int check(CommandContext<CommandSourceStack> c) {
        List<String> problems = new ArrayList<>(ForgeRecipes.problems());
        problems.addAll(com.respectcraft.relic.forge.fusion.FusionProfiles.problems());
        for (String a : ForgeAnchors.REQUIRED) if (ForgeAnchors.get(a) == null) problems.add("anchor " + a + " missing");
        int n = ForgeRecipes.all().size();
        c.getSource().sendSuccess(() -> Component.literal("Arcane Forge: " + n + " recipes, " + ForgeAnchors.all().size() + " anchors, "
                + ForgePhase.values().length + " phases, " + com.respectcraft.relic.forge.fusion.FusionProfiles.all().size()
                + " fusion profiles" + (problems.isEmpty() ? " — OK" : " — problems: " + problems)), false);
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
