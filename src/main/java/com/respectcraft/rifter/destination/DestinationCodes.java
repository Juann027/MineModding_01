package com.respectcraft.rifter.destination;

import java.util.Locale;

/**
 * Dimensional destination codes (Dimension Rifter Phase 1). Pure rules, no Minecraft classes (in the self-test).
 *
 * <p><b>Normalization</b> (deterministic, also applied to the codes in destination data so both sides compare the same
 * form): the raw input is refused above {@link #MAX_INPUT} characters before any processing; spaces and separators
 * ({@code - – — _ . /}) are dropped; letters are upper-cased in {@link Locale#ROOT}; the look-alikes of Crockford Base32
 * fold ({@code O→0}, {@code I→1}, {@code L→1}); anything else outside {@code 0-9 A-Z} is refused (nothing is "cleaned"
 * silently). The normalized form has {@link #MIN_LENGTH}..{@link #MAX_LENGTH} characters.
 *
 * <p><b>Procedural codes</b>: {@code PRC} + 7 Crockford Base32 characters (35-bit seed) + 1 check character. The check
 * rejects typos before any lookup, and the seed is the only payload: a code can never carry instructions, ids or
 * commands. The server resolves everything else from its own data.
 */
public final class DestinationCodes {
    private DestinationCodes() {}

    public static final int MAX_INPUT = 32;
    public static final int MIN_LENGTH = 4;
    public static final int MAX_LENGTH = 16;
    public static final String PROCEDURAL_PREFIX = "PRC";
    static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    static final int SEED_CHARS = 7;
    public static final long SEED_MASK = (1L << (SEED_CHARS * 5)) - 1;

    public enum Failure { EMPTY, TOO_LONG, INVALID_CHARACTERS, TOO_SHORT, CHECKSUM, UNKNOWN }

    /** Normalized code or a failure (never both). */
    public record Normalized(String code, Failure failure) {
        public boolean ok() { return failure == null; }
        static Normalized fail(Failure f) { return new Normalized("", f); }
    }

    public static Normalized normalize(String raw) {
        if (raw == null) return Normalized.fail(Failure.EMPTY);
        if (raw.length() > MAX_INPUT) return Normalized.fail(Failure.TOO_LONG);
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isWhitespace(c) || c == '-' || c == '–' || c == '—' || c == '_' || c == '.' || c == '/') continue;
            if (c >= 'a' && c <= 'z') c = (char) (c - 32);
            if (c == 'O') c = '0';
            else if (c == 'I' || c == 'L') c = '1';
            if (!((c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z'))) return Normalized.fail(Failure.INVALID_CHARACTERS);
            out.append(c);
        }
        if (out.isEmpty()) return Normalized.fail(Failure.EMPTY);
        if (out.length() > MAX_LENGTH) return Normalized.fail(Failure.TOO_LONG);
        if (out.length() < MIN_LENGTH) return Normalized.fail(Failure.TOO_SHORT);
        return new Normalized(out.toString(), null);
    }

    /** Display form: {@code PRC-XXXX-XXXX} for procedural codes, otherwise groups of four. */
    public static String display(String normalized) {
        if (isProceduralShape(normalized)) {
            return PROCEDURAL_PREFIX + "-" + normalized.substring(3, 7) + "-" + normalized.substring(7);
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < normalized.length(); i++) {
            if (i > 0 && i % 4 == 0) b.append('-');
            b.append(normalized.charAt(i));
        }
        return b.toString();
    }

    public static boolean isProceduralShape(String normalized) {
        return normalized.length() == PROCEDURAL_PREFIX.length() + SEED_CHARS + 1 && normalized.startsWith(PROCEDURAL_PREFIX);
    }

    /** Procedural seed of a normalized code, or -1 when it is not a valid procedural code (shape, alphabet, check). */
    public static long proceduralSeed(String normalized) {
        if (!isProceduralShape(normalized)) return -1;
        long seed = 0;
        for (int i = 0; i < SEED_CHARS; i++) {
            int v = ALPHABET.indexOf(normalized.charAt(3 + i));
            if (v < 0) return -1;
            seed = (seed << 5) | v;
        }
        int check = ALPHABET.indexOf(normalized.charAt(3 + SEED_CHARS));
        return check == checkValue(seed) ? seed : -1;
    }

    /** Normalized procedural code for a seed (masked to 35 bits). */
    public static String proceduralCode(long seed) {
        seed &= SEED_MASK;
        char[] c = new char[SEED_CHARS];
        long s = seed;
        for (int i = SEED_CHARS - 1; i >= 0; i--) {
            c[i] = ALPHABET.charAt((int) (s & 31));
            s >>>= 5;
        }
        return PROCEDURAL_PREFIX + new String(c) + ALPHABET.charAt(checkValue(seed));
    }

    /**
     * Weighted check over the seed digits, mod 31 (prime): catches every single substitution and adjacent transposition
     * except the one pair of digits 31 apart ({@code 0}↔{@code Z}).
     */
    static int checkValue(long seed) {
        int sum = 7;
        for (int i = 0; i < SEED_CHARS; i++) {
            int digit = (int) ((seed >>> (5 * (SEED_CHARS - 1 - i))) & 31);
            sum += digit * (2 * i + 3);
        }
        return Math.floorMod(sum, 31);
    }
}
