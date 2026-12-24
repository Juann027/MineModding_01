package com.respectcraft.client.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.respectcraft.RespectCraft;
import com.respectcraft.client.holo.HoloConfig;
import com.respectcraft.client.relic.RelicLooks;
import com.respectcraft.client.relic.RelicModelPainter;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicVisualDef;
import com.respectcraft.relic.Relics;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.fusion.FusionChoreography;
import com.respectcraft.relic.forge.fusion.FusionChoreography.Pose;
import com.respectcraft.relic.forge.fusion.FusionProfile;
import com.respectcraft.relic.forge.fusion.FusionProfile.Beat;
import com.respectcraft.relic.forge.fusion.FusionScene;
import com.respectcraft.relic.forge.fusion.FusionTimeline;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;

/**
 * Cliente: desenho da cena de fusao sobre a Arcane Forge (Etapa 4.18.3), chamado pelo {@link ArcaneForgeRenderer} no
 * espaco do bloco de baixo. Camadas: sigilo do chao (anel de runas + desenho da familia) → feixes → nucleo → reliquias
 * (mesmo {@link RelicModelPainter} do corpo e da vitrine, com a aparencia de cada copia) → onda de choque → resultado
 * (halo + nome e qualidade) → clarao. So {@code RenderType} vanilla (aditivos), nada de shader ou passada nova, sem
 * alocacao por quadro alem dos vetores pequenos. Linhas/aneis/feixes: {@code lightning} (aditivo, com culling: quads
 * nos dois sentidos); sprites (runas, brilho): {@code entityTranslucentEmissive} (alfa da textura, sem culling). Movimento reduzido: sem giro, sem sobressalto e sem clarao.
 */
public final class FusionSceneRenderer {
    private FusionSceneRenderer() {}

    private static final ResourceLocation RUNES = RespectCraft.id("textures/gui/holo/rune_ring.png");
    private static final ResourceLocation ORB = RespectCraft.id("textures/gui/holo/orb.png");
    private static final int FULL = LightTexture.FULL_BRIGHT;

    /** Tamanho de exibicao (blocos) de um ingrediente e do resultado. */
    public static final float INGREDIENT_SIZE = 0.46F, RESULT_SIZE = 0.56F;

    public static void render(ArcaneForgeBlockEntity be, float partial, PoseStack ps, MultiBufferSource buffers) {
        FusionScenes.Active a = FusionScenes.get(be.getBlockPos());
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (a == null || level == null) return;
        double t = a.time(level, partial);
        FusionTimeline tl = a.scene.timeline();
        if (t < 0 || tl.finished(t)) return;
        FusionProfile p = a.profile;
        FusionChoreography.Frame frame = FusionChoreography.forgeFrame();
        boolean reduced = HoloConfig.reducedMotion();
        double motion = reduced ? 0 : 1;
        boolean low = ForgeClientConfig.quality() == ForgeClientConfig.Quality.LOW;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 camLocal = cam.getPosition().subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
        double core = FusionChoreography.core(tl, t);

        sigil(ps, buffers, a, p, frame, tl, t, motion, low);
        beams(ps, buffers, a, p, frame, tl, t, motion, camLocal, core);
        coreGlow(ps, buffers, a, p, frame, cam, core, t, motion);
        ingredients(ps, buffers, a, p, frame, tl, t, motion);
        shock(ps, buffers, a, p, frame, tl, t);
        result(ps, buffers, a, p, frame, tl, t, motion, cam, mc.font);
        double flash = FusionChoreography.flash(p, tl, t);
        if (flash > 0 && !reduced && ForgeClientConfig.flashes()) {
            double[] v = FusionScenes.local(a.facing, frame.convergence()[0], frame.convergence()[1], frame.convergence()[2]);
            billboard(ps, buffers.getBuffer(RenderType.entityTranslucentEmissive(ORB)), cam, v[0], v[1], v[2], (float) (0.8 + 1.5 * flash), 0xFFFFFFFF,
                    (float) Math.min(0.85, flash));
        }
    }

    // ------------------------------------------------------------------------------------------------ camadas

    private static void sigil(PoseStack ps, MultiBufferSource buffers, FusionScenes.Active a, FusionProfile p, FusionChoreography.Frame f,
                              FusionTimeline tl, double t, double motion, boolean low) {
        double vis = FusionChoreography.sigil(tl, t);
        if (vis <= 0.01 || p.sigil() == FusionProfile.Sigil.NONE) return;
        double[] g = FusionScenes.local(a.facing, f.ground()[0], f.ground()[1], f.ground()[2]);
        float y = (float) g[1] + 0.03F;
        float pulse = (float) (0.85 + 0.15 * Math.sin(t * 0.25) * motion) * (float) vis;
        float spin = (float) (t * 0.6 * motion);
        float size = 2.4F * (float) (0.6 + 0.4 * vis);
        VertexConsumer tex = buffers.getBuffer(RenderType.entityTranslucentEmissive(RUNES));
        flatTextured(ps, tex, g[0], y, g[2], size, spin, p.primary(), 0.85F * pulse);
        if (p.rings() >= 2 && !low) flatTextured(ps, tex, g[0], y + 0.005F, g[2], size * 0.62F, -spin * 1.6F, p.secondary(), 0.7F * pulse);
        if (p.rings() >= 3 && !low) flatTextured(ps, tex, g[0], y + 0.01F, g[2], size * 1.35F, spin * 0.5F, p.accent(), 0.35F * pulse);
        VertexConsumer line = buffers.getBuffer(RenderType.lightning());
        float r = size * 0.36F, w = 0.025F;
        int col = p.primary();
        float al = 0.75F * pulse;
        double rot = Math.toRadians(spin);
        switch (p.sigil()) {
            case STAR -> polygram(ps, line, g[0], y, g[2], r, 8, 3, rot, w, col, al);
            case PENTAGRAM -> {
                polygram(ps, line, g[0], y, g[2], r, 5, 2, rot, w, col, al);
                ring(ps, line, g[0], y, g[2], r * 1.08F, r * 1.08F + w, col, al);
            }
            case CLOCK -> {
                for (int k = 0; k < 12; k++) {
                    double ang = Math.PI * 2 * k / 12;
                    float r0 = r * (k % 3 == 0 ? 0.78F : 0.86F);
                    strip(ps, line, g[0] + Math.cos(ang) * r0, y, g[2] + Math.sin(ang) * r0, g[0] + Math.cos(ang) * r, y,
                            g[2] + Math.sin(ang) * r, w, col, al);
                }
                // ponteiros: o longo da a volta na cena inteira, o curto 1/12 dela (parados com movimento reduzido)
                double u = motion > 0 ? t / tl.total() : 0.3;
                double hl = -Math.PI / 2 + Math.PI * 2 * u * 3, hs = -Math.PI / 2 + Math.PI * 2 * u / 4;
                strip(ps, line, g[0], y, g[2], g[0] + Math.cos(hl) * r * 0.72, y, g[2] + Math.sin(hl) * r * 0.72, w * 1.4F, p.secondary(), al);
                strip(ps, line, g[0], y, g[2], g[0] + Math.cos(hs) * r * 0.45, y, g[2] + Math.sin(hs) * r * 0.45, w * 2F, p.secondary(), al);
            }
            case HALO -> {
                for (int k = 0; k < 3; k++) ring(ps, line, g[0], y, g[2], r * (0.4F + 0.3F * k), r * (0.4F + 0.3F * k) + w, col, al * (1 - k * 0.2F));
            }
            case CIRCUIT -> {
                float s = r * 0.9F;
                for (int k = -2; k <= 2; k++) {
                    float o = s * k / 2.5F;
                    strip(ps, line, g[0] - s, y, g[2] + o, g[0] + s, y, g[2] + o, w * 0.7F, col, al * 0.6F);
                    strip(ps, line, g[0] + o, y, g[2] - s, g[0] + o, y, g[2] + s, w * 0.7F, col, al * 0.6F);
                }
                // trilhas que acendem em sequencia
                int lit = (int) (t / 3) % 4;
                strip(ps, line, g[0] - s, y + 0.002, g[2] + s * (lit - 1.5) / 2.5, g[0] + s, y + 0.002, g[2] + s * (lit - 1.5) / 2.5,
                        w * 1.5F, p.secondary(), al);
            }
            case ROOTS -> {
                for (int k = 0; k < 8; k++) {
                    double ang = Math.PI * 2 * k / 8 + rot * 0.3;
                    double px = g[0], pz = g[2];
                    for (int s = 1; s <= 6; s++) {
                        double rr = r * s / 6.0, wob = 0.25 * Math.sin(s * 1.7 + k);
                        double nx = g[0] + Math.cos(ang + wob) * rr, nz = g[2] + Math.sin(ang + wob) * rr;
                        strip(ps, line, px, y, pz, nx, y, nz, w * (1.4F - s * 0.15F), col, al);
                        px = nx;
                        pz = nz;
                    }
                }
            }
            case VOID -> {
                for (int arm = 0; arm < 3; arm++) {
                    double px = g[0], pz = g[2];
                    for (int s = 1; s <= 16; s++) {
                        double rr = r * 1.1 * s / 16.0, ang = rot * 2 + arm * Math.PI * 2 / 3 + s * 0.32;
                        double nx = g[0] + Math.cos(ang) * rr, nz = g[2] + Math.sin(ang) * rr;
                        strip(ps, line, px, y, pz, nx, y, nz, w, p.secondary() | 0xFF000000, al);
                        px = nx;
                        pz = nz;
                    }
                }
                ring(ps, line, g[0], y, g[2], r * 1.1F, r * 1.1F + w * 2, col, al);
            }
            default -> { }
        }
    }

    private static void beams(PoseStack ps, MultiBufferSource buffers, FusionScenes.Active a, FusionProfile p, FusionChoreography.Frame f,
                              FusionTimeline tl, double t, double motion, Vec3 cam, double core) {
        Beat beat = tl.beatAt(t);
        if (p.beams() == FusionProfile.BeamStyle.NONE || !(beat == Beat.CONVERGE || beat == Beat.RESONATE)) return;
        float strength = (float) (beat == Beat.CONVERGE ? 0.35 * tl.progress(Beat.CONVERGE, t) : 0.35 + 0.65 * tl.progress(Beat.RESONATE, t));
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        double[] v = FusionScenes.local(a.facing, f.convergence()[0], f.convergence()[1], f.convergence()[2]);
        int n = a.scene.ingredients().size();
        if (p.beams() == FusionProfile.BeamStyle.PILLAR) {
            double[] g = FusionScenes.local(a.facing, f.ground()[0], f.ground()[1], f.ground()[2]);
            ribbon(ps, vc, cam, g[0], g[1], g[2], v[0], v[1] + 1.2, v[2], 0.08F + 0.12F * strength, p.primary(), 0.5F * strength);
        }
        for (int i = 0; i < n; i++) {
            Pose q = FusionChoreography.ingredient(p, tl, f, i, n, a.scene.ingredients().get(i).consumed(), t, motion, a.scene.phase());
            if (!q.visible()) continue;
            double[] s = FusionScenes.local(a.facing, q.x(), q.y(), q.z());
            float w = 0.025F + 0.04F * strength;
            switch (p.beams()) {
                case ARC -> {
                    double bulge = 0.35 + 0.1 * Math.sin(t * 0.2 + i);
                    double px = s[0], py = s[1], pz = s[2];
                    for (int k = 1; k <= 10; k++) {
                        double u = k / 10.0;
                        double mx = (s[0] + v[0]) / 2, my = Math.max(s[1], v[1]) + bulge, mz = (s[2] + v[2]) / 2;
                        double nx = bez(s[0], mx, v[0], u), ny = bez(s[1], my, v[1], u), nz = bez(s[2], mz, v[2], u);
                        ribbon(ps, vc, cam, px, py, pz, nx, ny, nz, w, i % 2 == 0 ? p.primary() : p.secondary(), 0.6F * strength);
                        px = nx;
                        py = ny;
                        pz = nz;
                    }
                }
                case LIGHTNING -> {
                    // poligonal que muda a cada 2 ticks (deterministica pelo tick, igual para todos)
                    long seed = (long) (t / 2) * 31 + i * 7919L;
                    double px = s[0], py = s[1], pz = s[2];
                    for (int k = 1; k <= 6; k++) {
                        double u = k / 6.0, j = k == 6 ? 0 : 0.09;
                        double nx = s[0] + (v[0] - s[0]) * u + j * noise(seed, k), ny = s[1] + (v[1] - s[1]) * u + j * noise(seed, k + 11),
                                nz = s[2] + (v[2] - s[2]) * u + j * noise(seed, k + 23);
                        ribbon(ps, vc, cam, px, py, pz, nx, ny, nz, w, p.accent(), 0.8F * strength);
                        px = nx;
                        py = ny;
                        pz = nz;
                    }
                }
                default -> {
                    ribbon(ps, vc, cam, s[0], s[1], s[2], v[0], v[1], v[2], w * 2.2F, p.primary(), 0.35F * strength);
                    ribbon(ps, vc, cam, s[0], s[1], s[2], v[0], v[1], v[2], w * 0.6F, p.accent(), 0.8F * strength);
                }
            }
        }
    }

    private static void coreGlow(PoseStack ps, MultiBufferSource buffers, FusionScenes.Active a, FusionProfile p, FusionChoreography.Frame f,
                                 Camera cam, double core, double t, double motion) {
        if (core <= 0.01) return;
        double[] v = FusionScenes.local(a.facing, f.convergence()[0], f.convergence()[1], f.convergence()[2]);
        float throb = (float) (1 + 0.12 * Math.sin(t * (0.6 + core)) * motion);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(ORB));
        // pequeno enquanto as reliquias orbitam perto dele; cresce de verdade so na ressonancia (core > 0,45)
        float grow = (float) Math.max(0, core - 0.45) / 0.55F;
        billboard(ps, vc, cam, v[0], v[1], v[2], (0.16F + 0.18F * (float) core + 0.75F * grow) * throb, p.primary(), 0.25F + 0.55F * (float) core);
        billboard(ps, vc, cam, v[0], v[1], v[2], (0.07F + 0.1F * (float) core + 0.3F * grow) * throb, p.accent(), 0.5F + 0.5F * (float) core);
    }

    private static void ingredients(PoseStack ps, MultiBufferSource buffers, FusionScenes.Active a, FusionProfile p, FusionChoreography.Frame f,
                                    FusionTimeline tl, double t, double motion) {
        int n = a.scene.ingredients().size();
        for (int i = 0; i < n; i++) {
            FusionScene.Part part = a.scene.ingredients().get(i);
            Pose q = FusionChoreography.ingredient(p, tl, f, i, n, part.consumed(), t, motion, a.scene.phase());
            if (!q.visible()) continue;
            float size = INGREDIENT_SIZE * (float) (q.scale() * q.alpha());
            // halo suave atras de cada reliquia (le a silhueta contra o ceu e o modelo da bancada)
            double[] at = FusionScenes.local(a.facing, q.x(), q.y(), q.z());
            billboard(ps, buffers.getBuffer(RenderType.entityTranslucentEmissive(ORB)), Minecraft.getInstance().gameRenderer.getMainCamera(),
                    at[0], at[1], at[2], size * (0.85F + 0.35F * (float) q.glow()), i % 2 == 0 ? p.primary() : p.secondary(),
                    (0.12F + 0.25F * (float) q.glow()) * (float) q.alpha());
            model(ps, buffers, a, part, q, size, t + i * 13.0);
        }
    }

    private static void shock(PoseStack ps, MultiBufferSource buffers, FusionScenes.Active a, FusionProfile p, FusionChoreography.Frame f,
                              FusionTimeline tl, double t) {
        double s = FusionChoreography.shock(tl, t);
        if (s < 0) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        double[] g = FusionScenes.local(a.facing, f.ground()[0], f.ground()[1], f.ground()[2]);
        double[] v = FusionScenes.local(a.facing, f.convergence()[0], f.convergence()[1], f.convergence()[2]);
        float r = (float) (0.2 + 3.2 * s * p.intensity()), al = (float) (0.8 * (1 - s));
        ring(ps, vc, g[0], (float) g[1] + 0.05F, g[2], r, r + 0.12F * (1 - (float) s) + 0.02F, p.secondary(), al);
        float r2 = (float) (0.1 + 1.6 * s);
        ring(ps, vc, v[0], (float) v[1], v[2], r2, r2 + 0.06F, p.accent(), al);
    }

    private static void result(PoseStack ps, MultiBufferSource buffers, FusionScenes.Active a, FusionProfile p, FusionChoreography.Frame f,
                               FusionTimeline tl, double t, double motion, Camera cam, Font font) {
        Pose q = FusionChoreography.result(p, tl, f, t, motion);
        if (!q.visible()) return;
        RelicDefinition def = Relics.get(a.scene.result().definition());
        int rarity = def == null ? p.accent() : def.rarity().color();
        double[] at = FusionScenes.local(a.facing, q.x(), q.y(), q.z());
        // halo atras do resultado, na cor da raridade
        VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(ORB));
        billboard(ps, glow, cam, at[0], at[1], at[2], (float) (0.9 * q.scale() * q.alpha()), rarity, (float) (0.35 + 0.4 * q.glow()) * (float) q.alpha());
        VertexConsumer runes = buffers.getBuffer(RenderType.entityTranslucentEmissive(RUNES));
        ps.pushPose();
        ps.translate(at[0], at[1], at[2]);
        ps.mulPose(cam.rotation());
        ps.mulPose(Axis.ZP.rotationDegrees((float) (t * 1.5 * motion)));
        quadXY(ps, runes, (float) (0.75 * q.scale()), rarity, 0.6F * (float) q.alpha());
        ps.popPose();
        model(ps, buffers, a, a.scene.result(), q, RESULT_SIZE * (float) (q.scale() * q.alpha()), t);
        // nome e qualidade (so o que o servidor mandou: definicao, qualidade, nivel)
        if (ForgeClientConfig.label() && t >= tl.impactAt() + tl.impact() + 4 && def != null) {
            float fade = (float) Math.min(1, (t - tl.impactAt() - tl.impact() - 4) / 8.0) * (float) q.alpha();
            int alpha = Math.max(5, Math.round(255 * fade));
            Component name = Component.translatable(def.translationKey());
            Component detail = Component.translatable(a.scene.evolve() ? "forge.respectcraft.scene.evolved" : "forge.respectcraft.scene.created",
                    Math.round(a.scene.result().quality() * 100), Math.max(0, a.scene.resultLevel()));
            ps.pushPose();
            ps.translate(at[0], at[1] + RESULT_SIZE * 0.9 + 0.15, at[2]);
            ps.mulPose(cam.rotation());
            ps.scale(0.018F, -0.018F, 0.018F);
            Matrix4f m = ps.last().pose();
            font.drawInBatch(name, -font.width(name) / 2F, -10, (alpha << 24) | (rarity & 0xFFFFFF), false, m, buffers,
                    Font.DisplayMode.NORMAL, (Math.round(alpha * 0.45F) << 24), FULL);
            font.drawInBatch(detail, -font.width(detail) / 2F, 1, (alpha << 24) | 0xE8E0CC, false, m, buffers,
                    Font.DisplayMode.NORMAL, (Math.round(alpha * 0.45F) << 24), FULL);
            ps.popPose();
        }
    }

    // ------------------------------------------------------------------------------------------------ reliquia

    private static void model(PoseStack ps, MultiBufferSource buffers, FusionScenes.Active a, FusionScene.Part part, Pose q, float size,
                              double seconds) {
        if (size <= 0.005F) return;
        RelicDefinition def = Relics.get(part.definition());
        if (def == null) return;
        RelicVisualDef.Element e = def.visual().primary().orElse(null);
        BakedGeoModel geo = e == null ? null : RelicModelPainter.model(def, e);
        if (geo == null) {
            icon(ps, buffers, a, part, q, size);
            return;
        }
        float[] b = RelicModelPainter.bounds(geo, e.model());
        float ext = Math.max(0.05F, Math.max(b[3] - b[0], Math.max(b[4] - b[1], b[5] - b[2])));
        double[] at = FusionScenes.local(a.facing, q.x(), q.y(), q.z());
        ps.pushPose();
        ps.translate(at[0], at[1], at[2]);
        ps.mulPose(Axis.YP.rotationDegrees((float) q.spin() + a.facing.toYRot()));
        float k = size / ext;
        ps.scale(k, k, k);
        ps.translate(-(b[0] + b[3]) / 2F, -(b[1] + b[4]) / 2F, -(b[2] + b[5]) / 2F);
        RelicModelPainter.paint(ps, buffers, def, e, RelicLooks.of(def, part.cosmeticSeed(), part.quality(), part.visualStage()), FULL,
                OverlayTexture.NO_OVERLAY, seconds / 20.0, (float) Math.min(1, 0.6 + q.glow() * 0.4));
        ps.popPose();
    }

    private static final java.util.Map<ResourceLocation, net.minecraft.world.item.ItemStack> TEMPLATES = new java.util.HashMap<>();

    /**
     * Reliquia sem modelo 3D (materiais, fragmentos): o item dela (o mesmo icone do inventario e do menu K), virado para a
     * camera com um leve balanco — o fallback de sprite da vitrine.
     */
    private static void icon(PoseStack ps, MultiBufferSource buffers, FusionScenes.Active a, FusionScene.Part part, Pose q, float size) {
        net.minecraft.world.item.ItemStack stack = TEMPLATES.computeIfAbsent(part.definition(), com.respectcraft.relic.RelicItems::template);
        if (stack.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        double[] at = FusionScenes.local(a.facing, q.x(), q.y(), q.z());
        ps.pushPose();
        ps.translate(at[0], at[1], at[2]);
        ps.mulPose(Axis.YP.rotationDegrees(180F - mc.gameRenderer.getMainCamera().getYRot() + (float) (Math.sin(Math.toRadians(q.spin())) * 25)));
        float k = size * 1.6F;
        ps.scale(k, k, k);
        mc.getItemRenderer().renderStatic(stack, net.minecraft.world.item.ItemDisplayContext.FIXED, FULL, OverlayTexture.NO_OVERLAY, ps, buffers,
                mc.level, (int) part.cosmeticSeed());
        ps.popPose();
    }

    /** Limpa os caches visuais (logout/recarga). */
    public static void clear() { TEMPLATES.clear(); }

    // ------------------------------------------------------------------------------------------------ primitivas

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, double x, double y, double z, int argb, float alpha) {
        vc.addVertex(pose, (float) x, (float) y, (float) z).setColor(r(argb), g(argb), bl(argb), Math.round(255 * clamp(alpha)));
    }

    /** Vertice texturizado ({@code entityTranslucentEmissive}: alfa da textura × alfa do vertice, sem culling). */
    private static void textured(VertexConsumer vc, PoseStack.Pose pose, double x, double y, double z, float u, float v, int argb, float alpha) {
        vc.addVertex(pose, (float) x, (float) y, (float) z).setColor(r(argb), g(argb), bl(argb), Math.round(255 * clamp(alpha)))
                .setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL).setNormal(pose, 0, 1, 0);
    }

    /** Quadrilatero de cor nos dois sentidos (os tipos aditivos vanilla tem culling). */
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, double[] a, double[] b, double[] c, double[] d, int argb, float alpha) {
        vertex(vc, pose, a[0], a[1], a[2], argb, alpha);
        vertex(vc, pose, b[0], b[1], b[2], argb, alpha);
        vertex(vc, pose, c[0], c[1], c[2], argb, alpha);
        vertex(vc, pose, d[0], d[1], d[2], argb, alpha);
        vertex(vc, pose, d[0], d[1], d[2], argb, alpha);
        vertex(vc, pose, c[0], c[1], c[2], argb, alpha);
        vertex(vc, pose, b[0], b[1], b[2], argb, alpha);
        vertex(vc, pose, a[0], a[1], a[2], argb, alpha);
    }

    /** Faixa achatada no plano XZ (linhas do sigilo). */
    private static void strip(PoseStack ps, VertexConsumer vc, double x0, double y, double z0, double x1, double y1, double z1, float w,
                              int argb, float alpha) {
        double dx = x1 - x0, dz = z1 - z0, len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-6) return;
        double nx = -dz / len * w / 2, nz = dx / len * w / 2;
        quad(vc, ps.last(), new double[]{x0 + nx, y, z0 + nz}, new double[]{x0 - nx, y, z0 - nz}, new double[]{x1 - nx, y1, z1 - nz},
                new double[]{x1 + nx, y1, z1 + nz}, argb, alpha);
    }

    /** Faixa virada para a camera entre dois pontos (feixes). */
    private static void ribbon(PoseStack ps, VertexConsumer vc, Vec3 cam, double x0, double y0, double z0, double x1, double y1, double z1,
                               float w, int argb, float alpha) {
        Vector3f dir = new Vector3f((float) (x1 - x0), (float) (y1 - y0), (float) (z1 - z0));
        Vector3f toCam = new Vector3f((float) (cam.x - (x0 + x1) / 2), (float) (cam.y - (y0 + y1) / 2), (float) (cam.z - (z0 + z1) / 2));
        Vector3f side = dir.cross(toCam, new Vector3f());
        if (side.lengthSquared() < 1e-8F) return;
        side.normalize(w / 2);
        quad(vc, ps.last(), new double[]{x0 + side.x, y0 + side.y, z0 + side.z}, new double[]{x0 - side.x, y0 - side.y, z0 - side.z},
                new double[]{x1 - side.x, y1 - side.y, z1 - side.z}, new double[]{x1 + side.x, y1 + side.y, z1 + side.z}, argb, alpha);
    }

    /** Anel achatado no plano XZ. */
    private static void ring(PoseStack ps, VertexConsumer vc, double cx, float y, double cz, float r0, float r1, int argb, float alpha) {
        int seg = 48;
        for (int k = 0; k < seg; k++) {
            double a0 = Math.PI * 2 * k / seg, a1 = Math.PI * 2 * (k + 1) / seg;
            quad(vc, ps.last(), new double[]{cx + Math.cos(a0) * r0, y, cz + Math.sin(a0) * r0},
                    new double[]{cx + Math.cos(a0) * r1, y, cz + Math.sin(a0) * r1},
                    new double[]{cx + Math.cos(a1) * r1, y, cz + Math.sin(a1) * r1},
                    new double[]{cx + Math.cos(a1) * r0, y, cz + Math.sin(a1) * r0}, argb, alpha);
        }
    }

    private static void polygram(PoseStack ps, VertexConsumer vc, double cx, float y, double cz, float r, int n, int step, double rot, float w,
                                 int argb, float alpha) {
        for (int k = 0; k < n; k++) {
            double a0 = rot + Math.PI * 2 * k / n, a1 = rot + Math.PI * 2 * ((k + step) % n) / n;
            strip(ps, vc, cx + Math.cos(a0) * r, y, cz + Math.sin(a0) * r, cx + Math.cos(a1) * r, y, cz + Math.sin(a1) * r, w, argb, alpha);
        }
    }

    /** Textura deitada no chao, girada (graus). */
    private static void flatTextured(PoseStack ps, VertexConsumer vc, double cx, float y, double cz, float size, float deg, int argb, float alpha) {
        ps.pushPose();
        ps.translate(cx, y, cz);
        ps.mulPose(Axis.YP.rotationDegrees(deg));
        PoseStack.Pose pose = ps.last();
        float h = size / 2;
        textured(vc, pose, -h, 0, -h, 0, 0, argb, alpha);
        textured(vc, pose, -h, 0, h, 0, 1, argb, alpha);
        textured(vc, pose, h, 0, h, 1, 1, argb, alpha);
        textured(vc, pose, h, 0, -h, 1, 0, argb, alpha);
        ps.popPose();
    }

    /** Quadrado texturizado no plano XY local (depois de girar para a camera). */
    private static void quadXY(PoseStack ps, VertexConsumer vc, float size, int argb, float alpha) {
        PoseStack.Pose pose = ps.last();
        float h = size / 2;
        textured(vc, pose, -h, -h, 0, 0, 1, argb, alpha);
        textured(vc, pose, h, -h, 0, 1, 1, argb, alpha);
        textured(vc, pose, h, h, 0, 1, 0, argb, alpha);
        textured(vc, pose, -h, h, 0, 0, 0, argb, alpha);
    }

    private static void billboard(PoseStack ps, VertexConsumer vc, Camera cam, double x, double y, double z, float size, int argb, float alpha) {
        if (size <= 0.001F || alpha <= 0.003F) return;
        ps.pushPose();
        ps.translate(x, y, z);
        ps.mulPose(cam.rotation());
        quadXY(ps, vc, size, argb, alpha);
        ps.popPose();
    }

    private static double bez(double a, double m, double b, double u) { return (1 - u) * (1 - u) * a + 2 * (1 - u) * u * m + u * u * b; }

    private static double noise(long seed, int k) {
        long h = (seed + k) * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return ((h & 0xFFFF) / 32767.5) - 1.0;
    }

    private static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
    private static int r(int c) { return (c >> 16) & 0xFF; }
    private static int g(int c) { return (c >> 8) & 0xFF; }
    private static int bl(int c) { return c & 0xFF; }
}
