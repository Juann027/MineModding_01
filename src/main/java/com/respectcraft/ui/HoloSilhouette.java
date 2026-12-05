package com.respectcraft.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Silhuetas das placas do menu da tecla K (Etapa 4.15.1, "Arcane Interface Redesign"). Geometria pura, sem nada de
 * cliente, conferida no {@code SelfTest}: cada forma e um poligono simples (pares x,y no espaco local da placa, sentido
 * horario a partir do alto a esquerda) que o cliente usa para tres coisas com a mesma fonte de verdade:
 * <ul>
 *   <li>o corpo da placa, preenchido por faixas horizontais ({@link #spans}): poucos retangulos por placa;</li>
 *   <li>o filete desenhado na superficie, com um recuo ({@code inset}) que segue a mesma forma;</li>
 *   <li>o contorno 3D que se desenha na abertura ({@link #perimeter}).</li>
 * </ul>
 * Cada secao tem a sua forma (identidade); o retangulo do painel continua o mesmo para o clique e o layout.
 */
public final class HoloSilhouette {
    private HoloSilhouette() {}

    /** Formas disponiveis. Os nomes descrevem o desenho, nao a secao. */
    public enum Kind {
        /** Canto alto-esquerdo cortado fundo, degrau no topo direito, pe com corte oposto (Overview). */
        CODEX,
        /** Diagonal: dois cantos opostos cortados fundo, como um espelho inclinado (Character). */
        MIRROR,
        /** Cantos de baixo recolhidos e um entalhe em V no alto (Body &amp; Status). */
        VESSEL,
        /** Paralelogramo de prisma: alto-direita e baixo-esquerda cortados longos (Element). */
        PRISM,
        /** Livro: entalhes trapezoidais no meio das laterais, cantos curtos (Skills). */
        TOME,
        /** Flamula: alto chanfrado e pe em ponta no centro (Alerts). */
        BEACON,
        /** Edital: canto alto-direito cortado e pe dentado (Bounty Hunt). */
        WARRANT,
        /** Altar: frontao estreito no alto, ombros e base larga (janelas do criador e da roleta). */
        ALTAR,
        /** Fita com pontas (cabecalho de identidade). */
        RIBBON,
        /** Tabuleta com pontas laterais (aba de secao parada). */
        TABLET,
        /** Pedra-chave apontando para cima (aba ativa). */
        KEYSTONE,
        /** Octogono de selo (painel Display, quadro da arvore). */
        SEAL,
        /** Janela em arco gotico (palco do holograma do jogador). */
        ARCH,
        /** Carta enrolada: as duas pontas de cima e de baixo recolhidas como rolos (Quests). */
        CHART,
        /** Relicario: frontao triplo no alto (os tres encaixes) e base de pedestal recolhida (Relics). */
        RELIQUARY
    }

    /** Poligono da forma {@code kind} num retangulo {@code w x h}, recuado {@code inset} de todos os lados. */
    public static float[] polygon(Kind kind, float w, float h, float inset) {
        float x0 = inset, y0 = inset, x1 = w - inset, y1 = h - inset;
        float bw = x1 - x0, bh = y1 - y0;
        if (bw <= 2F || bh <= 2F) return new float[]{x0, y0, x1, y0, x1, y1, x0, y1};
        // cortes encolhem com o recuo (45 graus: o filete interno fica paralelo ao de fora)
        float d = inset * 0.41F;
        float lim = Math.min(bw, bh);
        P p = new P();
        switch (kind) {
            case CODEX -> {
                float a = cut(18F, d, lim * 0.3F), b = cut(5F, d, lim * 0.2F), c = cut(14F, d, lim * 0.3F);
                float stepX = x0 + bw * 0.64F, step = Math.min(4F, bh * 0.05F);
                p.add(x0 + a, y0).add(stepX, y0).add(stepX + step, y0 + step).add(x1 - b, y0 + step).add(x1, y0 + step + b)
                        .add(x1, y1 - c).add(x1 - c, y1).add(x0 + b, y1).add(x0, y1 - b).add(x0, y0 + a);
            }
            case MIRROR -> {
                float a = cut(22F, d, lim * 0.32F), b = cut(4F, d, lim * 0.2F);
                p.add(x0 + b, y0).add(x1 - a, y0).add(x1, y0 + a).add(x1, y1 - b).add(x1 - b, y1)
                        .add(x0 + a, y1).add(x0, y1 - a).add(x0, y0 + b);
            }
            case VESSEL -> {
                float a = cut(6F, d, lim * 0.2F), c = cut(16F, d, lim * 0.3F);
                float mid = x0 + bw / 2F, nw = Math.min(16F, bw * 0.12F), nd = Math.min(5F, bh * 0.06F);
                p.add(x0 + a, y0).add(mid - nw, y0).add(mid, y0 + nd).add(mid + nw, y0).add(x1 - a, y0).add(x1, y0 + a)
                        .add(x1, y1 - c).add(x1 - c, y1).add(x0 + c, y1).add(x0, y1 - c).add(x0, y0 + a);
            }
            case PRISM -> {
                float a = cut(26F, d, lim * 0.34F), b = cut(3F, d, lim * 0.2F);
                p.add(x0 + b, y0).add(x1 - a, y0).add(x1, y0 + a).add(x1, y1 - b).add(x1 - b, y1)
                        .add(x0 + a, y1).add(x0, y1 - a).add(x0, y0 + b);
            }
            case TOME -> {
                float a = cut(7F, d, lim * 0.2F);
                float ym = y0 + bh * 0.5F, n = Math.min(14F, bh * 0.12F), nd = Math.max(1F, 4F - d);
                p.add(x0 + a, y0).add(x1 - a, y0).add(x1, y0 + a)
                        .add(x1, ym - n - nd).add(x1 - nd, ym - n).add(x1 - nd, ym + n).add(x1, ym + n + nd)
                        .add(x1, y1 - a).add(x1 - a, y1).add(x0 + a, y1).add(x0, y1 - a)
                        .add(x0, ym + n + nd).add(x0 + nd, ym + n).add(x0 + nd, ym - n).add(x0, ym - n - nd)
                        .add(x0, y0 + a);
            }
            case BEACON -> {
                float a = cut(14F, d, lim * 0.3F), b = cut(4F, d, lim * 0.2F);
                float mid = x0 + bw / 2F, tip = Math.min(7F, bh * 0.08F), tw = Math.min(26F, bw * 0.16F);
                p.add(x0 + a, y0).add(x1 - a, y0).add(x1, y0 + a).add(x1, y1 - tip - b).add(x1 - b, y1 - tip)
                        .add(mid + tw, y1 - tip).add(mid, y1).add(mid - tw, y1 - tip).add(x0 + b, y1 - tip)
                        .add(x0, y1 - tip - b).add(x0, y0 + a);
            }
            case WARRANT -> {
                float a = cut(4F, d, lim * 0.2F), b = cut(20F, d, lim * 0.3F);
                float tooth = 4F, step = 10F;
                p.add(x0 + a, y0).add(x1 - b, y0).add(x1, y0 + b).add(x1, y1 - tooth);
                // pe dentado da direita para a esquerda (as pontas tocam o pe)
                int teeth = Math.max(2, (int) (bw / step));
                float sw = bw / teeth;
                for (int i = teeth; i > 0; i--) {
                    float xr = x0 + i * sw;
                    p.add(xr - sw * 0.5F, y1).add(xr - sw, y1 - tooth);
                }
                p.add(x0, y0 + a);
            }
            case ALTAR -> {
                float a = cut(18F, d, lim * 0.3F), sh = Math.min(5F, bw * 0.03F), sy = y0 + Math.min(16F, bh * 0.12F);
                float b = cut(5F, d, lim * 0.2F);
                p.add(x0 + sh + a, y0).add(x1 - sh - a, y0).add(x1 - sh, y0 + a).add(x1 - sh, sy).add(x1, sy + sh)
                        .add(x1, y1 - b).add(x1 - b, y1).add(x0 + b, y1).add(x0, y1 - b).add(x0, sy + sh)
                        .add(x0 + sh, sy).add(x0 + sh, y0 + a);
            }
            case RIBBON -> {
                float pt = Math.min(bh * 0.45F, 10F);
                float ym = y0 + bh / 2F;
                p.add(x0 + pt, y0).add(x1 - pt, y0).add(x1, ym).add(x1 - pt, y1).add(x0 + pt, y1).add(x0, ym);
            }
            case TABLET -> {
                float pt = Math.min(bh * 0.34F, 6F);
                float ym = y0 + bh / 2F;
                p.add(x0 + pt, y0).add(x1 - pt, y0).add(x1, ym).add(x1 - pt, y1).add(x0 + pt, y1).add(x0, ym);
            }
            case KEYSTONE -> {
                float top = Math.min(bh * 0.3F, 5F), b = Math.min(3F, bh * 0.2F);
                float xm = x0 + bw / 2F;
                p.add(x0, y0 + top).add(xm, y0).add(x1, y0 + top).add(x1, y1 - b).add(x1 - b, y1).add(x0 + b, y1).add(x0, y1 - b);
            }
            case ARCH -> {
                float ah = Math.min(bh * 0.22F, bw * 0.35F), xm = x0 + bw / 2F, b = cut(4F, d, lim * 0.2F);
                p.add(xm, y0).add(x1, y0 + ah).add(x1, y1 - b).add(x1 - b, y1).add(x0 + b, y1).add(x0, y1 - b).add(x0, y0 + ah);
            }
            case CHART -> {
                // rolos: degrau nos quatro cantos, mais fundo em cima a esquerda e embaixo a direita
                float r = cut(7F, d, lim * 0.2F), s = cut(12F, d, lim * 0.25F), n = Math.min(3F, bw * 0.02F);
                p.add(x0 + s, y0).add(x1 - r, y0).add(x1 - r, y0 + n).add(x1, y0 + r).add(x1, y1 - s)
                        .add(x1 - s, y1).add(x0 + r, y1).add(x0 + r, y1 - n).add(x0, y1 - r).add(x0, y0 + s);
            }
            case RELIQUARY -> {
                // tres dentes no alto (os encaixes), cantos chanfrados e um pedestal recolhido no pe
                float a = cut(10F, d, lim * 0.25F), tooth = Math.min(6F, bh * 0.05F), ped = cut(8F, d, lim * 0.2F);
                float tw = Math.min(26F, bw * 0.12F), xm = x0 + bw / 2F, q = bw * 0.25F;
                p.add(x0 + a, y0 + tooth).add(x0 + q - tw / 2F, y0 + tooth).add(x0 + q, y0).add(x0 + q + tw / 2F, y0 + tooth)
                        .add(xm - tw / 2F, y0 + tooth).add(xm, y0).add(xm + tw / 2F, y0 + tooth)
                        .add(x1 - q - tw / 2F, y0 + tooth).add(x1 - q, y0).add(x1 - q + tw / 2F, y0 + tooth)
                        .add(x1 - a, y0 + tooth).add(x1, y0 + tooth + a).add(x1, y1 - ped - ped).add(x1 - ped, y1 - ped)
                        .add(x1 - ped, y1).add(x0 + ped, y1).add(x0 + ped, y1 - ped).add(x0, y1 - ped - ped).add(x0, y0 + tooth + a);
            }
            case SEAL -> {
                float a = cut(12F, d, lim * 0.3F);
                p.add(x0 + a, y0).add(x1 - a, y0).add(x1, y0 + a).add(x1, y1 - a).add(x1 - a, y1).add(x0 + a, y1)
                        .add(x0, y1 - a).add(x0, y0 + a);
            }
        }
        return p.toArray();
    }

    private static float cut(float size, float shrink, float max) { return Math.max(0F, Math.min(size, max) - shrink); }

    /**
     * Faixas horizontais que preenchem o poligono em linhas inteiras de {@code y} (centro do pixel), com as linhas
     * iguais seguidas juntadas: cada faixa e {@code {y0, y1, x0, x1}} (y1 exclusivo). Funciona com entalhes (varias
     * faixas na mesma linha).
     */
    public static List<float[]> spans(float[] poly, float height) {
        List<float[]> out = new ArrayList<>();
        int rows = (int) Math.ceil(height);
        float[] prev = null;
        int prevStart = 0;
        float[] xs = new float[poly.length / 2 + 2];
        for (int row = 0; row <= rows; row++) {
            float[] cur = null;
            if (row < rows) {
                float yc = row + 0.5F;
                int n = 0;
                int count = poly.length / 2;
                for (int i = 0; i < count; i++) {
                    float ax = poly[2 * i], ay = poly[2 * i + 1];
                    float bx = poly[2 * ((i + 1) % count)], by = poly[2 * ((i + 1) % count) + 1];
                    if ((ay <= yc && by > yc) || (by <= yc && ay > yc)) {
                        xs[n++] = ax + (yc - ay) / (by - ay) * (bx - ax);
                    }
                }
                Arrays.sort(xs, 0, n);
                cur = new float[n - n % 2];
                for (int i = 0; i + 1 < n; i += 2) {
                    cur[i] = Math.round(xs[i]);
                    cur[i + 1] = Math.round(xs[i + 1]);
                }
            }
            if (prev != null && !Arrays.equals(prev, cur)) {
                for (int i = 0; i + 1 < prev.length; i += 2) {
                    if (prev[i + 1] > prev[i]) out.add(new float[]{prevStart, row, prev[i], prev[i + 1]});
                }
                prev = null;
            }
            if (prev == null && cur != null) {
                prev = cur;
                prevStart = row;
            }
        }
        return out;
    }

    /** Area do poligono (formula do laco). */
    public static float area(float[] poly) {
        int n = poly.length / 2;
        double s = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            s += (double) poly[2 * i] * poly[2 * j + 1] - (double) poly[2 * j] * poly[2 * i + 1];
        }
        return (float) Math.abs(s / 2.0);
    }

    /** Perimetro do poligono (contorno 3D progressivo). */
    public static float perimeter(float[] poly) {
        int n = poly.length / 2;
        float s = 0F;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            s += (float) Math.hypot(poly[2 * j] - poly[2 * i], poly[2 * j + 1] - poly[2 * i + 1]);
        }
        return s;
    }

    /**
     * Altura minima da placa da frente (Etapa 4.15.1): a placa precisa cobrir o centro da vista ({@code layoutH / 2},
     * onde fica a mira ao abrir) com folga, senao a mira cai embaixo de uma placa curta (Alerts vazia), o vanilla fica
     * com a roda do mouse e o arco nao gira mais (a secao Bounty Hunt ficava inalcancavel pela roda).
     */
    public static float minPlateHeight(float layoutH, float plateTop, float plateMaxH, float margin) {
        float cover = layoutH / 2F - plateTop + margin;
        return Math.min(plateMaxH, Math.max(120F, cover));
    }

    private static final class P {
        private float[] a = new float[32];
        private int n;

        P add(float x, float y) {
            if (n + 2 > a.length) a = Arrays.copyOf(a, a.length * 2);
            a[n++] = x;
            a[n++] = y;
            return this;
        }

        float[] toArray() { return Arrays.copyOf(a, n); }
    }
}
