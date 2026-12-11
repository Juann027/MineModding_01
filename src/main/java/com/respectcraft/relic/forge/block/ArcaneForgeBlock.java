package com.respectcraft.relic.forge.block;

import com.mojang.serialization.MapCodec;
import com.respectcraft.relic.forge.ArcaneForge;
import com.respectcraft.relic.forge.ForgeService;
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
 * {@code respectcraft:arcane_forge}: bancada 1x1x2 (Etapa 4.18.2), no mesmo padrao provado da Dimension Rifter (sem
 * depender dela): {@code half=lower} tem o unico block entity e a unica tabela de loot; {@code half=upper} so tem colisao.
 * Colocar exige espaco acima; cada metade vira ar sem a outra ({@link #updateShape}); quebrar a de cima no Criativo limpa
 * a de baixo sem drop ({@link #playerWillDestroy}); no Sobrevivencia sai exatamente um item com ferramenta que colhe a de
 * baixo (picareta de ferro ou melhor) e nenhum na mao. Pistoes nao a movem. Clique em qualquer metade vai para a de baixo.
 *
 * <p>A bancada nunca guarda reliquias nem progresso: os ingredientes ficam no acervo do jogador ate o commit do
 * {@code ForgeService}. Quebrar a bancada em qualquer momento nao perde nem duplica nada.
 */
public class ArcaneForgeBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<ArcaneForgeBlock> CODEC = simpleCodec(ArcaneForgeBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    /** Base + coluna do modelo placeholder (Y 0..16). */
    private static final VoxelShape LOWER = Shapes.or(Block.box(0, 0, 0, 16, 6, 16), Block.box(4, 6, 4, 12, 16, 12));
    /** Topo da coluna e mesa (modelo Y 16..22); o nucleo flutuante nao colide. */
    private static final VoxelShape UPPER = Shapes.or(Block.box(4, 0, 4, 12, 2, 12), Block.box(1, 2, 2, 15, 6, 14));

    public ArcaneForgeBlock(Properties properties) {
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
                // Mesma regra da Rifter Phase 1.1: so solta o item com ferramenta que colhe a metade de baixo.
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
        return isLower(state) ? new ArcaneForgeBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || !isLower(state) || type != ArcaneForge.BLOCK_ENTITY.get()) return null;
        return (lvl, pos, st, be) -> ((ArcaneForgeBlockEntity) be).serverTick();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos lower = lowerPos(state, pos);
        if (!(level.getBlockEntity(lower) instanceof ArcaneForgeBlockEntity forge)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) ForgeService.open(sp, forge);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return false;
    }

    /** Pistons cannot split or move the pair. */
    public static PushReaction pushReaction() { return PushReaction.BLOCK; }
}
