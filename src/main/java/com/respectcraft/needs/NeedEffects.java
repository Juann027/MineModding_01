package com.respectcraft.needs;

import com.respectcraft.registry.ModSounds;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffects;

/**
 * Catalogo (dados, em codigo) dos efeitos de consumiveis nas necessidades. Para um consumivel novo: registre uma
 * definicao aqui e crie o item com {@code new ConsumableItem(props, NeedEffects.X, tipo)} em {@code ModItems}.
 *
 * <p>Tudo e mecanica ficticia de jogo; nada aqui e recomendacao medica.
 */
public final class NeedEffects {
    private static final Map<String, NeedEffectDef> REGISTRY = new LinkedHashMap<>();
    private static final int S = 20; // ticks por segundo

    // Etapa 3: os seis consumiveis originais (efeito imediato). Core Rebirth (Etapa 4.14): so a Emocao e ativa;
    // hidratacao/energia sao legadas e descartadas em NeedsService.apply.
    public static final NeedEffectDef AGUA_DE_COCO = register(NeedEffectDef.builder("agua_de_coco")
            .now(new NeedsDelta(4_000, 0, 300)).build());
    public static final NeedEffectDef CAFEZINHO = register(NeedEffectDef.builder("cafezinho")
            .now(new NeedsDelta(500, 3_500, 500)).build());
    public static final NeedEffectDef GUARANA = register(NeedEffectDef.builder("guarana")
            .now(new NeedsDelta(2_500, 2_000, 600)).build());
    public static final NeedEffectDef PAO_DE_QUEIJO = register(NeedEffectDef.builder("pao_de_queijo")
            .now(new NeedsDelta(0, 300, 400)).build());
    public static final NeedEffectDef COXINHA = register(NeedEffectDef.builder("coxinha")
            .now(new NeedsDelta(0, 0, 600)).build());
    public static final NeedEffectDef BRIGADEIRO = register(NeedEffectDef.builder("brigadeiro")
            .now(new NeedsDelta(0, 500, 1_500)).build());

    // Etapa 3.1: consumiveis com efeitos graduais, atrasados, buffs e debuffs.
    /** Pressa e velocidade por um tempo. */
    public static final NeedEffectDef CAFE_EXTRAFORTE = register(NeedEffectDef.builder("cafe_extraforte")
            .now(Need.ENERGY, 3_000).now(Need.HYDRATION, -300)
            .effect(MobEffects.DIG_SPEED, 60 * S, 0).effect(MobEffects.MOVEMENT_SPEED, 30 * S, 0)
            .cooldown(10 * S).particle(ParticleTypes.CLOUD).sound(ModSounds.NEEDS_EFFECT).build());
    /** Melhora a Emocao (na hora e aos poucos, por 3 min) e regenera um pouco. */
    public static final NeedEffectDef CHA_CALMANTE = register(NeedEffectDef.builder("cha_calmante")
            .now(Need.MOOD, 1_500).now(Need.HYDRATION, 800)
            .gradual(Need.MOOD, 1_000).over(180)
            .effect(MobEffects.REGENERATION, 5 * S, 0)
            .cooldown(10 * S).particle(ParticleTypes.HAPPY_VILLAGER).sound(ModSounds.NEEDS_EFFECT).build());
    /** Energia e pressa agora; depois de 60 s, o tombo: a Emocao cai, lentidao e fadiga. */
    public static final NeedEffectDef ENERGETICO_DO_TIGRINHO = register(NeedEffectDef.builder("energetico_do_tigrinho")
            .now(Need.ENERGY, 4_000).now(Need.MOOD, 800)
            .effect(MobEffects.MOVEMENT_SPEED, 60 * S, 1).effect(MobEffects.DIG_SPEED, 60 * S, 1)
            .after(60).later(Need.ENERGY, -3_500).later(Need.MOOD, -1_200)
            .laterEffect(MobEffects.MOVEMENT_SLOWDOWN, 30 * S, 0).laterEffect(MobEffects.DIG_SLOWDOWN, 30 * S, 0)
            .cooldown(30 * S).particle(ParticleTypes.FLAME).sound(ModSounds.NEEDS_EFFECT).laterSound(ModSounds.NEEDS_EFFECT_LATE)
            .build());

    private NeedEffects() {}

    private static NeedEffectDef register(NeedEffectDef def) {
        if (REGISTRY.putIfAbsent(def.id(), def) != null) throw new IllegalStateException("Efeito duplicado: " + def.id());
        return def;
    }

    public static NeedEffectDef get(String id) { return REGISTRY.get(id); }

    public static Collection<NeedEffectDef> all() { return Collections.unmodifiableCollection(REGISTRY.values()); }
}
