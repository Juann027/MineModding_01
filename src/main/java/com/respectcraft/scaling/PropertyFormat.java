package com.respectcraft.scaling;

import java.util.Locale;

/** Como o valor de uma {@link ScalableProperty} aparece no menu K e no Body & Status (Etapa 4.16.2). So texto. */
public enum PropertyFormat {
    /** Numero com ate duas casas ("7.5"). */
    NUMBER,
    /** Fracao como porcentagem ({@code 0.18} -> "18%"). */
    PERCENT,
    /** Ticks mostrados em segundos ({@code 100} -> "5 s"). */
    TICKS_AS_SECONDS,
    /** Segundos ("4 s"). */
    SECONDS,
    /** Blocos ("5.5 blocks"). */
    BLOCKS,
    /** Contagem inteira ("3"). */
    COUNT,
    /** Multiplicador ({@code 1.5} -> "x1.5"). */
    MULTIPLIER,
    /** Graus ("55°"). */
    DEGREES,
    /** Pontos de vida mostrados em coracoes ({@code 4} -> "2 ❤"). */
    HEARTS;

    public String format(double value) {
        return switch (this) {
            case NUMBER -> number(value);
            case PERCENT -> number(value * 100.0) + "%";
            case TICKS_AS_SECONDS -> number(value / 20.0) + " s";
            case SECONDS -> number(value) + " s";
            case BLOCKS -> number(value) + " blocks";
            case COUNT -> Long.toString(Math.round(value));
            case MULTIPLIER -> "x" + number(value);
            case DEGREES -> number(value) + "°";
            case HEARTS -> number(value / 2.0) + " ❤";
        };
    }

    /** Diferenca com sinal ("+2.5", "-10%"). */
    public String formatDelta(double delta) {
        String body = switch (this) {
            case PERCENT -> number(Math.abs(delta) * 100.0) + "%";
            case TICKS_AS_SECONDS -> number(Math.abs(delta) / 20.0) + " s";
            case SECONDS -> number(Math.abs(delta)) + " s";
            case BLOCKS -> number(Math.abs(delta)) + " blocks";
            case COUNT -> Long.toString(Math.round(Math.abs(delta)));
            case HEARTS -> number(Math.abs(delta) / 2.0) + " ❤";
            case DEGREES -> number(Math.abs(delta)) + "°";
            default -> number(Math.abs(delta));
        };
        return (delta < 0 ? "-" : "+") + body;
    }

    static String number(double v) {
        double r = Math.round(v * 100.0) / 100.0;
        if (r == Math.rint(r)) return Long.toString((long) r);
        String s = String.format(Locale.ROOT, "%.2f", r);
        if (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
