package com.respectcraft.client.holo;

import com.respectcraft.client.ui.Ui;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/**
 * Conteudo de uma secao do painel principal: cabecalho fixo e corpo com rolagem (recortado na superficie). As
 * secoes so leem as caches do cliente e pedem acoes ao servidor; nenhuma guarda dado de jogo proprio.
 */
abstract class HoloView {
    static final float HEADER = 26F;

    final HoloMenu menu;
    private final HoloCharacterScreen.Section section;
    private float scroll, target, contentHeight, viewportHeight;

    HoloView(HoloMenu menu, HoloCharacterScreen.Section section) {
        this.menu = menu;
        this.section = section;
    }

    HoloCharacterScreen.Section section() { return section; }

    /** Cor do painel (borda, cantoneiras, varredura). */
    int accent() { return section.accent; }

    void onEnter() {
        scroll = target = 0F;
    }

    /** Secoes estreitas encolhem o painel ate o conteudo; Skills e Character usam o retangulo inteiro. */
    boolean fitsContent() { return true; }

    /** Altura de painel que mostraria todo o conteudo (0 = ainda nao medido). */
    float desiredHeight() { return contentHeight <= 0F ? 0F : HEADER + 3F + contentHeight + 7F; }

    void tick() {}

    /** Setas esquerda/direita (ex.: trocar o ramo da arvore). */
    void arrow(int dir) {}

    /** Roda do mouse sobre o painel; devolve true se rolou. */
    boolean scrollBy(double amount) {
        float max = Math.max(0F, contentHeight - viewportHeight);
        if (max <= 0F) return false;
        target = Math.max(0F, Math.min(max, target - (float) amount * 16F));
        return true;
    }

    void draw(HoloCanvas c, float w, float h, float since) {
        c.glass(w, h, accent());
        if (HoloConfig.motion() > 0F) c.scan(w, h, ((c.time * 0.16F) % 1.4F) / 1.2F, accent());
        c.alpha = c.panel.contentAlpha;
        header(c, w, since);
        float top = HEADER + 3F, bottom = h - 5F;
        viewportHeight = bottom - top;
        scroll = HoloAnim.approach(scroll, target, 16F, c.dt);
        c.surface.scissor(1F, top, w - 2F, viewportHeight);
        c.g.pose().pushPose();
        c.g.pose().translate(0F, top - scroll, 0F);
        c.origin(0F, top - scroll, top, bottom);
        try {
            contentHeight = body(c, w, viewportHeight, since);
        } finally {
            c.resetOrigin();
            c.g.pose().popPose();
            c.surface.unscissor();
        }
        float max = Math.max(0F, contentHeight - viewportHeight);
        if (target > max) target = max;
        if (max > 0F) {
            // barra de rolagem fina na borda direita
            float barH = Math.max(14F, viewportHeight * viewportHeight / contentHeight);
            float barY = top + (viewportHeight - barH) * (scroll / max);
            c.alpha = c.panel.contentAlpha;
            // trilho de ferro com cabeca de losango (Etapa 4.15)
            c.fill(w - 4F, top, 1F, viewportHeight, Ui.alpha(HoloStyle.IRON, 0.7F));
            c.plate(w - 5.5F, barY, 4F, barH, 1F, Ui.alpha(accent(), 0.55F), Ui.alpha(accent(), 0.9F));
            c.diamond(w - 3.5F, barY + barH / 2F, 1, Ui.alpha(HoloStyle.BRIGHT_GOLD, 0.9F));
        }
    }

    /**
     * Numeral romano da secao num selo de losango, titulo (LABEL), faixa de runas apagada e uma informacao opcional
     * a direita (Etapa 4.15).
     */
    void header(HoloCanvas c, float w, float since) {
        float k = c.reveal(since, 0, 0F);
        c.alpha = c.panel.contentAlpha * k;
        String index = HoloStyle.roman(section.ordinal() + 1);
        float x = 10F;
        float iw = c.measure(HoloCanvas.Type.MONO, index, 1.0F);
        c.plate(x - 2F, 6F, iw + 6F, 14F, HoloStyle.CHAMFER, Ui.alpha(HoloStyle.WELL, 0.85F), Ui.alpha(accent(), 0.7F));
        c.type(HoloCanvas.Type.MONO, index, x + 1F, 10F, 1.0F, accent());
        x += iw + 10F;
        c.diamond(x - 2F, 13F, 1, Ui.alpha(accent(), 0.6F));
        x += 3F;
        String title = Component.translatable(section.key()).getString().toUpperCase(Locale.ROOT);
        float right = headerRight(c, w);
        // runas decorativas entre o titulo e a direita (somem se nao couberem)
        float titleW = c.measure(HoloCanvas.Type.LABEL, title, 1.3F);
        float runeX = x + titleW + 10F, runeW = right - runeX - 6F;
        if (runeW > 24F) c.runes(runeX, 10F, runeW, section.ordinal() * 5 + 3, Ui.alpha(accent(), 0.22F));
        float size = c.fitSize(HoloCanvas.Type.LABEL, title, 1.3F, 0.8F, right - x - 8F);
        c.type(HoloCanvas.Type.LABEL, title, x, 10F, size, c.text());
        c.alpha = c.panel.contentAlpha;
        c.divider(8F, HEADER - 2F, w - 16F, accent());
    }

    /** Desenha algo no canto direito do cabecalho e devolve a borda esquerda ocupada. */
    float headerRight(HoloCanvas c, float w) { return w - 8F; }

    /** Corpo rolavel (y = 0 no topo da area); devolve a altura usada. */
    abstract float body(HoloCanvas c, float w, float viewportHeight, float since);

    static String tr(String key, Object... args) { return Component.translatable(key, args).getString(); }
}
