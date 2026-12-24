package com.respectcraft.fx;

import com.respectcraft.RespectCraft;
import com.respectcraft.relic.forge.ForgeAnchors;
import com.respectcraft.relic.forge.ForgePhase;
import com.respectcraft.relic.forge.ForgePresentationEvent;
import com.respectcraft.relic.forge.block.ArcaneForgeBlock;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.fusion.FusionProfile;
import com.respectcraft.relic.forge.fusion.FusionProfiles;
import dev.calamidade_awakening.api.v1.Beam;
import dev.calamidade_awakening.api.v1.EffectSource;
import dev.calamidade_awakening.api.v1.Effects;
import dev.calamidade_awakening.api.v1.Light;
import dev.calamidade_awakening.api.v1.Placement;
import dev.calamidade_awakening.api.v1.Point;
import dev.calamidade_awakening.api.v1.Timeline;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

import static dev.calamidade_awakening.api.v1.Timeline.keyframe;

/**
 * Ponte da fusao da Arcane Forge com o Calamidade_Awakening (Etapa 4.18.3): o <b>unico dono</b> dos efeitos do
 * Calamidade da Forge. Um efeito por perfil de fusao (registrado no construtor do mod, lado comum), aceso pelo
 * {@link ForgePresentationEvent.PhaseChanged} quando a bancada entra em {@code revealing} (o impacto): clarao de luz na
 * convergencia, anel de luz que corre pelo chao e um pilar curto, nas cores do perfil. Preso a bancada
 * ({@code boundTo}): quebrar a bancada apaga o efeito — e so isso (o resultado ja esta no acervo).
 *
 * <p>Nada de {@code film}, conjurador ou {@code shake}: a bancada nunca mexe na camera. A cinematica principal (reliquias,
 * sigilos, feixes, particulas, sons) e desenhada pelo cliente ({@code client.forge.FusionSceneRenderer}); isto so acende
 * o mundo em volta. Recusado pelos limites do Calamidade = a cena sai do mesmo jeito, sem a luz.
 */
public final class ForgeFusionFx {
    /** Duracao do efeito do impacto (ticks). */
    public static final int TICKS = 50;
    /** Alcance de quem ve (blocos). */
    public static final int RANGE = 64;

    private static boolean registered;

    private ForgeFusionFx() {}

    public static ResourceLocation effectId(ResourceLocation profile) {
        return RespectCraft.id("forge/fusion/" + profile.getNamespace() + "/" + profile.getPath().replace(':', '_'));
    }

    /** Construtor do mod: um efeito por perfil e o ouvinte do evento de apresentacao. */
    public static synchronized void register() {
        if (registered) return;
        registered = true;
        for (FusionProfile p : FusionProfiles.values()) define(p);
        NeoForge.EVENT_BUS.addListener((ForgePresentationEvent.PhaseChanged e) -> {
            if (e.to() == ForgePhase.REVEALING && e.from() == ForgePhase.FUSING) impact(e);
        });
        RespectCraft.LOGGER.info("RespectCraft Arcane Forge fusion FX registered on Calamidade_Awakening ({} profiles)", FusionProfiles.values().size());
    }

    private static void define(FusionProfile p) {
        ResourceLocation id = effectId(p.id());
        float k = (float) p.intensity();
        float pillar = p.family() == FusionProfile.Family.DIVINE ? 7F : p.family() == FusionProfile.Family.ABYSSAL ? 1.2F : 3.5F;
        Effects.register(id, new Effects.Definition(TICKS, 2, p.primary(), Effects.Shape.NONE, Effects.Material.NONE, null, null)
                .withRange(RANGE));
        Effects.timeline(id, Timeline.builder(TICKS)
                .phase("impact", 0, TICKS, 2, 30)
                .track("w", keyframe(0, 0F), keyframe(3, 1F, Timeline.Easing.EASE_OUT), keyframe(18, 0.55F),
                        keyframe(TICKS, 0F, Timeline.Easing.SMOOTH))
                .track("ring_r", keyframe(0, 0.3F), keyframe(TICKS, 3.8F * k, Timeline.Easing.EASE_OUT))
                .marker("flash", 0)
                .build());
        Effects.beams(id, Beam.builder(Point.facing(0, -1.4, 0), Point.facing(0, pillar, 0))
                .width(0.04F, 0.32F * k).color(p.accent(), p.primary()).intensity(1.0F * k).noise(0.03F)
                .pulses(1, 0.2F, 0.5F).track(Beam.Param.WEIGHT, "w").weightPhase("impact").build());
        Effects.lights(id,
                Light.point(Point.facing(0, 0.2, 0)).color(p.primary()).radius(5F * k).falloff(1.4F).intensity(1.4F * k)
                        .track(Light.Param.WEIGHT, "w").weightPhase("impact").build(),
                Light.ring(Point.facing(0, -1.3, 0), 0.3F, 0.45F).color(p.secondary()).intensity(1.0F * k).height(0.8F)
                        .track(Light.Param.RADIUS, "ring_r").weightPhase("impact").build());
    }

    private static void impact(ForgePresentationEvent.PhaseChanged e) {
        ArcaneForgeBlockEntity be = e.forge();
        ResourceLocation profile = be.fusionProfile();
        if (profile == null) return; // apresentacao sem cena (comando de desenvolvimento): so o clip da bancada
        Direction facing = be.getBlockState().hasProperty(ArcaneForgeBlock.FACING)
                ? be.getBlockState().getValue(ArcaneForgeBlock.FACING) : Direction.NORTH;
        Vec3 local = ForgeAnchors.point("fx_impact", facing);
        if (local == null) local = new Vec3(0.5, 1.4, 0.5);
        Vec3 at = Vec3.atLowerCornerOf(be.getBlockPos()).add(local);
        Optional<Effects.Handle> handle = Effects.start(effectId(FusionProfiles.get(profile).id()), e.level(),
                Placement.at(at).withYaw(facing.toYRot()).withSource(EffectSource.block(e.level(), be.getBlockPos())).boundTo(be));
        if (handle.isEmpty()) RespectCraft.LOGGER.debug("Arcane Forge fusion FX at {} refused by Calamidade limits", be.getBlockPos());
    }
}
