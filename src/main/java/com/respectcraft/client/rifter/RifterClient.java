package com.respectcraft.client.rifter;

import com.respectcraft.network.RifterClientCache;
import com.respectcraft.rifter.DimensionRifter;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client only: registration of the Dimension Rifter's renderer, screen, UI kit reload and cache cleanup (Phase 1). */
public final class RifterClient {
    private RifterClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerBlockEntityRenderer(DimensionRifter.BLOCK_ENTITY.get(), DimensionRifterRenderer::new));
        modBus.addListener((RegisterMenuScreensEvent event) -> event.register(DimensionRifter.MENU.get(), DimensionRifterScreen::new));
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) RifterUiKit::reload));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> RifterClientCache.clear());
    }
}
