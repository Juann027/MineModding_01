package com.respectcraft.client.forge;

import com.respectcraft.network.ForgeClientCache;
import com.respectcraft.relic.forge.ArcaneForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Cliente: registro do renderer, da tela e da limpeza do cache da Arcane Forge (Etapa 4.18.2). */
public final class ForgeClient {
    private ForgeClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerBlockEntityRenderer(ArcaneForge.BLOCK_ENTITY.get(), ArcaneForgeRenderer::new));
        modBus.addListener((RegisterMenuScreensEvent event) -> event.register(ArcaneForge.MENU.get(), ArcaneForgeScreen::new));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> ForgeClientCache.clear());
    }
}
