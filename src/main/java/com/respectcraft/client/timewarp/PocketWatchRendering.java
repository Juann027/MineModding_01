package com.respectcraft.client.timewarp;

import com.respectcraft.RespectCraft;
import com.respectcraft.dimension.timewarp.AnomalousPocketWatchItem;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * So cliente: renderizador GeckoLib do Anomalous Pocket Watch (Etapa 4.15.6). Usa os assets do dono sem mudanca:
 * {@code geo/item/anomalous_pocket_watch.geo.json}, {@code animations/item/anomalous_pocket_watch.animation.json},
 * {@code textures/item/anomalous_pocket_watch.png}; as transformacoes de inventario/primeira/terceira pessoa vem do
 * {@code models/item/anomalous_pocket_watch.json} ({@code builtin/entity}).
 */
public final class PocketWatchRendering {
    private PocketWatchRendering() {}

    public static GeoRenderProvider provider() {
        return new GeoRenderProvider() {
            private GeoItemRenderer<AnomalousPocketWatchItem> renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new GeoItemRenderer<>(new DefaultedItemGeoModel<>(RespectCraft.id("anomalous_pocket_watch")));
                }
                return renderer;
            }
        };
    }
}
