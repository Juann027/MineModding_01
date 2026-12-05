package com.respectcraft.client.holo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.ui.arcane.ArcaneAnimation;
import com.respectcraft.ui.arcane.ArcaneCatalog.Sprite;
import com.respectcraft.ui.arcane.ArcaneState;
import com.respectcraft.ui.arcane.ArcaneTheme;
import com.respectcraft.ui.arcane.NineSlice;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * Component library of the Arcane UI (Stage 4.17.1): draws the asset kit's pieces on a holographic panel surface, in the
 * panel's local units, for both shells (WORLD and SCREEN draw panels the same way). Every method returns {@code false}
 * when its sprite is not available (kit off in the Display panel, resource missing, theme without that optional
 * layer), and the caller keeps its procedural Arcane Interface drawing: nothing depends on the kit being present.
 *
 * <p>Pixel art rules: nearest-neighbour sampling (the kit textures are never marked blurry), corners at native size
 * ({@link NineSlice}), edges and materials tiled at native size, illustrated ornaments only at integer scales (1 or
 * 1/2), destination edges rounded to whole units so neighbouring patches never leave hairlines. One draw call per
 * sprite and component (quads batched into one buffer), no allocation per frame, shader colour restored.
 *
 * <p>Layer order used by the views: atmosphere, the existing sigils ({@link HoloCanvas#body}), frames and materials,
 * content, ornaments, interactive overlays (glints, awakening, focus).
 */
final class ArcaneDraw {
    private ArcaneDraw() {}

    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();

    static void clearTextureCache() { TEXTURES.clear(); }

    private static ResourceLocation tex(Sprite s) {
        return TEXTURES.computeIfAbsent(s.texture(), ResourceLocation::parse);
    }

    static boolean on() { return ArcaneSkin.active(); }

    static Optional<Sprite> sprite(String ref) {
        if (ref == null || ref.isEmpty() || !on()) return Optional.empty();
        return ArcaneSkin.data().catalog().get(ref);
    }

    /** Decorative intensity: 0 with the kit off, scaled by the Display "ornaments" slider. */
    static float decor() { return on() ? HoloConfig.arcaneDecor() : 0F; }

    // ======================================================================================== quad batch

    private static BufferBuilder buffer;
    private static Matrix4f matrix;
    private static float invW, invH;
    private static int quads;

    private static void begin(HoloCanvas c, Sprite s, boolean additive) {
        begin(c, tex(s), s.width(), s.height(), additive);
    }

    private static void begin(HoloCanvas c, ResourceLocation texture, int texW, int texH, boolean additive) {
        c.g.flush();
        if (additive) HoloSurface.additive();
        else HoloSurface.accumulate();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        matrix = c.g.pose().last().pose();
        buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        invW = 1F / texW;
        invH = 1F / texH;
        quads = 0;
    }

    /** Quad with destination rounded to whole units; {@code u0 > u1} mirrors. */
    private static void quad(float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        float x0 = Math.round(x), y0 = Math.round(y), x1 = Math.round(x + w), y1 = Math.round(y + h);
        if (x1 <= x0 || y1 <= y0) return;
        int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        if (a == 0) return;
        buffer.addVertex(matrix, x0, y0, 0F).setUv(u0 * invW, v0 * invH).setColor(r, g, b, a);
        buffer.addVertex(matrix, x0, y1, 0F).setUv(u0 * invW, v1 * invH).setColor(r, g, b, a);
        buffer.addVertex(matrix, x1, y1, 0F).setUv(u1 * invW, v1 * invH).setColor(r, g, b, a);
        buffer.addVertex(matrix, x1, y0, 0F).setUv(u1 * invW, v0 * invH).setColor(r, g, b, a);
        quads++;
    }

    private static void end() {
        MeshData mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        buffer = null;
        HoloSurface.accumulate();
    }

    /** Colour for a sprite draw: white (no tint) or {@code tint}, times the opacity and the canvas cascade alpha. */
    private static int col(HoloCanvas c, int tint, float alpha) {
        return Ui.alpha(tint == 0 ? 0xFFFFFFFF : tint | 0xFF000000, Math.max(0F, Math.min(1F, alpha * c.alpha)));
    }

    // ======================================================================================== basic pieces

    /** Whole sprite (or one strip frame) at its native size times {@code scale}, top-left at (x, y). */
    static boolean blit(HoloCanvas c, String ref, float x, float y, float scale, float alpha, boolean flipX, boolean flipY) {
        Optional<Sprite> o = sprite(ref);
        if (o.isEmpty() || alpha * c.alpha <= 0.01F) return o.isPresent();
        Sprite s = o.get();
        int fh = s.animation().map(ArcaneAnimation::frameHeight).orElse(s.height());
        begin(c, s, false);
        float u0 = flipX ? s.width() : 0, u1 = flipX ? 0 : s.width();
        float v0 = flipY ? fh : 0, v1 = flipY ? 0 : fh;
        quad(x, y, s.width() * scale, fh * scale, u0, v0, u1, v1, col(c, 0, alpha));
        end();
        return true;
    }

    /** Sprite centred on its catalog anchor at (cx, cy). */
    static boolean anchored(HoloCanvas c, String ref, float cx, float cy, float scale, float alpha, boolean flipX, boolean flipY) {
        Optional<Sprite> o = sprite(ref);
        if (o.isEmpty()) return false;
        Sprite s = o.get();
        float ax = flipX ? s.width() - s.anchorX() : s.anchorX(), ay = flipY ? s.height() - s.anchorY() : s.anchorY();
        return blit(c, ref, cx - ax * scale, cy - ay * scale, scale, alpha, flipX, flipY);
    }

    /** Kit interface icon ({@code icons/<name>}) scaled to {@code size} (16 = native). */
    static boolean icon(HoloCanvas c, String name, float x, float y, float size, float alpha) {
        return blit(c, "icons/" + name, x, y, size / 16F, alpha, false, false);
    }

    private static final class SliceSink implements NineSlice.Sink {
        int rim, center;
        int cl, ct, cw, ch;

        @Override
        public void patch(float dx, float dy, float dw, float dh, int u, int v, int uw, int vh) {
            boolean isCenter = u == cl && v == ct && uw == cw && vh == ch;
            quad(dx, dy, dw, dh, u, v, u + uw, v + vh, isCenter ? center : rim);
        }
    }

    private static final SliceSink SLICE = new SliceSink();

    /**
     * Nine-slice frame from the catalog; the rim at {@code alpha}, the centre fill at {@code alpha * centerAlpha}
     * (WORLD uses a lighter centre: the world stays visible through the panel).
     */
    static boolean nine(HoloCanvas c, String ref, float x, float y, float w, float h, float alpha, float centerAlpha) {
        Optional<Sprite> o = sprite(ref);
        if (o.isEmpty() || o.get().nineSlice().isEmpty()) return false;
        if (alpha * c.alpha <= 0.01F) return true;
        Sprite s = o.get();
        NineSlice n = s.nineSlice().get();
        begin(c, s, false);
        SLICE.rim = col(c, 0, alpha);
        SLICE.center = col(c, 0, alpha * centerAlpha);
        SLICE.cl = n.left();
        SLICE.ct = n.top();
        SLICE.cw = n.centerW();
        SLICE.ch = n.centerH();
        n.forEach(x, y, w, h, SLICE);
        end();
        return true;
    }

    /** Material swatch tiled at native size over a rectangle (the last row/column cut, never scaled). */
    static boolean tile(HoloCanvas c, String ref, float x, float y, float w, float h, float alpha, int tint) {
        Optional<Sprite> o = sprite(ref);
        if (o.isEmpty() || w <= 0 || h <= 0) return o.isPresent();
        if (alpha * c.alpha <= 0.01F) return true;
        Sprite s = o.get();
        begin(c, s, false);
        int color = col(c, tint, alpha);
        float tw = s.width(), th = s.height();
        for (float yy = 0; yy < h - 1e-3F; yy += th) {
            float ph = Math.min(th, h - yy);
            for (float xx = 0; xx < w - 1e-3F; xx += tw) {
                float pw = Math.min(tw, w - xx);
                quad(x + xx, y + yy, pw, ph, 0, 0, Math.round(pw), Math.round(ph), color);
            }
        }
        end();
        return true;
    }

    /** One frame of an animation strip ({@code -1} = draw nothing). Additive strips add light without punching alpha. */
    static boolean frame(HoloCanvas c, String ref, int frame, float x, float y, float size, float alpha, boolean additive) {
        Optional<Sprite> o = sprite(ref);
        if (o.isEmpty() || o.get().animation().isEmpty()) return false;
        if (frame < 0 || alpha * c.alpha <= 0.01F) return true;
        Sprite s = o.get();
        ArcaneAnimation a = s.animation().get();
        begin(c, s, additive);
        int v = a.v(frame % a.frames());
        quad(x, y, size, size * a.frameHeight() / (float) a.frameWidth(), 0, v, a.frameWidth(), v + a.frameHeight(), col(c, 0, alpha));
        end();
        return true;
    }

    /**
     * Animation strip by time: loops from the panel clock; one-shots from {@code start} (seconds on the menu clock).
     * Speed = theme motion speed x the player's motion setting; reduced motion = still frame / no one-shot.
     */
    static boolean anim(HoloCanvas c, ArcaneTheme theme, String ref, float x, float y, float size, float start, float alpha, boolean additive) {
        Optional<Sprite> o = sprite(ref);
        if (o.isEmpty() || o.get().animation().isEmpty()) return false;
        float speed = (theme == null ? 1F : theme.motion().speed()) * Math.max(0.25F, HoloConfig.rawMotion());
        int f = o.get().animation().get().frame(c.time, start, speed, HoloConfig.reducedMotion() || HoloConfig.motion() <= 0F);
        return frame(c, ref, f, x, y, size, alpha, additive);
    }

    // ======================================================================================== components

    /** Themed panel: inset material (WORLD lighter), then the family's nine-slice frame. */
    static boolean panel(HoloCanvas c, ArcaneTheme t, float x, float y, float w, float h) {
        if (t == null || !on()) return false;
        ArcaneTheme.Presentation p = t.presentation(c.menu.world);
        float inset = 4F;
        if (!t.sprites().inset().isEmpty() && w > 2 * inset && h > 2 * inset)
            tile(c, t.sprites().inset(), x + inset, y + inset, w - 2 * inset, h - 2 * inset, p.surfaceAlpha() * 0.35F * (c.hc ? 0F : 1F), 0);
        return nine(c, t.sprites().frame(), x, y, w, h, 1F, c.hc ? 1F : p.surfaceAlpha());
    }

    /** Atmosphere layer of a plate (tiled, very low opacity in WORLD, richer in SCREEN). */
    static boolean atmosphere(HoloCanvas c, ArcaneTheme t, float x, float y, float w, float h) {
        if (t == null || c.hc || t.sprites().atmosphere().isEmpty()) return false;
        ArcaneTheme.Presentation p = t.presentation(c.menu.world);
        return tile(c, t.sprites().atmosphere(), x, y, w, h, p.atmosphereAlpha() * decor() * c.opacity, 0);
    }

    /** Crest ornament centred at (cx, cy). */
    static boolean crest(HoloCanvas c, ArcaneTheme t, float cx, float cy) {
        if (t == null || t.sprites().crest().isEmpty()) return false;
        return anchored(c, t.sprites().crest(), cx, cy, 1F, t.presentation(c.menu.world).ornamentAlpha() * Math.max(0.5F, decor()), false, false);
    }

    /**
     * Illustrated corners on the four corners of a rectangle (only where the presentation allows the large art: SCREEN
     * by default). Half scale (the illustrated pieces are 64 px), flipped per corner. Drawn under the content.
     */
    static boolean corners(HoloCanvas c, ArcaneTheme t, float x, float y, float w, float h, boolean bottomOnly) {
        if (t == null || t.sprites().corner().isEmpty() || !t.presentation(c.menu.world).illustrated() || decor() <= 0.01F) return false;
        Optional<Sprite> o = sprite(t.sprites().corner());
        if (o.isEmpty()) return false;
        Sprite s = o.get();
        float k = 0.5F, cw = s.width() * k, ch = s.height() * k;
        if (w < cw * 2.6F || h < ch * 2.2F) return false;
        // under the content, but the bottom pieces can sit behind the last row of text: kept faint there
        float a = t.presentation(c.menu.world).ornamentAlpha() * decor() * 0.5F;
        String r = t.sprites().corner();
        if (!bottomOnly) {
            blit(c, r, x, y, k, a, false, false);
            blit(c, r, x + w - cw, y, k, a, true, false);
        }
        blit(c, r, x, y + h - ch, k, a, false, true);
        blit(c, r, x + w - cw, y + h - ch, k, a, true, true);
        return true;
    }

    /** Socket tiers of the kit: native sizes 32, 24 and 22. */
    enum Tier {
        PRIMARY("primary", 32), SECONDARY("secondary", 24), COLLECTION("collection", 22);

        final String name;
        final int size;
        Tier(String name, int size) { this.name = name; this.size = size; }
    }

    /** Socket background in a state at (x, y), native size. The item is drawn by the caller centred above it. */
    static boolean socket(HoloCanvas c, Tier tier, ArcaneState state, float x, float y, float alpha) {
        return blit(c, "sockets/" + tier.name + "_" + state.socket(), x, y, 1F, alpha, false, false);
    }

    /** Button skin: {@code kind} = action, tab, icon or toggle; nine-slice in the state's texture. */
    static boolean button(HoloCanvas c, String kind, ArcaneState state, float x, float y, float w, float h) {
        return nine(c, "buttons/" + kind + "_" + state.button(), x, y, w, h, 1F, c.menu.world ? 0.85F : 1F);
    }

    /**
     * Themed progress bar (frame 14 high, nine-slice in width; fill clipped left-to-right in the frame's fill rect).
     * {@code flowSince} >= 0 plays the theme's flow strip at the fill tip (a change just happened). Returns false
     * (caller draws {@link HoloCanvas#bar}) when the kit is off or the bar is too short for the frame's ends.
     */
    static boolean progress(HoloCanvas c, ArcaneTheme t, float x, float y, float w, float fraction, float flowSince) {
        if (t == null) return false;
        Optional<Sprite> fo = sprite(t.sprites().progressFrame()), fillo = sprite(t.sprites().progressFill());
        if (fo.isEmpty() || fillo.isEmpty() || fo.get().fillRect() == null || fo.get().nineSlice().isEmpty()) return false;
        Sprite frame = fo.get(), fill = fillo.get();
        NineSlice n = frame.nineSlice().get();
        if (w < n.left() + n.right() + 8) return false;
        int[] fr = frame.fillRect();
        float innerX = x + fr[0], innerW = w - fr[0] - (frame.width() - fr[0] - fr[2]);
        nine(c, t.sprites().progressFrame(), x, y, w, frame.height(), 1F, 1F);
        int px = NineSlice.fillPixels(innerW, fraction);
        if (px > 0) {
            begin(c, fill, false);
            int color = col(c, 0, 1F);
            for (float done = 0; done < px - 1e-3F; done += fill.width()) {
                float piece = Math.min(fill.width(), px - done);
                quad(innerX + done, y + fr[1], piece, fr[3], 0, 0, Math.round(piece), Math.min(fill.height(), fr[3]), color);
            }
            end();
            if (flowSince >= 0F && !t.sprites().flow().isEmpty())
                anim(c, t, t.sprites().flow(), innerX + px - 8F, y + fr[1] + fr[3] / 2F - 8F, 16F, flowSince, 0.85F, true);
        }
        return true;
    }

    /** Height of the themed progress bar (for layout), or 0 when unavailable. */
    static float progressHeight(ArcaneTheme t) {
        if (t == null) return 0F;
        return sprite(t.sprites().progressFrame()).map(s -> (float) s.height()).orElse(0F);
    }

    /** Ability card background at (x, y), native 40x54; returns the sprite for the anchors, or null. */
    static Sprite card(HoloCanvas c, ArcaneTheme t, float x, float y, float alpha) {
        if (t == null) return null;
        Optional<Sprite> o = sprite(t.sprites().card());
        if (o.isEmpty()) return null;
        blit(c, t.sprites().card(), x, y, 1F, alpha, false, false);
        return o.get();
    }

    /**
     * Showcase platform under the relic: the illustrated platform (SCREEN, when the family has one and there is room)
     * or the family pedestal. Centred on {@code cx}, its top (model anchor) at {@code topY}. Returns the height used or
     * 0 when nothing was drawn.
     */
    static float pedestal(HoloCanvas c, ArcaneTheme t, float cx, float topY, float maxW, float maxH) {
        if (t == null) return 0F;
        boolean illustrated = t.presentation(c.menu.world).illustrated() && !t.sprites().platform().isEmpty();
        if (illustrated) {
            Optional<Sprite> p = sprite(t.sprites().platform());
            if (p.isPresent()) {
                // half scale: the illustrated platform is 96x~86; its top surface sits ~30% down the sprite
                float k = p.get().width() * 0.5F <= maxW && p.get().height() * 0.5F <= maxH ? 0.5F : 0F;
                if (k > 0F) {
                    float h = p.get().height() * k;
                    blit(c, t.sprites().platform(), cx - p.get().width() * k / 2F, topY - h * 0.28F, k, 1F, false, false);
                    return h * 0.72F;
                }
            }
        }
        Optional<Sprite> o = sprite(t.sprites().pedestal());
        if (o.isEmpty()) return 0F;
        Sprite s = o.get();
        float k = s.width() <= maxW ? 1F : 0.5F;
        float ax = s.modelAnchor() != null ? s.modelAnchor()[0] : s.width() / 2F;
        blit(c, t.sprites().pedestal(), cx - ax * k, topY - s.height() * k * 0.35F, k, 1F, false, false);
        return s.height() * k * 0.65F;
    }

    /** Ritual circle (fusion) centred, static (rotating pixel art would shimmer); the existing rune ring spins over it. */
    static boolean ritual(HoloCanvas c, ArcaneTheme t, float cx, float cy, float alpha) {
        if (t == null || t.sprites().ritual().isEmpty()) return false;
        return anchored(c, t.sprites().ritual(), cx, cy, 1F, alpha * Math.max(0.4F, decor()), false, false);
    }

    /** Any 16x16 texture (e.g. an ability's own icon from its definition), nearest, at {@code size}. */
    static void texture16(HoloCanvas c, ResourceLocation texture, float x, float y, float size, float alpha) {
        if (alpha * c.alpha <= 0.01F) return;
        begin(c, texture, 16, 16, false);
        quad(x, y, size, size, 0, 0, 16, 16, col(c, 0, alpha));
        end();
    }

    // ======================================================================================== interactive widgets

    private static final float PRESS_FLASH = 0.16F;

    private static boolean pressed(HoloCanvas c, String key) {
        Float t = c.pressed.get(key);
        return t != null && c.time - t >= 0F && c.time - t < PRESS_FLASH;
    }

    private static Runnable wrap(HoloCanvas c, String key, Runnable action) {
        return () -> {
            c.pressed.put(key, c.time);
            action.run();
        };
    }

    /**
     * Kit button with a centred label (and a 16 px icon when the button is at least 20 high): normal, hover, pressed
     * (short flash after the click, one pixel lower), selected and disabled textures. Falls back to the procedural
     * {@link HoloCanvas#button} when the kit is off. Returns true while hovered.
     */
    static boolean actionButton(HoloCanvas c, String key, String kind, String label, String icon, float x, float y, float w, float h,
                                boolean enabled, boolean selected, int accent, Runnable action) {
        if (!on() || sprite("buttons/" + kind + "_normal").isEmpty())
            return c.button(key, label, x, y, w, h, null, accent, enabled, selected, "", action);
        HoloZone z = c.zone(x, y, w, h);
        z.enabled = enabled;
        z.click = enabled ? wrap(c, key, action) : null;
        boolean hot = enabled && c.over(x, y, w, h);
        float k = c.hoverAnim(key, hot);
        boolean down = pressed(c, key);
        ArcaneState st = ArcaneState.of(enabled, false, down, selected, hot, false, false);
        float dy = down ? 1F : 0F;
        button(c, kind, st, x, y + dy, w, h);
        float iconW = icon != null && h >= 20F ? 16F : 0F;
        // the skins keep ornate brackets in their 13 px side bands: the label (and icon) stay between them
        float band = sprite("buttons/" + kind + "_normal").flatMap(Sprite::nineSlice).map(n -> (float) Math.max(n.left(), n.right())).orElse(4F);
        float room = Math.max(8F, w - 2F * Math.max(4F, band - 3F));
        if (iconW > 0 && room - c.font.width(label) < iconW + 3F) iconW = 0F;
        String shown = Ui.fit(c.font, label, (int) (room - (iconW > 0 ? iconW + 3F : 0F)));
        float tw = c.font.width(shown) + (iconW > 0 ? iconW + 3F : 0F);
        float tx = x + (w - tw) / 2F;
        if (iconW > 0) {
            icon(c, icon, tx, y + dy + (h - 16F) / 2F, 16F, enabled ? 1F : 0.45F);
            tx += iconW + 3F;
        }
        int color = !enabled ? c.dim() : selected ? HoloStyle.ICE : Ui.lerpColor(c.muted(), c.text(), Math.max(k, 0.35F));
        c.text(shown, tx, y + dy + (h - 8F) / 2F, color, false);
        if (hot && !shown.equals(label)) c.tooltip(java.util.List.of(net.minecraft.network.chat.Component.literal(label)));
        return hot;
    }

    /** 20x20 kit icon button (falls back to a blade button with a short label). */
    static boolean iconButton(HoloCanvas c, String key, String icon, String fallback, float x, float y, float size, boolean enabled,
                              boolean selected, java.util.List<net.minecraft.network.chat.Component> tip, int accent, Runnable action) {
        boolean hot;
        if (!on() || sprite("buttons/icon_normal").isEmpty()) {
            hot = c.button(key, fallback, x, y, size, size, null, accent, enabled, selected, "", action);
        } else {
            HoloZone z = c.zone(x, y, size, size);
            z.enabled = enabled;
            z.click = enabled ? wrap(c, key, action) : null;
            hot = enabled && c.over(x, y, size, size);
            c.hoverAnim(key, hot);
            boolean down = pressed(c, key);
            float dy = down ? 1F : 0F;
            button(c, "icon", ArcaneState.of(enabled, false, down, selected, hot, false, false), x, y + dy, size, size);
            float is = size >= 18F ? 16F : 8F;
            if (!icon(c, icon, x + (size - is) / 2F, y + dy + (size - is) / 2F, is, enabled ? 1F : 0.4F))
                c.textCentered(fallback, x + size / 2F, y + dy + (size - 8F) / 2F, c.text(), false);
        }
        if (c.over(x, y, size, size) && tip != null) c.tooltip(tip);
        return hot;
    }

    /** Text colours of a theme by role (high contrast keeps the menu's own). */
    static int text(HoloCanvas c, ArcaneTheme t) { return t == null || c.hc || !on() ? c.text() : t.palette().text(); }
    static int muted(HoloCanvas c, ArcaneTheme t) { return t == null || c.hc || !on() ? c.muted() : t.palette().muted(); }
    static int dim(HoloCanvas c, ArcaneTheme t) { return t == null || c.hc || !on() ? c.dim() : t.palette().dim(); }
    static int accent(ArcaneTheme t, int fallback) { return t == null || !on() ? fallback : t.palette().accent(); }
}
