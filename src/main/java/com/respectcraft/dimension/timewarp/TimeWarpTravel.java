package com.respectcraft.dimension.timewarp;

import com.respectcraft.RespectCraft;
import com.respectcraft.registry.ModAttachments;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Viagem pelo Anomalous Pocket Watch (Etapa 4.15.3, artefato trocado na 4.15.6), so no servidor. Segurar o botao de
 * usar com o relogio de bolso: {@link AnomalousPocketWatchItem#use} pede {@link #beginCharge} (recusa fora do
 * Overworld/Time Warp, sem a dimensao, em cooldown ou com viagem em curso), o item fica "em uso" e cada tick de uso
 * chega em {@link #chargeTick}; com {@code chargeTicks} (60) ticks de servidor o jogador viaja. Soltar o botao, trocar
 * de item, morrer ou sair = {@link #cancelCharge}. Animacoes do relogio (open -> temporal_error, close) e efeitos no
 * Calamidade_Awakening ({@link TimeWarpFx}) acompanham a carga. Overworld -> Time Warp e Time Warp -> Overworld.
 *
 * <p>Sem duplicacao: nada e criado nem consumido (o relogio fica com o jogador); um barco montado fica para tras
 * ({@code stopRiding}). Ativacao dupla: a carga zera antes do teleporte, {@code travelling} recusa a mesma viagem
 * duas vezes e o cooldown (relogio do mundo, gravado) recusa a proxima.
 *
 * <p><b>Sem relogio:</b> {@link #tickDrift} — parado e olhando reto para o ceu por 15 s no Time Warp (em terra, boiando
 * ou num barco; com respiracao aquatica enquanto boia), o jogador volta ao ponto onde
 * entrou (sem a escala 3,33), entao perder o relogio nunca prende ninguem e nunca vira viagem rapida de graca.
 */
public final class TimeWarpTravel {
    private TimeWarpTravel() {}

    static TimeWarpSession session(ServerPlayer p) { return p.getData(ModAttachments.TIME_WARP_SESSION); }

    static long now(ServerPlayer p) { return p.server.overworld().getGameTime(); }

    /** O relogio de bolso do mod (o vanilla nao viaja mais). */
    public static boolean isWatch(ItemStack stack) {
        return stack.getItem() instanceof AnomalousPocketWatchItem;
    }

    /** O jogador carrega um relogio de bolso em qualquer lugar do inventario (recuperacao sem relogio). */
    public static boolean hasWatch(ServerPlayer player) {
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isWatch(inv.getItem(i))) return true;
        return false;
    }

    /** Pedido de inicio da carga (uso aceito ou recusado com a mensagem do motivo). */
    static boolean beginCharge(ServerPlayer player, ItemStack stack) {
        if (player.isSpectator() || !TimeWarpConfig.clockTravel()) return false;
        boolean inWarp = TimeWarp.isIn(player);
        TimeWarpSession s = session(player);
        long now = now(player);
        if (!inWarp && player.level().dimension() != Level.OVERWORLD) {
            refuse(player, s, now, Component.translatable("message.respectcraft.time_warp.clock_still"));
            return false;
        }
        if (TimeWarp.level(player.server) == null) {
            refuse(player, s, now, Component.translatable("message.respectcraft.time_warp.missing"));
            return false;
        }
        int cooldown = TimeWarpConfig.cooldownTicks();
        if (!TimeWarpRules.cooldownOver(TimeWarp.lastTravel(player), now, cooldown)) {
            refuse(player, s, now, Component.translatable("message.respectcraft.time_warp.cooldown",
                    TimeWarpRules.cooldownLeftSeconds(TimeWarp.lastTravel(player), now, cooldown)));
            return false;
        }
        if (s.travelling) return false;
        s.chargeStart = now;
        s.lastUse = now;
        AnomalousPocketWatchItem.trigger(player, stack, AnomalousPocketWatchItem.TRIGGER_ACTIVATE);
        TimeWarpFx.startCharge(player, inWarp);
        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5F, inWarp ? 1.2F : 0.7F);
        return true;
    }

    /** Um tick de uso no servidor: barra de progresso e, com a carga completa, a viagem. */
    static void chargeTick(ServerPlayer player, ItemStack stack) {
        TimeWarpSession s = session(player);
        if (s.chargeStart < 0 || s.travelling) return;
        long now = now(player);
        s.lastUse = now;
        boolean inWarp = TimeWarp.isIn(player);
        int charge = TimeWarpConfig.chargeTicks();
        float progress = TimeWarpRules.chargeProgress(s.chargeStart, now, charge);
        if ((now - s.chargeStart) % 4 == 0) {
            player.displayClientMessage(Component.translatable(inWarp ? "message.respectcraft.time_warp.charge_out"
                    : "message.respectcraft.time_warp.charge_in", bar(progress)), true);
            player.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.25F, 0.6F + progress * 0.9F);
        }
        if (!TimeWarpRules.chargeComplete(s.chargeStart, now, charge)) return;
        s.resetCharge();
        TimeWarpFx.stopCharge(player);
        AnomalousPocketWatchItem.trigger(player, stack, AnomalousPocketWatchItem.TRIGGER_CLOSE);
        player.stopUsingItem();
        travel(player, inWarp, now);
    }

    /** Fim do uso antes da hora (soltar, trocar de item, morrer...): nada acontece, o relogio fecha. */
    static void cancelCharge(ServerPlayer player, ItemStack stack) {
        TimeWarpSession s = session(player);
        if (s.chargeStart < 0) return;
        long held = now(player) - s.chargeStart;
        s.resetCharge();
        TimeWarpFx.stopCharge(player);
        AnomalousPocketWatchItem.trigger(player, stack, AnomalousPocketWatchItem.TRIGGER_CLOSE);
        RespectCraft.LOGGER.info("RespectCraft Time Warp: {} pocket watch charge cancelled after {} of {} ticks",
                player.getGameProfile().getName(), held, TimeWarpConfig.chargeTicks());
        player.displayClientMessage(Component.translatable("message.respectcraft.time_warp.charge_cancelled"), true);
    }

    /** Logout/morte/troca de nivel no meio da carga: limpa a carga e os efeitos (sem gatilho de animacao). */
    public static void clearCharge(ServerPlayer player) {
        TimeWarpSession s = session(player);
        if (s.chargeStart >= 0) s.resetCharge();
        TimeWarpFx.stopCharge(player);
    }

    private static void travel(ServerPlayer player, boolean inWarp, long now) {
        TimeWarpSession s = session(player);
        s.travelling = true;
        try {
            double fromX = player.getX(), fromZ = player.getZ();
            net.minecraft.world.phys.Vec3 fromPos = player.position();
            net.minecraft.server.level.ServerLevel fromLevel = player.serverLevel();
            String fromDim = player.level().dimension().location().toString();
            TimeWarp.Arrival a = inWarp ? TimeWarp.exit(player) : TimeWarp.enter(player);
            if (a == null) {
                player.displayClientMessage(Component.translatable("message.respectcraft.time_warp.missing"), true);
                return;
            }
            TimeWarp.setLastTravel(player, now);
            player.getCooldowns().addCooldown(com.respectcraft.anomalous.AnomalousItems.POCKET_WATCH.get(), TimeWarpConfig.cooldownTicks());
            TimeWarpFx.departure(fromLevel, fromPos, inWarp);
            TimeWarpFx.arrival(player, inWarp);
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.6F, 0.5F);
            player.displayClientMessage(Component.translatable(inWarp ? "message.respectcraft.time_warp.arrived_out"
                    : (a.water() ? "message.respectcraft.time_warp.arrived_water" : "message.respectcraft.time_warp.arrived_land")), true);
            RespectCraft.LOGGER.info("RespectCraft Time Warp: {} {} ({} {} {}) -> {} {} ({})", player.getGameProfile().getName(),
                    inWarp ? "left" : "entered", fromDim, Math.round(fromX), Math.round(fromZ),
                    a.level().dimension().location(), a.block().toShortString(), a.note());
        } catch (RuntimeException e) {
            // Falha no meio: o jogador fica onde estava (teleporte nao aconteceu ou o vanilla ja o colocou inteiro no destino).
            RespectCraft.LOGGER.error("RespectCraft Time Warp travel failed for {}", player.getGameProfile().getName(), e);
            player.displayClientMessage(Component.translatable("message.respectcraft.time_warp.failed"), true);
        } finally {
            s.travelling = false;
        }
    }

    private static void refuse(ServerPlayer player, TimeWarpSession s, long now, Component message) {
        s.resetCharge();
        if (s.lastRefusal >= 0 && now - s.lastRefusal < 20 && now >= s.lastRefusal) return;
        s.lastRefusal = now;
        player.displayClientMessage(message, true);
    }

    static String bar(float progress) {
        int filled = Math.round(progress * 10);
        return "▮".repeat(filled) + "▯".repeat(10 - filled);
    }

    /** Chamado a cada tick do jogador no Time Warp: recuperacao sem relogio (parado, olhando para o ceu). */
    static void tickDrift(ServerPlayer player, TimeWarpSession s) {
        if (!TimeWarpConfig.driftRecovery()) return;
        if (player.tickCount % 20 == 0) {
            boolean hasClock = hasWatch(player);
            if (hasClock) {
                s.driftTicks = 0;
                return;
            }
            if (!s.driftHinted) {
                s.driftHinted = true;
                player.displayClientMessage(Component.translatable("message.respectcraft.time_warp.no_clock"), false);
            }
        }
        // Gesto explicito que funciona em terra, boiando e num barco: parado, olhando reto para o ceu.
        net.minecraft.world.phys.Vec3 v = player.isPassenger() && player.getVehicle() != null
                ? player.getVehicle().getDeltaMovement() : player.getDeltaMovement();
        boolean still = v.horizontalDistanceSqr() < 1.0E-4 && player.getXRot() <= TimeWarpRules.DRIFT_PITCH;
        if (!still || hasWatch(player)) {
            s.driftTicks = 0;
            return;
        }
        s.driftTicks++;
        if ((player.isInWater() || player.isInFluidType()) && s.driftTicks % 100 == 1) {
            // Boiando parado sem relogio: nunca se afoga esperando a recuperacao.
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WATER_BREATHING,
                    120, 0, false, false, true));
        }
        if (s.driftTicks % 20 == 0) {
            player.displayClientMessage(Component.translatable("message.respectcraft.time_warp.drifting",
                    bar(s.driftTicks / (float) TimeWarpRules.DRIFT_TICKS)), true);
        }
        if (s.driftTicks >= TimeWarpRules.DRIFT_TICKS) {
            s.driftTicks = 0;
            TimeWarp.Arrival a = TimeWarp.driftBack(player);
            player.displayClientMessage(Component.translatable("message.respectcraft.time_warp.drifted"), true);
            RespectCraft.LOGGER.info("RespectCraft Time Warp: {} drifted back without a clock -> {} {}",
                    player.getGameProfile().getName(), a.level().dimension().location(), a.block().toShortString());
        }
    }
}
