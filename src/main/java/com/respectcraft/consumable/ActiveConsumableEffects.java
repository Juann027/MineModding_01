package com.respectcraft.consumable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Efeitos de consumiveis em andamento (attachment {@code respectcraft:need_effects}, id mantido; salvo, nao copiado na
 * morte).
 * Cada entrada guarda so o id da definicao e os segundos decorridos; o resto vem de {@link ConsumableEffects}.
 */
public record ActiveConsumableEffects(List<Entry> entries) {
    public static final ActiveConsumableEffects EMPTY = new ActiveConsumableEffects(List.of());

    public record Entry(String id, int elapsed) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Codec.INT.optionalFieldOf("elapsed", 0).forGetter(Entry::elapsed)
        ).apply(i, Entry::new));
        public static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::id, ByteBufCodecs.VAR_INT, Entry::elapsed, Entry::new);
    }

    public static final Codec<ActiveConsumableEffects> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().optionalFieldOf("active", List.of()).forGetter(ActiveConsumableEffects::entries)
    ).apply(i, ActiveConsumableEffects::new));

    public static final StreamCodec<ByteBuf, ActiveConsumableEffects> STREAM_CODEC =
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list(64)).map(ActiveConsumableEffects::new, ActiveConsumableEffects::entries);

    public ActiveConsumableEffects {
        entries = List.copyOf(entries);
    }

    /** Consumir de novo o mesmo item reinicia o efeito (nao acumula duas copias). */
    public ActiveConsumableEffects start(String id) {
        List<Entry> next = new ArrayList<>();
        for (Entry e : entries) if (!e.id().equals(id)) next.add(e);
        next.add(new Entry(id, 0));
        return new ActiveConsumableEffects(next);
    }

    public boolean isEmpty() { return entries.isEmpty(); }
}
