package com.respectcraft.skill.passive;

import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.scaling.ScaledValues;
import com.respectcraft.scaling.ScalingConditions;
import com.respectcraft.scaling.ScalingContext;
import com.respectcraft.scaling.ScalingRegistry;
import com.respectcraft.scaling.ScalingCache;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Execucao orientada a eventos das passivas elementais e de addons (Etapa 4.16). Nenhum processamento por tick:
 * so roda quando eventos de combate acontecem. Inclui protecao contra loops de cura e cadencia de absorcao.
 */
public final class PassiveService {
    /** Protecao contra reentrancia (cura por absorcao nunca pode disparar outro loop de dano/cura). */
    private static final ThreadLocal<Boolean> IN_PASSIVE_HEAL = ThreadLocal.withInitial(() -> Boolean.FALSE);
    /** Ultimo tick de cura por absorcao por jogador (evita 20 curas/s quando o evento de fogo e cancelado). */
    private static final Map<UUID, Long> LAST_ABSORPTION_TICK = new ConcurrentHashMap<>();

    private PassiveService() {}

    static boolean consumeAbsorptionReady(ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = LAST_ABSORPTION_TICK.get(player.getUUID());
        if (last != null && now - last < PassiveRules.ABSORPTION_COOLDOWN_TICKS) return false;
        LAST_ABSORPTION_TICK.put(player.getUUID(), now);
        return true;
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0F) return;
        if (IN_PASSIVE_HEAL.get()) return;

        // 1) Passivas ofensivas do atacante (quando jogador).
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && event.getEntity() != attacker) {
            CharacterProfile attackerProfile = ProfileService.get(attacker);
            Map<ResourceLocation, Double> outgoing = PassiveRules.activePassives(attackerProfile);
            if (!outgoing.isEmpty()) {
                float damage = event.getAmount();
                for (PassiveDef def : sortedDefs(outgoing)) {
                    if (def.outgoingHook() == null || !def.environmentApplies(attacker)) continue;
                    var ctx = new PassiveDef.OutgoingContext(attacker, event.getEntity(), event.getSource(), damage,
                            outgoing.get(def.id()), scaled(def, attackerProfile, attacker, event.getEntity()));
                    def.outgoingHook().onOutgoingDamage(ctx);
                    damage = ctx.damage();
                }
                event.setAmount(damage);
            }
        }

        // 2) Passivas defensivas da vitima (quando jogador).
        if (event.getEntity() instanceof ServerPlayer victim) {
            CharacterProfile victimProfile = ProfileService.get(victim);
            Map<ResourceLocation, Double> incoming = PassiveRules.activePassives(victimProfile);
            if (incoming.isEmpty()) return;
            float damage = event.getAmount();
            float totalHeal = 0F;
            boolean canceled = false;
            for (PassiveDef def : sortedDefs(incoming)) {
                if (def.incomingHook() == null || !def.environmentApplies(victim)) continue;
                var ctx = new PassiveDef.IncomingContext(victim, event.getSource(), damage, incoming.get(def.id()),
                        scaled(def, victimProfile, victim, event.getSource().getEntity()));
                def.incomingHook().onIncomingDamage(ctx);
                damage = ctx.damage();
                totalHeal += ctx.heal();
                if (ctx.canceled()) {
                    canceled = true;
                    break;
                }
            }
            if (canceled) {
                event.setCanceled(true);
            } else if (damage != event.getAmount()) {
                event.setAmount(damage);
            }
            if (totalHeal > 0F && victim.isAlive() && victim.getHealth() < victim.getMaxHealth()) {
                IN_PASSIVE_HEAL.set(Boolean.TRUE);
                try {
                    victim.heal(totalHeal);
                    victim.serverLevel().sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 1.0,
                            victim.getZ(), 8, 0.35, 0.45, 0.35, 0.02);
                    victim.serverLevel().sendParticles(ParticleTypes.HEART, victim.getX(), victim.getY() + 1.4,
                            victim.getZ(), 2, 0.25, 0.2, 0.25, 0.01);
                } finally {
                    IN_PASSIVE_HEAL.set(Boolean.FALSE);
                }
            }
        }
    }

    /**
     * Etapa 4.16.2: valores escalados da passiva (politica DYNAMIC): atributos da ficha + condicoes do par
     * (aliado, em chamas, vida baixa), pelo {@link ScalingCache} — nada e recalculado enquanto a ficha e as
     * condicoes nao mudam. Uma passiva vinda dos dois espacos elementais e avaliada uma vez so.
     */
    static ScaledValues scaled(PassiveDef def, CharacterProfile profile, ServerPlayer self, net.minecraft.world.entity.Entity other) {
        if (def.scaling().isEmpty()) return ScaledValues.EMPTY;
        ScalingContext ctx = ScalingContext.of(profile).with(ScalingConditions.flagsFor(self, other));
        return ScalingRegistry.values(ScalingRegistry.OwnerKind.PASSIVE, def.id(), ctx);
    }

    private static List<PassiveDef> sortedDefs(Map<ResourceLocation, Double> active) {
        List<PassiveDef> list = new ArrayList<>();
        for (ResourceLocation id : active.keySet()) {
            PassiveDef def = PassiveEffects.get(id);
            if (def != null) list.add(def);
        }
        list.sort(Comparator.comparingInt(PassiveDef::priority).reversed());
        return list;
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_ABSORPTION_TICK.remove(event.getEntity().getUUID());
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        LAST_ABSORPTION_TICK.clear();
        ScalingCache.clear();
    }
}
