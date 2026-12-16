package com.respectcraft.relic;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.respectcraft.RespectCraft;
import com.respectcraft.relic.synergy.SynergyCatalog;
import com.respectcraft.relic.synergy.SynergyDefinition;
import com.respectcraft.relic.synergy.SynergyResult;
import com.respectcraft.relic.synergy.SynergyRulesCheck;
import com.respectcraft.relic.synergy.SynergySimulation;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

/**
 * Comandos de sinergia e recompensa (Etapa 4.18.4), pendurados em {@code /respectcraft relic}:
 * <ul>
 *   <li>{@code synergy list|validate|inspect [player]|rules [rounds]|sim [seed players steps]|probe};</li>
 *   <li>{@code reward list|test <rule> [player]}.</li>
 * </ul>
 * O {@code probe} e um teste de integracao no servidor dedicado (sem cliente): um jogador falso equipa as fixtures do
 * pacote {@code synergy_dev}, confere modificadores reais, desequipa, recarrega o catalogo e limpa tudo. Os ids das
 * fixtures aparecem SO aqui (codigo de teste), nunca na logica do jogo.
 */
public final class RelicSynergyCommands {
    private RelicSynergyCommands() {}

    private static final SuggestionProvider<CommandSourceStack> RULES = (c, b) ->
            SharedSuggestionProvider.suggestResource(RelicRewards.catalog().rules().stream().map(RelicRewards.Rule::id), b);

    /** Teto de jogadores x passos do {@code sim} no servidor (~13 us por avaliacao com condicoes de mundo: ~3 s). */
    private static final long MAX_SIM_WORK = 200_000;

    /** Perfil fixo do jogador falso do probe (nunca coincide com um jogador real: nome com colchetes). */
    private static final GameProfile PROBE = new GameProfile(UUID.fromString("5e7e0418-4184-4184-8418-000000004184"), "[RelicSynergyProbe]");

    static void attach(LiteralArgumentBuilder<CommandSourceStack> relic) {
        relic.then(Commands.literal("synergy")
                        .then(Commands.literal("list").executes(RelicSynergyCommands::list))
                        .then(Commands.literal("validate").executes(RelicSynergyCommands::validate))
                        .then(Commands.literal("inspect").executes(c -> inspect(c, c.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player()).executes(c -> inspect(c, EntityArgument.getPlayer(c, "player")))))
                        .then(Commands.literal("rules").executes(c -> rules(c, 400))
                                .then(Commands.argument("rounds", IntegerArgumentType.integer(1, 20000))
                                        .executes(c -> rules(c, IntegerArgumentType.getInteger(c, "rounds")))))
                        .then(Commands.literal("sim").executes(c -> sim(c, 4184L, 100, 500))
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .executes(c -> sim(c, LongArgumentType.getLong(c, "seed"), 100, 500))
                                        .then(Commands.argument("players", IntegerArgumentType.integer(1, 1000))
                                                .then(Commands.argument("steps", IntegerArgumentType.integer(1, 20000))
                                                        .executes(c -> sim(c, LongArgumentType.getLong(c, "seed"),
                                                                IntegerArgumentType.getInteger(c, "players"), IntegerArgumentType.getInteger(c, "steps")))))))
                        .then(Commands.literal("probe").executes(RelicSynergyCommands::probe)))
                .then(Commands.literal("reward")
                        .then(Commands.literal("list").executes(RelicSynergyCommands::rewards))
                        .then(Commands.literal("test").then(Commands.argument("rule", ResourceLocationArgument.id()).suggests(RULES)
                                .executes(c -> testReward(c, c.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player()).executes(c -> testReward(c, EntityArgument.getPlayer(c, "player")))))));
    }

    private static void say(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
    }

    private static void fail(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendFailure(Component.literal(text));
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        SynergyCatalog cat = RelicSynergies.catalog();
        long dev = cat.definitions().stream().filter(SynergyDefinition::devOnly).count();
        say(c, "Relic synergies: " + cat.size() + " loaded (" + dev + " dev_only), " + cat.problems().size() + " refused"
                + (cat.anyDynamic() ? ", some read the world" : ""));
        for (SynergyDefinition d : cat.definitions()) {
            say(c, " - " + d.id() + (d.devOnly() ? " [dev_only]" : "") + ": " + d.effects().size() + " effect(s)");
        }
        return cat.size();
    }

    private static int validate(CommandContext<CommandSourceStack> c) {
        SynergyCatalog cat = RelicSynergies.catalog();
        if (cat.problems().isEmpty()) say(c, "Relic synergies: OK (" + cat.size() + ")");
        else cat.problems().forEach(p -> fail(c, "Relic synergy problem: " + p));
        RelicRewards.Catalog rewards = RelicRewards.catalog();
        if (rewards.problems().isEmpty()) say(c, "Relic rewards: OK (" + rewards.rules().size() + ")");
        else rewards.problems().forEach(p -> fail(c, "Relic reward problem: " + p));
        return cat.problems().isEmpty() && rewards.problems().isEmpty() ? 1 : 0;
    }

    private static int inspect(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        RelicService.Evaluation eval = RelicService.evaluate(player);
        SynergyResult r = eval.synergy();
        say(c, "Relic synergies of " + player.getGameProfile().getName() + ":");
        RelicSynergies.describe(r).forEach(line -> say(c, " " + line));
        RelicRuntime rt = RelicService.runtime(player);
        say(c, " cache: " + rt.synergy.evaluations() + " evaluations, " + rt.synergy.hits() + " hits; applied matches: "
                + (r.equals(rt.synergyApplied) ? "yes" : "no (refresh pending)"));
        return r.active().size();
    }

    private static int rules(CommandContext<CommandSourceStack> c, int rounds) {
        SynergyRulesCheck.Report r = SynergyRulesCheck.run(20260412L, rounds);
        r.failures().forEach(f -> fail(c, "Relic synergy rule failed: " + f));
        if (r.ok()) say(c, "Relic synergy rules: OK (" + r.checks() + " checks)");
        return r.ok() ? 1 : 0;
    }

    private static int sim(CommandContext<CommandSourceStack> c, long seed, int players, int steps) {
        // roda na thread do servidor: limita o trabalho total para nunca chegar perto do watchdog (max-tick-time)
        if ((long) players * steps > MAX_SIM_WORK) {
            fail(c, "Relic synergy simulation: players x steps must be at most " + MAX_SIM_WORK + " (use tools/relic_synergy/run.sh for bigger runs)");
            return 0;
        }
        // mistura realista: catalogo com condicoes de mundo, trocas raras de equipamento, mundo mudando as vezes
        SynergySimulation.Report r = SynergySimulation.run(seed, players, steps, 64, 4, 0.01, 0.2);
        say(c, "Relic synergy simulation: " + r.describe());
        r.failures().stream().limit(10).forEach(f -> fail(c, "Relic synergy simulation failed: " + f));
        return r.ok() ? 1 : 0;
    }

    private static int rewards(CommandContext<CommandSourceStack> c) {
        RelicRewards.Catalog cat = RelicRewards.catalog();
        say(c, "Relic rewards: " + cat.rules().size() + " loaded, " + cat.problems().size() + " refused");
        for (RelicRewards.Rule r : cat.rules()) {
            say(c, " - " + r.id() + (r.devOnly() ? " [dev_only]" : "") + ": " + r.source().type() + r.source().id().map(id -> " " + id).orElse("")
                    + " -> " + r.relic().map(ResourceLocation::toString).orElseGet(() -> "pool " + r.pool().orElseThrow())
                    + String.format(Locale.ROOT, " (%.0f%%)", r.chance() * 100));
        }
        return cat.rules().size();
    }

    private static int testReward(CommandContext<CommandSourceStack> c, ServerPlayer player) {
        ResourceLocation id = ResourceLocationArgument.getId(c, "rule");
        Optional<RelicRewards.Rule> rule = RelicRewards.rule(id);
        if (rule.isEmpty()) {
            fail(c, "Unknown relic reward rule: " + id);
            return 0;
        }
        Optional<RelicDefinition> got = RelicRewards.fire(player, rule.get(), true);
        if (got.isEmpty()) fail(c, "Relic reward " + id + ": nothing granted (empty pool?)");
        else say(c, "Relic reward " + id + ": granted " + got.get().id() + " to " + player.getGameProfile().getName());
        return got.isPresent() ? 1 : 0;
    }

    // ------------------------------------------------------------------ probe de integracao (servidor dedicado)

    private static final String FIXTURES = "respectcraft:dev/synergy/";

    private static int probe(CommandContext<CommandSourceStack> c) {
        if (!RelicConfig.synergyDevFixtures() || RelicSynergies.catalog().get("respectcraft:dev/pair_cinder_ember") == null) {
            say(c, "Relic synergy probe: skipped (dev fixtures disabled or synergy_dev pack missing)");
            return 1;
        }
        List<String> problems = new ArrayList<>();
        int[] checks = {0};
        ServerPlayer fake = net.neoforged.neoforge.common.util.FakePlayerFactory.get(c.getSource().getServer().overworld(), PROBE);
        try {
            runProbe(fake, problems, checks);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.error("Relic synergy probe crashed", e);
            problems.add("crashed: " + e);
        } finally {
            wipe(fake);
        }
        if (modifiers(fake, "").size() != 0) problems.add("synergy modifiers left on the probe player after cleanup");
        problems.forEach(p -> fail(c, "Relic synergy probe failed: " + p));
        if (problems.isEmpty()) say(c, "Relic synergy probe: OK (" + (checks[0] + 1) + " checks)");
        return problems.isEmpty() ? 1 : 0;
    }

    private static void runProbe(ServerPlayer fake, List<String> problems, int[] checks) {
        wipe(fake);
        UUID blade = grant(fake, "cinder_blade"), charm = grant(fake, "ember_charm"), ward = grant(fake, "frost_ward"), buckler = grant(fake, "oak_buckler");
        check(blade != null && charm != null && ward != null && buckler != null, "fixture relics granted to the vault", problems, checks);
        if (problems.size() > 0) return;

        // 1) par primaria + secundaria; categoria ainda nao (uma defesa so)
        equip(fake, blade, 0, problems, checks);
        equip(fake, charm, RelicSlotCategory.SECONDARY.first, problems, checks);
        SynergyResult r = RelicService.evaluate(fake).synergy();
        check(r.isActive("respectcraft:dev/pair_cinder_ember"), "pair synergy active with blade (primary I) + flame charm (secondary i): " + r.active(), problems, checks);
        if (!r.isActive("respectcraft:dev/pair_cinder_ember")) problems.add("diagnostics: " + diagnose(fake));
        check(!r.isActive("respectcraft:dev/category_bulwark"), "category synergy off with no defense relic", problems, checks);
        check(near(r.statBonus(0, "edge"), 0.10), "stat synergy on the blade's edge = 0.10, got " + r.statBonus(0, "edge"), problems, checks);
        check(near(amount(fake, "minecraft:generic.attack_damage"), 1.0), "one attack_damage synergy modifier of +1", problems, checks);
        check(!r.isActive("respectcraft:dev/trinity"), "distinct-3 synergy off with two flame relics", problems, checks);

        // 2) duas defesas: categoria, empilhamento com retorno decrescente + teto suave, tres distintas, NOT (madeira)
        equip(fake, ward, 1, problems, checks);
        r = RelicService.evaluate(fake).synergy();
        check(r.isActive("respectcraft:dev/without_wood"), "NOT/ANY synergy active while no wood relic is equipped", problems, checks);
        equip(fake, buckler, RelicSlotCategory.SECONDARY.first + 1, problems, checks);
        r = RelicService.evaluate(fake).synergy();
        check(r.isActive("respectcraft:dev/category_bulwark"), "category synergy active with two defense relics: " + r.active(), problems, checks);
        check(r.isActive("respectcraft:dev/trinity"), "distinct-3 synergy active with flame + frost + wood", problems, checks);
        check(!r.isActive("respectcraft:dev/without_wood"), "NOT/ANY synergy off once a wood relic is equipped", problems, checks);
        check(near(amount(fake, "minecraft:generic.armor"), 2.0), "one armor synergy modifier of +2, got " + amount(fake, "minecraft:generic.armor"), problems, checks);
        check(near(amount(fake, "minecraft:generic.movement_speed"), 0.055),
                "diminishing + soft cap: 0.04 + 0.04*0.5 = 0.06 -> 0.05 + 0.01*0.5 = 0.055, got " + amount(fake, "minecraft:generic.movement_speed"), problems, checks);
        check(!r.isActive("respectcraft:dev/attribute_focus"), "attribute synergy off at base intelligence (3)", problems, checks);
        check(!r.isActive("respectcraft:dev/health_last_stand"), "health synergy off at full health", problems, checks);

        // 2b) condicao de mundo (vida abaixo de 50%): resultado dinamico, sem cache. A troca passa pelo handler REAL do tick
        // do jogador (RelicService.onPlayerTick, o mesmo que o barramento chama a cada 10 ticks), nao por refreshModifiers.
        float health = fake.getHealth();
        fake.setHealth(fake.getMaxHealth() * 0.25F);
        playerTick(fake);
        SynergyResult low = RelicService.evaluate(fake).synergy();
        check(low.isActive("respectcraft:dev/health_last_stand") && low.dynamic(), "health synergy active below 50% health (dynamic result)", problems, checks);
        check(near(amount(fake, "minecraft:generic.armor_toughness"), 2.0), "player tick handler applied armor_toughness +2 at low health", problems, checks);
        fake.setHealth(health);
        playerTick(fake);
        check(near(amount(fake, "minecraft:generic.armor_toughness"), 0.0), "player tick handler removed armor_toughness at full health", problems, checks);

        // 3) ticks e recalculos repetidos nao duplicam nada
        int before = modifiers(fake, "").size();
        playerTick(fake);
        playerTick(fake);
        RelicService.refreshModifiers(fake);
        check(modifiers(fake, "").size() == before, "two player ticks and a refresh keep " + before + " synergy modifiers (no duplicates)", problems, checks);
        check(before == r.attributes().size(), "one modifier per (attribute, operation): " + before + " vs " + r.attributes().size(), problems, checks);

        // 4) reload do catalogo (versao nova = cache invalido) e "reconexao" (estado transitorio zerado) dao o mesmo resultado
        RelicSynergies.rebuild();
        SynergyResult reloaded = RelicService.evaluate(fake).synergy();
        check(reloaded.equals(r), "same result after the catalog is rebuilt", problems, checks);
        // reconexao: estado transitorio zerado e modificadores de sinergia tirados, depois os handlers REAIS de login e
        // respawn (chamados direto, sem postar no barramento, para nao acionar ouvintes de outros mods com um jogador falso)
        RelicRuntime rt = RelicService.runtime(fake);
        rt.synergy.invalidate();
        rt.synergyApplied = SynergyResult.NONE;
        stripSynergyModifiers(fake);
        check(modifiers(fake, "").isEmpty(), "synergy modifiers stripped before the login handler", problems, checks);
        RelicService.onLogin(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(fake));
        check(modifiers(fake, "").size() == before, "login handler restores the same " + before + " synergy modifiers", problems, checks);
        stripSynergyModifiers(fake);
        RelicService.onRespawn(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(fake, false));
        check(modifiers(fake, "").size() == before, "respawn handler restores the same " + before + " synergy modifiers", problems, checks);
        check(RelicService.evaluate(fake).synergy().equals(r), "same synergy result after login/respawn", problems, checks);

        // 5) desequipar remove: categoria some com uma defesa a menos; tudo some sem reliquias
        RelicService.unequip(fake, 1);
        r = RelicService.evaluate(fake).synergy();
        check(!r.isActive("respectcraft:dev/category_bulwark"), "category synergy off after unequipping one defense relic", problems, checks);
        check(near(amount(fake, "minecraft:generic.armor"), 0.0), "armor synergy modifier removed after unequip", problems, checks);
        for (int s = 0; s < RelicRules.EQUIP_SLOTS; s++) if (!RelicService.get(fake).equipped(s).isEmpty()) RelicService.unequip(fake, s);
        check(RelicService.evaluate(fake).synergy().active().isEmpty(), "no synergy with nothing equipped", problems, checks);
        check(modifiers(fake, "").isEmpty(), "no synergy modifier with nothing equipped", problems, checks);
    }

    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-6; }

    /** Um tick de reavaliacao pelo handler real (so roda quando tickCount e multiplo de 10, como no jogo). */
    private static void playerTick(ServerPlayer fake) {
        fake.tickCount = (fake.tickCount / 10 + 1) * 10;
        RelicService.onPlayerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(fake));
    }

    /** Tira os modificadores de sinergia do jogador, como numa sessao nova (atributos nao persistem os transitorios). */
    private static void stripSynergyModifiers(ServerPlayer fake) {
        for (Holder<Attribute> h : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
            AttributeInstance inst = fake.getAttribute(h);
            if (inst == null) continue;
            for (AttributeModifier m : List.copyOf(inst.getModifiers())) {
                if (m.id().getNamespace().equals(RespectCraft.MOD_ID) && m.id().getPath().startsWith(RelicSynergies.MODIFIER_PREFIX)) inst.removeModifier(m.id());
            }
        }
    }

    private static void check(boolean ok, String what, List<String> problems, int[] checks) {
        checks[0]++;
        if (!ok) problems.add(what);
    }

    /** Entrada e saida do motor sem cache, para explicar uma falha do probe no log do CI. */
    private static String diagnose(ServerPlayer fake) {
        RelicService.Evaluation eval = RelicService.evaluate(fake);
        RelicSynergies.Active a = RelicSynergies.active();
        RelicContext ctx = new PlayerRelicContext(fake, eval.equipped, null, eval.moving, null);
        com.respectcraft.relic.synergy.SynergySnapshot snap = RelicSynergies.snapshot(eval.equipped, eval.attributes, ctx.element());
        StringBuilder b = new StringBuilder("catalog=").append(a.catalog().size()).append(" equipped=").append(eval.equipped.size());
        for (com.respectcraft.relic.synergy.SynergyMember m : snap.members()) {
            b.append(" [").append(m.slot()).append(' ').append(m.role()).append(' ').append(m.relic()).append(" dev=").append(m.devOnly())
                    .append(" class=").append(m.classification()).append(" tags=").append(m.tags()).append(']');
        }
        SynergyResult raw = com.respectcraft.relic.synergy.SynergyEngine.evaluate(a.catalog(), snap, RelicSynergies.externals(a.externals(), ctx));
        b.append(" raw=").append(raw.active()).append(" defs=");
        for (SynergyDefinition d : a.catalog().definitions()) b.append(d.id()).append(d.devOnly() ? "(dev)" : "").append(' ');
        return b.toString();
    }

    private static UUID grant(ServerPlayer fake, String name) {
        RelicDefinition def = Relics.get(ResourceLocation.parse(FIXTURES + name));
        if (def == null) return null;
        RelicService.giveNew(fake, def, 1, "synergy_probe");
        for (ItemStack s : RelicService.get(fake).storage()) {
            RelicInstance r = RelicItems.instance(s);
            if (r != null && r.definition().equals(def.id())) return r.instanceId(); // fixtures sao unique: uma copia de cada
        }
        return null;
    }

    private static void equip(ServerPlayer fake, UUID id, int slot, List<String> problems, int[] checks) {
        RelicRules.Result res = RelicService.equip(fake, id, slot);
        check(res.ok(), "equip into slot " + (slot + 1) + ": " + res, problems, checks);
    }

    /** Soma dos modificadores de sinergia num atributo. */
    private static double amount(ServerPlayer p, String attribute) {
        double total = 0;
        for (AttributeModifier m : modifiers(p, attribute)) total += m.amount();
        return total;
    }

    /** Modificadores de sinergia do jogador ({@code attribute} vazio = todos). */
    private static List<AttributeModifier> modifiers(ServerPlayer p, String attribute) {
        List<AttributeModifier> out = new ArrayList<>();
        for (Holder<Attribute> h : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
            if (!attribute.isEmpty() && !h.is(ResourceLocation.parse(attribute))) continue;
            AttributeInstance inst = p.getAttribute(h);
            if (inst == null) continue;
            for (AttributeModifier m : inst.getModifiers()) {
                if (m.id().getNamespace().equals(RespectCraft.MOD_ID) && m.id().getPath().startsWith(RelicSynergies.MODIFIER_PREFIX)) out.add(m);
            }
        }
        return out;
    }

    /** Esvazia o jogador falso (o FakePlayerFactory reaproveita a entidade entre execucoes). */
    private static void wipe(ServerPlayer fake) {
        RelicLoadout l = RelicService.get(fake);
        for (int s = 0; s < RelicRules.EQUIP_SLOTS; s++) l.equipped[s] = ItemStack.EMPTY;
        l.storage.clear();
        l.pending.clear();
        RelicService.runtime(fake).synergy.invalidate();
        RelicService.refreshModifiers(fake);
    }
}
