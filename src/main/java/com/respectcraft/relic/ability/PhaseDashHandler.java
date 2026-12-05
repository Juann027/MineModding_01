package com.respectcraft.relic.ability;

import com.respectcraft.relic.RelicCooldowns;
import com.respectcraft.relic.RelicRules;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * {@code respectcraft:phase_dash} (Etapa 4.14, prototipo C — Stride Band). Ativa (tecla): impulso na direcao do olhar
 * com alcance aproximado {@code dash_distance} blocos (velocidade calculada no servidor e enviada ao cliente como um
 * empurrao vanilla), gasta uma carga ({@code charges}, cada uma volta depois de {@code recharge}) e protege de dano de
 * queda por {@code fall_guard} segundos. Etapa 4.17: {@code params.xp_source} da 1 de XP por impulso nessa fonte. Recusa montado, voando de elytra ou dentro de veiculo.
 */
final class PhaseDashHandler implements RelicAbilityHandler {
    @Override
    public RelicRules.Result activate(RelicAbilityContext ctx) {
        var player = ctx.player;
        if (player.isPassenger() || player.isFallFlying()) return RelicRules.Result.BLOCKED;
        Vec3 look = player.getLookAngle();
        Vec3 dir = new Vec3(look.x, Math.max(-0.25, Math.min(0.45, look.y)), look.z);
        if (dir.lengthSqr() < 1e-4) return RelicRules.Result.BLOCKED;
        dir = dir.normalize();
        double distance = Math.max(1, ctx.stat("dash_distance"));
        double speed = 0.35 + distance * 0.13;
        player.setDeltaMovement(dir.scale(speed).add(0, player.onGround() ? 0.18 : 0.05, 0));
        player.hurtMarked = true;
        player.fallDistance = 0F;
        ctx.runtime().put("fall_guard_until", ctx.now() + RelicCooldowns.ticks(ctx.stat("fall_guard")));
        if (player.level() instanceof ServerLevel level) {
            var dust = RelicFx.dust(ctx.def, ctx.instance(), 1.2F);
            for (int i = 0; i < 10; i++) {
                double t = i / 10.0;
                level.sendParticles(dust, player.getX() + dir.x * t * 2, player.getY() + 0.9, player.getZ() + dir.z * t * 2, 2, 0.2, 0.3, 0.2, 0);
            }
            level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(), 8, 0.3, 0.05, 0.3, 0.02);
            level.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8F, 1.5F);
        }
        // Etapa 4.17: progressao por uso, opcional (params.xp_source = fonte da progressao da definicao)
        String xpSource = ctx.ability.params().get("xp_source");
        if (xpSource != null && !xpSource.isEmpty()) ctx.awardXp(xpSource, 1.0);
        return RelicRules.Result.OK;
    }
}
