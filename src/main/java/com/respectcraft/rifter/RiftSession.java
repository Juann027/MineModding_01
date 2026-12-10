package com.respectcraft.rifter;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Transient state of one player's rift work (attachment {@code respectcraft:rifter_session}, never saved). At most one
 * session per player and one owner per workstation ({@code DimensionRifterBlockEntity#claim}). Logout, death, a foreign
 * dimension change or a server stop drop it; the workstation watchdog then closes its own animation. Also holds the
 * request limiter and cooldowns.
 */
public final class RiftSession {
    public enum Kind { NONE, TRAVEL, RETURN, TETHER, SCAN, AUTHORIZE, RESONANCE }

    public enum Stage { IDLE, PREPARING, GRANTED, OPENING }

    Kind kind = Kind.NONE;
    Stage stage = Stage.IDLE;
    long stageStart;
    long started;
    /** Workstation driving the session (null for the key tether). */
    @Nullable BlockPos workstation;
    @Nullable ResourceKey<Level> workstationLevel;
    /** Destination id (TRAVEL/AUTHORIZE result) or null for RETURN/TETHER. */
    @Nullable ResourceLocation destination;
    @Nullable String code;
    @Nullable ResourceKey<Level> targetLevel;
    @Nullable ChunkPos ticketCenter;
    /** Value of the chunk ticket (the player): unique per live session, so concurrent sessions never share a ticket. */
    @Nullable java.util.UUID ticketOwner;
    @Nullable Vec3 targetXZ;
    @Nullable Vec3 arrival;
    float arrivalYaw;
    @Nullable Vec3 anchor;
    /** RESONANCE: the selection (item id + count) and the optional explicit seed; re-checked when the scan ends. */
    java.util.List<com.respectcraft.network.RifterNetworking.Pick> picks = java.util.List.of();
    @Nullable Long resonanceSeed;
    /** True only inside the commit (teleport): the dimension-change listener must not cancel it. */
    boolean committing;

    final RifterRules.Limiter limiter = new RifterRules.Limiter(4, 1200, 40);
    final RifterRules.Limiter refreshLimiter = new RifterRules.Limiter(10, 1200, 30);
    final RifterRules.Limiter codeLimiter = new RifterRules.Limiter(10, 1200, 8);
    final RifterRules.Limiter previewLimiter = new RifterRules.Limiter(2, 1200, 200);
    long travelReadyAt;
    long tetherReadyAt;
    /** Isolation (Phase 2.1): last on-ground position inside an authorized rift region (never reset by {@link #reset}). */
    @Nullable Vec3 safePos;
    int safeRegion = -1;
    /** Game time of the last isolation recovery (message throttle). */
    long lastRecovery = Long.MIN_VALUE;

    public boolean active() { return kind != Kind.NONE; }

    public Kind kind() { return kind; }

    public Stage stage() { return stage; }

    @Nullable public BlockPos workstation() { return workstation; }

    void reset() {
        kind = Kind.NONE;
        stage = Stage.IDLE;
        workstation = null;
        workstationLevel = null;
        destination = null;
        code = null;
        targetLevel = null;
        ticketCenter = null;
        ticketOwner = null;
        targetXZ = null;
        arrival = null;
        anchor = null;
        picks = java.util.List.of();
        resonanceSeed = null;
    }
}
