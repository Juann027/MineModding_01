package com.respectcraft.relic.forge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;

/**
 * Diario da Arcane Forge de um jogador (Etapa 4.18.2): attachment salvo {@code respectcraft:arcane_forge}, copiado na
 * morte. Guarda so o necessario para determinismo e protecao contra confirmacao repetida:
 * {@code serial} (avanca a cada commit; entra na semente do plano, entao a mesma receita com as mesmas copias depois de
 * um commit gera outro plano) e as ultimas {@link #LIMIT} transacoes (impressao, receita, copia resultante e consumidas),
 * para recusar uma confirmacao cuja impressao ja foi aplicada e para auditoria ({@code /respectcraft forge journal}).
 *
 * <p>Nao guarda reliquias: as copias vivem so no acervo ({@code respectcraft:relics}). O commit muda acervo e diario no
 * mesmo tick do servidor, nos attachments do mesmo jogador (gravados juntos no arquivo dele): nao existe estado
 * intermediario a recuperar. A bancada nunca e dona de nada.
 */
public final class ForgeJournal {
    public static final int LIMIT = 16;

    public record Entry(long digest, ResourceLocation recipe, UUID result, List<UUID> consumed, long time) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("digest").forGetter(Entry::digest),
                ResourceLocation.CODEC.fieldOf("recipe").forGetter(Entry::recipe),
                UUIDUtil.CODEC.fieldOf("result").forGetter(Entry::result),
                UUIDUtil.CODEC.listOf().optionalFieldOf("consumed", List.of()).forGetter(Entry::consumed),
                Codec.LONG.optionalFieldOf("time", 0L).forGetter(Entry::time)
        ).apply(i, Entry::new));
    }

    public static final Codec<ForgeJournal> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.optionalFieldOf("serial", 0L).forGetter(j -> j.serial),
            Entry.CODEC.listOf().optionalFieldOf("recent", List.of()).forGetter(j -> List.copyOf(j.recent))
    ).apply(i, ForgeJournal::new));

    private long serial;
    private final List<Entry> recent;

    public ForgeJournal() { this(0L, List.of()); }

    private ForgeJournal(long serial, List<Entry> recent) {
        this.serial = Math.max(0, serial);
        this.recent = new ArrayList<>(recent.size() > LIMIT ? recent.subList(recent.size() - LIMIT, recent.size()) : recent);
    }

    public long serial() { return serial; }

    public List<Entry> recent() { return List.copyOf(recent); }

    /** Essa impressao ja foi aplicada (confirmacao repetida/reenviada)? */
    public boolean applied(long digest) {
        for (Entry e : recent) if (e.digest() == digest) return true;
        return false;
    }

    /** Registra um commit e avanca o serial (chamado so pelo {@code ForgeService}, no mesmo tick do commit). */
    void record(Entry entry) {
        recent.add(entry);
        while (recent.size() > LIMIT) recent.remove(0);
        serial++;
    }
}
