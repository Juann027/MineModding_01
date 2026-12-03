package com.respectcraft.needs;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Valores das necessidades em unidades de 0 a {@link #MAX} (100,00%). Imutavel.
 * O HUD mostra {@code valor / 100}. Persistido (attachment), mas nao copiado na morte: corpo novo, valores novos.
 * Campos removidos no Core Rebirth (Etapas 4.14 e 4.14.1, incl. {@code hidratacao}/{@code energia}) que ainda estejam
 * em saves antigos sao ignorados na leitura e somem na proxima gravacao.
 */
public record Needs(int mood) {
    public static final int MAX = 10_000;
    public static final Needs DEFAULT = new Needs(6_000);

    public static final Codec<Needs> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("humor", 6_000).forGetter(Needs::mood)
    ).apply(i, Needs::new));

    public static final StreamCodec<ByteBuf, Needs> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Needs::mood, Needs::new);

    public Needs {
        mood = clamp(mood);
    }

    public static int clamp(int value) { return Math.max(0, Math.min(MAX, value)); }

    public int get(Need need) {
        return switch (need) {
            case MOOD -> mood;
        };
    }

    public Needs with(Need need, int value) {
        return switch (need) {
            case MOOD -> new Needs(value);
        };
    }

    public Needs plus(NeedsDelta delta) {
        return new Needs(mood + delta.mood());
    }

    /** Porcentagem inteira mostrada no HUD. */
    public int percent(Need need) { return get(need) / 100; }

    /** Mesma leitura no HUD: so sincroniza quando alguma porcentagem muda. */
    public boolean sameDisplay(Needs other) {
        for (Need need : Need.values()) if (percent(need) != other.percent(need)) return false;
        return true;
    }
}
