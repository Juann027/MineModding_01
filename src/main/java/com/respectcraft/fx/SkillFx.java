package com.respectcraft.fx;

import com.respectcraft.RespectCraft;
import dev.calamidade_awakening.api.v1.Beam;
import dev.calamidade_awakening.api.v1.EffectSource;
import dev.calamidade_awakening.api.v1.Effects;
import dev.calamidade_awakening.api.v1.Light;
import dev.calamidade_awakening.api.v1.Placement;
import dev.calamidade_awakening.api.v1.Point;
import dev.calamidade_awakening.api.v1.Timeline;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import static dev.calamidade_awakening.api.v1.Timeline.keyframe;

/**
 * Ponte das habilidades ativas elementais com o Calamidade_Awakening (Etapa 4.16). Registra efeitos visuais de
 * habilidades ativas no construtor do mod e os inicia/encerra no servidor. Nada de {@code film} ou {@code shake}.
 * Addons podem registrar seus proprios efeitos no Calamidade e passar o id em {@code ActiveSkillDef.fxId()}.
 */
public final class SkillFx {
    public static final ResourceLocation FLAME_BURST_FX = RespectCraft.id("skill_fx/flame_burst");

    private static boolean registered;

    private SkillFx() {}

    /** Construtor do mod (lado comum): registra os efeitos das habilidades ativas do Core. */
    public static synchronized void register() {
        if (registered) return;
        registered = true;
        registerBurst(FLAME_BURST_FX, 24, 0xFFFF6A2B, 0xFFFFD17A, 4.5F, 3.2);
        RespectCraft.LOGGER.info("RespectCraft active skill FX registered on Calamidade_Awakening");
    }

    /** Utilitario reutilizavel para registrar uma explosao elemental (anel no chao + luz + pilar curto). */
    public static void registerBurst(ResourceLocation id, int ticks, int primaryColor, int coreColor,
                                     float maxRadius, double pillarHeight) {
        Effects.register(id, new Effects.Definition(ticks, 2, primaryColor, Effects.Shape.NONE, Effects.Material.NONE,
                null, null).withRange(64));
        Effects.timeline(id, Timeline.builder(ticks)
                .phase("burst", 0, ticks, 2, 10)
                .track("w", keyframe(0, 0F), keyframe(4, 1F, Timeline.Easing.EASE_OUT),
                        keyframe(ticks - 8, 0.7F), keyframe(ticks, 0F, Timeline.Easing.SMOOTH))
                .track("ring_r", keyframe(0, 0.35F), keyframe(ticks, maxRadius, Timeline.Easing.EASE_OUT))
                .marker("impact", Math.min(6, ticks / 2))
                .build());
        Effects.beams(id, Beam.builder(Point.facing(0, 0.1, 0), Point.facing(0, pillarHeight, 0))
                .width(0.08F, 0.45F).color(coreColor, primaryColor).intensity(1.3F).noise(0.04F)
                .pulses(1, 0.2F, 0.7F).track(Beam.Param.WEIGHT, "w").weightPhase("burst").build());
        Effects.lights(id,
                Light.point(Point.facing(0, 1.1, 0)).color(primaryColor).radius(maxRadius * 1.4F).falloff(1.4F)
                        .intensity(1.4F).track(Light.Param.WEIGHT, "w").weightPhase("burst").build(),
                Light.ring(Point.facing(0, 0.12, 0), 0.35F, 0.45F).color(primaryColor).intensity(1.2F).height(0.8F)
                        .track(Light.Param.RADIUS, "ring_r").weightPhase("burst").build());
    }

    /** Inicia o efeito no ponto indicado, orientado pelo olhar do conjurador. */
    public static Optional<Effects.Handle> play(ServerLevel level, ResourceLocation fxId, Vec3 pos, ServerPlayer caster) {
        if (fxId == null) return Optional.empty();
        EffectSource source = caster != null
                ? EffectSource.player(caster)
                : EffectSource.block(level, net.minecraft.core.BlockPos.containing(pos));
        Placement placement = Placement.at(pos).withSource(source);
        if (caster != null) placement = placement.withYaw(caster.getYRot());
        Optional<Effects.Handle> handle = Effects.start(fxId, level, placement);
        if (handle.isEmpty()) {
            RespectCraft.LOGGER.debug("Skill FX {} refused by Calamidade limits", fxId);
        }
        return handle;
    }

    /** Interrompe o efeito com seguranca (ex.: cancelamento da habilidade). */
    public static void stop(Optional<Effects.Handle> handle) {
        handle.ifPresent(Effects.Handle::stop);
    }
}
