package com.respectcraft.relic.ability;

import com.respectcraft.network.RelicNetworking;
import com.respectcraft.relic.RelicDamageTypes;
import com.respectcraft.relic.RelicRuntime;
import com.respectcraft.relic.RelicService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * {@code respectcraft:resonance} (Etapa 4.14, prototipo A — Resonance Prism). Reativa em {@code damage_dealt}: golpes
 * corpo a corpo seguidos no MESMO alvo acumulam ressonancia; ao chegar em {@code hits_to_burst}, a ressonancia explode
 * em dano {@code burst_damage} (tipo {@code respectcraft:relic_resonance}) e, no modo {@code chain}, salta para ate
 * {@code chain_targets} inimigos a {@code chain_range} blocos do alvo (60% do dano); no modo {@code focused} acerta so o
 * alvo com 135%. Depois, recarga {@code cooldown}. Trocar de alvo zera o acumulo. Jogadores, animais e aldeoes nunca
 * entram na corrente (so inimigos ou mobs que miram o portador). O dano da explosao nao gera ressonancia (sem recursao).
 */
final class ResonanceHandler implements RelicAbilityHandler {
    static final double CHAIN_FACTOR = 0.6, FOCUSED_FACTOR = 1.35;

    @Override
    public void react(RelicAbilityContext ctx, RelicTrigger trigger) {
        LivingEntity target = trigger.other;
        if (target == null || trigger.source.getDirectEntity() != ctx.player || !(ctx.player.level() instanceof ServerLevel level)) return;
        RelicRuntime rt = ctx.runtime();
        String targetKey = ctx.key("target"), stacksKey = ctx.key("stacks");
        UUID previous = rt.targets.get(targetKey);
        int stacks = target.getUUID().equals(previous) ? (int) rt.get(stacksKey, 0) + 1 : 1;
        rt.targets.put(targetKey, target.getUUID());
        int needed = Math.max(2, ctx.intStat("hits_to_burst"));
        var dust = RelicFx.dust(ctx.def, ctx.instance(), 0.9F);
        if (stacks < needed || !target.isAlive()) {
            rt.put(stacksKey, target.isAlive() ? stacks : 0);
            level.sendParticles(dust, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 3 + stacks * 2, 0.25, 0.25, 0.25, 0);
            return;
        }
        rt.put(stacksKey, 0);
        float damage = (float) ctx.stat("burst_damage");
        boolean focused = "focused".equals(ctx.modeId());
        List<LivingEntity> chain = focused ? List.of() : chainTargets(ctx, target, ctx.intStat("chain_targets"), ctx.stat("chain_range"));
        DamageSource source = RelicDamageTypes.resonance(ctx.player);
        RelicService.relicDamage(() -> {
            target.hurt(source, focused ? (float) (damage * FOCUSED_FACTOR) : damage);
            for (LivingEntity e : chain) {
                e.hurt(source, (float) (damage * CHAIN_FACTOR));
                beam(level, dust, target, e);
            }
        });
        level.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 14, 0.2, 0.3, 0.2, 0.08);
        RelicFx.ring(level, RelicFx.dust(ctx.def, ctx.instance(), 1.3F), target.getX(), target.getY() + 0.1, target.getZ(), 1.2, 18);
        level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1F, 1.6F);
        ctx.startCooldown();
        ctx.pulse(RelicNetworking.PULSE_REACT);
    }

    private static List<LivingEntity> chainTargets(RelicAbilityContext ctx, LivingEntity origin, int max, double range) {
        if (max <= 0 || !(range > 0)) return List.of();
        List<LivingEntity> list = new ArrayList<>(origin.level().getEntitiesOfClass(LivingEntity.class, origin.getBoundingBox().inflate(range),
                e -> e != origin && e != ctx.player && e.isAlive() && !(e instanceof Player)
                        && (e instanceof Enemy || (e instanceof Mob m && m.getTarget() == ctx.player))
                        && e.distanceTo(origin) <= range));
        list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(origin)));
        return list.size() > max ? list.subList(0, max) : list;
    }

    private static void beam(ServerLevel level, net.minecraft.core.particles.DustParticleOptions dust, LivingEntity a, LivingEntity b) {
        double ax = a.getX(), ay = a.getY() + a.getBbHeight() * 0.5, az = a.getZ();
        double bx = b.getX(), by = b.getY() + b.getBbHeight() * 0.5, bz = b.getZ();
        int steps = (int) Math.min(24, Math.max(4, a.distanceTo(b) * 3));
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            level.sendParticles(dust, ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t, 1, 0, 0, 0, 0);
        }
    }
}
