package com.respectcraft.client.finisher;

import com.respectcraft.network.FinisherLoadoutNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client entry of the Manual finisher choice (roadmap item 4): opens {@link FinisherChoiceScreen} for an offer and sends
 * the answer. Holds no game data; the server checks the answer (offered, in time, still allowed).
 */
public final class FinisherChoiceClient {
    private FinisherChoiceClient() {}

    public static void offer(FinisherLoadoutNetworking.Offer offer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || offer.options().isEmpty()) return;
        mc.setScreen(new FinisherChoiceScreen(offer));
    }

    public static void answer(int token, String id) {
        PacketDistributor.sendToServer(new FinisherLoadoutNetworking.Choice(token, id == null ? "" : id));
    }

    /** Logout: an open carousel belongs to the old connection. */
    public static void clear() {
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
