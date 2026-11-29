package com.respectcraft.dimension.timewarp;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationProcessor;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Anomalous Pocket Watch ({@code respectcraft:anomalous_pocket_watch}, Etapa 4.15.6): o artefato de entrada e saida
 * do Time Warp, no lugar do relogio vanilla. Modelo, textura, animacoes e exibicao sao os assets do dono
 * ({@code geo|animations|textures/item/anomalous_pocket_watch}, {@code models/item/...}), sem mudanca.
 *
 * <p><b>Uso:</b> segurar o botao de usar. O servidor ({@link TimeWarpTravel}) aceita ou recusa (dimensao, cooldown,
 * viagem em curso); aceito, o item fica "em uso" e o servidor conta {@code chargeTicks} (60) ticks proprios, sem
 * prolongar nada. Soltar, trocar de item ou qualquer interrupcao = cancelado.
 *
 * <p><b>Animacoes</b> (nomes exatos do arquivo): controlador {@code hands} sempre em {@code idle} (ponteiros e
 * engrenagens); controlador {@code watch} (depois, entao manda nos ossos em comum) parado em {@code closed}, com os
 * gatilhos do servidor {@code activate} = {@code open} (0,8 s) e entao {@code temporal_error} em laco a 1,36x (os 2,2 s
 * restantes cobrem o clip inteiro de 3 s), e {@code close} (0,6 s) no cancelamento e na conclusao. Gatilhos pelo
 * GeckoLib ({@code triggerAnim}), vistos por quem acompanha o jogador.
 */
public class AnomalousPocketWatchItem extends Item implements GeoItem {
    public static final String CLOSED = "animation.pocket_watch.closed";
    public static final String OPEN = "animation.pocket_watch.open";
    public static final String IDLE = "animation.pocket_watch.idle";
    public static final String TEMPORAL_ERROR = "animation.pocket_watch.temporal_error";
    public static final String CLOSE = "animation.pocket_watch.close";
    public static final String WATCH_CONTROLLER = "watch";
    public static final String TRIGGER_ACTIVATE = "activate";
    public static final String TRIGGER_CLOSE = "close";
    /** Velocidade do {@code temporal_error} depois do {@code open}: 3,0 s de clip em 2,2 s (60 ticks no total). */
    public static final double TEMPORAL_ERROR_SPEED = TimeWarpRules.temporalErrorSpeed(60, 0.8, 3.0);

    private static final RawAnimation REST = RawAnimation.begin().thenLoop(CLOSED);
    private static final RawAnimation HANDS = RawAnimation.begin().thenLoop(IDLE);
    private static final RawAnimation ACTIVATE = RawAnimation.begin().then(OPEN, Animation.LoopType.PLAY_ONCE).thenLoop(TEMPORAL_ERROR);
    private static final RawAnimation CLOSING = RawAnimation.begin().thenPlay(CLOSE);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public AnomalousPocketWatchItem(Properties properties) {
        super(properties);
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            if (!TimeWarpTravel.beginCharge(sp, stack)) return InteractionResultHolder.fail(stack);
            GeoItem.getOrAssignId(stack, (ServerLevel) level);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (entity instanceof ServerPlayer sp) TimeWarpTravel.chargeTick(sp, stack);
    }

    /** Todo fim de uso (soltar, trocar de item, morrer, teleporte): cancela se a carga ainda estava em curso. */
    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (entity instanceof ServerPlayer sp) TimeWarpTravel.cancelCharge(sp, stack);
    }

    /** Gatilho GeckoLib no servidor (quem acompanha o jogador ve; o proprio jogador tambem). */
    static void trigger(ServerPlayer player, ItemStack stack, String trigger) {
        if (!(stack.getItem() instanceof AnomalousPocketWatchItem watch)) return;
        long id = GeoItem.getOrAssignId(stack, player.serverLevel());
        watch.triggerAnim(player, id, WATCH_CONTROLLER, trigger);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "hands", 0, state -> state.setAndContinue(HANDS)));
        AnimationController<AnomalousPocketWatchItem> watch = new AnimationController<>(this, WATCH_CONTROLLER, 2,
                state -> state.setAndContinue(REST));
        watch.triggerableAnim(TRIGGER_ACTIVATE, ACTIVATE).triggerableAnim(TRIGGER_CLOSE, CLOSING);
        watch.setAnimationSpeedHandler(item -> {
            AnimationProcessor.QueuedAnimation current = watch.getCurrentAnimation();
            return current != null && TEMPORAL_ERROR.equals(current.animation().name()) ? TEMPORAL_ERROR_SPEED : 1.0;
        });
        controllers.add(watch);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** Renderizador GeckoLib so no cliente (a classe do cliente nunca carrega no servidor dedicado). */
    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(com.respectcraft.client.timewarp.PocketWatchRendering.provider());
    }
}
