package com.respectcraft.ui.arcane;

/**
 * Nine-slice math of the Arcane UI (Stage 4.17.1), pure and checked by the self-test. Corners are always copied at their
 * native size (never scaled); edges are <b>tiled</b> in whole source pieces (the last one cut, never stretched), so
 * studs and runes on the rims keep their pixel spacing; the centre is stretched (it is a flat translucent fill in every
 * kit frame). Sizes smaller than the corners are raised to {@link #fitWidth}/{@link #fitHeight}: a frame never squashes
 * its corners. Insets follow the kit catalog order (left, top, right, bottom); zero insets make three-slice bars.
 *
 * <p>No allocation per draw: {@link #forEach} calls a sink once per patch.
 */
public record NineSlice(int texW, int texH, int left, int top, int right, int bottom, int minW, int minH) {
    public NineSlice {
        if (texW <= 0 || texH <= 0) throw new IllegalArgumentException("texture size");
        if (left < 0 || top < 0 || right < 0 || bottom < 0 || left + right >= texW || top + bottom >= texH) throw new IllegalArgumentException("insets " + left + "," + top + "," + right + "," + bottom
                + " for " + texW + "x" + texH);
    }

    /** From the catalog array {@code [left, top, right, bottom]} (null/short = no slicing on that axis). */
    public static NineSlice of(int texW, int texH, int[] insets, int[] min) {
        int l = insets != null && insets.length == 4 ? insets[0] : 0;
        int t = insets != null && insets.length == 4 ? insets[1] : 0;
        int r = insets != null && insets.length == 4 ? insets[2] : 0;
        int b = insets != null && insets.length == 4 ? insets[3] : 0;
        int mw = min != null && min.length == 2 ? min[0] : 0, mh = min != null && min.length == 2 ? min[1] : 0;
        return new NineSlice(texW, texH, l, t, r, b, mw, mh);
    }

    /** Receives one patch: destination rectangle and the source rectangle in texture pixels. */
    @FunctionalInterface
    public interface Sink {
        void patch(float dx, float dy, float dw, float dh, int u, int v, int uw, int vh);
    }

    /** Smallest width that keeps both side corners intact (and the catalog minimum). */
    public float fitWidth(float w) { return Math.max(w, Math.max(minW, left + right + (centerW() > 0 ? 1 : 0))); }

    public float fitHeight(float h) { return Math.max(h, Math.max(minH, top + bottom + (centerH() > 0 ? 1 : 0))); }

    public int centerW() { return texW - left - right; }

    public int centerH() { return texH - top - bottom; }

    /**
     * Patches for a frame at (x, y) of size w x h (raised to the fit size). Edges tile in source-sized pieces; the last
     * piece is cut (shorter source and destination), so texels stay square.
     */
    public void forEach(float x, float y, float w, float h, Sink sink) {
        w = fitWidth(w);
        h = fitHeight(h);
        int cw = centerW(), ch = centerH();
        float innerW = w - left - right, innerH = h - top - bottom;
        float x1 = x + w - right, y1 = y + h - bottom;
        // corners: native size
        if (left > 0 && top > 0) sink.patch(x, y, left, top, 0, 0, left, top);
        if (right > 0 && top > 0) sink.patch(x1, y, right, top, texW - right, 0, right, top);
        if (left > 0 && bottom > 0) sink.patch(x, y1, left, bottom, 0, texH - bottom, left, bottom);
        if (right > 0 && bottom > 0) sink.patch(x1, y1, right, bottom, texW - right, texH - bottom, right, bottom);
        // edges: tiled
        if (cw > 0 && innerW > 0) {
            if (top > 0) tileX(x + left, y, innerW, top, left, 0, cw, top, sink);
            if (bottom > 0) tileX(x + left, y1, innerW, bottom, left, texH - bottom, cw, bottom, sink);
        }
        if (ch > 0 && innerH > 0) {
            if (left > 0) tileY(x, y + top, left, innerH, 0, top, left, ch, sink);
            if (right > 0) tileY(x1, y + top, right, innerH, texW - right, top, right, ch, sink);
        }
        // centre: stretched (flat fill)
        if (cw > 0 && ch > 0 && innerW > 0 && innerH > 0) sink.patch(x + left, y + top, innerW, innerH, left, top, cw, ch);
    }

    private static void tileX(float x, float y, float w, float h, int u, int v, int uw, int vh, Sink sink) {
        float done = 0F;
        while (done < w - 1e-3F) {
            float piece = Math.min(uw, w - done);
            int src = Math.max(1, Math.round(piece));
            sink.patch(x + done, y, piece, h, u, v, Math.min(uw, src), vh);
            done += piece;
        }
    }

    private static void tileY(float x, float y, float w, float h, int u, int v, int uw, int vh, Sink sink) {
        float done = 0F;
        while (done < h - 1e-3F) {
            float piece = Math.min(vh, h - done);
            int src = Math.max(1, Math.round(piece));
            sink.patch(x, y + done, w, piece, u, v, uw, Math.min(vh, src));
            done += piece;
        }
    }

    /** Fill width in whole pixels of a left-to-right bar ({@code fraction} clamped; NaN = empty). */
    public static int fillPixels(float innerWidth, float fraction) {
        if (Float.isNaN(fraction) || innerWidth <= 0F) return 0;
        float f = fraction < 0F ? 0F : fraction > 1F ? 1F : fraction;
        return Math.round(innerWidth * f);
    }
}
