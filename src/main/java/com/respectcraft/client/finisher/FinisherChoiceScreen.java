package com.respectcraft.client.finisher;

import com.mojang.blaze3d.platform.InputConstants;
import com.respectcraft.client.ui.RespectButton;
import com.respectcraft.client.ui.RespectScreen;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.FinisherLoadoutClientCache;
import com.respectcraft.network.FinisherLoadoutNetworking;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/**
 * Manual finisher choice (roadmap item 4): a holographic carousel with the finishers the server offered against this
 * player victim. Never pauses the game (the fight goes on, nobody is protected; the world stays visible behind a light
 * veil); closes itself when the offer runs out. Arrows or the player's own strafe keys / wheel / a click on a side card
 * move, Enter or the Execute button executes, Esc cancels (no invite is sent). The answer is only an intention: the server
 * checks it again and binds it to the invite.
 *
 * <p>Combat input never answers by accident: keys already held when the carousel opened are ignored until released, and
 * nothing executes during the first {@link #ARM_TICKS} ticks.
 */
public final class FinisherChoiceScreen extends RespectScreen {
    /** Ticks before Execute works (a click or key meant for the fight must not pick a finisher). */
    static final int ARM_TICKS = 6;
    private static final int CARD_W = 176, CARD_H = 84, SPACING = 104;
    private static final float SIDE_SCALE = 0.62F;

    private final FinisherLoadoutNetworking.Offer offer;
    private final List<String> options;
    private final Set<Integer> heldAtOpen = new HashSet<>();
    private boolean keysCaptured;
    private int index;
    private int remaining;
    private boolean answered;
    private float slide; // smoothed index for the carousel motion
    // selected card of the last frame (tooltip with the whole text when the card had to cut it)
    private int selX, selY, selW, selH;
    private boolean selCut;

    FinisherChoiceScreen(FinisherLoadoutNetworking.Offer offer, int ticksLeft) {
        super(Component.translatable("gui.respectcraft.finisher_choice.title", offer.victim()));
        this.offer = offer;
        this.options = List.copyOf(offer.options());
        this.remaining = Math.max(1, Math.min(ticksLeft, offer.ticks()));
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
        if (!keysCaptured && minecraft != null) {
            // init() runs again on resize: only the keys held at the moment the carousel opened count
            keysCaptured = true;
            long window = minecraft.getWindow().getWindow();
            List<Integer> keys = new ArrayList<>(List.of(GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT));
            for (KeyMapping mapping : new KeyMapping[] {minecraft.options.keyLeft, minecraft.options.keyRight}) {
                InputConstants.Key bound = mapping.getKey();
                if (bound.getType() == InputConstants.Type.KEYSYM && bound.getValue() >= GLFW.GLFW_KEY_SPACE) keys.add(bound.getValue());
            }
            for (int key : keys) if (InputConstants.isKeyDown(window, key)) heldAtOpen.add(key);
        }
    }

    private void move(int dir) {
        if (options.size() < 2) return;
        index = Math.floorMod(index + dir, options.size());
        Ui.playClick(1.1F + 0.05F * dir);
    }

    private void confirm() {
        if (answered || options.isEmpty() || ticks < ARM_TICKS) return;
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
        if (heldAtOpen.contains(key)) return true; // held since before the carousel opened: ignored until released
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            confirm();
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || (minecraft != null && minecraft.options.keyLeft.matches(key, scan))) {
            move(-1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT || (minecraft != null && minecraft.options.keyRight.matches(key, scan))) {
            move(1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        heldAtOpen.remove(key);
        return super.keyReleased(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        // a click on a side card brings it to the front (never executes: the cursor starts over the middle card)
        if (button == 0 && options.size() > 1) {
            int cx = left + panelWidth / 2, cy = top + 70;
            int sideH = (int) (CARD_H * SIDE_SCALE);
            if (Math.abs(mouseY - cy) <= sideH / 2D && Math.abs(mouseX - cx) > CARD_W / 2D
                    && Math.abs(mouseX - cx) <= SPACING + CARD_W * SIDE_SCALE / 2D) {
                move(mouseX < cx ? -1 : 1);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) move(scrollY > 0 ? -1 : 1);
        return true;
    }

    /** A light veil instead of the usual dark one: the fight goes on and the attacker keeps seeing it. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x40000000);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (options.isEmpty()) return;
        float target = index;
        slide += (target - slide) * Math.min(1F, 0.35F + partialTick * 0.1F);
        if (Math.abs(target - slide) > options.size() / 2F) slide = target; // wrapped around: jump
        int cx = left + panelWidth / 2, cy = top + 70;
        List<String> preset = FinisherLoadoutClientCache.preset();
        // the cards never leave the panel (side cards slide out under its edges)
        g.enableScissor(left + 3, top + 18, left + panelWidth - 3, top + panelHeight - 38);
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
                float scale = selected ? 1F : SIDE_SCALE;
                int w = (int) (CARD_W * scale), h = (int) (CARD_H * scale);
                int x = (int) (cx + rel * SPACING) - w / 2, y = cy - h / 2;
                card(g, options.get(i), x, y, w, h, selected, preset.contains(options.get(i)));
            }
        }
        g.disableScissor();
        g.drawCenteredString(font, (index + 1) + " / " + options.size(), cx, cy + CARD_H / 2 + 4, Ui.MUTED);
        float left01 = remaining / (float) Math.max(1, offer.ticks());
        Ui.bar(g, left + 12, top + panelHeight - 34, panelWidth - 24, 3, left01, left01 < 0.3F ? Ui.RED : Ui.GOLD);
    }

    private void card(GuiGraphics g, String id, int x, int y, int w, int h, boolean selected, boolean inPreset) {
        int accent = selected ? Ui.GOLD : Ui.MUTED;
        g.fill(x, y, x + w, y + h, Ui.alpha(Ui.DARK, selected ? 0.92F : 0.7F));
        g.renderOutline(x, y, w, h, Ui.alpha(accent, selected ? 0.95F : 0.45F));
        if (selected) Ui.glow(g, x + w / 2F, y + h / 2F, w * 0.6F, Ui.alpha(Ui.GOLD, 0.12F));
        String name = FinisherChoiceClient.name(id).getString();
        String title = Ui.fit(font, name, w - 10);
        g.drawCenteredString(font, title, x + w / 2, y + (selected ? 12 : 8), selected ? Ui.TEXT : Ui.MUTED);
        if (inPreset) g.drawCenteredString(font, Component.translatable("gui.respectcraft.finisher_choice.preset"), x + w / 2, y + h - 12,
                Ui.alpha(Ui.GREEN, selected ? 1F : 0.7F));
        if (!selected) return;
        selX = x;
        selY = y;
        selW = w;
        selH = h;
        selCut = !title.equals(name);
        Component desc = FinisherChoiceClient.description(id);
        if (!desc.getString().isEmpty()) {
            List<FormattedCharSequence> lines = font.split(desc, w - 12);
            int shown = Math.min(inPreset ? 2 : 3, lines.size());
            for (int i = 0; i < shown; i++) g.drawCenteredString(font, lines.get(i), x + w / 2, y + 26 + i * 10, Ui.MUTED);
            selCut |= shown < lines.size();
        }
    }

    @Override
    protected void renderOverlay(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // the whole name and description when the card had to cut them
        if (!selCut || options.isEmpty() || mouseX < selX || mouseX >= selX + selW || mouseY < selY || mouseY >= selY + selH) return;
        String id = options.get(index);
        List<FormattedCharSequence> tip = new ArrayList<>(font.split(FinisherChoiceClient.name(id), 220));
        Component desc = FinisherChoiceClient.description(id);
        if (!desc.getString().isEmpty()) tip.addAll(font.split(desc.copy().withStyle(net.minecraft.ChatFormatting.GRAY), 220));
        g.renderTooltip(font, tip, mouseX, mouseY);
    }
}
