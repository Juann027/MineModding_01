package com.respectcraft.relic.ability;

import com.respectcraft.network.RelicNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * {@code respectcraft:kinetic_ward} (Etapa 4.14, prototipo B — Kinetic Aegis). Reativa em {@code damage_taken}: um golpe
 * de pelo menos {@code min_damage} perde {@code mitigation} (fracao), no maximo {@code max_absorb} por golpe, e o que foi
 * absorvido vira energia guardada NA COPIA (ate {@code energy_capacity}); depois, recarga {@code ward_cooldown}. Dano
 * causado pelo proprio portador e dano que ignora invulnerabilidade ({@code /kill}) nunca sao mitigados. XP de
 * progresso = dano evitado de golpes de outra criatura (anti-farm no framework).
 *
 * <p>Seguranca: a mitigacao nunca chega a 100% (teto do stat 0,5 mesmo com duas copias e sinergias) e so existe uma
 * vez por recarga; energia so vem de dano real evitado; a liberacao ({@link Release}) e limitada pela capacidade e tem
 * recarga propria. Sem cura recursiva nem invulnerabilidade permanente.
 */
final class KineticWardHandler implements RelicAbilityHandler {
    static final String ENERGY = "energy";

    @Override
    public void react(RelicAbilityContext ctx, RelicTrigger trigger) {
        if (trigger.amount() < ctx.ability.param("min_damage", 2.0) || trigger.source.getEntity() == ctx.player) return;
        double mitigation = Math.max(0, Math.min(0.5, ctx.stat("mitigation")));
        float absorbed = (float) Math.min(trigger.amount() * mitigation, ctx.stat("max_absorb"));
        if (absorbed <= 0.05F) return;
        trigger.setAmount(trigger.amount() - absorbed);
        double capacity = ctx.stat("energy_capacity");
        ctx.setState(ENERGY, Math.min(capacity, ctx.state(ENERGY, 0) + absorbed));
        ctx.startCooldown();
        if (trigger.other instanceof LivingEntity) ctx.awardXp("damage_prevented", absorbed);
        if (ctx.player.level() instanceof ServerLevel level) {
            var dust = RelicFx.dust(ctx.def, ctx.instance(), 1.1F);
            for (int ring = 0; ring < 3; ring++) RelicFx.ring(level, dust, ctx.player.getX(), ctx.player.getY() + 0.5 + ring * 0.5, ctx.player.getZ(), 0.8, 14);
            level.playSound(null, ctx.player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8F, 1.5F);
        }
        ctx.pulse(RelicNetworking.PULSE_REACT);
    }

    /**
     * {@code respectcraft:ward_release}: passiva (condicao tipica: vida baixa) que libera a energia guardada como
     * Absorcao vanilla (4 de vida por nivel, ate a capacidade), com recarga propria. Liberada no nivel definido pela
     * reliquia ({@code unlock_level}).
     */
    static final class Release implements RelicAbilityHandler {
        @Override
        public void tick(RelicAbilityContext ctx) {
            double energy = ctx.state(ENERGY, 0);
            if (energy < 4 || ctx.onCooldown() || ctx.player.hasEffect(MobEffects.ABSORPTION)) return;
            int amplifier = Math.max(0, Math.min(4, (int) Math.floor(Math.min(energy, ctx.stat("energy_capacity")) / 4.0) - 1));
            ctx.player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, amplifier, false, true, true));
            ctx.setState(ENERGY, 0);
            ctx.startCooldown();
            if (ctx.player.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, ctx.player.getX(), ctx.player.getY() + 1, ctx.player.getZ(), 20, 0.4, 0.6, 0.4, 0.15);
                level.playSound(null, ctx.player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.7F, 1.6F);
            }
            ctx.pulse(RelicNetworking.PULSE_ACTIVATE);
        }
    }
}
