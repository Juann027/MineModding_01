package com.respectcraft.rifter.block;

import com.mojang.serialization.MapCodec;
import com.respectcraft.rifter.DimensionRifter;
import com.respectcraft.rifter.RifterService;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * {@code respectcraft:dimension_rifter}: a 1x1x2 workstation (Dimension Rifter Phase 1).
 *
 * <p><b>Two halves, one authority.</b> {@code half=lower} owns the only block entity (state, animation phase) and is the
 * only half whose loot table drops the item; {@code half=upper} is a placeholder with collision. The pairing follows the
 * vanilla door: placement needs a replaceable block above (and room under the build limit); each half turns into air
 * when its partner is gone ({@link #updateShape}), so an orphan can never stay in the world; breaking the upper half in
 * Creative clears the lower one without drops ({@link #playerWillDestroy}), and breaking either half in Survival drops
 * exactly one item with a harvesting tool (iron pickaxe or better) and none by hand (Phase 1.1: the upper half drops the
 * lower half's loot itself, with the player's tool; a non-player break drops the lower half's loot once). Pistons cannot move it. Interaction from
 * either half goes to the lower half.
 *
 * <p>The model is drawn once, by the lower half's {@code GeoBlockRenderer}; the upper half renders nothing.
 */
public class DimensionRifterBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<DimensionRifterBlock> CODEC = simpleCodec(DimensionRifterBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    /** Foundation + reactor pedestal (rest-pose bounds of the delivered model, Y 0..16). */
    private static final VoxelShape LOWER = Shapes.or(Block.box(0, 0, 0, 16, 11, 16), Block.box(2, 11, 2, 14, 16, 14));
    /** Reactor, arch and halo (model Y 16..30). */
    private static final VoxelShape UPPER = Block.box(1, 0, 1, 15, 14, 15);

    public DimensionRifterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    public static boolean isLower(BlockState state) { return state.getValue(HALF) == DoubleBlockHalf.LOWER; }

    /** Position of the authoritative (lower) half for a position of either half. */
    public static BlockPos lowerPos(BlockState state, BlockPos pos) { return isLower(state) ? pos : pos.below(); }

    // ---- placement and pairing -------------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(context)) return null;
        // The front (console) faces the player.
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (isLower(state)) return super.canSurvive(state, level, pos);
        BlockState below = level.getBlockState(pos.below());
        // Called before the block is set during placement checks: then "here" is not us yet.
        if (state.getBlock() != this) return super.canSurvive(state, level, pos);
        return below.is(this) && isLower(below) && below.getValue(FACING) == state.getValue(FACING);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level,
                                     BlockPos pos, BlockPos facingPos) {
        boolean lower = isLower(state);
        if (facing.getAxis() == Direction.Axis.Y && lower == (facing == Direction.UP)) {
            // The partner side changed: keep only if it is still our matching other half.
            boolean paired = facingState.is(this) && facingState.getValue(HALF) != state.getValue(HALF)
                    && facingState.getValue(FACING) == state.getValue(FACING);
            return paired ? state : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, facing, facingState, level, pos, facingPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && !isLower(state)) {
            BlockPos below = pos.below();
            BlockState lowerState = level.getBlockState(below);
            if (lowerState.is(this) && isLower(lowerState)) {
                // Phase 1.1 fix: the lower half used to be removed by the neighbour update, which drops its loot without a
                // player or tool, so a bare hand on the upper half harvested a block that requires an iron pickaxe. The
                // lower half's loot is now dropped here only in Survival with a tool that can harvest it (the same check the
                // vanilla break of the lower half makes), and the half is removed without drops.
                if (!player.isCreative() && lowerState.canHarvestBlock(level, below, player)) {
                    Block.dropResources(lowerState, level, below, level.getBlockEntity(below), player, player.getMainHandItem());
                }
                // 35 = UPDATE_ALL | UPDATE_SUPPRESS_DROPS.
                level.setBlock(below, Blocks.AIR.defaultBlockState(), 35);
                level.levelEvent(player, 2001, below, Block.getId(lowerState));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    // ---- shapes and rendering ---------------------------------------------------------------------------------------

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isLower(state) ? LOWER : UPPER;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // Only the lower half has a renderer (GeckoLib); the upper half draws nothing, so the model appears once.
        return isLower(state) ? RenderShape.ENTITYBLOCK_ANIMATED : RenderShape.INVISIBLE;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) { return true; }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1.0F; }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    // ---- block entity and interaction --------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isLower(state) ? new DimensionRifterBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || !isLower(state) || type != DimensionRifter.BLOCK_ENTITY.get()) return null;
        return (lvl, pos, st, be) -> ((DimensionRifterBlockEntity) be).serverTick();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos lower = lowerPos(state, pos);
        if (!(level.getBlockEntity(lower) instanceof DimensionRifterBlockEntity rifter)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) RifterService.open(sp, rifter);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return false;
    }

    /** Pistons cannot split or move the pair. */
    public static PushReaction pushReaction() { return PushReaction.BLOCK; }
}
