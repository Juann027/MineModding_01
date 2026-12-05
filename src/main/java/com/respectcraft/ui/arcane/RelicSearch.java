package com.respectcraft.ui.arcane;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Text search of the relic collection (Stage 4.17.1), pure: the query is split into words and <b>every</b> word must
 * be found in one of the fields (localized name, id, rarity, type/ability names), case- and accent-insensitive. A word
 * starting with {@code #} matches the origin digits only. Empty query = everything. Nothing here touches gameplay; the
 * server never sees the query.
 */
public final class RelicSearch {
    private RelicSearch() {}

    public static final int MAX_LENGTH = 48;

    public static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.ROOT).trim();
    }

    /** Keeps the query typable: printable characters only, at most {@link #MAX_LENGTH}. */
    public static String sanitize(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < MAX_LENGTH; i++) {
            char ch = raw.charAt(i);
            if (ch >= 0x20 && ch != 0x7F && ch != '§') sb.append(ch);
        }
        return sb.toString();
    }

    public static boolean matches(String query, String origin, String... fields) {
        String q = normalize(query);
        if (q.isEmpty()) return true;
        String digits = origin == null ? "" : origin;
        outer:
        for (String word : q.split("\\s+")) {
            if (word.isEmpty()) continue;
            if (word.startsWith("#")) {
                String d = word.substring(1);
                if (d.isEmpty() || digits.contains(d)) continue;
                return false;
            }
            for (String f : fields) if (f != null && normalize(f).contains(word)) continue outer;
            return false;
        }
        return true;
    }
}
