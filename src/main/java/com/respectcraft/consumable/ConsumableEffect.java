package com.respectcraft.consumable;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;

/**
 * Definicao (so dados) do efeito de um consumivel: buffs/debuffs vanilla ao consumir, um estagio atrasado opcional
 * (outros buffs/debuffs, som e particulas depois de alguns segundos), recarga, particulas e sons. O
 * {@link ConsumableTimeline} (puro) diz quando o atraso dispara e o {@link ConsumableService} aplica no servidor.
 *
 * <p>Etapa 4.16.1: a Emocao saiu; nenhum consumivel mexe mais em medidores (antes: {@code immediate}, {@code gradual}
 * e {@code delayed} das necessidades). Mecanicas ficticias de videogame (nao sao recomendacoes medicas).
 *
 * @param id             id estavel (persistido nos efeitos ativos e usado nas traducoes
 *                       {@code effect.respectcraft.need.<id>.desc} e {@code msg.respectcraft.needs.effect_late.<id>})
 * @param effects        buffs/debuffs vanilla aplicados ao consumir
 * @param delaySeconds   atraso do estagio atrasado (0 = sem estagio atrasado)
 * @param delayedEffects buffs/debuffs aplicados quando o atraso termina (ex.: cansaco depois do energetico)
 * @param cooldownTicks  recarga do item depois de consumido (0 = sem recarga)
 * @param particle       particula ao consumir e no estagio atrasado (null = nenhuma)
 * @param sound          som ao consumir (null = so o som vanilla de comer/beber)
 * @param delayedSound   som do estagio atrasado (null = nenhum)
 */
public record ConsumableEffect(String id, List<Spec> effects, int delaySeconds, List<Spec> delayedEffects,
                               int cooldownTicks, ParticleOptions particle, Holder<SoundEvent> sound,
                               Holder<SoundEvent> delayedSound) {

    /** Um buff/debuff vanilla: efeito, duracao em ticks e nivel (0 = I). */
    public record Spec(Holder<MobEffect> effect, int ticks, int amplifier) {}

    public ConsumableEffect {
        effects = List.copyOf(effects);
        delayedEffects = List.copyOf(delayedEffects);
    }

    /** Precisa ficar registrado depois de consumido (estagio atrasado)? */
    public boolean persistent() { return lifetimeSeconds() > 0; }

    /** Segundos ate o efeito acabar por completo. */
    public int lifetimeSeconds() { return Math.max(0, delaySeconds); }

    /** Nao faz nada alem da comida vanilla (sem buffs, atraso, particula ou som). */
    public boolean inert() {
        return effects.isEmpty() && delayedEffects.isEmpty() && delaySeconds <= 0 && particle == null && sound == null;
    }

    public static Builder builder(String id) { return new Builder(id); }

    /** Monta uma definicao lendo como dados. */
    public static final class Builder {
        private final String id;
        private int delay, cooldown;
        private final List<Spec> effects = new java.util.ArrayList<>(), delayedEffects = new java.util.ArrayList<>();
        private ParticleOptions particle;
        private Holder<SoundEvent> sound, delayedSound;

        private Builder(String id) { this.id = id; }

        public Builder effect(Holder<MobEffect> effect, int ticks, int amplifier) { effects.add(new Spec(effect, ticks, amplifier)); return this; }
        public Builder after(int seconds) { delay = seconds; return this; }
        public Builder laterEffect(Holder<MobEffect> effect, int ticks, int amplifier) { delayedEffects.add(new Spec(effect, ticks, amplifier)); return this; }
        public Builder cooldown(int ticks) { cooldown = ticks; return this; }
        public Builder particle(ParticleOptions value) { particle = value; return this; }
        public Builder sound(Holder<SoundEvent> value) { sound = value; return this; }
        public Builder laterSound(Holder<SoundEvent> value) { delayedSound = value; return this; }

        public ConsumableEffect build() {
            return new ConsumableEffect(id, effects, delay, delayedEffects, cooldown, particle, sound, delayedSound);
        }
    }
}
