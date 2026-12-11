package com.respectcraft.client.forge;

import com.respectcraft.RespectCraft;
import com.respectcraft.relic.forge.ArcaneForge;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.block.ArcaneForgeItem;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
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
    private static final double TOP = 2.25;

    public ArcaneForgeRenderer(BlockEntityRendererProvider.Context context) {
        super(new DefaultedBlockGeoModel<>(RespectCraft.id(ArcaneForge.ID)));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public AABB getRenderBoundingBox(ArcaneForgeBlockEntity be) {
        var p = be.getBlockPos();
        return new AABB(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + TOP, p.getZ() + 1);
    }

    @Override
    public int getViewDistance() { return 80; }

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
