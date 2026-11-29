package com.respectcraft.ui;

import java.util.List;
import java.util.Locale;

/**
 * Regras puras dos <b>Holographic UI Phenomena</b> (Etapa 4.16.1), sem nada do cliente (entram no {@code SelfTest}).
 * O desenho fica em {@code client.holo.HoloPhenomena}; aqui so ids, leitura das especificacoes, envelopes de tempo,
 * limites de seguranca (sem flash) e a corrupcao <i>visual</i> de texto (devolve uma copia; o texto real nunca muda).
 *
 * <p>Especificacao de um fenomeno (modificador de aviso ou comando): {@code [phenomenon:]<id>[@intensidade][/segundos]},
 * ex.: {@code phenomenon:glitch@0.8/6}. Intensidade 0..1 (padrao {@link #DEFAULT_INTENSITY}), segundos 0,5..60 (0 =
 * enquanto a fonte durar). Prefixo {@value #PREVIEW_PREFIX} = o cliente tambem liga o fenomeno no menu K pelo tempo dado.
 */
public final class HoloPhenomenaRules {
    private HoloPhenomenaRules() {}

    public static final String STATIC = "static", GLITCH = "glitch", HAUNTED = "haunted", DANGER = "danger",
            LOW_POWER = "low_power", TIME_WARP = "time_warp";
    /** Ordem fixa (lista do comando e do SelfTest). */
    public static final List<String> IDS = List.of(STATIC, GLITCH, HAUNTED, DANGER, LOW_POWER, TIME_WARP);

    public static final String PREFIX = "phenomenon:";
    public static final String PREVIEW_PREFIX = "preview:";
    public static final float DEFAULT_INTENSITY = 0.6F;
    public static final float MAX_SECONDS = 60F;
    /** Fenomenos temporarios ativos ao mesmo tempo no cliente (o mais antigo sai). */
    public static final int MAX_ACTIVE = 8;
    public static final float FADE_IN = 0.25F, FADE_OUT = 0.6F;
    /** Alto contraste: os fenomenos nunca passam disso (legibilidade primeiro). */
    public static final float HIGH_CONTRAST_CAP = 0.4F;
    /** Quanto a opacidade pode cair por um fenomeno (nunca some nem pisca forte). */
    public static final float MAX_ALPHA_DROP = 0.35F;

    /** Fenomeno lido de uma especificacao. {@code seconds} 0 = sem prazo proprio. */
    public record Spec(String id, float intensity, float seconds, boolean preview) {}

    public static boolean known(String id) { return id != null && IDS.contains(id); }

    /** Le {@code [preview:|phenomenon:]<id>[@i][/s]}; null se o id nao for conhecido (ex.: {@code phenomenon:none}). */
    public static Spec parse(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        boolean preview = s.startsWith(PREVIEW_PREFIX);
        if (preview) s = s.substring(PREVIEW_PREFIX.length());
        else if (s.startsWith(PREFIX)) s = s.substring(PREFIX.length());
        float seconds = 0F, intensity = DEFAULT_INTENSITY;
        int slash = s.indexOf('/');
        if (slash >= 0) {
            seconds = number(s.substring(slash + 1), 0F);
            s = s.substring(0, slash);
        }
        int at = s.indexOf('@');
        if (at >= 0) {
            intensity = number(s.substring(at + 1), DEFAULT_INTENSITY);
            s = s.substring(0, at);
        }
        if (!known(s)) return null;
        return new Spec(s, clamp01(intensity), Math.max(0F, Math.min(MAX_SECONDS, seconds)), preview);
    }

    /** Monta a especificacao (o inverso de {@link #parse}). */
    public static String spec(String prefix, String id, float intensity, float seconds) {
        String i = String.format(Locale.ROOT, "%.2f", clamp01(intensity));
        return prefix + id + "@" + i + (seconds > 0F ? String.format(Locale.ROOT, "/%.1f", Math.min(MAX_SECONDS, seconds)) : "");
    }

    /** Estagio de exposicao do Time Warp (ordinal de {@code TimeWarpRules.Stage}) para intensidade do fenomeno. */
    public static float stageStrength(int stageOrdinal) {
        return switch (stageOrdinal) {
            case 1 -> 0.35F;  // ANOMALY
            case 2 -> 0.65F;  // INSTABILITY
            case 3 -> 1F;     // CRITICAL
            default -> 0F;    // STABLE
        };
    }

    /** Entrada e saida suaves: 0..1 na idade {@code age}; {@code seconds} 0 = sem saida. */
    public static float envelope(float age, float seconds) {
        if (age < 0F) return 0F;
        float in = Math.min(1F, age / FADE_IN);
        if (seconds <= 0F) return in;
        if (age >= seconds) return 0F;
        float out = Math.min(1F, (seconds - age) / FADE_OUT);
        return Math.min(in, out);
    }

    /** Intensidade efetiva: pedida x preferencia do jogador, limitada no alto contraste. */
    public static float effective(float requested, float userIntensity, boolean highContrast) {
        float v = clamp01(requested) * clamp01(userIntensity);
        return highContrast ? Math.min(v, HIGH_CONTRAST_CAP) : v;
    }

    /** Multiplicador de opacidade para uma queda {@code drop} (0..1); nunca abaixo de {@code 1 - MAX_ALPHA_DROP}. */
    public static float safeAlpha(float drop) {
        return 1F - Math.min(MAX_ALPHA_DROP, Math.max(0F, drop));
    }

    /** Ruido deterministico 0..1 (sem alocacao), para linhas, blocos e rajadas. */
    public static float noise(int a, int b) {
        int h = a * 0x27D4EB2D ^ b * 0x165667B1;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return (h >>> 8) / (float) (1 << 24);
    }

    private static final String GLYPHS = "#%&*/<>?@\\^_|~=+";

    /**
     * Copia "corrompida" de {@code text} para desenho: troca uma fracao {@code amount} (0..0,5) das letras por
     * simbolos, sempre com o mesmo comprimento e sem mexer em espacos nem em codigos de formato ({@code §x}). Mesma
     * semente = mesmo resultado. {@code amount <= 0} devolve o proprio texto.
     */
    public static String corrupt(String text, float amount, int seed) {
        if (text == null || text.isEmpty() || amount <= 0F) return text;
        float a = Math.min(0.5F, amount);
        char[] out = text.toCharArray();
        boolean changed = false;
        for (int i = 0; i < out.length; i++) {
            char c = out[i];
            if (c == '§') { i++; continue; }
            if (Character.isWhitespace(c) || Character.isSurrogate(c)) continue;
            if (noise(seed, i) < a) {
                out[i] = GLYPHS.charAt((int) (noise(i, seed) * GLYPHS.length()) % GLYPHS.length());
                changed = true;
            }
        }
        return changed ? new String(out) : text;
    }

    private static float number(String s, float fallback) {
        try {
            float v = Float.parseFloat(s);
            return Float.isFinite(v) ? v : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static float clamp01(float v) { return v < 0F ? 0F : Math.min(1F, v); }
}
