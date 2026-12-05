package com.respectcraft.consumable;

import com.respectcraft.network.GameplayNetworking;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.registry.ModAttachments;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Efeitos de consumiveis no servidor: aplica os buffs ao consumir e, uma vez por segundo, anda o relogio dos efeitos
 * com estagio atrasado. Unico ponto de escrita do attachment {@code respectcraft:need_effects}; sincroniza com o dono
 * so quando a lista muda (o cliente conta o tempo sozinho).
 *
 * <p>Etapa 4.16.1: a Emocao (unica necessidade que restava) saiu; este servico ficou so com os consumiveis. O passo
 * por segundo tambem entrega os niveis de recompensa da ficha ({@link ProfileService#rewardLevels}), que antes
 * andavam junto com a Emocao.
 */
public final class ConsumableService {
    private ConsumableService() {}

    public static ActiveConsumableEffects activeEffects(ServerPlayer player) { return player.getData(ModAttachments.NEED_EFFECTS); }

    private static void setEffects(ServerPlayer player, ActiveConsumableEffects effects) {
        player.setData(ModAttachments.NEED_EFFECTS, effects);
        syncEffects(player);
    }

    public static void clearEffects(ServerPlayer player) { setEffects(player, ActiveConsumableEffects.EMPTY); }

    public static void syncEffects(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new GameplayNetworking.ConsumableEffectsSync(activeEffects(player)));
    }

    /**
     * Consumivel terminado (servidor): buffs, particulas e som agora; o estagio atrasado fica registrado e anda um
     * passo por segundo em {@link #tickEffects}.
     */
    public static void consume(ServerPlayer player, ConsumableEffect def) {
        for (ConsumableEffect.Spec spec : def.effects()) player.addEffect(new MobEffectInstance(spec.effect(), spec.ticks(), spec.amplifier()));
        burst(player, def.particle(), 12);
        if (def.sound() != null) {
            player.serverLevel().playSound(null, player.blockPosition(), def.sound().value(), SoundSource.PLAYERS, 0.7F, 1F);
        }
        if (def.persistent()) setEffects(player, activeEffects(player).start(def.id()));
    }

    private static void burst(ServerPlayer player, ParticleOptions particle, int count) {
        if (particle == null) return;
        player.serverLevel().sendParticles(particle, player.getX(), player.getY() + 1.2, player.getZ(), count, 0.35, 0.4, 0.35, 0.02);
    }

    /** Um segundo dos efeitos ativos: dispara o estagio atrasado e avanca o relogio de cada efeito. */
    private static void tickEffects(ServerPlayer player) {
        ActiveConsumableEffects active = activeEffects(player);
        if (active.isEmpty()) return;
        java.util.List<ActiveConsumableEffects.Entry> next = new java.util.ArrayList<>();
        boolean changed = false;
        for (ActiveConsumableEffects.Entry e : active.entries()) {
            ConsumableEffect def = ConsumableEffects.get(e.id());
            if (def == null || !def.persistent()) { changed = true; continue; } // removido do catalogo ou sem atraso: descarta
            if (ConsumableTimeline.delayedFires(def, e.elapsed())) {
                for (ConsumableEffect.Spec spec : def.delayedEffects()) {
                    player.addEffect(new MobEffectInstance(spec.effect(), spec.ticks(), spec.amplifier()));
                }
                burst(player, def.particle(), 20);
                if (def.delayedSound() != null) {
                    player.serverLevel().playSound(null, player.blockPosition(), def.delayedSound().value(), SoundSource.PLAYERS, 0.9F, 1F);
                }
                player.displayClientMessage(Component.translatable("msg.respectcraft.needs.effect_late." + def.id()), true);
            }
            if (ConsumableTimeline.expired(def, e.elapsed() + 1)) changed = true;
            else next.add(new ActiveConsumableEffects.Entry(e.id(), e.elapsed() + 1));
        }
        // Sem mudanca de membros, so atualiza o contador salvo (o cliente conta o tempo sozinho).
        if (changed) setEffects(player, new ActiveConsumableEffects(next));
        else player.setData(ModAttachments.NEED_EFFECTS, new ActiveConsumableEffects(next));
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        if (!player.isAlive()) return;
        // Efeitos de consumiveis andam sempre (inclusive no criativo, para testes); niveis so em sobrevivencia.
        tickEffects(player);
        if (player.isCreative() || player.isSpectator()) return;
        ProfileService.rewardLevels(player);
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) syncEffects(player);
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) syncEffects(player);
    }
}
