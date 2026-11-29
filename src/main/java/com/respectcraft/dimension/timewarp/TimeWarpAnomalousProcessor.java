package com.respectcraft.dimension.timewarp;

import com.mojang.serialization.MapCodec;
import com.respectcraft.anomalous.AnomalousPalette;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Processador de estruturas {@code respectcraft:anomalous_palette} (Etapa 4.15.6), preparado para as construcoes
 * {@code .nbt} que virao depois: cada bloco vanilla com par Anomalous vira o Anomalous (mesmas propriedades; o
 * conteudo de baus/placas fica, carregado no block entity do bloco novo). Use pela lista
 * {@code respectcraft:time_warp/anomalous} no {@code processors} de um template pool ou estrutura jigsaw.
 */
public final class TimeWarpAnomalousProcessor extends StructureProcessor {
    public static final TimeWarpAnomalousProcessor INSTANCE = new TimeWarpAnomalousProcessor();
    public static final MapCodec<TimeWarpAnomalousProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

    private TimeWarpAnomalousProcessor() {}

    @Nullable
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo blockInfo, StructureTemplate.StructureBlockInfo relativeBlockInfo,
            StructurePlaceSettings settings) {
        return new StructureTemplate.StructureBlockInfo(relativeBlockInfo.pos(), AnomalousPalette.convert(relativeBlockInfo.state()),
                relativeBlockInfo.nbt());
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return TimeWarpStructures.ANOMALOUS_PROCESSOR.get();
    }
}
