package com.respectcraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.respectcraft.animation.PlayerAnimationCommands;
import com.respectcraft.finisher.FinisherDef;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.consumable.ConsumableService;
import com.respectcraft.profile.BirthRoulette;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.profile.Elements;
import com.respectcraft.profile.Element;
import com.respectcraft.profile.ElementConfig;
import com.respectcraft.profile.ElementOdds;
import com.respectcraft.profile.ElementRarity;
import com.respectcraft.profile.ElementRoll;
import com.respectcraft.selftest.SelfTest;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.skill.SkillService;
import com.respectcraft.skill.Skills;
import com.respectcraft.testgame.TestGameCommands;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /respectcraft}: arvore unica de comandos do mod. Consulta da ficha, catalogos, ferramentas de
 * administracao/teste (permissao 2), animacoes ({@code anim}, permissao 2) e o teste de finalizacao ({@code test}).
 */
public final class RespectCraftCommands {
    private RespectCraftCommands() {}

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("respectcraft")
                .then(Commands.literal("profile").executes(c -> profile(c, c.getSource().getPlayerOrException())))
                // Etapa 4.16.1: as mesmas linhas do painel Body & Status (diagnostico; o proprio jogador ou, com permissao 2, outro).
                .then(Commands.literal("status").executes(c -> status(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).requires(s -> s.hasPermission(2))
                                .executes(c -> status(c, EntityArgument.getPlayer(c, "player")))))
                // Etapa 4.16.2: escala por atributos (mesma avaliacao do gameplay e do menu K).
                .then(Commands.literal("scaling").executes(c -> scaling(c, c.getSource().getPlayerOrException()))
                        .then(Commands.literal("registry").requires(s -> s.hasPermission(2)).executes(RespectCraftCommands::scalingRegistry))
                        .then(Commands.argument("player", EntityArgument.player()).requires(s -> s.hasPermission(2))
                                .executes(c -> scaling(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("skills").then(Commands.literal("list").executes(RespectCraftCommands::listSkills)))
                .then(Commands.literal("finishers").executes(RespectCraftCommands::listFinishers)
                        .then(Commands.argument("target", EntityArgument.entity())
                                .requires(source -> source.hasPermission(2))
                                .executes(RespectCraftCommands::finisherEligibility)))
                .then(Commands.literal("selftest").requires(s -> s.hasPermission(2)).executes(RespectCraftCommands::selfTest))
                .then(Commands.literal("element").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("list").executes(RespectCraftCommands::listElements))
                        .then(Commands.literal("odds").executes(RespectCraftCommands::elementOdds))
                        .then(Commands.literal("simulate").then(Commands.argument("rolls", IntegerArgumentType.integer(1, 1_000_000))
                                .executes(RespectCraftCommands::elementSimulate))))
                .then(Commands.literal("admin").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("profile").then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> profile(c, EntityArgument.getPlayer(c, "player")))))
                        .then(Commands.literal("points").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0, 999))
                                        .executes(RespectCraftCommands::setPoints))))
                        .then(Commands.literal("roulette").then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> forceRoll(c, null))
                                // Teste administrativo: forca so a raridade (a Element sai dentro dela).
                                .then(Commands.argument("rarity", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(
                                                ElementRarity.values()).map(ElementRarity::id), b))
                                        .executes(c -> {
                                            String id = StringArgumentType.getString(c, "rarity");
                                            ElementRarity rarity = ElementRarity.byId(id);
                                            if (rarity == null) {
                                                c.getSource().sendFailure(Component.literal("Unknown rarity: " + id));
                                                return 0;
                                            }
                                            return forceRoll(c, rarity);
                                        }))))
                        .then(Commands.literal("reset").then(Commands.argument("player", EntityArgument.player())
                                .executes(RespectCraftCommands::reset)))
                        // Etapa 4.8.2: diagnostico; o proximo pedido de giro do jogador falha no servidor (nada muda).
                        .then(Commands.literal("roulette_fail").then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> {
                                    ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                    ProfileService.armInjectedFailure(target);
                                    c.getSource().sendSuccess(() -> Component.literal("The next Birth Roulette request of "
                                            + target.getGameProfile().getName() + " will fail on the server (test)."), true);
                                    return 1;
                                })))
                        .then(Commands.literal("skill").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("id", ResourceLocationArgument.id())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                                Skills.all().stream().map(SkillDef::id), b))
                                        .executes(RespectCraftCommands::grantSkill))))
                        .then(Commands.literal("finisher").then(Commands.argument("attacker", EntityArgument.entity())
                                .then(Commands.argument("target", EntityArgument.entity())
                                        .executes(c -> forceFinisher(c, null))
                                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                                        Finishers.all().stream().map(FinisherDef::id), b))
                                                .executes(c -> forceFinisher(c, Finishers.get(ResourceLocationArgument.getId(c, "id"))))))))
                        .then(Commands.literal("effect").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                com.respectcraft.consumable.ConsumableEffects.all().stream().map(com.respectcraft.consumable.ConsumableEffect::id), b))
                                        .executes(RespectCraftCommands::applyConsumableEffect))))
                        .then(Commands.literal("element")
                                .then(Commands.literal("replace").then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("slot", StringArgumentType.word())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggest(List.of("primary", "secondary"), b))
                                                .then(Commands.argument("element", ResourceLocationArgument.id())
                                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Elements.ids(), b))
                                                        .executes(RespectCraftCommands::adminReplaceElement)))))
                                .then(Commands.literal("secondary").then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("unlocked", com.mojang.brigadier.arguments.BoolArgumentType.bool())
                                                .executes(RespectCraftCommands::adminSecondarySlot)))))
                        .then(Commands.literal("skill_cast").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("slot", IntegerArgumentType.integer(1, com.respectcraft.profile.ElementLoadout.ACTIVE_SLOTS))
                                        .executes(RespectCraftCommands::adminCastSkill)))))
                .then(PlayerAnimationCommands.node())
                .then(TestGameCommands.node())
                // Etapa 4.9: acesso de teste ao Inverted Realm (sem portal ainda).
                .then(com.respectcraft.dimension.InvertedRealmCommands.node())
                .then(com.respectcraft.dimension.timewarp.TimeWarpCommands.node())
                // Etapa 4.11: avisos holograficos (teste) e caca a recompensa.
                .then(com.respectcraft.notice.NoticeCommands.node())
                .then(com.respectcraft.bounty.BountyCommands.node())
                .then(com.respectcraft.quest.QuestCommands.node())
                // Etapa 4.12: diagnostico do Custom Rig Framework.
                .then(com.respectcraft.rig.RigCommands.node())
                .then(com.respectcraft.entity.fruit.FruitCommands.node())
                .then(com.respectcraft.relic.RelicCommands.node())
                // Etapa 4.18.2: Arcane Forge (catalogo, plano so leitura, diario, clips placeholder).
                .then(com.respectcraft.relic.forge.ForgeCommands.node())
                // Stage 4.19: Unlock & Progression Framework (catalog, admin grants, integration probe).
                .then(com.respectcraft.unlock.UnlockCommands.node())
                // Roadmap item 4: Finisher Selection & Loadout (own loadout; probe for the smoke test).
                .then(com.respectcraft.finisher.loadout.FinisherLoadoutCommands.node())
                // Dimension Rifter (Phase 1): preview, catalog check, codes, journal, placement check.
                .then(com.respectcraft.rifter.RifterCommands.node()));
    }

    /** Linhas do painel Body & Status do jogador, calculadas no servidor pelos mesmos provedores do cliente. */
    private static int status(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        java.util.List<com.respectcraft.status.StatusContext.Pending> pending = new java.util.ArrayList<>();
        for (var e : ConsumableService.activeEffects(player).entries()) {
            var def = com.respectcraft.consumable.ConsumableEffects.get(e.id());
            if (def != null) pending.add(new com.respectcraft.status.StatusContext.Pending(def, def.lifetimeSeconds() - e.elapsed()));
        }
        var entries = com.respectcraft.status.StatusProviders.collect(
                new com.respectcraft.status.StatusContext(ProfileService.get(player), player, pending));
        StringBuilder sb = new StringBuilder("Status of " + player.getGameProfile().getName() + ": " + entries.size() + " line(s)");
        for (var e : entries) {
            sb.append("\n[").append(e.category().name().toLowerCase(java.util.Locale.ROOT))
                    .append(e.group().isEmpty() ? "" : ":" + e.group()).append("] ")
                    .append(e.label().getString()).append(" = ").append(e.value().getString());
            if (!e.source().getString().isEmpty()) sb.append(" (").append(e.source().getString()).append(")");
            if (e.conditional()) sb.append(" *conditional");
        }
        String text = sb.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return entries.size();
    }

    /** Etapa 4.16.2: valores escalados das habilidades compradas (componentes: o cliente traduz). */
    private static int scaling(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        CharacterProfile p = ProfileService.get(player);
        var ctx = com.respectcraft.scaling.ScalingContext.of(p);
        int count = 0;
        c.getSource().sendSuccess(() -> Component.translatable("command.respectcraft.scaling.header", player.getDisplayName()), false);
        for (String id : p.allSkills()) {
            var def = com.respectcraft.skill.Skills.get(id);
            if (def == null) continue;
            for (var owner : com.respectcraft.scaling.ScalingRegistry.linkedTo(def)) {
                count++;
                c.getSource().sendSuccess(() -> Component.translatable(def.translationKey())
                        .append(" [" + owner.kind().name().toLowerCase(java.util.Locale.ROOT) + "]"), false);
                for (Component line : com.respectcraft.scaling.ScalingText.describe(owner.scaling(), ctx)) {
                    c.getSource().sendSuccess(() -> line, false);
                }
            }
        }
        if (count == 0) c.getSource().sendSuccess(() -> Component.translatable("command.respectcraft.scaling.none"), false);
        return count;
    }

    /** Etapa 4.16.2: donos com escala registrados e o valor de cada propriedade com todos os atributos no neutro (3). */
    private static int scalingRegistry(CommandContext<CommandSourceStack> c) {
        var owners = com.respectcraft.scaling.ScalingRegistry.all();
        int[] neutral = new int[CharacterAttribute.values().length];
        java.util.Arrays.fill(neutral, CharacterAttribute.BASE);
        var ctx = com.respectcraft.scaling.ScalingContext.of(neutral);
        StringBuilder sb = new StringBuilder("Scaling owners (" + owners.size() + "):");
        for (var owner : owners) {
            sb.append("\n").append(owner.key()).append(":");
            for (var v : owner.scaling().evaluate(ctx).all()) {
                sb.append(" ").append(v.property().id().getPath()).append("=").append(v.formatted());
                if (v.property().hasMax()) sb.append("(max ").append(v.property().format().format(v.property().max())).append(")");
                if (!v.property().attributes().isEmpty()) {
                    sb.append("[").append(v.property().attributes().stream().map(CharacterAttribute::id)
                            .collect(Collectors.joining("+"))).append("]");
                }
            }
        }
        String text = sb.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return owners.size();
    }

    private static int profile(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        CharacterProfile p = ProfileService.get(player);
        String attrs = java.util.Arrays.stream(CharacterAttribute.values())
                .map(a -> a.id() + "=" + p.attribute(a)).collect(Collectors.joining(", "));
        String sec = p.elemental().secondaryUnlocked()
                ? " secondary=" + (p.elemental().secondary().isEmpty() ? "-" : p.elemental().secondary().element())
                : "";
        c.getSource().sendSuccess(() -> Component.literal(player.getGameProfile().getName() + ": born=" + p.born()
                + " element=" + (p.birthElement().isEmpty() ? "-" : p.birthElement())
                + " current=" + (p.currentElement().isEmpty() ? "-" : p.currentElement()) + sec
                + " legacy_origin=" + (p.origin().isEmpty() ? "-" : p.origin()) + " rerolls=" + p.rerolls()
                + " points=" + p.skillPoints() + " skills=" + p.skills().size()
                + " elemental_skills=" + p.elemental().allSkills().size()
                + "\n" + attrs + "\neffects=" + ConsumableService.activeEffects(player).entries()), false);
        return 1;
    }

    private static int listSkills(CommandContext<CommandSourceStack> c) {
        String list = Skills.all().stream().map(s -> s.id().toString()).collect(Collectors.joining(", "));
        c.getSource().sendSuccess(() -> Component.literal("Skills (" + Skills.all().size() + "): " + list), false);
        return Skills.all().size();
    }

    private static int listFinishers(CommandContext<CommandSourceStack> c) {
        String list = Finishers.all().stream().map(FinisherDef::id).map(Object::toString).collect(Collectors.joining(", "));
        c.getSource().sendSuccess(() -> Component.literal("Finishers: " + list), false);
        return Finishers.all().size();
    }

    /** Catalogo de Elements por raridade (ids). */
    private static int listElements(CommandContext<CommandSourceStack> c) {
        StringBuilder sb = new StringBuilder("Elements (" + Elements.all().size() + "):");
        for (ElementRarity rarity : ElementRarity.values()) {
            sb.append("\n ").append(rarity.id()).append(": ").append(Elements.catalog().inRarity(rarity).stream()
                    .map(Element::id).collect(Collectors.joining(", ")));
        }
        c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return Elements.all().size();
    }

    /** Chances de raridade ativas (config do servidor) e quantas Elements ha em cada raridade. */
    private static int elementOdds(CommandContext<CommandSourceStack> c) {
        ElementOdds odds = ElementConfig.odds();
        String error = ElementConfig.error();
        StringBuilder sb = new StringBuilder("Element rarity odds"
                + (error == null ? "" : " (config invalid: " + error + "; using defaults)") + ":");
        for (ElementRarity rarity : ElementRarity.values()) {
            sb.append("\n ").append(rarity.id()).append(" = ").append(ElementOdds.formatPercent(odds.permille(rarity)))
                    .append(" (elements: ").append(Elements.catalog().inRarity(rarity).size()).append(")");
        }
        c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    /** Simula sorteios de Element no servidor (nao grava nada na ficha). */
    private static int elementSimulate(CommandContext<CommandSourceStack> c) {
        int rolls = IntegerArgumentType.getInteger(c, "rolls");
        ElementOdds odds = ElementConfig.odds();
        java.util.random.RandomGenerator random = com.respectcraft.profile.BirthRoulette.newRandom();
        int[] counts = new int[ElementRarity.values().length];
        int empty = 0;
        for (int i = 0; i < rolls; i++) {
            ElementRoll.Result result = ElementRoll.roll(random, odds, Elements.catalog());
            counts[result.rarity().ordinal()]++;
            if (!result.hasElement()) empty++;
        }
        StringBuilder sb = new StringBuilder("Element simulation (" + rolls + " rolls):");
        for (ElementRarity rarity : ElementRarity.values()) {
            sb.append("\n ").append(rarity.id()).append(" = ").append(counts[rarity.ordinal()])
                    .append(String.format(java.util.Locale.ROOT, " (%.2f%%, expected %s)",
                            100.0 * counts[rarity.ordinal()] / rolls, ElementOdds.formatPercent(odds.permille(rarity))));
        }
        sb.append("\nRolls with no Element in the rolled rarity: ").append(empty);
        c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return rolls;
    }

    private static int selfTest(CommandContext<CommandSourceStack> c) {
        List<String> failures = SelfTest.run();
        if (failures.isEmpty()) {
            c.getSource().sendSuccess(() -> Component.literal("RespectCraft self-test: OK"), true);
            return 1;
        }
        for (String failure : failures) c.getSource().sendFailure(Component.literal("Self-test failed: " + failure));
        return 0;
    }

    private static int setPoints(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        int amount = IntegerArgumentType.getInteger(c, "amount");
        CharacterProfile p = ProfileService.get(player);
        ProfileService.set(player, p.withPoints(amount, p.levelRewarded()));
        c.getSource().sendSuccess(() -> Component.literal("Skill points: " + amount), true);
        return 1;
    }

    private static int forceRoll(CommandContext<CommandSourceStack> c, ElementRarity forcedRarity) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        // Giro forcado pelo admin: nao concede novo giro ao jogador (mantem o que ele tinha; antes do nascimento, 1).
        CharacterProfile before = ProfileService.get(player);
        BirthRoulette.Result result = ProfileService.roll(player,
                before.born() ? before.rerolls() : BirthRoulette.FREE_REROLLS, forcedRarity);
        c.getSource().sendSuccess(() -> Component.literal("Roulette: " + result.element().id() + " ("
                + result.rarity().id() + (forcedRarity == null ? "" : ", forced by admin") + ") "
                + java.util.Arrays.toString(result.attributes())), true);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        ProfileService.set(player, CharacterProfile.DEFAULT);
        ConsumableService.clearEffects(player);
        c.getSource().sendSuccess(() -> Component.literal("Character sheet of " + player.getGameProfile().getName() + " reset."), true);
        return 1;
    }

    private static int grantSkill(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        var id = ResourceLocationArgument.getId(c, "id");
        SkillDef def = Skills.get(id);
        if (def == null) {
            c.getSource().sendFailure(Component.literal("Unknown skill: " + id));
            return 0;
        }
        CharacterProfile p = ProfileService.get(player);
        ProfileService.set(player, p.withPoints(p.skillPoints() + def.cost(), p.levelRewarded()));
        if (!SkillService.purchase(player, id)) {
            c.getSource().sendFailure(Component.literal("Could not unlock (not born, missing requirement or already owned)."));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Skill unlocked: " + id), true);
        return 1;
    }

    private static int forceFinisher(CommandContext<CommandSourceStack> c, FinisherDef def) throws CommandSyntaxException {
        if (!(EntityArgument.getEntity(c, "attacker") instanceof net.minecraft.world.entity.LivingEntity attacker)
                || !(EntityArgument.getEntity(c, "target") instanceof net.minecraft.world.entity.LivingEntity target)) {
            c.getSource().sendFailure(Component.literal("Attacker and target must be living entities."));
            return 0;
        }
        var result = com.respectcraft.testgame.FinisherTestMechanic.forceStart(attacker, target, def);
        if (!result.started()) {
            c.getSource().sendFailure(Component.literal(result.message()));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal(result.message()), true);
        return 1;
    }

    /**
     * Etapa 4.10.1: quais finalizacoes podem executar este alvo (so leitura, para admins e o teste de fumaca). Mostra
     * o tipo do alvo (jogador, mob, chefe) e o veredito de cada finalizacao do catalogo.
     */
    private static int finisherEligibility(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Entity raw = com.respectcraft.finisher.FinisherParticipants.owner(EntityArgument.getEntity(c, "target"));
        if (!(raw instanceof net.minecraft.world.entity.LivingEntity target)) {
            c.getSource().sendFailure(Component.literal("Target must be a living entity."));
            return 0;
        }
        var kind = com.respectcraft.finisher.FinisherParticipants.kindOf(target);
        var type = com.respectcraft.finisher.FinisherParticipants.typeId(target);
        int eligible = 0;
        StringBuilder sb = new StringBuilder("Finisher eligibility for " + type + " (" + kind + "):");
        for (FinisherDef def : Finishers.all()) {
            var verdict = def.targeting().check(kind, type);
            if (verdict.eligible()) eligible++;
            sb.append("\n ").append(def.id()).append(": ").append(verdict);
        }
        // Etapa 4.13.3: o que o servidor sortearia para um jogador sem desbloqueios (politica por categoria de vitima).
        var pool = com.respectcraft.finisher.FinisherSelection.candidates(Finishers.all(), kind, type, s -> false, d -> true);
        sb.append("\n Selection pool (no unlocks): ").append(pool.stream().map(d -> d.id().toString()).toList());
        if (kind == com.respectcraft.finisher.FinisherParticipants.Kind.BOSS) {
            // Etapa 4.11: ficha do chefe personalizado (Bosses). Sem ficha = so derrota comum.
            var profile = com.respectcraft.boss.Bosses.get(type);
            sb.append("\n Boss profile: ").append(profile.map(p -> p.exclusiveFinishers().size() + " exclusive finisher(s), "
                    + p.executionConditions().size() + " condition(s)").orElse("none (normal defeat only)"));
        }
        String text = sb.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return eligible;
    }

    /** Aplica o efeito de um consumivel como se o jogador o tivesse consumido (teste). */
    private static int applyConsumableEffect(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        String id = StringArgumentType.getString(c, "id");
        var def = com.respectcraft.consumable.ConsumableEffects.get(id);
        if (def == null) {
            c.getSource().sendFailure(Component.literal("Unknown effect: " + id));
            return 0;
        }
        ConsumableService.consume(player, def);
        c.getSource().sendSuccess(() -> Component.literal("Effect applied: " + id + " (active: "
                + ConsumableService.activeEffects(player).entries().size() + ")"), true);
        return 1;
    }

    private static int adminReplaceElement(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        String slotRaw = StringArgumentType.getString(c, "slot");
        var slot = com.respectcraft.profile.ElementSlot.byId(slotRaw);
        if (slot == null) {
            c.getSource().sendFailure(Component.literal("Unknown slot: " + slotRaw + " (expected primary or secondary)."));
            return 0;
        }
        String elementId = ResourceLocationArgument.getId(c, "element").toString();
        var result = ProfileService.replaceElement(player, slot, elementId);
        if (!result.succeeded()) {
            c.getSource().sendFailure(Component.literal("Could not replace element (" + result.outcome() + ")."));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Replaced " + slot.id() + " element of "
                + player.getGameProfile().getName() + " with " + elementId
                + " (refunded " + result.refundedPoints() + " SP, removed " + result.removedSkills().size() + " skills)."), true);
        return 1;
    }

    private static int adminSecondarySlot(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        boolean unlocked = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "unlocked");
        ProfileService.setSecondaryUnlocked(player, unlocked);
        c.getSource().sendSuccess(() -> Component.literal("Secondary element slot for "
                + player.getGameProfile().getName() + ": " + (unlocked ? "unlocked" : "locked") + "."), true);
        return 1;
    }

    private static int adminCastSkill(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        int slot = IntegerArgumentType.getInteger(c, "slot") - 1;
        if (!com.respectcraft.skill.active.ActiveSkillService.castSlot(player, slot)) {
            c.getSource().sendFailure(Component.literal("Could not cast active skill in slot " + (slot + 1) + "."));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Cast active skill in slot " + (slot + 1) + " for "
                + player.getGameProfile().getName() + "."), true);
        return 1;
    }
}
