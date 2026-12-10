package com.respectcraft.rifter.block;

import com.respectcraft.rifter.DimensionRifter;
import com.respectcraft.rifter.RifterPhase;
import com.respectcraft.rifter.RifterPresentationEvent;
import com.respectcraft.rifter.RifterService;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The single authoritative block entity of a Dimension Rifter (lower half only).
 *
 * <p><b>Workstation data</b> (saved): presentation phase, when it started and how long it holds. Nothing else: the
 * workstation never stores items (keys stay in the player's inventory until a transaction consumes them) nor player
 * progress (that is the player's {@code respectcraft:rifter_journal}), so breaking it can never lose anything.
 * <b>Transient</b> (never saved): the operator lock (the one player whose session currently drives this workstation).
 *
 * <p><b>Animation state machine.</b> The server owns the phase; the client only maps it to the clip. Changing the phase
 * bumps a serial and sends the vanilla block-entity update packet (no custom packet, no packet per clip), so late
 * observers and chunk reloads get the current clip from the update tag. Timed phases advance by themselves
 * ({@link RifterPhase#next()}); rest phases switch between {@code idle} and {@code dormant} by player proximity (checked
 * once a second, no world scan). A watchdog closes phases that need an owner when the owner is gone (logout, death,
 * server restart: the lock is not saved, so a reloaded workstation in such a phase closes itself).
 */
public class DimensionRifterBlockEntity extends BlockEntity implements GeoBlockEntity {
    /** Rest phase changes to dormant when no player is within this radius (blocks). */
    public static final double AWAKE_RADIUS = 12.0;

    private RifterPhase phase = RifterPhase.IDLE;
    private long phaseStart;
    /** Ticks this phase holds; -1 = the phase default ({@link RifterPhase#ticks()}). */
    private int hold = -1;
    private int serial;
    private boolean preview;

    @Nullable private UUID operator;
    private boolean checkedAfterLoad;

    // client-only animation bookkeeping (never synced back)
    private int seenSerial = Integer.MIN_VALUE;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public DimensionRifterBlockEntity(BlockPos pos, BlockState state) {
        super(DimensionRifter.BLOCK_ENTITY.get(), pos, state);
    }

    public RifterPhase phase() { return phase; }
    public long phaseStart() { return phaseStart; }
    public int serial() { return serial; }
    @Nullable public UUID operator() { return operator; }
    public boolean free() { return operator == null; }

    /** Ticks elapsed in the current phase (server or client level time). */
    public long elapsed() { return level == null ? 0 : Math.max(0, level.getGameTime() - phaseStart); }

    // ---- server API (only RifterService and the dev command call these) -----------------------------------------------

    public boolean claim(UUID player) {
        if (operator != null && !operator.equals(player)) return false;
        operator = player;
        return true;
    }

    public void release(UUID player) {
        if (player.equals(operator)) operator = null;
    }

    /** Sets the phase with its default length. */
    public void setPhase(RifterPhase next) { setPhase(next, -1, false); }

    /**
     * @param holdTicks ticks before {@link RifterPhase#next()} (-1 = phase default; loops then hold forever)
     * @param previewRun dev preview: loops also end after one clip length so every animation can be watched
     */
    public void setPhase(RifterPhase next, int holdTicks, boolean previewRun) {
        if (level == null || level.isClientSide) return;
        RifterPhase before = phase;
        phase = next;
        phaseStart = level.getGameTime();
        hold = holdTicks;
        preview = previewRun;
        serial++;
        setChanged();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        if (level instanceof ServerLevel server && before != next) {
            NeoForge.EVENT_BUS.post(new RifterPresentationEvent.PhaseChanged(server, worldPosition, before, next));
        }
    }

    private int effectiveHold() {
        if (hold >= 0) return hold;
        if (phase.ticks() >= 0) return phase.ticks();
        return preview ? previewLoopTicks(phase) : -1;
    }

    /** One full clip of each loop for the dev preview (lengths of the delivered clips). */
    static int previewLoopTicks(RifterPhase phase) {
        return switch (phase) {
            case DORMANT -> 160;
            case IDLE -> 240;
            case SCANNING -> 80;
            case RIFT_ACTIVE -> 120;
            default -> 40;
        };
    }

    void serverTick() {
        if (!(level instanceof ServerLevel server)) return;
        long now = server.getGameTime();
        if (!checkedAfterLoad) {
            checkedAfterLoad = true;
            // The lock is not saved: a phase that needs an owner cannot be resumed after a reload or restart.
            if (phase.needsOwner() || phase == RifterPhase.RIFT_ACTIVE) setPhase(phase == RifterPhase.SCANNING
                    || phase == RifterPhase.ACCESS_GRANTED ? RifterPhase.ACCESS_DENIED : RifterPhase.RIFT_CLOSING);
        }
        if (operator != null && (now & 7) == 0 && !RifterService.ownsWorkstation(server, operator, worldPosition)) {
            operator = null;
            if (phase.needsOwner()) setPhase(phase == RifterPhase.RIFT_OPENING ? RifterPhase.RIFT_CLOSING : RifterPhase.ACCESS_DENIED);
        }
        // Owned phases (scanning, access granted, rift opening) are driven by the operator's session only, so the
        // block entity never races it on the same tick; a lost operator is handled by the watchdog above.
        int length = operator != null && phase.needsOwner() ? -1 : effectiveHold();
        if (length >= 0 && now - phaseStart >= length) {
            RifterPhase next = preview && phase.loop() ? RifterPhase.IDLE : phase.next();
            if (next == RifterPhase.RIFT_ACTIVE && operator == null && !preview) next = RifterPhase.RIFT_CLOSING;
            setPhase(next, -1, preview && next != RifterPhase.IDLE);
            return;
        }
        if (phase.resting() && operator == null && (now % 20) == 0) {
            boolean near = server.hasNearbyAlivePlayer(worldPosition.getX() + 0.5, worldPosition.getY() + 1.0,
                    worldPosition.getZ() + 0.5, AWAKE_RADIUS);
            if (near && phase == RifterPhase.DORMANT) setPhase(RifterPhase.IDLE);
            else if (!near && phase == RifterPhase.IDLE) setPhase(RifterPhase.DORMANT);
        }
    }

    // ---- persistence and sync ------------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeState(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        phase = RifterPhase.byOrdinal(tag.getInt("phase"));
        phaseStart = tag.getLong("phase_start");
        hold = tag.contains("hold") ? tag.getInt("hold") : -1;
        serial = tag.getInt("serial");
        preview = tag.getBoolean("preview");
    }

    private void writeState(CompoundTag tag) {
        tag.putInt("format", 1);
        tag.putInt("phase", phase.ordinal());
        tag.putLong("phase_start", phaseStart);
        tag.putInt("hold", hold);
        tag.putInt("serial", serial);
        tag.putBoolean("preview", preview);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writeState(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- GeckoLib (presentation only) ----------------------------------------------------------------------------------

    private static final RawAnimation[] CLIPS = new RawAnimation[RifterPhase.values().length];

    static {
        for (RifterPhase p : RifterPhase.values()) {
            RawAnimation raw = RawAnimation.begin();
            if (p == RifterPhase.RIFT_OPENING) raw = raw.then(p.animation(), Animation.LoopType.HOLD_ON_LAST_FRAME);
            else if (p.loop()) raw = raw.thenLoop(p.animation());
            // One-shots continue into the idle loop, so a late server switch never freezes the rig.
            else raw = raw.thenPlay(p.animation()).thenLoop(RifterPhase.IDLE.animation());
            CLIPS[p.ordinal()] = raw;
        }
    }

    public static RawAnimation clip(RifterPhase phase) { return CLIPS[phase.ordinal()]; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "rifter", 4, state -> {
            if (seenSerial != serial) {
                // A new phase (even the same clip again, e.g. a second interact) restarts from frame 0.
                seenSerial = serial;
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(CLIPS[phase.ordinal()]);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
