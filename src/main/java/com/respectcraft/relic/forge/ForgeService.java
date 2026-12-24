package com.respectcraft.relic.forge;

import com.respectcraft.RespectCraft;
import com.respectcraft.network.ForgeNetworking;
import com.respectcraft.registry.ModAttachments;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicItems;
import com.respectcraft.relic.RelicLoadout;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicService;
import com.respectcraft.relic.Relics;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.block.ArcaneForgeMenu;
import com.respectcraft.relic.forge.fusion.FusionProfile;
import com.respectcraft.relic.forge.fusion.FusionProfiles;
import com.respectcraft.relic.forge.fusion.FusionScene;
import com.respectcraft.relic.forge.fusion.FusionTimeline;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Unico dono das transacoes da Arcane Forge (Etapa 4.18.2). Servidor autoritativo: o cliente manda so intencoes com a
 * posicao da bancada, a receita e ids de copias; aqui tudo e conferido de novo (menu aberto daquela bancada, alcance,
 * limite de pedidos, receita, copias do acervo de QUEM PEDIU — {@code RelicService.stackOf} —, requisitos, protecao,
 * impressao da previa, confirmacao repetida, bancada ocupada).
 *
 * <p><b>Fluxo.</b> Abrir (clique na bancada) toca {@code interact}. Previa ({@code PREVIEW}): calcula o plano puro
 * ({@link ForgePlanner}) com o {@code serial} do diario, devolve a impressao e, se a bancada estiver livre, toma o
 * operador ({@code preparing} → {@code resonating}). Nada e reservado, movido nem gravado antes do commit: fechar, sair,
 * morrer, afastar-se, descarregar o chunk, parar o servidor ou quebrar a bancada so cancela a apresentacao.
 * Confirmar ({@code CONFIRM}): recalcula o plano; aplica so se a impressao for a mesma da previa, ainda nao aplicada e a
 * bancada nao estiver com outro jogador; o acervo muda em {@link RelicService#applyForge} e o diario registra no mesmo
 * tick. So depois a bancada toca {@code fusing} → {@code revealing} → {@code completed}: a apresentacao nunca decide o
 * resultado e nao pode remove-lo nem duplica-lo.
 *
 * <p>O menu K nao tem forja: sem a bancada (menu aberto, alcance) nenhum pedido passa.
 */
public final class ForgeService {
    private ForgeService() {}

    /** Alcance da bancada (blocos, do centro da metade de baixo). */
    public static final double RANGE = 6.0;
    /** Limite de pedidos por jogador: {@link #BURST} por {@link #WINDOW} ticks. */
    public static final int BURST = 8, WINDOW = 20;

    /** Estado transitorio do jogador (attachment sem save): bancada aberta e limitador. */
    public static final class Session {
        @Nullable BlockPos pos;
        long windowStart;
        int count;
    }

    // ------------------------------------------------------------------ abertura e ciclo de vida

    public static void open(ServerPlayer player, ArcaneForgeBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        if (player.isSpectator() || !inRange(player, pos)) return;
        if (be.phase().resting() && be.operator() == null) be.setPhase(ForgePhase.INTERACT);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new ArcaneForgeMenu(id, inv, pos),
                Component.translatable("container.respectcraft.arcane_forge")), buf -> buf.writeBlockPos(pos));
        player.getData(ModAttachments.ARCANE_FORGE_SESSION).pos = pos;
        // Acervo atualizado na abertura (uma vez): a tela filtra os candidatos com ele.
        RelicService.syncOwner(player);
        sendStatus(player, be);
    }

    /** Menu fechado (ou trocado): solta o operador e cancela a previa animada desta bancada. */
    public static void menuClosed(Player player, BlockPos pos) {
        if (!(player instanceof ServerPlayer sp)) return;
        Session session = sp.getData(ModAttachments.ARCANE_FORGE_SESSION);
        if (pos.equals(session.pos)) session.pos = null;
        if (sp.level().getBlockEntity(pos) instanceof ArcaneForgeBlockEntity be) be.release(sp.getUUID(), true);
    }

    public static boolean inRange(Player player, BlockPos pos) {
        return player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) <= RANGE * RANGE;
    }

    /** O jogador ainda opera esta bancada? (online, vivo, mesmo nivel, menu desta bancada aberto, no alcance). Vigia do BE. */
    public static boolean ownsWorkstation(ServerLevel level, UUID player, BlockPos pos) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(player);
        return p != null && p.isAlive() && !p.isSpectator() && p.level() == level && p.containerMenu instanceof ArcaneForgeMenu menu
                && menu.matches(pos) && inRange(p, pos);
    }

    // ------------------------------------------------------------------ pedidos

    public static void handle(ServerPlayer player, ForgeNetworking.Request request) {
        BlockPos pos = request.pos();
        if (!(player.containerMenu instanceof ArcaneForgeMenu menu) || !menu.matches(pos)
                || !(player.level().getBlockEntity(pos) instanceof ArcaneForgeBlockEntity be) || !inRange(player, pos)) {
            reply(player, pos, false, Component.translatable("forge.respectcraft.msg.not_open"), null);
            return;
        }
        if (!allow(player)) return;
        switch (request.action()) {
            case ForgeNetworking.ACTION_REFRESH -> sendStatus(player, be);
            case ForgeNetworking.ACTION_PREVIEW -> preview(player, be, request);
            case ForgeNetworking.ACTION_CONFIRM -> confirm(player, be, request);
            case ForgeNetworking.ACTION_CANCEL -> {
                be.release(player.getUUID(), true);
                sendStatus(player, be);
            }
            default -> { }
        }
    }

    private static boolean allow(ServerPlayer player) {
        Session s = player.getData(ModAttachments.ARCANE_FORGE_SESSION);
        long now = player.serverLevel().getGameTime();
        if (now - s.windowStart >= WINDOW || now < s.windowStart) {
            s.windowStart = now;
            s.count = 0;
        }
        return ++s.count <= BURST;
    }

    /** Plano do servidor para um pedido: copias resolvidas SO no acervo de quem pediu (id estranho = ingrediente ausente). */
    public static ForgePlanner.Plan plan(ServerPlayer player, @Nullable ForgeRecipe recipe, List<UUID> ids) {
        RelicLoadout l = RelicService.get(player);
        List<ForgePlanner.Slot> slots = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            RelicInstance inst = RelicItems.instance(RelicService.stackOf(l, id));
            slots.add(inst == null ? null : new ForgePlanner.Slot(Relics.get(inst.definition()), inst, RelicService.isEquipped(l, id)));
        }
        long serial = player.getData(ModAttachments.ARCANE_FORGE).serial();
        return ForgePlanner.plan(recipe, slots, serial, true, Relics::get, player.getGameProfile().getName());
    }

    @Nullable
    private static ForgeRecipe recipe(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : ForgeRecipes.get(rl);
    }

    private static void preview(ServerPlayer player, ArcaneForgeBlockEntity be, ForgeNetworking.Request request) {
        ForgeRecipe recipe = recipe(request.recipe());
        ForgePlanner.Plan plan = plan(player, recipe, request.inputs());
        PacketDistributor.sendToPlayer(player, previewPayload(player, be.getBlockPos(), request.recipe(), request.inputs(), plan));
        if (plan.ok() && be.claim(player.getUUID()) && !be.phase().needsOwner()) be.setPhase(ForgePhase.PREPARING);
        sendStatus(player, be);
    }

    static ForgeNetworking.Preview previewPayload(ServerPlayer player, BlockPos pos, String recipe, List<UUID> inputs, ForgePlanner.Plan plan) {
        Optional<com.respectcraft.network.RelicNetworking.RelicView> view = plan.ok()
                ? Optional.of(RelicService.view(RelicService.evaluate(player), plan.result())) : Optional.empty();
        return new ForgeNetworking.Preview(pos, recipe, inputs, plan.refusal().ordinal(), plan.input(), plan.detail().ordinal(), view,
                plan.newIdentity(), plan.consumed(), plan.retained(), plan.xpGained(), plan.levelBefore(), plan.levelAfter(),
                plan.overflow(), plan.digest());
    }

    private static void confirm(ServerPlayer player, ArcaneForgeBlockEntity be, ForgeNetworking.Request request) {
        BlockPos pos = be.getBlockPos();
        ForgeRecipe recipe = recipe(request.recipe());
        ForgeJournal journal = player.getData(ModAttachments.ARCANE_FORGE);
        if (journal.applied(request.digest())) {
            reply(player, pos, false, Component.translatable("forge.respectcraft.msg.already_applied"), null);
            return;
        }
        ForgePlanner.Plan plan = plan(player, recipe, request.inputs());
        if (!plan.ok()) {
            PacketDistributor.sendToPlayer(player, previewPayload(player, pos, request.recipe(), request.inputs(), plan));
            reply(player, pos, false, Component.translatable(plan.refusal().translationKey()), null);
            return;
        }
        if (plan.digest() != request.digest()) {
            // O acervo, a receita ou o diario mudaram depois da previa: mostra a previa nova e pede outra confirmacao.
            PacketDistributor.sendToPlayer(player, previewPayload(player, pos, request.recipe(), request.inputs(), plan));
            reply(player, pos, false, Component.translatable("forge.respectcraft.msg.stale"), null);
            return;
        }
        if (!be.claim(player.getUUID())) {
            reply(player, pos, false, Component.translatable("forge.respectcraft.msg.busy"), null);
            return;
        }
        RelicInstance result = plan.result();
        boolean evolve = recipe.mode() == ForgeRecipe.Mode.EVOLVE;
        long now = player.serverLevel().getGameTime();
        if (!evolve) {
            result = new RelicInstance(result.instanceId(), result.definition(), result.defVersion(), result.origin(), result.seed(),
                    result.cosmeticSeed(), result.rolls(), result.xp(), result.state(),
                    new RelicInstance.Acquisition("arcane_forge", now, player.getGameProfile().getName()), result.flags(),
                    result.specializations());
        }
        UUID primary = evolve ? request.inputs().get(recipe.primaryIndex()) : null;
        // 4.18.3: a aparencia dos ingredientes e lida ANTES do commit (as consumidas saem do acervo nele).
        List<FusionScene.Part> parts = sceneParts(player, request.inputs(), plan.consumed(), primary);
        RelicRules.Result applied = RelicService.applyForge(player, primary, evolve ? result : null, plan.consumed(), evolve ? null : result);
        if (!applied.ok()) {
            be.release(player.getUUID(), true);
            reply(player, pos, false, Component.translatable("forge.respectcraft.msg.not_found"), null);
            return;
        }
        journal.record(new ForgeJournal.Entry(plan.digest(), recipe.id(), result.instanceId(), plan.consumed(), now));
        be.release(player.getUUID(), false);
        FusionProfile profile = FusionProfiles.get(recipe.presentation().profile());
        FusionTimeline timeline = FusionTimeline.of(profile, recipe.presentation().scale(), parts.size());
        be.beginFusion(timeline, profile.id());
        be.setPhase(ForgePhase.FUSING);
        presentFusion(player, be, recipe, profile, timeline, parts, result, plan, evolve, now);
        RelicDefinition def = Relics.get(result.definition());
        Component name = def == null ? Component.literal(result.definition().toString()) : Component.translatable(def.translationKey());
        RespectCraft.LOGGER.info("Arcane Forge: {} applied {} at {} -> {} #{} (consumed {}, retained {})", player.getGameProfile().getName(),
                recipe.id(), pos.toShortString(), result.definition(), result.shortId(), plan.consumed().size(), plan.retained().size());
        reply(player, pos, true, Component.translatable(evolve ? "forge.respectcraft.msg.evolved" : "forge.respectcraft.msg.created", name),
                result.instanceId());
        sendStatus(player, be);
    }

    // ------------------------------------------------------------------ 4.18.3: cena da fusao (so apresentacao)

    /** Aparencia dos ingredientes, na ordem da receita. Evolucao: o primario tambem "entra" na convergencia (vira o resultado). */
    private static List<FusionScene.Part> sceneParts(ServerPlayer player, List<UUID> inputs, List<UUID> consumed, @Nullable UUID primary) {
        RelicLoadout l = RelicService.get(player);
        RelicService.Evaluation eval = RelicService.evaluate(player);
        List<FusionScene.Part> out = new ArrayList<>(inputs.size());
        for (UUID id : inputs) {
            RelicInstance inst = RelicItems.instance(RelicService.stackOf(l, id));
            if (inst == null) continue;
            out.add(part(eval, inst, consumed.contains(id) || id.equals(primary)));
        }
        return out;
    }

    private static FusionScene.Part part(RelicService.Evaluation eval, RelicInstance inst, boolean consumed) {
        com.respectcraft.network.RelicNetworking.RelicView v = RelicService.view(eval, inst);
        return new FusionScene.Part(inst.definition(), inst.cosmeticSeed(), v.quality(), v.visualStage(), consumed);
    }

    /**
     * Depois do commit: manda a cena a quem acompanha o chunk da bancada (todos veem a mesma fusao; nada vai por tick) e
     * publica {@link ForgePresentationEvent.FusionStarted}. Nada aqui muda o acervo.
     */
    private static void presentFusion(ServerPlayer player, ArcaneForgeBlockEntity be, ForgeRecipe recipe, FusionProfile profile,
                                      FusionTimeline timeline, List<FusionScene.Part> parts, RelicInstance result, ForgePlanner.Plan plan,
                                      boolean evolve, long now) {
        RelicService.Evaluation eval = RelicService.evaluate(player);
        com.respectcraft.network.RelicNetworking.RelicView view = RelicService.view(eval, result);
        FusionScene scene = new FusionScene(be.getBlockPos(), profile.id(), recipe.presentation().scale(), now, timeline,
                FusionScene.phaseOf(plan.digest()), parts, new FusionScene.Part(result.definition(), result.cosmeticSeed(), view.quality(),
                view.visualStage(), false), view.level(), evolve);
        PacketDistributor.sendToPlayersTrackingChunk(player.serverLevel(), new net.minecraft.world.level.ChunkPos(be.getBlockPos()),
                new ForgeNetworking.Scene(scene));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new ForgePresentationEvent.FusionStarted(player.serverLevel(), be, player,
                recipe, profile, scene));
    }

    // ------------------------------------------------------------------ respostas

    private static void reply(ServerPlayer player, BlockPos pos, boolean ok, Component message, @Nullable UUID result) {
        PacketDistributor.sendToPlayer(player, new ForgeNetworking.Result(pos, ok, message, Optional.ofNullable(result)));
    }

    /**
     * A fase ou o operador da bancada mudou: o estado vai a todos que estao com o menu DESTA bancada aberto (so na mudanca,
     * nunca por tick; percorre a lista de jogadores online, sem varrer o mundo).
     */
    public static void phaseChanged(ServerLevel level, ArcaneForgeBlockEntity be) {
        for (ServerPlayer p : level.players()) {
            if (p.containerMenu instanceof ArcaneForgeMenu menu && menu.matches(be.getBlockPos())) sendStatus(p, be);
        }
    }

    public static void sendStatus(ServerPlayer player, ArcaneForgeBlockEntity be) {
        UUID op = be.operator();
        int status = be.phase().presenting() ? 3 : op == null ? 0 : op.equals(player.getUUID()) ? 1 : 2;
        PacketDistributor.sendToPlayer(player, new ForgeNetworking.Status(be.getBlockPos(), status, be.phase().ordinal()));
    }
}
