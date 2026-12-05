package com.respectcraft.ui.arcane;

import com.respectcraft.relic.RelicRules;

/**
 * Layout of the wide Relics plate (Stage 4.17.1), pure and checked by the self-test across sizes. Two columns: the
 * <b>presentation column</b> (selected-relic showcase on top, layered information below) and the <b>collection column</b>
 * (primary equipment sockets, the secondary shelf, the toolbar with search, the collection grid). WORLD puts the
 * showcase on the left (the panel floats beside the player), SCREEN on the right, as in the kit's relic concepts.
 *
 * <p>Stage 4.18.0: the equipment is the framework's — three large primary plates (I-III) on the first row and the five
 * smaller secondary sockets (i-v) in an engraved strip on the second row ({@link #secondary}); the favorites shelf shares
 * that row to the right ({@link #shelf}, only existing copies, never an equipment tier). Rectangles are
 * {@code {x, y, w, h}} in plate-local units.
 */
public record RelicLayout(float[] showcase, float[] info, float[] primary, float[] secondary, float[] shelf, int shelfCount,
                          float[] toolbar, float[] vault, float dividerX, boolean showcaseLeft) {
    public static final float PRIMARY_H = 40F, SHELF_H = 28F, TOOLBAR_H = 36F, GAP = 9F;
    public static final float SECONDARY_SIZE = 24F, SECONDARY_GAP = 5F;
    /** Secondary row: 24 px sockets plus the lowercase numeral line under them. */
    public static final float SECONDARY_ROW_H = 34F;
    /** Room reserved at the end of a group for its visibility toggle (eye). */
    public static final float GROUP_TOGGLE_W = 20F;
    /** Width of the secondary strip: five sockets, padding and the group toggle. */
    public static final float SECONDARY_W = RelicRules.SECONDARY_SLOTS * (SECONDARY_SIZE + SECONDARY_GAP) - SECONDARY_GAP + 8F + GROUP_TOGGLE_W;
    /** Height of the always-visible info block (name, seals, quality, actions, tabs) above the tab area. */
    public static final float PRIMARY_INFO_H = 98F;

    /** Narrowest plate that gets the two-column layout (below it the view switches to sub-views). */
    public static final float MIN_WIDE = 430F;

    public static boolean wide(float w) { return w >= MIN_WIDE; }

    public static RelicLayout compute(float x, float y, float w, float h, boolean showcaseLeft, int shelfMax, boolean selection) {
        float lw = clamp(w * 0.41F, 172F, 250F);
        float cw = w - lw - GAP;
        float lx = showcaseLeft ? x : x + cw + GAP;
        float cx = showcaseLeft ? x + lw + GAP : x;
        float maxShow = Math.min(lw * 0.80F, h * 0.44F);
        float showH = selection ? clamp(h - PRIMARY_INFO_H - 56F, Math.min(64F, maxShow), maxShow) : maxShow;
        float[] showcase = {lx, y, lw, showH};
        float[] info = {lx, y + showH + 4F, lw, Math.max(0F, h - showH - 4F)};
        float[] primary = {cx, y, cw, PRIMARY_H};
        float ry = y + PRIMARY_H + 4F;
        float[] secondary = {cx, ry, Math.min(cw, SECONDARY_W), SECONDARY_ROW_H};
        float shelfX = cx + secondary[2] + 6F, shelfW = Math.max(0F, cx + cw - shelfX);
        int fit = (int) Math.floor((shelfW - 22F + SECONDARY_GAP) / (SECONDARY_SIZE + SECONDARY_GAP));
        int count = Math.max(0, Math.min(shelfMax, fit));
        float[] shelf = {Math.min(shelfX, cx + cw), ry, shelfW, SECONDARY_ROW_H};
        float ty = ry + SECONDARY_ROW_H + 4F;
        float[] toolbar = {cx, ty, cw, TOOLBAR_H};
        float vy = ty + TOOLBAR_H + 3F;
        float[] vault = {cx, vy, cw, Math.max(0F, y + h - vy)};
        float divider = showcaseLeft ? x + lw + GAP / 2F : x + cw + GAP / 2F;
        return new RelicLayout(showcase, info, primary, secondary, shelf, count, toolbar, vault, divider, showcaseLeft);
    }

    /** Columns of the collection grid for a cell size and gap inside {@code width}. */
    public static int gridColumns(float width, float cell, float gap) {
        return Math.max(1, (int) Math.floor((width - 4F + gap) / (cell + gap)));
    }

    /** Rows visible for a scroll offset (first, last inclusive), only those are drawn. */
    public static int[] visibleRows(float scroll, float viewport, float rowH, int rows) {
        if (rows <= 0) return new int[]{0, -1};
        int first = Math.max(0, (int) Math.floor((scroll - 2F) / rowH));
        int last = Math.min(rows - 1, (int) Math.floor((scroll + viewport) / rowH));
        return new int[]{first, last};
    }

    static boolean inside(float[] r, float x, float y, float w, float h) {
        return r[2] >= 0F && r[3] >= 0F && r[0] >= x - 1e-3F && r[1] >= y - 1e-3F && r[0] + r[2] <= x + w + 1e-3F && r[1] + r[3] <= y + h + 1e-3F;
    }

    static boolean overlap(float[] a, float[] b) {
        return a[2] > 0 && a[3] > 0 && b[2] > 0 && b[3] > 0
                && a[0] < b[0] + b[2] - 1e-3F && b[0] < a[0] + a[2] - 1e-3F && a[1] < b[1] + b[3] - 1e-3F && b[1] < a[1] + a[3] - 1e-3F;
    }

    /** Self-check used by the self-test: every region inside the box and no two regions overlapping. */
    public boolean valid(float x, float y, float w, float h) {
        float[][] all = {showcase, info, primary, secondary, shelf, toolbar, vault};
        for (float[] r : all) if (!inside(r, x, y, w, h)) return false;
        for (int i = 0; i < all.length; i++) for (int j = i + 1; j < all.length; j++) if (overlap(all[i], all[j])) return false;
        // the five secondary sockets always fit their strip (the primary row is split by the view into three plates)
        if (secondary[2] < RelicRules.SECONDARY_SLOTS * (SECONDARY_SIZE + SECONDARY_GAP) - SECONDARY_GAP) return false;
        return showcaseLeft ? showcase[0] < primary[0] : showcase[0] > primary[0];
    }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }
}
