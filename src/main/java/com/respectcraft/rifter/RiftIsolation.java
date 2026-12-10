package com.respectcraft.rifter;

import com.respectcraft.RespectCraft;
import com.respectcraft.rifter.journal.RifterJournal;
import com.respectcraft.rifter.worldgen.RiftProfileStore;
import com.respectcraft.rifter.worldgen.RiftRegions;
import com.respectcraft.rifter.worldgen.RiftTerrain;
import com.respectcraft.rifter.worldgen.RiftWorldgen;
import java.util.Optional;
import java.util.function.IntPredicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Destination isolation of the experimental rift level (Dimension Rifter Phase 2.1), part of the Rifter's single owner
 * ({@link RifterService}). Every procedural destination is a region of one shared level, so physical movement must not
 * bypass authorization:
 *
 * <ul>
 * <li><b>Who may be where</b>: a player may stand in a region only if its destination is allocated, not quarantined and
 * unlocked in <em>their</em> journal (the same fact the Rifter checks before travel), and only within
 * {@link RiftRegions#BOUND} blocks of its centre. Players who unlocked the same destination explore it together.</li>
 * <li><b>Checks</b> (server only, O(1) each: region index + two map lookups): every 10 ticks per player inside the rift
 * level, and at once on login, respawn and arrival from another dimension. Teleports by ender pearl and chorus fruit into a
 * forbidden spot are cancelled. Anything else (walking, bridging, elytra, vehicles, commands, other mods' movement, future
 * abilities) is caught by the periodic check, whatever moved the player.</li>
 * <li><b>Recovery</b> (never kills, never takes items): dismount, then back to the last on-ground position inside an
 * authorized region (recorded only {@link #SAFE_MARGIN} blocks or more inside the bound); else the landing of the region
 * they stand in, if authorized; else the journal's return point (outside the rift level or in an authorized region); else
 * the Overworld spawn.</li>
 * <li><b>Capacity</b>: the bound leaves {@link RiftRegions#NEIGHBOUR_GAP} blocks to the nearest neighbour footprint, so with
 * a view distance up to {@link RiftRegions#SAFE_VIEW_CHUNKS} chunks a player never generates (and so never uses up) a
 * neighbouring free region.</li>
 * <li>Nether portals cannot be lit in the rift level.</li>
 * </ul>
 * Exempt: operators (permission 2) in creative or spectator mode, for administration.
 */
public final class RiftIsolation {
    private RiftIsolation() {}

    static final int PERIOD = 10;
    /**
     * A safe position is only recorded this far inside the bound, so a recovered player is not put back on the edge (where
     * the next step crosses it again).
     */
    static final int SAFE_MARGIN = 16;

    /** Pure rule (self-test): whether a position is allowed, given which regions the player is authorized for. */
    public static boolean allowed(int x, int z, IntPredicate authorized) {
        int region = RiftRegions.indexOf(x, z);
        return region >= 0 && RiftRegions.inBound(x, z, region) && authorized.test(region);
    }

    static boolean exempt(Player p) {
        return p.hasPermissions(2) && (p.isCreative() || p.isSpectator());
    }

    static boolean inRift(Player p) {
        return p.level().dimension().equals(RiftWorldgen.LEVEL);
    }

    /** Whether the player may be in {@code region}: allocated, usable and unlocked in their journal. */
    static boolean authorized(ServerPlayer p, RiftProfileStore store, int region) {
        String owner = store.owner(region);
        if (owner == null || !store.usable(owner)) return false;
        ResourceLocation id = ResourceLocation.tryParse(owner);
        return id != null && RifterService.journal(p).entry(id).unlocked();
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !inRift(p)) return;
        if ((p.tickCount + (p.getUUID().hashCode() & 0xFF)) % PERIOD != 0) return;
        check(p);
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && inRift(p)) check(p);
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && inRift(p)) check(p);
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && inRift(p)) check(p);
    }

    /** Ender pearls and chorus fruit never land a player in another destination or the space between. */
    public static void onTeleport(EntityTeleportEvent event) {
        if (!(event instanceof EntityTeleportEvent.EnderPearl) && !(event instanceof EntityTeleportEvent.ChorusFruit)) return;
        Player player = event instanceof EntityTeleportEvent.EnderPearl pearl ? pearl.getPlayer()
                : event.getEntity() instanceof Player pl ? pl : null;
        if (!(player instanceof ServerPlayer p) || !inRift(p) || exempt(p)) return;
        RiftProfileStore store = RiftProfileStore.get(p.getServer());
        if (!allowed((int) Math.floor(event.getTargetX()), (int) Math.floor(event.getTargetZ()), r -> authorized(p, store, r))) {
            event.setCanceled(true);
            p.displayClientMessage(Component.translatable("rifter.isolation.blocked"), true);
        }
    }

    /** No Nether portals out of (or into) the shared rift level. */
    public static void onPortalSpawn(BlockEvent.PortalSpawnEvent event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(RiftWorldgen.LEVEL)) event.setCanceled(true);
    }

    static void check(ServerPlayer p) {
        if (exempt(p) || !p.isAlive()) return;
        RiftSession s = RifterService.session(p);
        if (s.committing) return;
        RiftProfileStore store = RiftProfileStore.get(p.getServer());
        int x = p.getBlockX(), z = p.getBlockZ();
        int region = RiftRegions.indexOf(x, z);
        if (allowed(x, z, r -> authorized(p, store, r))) {
            if (p.onGround() && RiftRegions.distance(x, z, region) <= RiftRegions.BOUND - SAFE_MARGIN) {
                s.safePos = p.position();
                s.safeRegion = region;
            }
            return;
        }
        recover(p, s, store, region);
    }

    static void recover(ServerPlayer p, RiftSession s, RiftProfileStore store, int region) {
        MinecraftServer server = p.getServer();
        ServerLevel rift = server.getLevel(RiftWorldgen.LEVEL);
        long now = p.serverLevel().getGameTime();
        if (p.isPassenger()) p.stopRiding();
        Vec3 to = null;
        ServerLevel level = rift;
        float yaw = p.getYRot();
        if (s.safePos != null && s.safeRegion >= 0 && authorized(p, store, s.safeRegion)
                && RiftRegions.indexOf((int) Math.floor(s.safePos.x), (int) Math.floor(s.safePos.z)) == s.safeRegion) {
            to = s.safePos; // still valid: kept for the next recovery
        } else if (region >= 0 && authorized(p, store, region)) {
            s.safePos = null;
            s.safeRegion = -1;
            to = landing(store, region);
        }
        if (to == null) {
            s.safePos = null;
            s.safeRegion = -1;
            Optional<RifterJournal.ReturnPoint> ret = RifterService.journal(p).returnPoint();
            if (ret.isPresent()) {
                RifterJournal.ReturnPoint rp = ret.get();
                ServerLevel l = server.getLevel(rp.dimension());
                boolean ok = l != null && (!rp.dimension().equals(RiftWorldgen.LEVEL)
                        || allowed((int) Math.floor(rp.x()), (int) Math.floor(rp.z()), r -> authorized(p, store, r)));
                if (ok) {
                    level = l;
                    to = new Vec3(rp.x(), rp.y(), rp.z());
                    yaw = rp.yaw();
                }
            }
        }
        if (to == null) {
            level = server.overworld();
            BlockPos spawn = level.getSharedSpawnPos();
            to = Vec3.atBottomCenterOf(spawn);
        }
        p.teleportTo(level, to.x, to.y, to.z, yaw, p.getXRot());
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        if (now - s.lastRecovery > 40) {
            p.displayClientMessage(Component.translatable("rifter.isolation.recovered"), true);
            RespectCraft.LOGGER.info("Rift isolation: {} brought back from region {} to {} {}", p.getGameProfile().getName(), region,
                    level.dimension().location(), BlockPos.containing(to));
        }
        s.lastRecovery = now;
    }

    @Nullable
    static Vec3 landing(RiftProfileStore store, int region) {
        RiftTerrain t = store.table().terrain(region);
        int[] land = t == null ? null : t.landing();
        return land == null ? null : new Vec3(land[0] + 0.5, land[2] + 1, land[1] + 0.5);
    }
}
