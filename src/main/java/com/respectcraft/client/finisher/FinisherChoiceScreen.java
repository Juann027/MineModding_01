package com.respectcraft.client.finisher;

import com.respectcraft.client.ui.RespectButton;
import com.respectcraft.client.ui.RespectScreen;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.FinisherLoadoutClientCache;
import com.respectcraft.network.FinisherLoadoutNetworking;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Manual finisher choice (roadmap item 4): a holographic carousel with the finishers the server offered against this
 * player victim. Never pauses the game (the fight goes on, nobody is protected); closes itself when the offer runs out.
 * Arrows / A-D / wheel move, Enter or Space executes, Esc cancels (no invite is sent). The answer is only an intention:
 * the server checks it again and binds it to the invite.
 */
public final class FinisherChoiceScreen extends RespectScreen {
    private final FinisherLoadoutNetworking.Offer offer;
    private final List<String> options;
    private int index;
    private int remaining;
    private boolean answered;
    private float slide; // smoothed index for the carousel motion

    FinisherChoiceScreen(FinisherLoadoutNetworking.Offer offer) {
        super(Component.translatable("gui.respectcraft.finisher_choice.title", offer.victim()));
        this.offer = offer;
        this.options = List.copyOf(offer.options());
        this.remaining = Math.max(1, offer.ticks());
    }

    @Override
    protected void init() {
        layoutPanel(320, 178);
        int by = top + panelHeight - 26;
        addRenderableWidget(new RespectButton(left + 10, by, 24, 18, Component.literal("◀"), b -> move(-1)));
        addRenderableWidget(new RespectButton(left + panelWidth - 34, by, 24, 18, Component.literal("▶"), b -> move(1)));
        int mid = left + panelWidth / 2;
        addRenderableWidget(new RespectButton(mid - 96, by, 92, 18, Component.translatable("gui.respectcraft.finisher_choice.execute"),
                b -> confirm()).accent(Ui.RED));
        addRenderableWidget(new RespectButton(mid + 4, by, 92, 18, Component.translatable("gui.cancel"), b -> onClose()));
    }

    private void move(int dir) {
        if (options.isEmpty()) return;
        index = Math.floorMod(index + dir, options.size());
        Ui.playClick(1.1F + 0.05F * dir);
    }

    private void confirm() {
        if (answered || options.isEmpty()) return;
        answered = true;
        FinisherChoiceClient.answer(offer.token(), options.get(index));
        super.onClose();
    }

    /** Logout or a replaced offer: close without answering (the server drops the offer by itself). */
    void abandon() {
        answered = true;
        super.onClose();
    }

    @Override
    public void onClose() {
        if (!answered) {
            answered = true;
            FinisherChoiceClient.answer(offer.token(), "");
        }
        super.onClose();
    }

    @Override
    public void tick() {
        super.tick();
        if (--remaining <= 0 && !answered) {
            answered = true;
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.translatable("finisher_loadout.respectcraft.choice.expired"), true);
            }
            super.onClose();
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> { move(-1); return true; }
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> { move(1); return true; }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> { confirm(); return true; }
            default -> { return super.keyPressed(key, scan, modifiers); }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) move(scrollY > 0 ? -1 : 1);
        return true;
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (options.isEmpty()) return;
        float target = index;
        slide += (target - slide) * Math.min(1F, 0.35F + partialTick * 0.1F);
        if (Math.abs(target - slide) > options.size() / 2F) slide = target; // wrapped around: jump
        int cx = left + panelWidth / 2, cy = top + 70;
        List<String> preset = FinisherLoadoutClientCache.preset();
        // neighbours first (behind), then the selected card on top
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < options.size(); i++) {
                float rel = i - slide;
                if (options.size() > 2) {
                    if (rel > options.size() / 2F) rel -= options.size();
                    if (rel < -options.size() / 2F) rel += options.size();
                }
                boolean selected = i == index;
                if ((pass == 1) != selected || Math.abs(rel) > 1.6F) continue;
                float scale = selected ? 1F : 0.72F;
                int w = (int) (148 * scale), h = (int) (76 * scale);
                int x = (int) (cx + rel * 118) - w / 2, y = cy - h / 2;
                card(g, options.get(i), x, y, w, h, selected, preset.contains(options.get(i)));
            }
        }
        g.drawCenteredString(font, (index + 1) + " / " + options.size(), cx, cy + 44, Ui.MUTED);
        float left01 = remaining / (float) Math.max(1, offer.ticks());
        Ui.bar(g, left + 12, top + panelHeight - 34, panelWidth - 24, 3, left01, left01 < 0.3F ? Ui.RED : Ui.GOLD);
    }

    private void card(GuiGraphics g, String id, int x, int y, int w, int h, boolean selected, boolean inPreset) {
        int accent = selected ? Ui.GOLD : Ui.MUTED;
        g.fill(x, y, x + w, y + h, Ui.alpha(Ui.DARK, selected ? 0.92F : 0.7F));
        g.renderOutline(x, y, w, h, Ui.alpha(accent, selected ? 0.95F : 0.45F));
        if (selected) Ui.glow(g, x + w / 2F, y + h / 2F, w * 0.6F, Ui.alpha(Ui.GOLD, 0.12F));
        Component name = FinisherChoiceClient.name(id);
        String title = Ui.fit(font, name.getString(), w - 10);
        g.drawCenteredString(font, title, x + w / 2, y + (selected ? 12 : 8), selected ? Ui.TEXT : Ui.MUTED);
        if (inPreset) g.drawCenteredString(font, Component.translatable("gui.respectcraft.finisher_choice.preset"), x + w / 2, y + h - 12,
                Ui.alpha(Ui.GREEN, selected ? 1F : 0.7F));
        if (!selected) return;
        Component desc = FinisherChoiceClient.description(id);
        if (!desc.getString().isEmpty()) {
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(desc, w - 12);
            for (int i = 0; i < Math.min(3, lines.size()); i++) g.drawCenteredString(font, lines.get(i), x + w / 2, y + 26 + i * 10, Ui.MUTED);
        }
    }
}
