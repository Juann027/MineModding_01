package com.respectcraft.client.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.respectcraft.RespectCraft;
import com.respectcraft.relic.forge.ArcaneForge;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.block.ArcaneForgeItem;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Cliente: renderer GeckoLib da Arcane Forge (Etapa 4.18.2). Desenhado uma vez pela metade de baixo (a de cima e
 * INVISIBLE). Arquivos <b>placeholder</b> por convencao do GeckoLib ({@code geo/block/arcane_forge.geo.json},
 * {@code animations/block/arcane_forge.animation.json}, {@code textures/block/arcane_forge.png} e o
 * {@code arcane_forge_glowmask.png}); o modelo final do dono substitui esses arquivos sem mudar esta classe.
 */
public final class ArcaneForgeRenderer extends GeoBlockRenderer<ArcaneForgeBlockEntity> {
    /** Topo da caixa de desenho: a bancada (2 blocos) e a cinematica da 4.18.3 (ingredientes descendo, resultado). */
    private static final double TOP = 3.0;

    public ArcaneForgeRenderer(BlockEntityRendererProvider.Context context) {
        super(new DefaultedBlockGeoModel<>(RespectCraft.id(ArcaneForge.ID)));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public AABB getRenderBoundingBox(ArcaneForgeBlockEntity be) {
        var p = be.getBlockPos();
        // 4.18.3: as relíquias da cena orbitam até ~0,9 bloco do centro; a caixa cobre a órbita (sem corte na borda da tela).
        return new AABB(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + TOP, p.getZ() + 1).inflate(1, 0, 1);
    }

    @Override
    public int getViewDistance() { return 80; }

    /** Etapa 4.18.3: depois do modelo da bancada, os modelos das reliquias da cinematica (so nas fases de apresentacao). */
    @Override
    public void render(ArcaneForgeBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        super.render(be, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
        ForgeFusionRenderer.render(be, partialTick, poseStack, bufferSource, packedLight);
    }

    public static GeoRenderProvider itemProvider() {
        return new GeoRenderProvider() {
            private GeoItemRenderer<ArcaneForgeItem> renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new GeoItemRenderer<>(new DefaultedBlockGeoModel<ArcaneForgeItem>(RespectCraft.id(ArcaneForge.ID)));
                    renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
                }
                return renderer;
            }
        };
    }
}
