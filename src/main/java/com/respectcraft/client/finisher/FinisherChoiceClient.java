package com.respectcraft.client.finisher;

import com.respectcraft.network.FinisherLoadoutNetworking;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client entry of the Manual finisher choice (roadmap item 4): opens {@link FinisherChoiceScreen} for an offer and sends
 * the answer. Holds no game data; the server checks the answer (offered, in time, still allowed).
 *
 * <p>Another screen is never replaced (a container would stay open on the server, a typed chat line would be lost): the
 * offer then waits here and the carousel opens as soon as that screen closes, with the time that is left.
 */
public final class FinisherChoiceClient {
    private FinisherChoiceClient() {}

    @Nullable private static FinisherLoadoutNetworking.Offer waiting;
    private static int waited;

    public static void offer(FinisherLoadoutNetworking.Offer offer) {
        Minecraft mc = Minecraft.getInstance();
        waiting = null;
        if (mc.player == null || offer.options().isEmpty()) return;
        if (mc.screen == null || mc.screen instanceof FinisherChoiceScreen) {
            mc.setScreen(new FinisherChoiceScreen(offer, offer.ticks()));
            return;
        }
        waiting = offer;
        waited = 0;
        mc.player.displayClientMessage(Component.translatable("finisher_loadout.respectcraft.choice.waiting"), true);
    }

    /** Opens a waiting offer once no screen is open; drops it when its time is up (the server does the same). */
    public static void onClientTick(ClientTickEvent.Post event) {
        if (waiting == null) return;
        Minecraft mc = Minecraft.getInstance();
        int left = waiting.ticks() - ++waited;
        // dead (the death screen took over) or out of time: the choice is gone, it never pops up after a respawn
        if (mc.player == null || !mc.player.isAlive() || left <= 0) {
            waiting = null;
            return;
        }
        if (mc.screen == null) {
            FinisherLoadoutNetworking.Offer offer = waiting;
            waiting = null;
            mc.setScreen(new FinisherChoiceScreen(offer, left));
        }
    }

    public static void answer(int token, String id) {
        PacketDistributor.sendToServer(new FinisherLoadoutNetworking.Choice(token, id == null ? "" : id));
    }

    /** Logout: an open or waiting carousel belongs to the old connection. */
    public static void clear() {
        waiting = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof FinisherChoiceScreen screen) screen.abandon();
    }

    /** Display name of a finisher ({@code finisher.<ns>.<path>}, falling back to the path). */
    public static Component name(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return Component.literal(id);
        String fallback = rl.getPath().replace('_', ' ');
        return Component.translatableWithFallback("finisher." + rl.getNamespace() + "." + rl.getPath(),
                Character.toUpperCase(fallback.charAt(0)) + fallback.substring(1));
    }

    /** Optional one-line description ({@code finisher.<ns>.<path>.desc}); empty when none. */
    public static Component description(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? Component.empty()
                : Component.translatableWithFallback("finisher." + rl.getNamespace() + "." + rl.getPath() + ".desc", "");
    }
}
