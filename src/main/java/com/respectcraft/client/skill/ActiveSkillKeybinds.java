package com.respectcraft.client.skill;

import com.mojang.blaze3d.platform.InputConstants;
import com.respectcraft.network.GameplayNetworking;
import com.respectcraft.network.ProfileClientCache;
import com.respectcraft.profile.ElementLoadout;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Teclas dos 3 espacos de habilidades ativas elementais (Etapa 4.16). So enviam a intencao ao servidor
 * ({@link GameplayNetworking.CastActiveSkillRequest}); o servidor valida tudo.
 */
public final class ActiveSkillKeybinds {
    private static final KeyMapping[] SLOTS = {
            new KeyMapping("key.respectcraft.active_skill_1", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.respectcraft"),
            new KeyMapping("key.respectcraft.active_skill_2", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.respectcraft"),
            new KeyMapping("key.respectcraft.active_skill_3", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.respectcraft")
    };

    private ActiveSkillKeybinds() {}

    public static void register(RegisterKeyMappingsEvent event) {
        for (KeyMapping key : SLOTS) event.register(key);
    }

    public static String keyName(int slot) {
        if (slot < 0 || slot >= SLOTS.length) return "";
        return SLOTS[slot].getTranslatedKeyMessage().getString();
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        ElementLoadout loadout = ProfileClientCache.profile().elemental();
        for (int i = 0; i < SLOTS.length; i++) {
            while (SLOTS[i].consumeClick()) {
                if (i < loadout.equipped().size() && !loadout.equipped().get(i).isEmpty()) {
                    PacketDistributor.sendToServer(new GameplayNetworking.CastActiveSkillRequest(i));
                }
            }
        }
    }
}
