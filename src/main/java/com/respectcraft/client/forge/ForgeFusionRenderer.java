package com.respectcraft.client.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.respectcraft.client.holo.HoloConfig;
import com.respectcraft.client.relic.RelicClientConfig;
import com.respectcraft.client.relic.RelicLooks;
import com.respectcraft.client.relic.RelicModelPainter;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicVisualDef;
import com.respectcraft.relic.Relics;
import com.respectcraft.relic.forge.ForgeAnchors;
import com.respectcraft.relic.forge.ForgeFusion;
import com.respectcraft.relic.forge.ForgePhase;
import com.respectcraft.relic.forge.ForgeShow;
import com.respectcraft.relic.forge.block.ArcaneForgeBlock;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;

/**
 * Cliente: os modelos das reliquias na cinematica da Arcane Forge (Etapa 4.18.3). Durante {@code FUSING} os
 * ingredientes da cena ({@link ForgeShow}, que chega pela update tag do block entity) saem da origem, convergem,
 * orbitam e sao absorvidos no nucleo pela coreografia da familia ({@link ForgeFusion.Motion}); em {@code REVEALING} o
 * resultado se materializa em {@code fx_result} e em {@code COMPLETED} assenta e some (vai para o acervo).
 *
 * <p>So desenho, sem estado: tudo sai da fase, do instante da fase e da cena; nada e criado por tick, nada fica vivo
 * depois da fase. Orcamento: no maximo {@code MAX_INPUTS + 1} modelos por bancada, so a ate {@link #RANGE} blocos da
 * camera. Respeita {@code RelicClientConfig.show()} (desligado = nada), a opcao propria {@code forge.cinematic}, o
 * movimento reduzido do holograma ({@link HoloConfig#reducedMotion()}: sem giro, quique ou tremor; os modelos so
 * deslizam e somem) e modelos ausentes (pulados; o efeito Calamidade continua).
 */
public final class ForgeFusionRenderer {
    private ForgeFusionRenderer() {}

    static final double RANGE = 48.0;
    private static final float INPUT_SIZE = 0.32F, RESULT_SIZE = 0.48F;

    public static void render(ArcaneForgeBlockEntity be, float partialTick, PoseStack stack, MultiBufferSource buffers, int light) {
        ForgeShow show = be.show();
        ForgePhase phase = be.phase();
        if (show == null || !phase.presenting() || be.getLevel() == null) return;
        if (!RelicClientConfig.show() || !RelicClientConfig.forgeCinematic()) return;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (cam.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) > RANGE * RANGE) return;
        float age = Math.max(0F, (float) (be.getLevel().getGameTime() - be.phaseStart()) + partialTick);
        float p = ForgeFusion.progress(phase, show.tier(), age);
        Direction facing = be.getBlockState().hasProperty(ArcaneForgeBlock.FACING) ? be.getBlockState().getValue(ArcaneForgeBlock.FACING) : Direction.NORTH;
        boolean still = HoloConfig.reducedMotion() || HoloConfig.motion() <= 0F;
        double seconds = (be.getLevel().getGameTime() + partialTick) / 20.0;
        try {
            if (phase == ForgePhase.FUSING) {
                List<ForgeShow.Piece> inputs = show.inputs();
                for (int i = 0; i < inputs.size(); i++) {
                    drawInput(stack, buffers, light, show, inputs.get(i), i, inputs.size(), p, facing, still, seconds);
                }
            } else {
                drawResult(stack, buffers, show, phase, p, facing, still, seconds);
            }
        } catch (RuntimeException e) {
            // Apresentacao nunca derruba o frame: sem modelos desta vez.
            com.respectcraft.RespectCraft.LOGGER.debug("Arcane Forge cinematic render skipped: {}", e.toString());
        }
    }

    private static void drawInput(PoseStack stack, MultiBufferSource buffers, int light, ForgeShow show, ForgeShow.Piece piece,
                                  int index, int count, float p, Direction facing, boolean still, double seconds) {
        ForgeFusion.Motion motion = show.family().motion();
        Vec3 origin = anchor("fx_ingredient_origin", facing, new Vec3(0.5, 1.45, 0.5));
        Vec3 orbit = anchor("fx_orbit_center", facing, new Vec3(0.5, 1.7, 0.5));
        Vec3 core = anchor("fx_convergence", facing, new Vec3(0.5, 1.75, 0.5));
        float conv = ForgeFusion.CONVERGENCE_END, acc = ForgeFusion.ACCUMULATION_START;
        double baseAngle = Math.PI * 2 * index / Math.max(1, count) + Math.toRadians(facing.toYRot());
        double radius, height, angle = baseAngle, scale = 1;
        if (p < conv) {
            float t = smooth(p / conv);
            double startY = switch (motion) {
                case RISE -> 0.35;
                case DESCEND -> 2.7;
                case SINK -> orbit.y + 0.6;
                default -> origin.y;
            };
            radius = Mth.lerp(t, 0.75, 0.45);
            height = Mth.lerp(t, startY, orbit.y);
            scale = Mth.lerp(t, 0.6, 1.0);
        } else if (p < acc) {
            radius = 0.45;
            height = orbit.y;
        } else {
            float t = (p - acc) / (1F - acc);
            radius = Mth.lerp(ease(t), 0.45, 0.0);
            height = Mth.lerp(t, orbit.y, core.y);
            // O ingrediente consumido e absorvido; a copia principal (evolucao) fica e chega ao nucleo inteira.
            scale = piece.consumed() ? Math.max(0, 1 - ease(t)) : 1.0;
        }
        if (!still) {
            angle += switch (motion) {
                case SPIRAL -> p * Math.PI * 3;
                case DRIFT -> p * Math.PI * 0.8;
                case STEP -> Math.floor(p * 12) / 12 * Math.PI * 2;
                case WRENCH -> p * Math.PI * 4 + Math.sin(seconds * 23 + index) * 0.15 * p;
                case DIRECT -> 0;
                default -> p * Math.PI * 1.5;
            };
            if (motion == ForgeFusion.Motion.BOUNCE) height += Math.abs(Math.sin(p * Math.PI * 5)) * 0.35 * (1 - p);
            if (motion == ForgeFusion.Motion.SINK && p >= conv) height -= Math.sin((p - conv) * Math.PI) * 0.2;
        }
        if (scale <= 0.01) return;
        double x = orbit.x + Math.cos(angle) * radius;
        double z = orbit.z + Math.sin(angle) * radius;
        float spin = still ? 0F : (float) (seconds * 40 % 360);
        draw(stack, buffers, piece, new Vec3(x, height, z), (float) (INPUT_SIZE * scale), spin, light, 1F, seconds);
    }

    private static void drawResult(PoseStack stack, MultiBufferSource buffers, ForgeShow show, ForgePhase phase, float p,
                                   Direction facing, boolean still, double seconds) {
        Vec3 at = anchor("fx_result", facing, new Vec3(0.5, 1.95, 0.5));
        double scale;
        if (phase == ForgePhase.REVEALING) {
            float t = Math.min(1F, p / ForgeFusion.MATERIALIZED);
            // O comico passa do ponto e volta (overshoot); os outros assentam.
            scale = show.family() == ForgeFusion.Family.COMEDIC && !still ? overshoot(t) : ease(t);
        } else {
            scale = p < 0.75F ? 1.0 : Math.max(0, 1 - (p - 0.75F) / 0.25F);
        }
        if (scale <= 0.01) return;
        double bob = still ? 0 : Math.sin(seconds * 2.0) * 0.03;
        float spin = still ? 0F : (float) (seconds * 25 % 360);
        draw(stack, buffers, show.result(), at.add(0, bob, 0), (float) (RESULT_SIZE * show.tier().scale() * 0.8 * scale), spin,
                LightTexture.FULL_BRIGHT, 1F, seconds);
    }

    private static void draw(PoseStack stack, MultiBufferSource buffers, ForgeShow.Piece piece, Vec3 at, float size, float spin,
                             int light, float glow, double seconds) {
        RelicDefinition def = Relics.get(piece.definition());
        if (def == null || def.visual().primary().isEmpty()) return;
        RelicVisualDef.Element e = def.visual().primary().get();
        BakedGeoModel geo = RelicModelPainter.model(def, e);
        if (geo == null) return;
        float[] b = RelicModelPainter.bounds(geo, e.model());
        float ext = Math.max(0.05F, Math.max(b[3] - b[0], Math.max(b[4] - b[1], b[5] - b[2])));
        float scale = size / ext;
        stack.pushPose();
        try {
            stack.translate(at.x, at.y, at.z);
            stack.mulPose(Axis.YP.rotationDegrees(spin));
            stack.scale(scale, scale, scale);
            stack.translate(-(b[0] + b[3]) / 2F, -(b[1] + b[4]) / 2F, -(b[2] + b[5]) / 2F);
            RelicModelPainter.paint(stack, buffers, def, e, RelicLooks.of(def, piece.cosmeticSeed(), piece.quality(), piece.visualStage()),
                    light, OverlayTexture.NO_OVERLAY, seconds + (piece.cosmeticSeed() & 0xFFFF) / 997.0, glow);
        } finally {
            stack.popPose();
        }
    }

    private static Vec3 anchor(String name, Direction facing, Vec3 fallback) {
        Vec3 v = ForgeAnchors.point(name, facing);
        return v == null ? fallback : v;
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return 1 - (1 - t) * (1 - t);
    }

    private static float overshoot(float t) {
        t = Mth.clamp(t, 0F, 1F);
        float c = 1.70158F;
        float u = t - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }
}
