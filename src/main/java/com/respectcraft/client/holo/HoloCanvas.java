package com.respectcraft.client.holo;

import com.respectcraft.RespectCraft;
import com.respectcraft.client.ui.Ui;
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
        g.drawManaged(() -> {
            fill(x, y, w, 1, argb);
            fill(x, y + h - 1, w, 1, argb);
            fill(x, y + 1, 1, h - 2, argb);
            fill(x + w - 1, y + 1, 1, h - 2, argb);
        });
    }

    /**
     * Cantoneiras arcanas nos quatro cantos: L de metal com um segundo filete mais curto por dentro e um losango no
     * vertice interno (assinatura visual do menu desde a Etapa 4.15).
     */
    void brackets(float x, float y, float w, float h, float len, int argb) {
        float inner = Math.max(2F, len * 0.55F);
        int soft = Ui.alpha(argb, ((argb >>> 24) / 255F) * 0.45F);
        g.drawManaged(() -> {
            corner(x, y, len, 1, 1, argb);
            corner(x + w - 1, y, len, -1, 1, argb);
            corner(x, y + h - 1, len, 1, -1, argb);
            corner(x + w - 1, y + h - 1, len, -1, -1, argb);
            corner(x + 2, y + 2, inner, 1, 1, soft);
            corner(x + w - 3, y + 2, inner, -1, 1, soft);
            corner(x + 2, y + h - 3, inner, 1, -1, soft);
            corner(x + w - 3, y + h - 3, inner, -1, -1, soft);
        });
        if (len >= 6F && w > 16F && h > 16F) {
            diamond(x + 4F, y + 4F, 1, argb);
            diamond(x + w - 5F, y + 4F, 1, argb);
            diamond(x + 4F, y + h - 5F, 1, argb);
            diamond(x + w - 5F, y + h - 5F, 1, argb);
        }
    }

    /** L com vertice em (x, y); {@code dx}/{@code dy} = para onde os bracos vao (+1 ou -1). */
    private void corner(float x, float y, float len, int dx, int dy, int argb) {
        fill(dx > 0 ? x : x - len + 1, y, len, 1, argb);
        fill(x, dy > 0 ? y + 1 : y - len + 1, 1, len - 1, argb);
    }

    /** Losango de pixels centrado em (cx, cy) com "raio" {@code r} (0 = um ponto). */
    void diamond(float cx, float cy, int r, int argb) {
        int x0 = Mth.floor(cx), y0 = Mth.floor(cy);
        g.drawManaged(() -> {
            for (int i = -r; i <= r; i++) {
                int half = r - Math.abs(i);
                fill(x0 - half, y0 + i, 2 * half + 1, 1, argb);
            }
        });
    }

    /** Losango vazado (so o contorno), para encaixes e marcadores. */
    void diamondOutline(float cx, float cy, int r, int argb) {
        int x0 = Mth.floor(cx), y0 = Mth.floor(cy);
        g.drawManaged(() -> {
            for (int i = -r; i <= r; i++) {
                int half = r - Math.abs(i);
                fill(x0 - half, y0 + i, 1, 1, argb);
                if (half > 0) fill(x0 + half, y0 + i, 1, 1, argb);
            }
        });
    }

    /** Placa com os cantos cortados (chanfro): fundo e filete. {@code fillArgb} ou {@code borderArgb} 0 = nao desenha. */
    void plate(float x, float y, float w, float h, float cut, int fillArgb, int borderArgb) {
        float k = Math.max(0F, Math.min(cut, Math.min(w, h) / 3F));
        g.drawManaged(() -> {
            if ((fillArgb >>> 24) != 0) {
                fill(x + k, y, w - 2 * k, h, fillArgb);
                fill(x, y + k, k, h - 2 * k, fillArgb);
                fill(x + w - k, y + k, k, h - 2 * k, fillArgb);
            }
            if ((borderArgb >>> 24) != 0) {
                fill(x + k, y, w - 2 * k, 1, borderArgb);
                fill(x + k, y + h - 1, w - 2 * k, 1, borderArgb);
                fill(x, y + k, 1, h - 2 * k, borderArgb);
                fill(x + w - 1, y + k, 1, h - 2 * k, borderArgb);
                // diagonal dos cantos cortados
                for (int i = 1; i < k; i++) {
                    fill(x + k - i, y + i, 1, 1, borderArgb);
                    fill(x + w - k + i - 1, y + i, 1, 1, borderArgb);
                    fill(x + k - i, y + h - 1 - i, 1, 1, borderArgb);
                    fill(x + w - k + i - 1, y + h - 1 - i, 1, 1, borderArgb);
                }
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

    /** Largura de {@code n} runas (para centralizar uma faixa). */
    int runeWidth(int seed, int n) { return font.width(HoloStyle.runes(HoloStyle.runeSlice(seed, n))); }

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
     * Fundo da placa inteira (Etapa 4.15): grafite translucido com luz quente no topo e sombra embaixo, moldura de
     * ferro com chanfro, filete interno de ouro envelhecido, cantoneiras arcanas e o losango-chave no alto. So
     * retangulos e o brilho ja usado pelo menu (nada de textura ou passada nova).
     */
    void glass(float w, float h, int accent) {
        float o = hc ? 1F : opacity;
        int top = hc ? HoloStyle.GLASS_HC : HoloStyle.GLASS_TOP;
        int bottom = hc ? HoloStyle.GLASS_HC : HoloStyle.GLASS_BOTTOM;
        float saved = alpha;
        alpha = 1F;
        float cut = 3F;
        // corpo com cantos cortados (o gradiente vai no miolo; as tiras laterais usam a cor media)
        int midCol = Ui.lerpColor(top, bottom, 0.5F);
        gradient(cut, 0, w - 2 * cut, h, Ui.alpha(top, (hc ? 0.97F : 0.86F) * o), Ui.alpha(bottom, (hc ? 0.97F : 0.92F) * o));
        fill(0, cut, cut, h - 2 * cut, Ui.alpha(midCol, (hc ? 0.97F : 0.89F) * o));
        fill(w - cut, cut, cut, h - 2 * cut, Ui.alpha(midCol, (hc ? 0.97F : 0.89F) * o));
        float inset = HoloStyle.INNER_INSET;
        if (!hc) {
            // luz quente no alto e sombra no pe (volume de metal escovado, sem linhas de varredura)
            gradient(inset, inset, w - 2 * inset, Math.min(30, h / 3F), Ui.alpha(accent, 0.11F * o), Ui.alpha(accent, 0F));
            gradient(inset, h - Math.min(22, h / 4F), w - 2 * inset, Math.min(22, h / 4F) - inset, 0x00000000, Ui.alpha(0xFF000000, 0.28F * o));
            // gravacao: losangos minusculos espalhados (como metal cinzelado), bem apagados
            g.drawManaged(() -> {
                for (float yy = 14; yy < h - 10; yy += 18) {
                    float off = ((int) (yy / 18) % 2) * 9F;
                    for (float xx = 12 + off; xx < w - 10; xx += 18) fill(xx, yy, 1, 1, 0x0EFFF2D0);
                }
            });
        }
        // moldura de ferro (chanfrada) com brilho de bisel no topo
        plate(0, 0, w, h, cut, 0, Ui.alpha(hc ? accent : HoloStyle.IRON, hc ? 0.9F : 0.95F));
        fill(cut, 1, w - 2 * cut, 1, Ui.alpha(0xFFFFF1D0, hc ? 0F : 0.07F));
        // filete interno de ouro
        frame(inset, inset, w - 2 * inset, h - 2 * inset, Ui.alpha(accent, hc ? 0.75F : 0.30F));
        brackets(1, 1, w - 2, h - 2, Math.min(12, Math.min(w, h) / 4), Ui.alpha(accent, 0.95F));
        // losango-chave no centro do alto e do pe
        if (w > 60F) {
            float cx = w / 2F;
            fill(cx - w * 0.12F, inset, w * 0.24F, 1, Ui.alpha(accent, 0.55F));
            diamond(cx, inset, 2, Ui.alpha(accent, 1F));
            diamond(cx, inset, 0, Ui.alpha(HoloStyle.WELL, 1F));
            if (h > 60F) diamond(cx, h - inset - 1, 1, Ui.alpha(accent, 0.7F));
        }
        alpha = saved;
    }

    /**
     * Brilho arcano que percorre o filete interno (topo da esquerda para a direita, pe ao contrario): a
     * microanimacao continua das placas. Substitui a faixa de varredura (visual de software) da Etapa 4.8.1.
     */
    void scan(float w, float h, float t, int accent) {
        if (hc || t < 0F || t > 1F) return;
        float saved = alpha;
        alpha = 1F;
        float inset = HoloStyle.INNER_INSET;
        float span = w - 2 * inset - 24F;
        float fade = Mth.sin(t * Mth.PI);
        float topX = inset + span * t, botX = inset + span * (1F - t);
        fill(topX + 6F, inset, 12F, 1, Ui.alpha(HoloStyle.BRIGHT_GOLD, 0.75F * fade));
        fill(botX + 6F, h - inset - 1, 12F, 1, Ui.alpha(accent, 0.45F * fade));
        glow(topX + 12F, inset, 9F, Ui.alpha(HoloStyle.ARCANE, 0.35F * fade));
        alpha = saved;
    }

    void hline(float x, float y, float w, int argb) { fill(x, y, w, 1, argb); }

    /** Divisoria ornamental: filete que some nas pontas, losango no centro e dois pontos de rebite. */
    void divider(float x, float y, float w, int accent) {
        fill(x, y, w * 0.12F, 1, Ui.alpha(accent, 0.10F));
        fill(x + w * 0.88F, y, w * 0.12F, 1, Ui.alpha(accent, 0.10F));
        fill(x + w * 0.12F, y, w * 0.76F, 1, Ui.alpha(accent, 0.34F));
        if (w < 40F) return;
        float cx = x + w / 2F;
        diamond(cx, y, 2, Ui.alpha(accent, 0.85F));
        diamond(cx, y, 0, Ui.alpha(HoloStyle.WELL, 0.9F));
        diamond(x + w * 0.12F, y, 0, Ui.alpha(accent, 0.6F));
        diamond(x + w * 0.88F, y, 0, Ui.alpha(accent, 0.6F));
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
     * Selo (antes "pilula"): placa chanfrada com fundo na cor do contexto e filete claro do mesmo tom; texto
     * escuro/claro conforme o fundo (legivel em qualquer raridade). Devolve a largura.
     */
    float pill(String s, float x, float y, int bg) {
        float w = font.width(s) + 8;
        int face = Ui.lerpColor(bg, 0xFF000000, 0.12F);
        plate(x, y, w, 11, HoloStyle.CHAMFER, Ui.alpha(face, 0.94F), Ui.alpha(Ui.lerpColor(bg, 0xFFFFFFFF, 0.35F), 0.95F));
        fill(x + 2, y + 11, w - 4, 1, Ui.alpha(0xFF000000, 0.4F));
        text(s, x + 4, y + 2, Ui.readableOn(face), false);
        return w;
    }

    float pillRight(String s, float right, float y, int bg) {
        float w = font.width(s) + 8;
        return pill(s, right - w, y, bg);
    }

    /** Barra segmentada (0..1) com brilho na ponta; {@code critical} pisca em vermelho. */
    void bar(float x, float y, float w, float h, float value, int color, int segments, boolean critical) {
        value = HoloAnim.clamp01(value);
        // poço escuro com moldura de ferro e cabecas de metal nas pontas
        fill(x, y, w, h, Ui.alpha(HoloStyle.WELL, 0.85F));
        frame(x - 1, y - 1, w + 2, h + 2, Ui.alpha(HoloStyle.IRON, 0.9F));
        fill(x - 1, y - 1, w + 2, 1, Ui.alpha(color, 0.18F));
        float fillW = w * value;
        int col = critical ? Ui.lerpColor(color, HoloStyle.RED, 0.5F + 0.5F * Mth.sin(time * 9F)) : color;
        if (fillW > 0) {
            // metal liquido: claro em cima, profundo embaixo
            gradient(x, y, fillW, h, Ui.alpha(Ui.lerpColor(col, 0xFFFFFFFF, 0.18F), 0.92F), Ui.alpha(Ui.lerpColor(col, 0xFF000000, 0.35F), 0.92F));
            fill(x, y, fillW, 1, Ui.alpha(Ui.lerpColor(col, 0xFFFFFFFF, 0.55F), 0.9F));
        }
        if (segments > 1) {
            float step = w / segments;
            g.drawManaged(() -> {
                for (int i = 1; i < segments; i++) fill(x + i * step, y, 1, h, Ui.alpha(HoloStyle.WELL, 0.75F));
            });
        }
        if (h >= 3F) {
            fill(x - 2, y - 1, 1, h + 2, Ui.alpha(HoloStyle.AGED_GOLD, 0.55F));
            fill(x + w + 1, y - 1, 1, h + 2, Ui.alpha(HoloStyle.AGED_GOLD, 0.55F));
        }
        if (fillW > 1) {
            // gema na ponta do enchimento
            if (h >= 3F) diamond(x + fillW, y + h / 2F, Math.min(3, (int) (h / 2F) + 1), Ui.lerpColor(col, 0xFFFFFFFF, 0.5F));
            glow(x + fillW, y + h / 2F, h + 3, Ui.alpha(col, 0.5F));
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
     * Botao holografico: fundo de vidro, barra de acento, deslize no hover, icone e selo. Registra o clique no
     * quadro. Devolve true se o cursor estiver em cima.
     */
    boolean button(String key, String label, float x, float y, float w, float h, ResourceLocation icon, int accent,
                   boolean enabled, boolean selected, String badge, Runnable action) {
        HoloZone z = zone(x, y, w, h);
        z.enabled = enabled;
        z.click = enabled ? action : null;
        boolean hot = enabled && over(x, y, w, h);
        float k = hoverAnim(key, hot);
        float s = hoverAnim(key + "#sel", selected);
        // placa chanfrada: fundo grafite tingido pelo acento, filete de ferro que esquenta para o acento no hover
        int face = Ui.lerpColor(HoloStyle.WELL, accent, selected ? 0.20F + 0.08F * k : 0.06F + 0.12F * k);
        int edge = Ui.lerpColor(HoloStyle.IRON, accent, enabled ? 0.25F + 0.65F * Math.max(k, s) : 0F);
        plate(x, y, w, h, HoloStyle.CHAMFER, Ui.alpha(face, enabled ? 0.82F : 0.45F), Ui.alpha(edge, enabled ? 0.95F : 0.5F));
        if (enabled) fill(x + 2, y + 1, w - 4, 1, Ui.alpha(0xFFFFF1D0, 0.05F + 0.08F * k));
        if (s > 0.01F) {
            // marcador de selecao: losango aceso na borda esquerda e luz baixa
            diamond(x + 1F, y + h / 2F, 2, Ui.alpha(accent, s));
            fill(x + 3, y + h - 2, w - 6, 1, Ui.alpha(accent, 0.6F * s));
            glow(x + 1, y + h / 2F, h * 0.9F, Ui.alpha(accent, 0.4F * s));
        }
        float slide = 2F * k;
        float cx = x + 6 + slide;
        if (icon != null) {
            float size = Math.min(12, h - 4);
            icon(icon, cx, y + (h - size) / 2F, size, enabled ? 1F : 0.4F);
            cx += size + 4;
        }
        int textColor = !enabled ? dim() : selected ? 0xFFFFFFFF : Ui.lerpColor(muted(), text(), Math.max(k, 0.25F));
        float badgeW = badge == null || badge.isEmpty() ? 0 : font.width(badge) + 8;
        String shown = Ui.fit(font, label, (int) (x + w - cx - 4 - badgeW));
        if (icon == null && badgeW == 0) text(shown, x + (w - font.width(shown)) / 2F + slide, y + (h - 8) / 2F, textColor, false);
        else text(shown, cx, y + (h - 8) / 2F, textColor, false);
        if (badgeW > 0) pillRight(badge, x + w - 3, y + (h - 11) / 2F, accent);
        // rotulo cortado ("Comb..."): a dica mostra o texto inteiro
        if (hot && !shown.equals(label)) tooltip(List.of(Component.literal(label)));
        return hot;
    }
}
