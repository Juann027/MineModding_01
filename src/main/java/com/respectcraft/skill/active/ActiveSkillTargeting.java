package com.respectcraft.skill.active;

import com.respectcraft.testgame.FinisherTestMechanic;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Selecao de alvos no servidor para habilidades ativas (Etapa 4.16). Respeita PvP, times, espectadores e
 * participantes em sessao de finalizacao.
 */
public final class ActiveSkillTargeting {
    private ActiveSkillTargeting() {}

    public static List<LivingEntity> selectTargets(ServerPlayer caster, ActiveSkillDef def) {
        if (def.targeting() == ActiveSkillDef.Targeting.SELF) return List.of(caster);
        double reach = Math.max(def.range(), def.radius());
        if (reach <= 0.0) return List.of();
        Vec3 origin = caster.getEyePosition();
        Vec3 look = caster.getLookAngle().normalize();
        AABB box = caster.getBoundingBox().inflate(reach + 1.0);
        List<LivingEntity> candidates = caster.serverLevel().getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidTarget(caster, e));
        return switch (def.targeting()) {
            case SELF -> List.of(caster);
            case RADIUS_AOE -> {
                List<LivingEntity> hits = new ArrayList<>();
                Vec3 center = caster.position();
                for (LivingEntity e : candidates) {
                    if (ActiveSkillRules.inRadius(center.x, center.y, center.z,
                            e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), def.radius())) {
                        hits.add(e);
                    }
                }
                yield hits;
            }
            case CONE -> {
                double minCos = Math.cos(Math.toRadians(Math.max(5.0, Math.min(180.0, def.radius()))));
                List<LivingEntity> hits = new ArrayList<>();
                for (LivingEntity e : candidates) {
                    if (ActiveSkillRules.inCone(origin.x, origin.y, origin.z, look.x, look.y, look.z,
                            e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), def.range(), minCos)) {
                        hits.add(e);
                    }
                }
                yield hits;
            }
            case LINE_OF_SIGHT -> {
                double minCos = Math.cos(Math.toRadians(18.0));
                LivingEntity best = candidates.stream()
                        .filter(e -> ActiveSkillRules.inCone(origin.x, origin.y, origin.z, look.x, look.y, look.z,
                                e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), def.range(), minCos))
                        .filter(caster::hasLineOfSight)
                        .min(Comparator.comparingDouble(e -> e.distanceToSqr(caster)))
                        .orElse(null);
                yield best == null ? List.of() : List.of(best);
            }
        };
    }

    private static boolean isValidTarget(ServerPlayer caster, LivingEntity entity) {
        if (entity == caster || !entity.isAlive() || entity.isSpectator()) return false;
        if (FinisherTestMechanic.inSession(entity)) return false;
        if (entity instanceof ServerPlayer victim && !victim.canHarmPlayer(caster)) return false;
        return true;
    }
}
