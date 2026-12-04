package com.respectcraft.skill.active;

import com.respectcraft.RespectCraft;
import com.respectcraft.animation.PlayerAnimations;
import com.respectcraft.fx.SkillFx;
import com.respectcraft.profile.Elements;
import com.respectcraft.scaling.SkillProperties;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Registro aberto de habilidades ativas (Etapa 4.16). Addons registram as proprias via
 * {@link #register(ActiveSkillDef)} no construtor do mod.
 */
public final class ActiveSkills {
    private static final Map<ResourceLocation, ActiveSkillDef> REGISTRY = new LinkedHashMap<>();

    public static final ResourceLocation FLAME_BURST_ID = RespectCraft.id("flame_burst");
    public static final ResourceLocation FLAME_BURST_SKILL_ID = RespectCraft.id("element/fire/flame_burst");

    /**
     * Primeiro exemplo funcional (Fire): rajada frontal de chamas em cone.
     * Cooldown 5 s (100 ticks), timeline curta de 12 ticks (impacto no tick 6), animacao {@link PlayerAnimations#PUNCH},
     * VFX no Calamidade ({@link SkillFx#FLAME_BURST_FX}), dano de fogo e ignicao nos alvos.
     */
    public static final ActiveSkillDef FLAME_BURST = register(ActiveSkillDef.builder(FLAME_BURST_ID)
            .element(Elements.FIRE)
            .requiredSkill(FLAME_BURST_SKILL_ID)
            .cooldownTicks(100)
            .castTicks(12, 6)
            .interruptOnHurt(false)
            .targeting(ActiveSkillDef.Targeting.CONE, 5.0, 55.0)
            .animation(PlayerAnimations.PUNCH.id())
            .fx(SkillFx.FLAME_BURST_FX)
            // Etapa 4.16.2 (experimental): dano, alvos, recarga, alcance e reducao contra aliados escalam com atributos.
            .scaling(com.respectcraft.skill.FireScaling.FLAME_BURST)
            .handler(new ActiveSkillDef.Handler() {
                @Override
                public void onStart(ActiveSkillDef.CastContext ctx) {
                    ServerPlayer caster = ctx.caster();
                    caster.serverLevel().playSound(null, caster.blockPosition(), SoundEvents.BLAZE_SHOOT,
                            SoundSource.PLAYERS, 0.85F, 1.05F);
                }

                @Override
                public void onExecute(ActiveSkillDef.CastContext ctx, List<LivingEntity> targets) {
                    ServerPlayer caster = ctx.caster();
                    ServerLevel level = caster.serverLevel();
                    Vec3 look = caster.getLookAngle().normalize();
                    Vec3 origin = caster.position().add(0, 1.0, 0);
                    for (int i = 1; i <= 5; i++) {
                        Vec3 p = origin.add(look.scale(i * 0.85));
                        level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 8, 0.45, 0.25, 0.45, 0.06);
                        level.sendParticles(ParticleTypes.LAVA, p.x, p.y, p.z, 2, 0.3, 0.15, 0.3, 0.02);
                    }
                    level.playSound(null, caster.blockPosition(), SoundEvents.FIRECHARGE_USE,
                            SoundSource.PLAYERS, 1.0F, 0.9F);
                    var values = ctx.scaling().values();
                    float damage = values.floatValue(SkillProperties.DAMAGE, 6.0F);
                    float burn = values.floatValue(SkillProperties.BURN_DURATION, 4.0F);
                    for (LivingEntity target : targets) {
                        // Condicoes do alvo sobre os atributos da ativacao: aliado recebe menos dano (e nao queima).
                        double allyReduction = ctx.against(target).applied(SkillProperties.ALLY_DAMAGE_REDUCTION, 0.0);
                        float dealt = (float) (damage * com.respectcraft.skill.passive.PassiveRules.keepAfterReduction(allyReduction));
                        if (allyReduction <= 0.0) target.igniteForSeconds(burn);
                        if (dealt > 0F) target.hurt(level.damageSources().playerAttack(caster), dealt);
                        Vec3 push = target.position().subtract(caster.position()).normalize();
                        target.push(push.x * 0.45, 0.22, push.z * 0.45);
                    }
                }
            }).build());

    private ActiveSkills() {}

    public static synchronized ActiveSkillDef register(ActiveSkillDef def) {
        if (REGISTRY.putIfAbsent(def.id(), def) != null) {
            throw new IllegalStateException("Habilidade ativa duplicada: " + def.id());
        }
        return def;
    }

    public static ActiveSkillDef get(ResourceLocation id) { return REGISTRY.get(id); }

    public static ActiveSkillDef bySkill(ResourceLocation skillId) {
        if (skillId == null) return null;
        for (ActiveSkillDef def : REGISTRY.values()) {
            if (skillId.equals(def.requiredSkill())) return def;
        }
        return null;
    }

    public static Collection<ActiveSkillDef> all() { return Collections.unmodifiableCollection(REGISTRY.values()); }

    public static void bootstrap() {}
}
