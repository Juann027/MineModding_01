package com.respectcraft.dimension.timewarp;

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
 * Efeitos do Anomalous Pocket Watch no Calamidade_Awakening (Etapa 4.15.6): o <b>unico dono</b> dos efeitos de viagem
 * do Time Warp. Tres efeitos curtos, registrados no construtor do mod e comecados so no servidor:
 * {@code time_warp/watch_charge} (aneis que se fecham em volta do jogador durante a carga, preso a ele, cancelado no
 * fim/cancelamento), {@code watch_departure} (lampejo + coluna onde o jogador estava) e {@code watch_arrival} (anel que
 * se abre no chao de chegada). So luzes, aneis e coluna: nada de {@code film}, {@code shake} ou camera. Recusado pelos
 * limites do Calamidade = viagem sem efeito (a viagem nunca depende dele).
 */
public final class TimeWarpFx {
    public static final ResourceLocation CHARGE = RespectCraft.id("time_warp/watch_charge");
    public static final ResourceLocation DEPARTURE = RespectCraft.id("time_warp/watch_departure");
    public static final ResourceLocation ARRIVAL = RespectCraft.id("time_warp/watch_arrival");
    /** Cor de papel velho (entrada) e de luz fria (saida). */
    static final int COLOR_IN = 0xffd8cfa8;
    static final int COLOR_OUT = 0xffa9cfe0;
    static final int CHARGE_TICKS = 60;
    static final int DEPARTURE_TICKS = 24;
    static final int ARRIVAL_TICKS = 36;

    private static boolean registered;

    private TimeWarpFx() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        Effects.register(CHARGE, new Effects.Definition(CHARGE_TICKS, 1.4, COLOR_IN, Effects.Shape.RINGS, Effects.Material.LENS,
                null, null).withRange(64));
        Effects.timeline(CHARGE, Timeline.builder(CHARGE_TICKS)
                .phase("charge", 0, CHARGE_TICKS, 12, 6)
                .track("w", keyframe(0, 0F), keyframe(CHARGE_TICKS, 1F, Timeline.Easing.EASE_IN))
                .track("ring_r", keyframe(0, 2.6F), keyframe(CHARGE_TICKS, 0.5F, Timeline.Easing.EASE_IN))
                .build());
        Effects.lights(CHARGE,
                Light.point(Point.center(0, 1.1, 0)).color(COLOR_IN).radius(4F).falloff(1.6F).intensity(0.9F)
                        .flicker(0.25F, 6F).track(Light.Param.WEIGHT, "w").weightPhase("charge").build(),
                Light.ring(Point.center(0, 0.1, 0), 2.6F, 0.35F).color(COLOR_IN).intensity(0.8F).height(1.0F)
                        .track(Light.Param.RADIUS, "ring_r").weightPhase("charge").build());

        Effects.register(DEPARTURE, new Effects.Definition(DEPARTURE_TICKS, 1.6, COLOR_IN, Effects.Shape.NEXUS, Effects.Material.VEIL,
                null, null).withRange(64));
        Effects.timeline(DEPARTURE, Timeline.builder(DEPARTURE_TICKS)
                .phase("burst", 0, DEPARTURE_TICKS, 2, 14)
                .track("w", keyframe(0, 1F), keyframe(DEPARTURE_TICKS, 0F, Timeline.Easing.EASE_OUT))
                .marker("flash", 0)
                .build());
        Effects.beams(DEPARTURE, Beam.builder(Point.center(0, 0, 0), Point.center(0, 7, 0))
                .width(0.5F, 0.05F).color(0xfffaf6e8, COLOR_IN).intensity(1.1F).noise(0.04F)
                .track(Beam.Param.WEIGHT, "w").weightPhase("burst").build());
        Effects.lights(DEPARTURE, Light.point(Point.center(0, 1.2, 0)).color(COLOR_IN).radius(7F).falloff(1.4F).intensity(1.3F)
                .track(Light.Param.WEIGHT, "w").weightPhase("burst").build());

        Effects.register(ARRIVAL, new Effects.Definition(ARRIVAL_TICKS, 1.2, COLOR_OUT, Effects.Shape.RINGS, Effects.Material.VEIL,
                null, null).withRange(64));
        Effects.timeline(ARRIVAL, Timeline.builder(ARRIVAL_TICKS)
                .phase("arrive", 0, ARRIVAL_TICKS, 2, 20)
                .track("w", keyframe(0, 1F), keyframe(ARRIVAL_TICKS, 0F, Timeline.Easing.SMOOTH))
                .track("ring_r", keyframe(0, 0.4F), keyframe(ARRIVAL_TICKS, 4F, Timeline.Easing.EASE_OUT))
                .build());
        Effects.lights(ARRIVAL,
                Light.point(Point.center(0, 1.0, 0)).color(COLOR_OUT).radius(5F).falloff(1.5F).intensity(1.0F)
                        .track(Light.Param.WEIGHT, "w").weightPhase("arrive").build(),
                Light.ring(Point.center(0, 0.1, 0), 0.4F, 0.4F).color(COLOR_OUT).intensity(1.0F).height(0.8F)
                        .track(Light.Param.RADIUS, "ring_r").weightPhase("arrive").build());
        RespectCraft.LOGGER.info("RespectCraft Time Warp watch FX registered on Calamidade_Awakening");
    }

    /** Carga aceita: aneis presos ao jogador (o handle fica na sessao, sem save). */
    static void startCharge(ServerPlayer player, boolean inWarp) {
        stopCharge(player);
        if (!registered) return;
        Optional<Effects.Handle> h = Effects.start(CHARGE, player.serverLevel(),
                Placement.on(player).withSource(EffectSource.player(player)));
        TimeWarpTravel.session(player).chargeFx = h.orElse(null);
    }

    static void stopCharge(ServerPlayer player) {
        TimeWarpSession s = TimeWarpTravel.session(player);
        if (s.chargeFx instanceof Effects.Handle h && h.alive()) h.stop();
        s.chargeFx = null;
    }

    /** Lampejo no ponto de onde o jogador saiu (quem ficou ve). */
    static void departure(ServerLevel level, Vec3 pos, boolean inWarp) {
        if (registered) Effects.start(DEPARTURE, level, Placement.at(pos).withSource(EffectSource.block(level, net.minecraft.core.BlockPos.containing(pos))));
    }

    /** Anel no chao de chegada, no nivel novo. */
    static void arrival(ServerPlayer player, boolean leftWarp) {
        if (registered) Effects.start(ARRIVAL, player.serverLevel(), Placement.at(player.position()).withSource(EffectSource.player(player)));
    }
}
