package com.respectcraft.client.anomalous;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.respectcraft.RespectCraft;
import com.respectcraft.anomalous.AnomalousBlockTypes;
import com.respectcraft.anomalous.AnomalousBlocks;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BrightnessCombiner;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * So cliente: bau e cama Anomalous com as texturas do pacote ({@code entity/time_warp/chest|bed/...}, no atlas vanilla
 * pelos {@code assets/minecraft/atlases/chests.json|beds.json}). O modelo e o vanilla.
 */
public final class AnomalousRenderers {
    private AnomalousRenderers() {}

    static Material chest(String name) {
        return new Material(Sheets.CHEST_SHEET, RespectCraft.id("entity/time_warp/chest/anomalous_chest_" + name));
    }

    static final Material CHEST_SINGLE = chest("normal");
    static final Material CHEST_LEFT = chest("normal_left");
    static final Material CHEST_RIGHT = chest("normal_right");
    static final Material BED = new Material(Sheets.BED_SHEET, RespectCraft.id("entity/time_warp/bed/anomalous_red_bed"));

    public static class Chest extends ChestRenderer<AnomalousBlockTypes.ChestBE> {
        public Chest(BlockEntityRendererProvider.Context context) { super(context); }

        @Override
        protected Material getMaterial(AnomalousBlockTypes.ChestBE be, ChestType type) {
            return switch (type) {
                case LEFT -> CHEST_LEFT;
                case RIGHT -> CHEST_RIGHT;
                default -> CHEST_SINGLE;
            };
        }
    }

    /** Copia do BedRenderer vanilla 1.21.1 com o material Anomalous (o vanilla escolhe pela cor, fixo nos vanilla). */
    public static class Bed implements BlockEntityRenderer<AnomalousBlockTypes.BedBE> {
        private final ModelPart headRoot;
        private final ModelPart footRoot;

        public Bed(BlockEntityRendererProvider.Context context) {
            this.headRoot = context.bakeLayer(ModelLayers.BED_HEAD);
            this.footRoot = context.bakeLayer(ModelLayers.BED_FOOT);
        }

        @Override
        public void render(AnomalousBlockTypes.BedBE be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            Level level = be.getLevel();
            if (level != null) {
                BlockState state = be.getBlockState();
                DoubleBlockCombiner.NeighborCombineResult<? extends AnomalousBlockTypes.BedBE> neighbors = DoubleBlockCombiner.combineWithNeigbour(
                        AnomalousBlocks.BED_BE.get(), BedBlock::getBlockType, BedBlock::getConnectedDirection, ChestBlock.FACING,
                        state, level, be.getBlockPos(), (l, p) -> false);
                int i = neighbors.apply(new BrightnessCombiner<>()).get(light);
                piece(pose, buffers, state.getValue(BedBlock.PART) == BedPart.HEAD ? headRoot : footRoot,
                        state.getValue(BedBlock.FACING), i, overlay, false);
            } else {
                piece(pose, buffers, headRoot, Direction.SOUTH, light, overlay, false);
                piece(pose, buffers, footRoot, Direction.SOUTH, light, overlay, true);
            }
        }

        private void piece(PoseStack pose, MultiBufferSource buffers, ModelPart part, Direction direction, int light, int overlay, boolean foot) {
            pose.pushPose();
            pose.translate(0.0F, 0.5625F, foot ? -1.0F : 0.0F);
            pose.mulPose(Axis.XP.rotationDegrees(90.0F));
            pose.translate(0.5F, 0.5F, 0.5F);
            pose.mulPose(Axis.ZP.rotationDegrees(180.0F + direction.toYRot()));
            pose.translate(-0.5F, -0.5F, -0.5F);
            part.render(pose, BED.buffer(buffers, RenderType::entitySolid), light, overlay);
            pose.popPose();
        }
    }
}
