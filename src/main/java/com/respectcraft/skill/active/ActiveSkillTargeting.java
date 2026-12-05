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
        return selectTargets(caster, def, com.respectcraft.scaling.ScaledValues.EMPTY);
    }

    /**
     * Etapa 4.16.2: alcance, raio e numero maximo de alvos podem vir da escala da ativa (valores fixados na
     * ativacao). Com limite de alvos, ficam os mais proximos.
     */
    public static List<LivingEntity> selectTargets(ServerPlayer caster, ActiveSkillDef def,
                                                   com.respectcraft.scaling.ScaledValues values) {
        List<LivingEntity> all = selectAll(caster, def, def.range(values), def.radius(values));
        int max = def.maxTargets(values);
        if (all.size() <= max) return all;
        List<LivingEntity> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparingDouble(e -> e.distanceToSqr(caster)));
        return List.copyOf(sorted.subList(0, max));
    }

    private static List<LivingEntity> selectAll(ServerPlayer caster, ActiveSkillDef def, double range, double radius) {
        if (def.targeting() == ActiveSkillDef.Targeting.SELF) return List.of(caster);
        // No cone o raio e o angulo (graus), nao uma distancia.
        double reach = def.targeting() == ActiveSkillDef.Targeting.CONE ? range : Math.max(range, radius);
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
                            e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), radius)) {
                        hits.add(e);
                    }
                }
                yield hits;
            }
            case CONE -> {
                double minCos = Math.cos(Math.toRadians(Math.max(5.0, Math.min(180.0, radius))));
                List<LivingEntity> hits = new ArrayList<>();
                for (LivingEntity e : candidates) {
                    if (ActiveSkillRules.inCone(origin.x, origin.y, origin.z, look.x, look.y, look.z,
                            e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), range, minCos)) {
                        hits.add(e);
                    }
                }
                yield hits;
            }
            case LINE_OF_SIGHT -> {
                double minCos = Math.cos(Math.toRadians(18.0));
                LivingEntity best = candidates.stream()
                        .filter(e -> ActiveSkillRules.inCone(origin.x, origin.y, origin.z, look.x, look.y, look.z,
                                e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), range, minCos))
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
