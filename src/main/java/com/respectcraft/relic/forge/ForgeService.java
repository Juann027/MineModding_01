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
        // Etapa 4.18.3 (revisao de QA): quem confirmou pula a cinematica com Shift + clique na bancada durante a
        // sequencia longa (nada mais muda). O clique comum abre o menu, como para qualquer outro jogador.
        if (skipByClick(player, be)) return;
        if (be.phase().resting() && be.operator() == null) be.setPhase(ForgePhase.INTERACT);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new ArcaneForgeMenu(id, inv, pos),
                Component.translatable("container.respectcraft.arcane_forge")), buf -> buf.writeBlockPos(pos));
        player.getData(ModAttachments.ARCANE_FORGE_SESSION).pos = pos;
        // Acervo atualizado na abertura (uma vez): a tela filtra os candidatos com ele.
        RelicService.syncOwner(player);
        sendStatus(player, be);
    }

    /** Clique na bancada que pula a cena ({@link ForgeFusion#clickSkips}); devolve se pulou. */
    public static boolean skipByClick(ServerPlayer player, ArcaneForgeBlockEntity be) {
        boolean presenter = be.show() != null && be.show().presenter().equals(player.getUUID());
        return ForgeFusion.clickSkips(be.phase(), presenter, player.isShiftKeyDown()) && be.skip(player.getUUID());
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
            case ForgeNetworking.ACTION_SKIP -> {
                if (be.skip(player.getUUID())) RespectCraft.LOGGER.debug("Arcane Forge cinematic skipped at {}", pos.toShortString());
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
        // Etapa 4.18.3: a cena (so aparencia) sai ANTES do commit, porque as copias consumidas somem dele.
        // Codigo de apresentacao nunca pode impedir um commit valido: falhou, a cena cai para o minimo (so o resultado).
        ForgeShow show;
        try {
            show = scene(player, recipe, plan, request.inputs(), result);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.warn("Arcane Forge: presentation for {} fell back to the minimal scene: {}", recipe.id(), e.toString());
            show = new ForgeShow(ForgeFusion.Family.ARCANE, ForgeFusion.Tier.SHORT, evolve, List.of(),
                    new ForgeShow.Piece(result.definition(), result.cosmeticSeed(), 0F, -1, false, evolve), player.getUUID());
        }
        RelicRules.Result applied = RelicService.applyForge(player, primary, evolve ? result : null, plan.consumed(), evolve ? null : result);
        if (!applied.ok()) {
            be.release(player.getUUID(), true);
            reply(player, pos, false, Component.translatable("forge.respectcraft.msg.not_found"), null);
            return;
        }
        journal.record(new ForgeJournal.Entry(plan.digest(), recipe.id(), result.instanceId(), plan.consumed(), now));
        be.release(player.getUUID(), false);
        // So depois do commit: o efeito Calamidade e a cena da bancada nunca decidem nem mudam o resultado.
        final ForgeShow scene = show;
        be.present(scene, b -> com.respectcraft.fx.ForgeFusionFx.start(player.serverLevel(), b, scene).orElse(null));
        RelicDefinition def = Relics.get(result.definition());
        Component name = def == null ? Component.literal(result.definition().toString()) : Component.translatable(def.translationKey());
        RespectCraft.LOGGER.info("Arcane Forge: {} applied {} at {} -> {} #{} (consumed {}, retained {})", player.getGameProfile().getName(),
                recipe.id(), pos.toShortString(), result.definition(), result.shortId(), plan.consumed().size(), plan.retained().size());
        reply(player, pos, true, Component.translatable(evolve ? "forge.respectcraft.msg.evolved" : "forge.respectcraft.msg.created", name),
                result.instanceId());
        sendStatus(player, be);
    }

    /**
     * Cena da apresentacao (Etapa 4.18.3): aparencia das pecas, familia e porte. Montada a partir das copias do proprio
     * jogador ANTES do commit; nao leva stats nem ids de copias e nao decide nada de gameplay.
     */
    static ForgeShow scene(ServerPlayer player, ForgeRecipe recipe, ForgePlanner.Plan plan, List<UUID> ids, RelicInstance result) {
        RelicLoadout l = RelicService.get(player);
        boolean evolve = recipe.mode() == ForgeRecipe.Mode.EVOLVE;
        RelicDefinition resultDef = Relics.get(result.definition());
        List<List<String>> tags = new ArrayList<>();
        if (resultDef != null) tags.add(resultDef.material().tags());
        List<ForgeShow.Piece> inputs = new ArrayList<>();
        for (int k = 0; k < ids.size() && inputs.size() < ForgeRecipe.MAX_INPUTS; k++) {
            RelicInstance inst = RelicItems.instance(RelicService.stackOf(l, ids.get(k)));
            if (inst == null) continue;
            RelicDefinition def = Relics.get(inst.definition());
            if (def != null) tags.add(def.material().tags());
            inputs.add(piece(def, inst, plan.consumed().contains(inst.instanceId()), evolve && k == recipe.primaryIndex()));
        }
        ForgeFusion.Family family = ForgeFusion.family(recipe.presentation().family().orElse(null), tags);
        ForgeFusion.Tier tier = ForgeFusion.tier(recipe.presentation().tier().orElse(null),
                resultDef == null ? null : resultDef.rarity().name());
        return new ForgeShow(family, tier, evolve, inputs, piece(resultDef, result, false, evolve), player.getUUID());
    }

    private static ForgeShow.Piece piece(@Nullable RelicDefinition def, RelicInstance inst, boolean consumed, boolean primary) {
        float quality = def == null ? 0F : (float) Math.max(0, Math.min(1, com.respectcraft.relic.RelicQuality.aggregate(def, inst.rolls())));
        int stage = def == null ? -1 : com.respectcraft.relic.RelicProgression.visualStage(def, inst);
        return new ForgeShow.Piece(inst.definition(), inst.cosmeticSeed(), quality, stage, consumed, primary);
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
        PacketDistributor.sendToPlayer(player, new ForgeNetworking.Status(be.getBlockPos(), status, be.phase().ordinal(),
                be.canSkip(player.getUUID())));
    }
}
