package com.respectcraft.client.relic;

import com.mojang.blaze3d.platform.NativeImage;
import com.respectcraft.RespectCraft;
import com.respectcraft.relic.RelicCosmeticDef;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicVisualDef;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Tingimento por mascara das reliquias com {@code tint_mode: colorize} (Etapa 4.17), so no cliente. Para cada aparencia
 * (tipo + {@link RelicCosmeticDef.Look} da copia) compoe UMA textura base e uma emissiva: so os texels marcados na mascara
 * primaria (gema/brilho) e na secundaria (ex.: o coracao da Clockwork Ventricle) trocam matiz e saturacao; o brilho de
 * cada texel vem da arte original (sombreamento preservado) e o resto da textura nao muda. A camada emissiva recebe a
 * mesma transformacao (inteira, com a cor da mascara primaria). Variante sem cor propria ("canonical") so aplica o
 * desvio sutil de matiz/saturacao/brilho da semente.
 *
 * <p>Cache LRU limitado ({@link #MAX} composicoes, texturas liberadas ao sair) e imagens-fonte guardadas por recurso;
 * tudo limpo no logout e na recarga de recursos. Nada e criado por quadro: a mesma copia reaproveita a composicao.
 */
public final class RelicTextureComposer {
    private static final int MAX = 128; // Etapa 4.18.0: ate oito reliquias por jogador visivel

    private record Key(ResourceLocation texture, boolean emissive, RelicCosmeticDef.Look look, boolean canonical) {}

    private static final Map<Key, ResourceLocation> CACHE = new LinkedHashMap<>(32, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, ResourceLocation> eldest) {
            if (size() <= MAX) return false;
            Minecraft.getInstance().getTextureManager().release(eldest.getValue());
            return true;
        }
    };
    private static final Map<ResourceLocation, Optional<NativeImage>> SOURCES = new HashMap<>();
    private static int counter;

    private RelicTextureComposer() {}

    /** Textura base composta (ou a original se o elemento nao tiver mascara). */
    public static ResourceLocation base(RelicDefinition def, RelicVisualDef.Element e, RelicCosmeticDef.Look look) {
        if (e.tintMask().isEmpty() && e.secondaryMask().isEmpty()) return e.texture();
        return compose(def, e, e.texture(), false, look);
    }

    /** Camada emissiva composta (mesma transformacao da base). */
    public static ResourceLocation emissive(RelicDefinition def, RelicVisualDef.Element e, RelicCosmeticDef.Look look) {
        return e.emissive().map(tex -> compose(def, e, tex, true, look)).orElse(null);
    }

    private static boolean canonical(RelicDefinition def, RelicCosmeticDef.Look look) {
        for (RelicCosmeticDef.Variant v : def.cosmetic().variants()) if (v.id().equals(look.variant())) return v.gem() == 0;
        return def.cosmetic().variants().isEmpty();
    }

    private static synchronized ResourceLocation compose(RelicDefinition def, RelicVisualDef.Element e, ResourceLocation tex,
                                                         boolean emissive, RelicCosmeticDef.Look look) {
        boolean canonical = canonical(def, look);
        Key key = new Key(tex, emissive, look, canonical);
        ResourceLocation done = CACHE.get(key);
        if (done != null) return done;
        NativeImage src = source(tex);
        if (src == null) return tex;
        NativeImage mask = e.tintMask().map(RelicTextureComposer::source).orElse(null);
        NativeImage second = e.secondaryMask().map(RelicTextureComposer::source).orElse(null);
        int w = src.getWidth(), h = src.getHeight();
        NativeImage out = new NativeImage(w, h, true);
        float[] hsv = new float[3];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int abgr = src.getPixelRGBA(x, y);
            int a = (abgr >>> 24) & 255;
            if (a == 0) {
                out.setPixelRGBA(x, y, abgr);
                continue;
            }
            float wPrimary = emissive ? 1F : weight(mask, x, y, w, h);
            float wSecond = weight(second, x, y, w, h);
            int rgb = abgrToRgb(abgr);
            int res = rgb;
            if (wSecond > 0.01F) res = mix(res, recolor(rgb, look.secondary(), canonical, look, true, hsv), wSecond);
            if (wPrimary > 0.01F && !(emissive && wSecond > 0.5F)) res = mix(res, recolor(rgb, look.gem(), canonical, look, false, hsv), wPrimary);
            out.setPixelRGBA(x, y, (a << 24) | rgbToBgr(res));
        }
        ResourceLocation id = RespectCraft.id("relic_composed/" + (counter++));
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(out));
        CACHE.put(key, id);
        return id;
    }

    private static float weight(NativeImage m, int x, int y, int w, int h) {
        if (m == null) return 0F;
        int mx = m.getWidth() == w ? x : x * m.getWidth() / w, my = m.getHeight() == h ? y : y * m.getHeight() / h;
        int p = m.getPixelRGBA(mx, my);
        float a = ((p >>> 24) & 255) / 255F;
        float lum = Math.max(p & 255, Math.max((p >> 8) & 255, (p >> 16) & 255)) / 255F;
        return a * lum;
    }

    /** Novo matiz/saturacao, brilho do texel original (sombreamento preservado). */
    private static int recolor(int rgb, int target, boolean canonical, RelicCosmeticDef.Look look, boolean secondary, float[] hsv) {
        toHsv(rgb, hsv);
        if (canonical) {
            float shift = secondary ? look.hueShift() * 0.5F : look.hueShift();
            hsv[0] = ((hsv[0] + shift) % 360F + 360F) % 360F;
            hsv[1] = clamp(hsv[1] * look.saturation());
            hsv[2] = clamp(hsv[2] * (secondary ? 1F + (look.brightness() - 1F) * 0.5F : look.brightness()));
        } else {
            float[] t = new float[3];
            toHsv(target & 0xFFFFFF, t);
            hsv[0] = t[0];
            hsv[1] = clamp(0.25F * hsv[1] + 0.75F * t[1]);
            hsv[2] = clamp(hsv[2] * (0.85F + 0.3F * t[2]) * look.brightness());
        }
        return fromHsv(hsv);
    }

    private static float clamp(float v) { return Math.max(0F, Math.min(1F, v)); }

    private static int mix(int a, int b, float k) {
        int r = Math.round(((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = Math.round(((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = Math.round((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    private static int abgrToRgb(int abgr) { return ((abgr & 255) << 16) | (abgr & 0xFF00) | ((abgr >> 16) & 255); }

    private static int rgbToBgr(int rgb) { return ((rgb & 255) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 255); }

    private static void toHsv(int rgb, float[] out) {
        float r = ((rgb >> 16) & 255) / 255F, g = ((rgb >> 8) & 255) / 255F, b = (rgb & 255) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = 0;
        if (d > 1e-6F) {
            if (max == r) h = ((g - b) / d) % 6F;
            else if (max == g) h = (b - r) / d + 2F;
            else h = (r - g) / d + 4F;
            h *= 60F;
            if (h < 0) h += 360F;
        }
        out[0] = h;
        out[1] = max <= 0 ? 0 : d / max;
        out[2] = max;
    }

    private static int fromHsv(float[] hsv) {
        int argb = RelicCosmeticDef.shift(0xFFFF0000, hsv[0], 1F, 1F); // matiz puro
        float r = ((argb >> 16) & 255) / 255F, g = ((argb >> 8) & 255) / 255F, b = (argb & 255) / 255F;
        float s = hsv[1], v = hsv[2];
        r = v * (1 - s + s * r);
        g = v * (1 - s + s * g);
        b = v * (1 - s + s * b);
        return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }

    private static NativeImage source(ResourceLocation tex) {
        return SOURCES.computeIfAbsent(tex, t -> {
            var res = Minecraft.getInstance().getResourceManager().getResource(t);
            if (res.isEmpty()) return Optional.empty();
            try (InputStream in = res.get().open()) {
                return Optional.of(NativeImage.read(in));
            } catch (Exception ex) {
                RespectCraft.LOGGER.warn("Relic texture {} unreadable ({})", t, ex.toString());
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** Logout e recarga de recursos: libera as composicoes e as imagens-fonte. */
    public static synchronized void clear() {
        var tm = Minecraft.getInstance().getTextureManager();
        for (ResourceLocation id : CACHE.values()) tm.release(id);
        CACHE.clear();
        for (Optional<NativeImage> img : SOURCES.values()) img.ifPresent(NativeImage::close);
        SOURCES.clear();
    }

    /** Composicoes vivas (comando de validacao). */
    public static synchronized int size() { return CACHE.size(); }
}
