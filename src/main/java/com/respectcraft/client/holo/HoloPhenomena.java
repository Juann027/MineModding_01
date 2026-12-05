package com.respectcraft.client.holo;

import com.respectcraft.client.dimension.TimeWarpClient;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.notice.HoloNotice;
import com.respectcraft.ui.HoloPhenomenaRules;
import com.respectcraft.ui.HoloPhenomenaRules.Spec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * <b>Holographic UI Phenomena</b> (Etapa 4.16.1; ponto de extensao da 4.14.1). Separa o <i>conteudo</i> (o
 * {@link HoloNotice}), o <i>estado</i> ({@code NoticeClientCache}) e a <i>apresentacao</i> (renderizadores) de
 * <i>modificadores visuais</i>: cada renderizador monta um {@link Look}, passa por {@link #apply} e desenha;
 * {@link #overlay} desenha interferencia, neblina, escurecimento e blocos de corrupcao <b>por cima</b> do painel, no
 * proprio referencial dele (nunca move o conteudo interativo nem as regioes de clique).
 *
 * <p>Fenomenos registrados: {@code static}, {@code glitch}, {@code haunted}, {@code danger}, {@code low_power},
 * {@code time_warp} (ids e regras em {@link HoloPhenomenaRules}). Fontes, compostas nesta ordem: (1) ambiente (o
 * Time Warp, lido a cada quadro do estagio de exposicao ja sincronizado: some sozinho fora da dimensao), (2)
 * temporarios (comando de visualizacao, especificacoes {@code preview:} de um aviso), (3) os ids do proprio aviso
 * ({@link HoloNotice#modifiers()}). Tudo e estetico: textos sao copias corrompidas so no desenho, nada muda estado de
 * jogo. Estado estatico = cache visual do cliente, limpo no logout e na troca de nivel/dimensao.
 *
 * <p>Acessibilidade: intensidade do jogador ({@code phenomenaIntensity}); movimento reduzido = sem deslocamento,
 * tremor, rajada ou letras trocando (so cor, neblina e linhas paradas); alto contraste = intensidade limitada e
 * texto sempre legivel. Nenhum fenomeno pisca: opacidade cai no maximo {@link HoloPhenomenaRules#MAX_ALPHA_DROP} e
 * nada alterna mais rapido que ~3 Hz.
 */
public final class HoloPhenomena {
    private HoloPhenomena() {}

    /** Como algo holografico vai ser desenhado neste quadro; os modificadores mexem aqui. Reutilizavel ({@link #reset}). */
    public static final class Look {
        public int accent;
        public float alpha = 1F;
        public float offsetX, offsetY;
        /** 0..1: linhas de ruido/interferencia sobre o vidro. */
        public float interference;
        /** 0..1: blocos de corrupcao temporarios. */
        public float glitch;
        /** Cor e quantidade de tingimento (o acento final ja vem misturado; o menu mistura por painel). */
        public int tint;
        public float tintAmount;
        /** Neblina atmosferica sobre o vidro. */
        public int hazeColor;
        public float haze;
        /** 0..1: escurecimento (pouca energia). */
        public float dim;
        /** Fracao de letras trocadas nas copias de desenho (0 = texto intacto). */
        public float corruption;
        /** Transformacao do texto (copia; o original nunca muda). Identidade por padrao. */
        public UnaryOperator<String> text = UnaryOperator.identity();
        /** Preenchidos por {@link #apply}: relogio em segundos e se pode haver movimento. */
        public float time;
        public boolean motion, highContrast;
        int seed;
        private final UnaryOperator<String> corruptOp = s -> HoloPhenomenaRules.corrupt(s, corruption, seed);

        public Look(int accent) { this.accent = accent; }

        public Look reset(int accent) {
            this.accent = accent;
            alpha = 1F;
            offsetX = offsetY = interference = glitch = tintAmount = haze = dim = corruption = 0F;
            tint = hazeColor = 0;
            text = UnaryOperator.identity();
            return this;
        }

        /** Algum fenomeno mexeu no visual? (os renderizadores pulam o {@link #overlay} quando nao) */
        public boolean active() {
            return interference > 0.001F || glitch > 0.001F || haze > 0.001F || dim > 0.001F;
        }

        void tintTo(int color, float amount) {
            if (amount <= tintAmount) return;
            tint = color;
            tintAmount = Math.min(1F, amount);
        }

        void hazeTo(int color, float amount) {
            if (amount <= haze) return;
            hazeColor = color;
            haze = Math.min(1F, amount);
        }

        void dropAlpha(float drop) { alpha *= HoloPhenomenaRules.safeAlpha(drop); }
    }

    /** Um fenomeno: recebe o visual, a intensidade efetiva (0..1, ja com a preferencia do jogador) e o relogio. */
    @FunctionalInterface
    public interface Modifier {
        void apply(Look look, float strength, float time);
    }

    /** Destino dos retangulos do {@link #overlay} (coordenadas locais do painel, cor ARGB). */
    @FunctionalInterface
    public interface Sink {
        void rect(float x, float y, float w, float h, int argb);
    }

    private record Active(Spec spec, long startMillis) {}

    private static final Map<String, Modifier> REGISTRY = new LinkedHashMap<>();
    private static final List<String> GLOBAL = new ArrayList<>();
    private static final List<Active> TIMED = new ArrayList<>();
    private static ClientLevel lastLevel;

    static {
        register(HoloPhenomenaRules.STATIC, HoloPhenomena::staticNoise);
        register(HoloPhenomenaRules.GLITCH, HoloPhenomena::glitch);
        register(HoloPhenomenaRules.HAUNTED, HoloPhenomena::haunted);
        register(HoloPhenomenaRules.DANGER, HoloPhenomena::danger);
        register(HoloPhenomenaRules.LOW_POWER, HoloPhenomena::lowPower);
        register(HoloPhenomenaRules.TIME_WARP, HoloPhenomena::timeWarp);
    }

    /** Registra (ou troca) um fenomeno pelo id. */
    public static synchronized void register(String id, Modifier modifier) { REGISTRY.put(id, modifier); }

    /** Liga/desliga um fenomeno sem prazo em tudo o que e holografico (intensidade padrao). */
    public static synchronized void setGlobal(String id, boolean on) {
        GLOBAL.remove(id);
        if (on) GLOBAL.add(id);
    }

    /** Liga um fenomeno temporario (visualizacao); o mais antigo sai acima de {@link HoloPhenomenaRules#MAX_ACTIVE}. */
    public static synchronized void start(Spec spec) {
        if (spec == null) return;
        TIMED.removeIf(a -> a.spec.id().equals(spec.id()));
        while (TIMED.size() >= HoloPhenomenaRules.MAX_ACTIVE) TIMED.remove(0);
        Spec s = spec.seconds() > 0F ? spec : new Spec(spec.id(), spec.intensity(), 6F, true);
        TIMED.add(new Active(s, Util.getMillis()));
    }

    /** Aviso recebido: as especificacoes {@code preview:} viram fenomenos temporarios (menu inclusive). */
    public static void onNotice(HoloNotice notice) {
        for (String m : notice.modifiers()) {
            if (!m.startsWith(HoloPhenomenaRules.PREVIEW_PREFIX)) continue;
            start(HoloPhenomenaRules.parse(m));
        }
    }

    /** Logout / troca de contexto: nenhum fenomeno temporario ou global continua. */
    public static synchronized void clear() {
        GLOBAL.clear();
        TIMED.clear();
        lastLevel = null;
    }

    /** Aplica ambiente, temporarios e os do aviso (nessa ordem); {@code age} = idade do aviso em segundos. */
    public static synchronized Look apply(Look look, HoloNotice notice, float age) {
        long now = Util.getMillis();
        ClientLevel level = Minecraft.getInstance().level;
        if (level != lastLevel) {
            GLOBAL.clear();
            TIMED.clear();
            lastLevel = level;
        }
        look.time = (now % 3_600_000L) / 1000F;
        look.highContrast = HoloConfig.highContrast();
        look.motion = HoloConfig.motion() > 0F;
        look.seed = notice == null ? 0 : notice.title().getString().hashCode();
        float user = HoloConfig.phenomenaIntensity();
        if (user > 0F) {
            run(HoloPhenomenaRules.TIME_WARP, TimeWarpClient.holoStrength(), look, user);
            for (String id : GLOBAL) run(id, HoloPhenomenaRules.DEFAULT_INTENSITY, look, user);
            for (int i = TIMED.size() - 1; i >= 0; i--) {
                Active a = TIMED.get(i);
                float env = HoloPhenomenaRules.envelope((now - a.startMillis) / 1000F, a.spec.seconds());
                if (env <= 0F && now - a.startMillis > 1000L) {
                    TIMED.remove(i);
                    continue;
                }
                run(a.spec.id(), a.spec.intensity() * env, look, user);
            }
            if (notice != null) {
                for (String raw : notice.modifiers()) {
                    if (raw.startsWith(HoloPhenomenaRules.PREVIEW_PREFIX)) continue;
                    Spec s = HoloPhenomenaRules.parse(raw);
                    if (s == null) continue;
                    float base = s.intensity();
                    // aviso do Time Warp: acompanha a exposicao atual (minimo perceptivel)
                    if (s.id().equals(HoloPhenomenaRules.TIME_WARP)) base = Math.max(0.4F, TimeWarpClient.holoStrength());
                    run(s.id(), base * HoloPhenomenaRules.envelope(age, s.seconds()), look, user);
                }
            }
        }
        if (!look.motion) look.offsetX = look.offsetY = 0F;
        if (look.highContrast || !look.motion) look.corruption = 0F;
        if (look.corruption > 0.001F) look.text = look.corruptOp;
        if (look.tintAmount > 0F) look.accent = Ui.lerpColor(look.accent, look.tint, look.tintAmount);
        return look;
    }

    private static void run(String id, float requested, Look look, float user) {
        if (requested <= 0.001F) return;
        Modifier m = REGISTRY.get(id);
        if (m == null) return;
        float s = HoloPhenomenaRules.effective(requested, user, look.highContrast);
        if (s > 0.001F) m.apply(look, s, look.time);
    }

    /** Rajada (glitch/falha) ligada nesta janela de tempo? Troca no maximo ~2,5 vezes por segundo. */
    private static boolean burst(Look look, int channel, float rate, float chance) {
        if (!look.motion) return false;
        return HoloPhenomenaRules.noise((int) Math.floor(look.time * rate), channel) < chance;
    }

    // ================================================================ fenomenos

    private static void staticNoise(Look look, float s, float t) {
        look.interference = Math.max(look.interference, s);
        if (look.motion) look.dropAlpha(0.08F * s * (0.5F + 0.5F * (float) Math.sin(t * 2.1F)));
        if (burst(look, 11, 2F, 0.25F * s)) look.corruption = Math.max(look.corruption, 0.06F * s);
    }

    private static void glitch(Look look, float s, float t) {
        look.glitch = Math.max(look.glitch, s);
        look.interference = Math.max(look.interference, 0.3F * s);
        if (burst(look, 23, 2.5F, 0.2F + 0.35F * s)) {
            float n = HoloPhenomenaRules.noise((int) Math.floor(t * 2.5F), 29) - 0.5F;
            look.offsetX += n * 6F * s;
            look.corruption = Math.max(look.corruption, 0.18F * s);
            look.tintTo(0xFFFF4FD8, 0.25F * s);
        }
    }

    private static void haunted(Look look, float s, float t) {
        look.hazeTo(0xFF5A3F8C, 0.3F * s);
        look.tintTo(0xFFC2B2F0, 0.45F * s);
        if (look.motion) {
            look.dropAlpha(0.15F * s * (0.5F + 0.5F * (float) Math.sin(t * 1.1F)));
            look.offsetY += (float) Math.sin(t * 0.9F) * 1.2F * s;
        }
        if (burst(look, 37, 0.7F, 0.18F * s)) look.corruption = Math.max(look.corruption, 0.08F * s);
    }

    private static void danger(Look look, float s, float t) {
        look.tintTo(0xFFFF3B3B, 0.55F + 0.45F * s);
        look.hazeTo(0xFFB0121E, 0.18F * s);
        if (look.motion) look.dropAlpha(0.06F * s * (0.5F + 0.5F * (float) Math.sin(t * 3F)));
    }

    private static void lowPower(Look look, float s, float t) {
        look.dim = Math.max(look.dim, 0.45F * s);
        look.dropAlpha(0.18F * s);
        look.interference = Math.max(look.interference, 0.15F * s);
        look.tintTo(0xFF8A9AA8, 0.4F * s);
        if (burst(look, 41, 2F, 0.12F * s)) look.dropAlpha(0.3F * s);
    }

    private static void timeWarp(Look look, float s, float t) {
        look.tintTo(0xFF9FE6D8, 0.5F * s);
        look.hazeTo(0xFF3C6E68, 0.22F * s);
        if (s > 0.5F) look.interference = Math.max(look.interference, 0.5F * (s - 0.3F));
        if (look.motion) look.offsetY += (float) Math.sin(t * 1.7F) * 1.5F * s;
        if (s > 0.9F && burst(look, 53, 1.5F, 0.3F)) look.corruption = Math.max(look.corruption, 0.08F);
    }

    // ================================================================ desenho comum

    /**
     * Desenha a camada do fenomeno sobre um painel {@code w x h} (coordenadas locais, origem no canto superior
     * esquerdo), com a opacidade {@code alpha} do painel. No maximo ~12 retangulos; nada de passe de tela cheia.
     */
    public static void overlay(Look look, float w, float h, float alpha, int color, Sink sink) {
        if (!look.active() || alpha <= 0.01F || w <= 2F || h <= 2F) return;
        float t = look.motion ? look.time : 0F;
        if (look.dim > 0F) sink.rect(0, 0, w, h, Ui.alpha(0xFF000000, 0.55F * look.dim * alpha));
        if (look.haze > 0F) {
            sink.rect(0, 0, w, h * 0.5F, Ui.alpha(look.hazeColor, 0.18F * look.haze * alpha));
            sink.rect(0, h * 0.5F, w, h * 0.5F, Ui.alpha(look.hazeColor, 0.3F * look.haze * alpha));
        }
        if (look.interference > 0F) {
            int lines = 1 + Math.round(look.interference * 4F);
            int frame = (int) Math.floor(t * 8F);
            int light = Ui.lerpColor(color, 0xFFFFFFFF, 0.5F);
            for (int i = 0; i < lines; i++) {
                float y = (HoloPhenomenaRules.noise(frame, i) * 0.85F + ((t * 0.37F + i * 0.21F) % 1F) * 0.15F) * (h - 1F);
                float a = (0.1F + 0.14F * HoloPhenomenaRules.noise(i, frame)) * look.interference * alpha;
                sink.rect(0, y, w, 1F, Ui.alpha(light, a));
            }
            // faixa lenta que desce, como na 4.14.1
            float by = ((t * 0.9F) % 1F) * (h - 2F);
            sink.rect(0, by, w, 2F, Ui.alpha(color, 0.18F * look.interference * alpha));
        }
        if (look.glitch > 0F && look.motion) {
            int frame = (int) Math.floor(t * 2.5F);
            if (HoloPhenomenaRules.noise(frame, 7) < 0.25F + 0.45F * look.glitch) {
                int blocks = 1 + Math.round(look.glitch * 3F);
                for (int i = 0; i < blocks; i++) {
                    float bw = w * (0.12F + 0.3F * HoloPhenomenaRules.noise(frame, 100 + i));
                    float bh = Math.max(1F, h * 0.06F * (0.5F + HoloPhenomenaRules.noise(frame, 200 + i)));
                    float bx = (w - bw) * HoloPhenomenaRules.noise(frame, 300 + i);
                    float y = (h - bh) * HoloPhenomenaRules.noise(frame, 400 + i);
                    int c = i % 2 == 0 ? 0xFFFF4FD8 : 0xFF4FFFF0;
                    sink.rect(bx, y, bw, bh, Ui.alpha(c, 0.22F * look.glitch * alpha));
                }
            }
        }
    }
}
