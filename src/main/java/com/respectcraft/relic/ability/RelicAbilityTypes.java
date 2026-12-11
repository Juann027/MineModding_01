package com.respectcraft.relic.ability;

import com.respectcraft.RespectCraft;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Registro tipado dos handlers de habilidade (Etapa 4.14), preenchido no construtor do mod. Tipos genericos servem a
 * qualquer reliquia por dados (ex.: {@code attribute_bonus}); mecanicas excepcionais registram o proprio handler aqui
 * (ou num addon) sem mexer no framework. Habilidade com tipo desconhecido fica parada e aparece nos problemas.
 */
public final class RelicAbilityTypes {
    public static final ResourceLocation ATTRIBUTE_BONUS = RespectCraft.id("attribute_bonus");
    public static final ResourceLocation RESONANCE = RespectCraft.id("resonance");
    public static final ResourceLocation KINETIC_WARD = RespectCraft.id("kinetic_ward");
    public static final ResourceLocation WARD_RELEASE = RespectCraft.id("ward_release");
    public static final ResourceLocation PHASE_DASH = RespectCraft.id("phase_dash");
    /** Etapa 4.18.1: efeito com duracao fixado na ativacao (snapshot). */
    public static final ResourceLocation TIMED_BUFF = RespectCraft.id("timed_buff");

    private static final Map<ResourceLocation, RelicAbilityHandler> HANDLERS = new LinkedHashMap<>();
    private static boolean bootstrapped;

    private RelicAbilityTypes() {}

    public static synchronized void bootstrap() {
        if (bootstrapped) return;
        bootstrapped = true;
        register(ATTRIBUTE_BONUS, new AttributeBonusHandler());
        register(RESONANCE, new ResonanceHandler());
        register(KINETIC_WARD, new KineticWardHandler());
        register(WARD_RELEASE, new KineticWardHandler.Release());
        register(PHASE_DASH, new PhaseDashHandler());
        register(TIMED_BUFF, new TimedBuffHandler());
    }

    public static synchronized void register(ResourceLocation id, RelicAbilityHandler handler) {
        if (HANDLERS.putIfAbsent(id, handler) != null) throw new IllegalStateException("Duplicate relic ability type " + id);
    }

    public static RelicAbilityHandler get(ResourceLocation id) { return HANDLERS.get(id); }

    public static Set<ResourceLocation> ids() { return java.util.Collections.unmodifiableSet(HANDLERS.keySet()); }
}
