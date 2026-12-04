package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

/**
 * Realidade de origem de uma copia (Etapa 4.14): metadado de lore persistente que explica por que existem varias copias
 * da mesma reliquia extraordinaria no multiverso do RespectCraft. NAO e uma dimensao do Minecraft (nada e gerado) e nao
 * tem efeito mecanico. E texto (digitos): zeros a esquerda e qualquer comprimento sao preservados.
 *
 * @param mode      {@code random} (digitos sorteados), {@code fixed} (o primeiro do {@code pool}), {@code pool} (um
 *                  dos ids do {@code pool}) ou {@code none} (reliquia sem essa convencao de lore)
 * @param minDigits menor quantidade de digitos (random)
 * @param maxDigits maior quantidade de digitos (random)
 * @param pool      ids predeterminados (fixed/pool)
 * @param label     chave de idioma do rotulo exibido (padrao "Origin Reality")
 */
public record RelicOriginDef(Mode mode, int minDigits, int maxDigits, List<String> pool, String label) {
    public static final int MAX_DIGITS = 64;
    public static final String DEFAULT_LABEL = "relic.respectcraft.origin";

    public enum Mode {
        RANDOM, FIXED, POOL, NONE;
        public static final Codec<Mode> CODEC = Codec.STRING.xmap(s -> {
            for (Mode m : values()) if (m.name().equalsIgnoreCase(s)) return m;
            return RANDOM;
        }, m -> m.name().toLowerCase(Locale.ROOT));
    }

    public static final RelicOriginDef DEFAULT = new RelicOriginDef(Mode.RANDOM, 10, 19, List.of(), DEFAULT_LABEL);

    public static final Codec<RelicOriginDef> CODEC = RecordCodecBuilder.<RelicOriginDef>create(i -> i.group(
            Mode.CODEC.optionalFieldOf("mode", Mode.RANDOM).forGetter(RelicOriginDef::mode),
            Codec.INT.optionalFieldOf("min_digits", 10).forGetter(RelicOriginDef::minDigits),
            Codec.INT.optionalFieldOf("max_digits", 19).forGetter(RelicOriginDef::maxDigits),
            Codec.STRING.listOf().optionalFieldOf("pool", List.of()).forGetter(RelicOriginDef::pool),
            Codec.STRING.optionalFieldOf("label", DEFAULT_LABEL).forGetter(RelicOriginDef::label)
    ).apply(i, RelicOriginDef::new)).validate(o -> o.problem() == null ? DataResult.success(o) : DataResult.error(o::problem));

    public RelicOriginDef { pool = List.copyOf(pool); }

    public String problem() {
        if (mode == Mode.RANDOM && (minDigits < 1 || maxDigits < minDigits || maxDigits > MAX_DIGITS)) {
            return "origin: digits must satisfy 1 <= min_digits <= max_digits <= " + MAX_DIGITS;
        }
        if ((mode == Mode.FIXED || mode == Mode.POOL) && pool.isEmpty()) return "origin: mode " + mode + " needs a pool";
        for (String id : pool) if (!valid(id)) return "origin: pool id '" + id + "' must be 1-" + MAX_DIGITS + " digits";
        return null;
    }

    public static boolean valid(String origin) {
        if (origin.isEmpty() || origin.length() > MAX_DIGITS) return false;
        for (int k = 0; k < origin.length(); k++) if (origin.charAt(k) < '0' || origin.charAt(k) > '9') return false;
        return true;
    }

    /** Gera a origem no servidor (stream proprio, separado das rolagens mecanicas e cosmeticas). Vazio = sem origem. */
    public String generate(SplittableRandom random) {
        return switch (mode) {
            case NONE -> "";
            case FIXED -> pool.get(0);
            case POOL -> pool.get(random.nextInt(pool.size()));
            case RANDOM -> {
                int len = minDigits + random.nextInt(maxDigits - minDigits + 1);
                StringBuilder sb = new StringBuilder(len);
                for (int k = 0; k < len; k++) sb.append((char) ('0' + random.nextInt(10)));
                yield sb.toString();
            }
        };
    }
}
