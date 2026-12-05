package com.respectcraft.client.relic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.respectcraft.RespectCraft;
import com.respectcraft.relic.RelicCosmeticDef;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicVisualDef;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

/**
 * Desenho de UM elemento de reliquia ja posicionado (Etapa 4.17): usado pelo corpo do jogador ({@link RelicRenderLayer})
 * e pela vitrine do menu K, para que os dois mostrem exatamente a mesma coisa. Modelo do cache do GeckoLib, animacao de
 * repouso ({@link RelicAnimator}), cor da copia por mascara ({@code overlay}: camada tingida por cima;
 * {@code colorize}: {@link RelicTextureComposer}) e camada emissiva. O {@code stack} chega no espaco do modelo GeckoLib
 * (Y para cima, 1 unidade = 1 bloco).
 */
public final class RelicModelPainter {
    private static final Set<ResourceLocation> MISSING = new HashSet<>();
    private static final Map<ResourceLocation, float[]> BOUNDS = new HashMap<>();

    private RelicModelPainter() {}

    public static BakedGeoModel model(RelicDefinition def, RelicVisualDef.Element e) {
        BakedGeoModel geo = GeckoLibCache.getBakedModels().get(e.model());
        if (geo == null && MISSING.add(e.model())) {
            RespectCraft.LOGGER.error("Relic {} element {}: model {} not found", def.id(), e.id(), e.model());
        }
        return geo;
    }

    /**
     * Desenha o elemento. {@code seconds} = relogio do cliente + fase da copia (loop continuo); {@code glow} 0..1 =
     * intensidade da emissiva (recarga mais apagada); devolve false se o modelo nao existe.
     */
    public static boolean paint(PoseStack stack, MultiBufferSource buffers, RelicDefinition def, RelicVisualDef.Element e,
                                RelicCosmeticDef.Look look, int light, int overlay, double seconds, float glow) {
        BakedGeoModel geo = model(def, e);
        if (geo == null) return false;
        RelicAnimator.Applied pose = null;
        if (e.animation().isPresent() && RelicClientConfig.animate()) {
            RelicVisualDef.Animation a = e.animation().get();
            pose = RelicAnimator.pose(geo, RelicAnimator.clip(a.file(), a.idle()), seconds * a.speed());
        }
        try {
            int gem = look.gem();
            int alpha = Math.round(255 * Math.max(0F, Math.min(1F, glow)));
            if (def.cosmetic().tintMode() == RelicCosmeticDef.TintMode.COLORIZE) {
                ResourceLocation base = RelicTextureComposer.base(def, e, look);
                RelicMeshRenderer.render(stack, geo, buffers.getBuffer(RenderType.entityCutoutNoCull(base)), light, overlay, -1);
                ResourceLocation em = RelicTextureComposer.emissive(def, e, look);
                if (em != null) RelicMeshRenderer.render(stack, geo, buffers.getBuffer(RenderType.entityTranslucentEmissive(em)),
                        LightTexture.FULL_BRIGHT, overlay, (alpha << 24) | 0xFFFFFF);
            } else {
                RelicMeshRenderer.render(stack, geo, buffers.getBuffer(RenderType.entityCutoutNoCull(e.texture())), light, overlay, -1);
                e.tintMask().ifPresent(mask -> RelicMeshRenderer.render(stack, geo,
                        buffers.getBuffer(RenderType.entityTranslucent(mask)), light, overlay, 0xFF000000 | (gem & 0xFFFFFF)));
                e.emissive().ifPresent(tex -> RelicMeshRenderer.render(stack, geo,
                        buffers.getBuffer(RenderType.entityTranslucentEmissive(tex)), LightTexture.FULL_BRIGHT, overlay,
                        (alpha << 24) | (gem & 0xFFFFFF)));
            }
        } finally {
            if (pose != null) pose.restore();
        }
        return true;
    }

    /**
     * Caixa do modelo em repouso (blocos): {min x, min y, min z, max x, max y, max z}. Usada pelo enquadramento
     * automatico da vitrine; aproximada (rotacoes dos ossos ignoradas), calculada uma vez por recarga.
     */
    public static float[] bounds(BakedGeoModel geo, ResourceLocation id) {
        return BOUNDS.computeIfAbsent(id, k -> {
            float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (GeoBone bone : geo.topLevelBones()) collect(bone, b);
            if (b[0] > b[3]) return new float[]{-0.25F, 0F, -0.25F, 0.25F, 0.5F, 0.25F};
            return b;
        });
    }

    private static void collect(GeoBone bone, float[] b) {
        for (GeoCube cube : bone.getCubes()) for (GeoQuad q : cube.quads()) {
            if (q == null) continue;
            for (GeoVertex v : q.vertices()) {
                Vector3f p = v.position();
                b[0] = Math.min(b[0], p.x()); b[1] = Math.min(b[1], p.y()); b[2] = Math.min(b[2], p.z());
                b[3] = Math.max(b[3], p.x()); b[4] = Math.max(b[4], p.y()); b[5] = Math.max(b[5], p.z());
            }
        }
        for (GeoBone child : bone.getChildBones()) collect(child, b);
    }

    public static void clear() {
        MISSING.clear();
        BOUNDS.clear();
    }
}
