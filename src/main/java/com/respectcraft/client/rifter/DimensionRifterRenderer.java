package com.respectcraft.client.rifter;

import com.respectcraft.RespectCraft;
import com.respectcraft.rifter.DimensionRifter;
import com.respectcraft.rifter.block.DimensionRifterBlockEntity;
import com.respectcraft.rifter.block.DimensionRifterItem;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Client only: GeckoLib renderer of the Dimension Rifter (Dimension Rifter Phase 1). The block entity lives only in the
 * lower half, so the 16×32×16 model is drawn exactly once; the upper half renders nothing (INVISIBLE). Delivered assets
 * without changes: {@code geo/block/dimension_rifter.geo.json}, {@code animations/block/dimension_rifter.animation.json},
 * {@code textures/block/dimension_rifter.png} and the emissive {@code dimension_rifter_glowmask.png}
 * ({@link AutoGlowingGeoLayer}, full-bright, no shader needed). Facing comes from the block state ({@code FACING}),
 * handled by {@link GeoBlockRenderer#rotateBlock}.
 */
public final class DimensionRifterRenderer extends GeoBlockRenderer<DimensionRifterBlockEntity> {
    /** Culling box: both halves plus the floating crown, so the top never pops out at the screen edge. */
    private static final double TOP = 2.25;

    public DimensionRifterRenderer(BlockEntityRendererProvider.Context context) {
        super(new DefaultedBlockGeoModel<>(RespectCraft.id(DimensionRifter.ID)));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public AABB getRenderBoundingBox(DimensionRifterBlockEntity be) {
        var p = be.getBlockPos();
        return new AABB(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + TOP, p.getZ() + 1);
    }

    /** Distance-aware: beyond this the vanilla dispatcher skips the model entirely (blocks). */
    @Override
    public int getViewDistance() { return 80; }

    /** Inventory / hand renderer with the same model, texture and glow (display transforms from the item model). */
    public static GeoRenderProvider itemProvider() {
        return new GeoRenderProvider() {
            private GeoItemRenderer<DimensionRifterItem> renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new GeoItemRenderer<>(new DefaultedBlockGeoModel<DimensionRifterItem>(RespectCraft.id(DimensionRifter.ID)));
                    renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
                }
                return renderer;
            }
        };
    }
}
