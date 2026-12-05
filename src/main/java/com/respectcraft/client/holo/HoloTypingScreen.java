package com.respectcraft.client.holo;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Etapa 4.17.1: captura de texto do modo mundo (busca do cofre de reliquias). O menu no mundo nao captura o teclado (WASD
 * continua andando), entao focar um campo de texto abre esta tela minima, como o chat: nao pausa, nao desenha fundo,
 * os paineis continuam no mundo; cada tecla vai para a mesma view (o mesmo estado da tela de reserva). Enter, Esc ou um
 * clique terminam a digitacao e devolvem o mouse ao jogo.
 */
final class HoloTypingScreen extends Screen {
    private final HoloView view;

    HoloTypingScreen(HoloView view) {
        super(Component.translatable("gui.respectcraft.holo.typing"));
        this.view = view;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Component hint = Component.translatable("gui.respectcraft.holo.typing_hint", view.typingText());
        int w = font.width(hint) + 12;
        int x = (width - w) / 2, y = height - 48;
        g.fill(x, y, x + w, y + 14, 0xC0100C14);
        g.fill(x, y + 13, x + w, y + 14, HoloStyle.AGED_GOLD);
        g.drawString(font, hint, x + 6, y + 3, HoloStyle.ICE, false);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            onClose();
            return true;
        }
        view.typingKey(keyCode, modifiers);
        return true;
    }

    @Override
    public boolean charTyped(char ch, int modifiers) {
        view.typingChar(ch);
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        onClose();
        return true;
    }

    /** Any way out (Esc, Enter, click, another screen replacing this one) ends the typing. */
    @Override
    public void removed() {
        view.endTyping();
        super.removed();
    }
}
