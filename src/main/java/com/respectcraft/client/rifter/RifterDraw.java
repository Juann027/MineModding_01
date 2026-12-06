package com.respectcraft.client.rifter;

import com.respectcraft.client.rifter.RifterUiKit.Element;
import com.respectcraft.client.rifter.RifterUiKit.Sprite;
import javax.annotation.Nullable;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Client only: drawing primitives of the Arcane Dimensional UI (Dimension Rifter Phase 1), following the kit's
 * INTEGRATION_GUIDE: nearest sampling, nine-slice with native-size corners ({@code [left,top,right,bottom]}), tiled
 * progress fills clipped to the fraction, flips, and manual frame selection on animation sheets. Every call returns
 * {@code false} when the sprite is missing so the caller can fall back.
 */
public final class RifterDraw {
    private RifterDraw() {}

    public static boolean sprite(GuiGraphics g, @Nullable String id, int x, int y, int w, int h) {
        return sprite(g, id, x, y, w, h, false, false);
    }

    public static boolean sprite(GuiGraphics g, @Nullable String id, int x, int y, int w, int h, boolean flipX, boolean flipY) {
        Sprite s = RifterUiKit.sprite(id);
        if (s == null || w <= 0 || h <= 0) return false;
        boolean flip = flipX || flipY;
        if (flip) {
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + h / 2f, 0);
            g.pose().scale(flipX ? -1 : 1, flipY ? -1 : 1, 1);
            g.pose().translate(-w / 2f, -h / 2f, 0);
            x = 0;
            y = 0;
        }
        if (s.nine() != null && (w != s.width() || h != s.height())) nine(g, s, x, y, w, h);
        else if (s.tile() && (w != s.width() || h != s.height())) tile(g, s, x, y, w, h);
        else g.blit(s.texture(), x, y, w, h, 0, 0, s.width(), s.height(), s.width(), s.height());
        if (flip) g.pose().popPose();
        return true;
    }

    public static boolean element(GuiGraphics g, @Nullable Element e) {
        return e != null && e.asset() != null && sprite(g, e.asset(), e.x(), e.y(), e.w(), e.h(), e.flipX(), e.flipY());
    }

    /** Element drawn with another asset (state variants such as {@code buttons/travel_hovered}). */
    public static boolean element(GuiGraphics g, @Nullable Element e, String asset) {
        return e != null && sprite(g, asset, e.x(), e.y(), e.w(), e.h(), e.flipX(), e.flipY());
    }

    private static void nine(GuiGraphics g, Sprite s, int x, int y, int w, int h) {
        int[] m = s.nine();
        int l = Math.min(m[0], w / 2), t = Math.min(m[1], h / 2), r = Math.min(m[2], w - l), b = Math.min(m[3], h - t);
        int sw = s.width(), sh = s.height(), cw = sw - m[0] - m[2], ch = sh - m[1] - m[3];
        int iw = w - l - r, ih = h - t - b;
        var tex = s.texture();
        // corners at native size
        g.blit(tex, x, y, l, t, 0, 0, l, t, sw, sh);
        g.blit(tex, x + w - r, y, r, t, sw - r, 0, r, t, sw, sh);
        g.blit(tex, x, y + h - b, l, b, 0, sh - b, l, b, sw, sh);
        g.blit(tex, x + w - r, y + h - b, r, b, sw - r, sh - b, r, b, sw, sh);
        if (iw > 0) {
            g.blit(tex, x + l, y, iw, t, m[0], 0, cw, t, sw, sh);
            g.blit(tex, x + l, y + h - b, iw, b, m[0], sh - b, cw, b, sw, sh);
        }
        if (ih > 0) {
            g.blit(tex, x, y + t, l, ih, 0, m[1], l, ch, sw, sh);
            g.blit(tex, x + w - r, y + t, r, ih, sw - r, m[1], r, ch, sw, sh);
        }
        if (iw > 0 && ih > 0) g.blit(tex, x + l, y + t, iw, ih, m[0], m[1], cw, ch, sw, sh);
    }

    private static void tile(GuiGraphics g, Sprite s, int x, int y, int w, int h) {
        for (int ty = 0; ty < h; ty += s.height()) {
            int th = Math.min(s.height(), h - ty);
            for (int tx = 0; tx < w; tx += s.width()) {
                int tw = Math.min(s.width(), w - tx);
                g.blit(s.texture(), x + tx, y + ty, tw, th, 0, 0, tw, th, s.width(), s.height());
            }
        }
    }

    /** {@code tile_and_clip} progress fill: the tile repeated over {@code fraction} of the rectangle. */
    public static void fill(GuiGraphics g, @Nullable Element e, double fraction) {
        if (e == null || e.asset() == null) return;
        int w = (int) Math.round(e.w() * Math.max(0, Math.min(1, fraction)));
        Sprite s = RifterUiKit.sprite(e.asset());
        if (w <= 0) return;
        if (s == null) {
            g.fill(e.x(), e.y(), e.x() + w, e.y() + e.h(), 0xFF8CECE5);
            return;
        }
        tile(g, s, e.x(), e.y(), w, e.h());
    }

    /**
     * One frame of an animation sheet in {@code e}'s rectangle. With reduced motion (or {@code still}) loops draw their
     * still sprite; finished one-shots draw nothing. Returns whether something was drawn.
     */
    public static boolean animation(GuiGraphics g, @Nullable String id, int x, int y, int w, int h, long elapsedMs, boolean reduced) {
        RifterUiKit.Animation a = RifterUiKit.animation(id);
        if (a == null) return false;
        if (reduced) return a.still() != null && sprite(g, a.still(), x, y, w, h);
        int f = a.frame(elapsedMs);
        Sprite sheet = RifterUiKit.sprite(a.asset());
        if (f < 0 || sheet == null) return false;
        int[] r = a.frames().get(f);
        g.blit(sheet.texture(), x, y, w, h, r[0], r[1], r[2], r[3], sheet.width(), sheet.height());
        return true;
    }

    /**
     * Text in an element rectangle: one line, vertically centred, ellipsis when too long. Returns whether it was cut
     * (the caller then offers the full text as a tooltip).
     */
    public static boolean text(GuiGraphics g, Font font, @Nullable Element e, Component text, int color) {
        if (e == null) return false;
        int width = font.width(text);
        boolean cut = width > e.w();
        FormattedCharSequence seq;
        if (cut) {
            String ell = "…";
            int avail = Math.max(0, e.w() - font.width(ell));
            seq = FormattedCharSequence.composite(net.minecraft.locale.Language.getInstance()
                    .getVisualOrder(font.substrByWidth(text, avail)), FormattedCharSequence.forward(ell, text.getStyle()));
            width = e.w();
        } else {
            seq = text.getVisualOrderText();
        }
        int ty = e.y() + Math.max(0, (e.h() - 8) / 2);
        int tx = switch (e.align()) {
            case "center" -> e.x() + (e.w() - width) / 2;
            case "right" -> e.x() + e.w() - width;
            default -> e.x();
        };
        g.drawString(font, seq, tx, ty, color, false);
        return cut;
    }

    public static boolean text(GuiGraphics g, Font font, @Nullable Element e, Component text) {
        return e != null && text(g, font, e, text, e.color());
    }
}
