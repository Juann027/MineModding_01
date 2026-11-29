package com.respectcraft.anomalous;

/**
 * Ajustes do gerador Anomalous (Etapa 4.15.6), sem Minecraft: a mesma conta do {@code build-anomalous-beta.ps1}
 * entregue pelo dono, pixel a pixel, sobre ARGB nao pre-multiplicado ({@code 0xAARRGGBB}). O cliente le a textura
 * de origem da instalacao do jogador (Programmer Art, senao o vanilla), aplica {@link #paint} (ou
 * {@link #grassSideComposite}) e depois {@link #anomalyFilter} (10% de dessaturacao por luminancia Rec.709).
 * Arredondamento igual ao do script: {@code [Math]::Round} do .NET = metade para o par ({@link Math#rint}).
 * Conferido no {@code SelfTest} e, contra os PNGs do pacote local, por {@code tools/anomalous/check_paint.sh}.
 */
public final class AnomalousPaint {
    private AnomalousPaint() {}

    /** Operacoes do {@code asset-manifest.json} (campo {@code operation}). */
    public enum Op {
        COPY("copy"), GRASS_TINT("grass_tint"), FOLIAGE_TINT("foliage_tint"), WATER_STILL_BETA("water_still_beta"),
        WATER_FLOW_BETA("water_flow_beta"), WATER_OVERLAY_BETA("water_overlay_beta"), COPPER_ORE_CLASSIC("copper_ore_classic"),
        COPPER_METAL("copper_metal"), NETHERITE_METAL("netherite_metal"), NETHERITE_TOOL_CLASSIC("netherite_tool_classic"),
        GRASS_SIDE_COMPOSITE("grass_side_composite");

        public final String id;

        Op(String id) { this.id = id; }

        public static Op byId(String id) {
            for (Op op : values()) if (op.id.equals(id)) return op;
            throw new IllegalArgumentException("Unknown Anomalous texture operation: " + id);
        }
    }

    /** Dessaturacao padrao do pacote (o filtro e aplicado uma vez, aqui; nunca de novo sobre um PNG pronto). */
    public static final int GRAY_PERCENT = 10;

    static int clampByte(double v) {
        return (int) Math.max(0, Math.min(255, Math.rint(v)));
    }

    static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** {@code Paint} do script: so pixels com alfa > 0; {@code COPY} nao muda nada. */
    public static void paint(int[] px, int width, Op op) {
        if (op == Op.COPY || op == Op.GRASS_SIDE_COMPOSITE) return;
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int alphaIn = p >>> 24;
            if (alphaIn == 0) continue;
            int x = i % width, y = i / width;
            double r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF, alpha = alphaIn;
            switch (op) {
                case GRASS_TINT -> { r = r * 145 / 255; g = g * 189 / 255; b = b * 89 / 255; }
                case FOLIAGE_TINT -> { r = r * 119 / 255; g = g * 171 / 255; b = b * 47 / 255; }
                case WATER_STILL_BETA -> {
                    double v = r;
                    r = 0.210 * v + 9.401; g = 0.415 * v - 6.330; b = 0.009 * v + 242.507; alpha = 0.450 * v + 99.332;
                }
                case WATER_FLOW_BETA -> {
                    double v = r;
                    r = 0.405 * v - 19.615; g = 0.782 * v - 60.684; b = 0.021 * v + 240.649; alpha = 0.603 * v + 73.298;
                }
                case WATER_OVERLAY_BETA -> { double v = r; r = v * 0.25; g = v * 0.45; b = 242; }
                case COPPER_ORE_CLASSIC -> {
                    if ((r - b) > 14 && (r - g) > 3) {
                        double l = (r + g + b) / 3;
                        if ((x * 3 + y * 5) % 7 < 2) { r = l * 0.58; g = l * 1.08; b = l * 0.85; }
                        else { r = l * 1.15; g = l * 0.70; b = l * 0.39; }
                    }
                }
                case COPPER_METAL -> { double l = (r + g + b) / 3; r = l * 1.12; g = l * 0.64; b = l * 0.43; }
                case NETHERITE_METAL -> { double l = (r + g + b) / 3; r = l * 0.39 + 9; g = l * 0.35 + 9; b = l * 0.43 + 9; }
                case NETHERITE_TOOL_CLASSIC -> {
                    if (g > (r + 8) && b > (r + 8)) {
                        double l = (r + g + b) / 3; r = l * 0.42 + 10; g = l * 0.38 + 10; b = l * 0.47 + 10;
                    }
                }
                default -> {}
            }
            px[i] = argb(clampByte(alpha), clampByte(r), clampByte(g), clampByte(b));
        }
    }

    /**
     * Lateral da grama: a sobreposicao ({@code grass_block_side_overlay}) recebe {@code grass_tint} e e desenhada por
     * cima da lateral (fonte sobre destino, alfa nao pre-multiplicado, como o {@code DrawImageUnscaled} do GDI+).
     */
    public static void grassSideComposite(int[] base, int[] overlay) {
        int[] ov = overlay.clone();
        paint(ov, 1, Op.GRASS_TINT); // grass_tint nao depende de x/y
        for (int i = 0; i < base.length && i < ov.length; i++) {
            int s = ov[i], d = base[i];
            int sa = s >>> 24;
            if (sa == 0) continue;
            if (sa == 255) { base[i] = s; continue; }
            double fa = sa / 255.0, da = (d >>> 24) / 255.0;
            double oa = fa + da * (1 - fa);
            if (oa <= 0) { base[i] = 0; continue; }
            int r = clampByte((((s >> 16) & 0xFF) * fa + ((d >> 16) & 0xFF) * da * (1 - fa)) / oa);
            int g = clampByte((((s >> 8) & 0xFF) * fa + ((d >> 8) & 0xFF) * da * (1 - fa)) / oa);
            int b = clampByte(((s & 0xFF) * fa + (d & 0xFF) * da * (1 - fa)) / oa);
            base[i] = argb(clampByte(oa * 255), r, g, b);
        }
    }

    /** {@code Apply-AnomalyFilter}: cada canal = (100-p)% do original + p% da luminancia Rec.709; alfa intocado. */
    public static void anomalyFilter(int[] px, int grayPercent) {
        if (grayPercent <= 0) return;
        double amount = grayPercent / 100.0, keep = 1.0 - amount;
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int a = p >>> 24;
            if (a == 0) continue;
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            double gray = 0.2126 * r + 0.7152 * g + 0.0722 * b;
            px[i] = argb(a, clampByte(r * keep + gray * amount), clampByte(g * keep + gray * amount), clampByte(b * keep + gray * amount));
        }
    }

    /** Uma textura pronta: {@link #paint} (ou o composto da grama) e depois o filtro. {@code overlay} so para a grama. */
    public static int[] build(int[] source, int width, Op op, int[] overlay) {
        int[] px = source.clone();
        if (op == Op.GRASS_SIDE_COMPOSITE) grassSideComposite(px, overlay);
        else paint(px, width, op);
        anomalyFilter(px, GRAY_PERCENT);
        return px;
    }
}
