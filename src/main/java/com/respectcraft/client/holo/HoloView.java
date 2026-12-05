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

    /** Etapa 4.17: placa mais larga que o arco comum ({@link HoloMenu#plateWidth}). */
    boolean wide() { return false; }

    /**
     * Etapa 4.17: desenho 3D da secao na passada 3D do menu (mesma nas duas cascas), com as matrizes do quadro da placa
     * ({@code panel.modelView}: local do painel -> olho). So a placa da frente; nada de estado GL sobrando.
     */
    void draw3D(Holo3D r3d, HoloPanel panel) {}

    /** Altura de painel que mostraria todo o conteudo (0 = ainda nao medido). */
    float desiredHeight() { return contentHeight <= 0F ? 0F : HEADER + 3F + contentHeight + 7F; }

    void tick() {}

    // ---------------------------------------------------------------- Etapa 4.17.1: campo de texto (busca)
    /** A view esta recebendo texto (campo focado). */
    boolean typing() { return false; }
    /** Texto atual do campo (dica da captura do modo mundo). */
    String typingText() { return ""; }
    void typingChar(char ch) {}
    /** Teclas de edicao (apagar, Ctrl+Backspace limpa). */
    void typingKey(int keyCode, int modifiers) {}
    void endTyping() {}

    /** Setas esquerda/direita (ex.: trocar o ramo da arvore). */
    void arrow(int dir) {}

    /** Roda do mouse sobre o painel; devolve true se rolou. */
    boolean scrollBy(double amount) {
        float max = Math.max(0F, contentHeight - viewportHeight);
        if (max <= 0F) return false;
        target = Math.max(0F, Math.min(max, target - (float) amount * 16F));
        return true;
    }

    /** Etapa 4.17.1: familia de tema do Arcane UI desta secao (null sem o kit carregado). */
    com.respectcraft.ui.arcane.ArcaneTheme arcane() { return ArcaneSkin.theme(section); }

    /**
     * Etapa 4.17.1: camadas de fundo da placa (depois do corpo/sigilo, antes do conteudo): atmosfera do tema dentro da
     * area util e, no modo tela, cantoneiras ilustradas por baixo do conteudo (nunca cobrem texto ou controles).
     */
    void arcaneBackdrop(HoloCanvas c, float w, float h) {
        if (!ArcaneDraw.on()) return;
        var t = arcane();
        float saved = c.alpha;
        c.alpha = c.panel.contentAlpha;
        ArcaneDraw.atmosphere(c, t, 8F, HEADER, w - 16F, h - HEADER - 8F);
        ArcaneDraw.corners(c, t, 4F, HEADER + 2F, w - 8F, h - HEADER - 6F, true);
        c.alpha = saved;
    }

    /** Cor do sigilo do fundo (Element pinta com a cor do Element da ficha). */
    int motifColor() { return accent(); }

    void draw(HoloCanvas c, float w, float h, float since) {
        HoloStyle.Theme theme = HoloStyle.theme(section);
        c.body(theme.shape(), w, h, accent(), theme, motifColor());
        if (HoloConfig.motion() > 0F) c.scan(w, h, ((c.time * 0.16F) % 1.4F) / 1.2F, accent());
        arcaneBackdrop(c, w, h);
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
            // trilho pontilhado e cursor de lamina com gema (Etapa 4.15.1)
            float tx = w - 5F;
            c.managed(() -> {
                for (float yy = top; yy < top + viewportHeight; yy += 4F) c.fill(tx, yy, 1F, 1F, Ui.alpha(HoloStyle.IRON, 0.9F));
            });
            c.blade(tx - 2F, barY, 5F, barH, 2F, Ui.alpha(accent(), 0.75F), Ui.alpha(accent(), 0.35F), 0);
            c.rhombus(tx + 0.5F, barY + barH / 2F, 2F, 3F, Ui.alpha(HoloStyle.ICE, 0.9F), 0);
        }
    }

    /**
     * Cabecalho (Etapa 4.15.1): medalhao com o numeral romano saindo do canto da silhueta, titulo (LABEL) com o lema
     * da secao embaixo e uma informacao opcional a direita; a divisoria de inscricao fecha o bloco.
     */
    void header(HoloCanvas c, float w, float since) {
        float k = c.reveal(since, 0, 0F);
        c.alpha = c.panel.contentAlpha * k;
        float x = 31F;
        String title = Component.translatable(section.key()).getString().toUpperCase(Locale.ROOT);
        float right = headerRight(c, w);
        float size = c.fitSize(HoloCanvas.Type.LABEL, title, 1.3F, 0.8F, right - x - 8F);
        c.titleTab(x + c.measure(HoloCanvas.Type.LABEL, title, size) + 10F, HEADER - 3F, accent());
        c.medallion(15F, 13F, 23F, accent(), HoloStyle.roman(section.ordinal() + 1));
        c.type(HoloCanvas.Type.LABEL, title, x, 6F, size, c.text());
        String motto = tr(HoloStyle.theme(section).motto()).toUpperCase(Locale.ROOT);
        float mw = c.measure(HoloCanvas.Type.LABEL, motto, 0.7F);
        if (mw <= right - x - 6F) c.type(HoloCanvas.Type.LABEL, motto, x + 0.5F, 16.5F, 0.7F, Ui.lerpColor(c.dim(), accent(), 0.35F));
        c.alpha = c.panel.contentAlpha;
        c.divider(30F, HEADER - 2F, w - 40F, accent());
        // Etapa 4.17.1: brasao da familia de tema no meio da divisoria, so quando nao encosta no titulo nem no canto direito
        float titleEnd = x + c.measure(HoloCanvas.Type.LABEL, title, size);
        if (ArcaneDraw.on() && titleEnd + 22F < w / 2F - 16F && right > w / 2F + 22F) ArcaneDraw.crest(c, arcane(), w / 2F, HEADER - 2F);
    }

    /** Desenha algo no canto direito do cabecalho e devolve a borda esquerda ocupada. */
    float headerRight(HoloCanvas c, float w) { return w - 8F; }

    /** Corpo rolavel (y = 0 no topo da area); devolve a altura usada. */
    abstract float body(HoloCanvas c, float w, float viewportHeight, float since);

    static String tr(String key, Object... args) { return Component.translatable(key, args).getString(); }
}
