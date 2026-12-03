package com.respectcraft.consumable;

import com.respectcraft.registry.ModSounds;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffects;

/**
 * Catalogo (dados, em codigo) dos efeitos de consumiveis. Para um consumivel novo: registre uma definicao aqui e crie
 * o item com {@code new ConsumableItem(props, ConsumableEffects.X, tipo)} em {@code ModItems}.
 *
 * <p>Etapa 4.16.1: a Emocao saiu. Os seis consumiveis da Etapa 3 so mexiam nela e ficaram <b>inertes</b> (as comidas
 * continuam alimentando como comida vanilla; as bebidas nao fazem nada) ate o dono aprovar efeitos novos. Os da
 * Etapa 3.1 mantem so os buffs/debuffs vanilla. Tudo e mecanica ficticia de jogo; nada aqui e recomendacao medica.
 */
public final class ConsumableEffects {
    private static final Map<String, ConsumableEffect> REGISTRY = new LinkedHashMap<>();
    private static final int S = 20; // ticks por segundo

    // Etapa 3: os seis consumiveis originais (so Emocao; inertes desde a Etapa 4.16.1).
    public static final ConsumableEffect AGUA_DE_COCO = register(ConsumableEffect.builder("agua_de_coco").build());
    public static final ConsumableEffect CAFEZINHO = register(ConsumableEffect.builder("cafezinho").build());
    public static final ConsumableEffect GUARANA = register(ConsumableEffect.builder("guarana").build());
    public static final ConsumableEffect PAO_DE_QUEIJO = register(ConsumableEffect.builder("pao_de_queijo").build());
    public static final ConsumableEffect COXINHA = register(ConsumableEffect.builder("coxinha").build());
    public static final ConsumableEffect BRIGADEIRO = register(ConsumableEffect.builder("brigadeiro").build());

    // Etapa 3.1: consumiveis com buffs, debuffs e estagio atrasado.
    /** Pressa e velocidade por um tempo. */
    public static final ConsumableEffect CAFE_EXTRAFORTE = register(ConsumableEffect.builder("cafe_extraforte")
            .effect(MobEffects.DIG_SPEED, 60 * S, 0).effect(MobEffects.MOVEMENT_SPEED, 30 * S, 0)
            .cooldown(10 * S).particle(ParticleTypes.CLOUD).sound(ModSounds.NEEDS_EFFECT).build());
    /** Regenera um pouco. */
    public static final ConsumableEffect CHA_CALMANTE = register(ConsumableEffect.builder("cha_calmante")
            .effect(MobEffects.REGENERATION, 5 * S, 0)
            .cooldown(10 * S).particle(ParticleTypes.HAPPY_VILLAGER).sound(ModSounds.NEEDS_EFFECT).build());
    /** Pressa e velocidade agora; depois de 60 s, o tombo: lentidao e fadiga. */
    public static final ConsumableEffect ENERGETICO_DO_TIGRINHO = register(ConsumableEffect.builder("energetico_do_tigrinho")
            .effect(MobEffects.MOVEMENT_SPEED, 60 * S, 1).effect(MobEffects.DIG_SPEED, 60 * S, 1)
            .after(60)
            .laterEffect(MobEffects.MOVEMENT_SLOWDOWN, 30 * S, 0).laterEffect(MobEffects.DIG_SLOWDOWN, 30 * S, 0)
            .cooldown(30 * S).particle(ParticleTypes.FLAME).sound(ModSounds.NEEDS_EFFECT).laterSound(ModSounds.NEEDS_EFFECT_LATE)
            .build());

    private ConsumableEffects() {}

    private static ConsumableEffect register(ConsumableEffect def) {
        if (REGISTRY.putIfAbsent(def.id(), def) != null) throw new IllegalStateException("Efeito duplicado: " + def.id());
        return def;
    }

    public static ConsumableEffect get(String id) { return REGISTRY.get(id); }

    public static Collection<ConsumableEffect> all() { return Collections.unmodifiableCollection(REGISTRY.values()); }
}
