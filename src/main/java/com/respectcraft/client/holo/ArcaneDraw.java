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

    // ======================================================================================== onboarding & elemental kit
    // Visual milestone after Stage 4.18.0 (ui_kits/arcane_onboarding_v1): emblems, rarity badges, attribute bars, the
    // onboarding plate buttons and panel, the elemental manifestation and the rarity reveal. All presentation only: the
    // values drawn (rarity, odds, attributes, the Element itself) are always the caller's, read from the server caches.

    /** Presentation contracts (profiles work even with the kit textures off: motion/rings/particles are procedural). */
    static com.respectcraft.ui.arcane.ArcanePresentation presentation() { return ArcaneSkin.data().presentation(); }

    static com.respectcraft.ui.arcane.ElementVisual visual(com.respectcraft.profile.Element e) {
        return presentation().element(e == null ? null : e.id());
    }

    /** Accent of an Element's manifestation (profile accent, else its registered colour). */
    static int elementAccent(com.respectcraft.profile.Element e) {
        return e == null ? HoloStyle.GOLD : visual(e).accentOr(e.color());
    }

    /** Emblem of an Element at {@code size} units (16/32/64 native picked by size). False = no art (caller draws the gem). */
    static boolean emblem(HoloCanvas c, com.respectcraft.profile.Element e, float x, float y, float size, float alpha) {
        if (e == null) return false;
        String ref = visual(e).emblem(e.id(), Math.round(size));
        Optional<Sprite> o = sprite(ref);
        if (o.isEmpty()) return false;
        return blit(c, ref, x, y, size / o.get().width(), alpha, false, false);
    }

    /** Texture of an Element's emblem at a native size (for widgets that take a texture, e.g. tabs), or null. */
    static ResourceLocation emblemTexture(com.respectcraft.profile.Element e, int size) {
        if (e == null) return null;
        return sprite(visual(e).emblem(e.id(), size)).map(ArcaneDraw::tex).orElse(null);
    }

    /** Emblem, or the procedural gem of the Stage 4.15 interface in the Element's colour when there is no art. */
    static void emblemOrGem(HoloCanvas c, com.respectcraft.profile.Element e, float x, float y, float size, float alpha) {
        if (emblem(c, e, x, y, size, alpha)) return;
        int col = e == null ? HoloStyle.PLAQUE : e.color();
        float r = size / 2F;
        c.rhombus(x + r, y + r, r * 0.8F, r * 0.9F, Ui.alpha(col, 0.95F * alpha), Ui.alpha(HoloStyle.ICE, 0.6F * alpha));
        c.rhombus(x + r, y + r * 0.6F, r * 0.35F, r * 0.22F, Ui.alpha(0xFFFFFFFF, 0.35F * alpha), 0);
    }

    /** Nine-slice drawn at a uniform scale {@code k} (ornate kit pieces at 1/2 so their rims fit compact controls). */
    static boolean nineScaled(HoloCanvas c, String ref, float x, float y, float w, float h, float k, float alpha, float centerAlpha) {
        if (sprite(ref).isEmpty()) return false;
        c.g.pose().pushPose();
        c.g.pose().translate(x, y, 0F);
        c.g.pose().scale(k, k, 1F);
        boolean ok = nine(c, ref, 0F, 0F, w / k, h / k, alpha, centerAlpha);
        c.g.pose().popPose();
        return ok;
    }

    /**
     * Rarity badge (kit sprite, nine-slice in width, 12 high) with the localized runtime label drawn on top; falls back
     * to the procedural pill. Returns the width used.
     */
    static float rarityBadge(HoloCanvas c, com.respectcraft.profile.ElementRarity r, String label, float x, float y, boolean bright) {
        String ref = "rarity/" + r.id();
        float w = c.font.width(label) + 12F;
        if (sprite(ref).isEmpty()) return c.pill(label, x, y, r.color());
        nine(c, ref, x, y, w, 12F, 1F, c.menu.world ? 0.85F : 1F);
        int col = c.hc ? 0xFFFFFFFF : Ui.lerpColor(r.color(), 0xFFFFFFFF, bright ? 0.55F : 0.35F);
        c.text(label, x + 6F, y + 2F, col, false);
        return w;
    }

    /**
     * Attribute bar of the kit (track nine-slice + tiled fill, clipped left to right) for the attribute id, {@code h}
     * units high (the 8 px track is scaled to it). False = no art for that attribute (caller draws {@link HoloCanvas#bar}).
     */
    static boolean attributeBar(HoloCanvas c, String attributeId, float x, float y, float w, float h, float fraction) {
        String base = presentation().attribute(attributeId);
        if (base == null) return false;
        Optional<Sprite> to = sprite(base + "_track"), fo = sprite(base + "_fill");
        if (to.isEmpty() || fo.isEmpty() || to.get().fillRect() == null) return false;
        Sprite track = to.get(), fill = fo.get();
        float k = h / track.height();
        if (w / k < track.nineSlice().map(n -> n.left() + n.right() + 4).orElse(8)) return false;
        c.g.pose().pushPose();
        c.g.pose().translate(x, y, 0F);
        c.g.pose().scale(k, k, 1F);
        float tw = w / k;
        nine(c, base + "_track", 0F, 0F, tw, track.height(), 1F, c.menu.world ? 0.8F : 1F);
        int[] fr = track.fillRect();
        float innerW = tw - fr[0] - (track.width() - fr[0] - fr[2]);
        int px = com.respectcraft.ui.arcane.NineSlice.fillPixels(innerW, fraction);
        if (px > 0) {
            begin(c, fill, false);
            int color = col(c, 0, 1F);
            for (float done = 0; done < px - 1e-3F; done += fill.width()) {
                float piece = Math.min(fill.width(), px - done);
                quad(fr[0] + done, fr[1], piece, fr[3], 0, 0, Math.round(piece), Math.min(fill.height(), fr[3]), color);
            }
            end();
        }
        c.g.pose().popPose();
        return true;
    }

    /** Onboarding panel (dark translucent nine-slice); WORLD keeps the centre lighter so the world shows through. */
    static boolean onboardingPanel(HoloCanvas c, float x, float y, float w, float h) {
        float center = c.hc ? 1F : c.menu.world ? 0.55F : 0.9F;
        return nineScaled(c, "onboarding/panel", x, y, w, h, 0.5F, c.menu.world ? 0.85F : 1F, center);
    }

    /** Onboarding ornament (frame, pedestal, crest, trim, corner, icon) centred on its catalog anchor. */
    static boolean ornament(HoloCanvas c, String name, float cx, float cy, float scale, float alpha, boolean flipX, boolean flipY) {
        return anchored(c, "onboarding/" + name, cx, cy, scale, alpha, flipX, flipY);
    }

    /** Native size of an onboarding sprite, or null. */
    static Sprite onboardingSprite(String name) { return sprite("onboarding/" + name).orElse(null); }

    private static final String[] PLATE_PIECES = {"tl", "tc", "tr", "bl", "bc", "br"};

    /**
     * Onboarding plate button. The two state textures have different native sizes; the importer split each into a plate
     * and ornament pieces anchored to the plate, so the plate always maps exactly onto (x, y, w, h) at half scale: the
     * hitbox and the label never move between normal/hover/pressed/selected. Optional onboarding icon ({@code randomize},
     * {@code back}, {@code confirm}, {@code body-male}...) left of the label. Falls back to the procedural button.
     */
    static boolean plateButton(HoloCanvas c, String key, String label, String icon, float x, float y, float w, float h,
                               boolean enabled, boolean selected, int accent, Runnable action) {
        if (!on() || sprite("onboarding/button_normal").isEmpty() || sprite("onboarding/button_selected").isEmpty())
            return c.button(key, label, x, y, w, h, null, accent, enabled, selected, "", action);
        HoloZone z = c.zone(x, y, w, h);
        z.enabled = enabled;
        z.click = enabled ? wrap(c, key, action) : null;
        boolean hot = enabled && c.over(x, y, w, h);
        float k = c.hoverAnim(key, hot);
        boolean down = pressed(c, key);
        String state = selected ? "selected" : "normal";
        float dy = down ? 0.5F : 0F;
        float a = enabled ? 1F : 0.5F;
        if (k > 0.01F || selected) c.glow(x + w / 2F, y + h / 2F, w * 0.45F, Ui.alpha(accent, (selected ? 0.18F : 0F) + 0.22F * k));
        String plate = "onboarding/button_" + state;
        nineScaled(c, plate, x, y + dy, w, h, 0.5F, a, c.menu.world && !c.hc ? 0.8F : 1F);
        if (k > 0.01F && !c.hc) nineScaled(c, plate, x, y + dy, w, h, 0.5F, 0.25F * k, 0F); // rim brightens on hover
        if (!c.hc) {
            for (String piece : PLATE_PIECES) {
                float px = piece.charAt(1) == 'l' ? x : piece.charAt(1) == 'r' ? x + w : x + w / 2F;
                float py = piece.charAt(0) == 't' ? y + dy : y + dy + h;
                anchored(c, plate + "_ov_" + piece, px, py, 0.5F, a * (selected ? 0.75F + 0.25F * k : 0.85F), false, false);
            }
        }
        Sprite ic = icon == null ? null : sprite("onboarding/" + icon).orElse(null);
        int color = !enabled ? c.dim() : selected ? HoloStyle.ICE : Ui.lerpColor(c.muted(), c.text(), Math.max(k, 0.45F));
        if (ic != null && h >= 40F) {
            // card: emblem-sized icon above the label (body selection); the icon breathes a little when selected
            float sc = Math.min(1F, (h - 22F) / ic.height());
            float lift = selected && HoloConfig.motion() > 0F && !HoloConfig.reducedMotion() ? (float) Math.sin(c.time * 2.2F) * 0.8F : 0F;
            if (selected && !c.hc) c.glow(x + w / 2F, y + dy + 6F + ic.height() * sc / 2F, ic.height() * sc * 0.8F, Ui.alpha(accent, 0.35F));
            blit(c, "onboarding/" + icon, x + (w - ic.width() * sc) / 2F, y + dy + 6F + lift, sc, a * (selected || hot ? 1F : 0.75F), false, false);
            String shown = Ui.fit(c.font, label, (int) (w - 14F));
            c.textCentered(shown, x + w / 2F, y + dy + h - 15F, color, !c.menu.world);
            if (hot && !shown.equals(label)) c.tooltip(java.util.List.of(net.minecraft.network.chat.Component.literal(label)));
            return hot;
        }
        float is = ic == null ? 0F : Math.min(h - 6F, 14F);
        float room = w - 16F;
        if (ic != null && room - c.font.width(label) < is + 3F) is = room > is + 12F ? is : 0F;
        String shown = Ui.fit(c.font, label, (int) (room - (is > 0 ? is + 3F : 0F)));
        float tw = c.font.width(shown) + (is > 0 ? is + 3F : 0F);
        float tx = x + (w - tw) / 2F;
        if (is > 0) {
            float sc = is / Math.max(ic.width(), ic.height());
            blit(c, "onboarding/" + icon, tx + (is - ic.width() * sc) / 2F, y + dy + (h - ic.height() * sc) / 2F, sc, a, false, false);
            tx += is + 3F;
        }
        c.text(shown, tx, y + dy + (h - 8F) / 2F, color, !c.menu.world);
        if (hot && !shown.equals(label)) c.tooltip(java.util.List.of(net.minecraft.network.chat.Component.literal(label)));
        return hot;
    }

    // ---------------------------------------------------------------- elemental manifestation

    private static float hash(int i, int salt) {
        int h = i * 0x9E3779B1 + salt * 0x85EBCA77;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h & 0xFFFF) / 65535F;
    }

    /**
     * Elemental manifestation centred at (cx, cy), emblem {@code size} units: glow, rings (the existing rune ring sprite,
     * arranged by the profile), procedural motes of the profile's motif and the emblem with its own motion. One
     * renderer, data-driven: no Element has code of its own. {@code intensity} scales glow/particles (0..1.5);
     * reduced motion or motion 0 = a still composition (frozen clock, motes at rest).
     */
    static void manifest(HoloCanvas c, com.respectcraft.profile.Element e, float cx, float cy, float size, float intensity) {
        if (e == null) return;
        com.respectcraft.ui.arcane.ElementVisual v = visual(e);
        int accent = v.accentOr(e.color());
        int second = v.secondary() != 0 ? v.secondary() : Ui.lerpColor(accent, 0xFFFFFFFF, 0.5F);
        boolean still = HoloConfig.reducedMotion() || HoloConfig.motion() <= 0F;
        float t = still ? 0F : c.time * Math.max(0.25F, HoloConfig.rawMotion());
        float s = size * v.scale();
        float glow = v.glow() * intensity;
        // 1. glow
        if (!c.hc && glow > 0.01F) {
            c.glow(cx, cy, s * 0.95F, Ui.alpha(accent, 0.22F * glow));
            c.glow(cx, cy, s * 0.5F, Ui.alpha(second, 0.18F * glow));
        }
        // 2. rings
        float rs = v.ringSpeed();
        float ringA = c.hc ? 0.55F : 0.32F * Math.min(1.2F, 0.6F + glow * 0.5F);
        switch (v.ring()) {
            case SINGLE -> c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.55F, t * rs, Ui.alpha(accent, ringA), true);
            case DOUBLE -> {
                c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.65F, t * rs, Ui.alpha(accent, ringA), true);
                c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.2F, t * rs * 1.6F, Ui.alpha(second, ringA * 0.7F), true);
            }
            case COUNTER -> {
                c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.6F, t * rs, Ui.alpha(accent, ringA), true);
                c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.3F, -t * rs * 1.3F, Ui.alpha(second, ringA * 0.8F), true);
            }
            case TRIPLE -> {
                c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.85F, t * rs, Ui.alpha(accent, ringA * 0.8F), true);
                c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.45F, -t * rs * 1.5F, Ui.alpha(second, ringA), true);
                c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.1F, t * rs * 2.4F, Ui.alpha(accent, ringA * 0.6F), true);
            }
            case BROKEN -> {
                // a ring that stutters: steps in jumps and flickers (lightning, sculk, wither)
                float step = (float) Math.floor(t * 3F);
                float flick = still ? 1F : 0.55F + 0.45F * hash((int) step, 7);
                c.sprite(HoloStyle.RUNE_RING, cx, cy, s * 1.55F, step * rs * 0.33F, Ui.alpha(accent, ringA * flick), true);
            }
            case NONE -> { }
        }
        // 3. motes
        int n = c.hc ? 0 : Math.round(v.particleCount() * Math.min(1.5F, intensity) * (still ? 0.5F : 1F) * Math.max(0.3F, HoloConfig.motion() > 0F ? 1F : 0.3F));
        if (n > 0) motes(c, v.particles(), n, cx, cy, s, t, accent, second, still);
        // 4. emblem with its own motion
        float ex = cx, ey = cy, es = s, ea = 1F;
        switch (v.motion()) {
            case PULSE -> es = s * (1F + 0.04F * (float) Math.sin(t * 2.4F));
            case RISE -> ey = cy - 1.5F * (float) Math.sin(t * 1.6F) - 0.5F;
            case FALL -> ey = cy + 1.5F * (float) Math.sin(t * 1.6F);
            case SWAY -> ex = cx + 1.6F * (float) Math.sin(t * 1.3F);
            case HOVER -> ey = cy + 1.8F * (float) Math.sin(t * 1.1F);
            case FLICKER -> ea = 0.88F + 0.12F * (float) Math.sin(t * 13F + Math.sin(t * 5F) * 2F);
            case CRACKLE -> {
                int beat = (int) Math.floor(t * 6F);
                if (!still && hash(beat, 3) > 0.82F) {
                    ex += (hash(beat, 4) - 0.5F) * 2F;
                    ey += (hash(beat, 5) - 0.5F) * 2F;
                    if (!c.hc) c.glow(cx, cy, s * 0.7F, Ui.alpha(second, 0.3F));
                }
            }
            case ORBIT -> ey = cy + 1.2F * (float) Math.sin(t * 0.9F);
            case STILL -> { }
        }
        emblemOrGem(c, e, Math.round(ex - es / 2F), Math.round(ey - es / 2F), Math.round(es), ea);
    }

    private static void motes(HoloCanvas c, com.respectcraft.ui.arcane.ElementVisual.Particles kind, int n, float cx, float cy,
                              float s, float t, int accent, int second, boolean still) {
        float r = s * 0.75F;
        c.managed(() -> {
            for (int i = 0; i < n; i++) {
                float ph = hash(i, 1), sp = 0.6F + hash(i, 2) * 0.8F, side = hash(i, 3) * 2F - 1F;
                float life = still ? ph : (t * 0.35F * sp + ph) % 1F;
                float fade = still ? 0.7F : (float) Math.sin(life * Math.PI);
                int col = hash(i, 4) > 0.65F ? second : accent;
                float x, y, sz = 1F;
                switch (kind) {
                    case EMBERS, ASH -> {             // rise and drift (fire, dragon) / slow grey fall-up (wither, shadow)
                        x = cx + side * r * 0.8F + (float) Math.sin(life * 6F + ph * 9F) * 2F;
                        y = cy + r * 0.6F - life * r * (kind == com.respectcraft.ui.arcane.ElementVisual.Particles.ASH ? 1.2F : 1.8F);
                        sz = hash(i, 5) > 0.7F ? 2F : 1F;
                    }
                    case DROPS -> {                   // fall from above (blood)
                        x = cx + side * r * 0.7F;
                        y = cy - r * 0.9F + life * r * 1.8F;
                        sz = hash(i, 5) > 0.6F ? 2F : 1F;
                    }
                    case BUBBLES -> {                 // wobble upward (water, poison)
                        x = cx + side * r * 0.7F + (float) Math.sin(life * 10F + ph * 6F) * 2.5F;
                        y = cy + r * 0.7F - life * r * 1.5F;
                        sz = hash(i, 5) > 0.5F ? 2F : 1F;
                    }
                    case FLAKES -> {                  // drift down and sideways (ice)
                        x = cx + side * r + (float) Math.sin(life * 4F + ph * 5F) * 3F;
                        y = cy - r * 0.8F + life * r * 1.6F;
                    }
                    case DUST -> {                    // settle around the base (earth)
                        x = cx + side * r * 1.1F;
                        y = cy + r * 0.55F - (float) Math.abs(Math.sin(life * Math.PI)) * r * 0.35F;
                        sz = 2F;
                    }
                    case SPARKS -> {                  // short radial bursts (lightning, redstone)
                        float ang = ph * 6.2832F;
                        float d = r * (0.45F + life * 0.7F);
                        x = cx + (float) Math.cos(ang) * d;
                        y = cy + (float) Math.sin(ang) * d;
                        fade = still ? 0.6F : fade * fade * (hash((int) (t * 8F) + i, 6) > 0.4F ? 1F : 0.2F);
                    }
                    case SHARDS -> {                  // still twinkling facets on a ring (crystal)
                        float ang = ph * 6.2832F + t * 0.2F;
                        x = cx + (float) Math.cos(ang) * r * 0.95F;
                        y = cy + (float) Math.sin(ang) * r * 0.75F;
                        fade = still ? 0.6F : 0.3F + 0.7F * Math.max(0F, (float) Math.sin(t * 3F + ph * 20F));
                        sz = 2F;
                    }
                    case VOID -> {                    // spiral inward and vanish (void, ender)
                        float ang = ph * 6.2832F + life * 3F;
                        float d = r * 1.2F * (1F - life);
                        x = cx + (float) Math.cos(ang) * d;
                        y = cy + (float) Math.sin(ang) * d * 0.8F;
                    }
                    case ORBIT -> {                   // bodies on tilted orbits (gravity)
                        float ang = ph * 6.2832F + t * sp * 1.2F * (i % 2 == 0 ? 1F : -1F);
                        float d = r * (0.85F + 0.35F * hash(i, 7));
                        x = cx + (float) Math.cos(ang) * d;
                        y = cy + (float) Math.sin(ang) * d * (0.3F + 0.25F * hash(i, 8));
                        fade = 0.85F;
                        sz = hash(i, 5) > 0.6F ? 2F : 1F;
                    }
                    case RUNES -> {                   // ticks marching round a dial (time)
                        float ang = (i / (float) n) * 6.2832F + (float) Math.floor(t * 2F) * (6.2832F / 12F);
                        x = cx + (float) Math.cos(ang) * r * 1.05F;
                        y = cy + (float) Math.sin(ang) * r * 1.05F;
                        fade = i == 0 ? 1F : 0.55F;
                        sz = i == 0 ? 2F : 1F;
                    }
                    case MOTES -> {                   // drifting light (light, sculk, default)
                        x = cx + side * r * 0.9F + (float) Math.sin(life * 3F + ph * 7F) * 3F;
                        y = cy + (hash(i, 9) - 0.5F) * r * 1.4F - life * 4F;
                    }
                    default -> { continue; }
                }
                if (fade <= 0.05F) continue;
                c.fill(x - sz / 2F, y - sz / 2F, sz, sz, Ui.alpha(col, 0.9F * fade));
            }
        });
    }

    /**
     * Rarity reveal choreography around (cx, cy) started at {@code since} (menu clock): staged pulses, expanding rings,
     * light rays, a counter-rotating sigil, orbiting sparks and a bounded glow flash, all from the rarity's
     * {@link com.respectcraft.ui.arcane.RarityReveal} profile. Never full screen, never a white flash: the flash is a glow
     * capped by the profile and the cinematic-effects slider; reduced motion keeps only a soft static glow.
     */
    static void reveal(HoloCanvas c, com.respectcraft.profile.ElementRarity rarity, float cx, float cy, float radius, float since, int color) {
        if (rarity == null || since < 0F || c.hc) return;
        com.respectcraft.ui.arcane.RarityReveal r = presentation().reveal(rarity.id(), rarity.ordinal());
        float age = c.time - since;
        boolean still = HoloConfig.reducedMotion() || HoloConfig.motion() <= 0F;
        if (still) {
            c.glow(cx, cy, radius * 1.2F, Ui.alpha(color, 0.18F + 0.15F * r.flash()));
            return;
        }
        float fx = Math.max(0.2F, HoloConfig.cinematicFx());
        // persistent layers while the result stays on screen
        if (r.sigil()) c.sprite(HoloStyle.RUNE_RING, cx, cy, radius * 2.5F, -c.time * 14F, Ui.alpha(color, 0.16F + 0.04F * rarity.ordinal()), true);
        if (r.rays() > 0) {
            float spin = c.time * 6F;
            float grow = HoloAnim.outCubic(HoloAnim.clamp01(age / Math.max(0.3F, r.duration() * 0.6F)));
            for (int i = 0; i < r.rays(); i++) {
                double ang = Math.toRadians(spin + i * 360F / r.rays());
                float len = radius * (1.1F + 0.5F * hash(i, 11)) * grow;
                float pulse = 0.5F + 0.5F * (float) Math.sin(c.time * 2F + i);
                c.line(cx, cy, cx + (float) Math.cos(ang) * len, cy + (float) Math.sin(ang) * len, Ui.alpha(color, 0.12F + 0.12F * pulse));
            }
        }
        for (int i = 0; i < r.orbiters(); i++) {
            float ang = c.time * (1.4F + 0.15F * i) + i * 6.2832F / r.orbiters();
            float d = radius * (1.05F + 0.12F * (i % 3));
            float ox = cx + (float) Math.cos(ang) * d, oy = cy + (float) Math.sin(ang) * d * 0.55F;
            c.fill(ox - 1F, oy - 1F, 2F, 2F, Ui.alpha(Ui.lerpColor(color, 0xFFFFFFFF, 0.5F), 0.9F));
            c.glow(ox, oy, 5F, Ui.alpha(color, 0.35F));
        }
        if (age > r.duration()) return;
        // one-shot choreography: staged pulses, then rings, with a bounded flash on the final beat
        float beatLen = r.duration() * 0.35F / r.stages();
        for (int b = 0; b < r.stages() - 1; b++) {
            float ba = age - b * beatLen;
            if (ba >= 0F && ba < beatLen) c.glow(cx, cy, radius * (0.6F + 0.3F * b), Ui.alpha(color, 0.35F * (1F - ba / beatLen) * fx));
        }
        float main = age - (r.stages() - 1) * beatLen;
        if (main < 0F) return;
        float k = HoloAnim.clamp01(main / Math.max(0.2F, r.duration() - (r.stages() - 1) * beatLen));
        if (r.flash() > 0F) c.glow(cx, cy, radius * (1.1F + 0.6F * k), Ui.alpha(Ui.lerpColor(color, 0xFFFFFFFF, 0.35F), r.flash() * (1F - k) * (1F - k) * fx));
        for (int i = 0; i < r.rings(); i++) {
            float rk = HoloAnim.clamp01(k * 1.25F - i * 0.18F);
            if (rk <= 0F || rk >= 1F) continue;
            c.sprite(HoloStyle.RUNE_RING, cx, cy, radius * (1.2F + 2.2F * HoloAnim.outCubic(rk)), i * 30F + rk * 40F,
                    Ui.alpha(color, 0.55F * (1F - rk)), true);
        }
    }

    /** Text colours of a theme by role (high contrast keeps the menu's own). */
    static int text(HoloCanvas c, ArcaneTheme t) { return t == null || c.hc || !on() ? c.text() : t.palette().text(); }
    static int muted(HoloCanvas c, ArcaneTheme t) { return t == null || c.hc || !on() ? c.muted() : t.palette().muted(); }
    static int dim(HoloCanvas c, ArcaneTheme t) { return t == null || c.hc || !on() ? c.dim() : t.palette().dim(); }
    static int accent(ArcaneTheme t, int fallback) { return t == null || !on() ? fallback : t.palette().accent(); }
}
