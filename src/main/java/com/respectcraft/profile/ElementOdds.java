package com.respectcraft.profile;

import java.util.Arrays;
import java.util.random.RandomGenerator;

/**
 * Distribuicao de raridades das Elements: chances mutuamente exclusivas em milesimos, somando exatamente
 * {@link #TOTAL} (100,0%). O sorteio tira um bilhete inteiro de 0 a 999 e o converte na raridade pela soma
 * acumulada, na ordem do ranking (Common primeiro) — cada raridade ocupa exatamente {@code permille} bilhetes.
 *
 * <p>Nunca e normalizada nem redistribuida: uma distribuicao que nao soma 100,0% e recusada em {@link #of}, e uma
 * raridade sem Element cadastrada continua com a sua chance (ver {@link ElementRoll}). Puro.
 */
public final class ElementOdds {
    /** 1000 milesimos = 100,0%. */
    public static final int TOTAL = 1000;

    /** Distribuicao aprovada da Etapa 4.7: 41,5 / 25 / 20 / 10 / 3 / 0,5. */
    public static final ElementOdds DEFAULT = defaults();

    private final int[] permille;

    private ElementOdds(int[] permille) {
        this.permille = permille;
    }

    private static ElementOdds defaults() {
        ElementRarity[] all = ElementRarity.values();
        int[] values = new int[all.length];
        for (ElementRarity rarity : all) values[rarity.ordinal()] = rarity.defaultPermille();
        return of(values);
    }

    /**
     * Distribuicao em milesimos, na ordem de {@link ElementRarity}. Lanca {@link IllegalArgumentException} se
     * faltar raridade, houver valor negativo ou a soma nao for exatamente {@link #TOTAL}.
     */
    public static ElementOdds of(int... permille) {
        String error = validate(permille);
        if (error != null) throw new IllegalArgumentException(error);
        return new ElementOdds(permille.clone());
    }

    /**
     * Distribuicao em porcentagens com no maximo uma casa decimal (ex.: 41.5), na ordem de
     * {@link ElementRarity}. Mesmas regras de {@link #of}; valores com mais de uma casa sao recusados.
     */
    public static ElementOdds ofPercent(double... percent) {
        if (percent.length != ElementRarity.values().length) {
            throw new IllegalArgumentException("expected " + ElementRarity.values().length + " rarities, got "
                    + percent.length);
        }
        int[] values = new int[percent.length];
        for (int i = 0; i < percent.length; i++) {
            double tenths = percent[i] * 10.0;
            long rounded = Math.round(tenths);
            if (!Double.isFinite(tenths) || Math.abs(tenths - rounded) > 1e-6) {
                throw new IllegalArgumentException(ElementRarity.values()[i].id() + ": " + percent[i]
                        + "% has more than one decimal place");
            }
            values[i] = (int) rounded;
        }
        return of(values);
    }

    /** Null se valida; senao, a mensagem do problema. */
    public static String validate(int[] permille) {
        ElementRarity[] all = ElementRarity.values();
        if (permille == null || permille.length != all.length) {
            return "expected " + all.length + " rarities, got " + (permille == null ? 0 : permille.length);
        }
        long total = 0;
        for (int i = 0; i < permille.length; i++) {
            if (permille[i] < 0) return all[i].id() + ": negative chance";
            total += permille[i];
        }
        if (total != TOTAL) return "chances add up to " + formatPercent(total) + ", expected 100.0%";
        return null;
    }

    public int permille(ElementRarity rarity) { return permille[rarity.ordinal()]; }

    /** Copia dos milesimos na ordem de {@link ElementRarity} (enviada ao cliente so para exibicao). */
    public int[] toPermilleArray() { return permille.clone(); }

    /** Distribuicao recebida (ex.: do servidor); a padrao se for invalida. Nunca normaliza. */
    public static ElementOdds ofOrDefault(int[] permille) {
        return validate(permille) == null ? new ElementOdds(permille.clone()) : DEFAULT;
    }

    public double percent(ElementRarity rarity) { return permille(rarity) / 10.0; }

    /** Raridade de um bilhete de 0 a {@code TOTAL - 1}. */
    public ElementRarity rarityAt(int ticket) {
        if (ticket < 0 || ticket >= TOTAL) throw new IllegalArgumentException("ticket out of range: " + ticket);
        int remaining = ticket;
        for (ElementRarity rarity : ElementRarity.values()) {
            remaining -= permille(rarity);
            if (remaining < 0) return rarity;
        }
        throw new IllegalStateException("unreachable: odds add up to " + TOTAL);
    }

    /** Sorteia a raridade (o servidor chama; o cliente nunca sorteia). */
    public ElementRarity roll(RandomGenerator random) {
        return rarityAt(random.nextInt(TOTAL));
    }

    public static String formatPercent(long permille) {
        return (permille / 10) + "." + Math.abs(permille % 10) + "%";
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ElementOdds other && Arrays.equals(permille, other.permille);
    }

    @Override
    public int hashCode() { return Arrays.hashCode(permille); }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (ElementRarity rarity : ElementRarity.values()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(rarity.id()).append('=').append(formatPercent(permille(rarity)));
        }
        return sb.toString();
    }
}
