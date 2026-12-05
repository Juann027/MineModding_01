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
 * <p>Etapa 4.16.1: a Emocao saiu; Etapa 4.16.2: os seis consumiveis da Etapa 3, que so mexiam nela, sairam (ids
 * aposentados com alias para itens vanilla em {@code ModItems}). Os da Etapa 3.1 mantem os buffs/debuffs vanilla. Tudo e mecanica ficticia de jogo; nada aqui e recomendacao medica.
 */
public final class ConsumableEffects {
    private static final Map<String, ConsumableEffect> REGISTRY = new LinkedHashMap<>();
    private static final int S = 20; // ticks por segundo

    // Etapa 4.16.2: os seis consumiveis originais (agua_de_coco, cafezinho, guarana, pao_de_queijo, coxinha,
    // brigadeiro) sairam; efeitos atrasados gravados com esses ids sao ignorados na leitura (get() devolve null).

    // Hotfix 0.5.7: os tres da Etapa 3.1 (cafe_extraforte, cha_calmante, energetico_do_tigrinho) sairam; o catalogo
    // do Core fica vazio. Efeitos atrasados gravados com esses ids sao ignorados na leitura (get() devolve null).

    private ConsumableEffects() {}

    private static ConsumableEffect register(ConsumableEffect def) {
        if (REGISTRY.putIfAbsent(def.id(), def) != null) throw new IllegalStateException("Efeito duplicado: " + def.id());
        return def;
    }

    public static ConsumableEffect get(String id) { return REGISTRY.get(id); }

    public static Collection<ConsumableEffect> all() { return Collections.unmodifiableCollection(REGISTRY.values()); }
}
