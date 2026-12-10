package com.respectcraft.rifter;

import com.respectcraft.rifter.destination.RifterDestination;
import java.util.Comparator;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Safe destination preparation (Dimension Rifter Phase 1).
 *
 * <p><b>Chunk readiness without blocking:</b> {@link #request} adds a region ticket ({@link #TICKET}, distance 2 = the
 * 5x5 chunks around the target reach FULL) and the chunk system generates/loads them on its worker threads. The session
 * polls {@link #ready} once per tick; {@link #find} only reads chunks already in memory ({@code getChunkNow}), so the
 * server tick thread never generates a chunk synchronously. The ticket has a lifespan, so a forgotten ticket expires by
 * itself; sessions also remove it on every exit.
 *
 * <p><b>Safe position:</b> solid sturdy floor, two free non-fluid blocks for the body, no fire/lava/magma/cactus and
 * similar hazards, inside the world border and the level height. No platforms or blocks are ever placed.
 */
public final class RifterArrival {
    private RifterArrival() {}

    public static final int TICKET_DISTANCE = 2;
    /**
     * Lifespan in ticks: comfortably above the prepare timeout + opening animation. The ticket value is the <b>player</b>
     * that owns the session (Phase 1.1 fix): vanilla merges equal tickets (same type, level, chunk and value), so a value
     * derived from the chunk made two sessions aimed at the same chunk share one ticket, and the first to end removed it
     * under the other. A player runs at most one session, so the player id is unique per live ticket.
     */
    public static final TicketType<UUID> TICKET = TicketType.create("respectcraft_rift", Comparator.<UUID>naturalOrder(), 20 * 180);

    public static void request(ServerLevel level, ChunkPos center, UUID owner) {
        level.getChunkSource().addRegionTicket(TICKET, center, TICKET_DISTANCE, owner);
    }

    public static void release(ServerLevel level, ChunkPos center, UUID owner) {
        level.getChunkSource().removeRegionTicket(TICKET, center, TICKET_DISTANCE, owner);
    }

    public static boolean ready(ServerLevel level, ChunkPos center) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (level.getChunkSource().getChunkNow(center.x + dx, center.z + dz) == null) return false;
            }
        }
        return true;
    }

    /** Safe feet position near (x, z), or null. Only loaded chunks are read. */
    @Nullable
    public static BlockPos find(ServerLevel level, int x, int z, RifterDestination.Arrival arrival) {
        int radius = Math.max(0, arrival.radius());
        for (int r = 0; r <= radius; r += 2) {
            for (int dx = -r; dx <= r; dx += 2) {
                for (int dz = -r; dz <= r; dz += 2) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    BlockPos found = column(level, x + dx, z + dz, arrival);
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    @Nullable
    static BlockPos column(ServerLevel level, int x, int z, RifterDestination.Arrival arrival) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null || !level.getWorldBorder().isWithinBounds(x, z)) return null;
        int minY = level.getMinBuildHeight() + 1;
        int top = Math.min(level.getMaxBuildHeight() - 2, arrival.maxY());
        if (arrival.mode() == RifterDestination.Arrival.Mode.CAVERN) {
            for (int y = top; y >= minY; y--) {
                BlockPos feet = new BlockPos(x, y, z);
                if (safe(chunk, feet)) return feet;
            }
            return null;
        }
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
        if (y > top || y < minY) return null;
        BlockPos feet = new BlockPos(x, y, z);
        return safe(chunk, feet) ? feet : null;
    }

    /** Whether a player can stand at {@code feet} (chunk-local reads only). */
    public static boolean safe(LevelChunk chunk, BlockPos feet) {
        BlockState floor = chunk.getBlockState(feet.below());
        BlockState body = chunk.getBlockState(feet);
        BlockState head = chunk.getBlockState(feet.above());
        if (!floor.isFaceSturdy(chunk, feet.below(), Direction.UP) || hazard(floor) || !floor.getFluidState().isEmpty()) return false;
        return free(chunk, feet, body) && free(chunk, feet.above(), head);
    }

    private static boolean free(LevelChunk chunk, BlockPos pos, BlockState state) {
        return state.getCollisionShape(chunk, pos).isEmpty() && state.getFluidState().isEmpty() && !hazard(state);
    }

    static boolean hazard(BlockState s) {
        return s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS)
                || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.WITHER_ROSE)
                || s.is(Blocks.POINTED_DRIPSTONE) || s.is(Blocks.LAVA) || s.is(Blocks.END_PORTAL) || s.is(Blocks.NETHER_PORTAL);
    }
}
