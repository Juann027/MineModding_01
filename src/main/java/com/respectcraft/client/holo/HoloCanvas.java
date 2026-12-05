package com.respectcraft.client.holo;

import com.respectcraft.RespectCraft;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.ui.HoloSilhouette;
import cyou.rimuru.rimulib.mc1211.client.api.UiApi;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * Pincel de um painel holografico: primitivas de desenho (vidro, molduras, barras, pilulas, botoes), tipografia
 * (fontes DISPLAY/LABEL/MONO do Rimulib {@code UiApi}, com o fonte vanilla como reserva) e o registro das regioes
 * interativas do quadro. Tudo em coordenadas locais do painel; a opacidade de revelacao ({@link #alpha}) multiplica
 * cada cor, entao o conteudo entra em cascata sem mexer no vidro.
 */
final class HoloCanvas {
    /** Tipos do Rimulib; {@code cap} = altura das maiusculas na escala 1 (medida no cliente real). */
    enum Type {
        DISPLAY(UiApi.Font.DISPLAY), LABEL(UiApi.Font.LABEL), MONO(UiApi.Font.MONO);

        final UiApi.Font font;
        Type(UiApi.Font font) { this.font = font; }
    }

    private static boolean rimulibText = true;

    final Minecraft mc = Minecraft.getInstance();
    final Font font = mc.font;
    GuiGraphics g;
    HoloSurface surface;
    HoloPanel panel;
    HoloMenu menu;
    /** Opacidade do elemento atual (revelacao em cascata). */
    float alpha = 1F;
    boolean hc;
    float opacity = 1F;
    float time, dt;
    private final Map<String, float[]> hover = new HashMap<>();
    /** Etapa 4.17.1: momento do ultimo clique por chave de botao (estado "pressionado" curto do Arcane UI). */
    final Map<String, Float> pressed = new HashMap<>();

    void bind(GuiGraphics g, HoloPanel panel, HoloMenu menu, float time, float dt) {
        this.g = g;
        this.panel = panel;
        this.surface = panel.surface;
        this.menu = menu;
        this.time = time;
        this.dt = dt;
        this.alpha = 1F;
        this.hc = HoloConfig.highContrast();
        this.opacity = HoloConfig.opacity();
        resetOrigin();
    }

    /** Opacidade do elemento {@code index} da cascata de revelacao (multiplicada pela do conteudo do painel). */
    float stage(float since, int index) {
        alpha = panel.contentAlpha * reveal(since, index, 0.035F);
        return alpha;
    }

    // ---------------------------------------------------------------- cores

    int c(int argb) { return Ui.alpha(argb, alpha); }
    int text() { return HoloStyle.text(hc); }
    int muted() { return HoloStyle.muted(hc); }
    int dim() { return HoloStyle.dim(hc); }
    boolean visible() { return alpha > 0.025F; }

    /** Revelacao em cascata: elemento {@code index} entra {@code step} s depois do anterior. */
    float reveal(float since, int index, float step) {
        if (HoloConfig.reducedMotion()) return HoloAnim.window(since, 0F, 0.12F);
        return HoloAnim.outCubic(HoloAnim.window(since, index * step, 0.22F));
    }

    // ---------------------------------------------------------------- primitivas

    private int managedDepth;

    /** Lote de retangulos (um envio so); aninhado vira um lote unico. */
    void managed(Runnable r) {
        if (managedDepth > 0) {
            r.run();
            return;
        }
        managedDepth++;
        try {
            g.drawManaged(r);
        } finally {
            managedDepth--;
        }
    }

    void fill(float x, float y, float w, float h, int argb) {
        int col = c(argb);
        if ((col >>> 24) == 0 || w <= 0 || h <= 0) return;
        g.fill(Mth.floor(x), Mth.floor(y), Mth.floor(x + w), Mth.floor(y + h), col);
    }

    void gradient(float x, float y, float w, float h, int top, int bottom) {
        if (w <= 0 || h <= 0 || !visible()) return;
        g.fillGradient(Mth.floor(x), Mth.floor(y), Mth.floor(x + w), Mth.floor(y + h), c(top), c(bottom));
    }

    void frame(float x, float y, float w, float h, int argb) {
        managed(() -> {
            fill(x, y, w, 1, argb);
            fill(x, y + h - 1, w, 1, argb);
            fill(x, y + 1, 1, h - 2, argb);
            fill(x + w - 1, y + 1, 1, h - 2, argb);
        });
    }

    /** Losango de pixels centrado em (cx, cy) com "raio" {@code r} (0 = um ponto). */
    void diamond(float cx, float cy, int r, int argb) {
        int x0 = Mth.floor(cx), y0 = Mth.floor(cy);
        managed(() -> {
            for (int i = -r; i <= r; i++) {
                int half = r - Math.abs(i);
                fill(x0 - half, y0 + i, 2 * half + 1, 1, argb);
            }
        });
    }

    /** Losango vazado (so o contorno), para encaixes e marcadores. */
    void diamondOutline(float cx, float cy, int r, int argb) {
        int x0 = Mth.floor(cx), y0 = Mth.floor(cy);
        managed(() -> {
            for (int i = -r; i <= r; i++) {
                int half = r - Math.abs(i);
                fill(x0 - half, y0 + i, 1, 1, argb);
                if (half > 0) fill(x0 + half, y0 + i, 1, 1, argb);
            }
        });
    }

    /**
     * Faixa de runas (fonte {@code alt} da mesa de encantamento) cortada em {@code maxW}: so decoracao, sempre
     * apagada. {@code seed} escolhe a sequencia (cada placa a sua).
     */
    void runes(float x, float y, float maxW, int seed, int argb) {
        if (maxW < 8F || alpha < 0.03F || hc) return;
        String all = HoloStyle.runeSlice(seed, 48);
        int n = all.length();
        while (n > 0 && font.width(HoloStyle.runes(all.substring(0, n))) > maxW) n--;
        if (n <= 0) return;
        g.drawString(font, HoloStyle.runes(all.substring(0, n)), (int) x, (int) y, c(argb), false);
    }

    /** Brilho radial aditivo (soma luz sem furar o alfa do vidro). */
    void glow(float cx, float cy, float radius, int argb) {
        float a = ((argb >>> 24) / 255F) * alpha;
        if (a <= 0.01F || radius <= 0.5F) return;
        g.flush();
        HoloSurface.additive();
        g.setColor(((argb >> 16) & 255) / 255F, ((argb >> 8) & 255) / 255F, (argb & 255) / 255F, a);
        g.pose().pushPose();
        g.pose().translate(cx - radius, cy - radius, 0F);
        g.pose().scale(radius / 16F, radius / 16F, 1F);
        g.blit(Ui.GLOW, 0, 0, 0, 0, 32, 32, 32, 32);
        g.pose().popPose();
        g.setColor(1F, 1F, 1F, 1F);
        HoloSurface.accumulate();
    }

    /** Icone 128x128 do mod (habilidades/abas). */
    void icon(ResourceLocation tex, float x, float y, float size, float tint) {
        if (!visible()) return;
        HoloSurface.accumulate();
        g.setColor(tint, tint, tint, alpha);
        g.pose().pushPose();
        g.pose().translate(x, y, 0F);
        g.pose().scale(size / 16F, size / 16F, 1F);
        g.blit(tex, 0, 0, 16, 16, 0, 0, 128, 128, 128, 128);
        g.pose().popPose();
        g.setColor(1F, 1F, 1F, 1F);
    }

    /**
     * Etapa 4.17: sprite do atlas de blocos/itens (icone de reliquia: 16x16, animado pelo atlas com o .mcmeta), sempre
     * em pixels inteiros e filtro mais-proximo, sem tingir. {@code a} multiplica a opacidade.
     */
    void atlasSprite(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, float x, float y, float size, float a) {
        float k = a * alpha;
        if (k <= 0.01F || sprite == null) return;
        g.flush();
        HoloSurface.accumulate();
        g.setColor(1F, 1F, 1F, k);
        g.pose().pushPose();
        g.pose().translate(Math.round(x), Math.round(y), 0F);
        float s = Math.max(1F, Math.round(size)) / 16F;
        g.pose().scale(s, s, 1F);
        g.blit(0, 0, 0, 16, 16, sprite);
        g.pose().popPose();
        g.flush();
        g.setColor(1F, 1F, 1F, 1F);
    }

    /** Etapa 4.17: item desenhado pelo renderizador (reserva quando nao ha sprite proprio). */
    void item(net.minecraft.world.item.ItemStack stack, float x, float y, float size) {
        if (!visible() || stack.isEmpty()) return;
        g.flush();
        HoloSurface.accumulate();
        g.pose().pushPose();
        g.pose().translate(x, y, 0F);
        g.pose().scale(size / 16F, size / 16F, 1F);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
        g.flush();
        HoloSurface.accumulate();
    }

    // ---------------------------------------------------------------- silhuetas e projecao (Etapa 4.15.1)

    private final java.util.Set<ResourceLocation> smoothed = new java.util.HashSet<>();

    /**
     * Sprite proprio (branco, tingido por {@code argb}) centrado em (cx, cy), girado {@code deg} graus.
     * {@code additive}: soma luz (sigilo de fundo, so aparece sobre o vidro); senao mistura normal (medalhoes, que
     * podem sair da silhueta). Filtro linear: os sprites sao 256 px e aparecem pequenos.
     */
    void sprite(ResourceLocation tex, float cx, float cy, float size, float deg, int argb, boolean additive) {
        float a = ((argb >>> 24) / 255F) * alpha;
        if (a <= 0.01F || size <= 0.5F) return;
        if (smoothed.add(tex)) mc.getTextureManager().getTexture(tex).setFilter(true, false);
        g.flush();
        if (additive) HoloSurface.additive();
        else HoloSurface.accumulate();
        g.setColor(((argb >> 16) & 255) / 255F, ((argb >> 8) & 255) / 255F, (argb & 255) / 255F, a);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0F);
        if (deg != 0F) g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(deg));
        g.pose().scale(size / 64F, size / 64F, 1F);
        g.blit(tex, -32, -32, 64, 64, 0, 0, 256, 256, 256, 256);
        g.pose().popPose();
        g.flush();
        g.setColor(1F, 1F, 1F, 1F);
        HoloSurface.accumulate();
    }

    /** Gradiente vertical recortado pelas faixas de uma silhueta: {@code top} em {@code yA}, {@code bottom} em {@code yB}. */
    void spanGradient(List<float[]> spans, float yA, float yB, int top, int bottom) {
        if (!visible() || spans == null || yB <= yA) return;
        managed(() -> {
            for (float[] s : spans) {
                float y0 = Math.max(s[0], yA), y1 = Math.min(s[1], yB);
                if (y1 <= y0 || s[3] <= s[2]) continue;
                int c0 = Ui.lerpColor(top, bottom, (y0 - yA) / (yB - yA));
                int c1 = Ui.lerpColor(top, bottom, (y1 - yA) / (yB - yA));
                g.fillGradient(Mth.floor(s[2]), Mth.floor(y0), Mth.floor(s[3]), Mth.floor(y1), c(c0), c(c1));
            }
        });
    }

    /** Linha de pixels de (ax, ay) a (bx, by): retas em um retangulo, diagonais em degraus de 1 px. */
    void line(float ax, float ay, float bx, float by, int argb) {
        float dx = bx - ax, dy = by - ay;
        if (Math.abs(dx) < 0.5F || Math.abs(dy) < 0.5F) {
            fill(Math.min(ax, bx), Math.min(ay, by), Math.max(1F, Math.abs(dx)), Math.max(1F, Math.abs(dy)), argb);
            return;
        }
        int n = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        managed(() -> {
            for (int i = 0; i < n; i++) fill(ax + dx * i / n, ay + dy * i / n, 1, 1, argb);
        });
    }

    /** Contorno de um poligono (pares x,y); {@code edgeMin} pula arestas mais curtas (filete interrompido). */
    void polyline(float[] poly, int argb, float edgeMin) {
        float panelEdgeX = panel.shape == null ? 1e9F : panel.shapeW - 1F, panelEdgeY = panel.shape == null ? 1e9F : panel.shapeH - 1F;
        int n = poly.length / 2;
        managed(() -> {
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ax = poly[2 * i], ay = poly[2 * i + 1], bx = poly[2 * j], by = poly[2 * j + 1];
                if (edgeMin > 0F && Math.hypot(bx - ax, by - ay) < edgeMin) continue;
                // arestas de baixo/direita encostam por dentro (a forma vai ate w/h exclusivos)
                line(Math.min(ax, panelEdgeX), Math.min(ay, panelEdgeY), Math.min(bx, panelEdgeX), Math.min(by, panelEdgeY), argb);
            }
        });
    }


    /** Realce das arestas diagonais (os cortes da silhueta), a assinatura de cada forma. */
    private void bladeEdges(float[] poly, int argb) {
        float panelEdgeX = panel.shape == null ? 1e9F : panel.shapeW - 1F, panelEdgeY = panel.shape == null ? 1e9F : panel.shapeH - 1F;
        int n = poly.length / 2;
        managed(() -> {
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ax = poly[2 * i], ay = poly[2 * i + 1], bx = poly[2 * j], by = poly[2 * j + 1];
                if (Math.abs(bx - ax) < 2F || Math.abs(by - ay) < 2F) continue;
                line(Math.min(ax, panelEdgeX), Math.min(ay, panelEdgeY), Math.min(bx, panelEdgeX), Math.min(by, panelEdgeY), argb);
                diamond(Math.min(ax, panelEdgeX), Math.min(ay, panelEdgeY), 1, argb);
                diamond(Math.min(bx, panelEdgeX), Math.min(by, panelEdgeY), 1, argb);
            }
        });
    }

    /**
     * Corpo de uma placa projetada (Etapa 4.15.1): silhueta da secao em grafite translucido, linhas de interlace da
     * projecao, luz que sobe do foco (embaixo), sigilo da secao girando devagar no fundo (aditivo: so aparece sobre o
     * vidro), filete de ferro na borda, filete interno da cor da secao interrompido nas arestas curtas e os cortes
     * realcados. Grava a silhueta no painel para o contorno 3D.
     */
    void body(HoloSilhouette.Kind kind, float w, float h, int accent, HoloStyle.Theme theme, int sigilColor) {
        panel.silhouette(kind, w, h);
        float o = hc ? 1F : opacity;
        float saved = alpha;
        alpha = 1F;
        int top = hc ? HoloStyle.GLASS_HC : Ui.lerpColor(HoloStyle.GLASS_TOP, accent, 0.05F);
        int bottom = hc ? HoloStyle.GLASS_HC : HoloStyle.GLASS_BOTTOM;
        spanGradient(panel.spans, 0F, h, Ui.alpha(top, (hc ? 0.97F : 0.84F) * o), Ui.alpha(bottom, (hc ? 0.97F : 0.93F) * o));
        if (!hc) {
            // luz do foco: sobe do pe da placa na cor da secao
            spanGradient(panel.spans, h * 0.55F, h, Ui.alpha(accent, 0F), Ui.alpha(accent, 0.13F * o));
            // sombra fria no alto (profundidade: a placa parece mais funda que a borda)
            spanGradient(panel.innerSpans, 0F, Math.min(40F, h * 0.3F), Ui.alpha(0xFF000000, 0.22F * o), 0x00000000);
            // interlace da projecao (linhas escuras a cada 3 px, so dentro da forma)
            managed(() -> {
                for (float[] s : panel.innerSpans) {
                    for (float y = (float) Math.ceil(s[0] / 3F) * 3F; y < s[1]; y += 3F) fill(s[2], y, s[3] - s[2], 1, 0x0D000000);
                }
            });
            if (theme != null) {
                float size = h * theme.size();
                float spin = HoloConfig.motion() > 0F ? time * theme.spin() * HoloConfig.motion() : 0F;
                sprite(theme.sigil(), w * theme.sx(), h * theme.sy(), size, spin, Ui.alpha(sigilColor, 0.11F), true);
                // anel de runas girando ao contrario em volta do sigilo (projecao em camadas)
                sprite(HoloStyle.RUNE_RING, w * theme.sx(), h * theme.sy(), size * 1.28F, -spin * 0.6F, Ui.alpha(sigilColor, 0.05F), true);
            }
        }
        // bordas: ferro por fora, cor da secao por dentro (so arestas longas), cortes acesos
        polyline(panel.shape, Ui.alpha(hc ? accent : HoloStyle.IRON, 0.95F), 0F);
        polyline(panel.inner, Ui.alpha(accent, hc ? 0.7F : 0.26F), 24F);
        if (!hc) bladeEdges(panel.inner, Ui.alpha(Ui.lerpColor(accent, HoloStyle.ICE, 0.25F), 0.85F));
        alpha = saved;
    }

    /**
     * Brilho que percorre o filete interno (microanimacao continua): um ponto de luz segue o perimetro da silhueta,
     * como energia correndo num circuito gravado.
     */
    void scan(float w, float h, float t, int accent) {
        if (hc || t < 0F || t > 1F || panel.inner == null) return;
        float saved = alpha;
        alpha = 1F;
        float[] poly = panel.inner;
        float per = com.respectcraft.ui.HoloSilhouette.perimeter(poly);
        float at = per * t, fade = Mth.sin(t * Mth.PI);
        int n = poly.length / 2;
        for (int i = 0; i < n && at >= 0F; i++) {
            int j = (i + 1) % n;
            float ax = poly[2 * i], ay = poly[2 * i + 1], bx = poly[2 * j], by = poly[2 * j + 1];
            float len = (float) Math.hypot(bx - ax, by - ay);
            if (at <= len && len > 0F) {
                float k = at / len;
                float x = Math.min(ax + (bx - ax) * k, w - 1F), y = Math.min(ay + (by - ay) * k, h - 1F);
                fill(x - 1F, y - 1F, 2F, 2F, Ui.alpha(HoloStyle.ICE, 0.8F * fade));
                glow(x, y, 10F, Ui.alpha(accent, 0.55F * fade));
                break;
            }
            at -= len;
        }
        alpha = saved;
    }

    /**
     * Divisoria de inscricao: traco longo que some a esquerda, losango vazado deslocado para a direita (assimetrico)
     * e um fio curto depois dele, com tres runas apagadas no fim.
     */
    void divider(float x, float y, float w, int accent) {
        float knot = x + w * 0.68F;
        managed(() -> {
            int steps = 6;
            for (int i = 0; i < steps; i++) {
                float a = 0.05F + 0.30F * (i + 1) / steps;
                fill(x + (knot - 5F - x) * i / steps, y, (knot - 5F - x) / steps + 1, 1, Ui.alpha(accent, a));
            }
            fill(knot + 5F, y, w * 0.14F, 1, Ui.alpha(accent, 0.3F));
            fill(x + w * 0.2F, y + 2, w * 0.3F, 1, Ui.alpha(accent, 0.08F));
        });
        if (w < 40F) return;
        diamondOutline(knot, y, 3, Ui.alpha(accent, 0.85F));
        diamond(knot, y, 0, Ui.alpha(HoloStyle.ICE, 0.8F));
        runes(knot + 8F + w * 0.14F, y - 4F, x + w - (knot + 8F + w * 0.14F), 11, Ui.alpha(accent, 0.25F));
    }

    /**
     * Cartao com silhueta (Etapa 4.15.1): a forma {@code kind} em (x, y, w, h) com enchimento em gradiente, filete e
     * cortes acesos. Cada secao usa a forma dela nos proprios cartoes (a moldura nao se repete igual em tudo).
     * Devolve as faixas (para grades/recortes dentro do cartao).
     */
    List<float[]> card(HoloSilhouette.Kind kind, float x, float y, float w, float h, int fillTop, int fillBottom, int edge, int blades) {
        float[] poly = HoloSilhouette.polygon(kind, w, h, 0F);
        for (int i = 0; i < poly.length; i += 2) {
            poly[i] = Math.min(poly[i], w - 1F) + x;
            poly[i + 1] = Math.min(poly[i + 1], h - 1F) + y;
        }
        List<float[]> sp = HoloSilhouette.spans(HoloSilhouette.polygon(kind, w, h, 0F), h);
        List<float[]> moved = new java.util.ArrayList<>(sp.size());
        for (float[] s : sp) moved.add(new float[]{s[0] + y, s[1] + y, s[2] + x, s[3] + x});
        spanGradient(moved, y, y + h, fillTop, fillBottom);
        managed(() -> {
            int n = poly.length / 2;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ax = poly[2 * i], ay = poly[2 * i + 1], bx = poly[2 * j], by = poly[2 * j + 1];
                boolean diag = Math.abs(bx - ax) >= 2F && Math.abs(by - ay) >= 2F;
                line(ax, ay, bx, by, diag && (blades >>> 24) != 0 ? blades : edge);
            }
        });
        return moved;
    }

    /** Grade gravada dentro das faixas de um cartao (linhas a cada {@code step} a partir de ox/oy). */
    void gridIn(List<float[]> spans, float ox, float oy, float step, int argb) {
        managed(() -> {
            for (float[] s : spans) {
                for (float gx = ox + (float) Math.ceil((s[2] + 1F - ox) / step) * step; gx < s[3] - 1F; gx += step) fill(gx, s[0], 1, s[1] - s[0], argb);
                for (float gy = oy + (float) Math.ceil((s[0] - oy) / step) * step; gy < s[1]; gy += step) fill(s[2] + 1F, gy, s[3] - s[2] - 2F, 1, argb);
            }
        });
    }

    /**
     * Aba do titulo (Etapa 4.15.1): faixa da cor da secao atras do titulo que termina numa diagonal e abre para a
     * placa (o titulo parece uma aba encaixada, nao um texto solto num retangulo).
     */
    void titleTab(float tabEnd, float height, int accent) {
        if (hc || panel.innerSpans == null) return;
        float slope = 0.8F;
        managed(() -> {
            for (float[] s : panel.innerSpans) {
                for (float y = s[0]; y < Math.min(s[1], height); y++) {
                    float end = Math.min(s[3], tabEnd + (height - y) * slope);
                    if (end <= s[2]) continue;
                    float k = y / height;
                    fill(s[2], y, end - s[2], 1, Ui.alpha(accent, 0.16F - 0.10F * k));
                    fill(end - 1F, y, 1, 1, Ui.alpha(accent, 0.75F));
                }
            }
        });
    }

    // ---------------------------------------------------------------- formas pequenas (Etapa 4.15.1)

    /**
     * Losango cheio de semi-eixos {@code rx}/{@code ry} (encaixes das acoes, gemas, medalhas): faixas por linha,
     * borda opcional.
     */
    void rhombus(float cx, float cy, float rx, float ry, int fillArgb, int edgeArgb) {
        int rows = Math.max(1, Math.round(ry * 2));
        managed(() -> {
            for (int i = 0; i < rows; i++) {
                float yc = cy - ry + i + 0.5F;
                float half = rx * (1F - Math.abs(yc - cy) / ry);
                if (half < 0.5F) continue;
                if ((fillArgb >>> 24) != 0) fill(cx - half, cy - ry + i, half * 2F, 1, fillArgb);
                if ((edgeArgb >>> 24) != 0) {
                    fill(cx - half, cy - ry + i, 1, 1, edgeArgb);
                    fill(cx + half - 1F, cy - ry + i, 1, 1, edgeArgb);
                }
            }
        });
    }

    /**
     * Lamina (paralelogramo inclinado para a direita): base dos botoes e das barras. {@code slant} = quanto o alto
     * avanca em relacao ao pe. Gradiente do alto para o pe; borda opcional.
     */
    void blade(float x, float y, float w, float h, float slant, int topArgb, int bottomArgb, int edgeArgb) {
        int rows = Math.max(1, Math.round(h));
        managed(() -> {
            for (int i = 0; i < rows; i++) {
                float k = (i + 0.5F) / rows;
                float off = slant * (1F - k);
                int col = Ui.lerpColor(topArgb, bottomArgb, k);
                if ((col >>> 24) != 0) fill(x + off, y + i, w - slant, 1, col);
                if ((edgeArgb >>> 24) != 0) {
                    fill(x + off, y + i, 1, 1, edgeArgb);
                    fill(x + off + w - slant - 1F, y + i, 1, 1, edgeArgb);
                }
            }
            if ((edgeArgb >>> 24) != 0) {
                fill(x + slant, y, w - slant, 1, edgeArgb);
                fill(x, y + h - 1, w - slant, 1, edgeArgb);
            }
        });
    }

    /** Etiqueta de gema: retangulo com pontas laterais (hexagono achatado). */
    void gemTag(float x, float y, float w, float h, int fillArgb, int edgeArgb) {
        int rows = Math.max(1, Math.round(h));
        float pt = Math.min(4F, h / 2F);
        managed(() -> {
            for (int i = 0; i < rows; i++) {
                float yc = i + 0.5F;
                float in = pt * Math.abs(yc - h / 2F) / (h / 2F);
                if ((fillArgb >>> 24) != 0) fill(x + in, y + i, w - 2 * in, 1, fillArgb);
                if ((edgeArgb >>> 24) != 0) {
                    fill(x + in, y + i, 1, 1, edgeArgb);
                    fill(x + w - in - 1, y + i, 1, 1, edgeArgb);
                }
            }
            if ((edgeArgb >>> 24) != 0) {
                fill(x + pt, y, w - 2 * pt, 1, edgeArgb);
                fill(x + pt, y + h - 1, w - 2 * pt, 1, edgeArgb);
            }
        });
    }

    /**
     * Medalhao (cabecalhos e janelas): disco escuro, anel de runas girando na cor do acento e um texto curto no
     * meio (numeral romano). Pode sair da silhueta (mistura normal).
     */
    void medallion(float cx, float cy, float size, int accent, String mark) {
        sprite(HoloStyle.ORB, cx, cy, size * 0.86F, 0F, Ui.alpha(hc ? HoloStyle.GLASS_HC : HoloStyle.WELL, 0.96F), false);
        float spin = HoloConfig.motion() > 0F ? time * 9F * HoloConfig.motion() : 0F;
        sprite(HoloStyle.RUNE_RING, cx, cy, size, spin, Ui.alpha(accent, hc ? 1F : 0.9F), false);
        if (!hc) sprite(HoloStyle.ORB, cx, cy, size * 1.5F, 0F, Ui.alpha(accent, 0.10F), true);
        if (mark != null && !mark.isEmpty()) {
            float mw = measure(Type.MONO, mark, 0.9F);
            type(Type.MONO, mark, cx - mw / 2F + 0.5F, cy - capHeight(Type.MONO, 0.9F) / 2F, 0.9F, Ui.lerpColor(accent, HoloStyle.ICE, 0.35F));
        }
    }

    // ---------------------------------------------------------------- texto

    void text(String s, float x, float y, int argb, boolean shadow) {
        if (s == null || s.isEmpty() || alpha < 0.03F) return;
        g.drawString(font, s, x, y, c(argb), shadow);
    }

    void text(Component s, float x, float y, int argb, boolean shadow) {
        text(s.getString(), x, y, argb, shadow);
    }

    void text(FormattedCharSequence s, float x, float y, int argb, boolean shadow) {
        if (alpha < 0.03F) return;
        g.drawString(font, s, x, y, c(argb), shadow);
    }

    void textRight(String s, float right, float y, int argb, boolean shadow) {
        text(s, right - font.width(s), y, argb, shadow);
    }

    void textCentered(String s, float cx, float y, int argb, boolean shadow) {
        text(s, cx - font.width(s) / 2F, y, argb, shadow);
    }

    /** Texto quebrado em {@code w}; desenha ate {@code maxLines} e devolve a altura usada. */
    int wrap(Component s, float x, float y, float w, int maxLines, int argb) {
        List<FormattedCharSequence> lines = font.split(s, Math.max(10, (int) w));
        int n = Math.min(maxLines, lines.size());
        for (int i = 0; i < n; i++) {
            if (i == n - 1 && n < lines.size()) {
                // ultima linha visivel com reticencias (a dica mostra o texto inteiro)
                StringBuilder rest = new StringBuilder();
                for (int j = i; j < lines.size(); j++) rest.append(toPlain(lines.get(j))).append(' ');
                text(Ui.fit(font, rest.toString().strip(), (int) w), x, y + i * 10, argb, false);
            } else {
                text(lines.get(i), x, y + i * 10, argb, false);
            }
        }
        return n * 10;
    }

    int lineCount(Component s, float w) { return font.split(s, Math.max(10, (int) w)).size(); }

    private static String toPlain(FormattedCharSequence seq) {
        StringBuilder sb = new StringBuilder();
        seq.accept((index, style, codePoint) -> {
            sb.appendCodePoint(codePoint);
            return true;
        });
        return sb.toString();
    }

    /**
     * Altura das maiusculas em unidades de GUI, medida no cliente real (GUI 2): o {@code UiApi.text} desenha com o
     * y na linha de base; LABEL/MONO ~6 e DISPLAY ~11 na escala 1.
     */
    static float capHeight(Type type, float size) { return (type == Type.DISPLAY ? 11F : 6F) * size; }

    /** Texto nas fontes do Rimulib com {@code y} no topo das maiusculas; {@code size} = escala. Devolve a largura. */
    float type(Type type, String s, float x, float y, float size, int argb) {
        if (s == null || s.isEmpty()) return 0F;
        if (rimulibText) {
            try {
                if (alpha < 0.03F) return UiApi.measure(g, type.font, s, size);
                return UiApi.text(g, type.font, s, x, y + capHeight(type, size), 0F, size, c(argb));
            } catch (RuntimeException | LinkageError e) {
                rimulibText = false;
                RespectCraft.LOGGER.warn("Rimulib UiApi text failed; holographic menu falls back to the vanilla font", e);
            }
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0F);
        float k = capHeight(type, size) / 7F;
        g.pose().scale(k, k, 1F);
        if (alpha >= 0.03F) g.drawString(font, s, 0, 0, c(argb), type == Type.DISPLAY);
        g.pose().popPose();
        return font.width(s) * k;
    }

    float measure(Type type, String s, float size) {
        if (s == null || s.isEmpty()) return 0F;
        if (rimulibText) {
            try {
                return UiApi.measure(g, type.font, s, size);
            } catch (RuntimeException | LinkageError e) {
                rimulibText = false;
            }
        }
        return font.width(s) * capHeight(type, size) / 7F;
    }

    /** Tamanho que faz {@code s} caber em {@code maxW} (no maximo {@code size}, no minimo {@code min}). */
    float fitSize(Type type, String s, float size, float min, float maxW) {
        float w = measure(type, s, size);
        if (w <= maxW || w <= 0) return size;
        return Math.max(min, size * maxW / w);
    }

    /** Etiqueta pequena em maiusculas (titulos de bloco). */
    float caption(String s, float x, float y, int argb) {
        return type(Type.LABEL, s.toUpperCase(java.util.Locale.ROOT), x, y, 1F, argb);
    }

    /**
     * Selo de gema (Etapa 4.15.1): etiqueta com pontas laterais na cor do contexto (raridade, estado), com um brilho
     * fino no alto; texto escuro/claro conforme o fundo. Devolve a largura.
     */
    float pill(String s, float x, float y, int bg) {
        float w = font.width(s) + 10;
        int face = Ui.lerpColor(bg, 0xFF000000, 0.15F);
        gemTag(x, y, w, 11, Ui.alpha(face, 0.95F), Ui.alpha(Ui.lerpColor(bg, 0xFFFFFFFF, 0.4F), 0.95F));
        fill(x + 4, y + 1, w - 8, 1, Ui.alpha(0xFFFFFFFF, 0.22F));
        text(s, x + 5, y + 2, Ui.readableOn(face), false);
        return w;
    }

    float pillRight(String s, float right, float y, int bg) {
        float w = font.width(s) + 10;
        return pill(s, right - w, y, bg);
    }

    /**
     * Barra de cristal (Etapa 4.15.1): lamina inclinada num poço escuro, enchimento em cristal (claro no alto, fundo
     * embaixo) com cortes inclinados entre os segmentos, faisca na ponta e marcos de losango nas extremidades.
     * {@code critical} pulsa em granada.
     */
    void bar(float x, float y, float w, float h, float value, int color, int segments, boolean critical) {
        value = HoloAnim.clamp01(value);
        float slant = Math.min(3F, h * 0.75F);
        int col = critical ? Ui.lerpColor(color, HoloStyle.RED, 0.5F + 0.5F * Mth.sin(time * 9F)) : color;
        blade(x, y, w, h, slant, Ui.alpha(HoloStyle.WELL, 0.9F), Ui.alpha(HoloStyle.WELL, 0.9F), 0);
        blade(x - 1, y - 1, w + 2, h + 2, slant, 0, 0, Ui.alpha(Ui.lerpColor(HoloStyle.IRON, col, 0.25F), 0.9F));
        float fillW = (w - slant) * value;
        if (fillW > 0.5F) {
            blade(x, y, fillW + slant, h, slant, Ui.alpha(Ui.lerpColor(col, 0xFFFFFFFF, 0.28F), 0.95F),
                    Ui.alpha(Ui.lerpColor(col, 0xFF000000, 0.4F), 0.95F), 0);
        }
        if (segments > 1) {
            float step = (w - slant) / segments;
            managed(() -> {
                for (int i = 1; i < segments; i++) {
                    float sx = x + i * step;
                    for (int r = 0; r < Math.round(h); r++) fill(sx + slant * (1F - (r + 0.5F) / h), y + r, 1, 1, Ui.alpha(HoloStyle.WELL, 0.8F));
                }
            });
        }
        diamond(x - 3F, y + h / 2F, h >= 4F ? 1 : 0, Ui.alpha(HoloStyle.AGED_GOLD, 0.7F));
        diamond(x + w + 2F, y + h / 2F, h >= 4F ? 1 : 0, Ui.alpha(HoloStyle.AGED_GOLD, 0.7F));
        if (fillW > 1F) {
            float tx = x + fillW + slant * 0.5F;
            fill(tx, y - 1, 1, h + 2, Ui.alpha(Ui.lerpColor(col, 0xFFFFFFFF, 0.7F), 0.95F));
            glow(tx, y + h / 2F, h + 4, Ui.alpha(col, 0.55F));
        }
    }

    // ---------------------------------------------------------------- interacao

    /** Origem do conteudo rolavel dentro do painel e faixa vertical visivel (para hover e regioes). */
    private float ox, oy, clipTop = -1e9F, clipBottom = 1e9F;

    void origin(float ox, float oy, float clipTop, float clipBottom) {
        this.ox = ox;
        this.oy = oy;
        this.clipTop = clipTop;
        this.clipBottom = clipBottom;
    }

    void resetOrigin() { origin(0F, 0F, -1e9F, 1e9F); }

    /** Converte uma coordenada do conteudo atual para o espaco local do painel. */
    float panelX(float x) { return x + ox; }
    float panelY(float y) { return y + oy; }

    boolean over(float x, float y, float w, float h) {
        if (!panel.hot) return false;
        float px = panel.cursorX - ox, py = panel.cursorY - oy;
        return panel.cursorY >= clipTop && panel.cursorY < clipBottom && px >= x && py >= y && px < x + w && py < y + h;
    }

    HoloZone zone(float x, float y, float w, float h) {
        float top = Math.max(y + oy, clipTop), bottom = Math.min(y + oy + h, clipBottom);
        return panel.addZone(x + ox, top, w, Math.max(0F, bottom - top));
    }

    /** 0..1 suavizado por chave (hover animado sem estado nos widgets). */
    float hoverAnim(String key, boolean on) {
        float[] v = hover.computeIfAbsent(key, k -> new float[1]);
        if (HoloConfig.reducedMotion()) v[0] = on ? 1F : 0F;
        else v[0] = HoloAnim.approach(v[0], on ? 1F : 0F, on ? 18F : 10F, dt);
        return v[0];
    }

    /** Pede a dica para este quadro (so vale se este painel estiver sob o cursor). */
    void tooltip(List<Component> lines) {
        if (panel.hot) menu.setHoloTooltip(lines);
    }

    /**
     * Botao de lamina (Etapa 4.15.1): paralelogramo inclinado; o hover acende a borda e desliza o rotulo; o
     * selecionado ganha o enchimento da cor, uma faixa viva na aresta inclinada e uma marca de runa a direita.
     * Registra o clique no quadro. Devolve true se o cursor estiver em cima.
     */
    boolean button(String key, String label, float x, float y, float w, float h, ResourceLocation icon, int accent,
                   boolean enabled, boolean selected, String badge, Runnable action) {
        HoloZone z = zone(x, y, w, h);
        z.enabled = enabled;
        z.click = enabled ? action : null;
        boolean hot = enabled && over(x, y, w, h);
        float k = hoverAnim(key, hot);
        float s = hoverAnim(key + "#sel", selected);
        float slant = Math.min(5F, h * 0.32F);
        float hi = Math.max(k, s);
        int faceTop = Ui.lerpColor(HoloStyle.GLASS_TOP, accent, 0.10F + 0.14F * k + 0.30F * s);
        int faceBottom = Ui.lerpColor(HoloStyle.WELL, accent, 0.04F + 0.06F * k + 0.16F * s);
        int edge = Ui.lerpColor(HoloStyle.IRON, accent, enabled ? 0.3F + 0.7F * hi : 0F);
        float a = enabled ? 0.88F : 0.45F;
        blade(x, y, w, h, slant, Ui.alpha(faceTop, a), Ui.alpha(faceBottom, a), Ui.alpha(edge, enabled ? 0.95F : 0.5F));
        if (s > 0.01F || k > 0.01F) {
            // aresta inclinada da esquerda acesa
            float lit = Math.max(s, 0.6F * k);
            managed(() -> {
                for (int r = 0; r < Math.round(h); r++) fill(x + slant * (1F - (r + 0.5F) / h), y + r, 2, 1, Ui.alpha(accent, lit));
            });
            if (s > 0.01F) {
                rhombus(x + w - slant * 0.5F - 5F, y + h / 2F, 2F, 3F, Ui.alpha(Ui.lerpColor(accent, HoloStyle.ICE, 0.4F), s), 0);
                glow(x + slant, y + h / 2F, h, Ui.alpha(accent, 0.35F * s));
            }
        }
        float slide = 2F * k;
        float cx = x + slant + 4 + slide;
        if (icon != null) {
            float size = Math.min(12, h - 4);
            icon(icon, cx, y + (h - size) / 2F, size, enabled ? 1F : 0.4F);
            cx += size + 4;
        }
        int textColor = !enabled ? dim() : selected ? HoloStyle.ICE : Ui.lerpColor(muted(), text(), Math.max(k, 0.25F));
        float badgeW = badge == null || badge.isEmpty() ? 0 : font.width(badge) + 10;
        float right = x + w - (selected ? 10F : 4F);
        String shown = Ui.fit(font, label, (int) (right - cx - badgeW));
        if (icon == null && badgeW == 0) text(shown, x + slant / 2F + (w - slant - font.width(shown)) / 2F + slide, y + (h - 8) / 2F, textColor, false);
        else text(shown, cx, y + (h - 8) / 2F, textColor, false);
        if (badgeW > 0) pillRight(badge, right, y + (h - 11) / 2F, accent);
        // rotulo cortado ("Comb..."): a dica mostra o texto inteiro
        if (hot && !shown.equals(label)) tooltip(List.of(Component.literal(label)));
        return hot;
    }
}
