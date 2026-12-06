package com.respectcraft.rifter;

import com.respectcraft.rifter.destination.RifterDestination;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/**
 * Presentation boundary of the Dimension Rifter (Dimension Rifter Phase 1), posted on {@code NeoForge.EVENT_BUS} on the
 * server after the authoritative state already changed. Purely informative: listeners cannot cancel or alter gameplay,
 * and nothing in the Rifter depends on anyone listening. This is where optional VFX (Calamidade_Awakening rifts, beams,
 * bloom, sigils, skies; Phase 6) attach, positioned with the model's FX anchors ({@link DimensionRifter#FX_ANCHORS},
 * rest-pose offsets in {@link #anchorOffset}). Nothing here imports Calamidade, so the dependency stays optional for the
 * Rifter even though the mod already ships with Calamidade.
 */
public abstract class RifterPresentationEvent extends Event {
    private final ServerLevel level;
    private final BlockPos workstation;

    protected RifterPresentationEvent(ServerLevel level, @Nullable BlockPos workstation) {
        this.level = level;
        this.workstation = workstation;
    }

    public ServerLevel level() { return level; }

    /** Lower half of the workstation, or null for the key tether. */
    @Nullable public BlockPos workstation() { return workstation; }

    /** The workstation's presentation phase changed (one per change, never per tick). */
    public static final class PhaseChanged extends RifterPresentationEvent {
        private final RifterPhase from, to;

        public PhaseChanged(ServerLevel level, BlockPos pos, RifterPhase from, RifterPhase to) {
            super(level, pos);
            this.from = from;
            this.to = to;
        }

        public RifterPhase from() { return from; }
        public RifterPhase to() { return to; }
    }

    /** A traveler went through: emitted after a confirmed teleport (destination may be null for return/tether). */
    public static final class TravelCompleted extends RifterPresentationEvent {
        private final ServerPlayer player;
        @Nullable private final RifterDestination destination;

        public TravelCompleted(ServerLevel origin, @Nullable BlockPos pos, ServerPlayer player, @Nullable RifterDestination destination) {
            super(origin, pos);
            this.player = player;
            this.destination = destination;
        }

        public ServerPlayer player() { return player; }
        @Nullable public RifterDestination destination() { return destination; }
    }

    /**
     * Rest-pose position of an FX anchor in block units relative to the lower half's block corner, model facing north
     * (from the delivered TECH_SPEC; rotate by the block's FACING). Animated anchors ({@code fx_core},
     * {@code fx_key_insert}, {@code fx_console}) move with their bones on the client; the server only knows the rest pose.
     */
    public static double[] anchorOffset(String anchor) {
        double[] px = switch (anchor) {
            case "fx_core" -> new double[]{0, 17, 0};
            case "fx_rift_origin" -> new double[]{0, 29, 0};
            case "fx_energy_emission" -> new double[]{0, 32, 0};
            case "fx_key_insert" -> new double[]{3, 9, -6};
            case "fx_console" -> new double[]{-1.75, 9, -6};
            case "fx_ground_sigil" -> new double[]{0, 0, 0};
            default -> null;
        };
        if (px == null) return null;
        return new double[]{0.5 + px[0] / 16.0, px[1] / 16.0, 0.5 + px[2] / 16.0};
    }
}
