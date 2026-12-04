package com.respectcraft.relic;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;

/** Codecs pequenos compartilhados pelas definicoes de reliquia (Etapa 4.14). */
public final class RelicCodecs {
    private RelicCodecs() {}

    /**
     * Cor ARGB: {@code "#RRGGBB"} (opaca), {@code "#AARRGGBB"} ou um inteiro. Grava sempre como texto {@code #AARRGGBB}.
     */
    private static final Codec<Integer> HEX = Codec.STRING.comapFlatMap(RelicCodecs::parseColor,
            c -> String.format(Locale.ROOT, "#%08X", c));

    public static final Codec<Integer> COLOR = Codec.either(Codec.INT, HEX)
            .xmap(e -> e.map(i -> i, s -> s), Either::right);

    private static DataResult<Integer> parseColor(String s) {
        String h = s.startsWith("#") ? s.substring(1) : s;
        if (h.length() != 6 && h.length() != 8) return DataResult.error(() -> "color '" + s + "' must be #RRGGBB or #AARRGGBB");
        try {
            long v = Long.parseLong(h, 16);
            return DataResult.success((int) (h.length() == 6 ? 0xFF000000L | v : v));
        } catch (NumberFormatException e) {
            return DataResult.error(() -> "color '" + s + "' is not hexadecimal");
        }
    }
}
