package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * Como um TIPO de reliquia pode ser obtido (Etapa 4.14). A escolha do tipo (pools com peso) e separada das rolagens da
 * copia ({@link RelicRng}). Pools sao ids livres ({@code respectcraft:dev}, futuramente {@code respectcraft:dungeon},
 * {@code respectcraft:boss/<chefe>}, pools de estruturas do WorldForge...): a funcao de loot {@code respectcraft:roll_relic}
 * e a API {@code RelicAcquisition} sorteiam neles. {@code devOnly}: nao entra em nenhuma fonte de sobrevivencia (so
 * comandos de desenvolvimento) ate o balanceamento ser definido.
 */
public record RelicAcquisitionDef(List<PoolEntry> pools, boolean devOnly) {
    public record PoolEntry(ResourceLocation pool, int weight) {
        public static final Codec<PoolEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("pool").forGetter(PoolEntry::pool),
                Codec.INT.optionalFieldOf("weight", 1).forGetter(PoolEntry::weight)).apply(i, PoolEntry::new));
    }

    public static final RelicAcquisitionDef DEV = new RelicAcquisitionDef(List.of(), true);

    public static final Codec<RelicAcquisitionDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            PoolEntry.CODEC.listOf().optionalFieldOf("pools", List.of()).forGetter(RelicAcquisitionDef::pools),
            Codec.BOOL.optionalFieldOf("dev_only", true).forGetter(RelicAcquisitionDef::devOnly)
    ).apply(i, RelicAcquisitionDef::new));

    public RelicAcquisitionDef { pools = List.copyOf(pools); }

    public int weightIn(ResourceLocation pool) {
        for (PoolEntry e : pools) if (e.pool().equals(pool)) return Math.max(0, e.weight());
        return 0;
    }
}
