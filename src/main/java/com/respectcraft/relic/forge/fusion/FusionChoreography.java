package com.respectcraft.relic.forge.fusion;

import com.respectcraft.relic.forge.ForgeAnchors;
import com.respectcraft.relic.forge.fusion.FusionProfile.Beat;

/**
 * Coreografia pura de uma fusao (Etapa 4.18.3): onde cada reliquia esta em cada instante, em blocos, no referencial do
 * modelo da bancada (frente para o norte, origem no centro do chao da metade de baixo; o cliente gira pela frente da
 * bancada). Sem estado, sem aleatoriedade: o "ruido" sai de senos com a fase da cena, entao o mesmo tick desenha a mesma
 * pose para todos os observadores. {@code motion} 0..1 = movimento reduzido (0) ate completo (1): sem tremor, giro
 * acelerado nem sobressalto com 0.
 *
 * <p>Sequencia (roadmap §4): apresentacao (sobem da origem ate o lugar na orbita) → convergencia (o padrao da familia
 * leva todas para perto do centro) → ressonancia (orbita apertada e rapida, vibrando) → impacto (consumidas entram na
 * convergencia e somem; retidas voltam para a origem e desaparecem — continuam no acervo) → revelacao (o resultado sobe
 * da convergencia ate {@code fx_result}) → permanencia.
 */
public final class FusionChoreography {
    private FusionChoreography() {}

    /** Pontos de repouso usados pela cena (ancoras da bancada), no referencial do modelo. */
    public record Frame(double[] origin, double[] center, double[] convergence, double[] result, double[] ground) {
        public static Frame of(double[] origin, double[] center, double[] convergence, double[] result, double[] ground) {
            return new Frame(origin.clone(), center.clone(), convergence.clone(), result.clone(), ground.clone());
        }
    }

    /** Frame das ancoras da bancada ({@code anchors.json}); ancora ausente = ponto padrao. */
    public static Frame forgeFrame() {
        return Frame.of(anchor("fx_ingredient_origin", 0, 1.44, -0.31), anchor("fx_orbit_center", 0, 1.69, 0),
                anchor("fx_convergence", 0, 1.75, 0), anchor("fx_result", 0, 1.94, 0), anchor("fx_ground_sigil", 0, 0, 0));
    }

    private static double[] anchor(String name, double x, double y, double z) {
        ForgeAnchors.Anchor a = ForgeAnchors.get(name);
        return a == null ? new double[]{x, y, z} : new double[]{a.x(), a.y(), a.z()};
    }

    /**
     * Pose de um objeto da cena. {@code scale} multiplica o tamanho de exibicao; {@code spin} = graus em Y;
     * {@code alpha} 0..1 (0 = nao desenhar); {@code glow} 0..1 = brilho extra.
     */
    public record Pose(double x, double y, double z, double scale, double spin, double alpha, double glow) {
        public static final Pose HIDDEN = new Pose(0, 0, 0, 0, 0, 0, 0);
        public boolean visible() { return alpha > 0.001 && scale > 0.001; }
    }

    // ------------------------------------------------------------------------------------------------ reliquias

    /**
     * Pose do ingrediente {@code i} de {@code n} no tick {@code t}. {@code consumed}: entra na convergencia no impacto;
     * retido: volta para a origem. {@code phase} = fase da cena (derivada da semente/serial pelo servidor).
     */
    public static Pose ingredient(FusionProfile p, FusionTimeline tl, Frame f, int i, int n, boolean consumed, double t, double motion,
                                  double phase) {
        n = Math.max(1, n);
        double m = clamp01(motion);
        double[] c = f.center(), o = f.origin(), v = f.convergence();
        double R = p.radius() * (p.pattern() == FusionProfile.Pattern.CONSTELLATION ? 1.15 : 1.0);
        double theta0 = Math.PI * 2 * i / n + phase;
        double spin = (t * 4.0 + i * 47.0) * m;
        double impactAt = tl.impactAt();

        if (t < tl.end(Beat.PRESENT)) {
            double u = easeOutCubic(tl.progress(Beat.PRESENT, t));
            double[] slot = slot(p, f, i, n, theta0, R, 0, t, m);
            return new Pose(lerp(o[0], slot[0], u), lerp(o[1], slot[1], u) + 0.12 * Math.sin(Math.PI * u), lerp(o[2], slot[2], u),
                    0.25 + 0.75 * u, spin, Math.min(1, u * 3), 0.1);
        }
        if (t < impactAt) {
            double conv = tl.progress(Beat.CONVERGE, t);
            double res = tl.progress(Beat.RESONATE, t);
            double radius = R * lerp(1.0, 0.5, easeInOut(conv)) * lerp(1.0, 0.24, easeIn(res));
            // a familia leva o angulo; a ressonancia acelera (so com movimento)
            double theta = theta0 + Math.PI * 2 * p.turns() * patternTurn(p, conv, i) + Math.PI * 2 * 1.5 * res * res * (0.35 + 0.65 * m);
            double[] s = slot(p, f, i, n, theta, radius, conv, t, m);
            // durante a ressonancia o centro puxa para a convergencia
            double pull = easeIn(res);
            double x = lerp(s[0], v[0] + (s[0] - c[0]) * 0.6, pull * 0.5);
            double y = lerp(s[1], v[1], pull * 0.6);
            double z = lerp(s[2], v[2] + (s[2] - c[2]) * 0.6, pull * 0.5);
            double jitter = 0.03 * p.intensity() * m * res;
            x += jitter * Math.sin(t * 2.7 + i * 1.3);
            y += jitter * Math.sin(t * 3.1 + i * 0.7);
            z += jitter * Math.cos(t * 2.3 + i * 1.9);
            double scale = (p.pattern() == FusionProfile.Pattern.BOUNCE ? 1 + 0.18 * Math.cos(t * 0.9 + i) * m : 1.0) * lerp(1.0, 0.8, res);
            return new Pose(x, y, z, scale, spin * (1 + 3 * res), 1, 0.2 + 0.8 * res);
        }
        double at = tl.end(Beat.IMPACT);
        if (consumed) {
            if (t >= at) return Pose.HIDDEN;
            double u = easeIn(tl.progress(Beat.IMPACT, t));
            double[] s = lastResonance(p, tl, f, i, n, m, phase);
            return new Pose(lerp(s[0], v[0], u), lerp(s[1], v[1], u), lerp(s[2], v[2], u), lerp(0.8, 0.05, u), spin * 4, 1, 1);
        }
        // retida: volta para a origem e some devagar (continua no acervo, nunca foi tocada)
        double back = easeInOut(clamp01((t - impactAt) / Math.max(1, tl.impact() + tl.reveal() * 0.6)));
        double[] s = lastResonance(p, tl, f, i, n, m, phase);
        double fade = 1 - clamp01((t - impactAt - tl.impact() - tl.reveal() * 0.4) / Math.max(1, tl.reveal() * 0.6));
        if (fade <= 0) return Pose.HIDDEN;
        return new Pose(lerp(s[0], o[0], back), lerp(s[1], o[1], back) + 0.08 * Math.sin(Math.PI * back), lerp(s[2], o[2], back),
                lerp(0.8, 0.7, back), spin, fade, 0.3 * (1 - back));
    }

    private static double[] lastResonance(FusionProfile p, FusionTimeline tl, Frame f, int i, int n, double m, double phase) {
        Pose last = ingredient(p, tl, f, i, n, true, tl.impactAt() - 1e-3, m, phase);
        return new double[]{last.x(), last.y(), last.z()};
    }

    /** Volta da orbita durante a convergencia, pela familia (0..1 = uma volta inteira por {@code turns}). */
    private static double patternTurn(FusionProfile p, double conv, int i) {
        return switch (p.pattern()) {
            // relojoaria: avanca aos saltos (12 passos), pares em sentido contrario
            case CLOCKWORK -> {
                double steps = 12 * conv;
                double k = Math.floor(steps), frac = steps - k;
                double stepped = (k + smoothstep(clamp01((frac - 0.55) / 0.45))) / 12.0;
                yield (i % 2 == 0 ? 1 : -1) * stepped;
            }
            case VORTEX -> 1.6 * easeIn(conv);
            case SINK -> 0.5 * conv;
            case GRID -> conv;
            case BOUNCE -> 0.6 * conv;
            default -> easeInOut(conv);
        };
    }

    /** Lugar na orbita (antes do puxao da ressonancia) por padrao; {@code conv} = progresso da convergencia. */
    private static double[] slot(FusionProfile p, Frame f, int i, int n, double theta, double r, double conv, double t, double m) {
        double[] c = f.center();
        double y0 = c[1] + p.height();
        double x, y, z;
        switch (p.pattern()) {
            case CONSTELLATION -> {
                double incl = Math.toRadians(((i % 3) - 1) * 38.0);
                x = r * Math.cos(theta);
                y = y0 + r * Math.sin(theta) * Math.sin(incl);
                z = r * Math.sin(theta) * Math.cos(incl);
            }
            case ASCEND -> {
                x = r * Math.cos(theta);
                z = r * Math.sin(theta);
                y = y0 + 0.85 * Math.sin(Math.PI * conv) + 0.05 * Math.sin(theta * 2);
            }
            case VORTEX -> {
                double rr = r * (1 - 0.35 * conv);
                x = rr * Math.cos(theta);
                z = rr * Math.sin(theta);
                y = y0 + 0.75 * (1 - conv) * (conv > 0 ? 1 : 0.6);
            }
            case GRID -> {
                // perimetro de um quadrado de lado 2r, percorrido aos trechos retos
                double s = ((theta / (Math.PI * 2)) % 1 + 1) % 1;
                double side = s * 4, k = Math.floor(side), u = side - k;
                double a = -r + 2 * r * u;
                switch ((int) k) {
                    case 0 -> { x = a; z = -r; }
                    case 1 -> { x = r; z = a; }
                    case 2 -> { x = -a; z = r; }
                    default -> { x = -r; z = -a; }
                }
                y = y0 + 0.04 * Math.round(Math.sin(t * 0.5 + i) * 2) * m;
            }
            case BLOOM -> {
                double rr = r * (0.62 + 0.38 * Math.cos(3 * theta));
                x = rr * Math.cos(theta);
                z = rr * Math.sin(theta);
                y = y0 + 0.07 * Math.sin(t * 0.15 + i) * m;
            }
            case SINK -> {
                x = r * Math.cos(theta);
                z = r * Math.sin(theta);
                y = y0 - 0.65 * (1 - easeIn(conv)) + 0.03 * Math.sin(t * 0.1 + i) * m;
            }
            case BOUNCE -> {
                x = r * Math.cos(theta);
                z = r * Math.sin(theta);
                double hops = 5;
                y = y0 + (0.45 * Math.abs(Math.sin(Math.PI * hops * conv + i * 0.7)) * (1 - 0.5 * conv)) * (0.4 + 0.6 * m);
            }
            default -> { // RING, CLOCKWORK
                x = r * Math.cos(theta);
                z = r * Math.sin(theta);
                y = y0;
            }
        }
        return new double[]{c[0] + x, y, c[2] + z};
    }

    // ------------------------------------------------------------------------------------------------ resultado e energia

    /** Pose do resultado: nasce na convergencia no impacto, sobe ate {@code fx_result}, fica e some no fim. */
    public static Pose result(FusionProfile p, FusionTimeline tl, Frame f, double t, double motion) {
        double m = clamp01(motion);
        double impactAt = tl.impactAt();
        if (t < impactAt) return Pose.HIDDEN;
        double[] v = f.convergence(), r = f.result();
        double u = clamp01((t - impactAt) / (tl.impact() + tl.reveal() * 0.6));
        double rise = m > 0 ? easeOutBack(u, 1.4 * m) : easeOutCubic(u);
        double scale = m > 0 ? easeOutBack(u, 1.8 * m) : easeOutCubic(u);
        double bob = 0.03 * Math.sin(t * 0.12) * m * clamp01((t - impactAt - tl.revealTicks()) / 10.0);
        double end = tl.total();
        double fade = clamp01((end - t) / 12.0);
        if (fade <= 0) return Pose.HIDDEN;
        return new Pose(lerp(v[0], r[0], rise), lerp(v[1], r[1], rise) + bob, lerp(v[2], r[2], rise), Math.max(0, scale) * 1.25,
                (t - impactAt) * 2.2 * (0.25 + 0.75 * m), fade, 1 - 0.6 * clamp01((t - impactAt) / Math.max(1, tl.revealTicks())));
    }

    /** Energia do nucleo 0..1: cresce na convergencia, sobe forte na ressonancia, pico no impacto e decai na revelacao. */
    public static double core(FusionTimeline tl, double t) {
        if (t < 0 || tl.finished(t)) return 0;
        return switch (tl.beatAt(t)) {
            case PRESENT -> 0.12 * tl.progress(Beat.PRESENT, t);
            case CONVERGE -> 0.12 + 0.33 * tl.progress(Beat.CONVERGE, t);
            case RESONATE -> 0.45 + 0.55 * easeIn(tl.progress(Beat.RESONATE, t));
            case IMPACT -> 1;
            case REVEAL -> lerp(1, 0.25, easeOutCubic(tl.progress(Beat.REVEAL, t)));
            case LINGER -> 0.25 * (1 - tl.progress(Beat.LINGER, t));
        };
    }

    /** Visibilidade do sigilo do chao 0..1 (acende na apresentacao, apaga na segunda metade da permanencia). */
    public static double sigil(FusionTimeline tl, double t) {
        if (t < 0 || tl.finished(t)) return 0;
        double in = easeOutCubic(tl.progress(Beat.PRESENT, t));
        double out = 1 - clamp01((t - tl.start(Beat.LINGER) - tl.linger() * 0.5) / Math.max(1, tl.linger() * 0.5));
        return in * out;
    }

    /** Onda de choque do impacto: progresso 0..1 durante o impacto + 12 ticks; -1 fora. */
    public static double shock(FusionTimeline tl, double t) {
        double s = (t - tl.impactAt()) / (tl.impact() + 12.0);
        return s < 0 || s > 1 ? -1 : s;
    }

    /** Clarao do impacto 0..1 (so os primeiros ticks do impacto). */
    public static double flash(FusionProfile p, FusionTimeline tl, double t) {
        double s = (t - tl.impactAt()) / 5.0;
        return s < 0 || s > 1 ? 0 : p.flash() * (1 - s);
    }

    // ------------------------------------------------------------------------------------------------ curvas

    static double clamp01(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
    static double lerp(double a, double b, double u) { return a + (b - a) * u; }
    static double easeIn(double u) { return u * u * u; }
    static double easeOutCubic(double u) { double k = 1 - u; return 1 - k * k * k; }
    static double easeInOut(double u) { return u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2; }
    static double smoothstep(double u) { return u * u * (3 - 2 * u); }
    static double easeOutBack(double u, double s) { double k = u - 1; return 1 + (s + 1) * k * k * k + s * k * k; }
}
