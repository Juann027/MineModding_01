package com.respectcraft.anomalous;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.entity.BedBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.DyeColor;

/**
 * Blocos Anomalous com comportamento vanilla que aponta para blocos vanilla fixos (terra, agua, grama, cacto...).
 * Cada classe so troca o bloco vanilla pelo Anomalous equivalente; o resto e o comportamento do vanilla 1.21.1.
 */
public final class AnomalousBlockTypes {
    private AnomalousBlockTypes() {}

    static BlockState dirt() { return AnomalousBlocks.DIRT.get().defaultBlockState(); }

    // ------------------------------------------------------------------------------------------------ grama e terra

    /** Grama: espalha para a terra Anomalous (e a vanilla), vira terra Anomalous no escuro; farinha de osso = capim Anomalous. */
    public static class Grass extends GrassBlock {
        public Grass(Properties p) { super(p); }

        private static boolean canBeGrass(BlockState state, LevelReader level, BlockPos pos) {
            BlockPos above = pos.above();
            BlockState a = level.getBlockState(above);
            if (a.is(net.minecraft.world.level.block.Blocks.SNOW) && a.getValue(SnowLayerBlock.LAYERS) == 1) return true;
            if (a.getFluidState().getAmount() == 8) return false;
            int i = LightEngine.getLightBlockInto(level, state, pos, a, above, Direction.UP, a.getLightBlock(level, above));
            return i < level.getMaxLightLevel();
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!canBeGrass(state, level, pos)) {
                if (!level.isAreaLoaded(pos, 1)) return;
                level.setBlockAndUpdate(pos, dirt());
                return;
            }
            if (!level.isAreaLoaded(pos, 3) || level.getMaxLocalRawBrightness(pos.above()) < 9) return;
            for (int i = 0; i < 4; i++) {
                BlockPos p = pos.offset(random.nextInt(3) - 1, random.nextInt(5) - 3, random.nextInt(3) - 1);
                if (level.getBlockState(p).is(AnomalousBlocks.DIRT.get()) && canBeGrass(defaultBlockState(), level, p)
                        && !level.getFluidState(p.above()).is(FluidTags.WATER)) {
                    level.setBlockAndUpdate(p, defaultBlockState().setValue(SNOWY,
                            level.getBlockState(p.above()).is(net.minecraft.world.level.block.Blocks.SNOW)));
                }
            }
        }

        @Override
        public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
            BlockPos above = pos.above();
            outer:
            for (int i = 0; i < 64; i++) {
                BlockPos p = above;
                for (int j = 0; j < i / 16; j++) {
                    p = p.offset(random.nextInt(3) - 1, (random.nextInt(3) - 1) * random.nextInt(3) / 2, random.nextInt(3) - 1);
                    if (!level.getBlockState(p.below()).is(this) || level.getBlockState(p).isCollisionShapeFullBlock(level, p)) continue outer;
                }
                if (!level.getBlockState(p).isAir()) continue;
                Block plant = random.nextInt(8) == 0
                        ? (random.nextBoolean() ? AnomalousBlocks.DANDELION.get() : AnomalousBlocks.POPPY.get())
                        : AnomalousBlocks.SHORT_GRASS.get();
                BlockState s = plant.defaultBlockState();
                if (s.canSurvive(level, p)) level.setBlock(p, s, 3);
            }
        }
    }

    /** Capim: farinha de osso vira o capim alto Anomalous. */
    public static class ShortGrass extends TallGrassBlock {
        public ShortGrass(Properties p) { super(p); }

        @Override
        public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
            return level.getBlockState(pos.above()).isAir();
        }

        @Override
        public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
            DoublePlantBlock tall = AnomalousBlocks.TALL_GRASS.get();
            BlockState s = tall.defaultBlockState();
            if (s.canSurvive(level, pos) && level.isEmptyBlock(pos.above())) DoublePlantBlock.placeAt(level, s, pos, 2);
        }
    }

    /** Terra arada: secar/pisar/sem espaco vira a terra Anomalous (o vanilla usaria a terra vanilla). */
    public static class Farmland extends FarmBlock {
        public Farmland(Properties p) { super(p); }

        static void toDirt(@Nullable Entity entity, BlockState state, Level level, BlockPos pos) {
            BlockState d = pushEntitiesUp(state, dirt(), level, pos);
            level.setBlockAndUpdate(pos, d);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(entity, d));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return !defaultBlockState().canSurvive(context.getLevel(), context.getClickedPos()) ? dirt() : defaultBlockState();
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!state.canSurvive(level, pos)) toDirt(null, state, level, pos);
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int m = state.getValue(MOISTURE);
            boolean wet = false;
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 1, 4))) {
                if (state.canBeHydrated(level, pos, level.getFluidState(p), p)) { wet = true; break; }
            }
            wet |= net.neoforged.neoforge.common.FarmlandWaterManager.hasBlockWaterTicket(level, pos);
            if (!wet && !level.isRainingAt(pos.above())) {
                if (m > 0) level.setBlock(pos, state.setValue(MOISTURE, m - 1), 2);
                else if (!level.getBlockState(pos.above()).is(BlockTags.MAINTAINS_FARMLAND)) toDirt(null, state, level, pos);
            } else if (m < 7) {
                level.setBlock(pos, state.setValue(MOISTURE, 7), 2);
            }
        }

        @Override
        public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
            if (!level.isClientSide && net.neoforged.neoforge.common.CommonHooks.onFarmlandTrample(level, pos, dirt(), fallDistance, entity)) {
                toDirt(entity, state, level, pos);
            }
            entity.causeFallDamage(fallDistance, 1.0F, entity.damageSources().fall());
        }
    }

    /** Trigo: semente Anomalous. Planta em qualquer terra arada (FarmBlock). */
    public static class Wheat extends CropBlock {
        public Wheat(Properties p) { super(p); }

        @Override
        protected ItemLike getBaseSeedId() { return AnomalousItems.WHEAT_SEEDS.get(); }
    }

    /** Cacto: empilha sobre o cacto Anomalous (o vanilla so aceita o cacto vanilla). */
    public static class Cactus extends CactusBlock {
        public Cactus(Properties p) { super(p); }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockState s = level.getBlockState(pos.relative(d));
                if (s.isSolid() || level.getFluidState(pos.relative(d)).is(FluidTags.LAVA)) return false;
            }
            BlockState below = level.getBlockState(pos.below());
            return (below.is(this) || below.is(BlockTags.SAND)) && !level.getBlockState(pos.above()).liquid();
        }
    }

    /** Vitoria-regia: sobre fonte de qualquer agua (tag {@code minecraft:water}, inclusive a Anomalous) ou gelo. */
    public static class LilyPad extends WaterlilyBlock {
        public LilyPad(Properties p) { super(p); }

        @Override
        protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
            FluidState f = level.getFluidState(pos), above = level.getFluidState(pos.above());
            return ((f.is(FluidTags.WATER) && f.isSource()) || state.getBlock() instanceof IceBlock) && above.getType() == Fluids.EMPTY;
        }
    }

    /** Gelo: derrete em agua Anomalous. */
    public static class Ice extends IceBlock {
        public Ice(Properties p) { super(p); }

        static BlockState water() { return AnomalousFluids.WATER_BLOCK.get().defaultBlockState(); }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity te, ItemStack stack) {
            // Block.playerDestroy (drops) sem o IceBlock, que poria agua vanilla.
            player.awardStat(net.minecraft.stats.Stats.BLOCK_MINED.get(this));
            player.causeFoodExhaustion(0.005F);
            dropResources(state, level, pos, te, player, stack);
            if (!EnchantmentHelper.hasTag(stack, EnchantmentTags.PREVENTS_ICE_MELTING)) {
                if (level.dimensionType().ultraWarm()) {
                    level.removeBlock(pos, false);
                    return;
                }
                BlockState below = level.getBlockState(pos.below());
                if (below.blocksMotion() || below.liquid()) level.setBlockAndUpdate(pos, water());
            }
        }

        @Override
        protected void melt(BlockState state, Level level, BlockPos pos) {
            if (level.dimensionType().ultraWarm()) {
                level.removeBlock(pos, false);
            } else {
                level.setBlockAndUpdate(pos, water());
                level.neighborChanged(pos, water().getBlock(), pos);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ moveis

    /** Bancada: o CraftingMenu vanilla fecha se o bloco nao for a bancada vanilla; aqui aceita esta. */
    public static class CraftingTable extends CraftingTableBlock {
        private static final Component TITLE = Component.translatable("container.crafting");

        public CraftingTable(Properties p) { super(p); }

        @Override
        protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
            Block self = this;
            return new SimpleMenuProvider((id, inv, player) -> new CraftingMenu(id, inv, ContainerLevelAccess.create(level, pos)) {
                @Override
                public boolean stillValid(Player p) {
                    return ContainerLevelAccess.create(level, pos).evaluate((l, bp) -> l.getBlockState(bp).is(self)
                            && p.distanceToSqr(bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5) <= 64.0, true);
                }
            }, TITLE);
        }
    }

    public static class ChestBE extends ChestBlockEntity {
        public ChestBE(BlockPos pos, BlockState state) { super(AnomalousBlocks.CHEST_BE.get(), pos, state); }
    }

    /** Bau: tipo de block entity proprio (textura Anomalous no renderizador do cliente). */
    public static class Chest extends ChestBlock {
        public Chest(Properties p, Supplier<BlockEntityType<? extends ChestBlockEntity>> type) { super(p, type); }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ChestBE(pos, state); }
    }

    public static class BedBE extends BedBlockEntity {
        public BedBE(BlockPos pos, BlockState state) { super(pos, state, DyeColor.RED); }

        @Override
        public BlockEntityType<?> getType() { return AnomalousBlocks.BED_BE.get(); }
    }

    /** Cama vermelha: tipo proprio (o NeoForge valida pelo getType), textura Anomalous no cliente. */
    public static class Bed extends BedBlock {
        public Bed(Properties p) { super(DyeColor.RED, p); }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new BedBE(pos, state); }
    }

    public static class SignBE extends SignBlockEntity {
        public SignBE(BlockPos pos, BlockState state) { super(AnomalousBlocks.SIGN_BE.get(), pos, state); }
    }

    public static class StandingSign extends StandingSignBlock {
        public StandingSign(WoodType type, Properties p) { super(type, p); }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SignBE(pos, state); }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return createTickerHelper(type, AnomalousBlocks.SIGN_BE.get(), SignBlockEntity::tick);
        }
    }

    public static class WallSign extends WallSignBlock {
        public WallSign(WoodType type, Properties p) { super(type, p); }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SignBE(pos, state); }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return createTickerHelper(type, AnomalousBlocks.SIGN_BE.get(), SignBlockEntity::tick);
        }
    }
}
