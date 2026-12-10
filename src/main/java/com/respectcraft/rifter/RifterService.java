package com.respectcraft.rifter;

import com.respectcraft.RespectCraft;
import com.respectcraft.network.RifterNetworking;
import com.respectcraft.registry.ModAttachments;
import com.respectcraft.rifter.block.DimensionRifterBlockEntity;
import com.respectcraft.rifter.destination.DestinationCodes;
import com.respectcraft.rifter.destination.DestinationRegistry;
import com.respectcraft.rifter.destination.RifterDestination;
import com.respectcraft.rifter.journal.RifterJournal;
import com.respectcraft.rifter.menu.DimensionRifterMenu;
import com.respectcraft.rifter.requirement.ItemTransaction;
import com.respectcraft.rifter.requirement.RifterRequirement;
import com.respectcraft.rifter.requirement.RifterRequirements;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The only owner of Dimension Rifter gameplay (Phase 1). Server-authoritative: the client sends intents
 * ({@link RifterNetworking.Request}); every action is validated here against the player's open menu, the workstation,
 * range, the operator lock, rate limits, the destination data and its requirements. No world state lives in static
 * fields: sessions are player attachments (never saved), workstation state is the block entity, progress is the journal.
 *
 * <h2>Travel flow</h2>
 * open → choose/enter destination → resolve → authorization check (discovered, unlocked or requirements met, level
 * installed, not here, no cooldown) → claim the workstation → <b>scanning</b> while the target chunks load asynchronously
 * ({@link RifterArrival}) → safe arrival found → <b>access granted</b> → <b>rift opening</b> (5 s) → commit: re-verify
 * everything (player, range, destination, requirements, item plan, arrival still safe) → teleport → confirm the player
 * landed → only then consume ON_TRAVEL/ON_UNLOCK items and write the journal (visited, return point) → <b>rift active</b> →
 * <b>rift closing</b>. Any failure before the commit refuses with a reason and changes nothing (no items, no journal);
 * logout, death, leaving the range, breaking the workstation or a server stop cancel the same way.
 *
 * <h2>Multiplayer</h2>
 * Many players may view one workstation; one operator drives it at a time (lock in the block entity, released on every
 * exit). Requests are handled on the server thread, so two simultaneous requests are ordered and only the first claims
 * the lock. A player runs at most one session. Items never enter the workstation.
 */
public final class RifterService {
    private RifterService() {}

    /** Why a destination can or cannot be travelled to now. Ordinal goes over the network: new values only at the end. */
    public enum Availability { AVAILABLE, LOCKED, UNDISCOVERED, NOT_INSTALLED, PROCEDURAL_PENDING, SEALED, HERE, REQUIREMENT_UNAVAILABLE }

    static final int MIN_SCAN_TICKS = 40;
    static final int AUTHORIZE_TICKS = 30;

    public static void bootstrap() {
        RifterRequirements.bootstrap();
    }

    static RiftSession session(ServerPlayer p) { return p.getData(ModAttachments.RIFTER_SESSION); }

    public static RifterJournal journal(ServerPlayer p) { return p.getData(ModAttachments.RIFTER_JOURNAL); }

    public static void setJournal(ServerPlayer p, RifterJournal j) { p.setData(ModAttachments.RIFTER_JOURNAL, j); }

    static boolean devAllowed(ServerPlayer p) { return RifterConfig.devDestinationsForEveryone() || p.hasPermissions(2); }

    static boolean inRange(ServerPlayer p, BlockPos pos) {
        double r = RifterConfig.interactionRange();
        return p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) <= r * r;
    }

    // ---- open --------------------------------------------------------------------------------------------------------

    public static void open(ServerPlayer player, DimensionRifterBlockEntity be) {
        if (player.isSpectator() || !inRange(player, be.getBlockPos())) return;
        // Opening only plays "interact": it never starts travel.
        if (be.phase().resting() && be.free()) be.setPhase(RifterPhase.INTERACT);
        BlockPos pos = be.getBlockPos();
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new DimensionRifterMenu(id, inv, pos),
                Component.translatable("container.respectcraft.dimension_rifter")), buf -> buf.writeBlockPos(pos));
        sendSnapshot(player, be);
        ResonanceFlow.sendCatalog(player);
    }

    /** Workstation watchdog: whether {@code operator} is online and its session drives the workstation at {@code pos}. */
    public static boolean ownsWorkstation(ServerLevel level, UUID operator, BlockPos pos) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(operator);
        if (p == null) return false;
        RiftSession s = session(p);
        return s.active() && pos.equals(s.workstation) && level.dimension().equals(s.workstationLevel);
    }

    // ---- requests ----------------------------------------------------------------------------------------------------

    public static void handle(ServerPlayer player, RifterNetworking.Request req) {
        if (!(player.containerMenu instanceof DimensionRifterMenu menu) || !menu.matches(req.pos()) || !menu.stillValid(player)) return;
        ServerLevel level = player.serverLevel();
        if (!(level.getBlockEntity(req.pos()) instanceof DimensionRifterBlockEntity be)) return;
        RiftSession s = session(player);
        long now = level.getGameTime();
        // Refreshes (the screen's 5 s poll) have their own budget: sharing the action limiter made a click that followed
        // an automatic refresh within 4 ticks fail with "too fast" (Phase 1.1 fix).
        boolean refresh = req.action() == RifterNetworking.ACTION_REFRESH;
        if (!(refresh ? s.refreshLimiter : s.limiter).allow(now)) {
            if (!refresh) info(player, Component.translatable("rifter.error.too_fast"));
            return;
        }
        switch (req.action()) {
            case RifterNetworking.ACTION_REFRESH -> sendSnapshot(player, be);
            case RifterNetworking.ACTION_TRAVEL -> travel(player, be, req.arg());
            case RifterNetworking.ACTION_RETURN -> returnHome(player, be);
            case RifterNetworking.ACTION_SCAN -> scan(player, be);
            case RifterNetworking.ACTION_AUTHORIZE -> authorize(player, be, req.arg());
            case RifterNetworking.ACTION_FAVORITE -> favorite(player, be, req.arg());
            case RifterNetworking.ACTION_CANCEL -> {
                if (s.active() && be.getBlockPos().equals(s.workstation) && s.stage != RiftSession.Stage.OPENING) {
                    fail(player, s, Component.translatable("rifter.result.cancelled"));
                }
            }
            default -> { }
        }
    }

    /** Material Resonance intents (Phase 2): same menu/workstation/range validation as {@link #handle}. */
    public static void handleResonance(ServerPlayer player, RifterNetworking.ResonanceRequest req) {
        if (!(player.containerMenu instanceof DimensionRifterMenu menu) || !menu.matches(req.pos()) || !menu.stillValid(player)) return;
        ServerLevel level = player.serverLevel();
        if (!(level.getBlockEntity(req.pos()) instanceof DimensionRifterBlockEntity be)) return;
        RiftSession s = session(player);
        long now = level.getGameTime();
        boolean preview = req.action() == RifterNetworking.RESONANCE_PREVIEW;
        if (!(preview ? s.previewLimiter : s.limiter).allow(now)) {
            if (!preview) info(player, Component.translatable("rifter.error.too_fast"));
            return;
        }
        if (preview) ResonanceFlow.preview(player, be, req);
        else if (req.action() == RifterNetworking.RESONANCE_DISCOVER) ResonanceFlow.discover(player, be, req);
    }

    /** Common gate for actions that drive the workstation. Returns an error or null. */
    @Nullable
    static Component gate(ServerPlayer player, DimensionRifterBlockEntity be, RiftSession s) {
        if (s.active()) return Component.translatable("rifter.error.busy_self");
        if (!be.free() && !player.getUUID().equals(be.operator())) return Component.translatable("rifter.error.in_use");
        if (!be.phase().resting() && be.phase() != RifterPhase.INTERACT && be.phase() != RifterPhase.ACCESS_DENIED
                && be.phase() != RifterPhase.ACCESS_GRANTED) return Component.translatable("rifter.error.settling");
        if (!inRange(player, be.getBlockPos())) return Component.translatable("rifter.error.range");
        return null;
    }

    static void begin(ServerPlayer player, DimensionRifterBlockEntity be, RiftSession s, RiftSession.Kind kind) {
        long now = player.serverLevel().getGameTime();
        be.claim(player.getUUID());
        s.kind = kind;
        s.stage = RiftSession.Stage.PREPARING;
        s.stageStart = now;
        s.started = now;
        s.workstation = be.getBlockPos().immutable();
        s.workstationLevel = player.serverLevel().dimension();
        be.setPhase(RifterPhase.SCANNING);
        broadcast(be);
    }

    // ---- travel / return / tether -------------------------------------------------------------------------------------

    static void travel(ServerPlayer player, DimensionRifterBlockEntity be, String rawId) {
        RiftSession s = session(player);
        Component error = gate(player, be, s);
        long now = player.serverLevel().getGameTime();
        if (error == null && now < s.travelReadyAt) error = Component.translatable("rifter.error.cooldown");
        ResourceLocation id = ResourceLocation.tryParse(rawId);
        Optional<RifterDestination> dest = id == null ? Optional.empty() : resolveId(player, id);
        if (error == null && dest.isEmpty()) error = Component.translatable("rifter.error.unknown_destination");
        if (error != null) {
            result(player, RifterNetworking.RESULT_TRAVEL, false, error, rawId);
            return;
        }
        RifterDestination d = dest.get();
        Evaluation ev = evaluate(player, d, journal(player));
        if (ev.availability != Availability.AVAILABLE) {
            denyAnimation(be);
            result(player, RifterNetworking.RESULT_TRAVEL, false, ev.reason, rawId);
            return;
        }
        ServerLevel target = targetLevel(player.getServer(), d);
        Vec3 xz;
        if (d.target() instanceof RifterDestination.ProfileTarget) {
            // Procedural (Phase 2): freeze the profile, give it a region (bookkeeping, nothing generated), pick a landing
            // column from the pure terrain shape. Chunks then load asynchronously like any other destination.
            xz = proceduralLanding(player, d);
            if (xz == null) {
                denyAnimation(be);
                result(player, RifterNetworking.RESULT_TRAVEL, false, Component.translatable(lastLandingError), rawId);
                return;
            }
        } else {
            xz = targetXZ(player, target, d);
        }
        begin(player, be, s, RiftSession.Kind.TRAVEL);
        s.destination = d.id();
        startPreparation(player, s, target, xz);
        result(player, RifterNetworking.RESULT_INFO, true, Component.translatable("rifter.result.preparing", displayName(d)), d.id().toString());
        sendSnapshot(player, be);
    }

    static void returnHome(ServerPlayer player, DimensionRifterBlockEntity be) {
        RiftSession s = session(player);
        Component error = gate(player, be, s);
        long now = player.serverLevel().getGameTime();
        if (error == null && now < s.travelReadyAt) error = Component.translatable("rifter.error.cooldown");
        Optional<RifterJournal.ReturnPoint> point = journal(player).returnPoint();
        ServerLevel target = point.map(p -> player.getServer().getLevel(p.dimension())).orElse(null);
        if (error == null && point.isEmpty()) error = Component.translatable("rifter.error.no_return");
        if (error == null && target == null) error = Component.translatable("rifter.availability.not_installed");
        if (error != null) {
            result(player, RifterNetworking.RESULT_RETURN, false, error, "");
            return;
        }
        begin(player, be, s, RiftSession.Kind.RETURN);
        RifterJournal.ReturnPoint p = point.get();
        startPreparation(player, s, target, new Vec3(p.x(), p.y(), p.z()));
        s.arrivalYaw = p.yaw();
        result(player, RifterNetworking.RESULT_INFO, true, Component.translatable("rifter.result.preparing_return"), "");
        sendSnapshot(player, be);
    }

    /** Dimensional Key use away from a workstation: return rift to the journal's return point. */
    public static boolean beginTether(ServerPlayer player, ItemStack stack) {
        RiftSession s = session(player);
        long now = player.serverLevel().getGameTime();
        Optional<RifterJournal.ReturnPoint> point = journal(player).returnPoint();
        Component error = null;
        if (s.active()) error = Component.translatable("rifter.error.busy_self");
        else if (now < s.tetherReadyAt || player.getCooldowns().isOnCooldown(stack.getItem())) error = Component.translatable("rifter.error.cooldown");
        else if (point.isEmpty()) error = Component.translatable("rifter.error.no_return");
        ServerLevel target = point.map(p -> player.getServer().getLevel(p.dimension())).orElse(null);
        if (error == null && target == null) error = Component.translatable("rifter.availability.not_installed");
        if (error != null) {
            player.displayClientMessage(error, true);
            return false;
        }
        RifterJournal.ReturnPoint p = point.get();
        s.kind = RiftSession.Kind.TETHER;
        s.stage = RiftSession.Stage.PREPARING;
        s.stageStart = now;
        s.started = now;
        s.anchor = player.position();
        s.arrivalYaw = p.yaw();
        startPreparation(player, s, target, new Vec3(p.x(), p.y(), p.z()));
        player.getCooldowns().addCooldown(stack.getItem(), RifterConfig.tetherChargeTicks());
        player.displayClientMessage(Component.translatable("rifter.tether.charging"), true);
        return true;
    }

    static void startPreparation(ServerPlayer player, RiftSession s, ServerLevel target, Vec3 xz) {
        s.targetLevel = target.dimension();
        s.targetXZ = xz;
        s.ticketCenter = new ChunkPos(BlockPos.containing(xz));
        s.ticketOwner = player.getUUID();
        RifterArrival.request(target, s.ticketCenter, s.ticketOwner);
    }

    static Vec3 targetXZ(ServerPlayer player, ServerLevel target, RifterDestination d) {
        RifterDestination.Arrival arrival = arrival(d);
        double x, z;
        if (arrival.mode() == RifterDestination.Arrival.Mode.SPAWN) {
            BlockPos spawn = target.getSharedSpawnPos();
            x = spawn.getX() + 0.5;
            z = spawn.getZ() + 0.5;
        } else {
            boolean scale = !(d.target() instanceof RifterDestination.DimensionTarget dt) || dt.scale();
            double f = scale ? RifterRules.scale(player.level().dimensionType().coordinateScale(), target.dimensionType().coordinateScale()) : 1.0;
            x = player.getX() * f;
            z = player.getZ() * f;
        }
        WorldBorder border = target.getWorldBorder();
        double half = border.getSize() / 2.0;
        x = RifterRules.clampToBorder(x, border.getCenterX(), half, 32);
        z = RifterRules.clampToBorder(z, border.getCenterZ(), half, 32);
        return new Vec3(x, 0, z);
    }

    private static String lastLandingError = "rifter.error.no_safe_arrival";

    /** Region + landing of a procedural destination, or null (reason in {@link #lastLandingError}; server thread only). */
    @Nullable
    static Vec3 proceduralLanding(ServerPlayer player, RifterDestination d) {
        if (!ResonanceFlow.freeze(player, d)) {
            lastLandingError = "rifter.resonance.error.store_full";
            return null;
        }
        com.respectcraft.rifter.worldgen.RiftProfileStore store = com.respectcraft.rifter.worldgen.RiftProfileStore.get(player.getServer());
        int region = store.allocate(d.id().toString(), RifterConfig.maxRegions());
        if (region < 0) {
            lastLandingError = "rifter.error.no_region";
            return null;
        }
        if (!store.usable(d.id().toString())) {
            // Quarantined (save problem or a terrain algorithm this build does not have): never generate new chunks there.
            lastLandingError = "rifter.error.region_quarantined";
            return null;
        }
        com.respectcraft.rifter.worldgen.RiftTerrain terrain = store.table().terrain(region);
        int[] land = terrain == null ? null : terrain.landing();
        if (land == null) {
            lastLandingError = "rifter.error.no_safe_arrival";
            return null;
        }
        return new Vec3(land[0] + 0.5, land[2], land[1] + 0.5);
    }

    static RifterDestination.Arrival arrival(RifterDestination d) {
        if (d.target() instanceof RifterDestination.DimensionTarget dt) return dt.arrival();
        if (d.target() instanceof RifterDestination.WorldForgeTarget wf) return wf.arrival();
        return RifterDestination.Arrival.DEFAULT;
    }

    // ---- scan / authorize / favorite -----------------------------------------------------------------------------------

    static void scan(ServerPlayer player, DimensionRifterBlockEntity be) {
        RiftSession s = session(player);
        Component error = gate(player, be, s);
        if (error == null && !journal(player).canAdd(RespectCraft.id("procedural/probe"), true)) {
            error = Component.translatable("rifter.error.journal_full");
        }
        if (error != null) {
            result(player, RifterNetworking.RESULT_SCAN, false, error, "");
            return;
        }
        begin(player, be, s, RiftSession.Kind.SCAN);
        sendSnapshot(player, be);
    }

    static void finishScan(ServerPlayer player, RiftSession s) {
        RifterJournal j = journal(player);
        long seed = RifterRules.scanSeed(player.serverLevel().getSeed(), player.getUUID().getMostSignificantBits(),
                player.getUUID().getLeastSignificantBits(), j.scans());
        SplittableRandom r = new SplittableRandom(seed);
        List<RifterDestination> candidates = new ArrayList<>();
        boolean dev = devAllowed(player);
        for (RifterDestination d : DestinationRegistry.listed()) {
            if (d.discovery() == RifterDestination.Discovery.SCAN && !j.entry(d.id()).discovered() && (dev || !d.devOnly())) candidates.add(d);
        }
        RifterDestination found;
        if (!candidates.isEmpty() && r.nextInt(100) < RifterConfig.scanFindPercent()) {
            found = candidates.get(r.nextInt(candidates.size()));
        } else {
            long sig = r.nextLong() & DestinationCodes.SEED_MASK;
            found = DestinationRegistry.byCode(DestinationCodes.proceduralCode(sig)).orElseGet(
                    () -> com.respectcraft.rifter.destination.ProceduralSignatures.describe(sig));
        }
        boolean procedural = found.kind() == RifterDestination.Kind.PROCEDURAL;
        if (!j.canAdd(found.id(), procedural)) {
            end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_SCAN, false, Component.translatable("rifter.error.journal_full"), "");
            return;
        }
        boolean known = j.entry(found.id()).discovered();
        if (!ResonanceFlow.freeze(player, found)) {
            end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_SCAN, false, Component.translatable("rifter.resonance.error.store_full"), "");
            return;
        }
        setJournal(player, j.scanned().discover(found.id(), System.currentTimeMillis()));
        Component msg = known ? Component.translatable("rifter.result.scan_known", displayName(found))
                : Component.translatable("rifter.result.scan_found", displayName(found));
        end(player, s, RifterPhase.ACCESS_GRANTED, RifterNetworking.RESULT_SCAN, true, msg, found.id().toString());
    }

    static void authorize(ServerPlayer player, DimensionRifterBlockEntity be, String raw) {
        RiftSession s = session(player);
        long now = player.serverLevel().getGameTime();
        Component error = gate(player, be, s);
        DestinationCodes.Normalized code = DestinationCodes.normalize(raw);
        if (error == null && !s.codeLimiter.allow(now)) error = Component.translatable("rifter.error.code_rate");
        if (error == null && !code.ok()) error = Component.translatable("rifter.code." + code.failure().name().toLowerCase(java.util.Locale.ROOT));
        if (error != null) {
            if (code.failure() != null && be.free()) denyAnimation(be);
            result(player, RifterNetworking.RESULT_AUTHORIZE, false, error, "");
            return;
        }
        begin(player, be, s, RiftSession.Kind.AUTHORIZE);
        s.code = code.code();
        sendSnapshot(player, be);
    }

    static void finishAuthorize(ServerPlayer player, RiftSession s) {
        String code = s.code == null ? "" : s.code;
        Optional<RifterDestination> found = DestinationRegistry.byCode(code).filter(d -> devAllowed(player) || !d.devOnly());
        if (found.isEmpty()) {
            end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_AUTHORIZE, false, Component.translatable("rifter.code.unknown"), "");
            return;
        }
        RifterDestination d = found.get();
        RifterJournal j = journal(player);
        long millis = System.currentTimeMillis();
        boolean procedural = d.kind() == RifterDestination.Kind.PROCEDURAL;
        if (!j.canAdd(d.id(), procedural)) {
            end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_AUTHORIZE, false, Component.translatable("rifter.error.journal_full"), "");
            return;
        }
        if (!ResonanceFlow.freeze(player, d)) {
            end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_AUTHORIZE, false, Component.translatable("rifter.resonance.error.store_full"), "");
            return;
        }
        j = j.coded(d.id(), millis);
        setJournal(player, j);
        String id = d.id().toString();
        if (!d.travelCapable()) {
            // A valid code records the destination even when the Rifter cannot open it yet; it never grants travel.
            Evaluation ev = evaluate(player, d, j);
            end(player, s, RifterPhase.ACCESS_GRANTED, RifterNetworking.RESULT_AUTHORIZE, true,
                    Component.translatable("rifter.result.recorded", displayName(d), ev.reason), id);
            return;
        }
        boolean unlocked = j.entry(d.id()).unlocked();
        RifterRequirement.Check check = RifterRequirement.all(d.requirements(), new RifterRequirement.Context(player, unlocked, j.entry(d.id()).coded()));
        if (!check.available()) {
            end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_AUTHORIZE, false,
                    Component.translatable("rifter.result.denied_unavailable", displayName(d)), id);
            return;
        }
        if (!check.met()) {
            end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_AUTHORIZE, false,
                    Component.translatable("rifter.result.denied", displayName(d), firstUnmet(check)), id);
            return;
        }
        if (!unlocked && consumes(player)) {
            List<RifterRequirement.Cost> costs = ItemTransaction.phase(check.costs(), RifterRequirement.Consume.ON_UNLOCK);
            ItemTransaction.Plan plan = ItemTransaction.plan(player.getInventory(), costs);
            if (!plan.complete() || !ItemTransaction.commit(player.getInventory(), costs, plan)) {
                end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_AUTHORIZE, false,
                        Component.translatable("rifter.result.denied", displayName(d), costs.isEmpty() ? Component.empty()
                                : costs.get(Math.max(0, plan.missingCost())).label()), id);
                return;
            }
        }
        setJournal(player, journal(player).unlock(d.id(), millis));
        end(player, s, RifterPhase.ACCESS_GRANTED, RifterNetworking.RESULT_AUTHORIZE, true,
                Component.translatable("rifter.result.granted", displayName(d)), id);
    }

    static void favorite(ServerPlayer player, DimensionRifterBlockEntity be, String rawId) {
        ResourceLocation id = ResourceLocation.tryParse(rawId);
        Optional<RifterDestination> d = id == null ? Optional.empty() : resolveId(player, id);
        if (d.isEmpty()) return;
        RifterJournal j = journal(player);
        boolean known = j.entry(d.get().id()).discovered() || d.get().discovery() == RifterDestination.Discovery.PUBLIC;
        if (!known || !j.canAdd(d.get().id(), d.get().kind() == RifterDestination.Kind.PROCEDURAL)) return;
        j = j.discover(d.get().id(), System.currentTimeMillis());
        setJournal(player, j.favorite(d.get().id(), !j.entry(d.get().id()).favorite()));
        sendSnapshot(player, be);
    }

    static boolean consumes(ServerPlayer player) {
        return RifterConfig.consumeItems() && !player.getAbilities().instabuild;
    }

    static Component firstUnmet(RifterRequirement.Check check) {
        for (RifterRequirement.Line l : check.lines()) if (!l.met()) return l.text();
        return Component.empty();
    }

    // ---- ticking -------------------------------------------------------------------------------------------------------

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        RiftSession s = session(player);
        if (!s.active() || s.committing) return;
        long now = player.serverLevel().getGameTime();
        long elapsed = now - s.stageStart;
        DimensionRifterBlockEntity be = null;
        if (s.workstation != null) {
            ServerLevel wl = s.workstationLevel == null ? null : player.getServer().getLevel(s.workstationLevel);
            be = wl != null && wl.getBlockEntity(s.workstation) instanceof DimensionRifterBlockEntity b
                    && player.getUUID().equals(b.operator()) ? b : null;
            if (be == null) {
                fail(player, s, Component.translatable("rifter.error.workstation_lost"));
                return;
            }
            if (player.level() != wl || !inRange(player, s.workstation)) {
                fail(player, s, Component.translatable("rifter.error.range"));
                return;
            }
        }
        switch (s.kind) {
            case SCAN -> { if (elapsed >= RifterConfig.scanTicks()) finishScan(player, s); }
            case AUTHORIZE -> { if (elapsed >= AUTHORIZE_TICKS) finishAuthorize(player, s); }
            case RESONANCE -> { if (elapsed >= RifterConfig.scanTicks()) ResonanceFlow.finish(player, s); }
            case TRAVEL, RETURN, TETHER -> tickTravel(player, s, be, now, elapsed);
            default -> s.reset();
        }
    }

    static void tickTravel(ServerPlayer player, RiftSession s, @Nullable DimensionRifterBlockEntity be, long now, long elapsed) {
        ServerLevel target = s.targetLevel == null ? null : player.getServer().getLevel(s.targetLevel);
        if (target == null || s.targetXZ == null || s.ticketCenter == null) {
            fail(player, s, Component.translatable("rifter.availability.not_installed"));
            return;
        }
        boolean tether = s.kind == RiftSession.Kind.TETHER;
        if (tether) {
            if (s.anchor == null || player.position().distanceToSqr(s.anchor) > 2.25) {
                fail(player, s, Component.translatable("rifter.tether.moved"));
                return;
            }
            if ((now - s.started) % 10 == 0) {
                int pct = (int) (100 * RifterRules.progress(now - s.started, RifterConfig.tetherChargeTicks()));
                player.displayClientMessage(Component.translatable("rifter.tether.progress", pct), true);
            }
        }
        switch (s.stage) {
            case PREPARING -> {
                if (elapsed > RifterConfig.prepareTimeoutTicks()) {
                    fail(player, s, Component.translatable("rifter.error.prepare_timeout"));
                    return;
                }
                if ((!tether && elapsed < MIN_SCAN_TICKS) || !RifterArrival.ready(target, s.ticketCenter)) return;
                BlockPos feet = findArrival(player, s, target);
                if (feet == null) {
                    fail(player, s, Component.translatable("rifter.error.no_safe_arrival"));
                    return;
                }
                s.arrival = Vec3.atBottomCenterOf(feet);
                s.stage = tether ? RiftSession.Stage.OPENING : RiftSession.Stage.GRANTED;
                s.stageStart = now;
                if (be != null) be.setPhase(RifterPhase.ACCESS_GRANTED, -1, false);
                sendSnapshotIfViewing(player);
            }
            case GRANTED -> {
                if (elapsed >= RifterPhase.ACCESS_GRANTED.ticks()) {
                    s.stage = RiftSession.Stage.OPENING;
                    s.stageStart = now;
                    if (be != null) be.setPhase(RifterPhase.RIFT_OPENING);
                    sendSnapshotIfViewing(player);
                }
            }
            case OPENING -> {
                boolean done = tether ? now - s.started >= RifterConfig.tetherChargeTicks() : elapsed >= RifterPhase.RIFT_OPENING.ticks();
                if (done) commit(player, s, be, target);
            }
            default -> { }
        }
    }

    @Nullable
    static BlockPos findArrival(ServerPlayer player, RiftSession s, ServerLevel target) {
        int x = (int) Math.floor(s.targetXZ.x), z = (int) Math.floor(s.targetXZ.z);
        if (s.kind == RiftSession.Kind.TRAVEL) {
            RifterDestination d = s.destination == null ? null : DestinationRegistry.byId(s.destination).orElse(null);
            if (d != null && d.target() instanceof RifterDestination.ProfileTarget) {
                return RifterArrival.find(target, x, z, new RifterDestination.Arrival(RifterDestination.Arrival.Mode.CAVERN,
                        Math.min(target.getMaxBuildHeight() - 2, (int) s.targetXZ.y + 4), 12));
            }
            return d == null ? null : RifterArrival.find(target, x, z, arrival(d));
        }
        // Return/tether: the exact point the player left from, else the nearest safe spot around it.
        BlockPos exact = BlockPos.containing(s.targetXZ.x, s.targetXZ.y, s.targetXZ.z);
        LevelChunk chunk = target.getChunkSource().getChunkNow(exact.getX() >> 4, exact.getZ() >> 4);
        if (chunk != null && exact.getY() > target.getMinBuildHeight() && exact.getY() < target.getMaxBuildHeight() - 1
                && RifterArrival.safe(chunk, exact)) return exact;
        return RifterArrival.find(target, x, z, new RifterDestination.Arrival(RifterDestination.Arrival.Mode.CAVERN,
                Math.min(target.getMaxBuildHeight() - 2, exact.getY() + 8), 8));
    }

    /** The irreversible step. Re-verifies everything, teleports, confirms, then consumes and records. */
    static void commit(ServerPlayer player, RiftSession s, @Nullable DimensionRifterBlockEntity be, ServerLevel target) {
        RifterDestination d = null;
        List<RifterRequirement.Cost> costs = List.of();
        ItemTransaction.Plan plan = ItemTransaction.Plan.EMPTY;
        RifterJournal j = journal(player);
        if (s.kind == RiftSession.Kind.TRAVEL) {
            d = s.destination == null ? null : resolveId(player, s.destination).orElse(null);
            if (d == null) {
                fail(player, s, Component.translatable("rifter.error.unknown_destination"));
                return;
            }
            Evaluation ev = evaluate(player, d, j);
            if (ev.availability != Availability.AVAILABLE) {
                fail(player, s, ev.reason);
                return;
            }
            if (consumes(player)) {
                costs = new ArrayList<>(ItemTransaction.phase(ev.check.costs(), RifterRequirement.Consume.ON_TRAVEL));
                if (!j.entry(d.id()).unlocked()) costs.addAll(ItemTransaction.phase(ev.check.costs(), RifterRequirement.Consume.ON_UNLOCK));
                plan = ItemTransaction.plan(player.getInventory(), costs);
                if (!plan.complete()) {
                    fail(player, s, Component.translatable("rifter.error.requirements_changed"));
                    return;
                }
            }
        }
        Vec3 arrival = s.arrival;
        LevelChunk chunk = arrival == null ? null : target.getChunkSource().getChunkNow((int) Math.floor(arrival.x) >> 4, (int) Math.floor(arrival.z) >> 4);
        if (arrival == null || chunk == null || !RifterArrival.safe(chunk, BlockPos.containing(arrival))) {
            fail(player, s, Component.translatable("rifter.error.no_safe_arrival"));
            return;
        }
        if (!player.isAlive() || player.isSleeping() || player.isPassenger()) {
            fail(player, s, Component.translatable("rifter.error.cannot_travel_now"));
            return;
        }
        ServerLevel origin = player.serverLevel();
        RifterJournal.ReturnPoint from = new RifterJournal.ReturnPoint(origin.dimension(), player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot(), System.currentTimeMillis());
        float yaw = s.kind == RiftSession.Kind.TRAVEL ? player.getYRot() : s.arrivalYaw;
        BlockPos workstation = s.workstation;
        s.committing = true;
        try {
            player.closeContainer();
            player.teleportTo(target, arrival.x, arrival.y, arrival.z, yaw, player.getXRot());
        } finally {
            s.committing = false;
        }
        boolean landed = player.level() == target && player.position().distanceToSqr(arrival) < 4.0;
        if (!landed) {
            RespectCraft.LOGGER.warn("Rifter teleport of {} to {} did not land (now in {} at {})", player.getGameProfile().getName(),
                    target.dimension().location(), player.level().dimension().location(), player.blockPosition());
            fail(player, s, Component.translatable("rifter.error.teleport_failed"));
            return;
        }
        player.resetFallDistance();
        if (!plan.empty() && !ItemTransaction.commit(player.getInventory(), costs, plan)) {
            // Same tick, same inventory object: cannot happen unless another mod edits inventories on teleport. Logged.
            RespectCraft.LOGGER.warn("Rifter: travel costs of {} could not be committed after landing", player.getGameProfile().getName());
        }
        long millis = System.currentTimeMillis();
        RifterJournal next = journal(player).withReturn(from);
        if (d != null) next = next.discover(d.id(), millis).unlock(d.id(), millis).visit(d.id(), millis);
        setJournal(player, next);
        long now = target.getGameTime();
        s.travelReadyAt = now + RifterConfig.travelCooldownTicks();
        if (s.kind == RiftSession.Kind.TETHER) {
            s.tetherReadyAt = now + RifterConfig.tetherCooldownTicks();
            player.getCooldowns().addCooldown(DimensionRifter.DIMENSIONAL_KEY.get(), RifterConfig.tetherCooldownTicks());
        }
        RifterPresentationEvent event = new RifterPresentationEvent.TravelCompleted(origin, workstation, player, d);
        int kind = s.kind == RiftSession.Kind.TRAVEL ? RifterNetworking.RESULT_TRAVEL : RifterNetworking.RESULT_RETURN;
        Component msg = d != null ? Component.translatable("rifter.result.arrived", displayName(d)) : Component.translatable("rifter.result.returned");
        String id = d == null ? "" : d.id().toString();
        releaseTicket(player.getServer(), s);
        if (be != null) {
            be.release(player.getUUID());
            be.setPhase(RifterPhase.RIFT_ACTIVE, RifterConfig.riftActiveTicks(), false);
            broadcast(be);
        }
        s.reset();
        NeoForge.EVENT_BUS.post(event);
        result(player, kind, true, msg, id);
        player.displayClientMessage(msg, true);
    }

    // ---- endings -------------------------------------------------------------------------------------------------------

    static void releaseTicket(MinecraftServer server, RiftSession s) {
        if (s.targetLevel != null && s.ticketCenter != null && s.ticketOwner != null) {
            ServerLevel level = server.getLevel(s.targetLevel);
            if (level != null) RifterArrival.release(level, s.ticketCenter, s.ticketOwner);
        }
    }

    @Nullable
    static DimensionRifterBlockEntity workstation(MinecraftServer server, RiftSession s) {
        if (s.workstation == null || s.workstationLevel == null) return null;
        ServerLevel level = server.getLevel(s.workstationLevel);
        return level != null && level.isLoaded(s.workstation) && level.getBlockEntity(s.workstation) instanceof DimensionRifterBlockEntity be ? be : null;
    }

    /** Ends a scan/authorize session with a result phase on the workstation. */
    static void end(ServerPlayer player, RiftSession s, RifterPhase phase, int kind, boolean ok, Component message, String id) {
        DimensionRifterBlockEntity be = workstation(player.getServer(), s);
        releaseTicket(player.getServer(), s);
        if (be != null) {
            be.release(player.getUUID());
            be.setPhase(phase);
            broadcast(be);
        }
        s.reset();
        result(player, kind, ok, message, id);
        if (be != null) sendSnapshot(player, be);
    }

    /** Refusal/cancellation before the commit: nothing consumed, nothing recorded. */
    static void fail(ServerPlayer player, RiftSession s, Component reason) {
        DimensionRifterBlockEntity be = workstation(player.getServer(), s);
        RiftSession.Kind kind = s.kind;
        boolean opening = s.stage == RiftSession.Stage.OPENING;
        releaseTicket(player.getServer(), s);
        if (be != null && player.getUUID().equals(be.operator())) {
            be.release(player.getUUID());
            be.setPhase(opening ? RifterPhase.RIFT_CLOSING : RifterPhase.ACCESS_DENIED);
            broadcast(be);
        }
        s.reset();
        int resultKind = switch (kind) {
            case SCAN -> RifterNetworking.RESULT_SCAN;
            case AUTHORIZE -> RifterNetworking.RESULT_AUTHORIZE;
            case RESONANCE -> RifterNetworking.RESULT_RESONANCE;
            case RETURN, TETHER -> RifterNetworking.RESULT_RETURN;
            default -> RifterNetworking.RESULT_TRAVEL;
        };
        if (player.connection != null) {
            result(player, resultKind, false, reason, "");
            // The screen shows the result; without a usable screen (tether, workstation broken, menu closed) the
            // reason goes to the action bar so the operator always learns why the rift stopped (Phase 1.1).
            boolean screen = player.containerMenu instanceof DimensionRifterMenu m && m.stillValid(player);
            if (kind == RiftSession.Kind.TETHER || !screen) player.displayClientMessage(reason, true);
        }
    }

    static void cancel(ServerPlayer player, String why) {
        RiftSession s = session(player);
        if (s.active() && !s.committing) fail(player, s, Component.translatable(why));
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) cancel(p, "rifter.result.cancelled");
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) cancel(p, "rifter.result.cancelled");
    }

    /**
     * {@code /stop} can disconnect players without {@code PlayerLoggedOutEvent} (Stage 4.10.2): end every session here
     * (tickets released, workstation phases closed before the final save). Nothing is consumed or recorded.
     */
    public static void onServerStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        for (ServerPlayer p : List.copyOf(event.getServer().getPlayerList().getPlayers())) cancel(p, "rifter.result.cancelled");
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) cancel(p, "rifter.result.cancelled");
    }

    static void denyAnimation(DimensionRifterBlockEntity be) {
        if (be.free() && (be.phase().resting() || be.phase() == RifterPhase.INTERACT)) be.setPhase(RifterPhase.ACCESS_DENIED);
    }

    // ---- evaluation and snapshots --------------------------------------------------------------------------------------

    record Evaluation(Availability availability, Component reason, RifterRequirement.Check check) {}

    static Optional<RifterDestination> resolveId(ServerPlayer player, ResourceLocation id) {
        return DestinationRegistry.byId(id).filter(d -> devAllowed(player) || !d.devOnly());
    }

    @Nullable
    static ServerLevel targetLevel(MinecraftServer server, RifterDestination d) {
        if (d.target() instanceof RifterDestination.DimensionTarget dt) return server.getLevel(dt.dimension());
        if (d.target() instanceof RifterDestination.WorldForgeTarget wf) return server.getLevel(wf.dimension());
        if (d.target() instanceof RifterDestination.ProfileTarget) return server.getLevel(com.respectcraft.rifter.worldgen.RiftWorldgen.LEVEL);
        return null;
    }

    static boolean discovered(RifterDestination d, RifterJournal j) {
        return d.discovery() == RifterDestination.Discovery.PUBLIC || j.entry(d.id()).discovered();
    }

    static Evaluation evaluate(ServerPlayer player, RifterDestination d, RifterJournal j) {
        RifterRequirement.Check empty = new RifterRequirement.Check(true, true, List.of(), List.of());
        if (!discovered(d, j)) return new Evaluation(Availability.UNDISCOVERED, Component.translatable("rifter.availability.undiscovered"), empty);
        if (d.target() instanceof RifterDestination.ProfileTarget pt) {
            com.respectcraft.rifter.resonance.GenerationProfile prof = pt.profile();
            String travel = RifterConfig.proceduralTravel();
            if (prof.provider().isEmpty()) {
                return new Evaluation(Availability.PROCEDURAL_PENDING, Component.translatable("rifter.availability.profile_only"), empty);
            }
            if (!com.respectcraft.rifter.resonance.ResonanceResolver.NATIVE_PROVIDER.equals(prof.provider())
                    || prof.version() > com.respectcraft.rifter.resonance.GenerationProfile.VERSION) {
                return new Evaluation(Availability.PROCEDURAL_PENDING, Component.translatable("rifter.availability.provider_missing", prof.provider()), empty);
            }
            if (travel.equals("disabled") || (travel.equals("operators") && !player.hasPermissions(2))) {
                return new Evaluation(Availability.PROCEDURAL_PENDING, Component.translatable("rifter.availability.procedural_disabled"), empty);
            }
            if (pt.stored() && pt.region() >= 0 && !com.respectcraft.rifter.worldgen.RiftProfileStore.get(player.getServer()).usable(d.id().toString())) {
                return new Evaluation(Availability.PROCEDURAL_PENDING, Component.translatable("rifter.error.region_quarantined"), empty);
            }
        }
        if (d.target() instanceof RifterDestination.SealedTarget sealed) {
            return new Evaluation(Availability.SEALED, Component.translatable(sealed.reason()), empty);
        }
        ServerLevel level = targetLevel(player.getServer(), d);
        if (level == null) {
            String key = d.target() instanceof RifterDestination.WorldForgeTarget ? "rifter.availability.worldforge_missing"
                    : "rifter.availability.not_installed";
            return new Evaluation(Availability.NOT_INSTALLED, Component.translatable(key), empty);
        }
        RifterJournal.Entry entry = j.entry(d.id());
        RifterRequirement.Check check = RifterRequirement.all(d.requirements(), new RifterRequirement.Context(player, entry.unlocked(), entry.coded()));
        if (d.target() instanceof RifterDestination.ProfileTarget pt) {
            // Regions share one level: "here" only inside this destination's own region.
            if (player.level().dimension().equals(level.dimension()) && pt.region() >= 0
                    && com.respectcraft.rifter.worldgen.RiftRegions.indexOf(player.getBlockX(), player.getBlockZ()) == pt.region()) {
                return new Evaluation(Availability.HERE, Component.translatable("rifter.availability.here"), check);
            }
        } else if (player.level().dimension().equals(level.dimension()) && arrival(d).mode() != RifterDestination.Arrival.Mode.SPAWN) {
            // Same dimension: a scaled arrival would land where the player stands; only spawn-mode routes make sense.
            return new Evaluation(Availability.HERE, Component.translatable("rifter.availability.here"), check);
        }
        if (!check.available()) return new Evaluation(Availability.REQUIREMENT_UNAVAILABLE, Component.translatable("rifter.availability.requirement_unavailable"), check);
        if (!check.met()) return new Evaluation(Availability.LOCKED, Component.translatable("rifter.availability.locked", firstUnmet(check)), check);
        return new Evaluation(Availability.AVAILABLE, Component.translatable("rifter.availability.available"), check);
    }

    public static Component displayName(RifterDestination d) {
        String n = d.display().name();
        return n.startsWith("literal:") ? Component.literal(n.substring(8)) : Component.translatable(n);
    }

    public static Component dimensionName(ResourceKey<Level> key) {
        ResourceLocation id = key.location();
        return Component.translatableWithFallback("rifter.dimension." + id.getNamespace() + "." + id.getPath().replace('/', '.'), id.toString());
    }

    static Component opt(Optional<String> key) { return key.<Component>map(Component::translatable).orElse(Component.empty()); }

    public static RifterNetworking.Snapshot snapshot(ServerPlayer player, DimensionRifterBlockEntity be) {
        RifterJournal j = journal(player);
        RiftSession s = session(player);
        boolean dev = devAllowed(player);
        List<RifterNetworking.View> views = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int masked = 0;
        for (RifterDestination d : DestinationRegistry.listed()) {
            if (d.devOnly() && !dev) continue;
            seen.add(d.id().toString());
            if (!discovered(d, j)) {
                if (d.secret()) continue; // secrets never reach the client before discovery
                views.add(new RifterNetworking.View("masked:" + (masked++), d.kind().ordinal(), RifterNetworking.F_MASKED,
                        Component.translatable("rifter.signal.unresolved"), Component.translatable("rifter.signal.description"),
                        "destinations/unknown", "backgrounds/observatory", "", Availability.UNDISCOVERED.ordinal(),
                        Component.translatable(d.discovery() == RifterDestination.Discovery.SCAN ? "rifter.availability.undiscovered_scan"
                                : "rifter.availability.undiscovered"), List.of(), Component.empty(), Component.empty(),
                        Component.empty(), Component.empty(), -1, -1, 0, 0, "", List.of()));
                continue;
            }
            views.add(view(player, d, j, dev));
        }
        for (String key : j.entries().keySet()) {
            if (seen.contains(key)) continue;
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id == null) continue;
            Optional<RifterDestination> d = resolveId(player, id);
            // Phase 1 journal signatures were never saved anywhere: freeze them into the world registry the first time
            // their owner opens a Rifter (bounded by the journal), so they can no longer drift with datapack changes.
            if (d.isPresent() && d.get().target() instanceof RifterDestination.ProfileTarget pt && !pt.stored() && ResonanceFlow.freeze(player, d.get())) {
                d = resolveId(player, id);
            }
            d.ifPresent(x -> views.add(view(player, x, j, dev)));
        }
        Optional<RifterJournal.ReturnPoint> ret = j.returnPoint();
        Component returnLabel = ret.map(p -> dimensionName(p.dimension())).orElse(Component.empty());
        int status = be.free() ? 0 : player.getUUID().equals(be.operator()) ? 1 : 2;
        boolean cooldown = player.serverLevel().getGameTime() < s.travelReadyAt;
        return new RifterNetworking.Snapshot(be.getBlockPos(), dimensionName(player.level().dimension()), returnLabel,
                ret.isPresent() && player.getServer().getLevel(ret.get().dimension()) != null, status, s.kind.ordinal(),
                s.stage.ordinal(), stageTicks(s), s.destination == null ? "" : s.destination.toString(), cooldown, j.scans(), List.copyOf(views));
    }

    static int stageTicks(RiftSession s) {
        return switch (s.kind) {
            case SCAN, RESONANCE -> RifterConfig.scanTicks();
            case AUTHORIZE -> AUTHORIZE_TICKS;
            case TRAVEL, RETURN -> switch (s.stage) {
                case GRANTED -> RifterPhase.ACCESS_GRANTED.ticks();
                case OPENING -> RifterPhase.RIFT_OPENING.ticks();
                default -> -1;
            };
            default -> -1;
        };
    }

    static RifterNetworking.View view(ServerPlayer player, RifterDestination d, RifterJournal j, boolean dev) {
        RifterJournal.Entry e = j.entry(d.id());
        Evaluation ev = evaluate(player, d, j);
        int flags = RifterNetworking.F_DISCOVERED;
        if (e.unlocked()) flags |= RifterNetworking.F_UNLOCKED;
        if (e.visited()) flags |= RifterNetworking.F_VISITED;
        if (e.favorite()) flags |= RifterNetworking.F_FAVORITE;
        if (d.secret()) flags |= RifterNetworking.F_SECRET;
        if (d.devOnly()) flags |= RifterNetworking.F_DEV;
        if (ev.availability == Availability.HERE) flags |= RifterNetworking.F_HERE;
        if (d.kind() == RifterDestination.Kind.PROCEDURAL) flags |= RifterNetworking.F_PROCEDURAL;
        List<RifterNetworking.Req> reqs = new ArrayList<>();
        for (RifterRequirement.Line l : ev.check.lines()) reqs.add(new RifterNetworking.Req(l.text(), !l.available() ? 2 : l.met() ? 1 : 0));
        String keyItem = "";
        for (RifterRequirement r : d.requirements()) {
            if (r instanceof RifterRequirements.ItemReq item) {
                keyItem = BuiltInRegistries.ITEM.getKey(item.item()).toString();
                break;
            }
        }
        RifterDestination.Environment env = d.environment();
        String code = d.codes().isEmpty() ? "" : DestinationCodes.display(d.codes().get(0));
        return new RifterNetworking.View(d.id().toString(), d.kind().ordinal(), flags, displayName(d),
                d.display().description().isEmpty() ? Component.empty() : Component.translatable(d.display().description()),
                d.display().art(), d.display().sky(), code, ev.availability.ordinal(), ev.reason, List.copyOf(reqs),
                opt(env.temperature()), opt(env.gravity()), opt(env.atmosphere()), opt(env.summary()),
                env.stability().orElse(-1), env.danger().orElse(-1), e.visits(), e.discoveredAt(), keyItem,
                d.target() instanceof RifterDestination.ProfileTarget pt ? ResonanceFlow.details(d, pt) : List.of());
    }

    public static void sendSnapshot(ServerPlayer player, DimensionRifterBlockEntity be) {
        RifterNetworking.send(player, snapshot(player, be));
    }

    static void sendSnapshotIfViewing(ServerPlayer player) {
        if (player.containerMenu instanceof DimensionRifterMenu menu
                && player.level().getBlockEntity(menu.pos()) instanceof DimensionRifterBlockEntity be) sendSnapshot(player, be);
    }

    /** Refreshes every player viewing this workstation (operator status changed). Player list only, no world scan. */
    static void broadcast(DimensionRifterBlockEntity be) {
        if (!(be.getLevel() instanceof ServerLevel level)) return;
        for (ServerPlayer p : level.players()) {
            if (p.containerMenu instanceof DimensionRifterMenu menu && menu.matches(be.getBlockPos())) sendSnapshot(p, be);
        }
    }

    static void result(ServerPlayer player, int kind, boolean ok, Component message, String id) {
        RifterNetworking.send(player, new RifterNetworking.Result(kind, ok, message, id));
    }

    static void info(ServerPlayer player, Component message) {
        result(player, RifterNetworking.RESULT_INFO, false, message, "");
    }
}
