package com.respectcraft.relic.forge;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.respectcraft.RespectCraft;
import com.respectcraft.fx.ForgeFusionFx;
import com.respectcraft.network.ForgeNetworking;
import com.respectcraft.registry.ModAttachments;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicItems;
import com.respectcraft.relic.RelicLoadout;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicService;
import com.respectcraft.relic.Relics;
import com.respectcraft.relic.forge.block.ArcaneForgeBlock;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.block.ArcaneForgeMenu;
import dev.calamidade_awakening.api.v1.Effects;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * {@code /respectcraft forge verify <pos>} (permissao 2; revisao de QA da Etapa 4.18.3): teste no servidor dedicado
 * (teste de fumaca, sem cliente grafico) do caminho REAL da bancada e da apresentacao, com dois jogadores falsos
 * ({@link FakePlayer}) e uma bancada colocada em {@code pos} e removida no fim (precisa de duas posicoes livres: pos e a
 * de cima).
 *
 * <ul>
 *   <li><b>pulo</b>: outro jogador nao pula; quem confirmou pula; o efeito Calamidade para; pular duas vezes nao faz nada;</li>
 *   <li><b>quebra</b>: quebrar a bancada no meio da cena para o efeito na hora;</li>
 *   <li><b>recarga</b>: NBT salvo em {@code FUSING} volta como {@code COMPLETED} sem efeito; previa salva volta
 *       {@code CANCELLED} sem cena ({@link ArcaneForgeBlockEntity#recoverAfterLoad});</li>
 *   <li><b>transacao</b>: previa e confirmacao pelo {@link ForgeService#handle} (o mesmo dos pacotes) com copias novas no
 *       acervo do jogador falso; confere acervo, diario, cena montada a partir das copias, confirmacao repetida, pulo
 *       recusado a outro jogador, clique sem Shift que nao pula, e que o pulo nao muda o acervo.</li>
 * </ul>
 *
 * <p>A transacao usa a primeira receita carregada (criacao antes de evolucao, depois pelo id) que planeja com copias
 * novas das definicoes que ela mesma pede: nenhum id de reliquia ou receita no codigo. Sem nenhuma receita assim, essa
 * parte e pulada e o relatorio diz isso. Os jogadores falsos nao sao salvos; o acervo e o diario deles sao zerados antes
 * e depois.
 */
public final class ForgeVerify {
    private ForgeVerify() {}

    private static final UUID A = new UUID(0x52437646L, 0x56455249L), B = new UUID(0x52437646L, 0x56455250L);

    static int run(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerLevel level = c.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos").immutable();
        List<String> problems = new ArrayList<>();
        List<String> ran = new ArrayList<>();
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            c.getSource().sendFailure(Component.literal("Arcane Forge verify: " + pos.toShortString() + " and the block above must be air"));
            return 0;
        }
        FakePlayer a = FakePlayerFactory.get(level, new GameProfile(A, "rc_forge_verify_a"));
        FakePlayer b = FakePlayerFactory.get(level, new GameProfile(B, "rc_forge_verify_b"));
        try {
            reset(a);
            reset(b);
            presentation(level, pos, problems, ran);
            transaction(level, pos, a, b, problems, ran);
        } catch (RuntimeException e) {
            problems.add("exception " + e);
            RespectCraft.LOGGER.error("Arcane Forge verify threw", e);
        } finally {
            clear(level, pos);
            reset(a);
            reset(b);
        }
        if (!problems.isEmpty()) {
            for (String p : problems) c.getSource().sendFailure(Component.literal("Arcane Forge verify: " + p));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Arcane Forge verify: " + String.join(", ", ran) + " — OK"), false);
        return 1;
    }

    // ------------------------------------------------------------------ apresentacao (sem transacao)

    private static void presentation(ServerLevel level, BlockPos pos, List<String> problems, List<String> ran) {
        ForgeShow show = ForgeCommands.sampleShow(ForgeFusion.Family.ARCANE, ForgeFusion.Tier.STANDARD, A);
        ArcaneForgeBlockEntity be = place(level, pos);
        if (be == null) {
            problems.add("no block entity after placing the workstation");
            return;
        }
        // pulo
        Effects.Handle[] fx = new Effects.Handle[1];
        be.present(show, x -> fx[0] = ForgeFusionFx.start(level, x, show).orElse(null));
        expect(problems, be.phase() == ForgePhase.FUSING && show.equals(be.show()) && be.fxAlive(), "scene did not start (phase "
                + be.phase() + ", fx alive " + be.fxAlive() + ")");
        expect(problems, !be.canSkip(B) && !be.skip(B) && be.phase() == ForgePhase.FUSING && be.fxAlive(), "another player skipped the scene");
        expect(problems, be.canSkip(A) && be.skip(A) && be.phase() == ForgePhase.COMPLETED && !be.fxAlive()
                && (fx[0] == null || !fx[0].alive()), "the presenter could not skip, or the effect survived the skip");
        expect(problems, !be.skip(A) && be.phase() == ForgePhase.COMPLETED, "skip accepted twice");
        ran.add("skip");
        // quebra no meio da cena
        Effects.Handle[] fx2 = new Effects.Handle[1];
        be.present(show, x -> fx2[0] = ForgeFusionFx.start(level, x, show).orElse(null));
        expect(problems, fx2[0] != null && fx2[0].alive(), "scene effect did not start before the break");
        clear(level, pos);
        expect(problems, level.getBlockEntity(pos) == null, "block entity left after breaking the workstation");
        expect(problems, fx2[0] == null || !fx2[0].alive(), "scene effect still alive after the workstation broke");
        ran.add("break");
        // recarga: o NBT de uma bancada em FUSING volta como COMPLETED, com a mesma cena e sem efeito
        be = place(level, pos);
        if (be == null) {
            problems.add("no block entity after placing the workstation again");
            return;
        }
        be.present(show, x -> ForgeFusionFx.start(level, x, show).orElse(null));
        CompoundTag saved = be.saveWithoutMetadata(level.registryAccess());
        clear(level, pos);
        be = place(level, pos);
        if (be == null) {
            problems.add("no block entity for the reload check");
            return;
        }
        be.loadWithComponents(saved, level.registryAccess());
        expect(problems, be.phase() == ForgePhase.FUSING && show.equals(be.show()), "saved scene did not load (phase " + be.phase() + ")");
        be.recoverAfterLoad();
        expect(problems, be.phase() == ForgePhase.COMPLETED && show.equals(be.show()) && !be.fxAlive(),
                "reload of a running scene left phase " + be.phase() + ", fx alive " + be.fxAlive());
        // previa salva (sem operador, que nunca e salvo) volta cancelada e sem cena
        CompoundTag preview = saved.copy();
        preview.putInt("phase", ForgePhase.PREPARING.ordinal());
        preview.remove("show");
        clear(level, pos);
        be = place(level, pos);
        if (be == null) {
            problems.add("no block entity for the preview reload check");
            return;
        }
        be.loadWithComponents(preview, level.registryAccess());
        be.recoverAfterLoad();
        expect(problems, be.phase() == ForgePhase.CANCELLED && be.show() == null && be.operator() == null,
                "reload of a preview left phase " + be.phase());
        clear(level, pos);
        ran.add("reload");
    }

    // ------------------------------------------------------------------ transacao real (ForgeService.handle)

    private static void transaction(ServerLevel level, BlockPos pos, FakePlayer a, FakePlayer b, List<String> problems, List<String> ran) {
        List<ForgeRecipe> candidates = new ArrayList<>(ForgeRecipes.all());
        candidates.sort(Comparator.comparing((ForgeRecipe r) -> r.mode() == ForgeRecipe.Mode.CREATE ? 0 : 1)
                .thenComparing(r -> r.id().toString()));
        ForgeRecipe recipe = null;
        List<UUID> ids = null;
        ForgePlanner.Plan plan = null;
        List<String> refused = new ArrayList<>();
        for (ForgeRecipe r : candidates) {
            reset(a);
            List<UUID> copies = give(a, r);
            if (copies == null) continue;
            ForgePlanner.Plan p = ForgeService.plan(a, r, copies);
            if (p.ok()) {
                recipe = r;
                ids = copies;
                plan = p;
                break;
            }
            refused.add(r.id() + "=" + p.refusal());
        }
        if (recipe == null) {
            ran.add("transaction skipped (no loaded recipe plans with fresh copies" + (refused.isEmpty() ? "" : ": " + refused) + ")");
            return;
        }
        ArcaneForgeBlockEntity be = place(level, pos);
        if (be == null) {
            problems.add("no block entity for the transaction check");
            return;
        }
        String rid = recipe.id().toString();
        open(a, pos, -1.5);
        open(b, pos, 1.5);
        Map<UUID, RelicInstance> before = vault(a);
        ForgeService.handle(a, new ForgeNetworking.Request(pos, ForgeNetworking.ACTION_PREVIEW, rid, ids, 0L));
        expect(problems, A.equals(be.operator()) && be.phase() == ForgePhase.PREPARING, "preview did not take the workstation (phase "
                + be.phase() + ")");
        expect(problems, before.equals(vault(a)), "preview changed the vault");
        long digest = plan.digest();
        ForgeService.handle(a, new ForgeNetworking.Request(pos, ForgeNetworking.ACTION_CONFIRM, rid, ids, digest));
        Map<UUID, RelicInstance> after = vault(a);
        ForgeJournal journal = a.getData(ModAttachments.ARCANE_FORGE);
        expect(problems, journal.applied(digest) && journal.recent().size() == 1, "journal did not record the transaction");
        for (UUID id : plan.consumed()) expect(problems, !after.containsKey(id), "consumed copy #" + short8(id) + " still in the vault");
        for (UUID id : plan.retained()) expect(problems, after.containsKey(id), "retained copy #" + short8(id) + " left the vault");
        RelicInstance result = after.get(plan.result().instanceId());
        expect(problems, result != null && result.definition().equals(plan.result().definition()) && result.rolls().equals(plan.result().rolls())
                && result.xp() == plan.result().xp(), "result in the vault differs from the preview");
        expect(problems, after.size() == before.size() - plan.consumed().size() + (plan.newIdentity() ? 1 : 0),
                "vault size " + before.size() + " -> " + after.size() + " (consumed " + plan.consumed().size() + ")");
        // cena montada a partir das copias, depois do commit
        ForgeShow show = be.show();
        expect(problems, be.phase() == ForgePhase.FUSING && be.operator() == null && be.fxAlive(), "presentation did not start after the commit (phase "
                + be.phase() + ", fx alive " + be.fxAlive() + ")");
        if (show != null) {
            expect(problems, show.presenter().equals(A) && show.inputs().size() == ids.size()
                    && show.result().definition().equals(plan.result().definition())
                    && show.result().cosmeticSeed() == plan.result().cosmeticSeed(), "scene result or presenter differs from the commit");
            for (int k = 0; k < ids.size() && k < show.inputs().size(); k++) {
                RelicInstance copy = before.get(ids.get(k));
                ForgeShow.Piece piece = show.inputs().get(k);
                expect(problems, copy != null && piece.definition().equals(copy.definition()) && piece.cosmeticSeed() == copy.cosmeticSeed()
                        && piece.consumed() == plan.consumed().contains(ids.get(k)), "scene piece " + k + " does not match the copy");
            }
        } else {
            problems.add("no scene after the commit");
        }
        // confirmacao repetida: nada muda
        ForgeService.handle(a, new ForgeNetworking.Request(pos, ForgeNetworking.ACTION_CONFIRM, rid, ids, digest));
        expect(problems, after.equals(vault(a)) && a.getData(ModAttachments.ARCANE_FORGE).recent().size() == 1, "repeated confirmation changed something");
        // pulo: outro jogador (pacote e Shift + clique), clique sem Shift de quem confirmou, depois Shift + clique dele
        ForgeService.handle(b, new ForgeNetworking.Request(pos, ForgeNetworking.ACTION_SKIP, "", List.of(), 0L));
        b.setShiftKeyDown(true);
        boolean bClick = ForgeService.skipByClick(b, be);
        b.setShiftKeyDown(false);
        expect(problems, !bClick && be.phase() == ForgePhase.FUSING && be.fxAlive(), "another player skipped the real presentation");
        a.setShiftKeyDown(false);
        expect(problems, !ForgeService.skipByClick(a, be) && be.phase() == ForgePhase.FUSING, "a plain click skipped the presentation");
        a.setShiftKeyDown(true);
        boolean aClick = ForgeService.skipByClick(a, be);
        a.setShiftKeyDown(false);
        expect(problems, aClick && be.phase() == ForgePhase.COMPLETED && !be.fxAlive(), "Shift + click of the presenter did not skip");
        expect(problems, after.equals(vault(a)), "skipping changed the vault");
        clear(level, pos);
        ran.add("transaction " + rid + " (consumed " + plan.consumed().size() + ", retained " + plan.retained().size() + ")");
    }

    /** Uma copia nova por entrada da receita, da definicao que a entrada pede; null = alguma entrada sem definicao carregada. */
    @Nullable
    private static List<UUID> give(FakePlayer player, ForgeRecipe recipe) {
        List<UUID> ids = new ArrayList<>();
        for (ForgeRecipe.Input input : recipe.inputs()) {
            ResourceLocation id = input.requirement().relic().orElse(null);
            RelicDefinition def = id == null ? null : Relics.get(id);
            if (def == null) return null;
            Map<UUID, RelicInstance> before = vault(player);
            if (RelicService.giveNew(player, def, 1, "forge_verify") != 1) return null;
            UUID added = null;
            for (Map.Entry<UUID, RelicInstance> e : vault(player).entrySet()) {
                if (!before.containsKey(e.getKey()) && e.getValue().definition().equals(id)) added = e.getKey();
            }
            if (added == null) return null;
            ids.add(added);
        }
        return ids;
    }

    private static Map<UUID, RelicInstance> vault(FakePlayer player) {
        RelicLoadout l = RelicService.get(player);
        Map<UUID, RelicInstance> out = new LinkedHashMap<>();
        for (ItemStack s : l.storage()) {
            RelicInstance r = RelicItems.instance(s);
            if (r != null) out.put(r.instanceId(), r);
        }
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicInstance r = RelicItems.instance(l.equipped(k));
            if (r != null) out.put(r.instanceId(), r);
        }
        return out;
    }

    private static void open(FakePlayer player, BlockPos pos, double dz) {
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5 + dz);
        player.containerMenu = new ArcaneForgeMenu(0, player.getInventory(), pos);
    }

    private static void reset(FakePlayer player) {
        player.setShiftKeyDown(false);
        player.containerMenu = player.inventoryMenu;
        player.setData(ModAttachments.RELICS, new RelicLoadout());
        player.setData(ModAttachments.ARCANE_FORGE, new ForgeJournal());
        player.setData(ModAttachments.ARCANE_FORGE_SESSION, new ForgeService.Session());
    }

    @Nullable
    private static ArcaneForgeBlockEntity place(ServerLevel level, BlockPos pos) {
        BlockState state = ArcaneForge.BLOCK.get().defaultBlockState().setValue(ArcaneForgeBlock.FACING, Direction.SOUTH);
        level.setBlock(pos, state.setValue(ArcaneForgeBlock.HALF, DoubleBlockHalf.LOWER), 3);
        level.setBlock(pos.above(), state.setValue(ArcaneForgeBlock.HALF, DoubleBlockHalf.UPPER), 3);
        return level.getBlockEntity(pos) instanceof ArcaneForgeBlockEntity be ? be : null;
    }

    private static void clear(ServerLevel level, BlockPos pos) {
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    private static void expect(List<String> problems, boolean ok, String what) {
        if (!ok) problems.add(what);
    }

    private static String short8(UUID id) {
        return id.toString().substring(0, 8);
    }
}
