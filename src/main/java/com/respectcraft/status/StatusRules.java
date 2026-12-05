package com.respectcraft.status;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Regras puras do painel Body & Status (Etapa 4.16.1; no {@code SelfTest}). */
public final class StatusRules {
    /** Grupo que vale para qualquer tipo de dano. */
    public static final String ALL = "all";

    private StatusRules() {}

    /**
     * Precedencia de mitigacao por tipo de dano, a mesma ordem em que o jogo resolve o dano: imunidade (o vanilla
     * recusa antes do evento) &gt; absorcao (cancela no evento e cura) &gt; resistencia (reduz). Linhas superadas saem:
     * com Flame Absorption, a Heat Resistance de fogo nunca aparece. O grupo {@link #ALL} (Resistance vanilla, modo
     * criativo) nao apaga os outros grupos: cada tipo de dano mostra a propria mitigacao vencedora. Depois ordena por
     * categoria e grupo (estavel: a ordem dos provedores desempata).
     */
    public static List<StatusEntry> resolve(List<StatusEntry> entries) {
        Map<String, Integer> best = new HashMap<>();
        for (StatusEntry e : entries) {
            if (!e.category().damageMitigation() || e.group().isEmpty()) continue;
            best.merge(e.group(), rank(e.category()), Math::max);
        }
        List<StatusEntry> out = new ArrayList<>();
        for (StatusEntry e : entries) {
            if (e.category().damageMitigation() && !e.group().isEmpty()) {
                if (rank(e.category()) < best.getOrDefault(e.group(), 0)) continue;
            }
            out.add(e);
        }
        out.sort(Comparator.comparingInt((StatusEntry e) -> e.category().ordinal())
                .thenComparing(e -> e.group().equals(ALL) ? "" : e.group()));
        return out;
    }

    private static int rank(StatusCategory category) {
        return switch (category) {
            case IMMUNITY -> 3;
            case ABSORPTION -> 2;
            case RESISTANCE -> 1;
            default -> 0;
        };
    }

    /** Fracao como porcentagem inteira ({@code 0.5} = "50%"), sem casas decimais desnecessarias. */
    public static String percent(double fraction) {
        double pct = fraction * 100.0;
        double rounded = Math.round(pct * 10.0) / 10.0;
        return (rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded)) + "%";
    }

    /** Numero com sinal ({@code +4}, {@code -0.5}). */
    public static String signed(double value) {
        double rounded = Math.round(value * 100.0) / 100.0;
        String body = rounded == Math.rint(rounded) ? String.valueOf((long) Math.abs(rounded)) : String.valueOf(Math.abs(rounded));
        return (rounded < 0 ? "-" : "+") + body;
    }

    /** Duracao em ticks como {@code m:ss} (ou {@code h:mm:ss}); {@link StatusEntry#INFINITE} = "∞". */
    public static String duration(int ticks) {
        if (ticks == StatusEntry.INFINITE) return "∞";
        if (ticks < 0) return "";
        int seconds = (ticks + 19) / 20;
        int h = seconds / 3600, m = (seconds / 60) % 60, s = seconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    /** Reducao de dano do efeito vanilla Resistance (mesma conta do {@code LivingEntity.getDamageAfterMagicAbsorb}). */
    public static double vanillaResistanceReduction(int amplifier) {
        int i = (amplifier + 1) * 5;
        return Math.max(0, Math.min(25, i)) / 25.0;
    }
}
