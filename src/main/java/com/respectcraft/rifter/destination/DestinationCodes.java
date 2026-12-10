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
 *
 * <p><b>Reference codes</b> (Phase 2): {@code RFT} + 8 Crockford Base32 characters (40 bits) + 1 check character. They
 * name a resolved generation profile stored in <i>this world's</i> profile registry ({@code RiftProfileStore}); the bits
 * are a hash of the profile, so they carry nothing either and resolve only where that profile was saved (same world).
 * A seed code (PRC) is portable: with the same materials, algorithm version and definitions it resolves the same profile
 * on any server; a reference code is not.
 */
public final class DestinationCodes {
    private DestinationCodes() {}

    public static final int MAX_INPUT = 32;
    public static final int MIN_LENGTH = 4;
    public static final int MAX_LENGTH = 16;
    public static final String PROCEDURAL_PREFIX = "PRC";
    public static final String REFERENCE_PREFIX = "RFT";
    static final int REFERENCE_CHARS = 8;
    public static final long REFERENCE_MASK = (1L << (REFERENCE_CHARS * 5)) - 1;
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
        if (isReferenceShape(normalized)) {
            return REFERENCE_PREFIX + "-" + normalized.substring(3, 7) + "-" + normalized.substring(7);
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

    public static boolean isReferenceShape(String normalized) {
        return normalized.length() == REFERENCE_PREFIX.length() + REFERENCE_CHARS + 1 && normalized.startsWith(REFERENCE_PREFIX);
    }

    /** Whether a normalized code uses a prefix reserved for generated codes (never allowed in destination data). */
    public static boolean reservedPrefix(String normalized) {
        return normalized.startsWith(PROCEDURAL_PREFIX) || normalized.startsWith(REFERENCE_PREFIX);
    }

    /** 40-bit payload of a normalized reference code, or -1 (shape, alphabet, check). */
    public static long referenceBits(String normalized) {
        if (!isReferenceShape(normalized)) return -1;
        long bits = 0;
        for (int i = 0; i < REFERENCE_CHARS; i++) {
            int v = ALPHABET.indexOf(normalized.charAt(3 + i));
            if (v < 0) return -1;
            bits = (bits << 5) | v;
        }
        int check = ALPHABET.indexOf(normalized.charAt(3 + REFERENCE_CHARS));
        return check == checkValue(bits, REFERENCE_CHARS) ? bits : -1;
    }

    /** Normalized reference code for 40 bits. */
    public static String referenceCode(long bits) {
        bits &= REFERENCE_MASK;
        char[] c = new char[REFERENCE_CHARS];
        long s = bits;
        for (int i = REFERENCE_CHARS - 1; i >= 0; i--) {
            c[i] = ALPHABET.charAt((int) (s & 31));
            s >>>= 5;
        }
        return REFERENCE_PREFIX + new String(c) + ALPHABET.charAt(checkValue(bits, REFERENCE_CHARS));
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
    static int checkValue(long seed) { return checkValue(seed, SEED_CHARS); }

    static int checkValue(long seed, int chars) {
        int sum = 7;
        for (int i = 0; i < chars; i++) {
            int digit = (int) ((seed >>> (5 * (chars - 1 - i))) & 31);
            sum += digit * (2 * i + 3);
        }
        return Math.floorMod(sum, 31);
    }
}
