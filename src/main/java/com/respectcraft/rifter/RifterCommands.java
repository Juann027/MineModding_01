package com.respectcraft.rifter;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.respectcraft.rifter.block.DimensionRifterBlock;
import com.respectcraft.rifter.block.DimensionRifterBlockEntity;
import com.respectcraft.rifter.destination.DestinationCodes;
import com.respectcraft.rifter.destination.DestinationRegistry;
import com.respectcraft.rifter.destination.RifterDestination;
import com.respectcraft.rifter.journal.RifterJournal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

/**
 * {@code /respectcraft rifter} (Dimension Rifter Phase 1, permission 2): animation preview, destination catalog checks,
 * code resolution, journal inspection/editing and a placement/break check used by the smoke test. Admin and development
 * only; nothing here is needed to play.
 */
public final class RifterCommands {
    private RifterCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("rifter")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("anim")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("phase", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                java.util.Arrays.stream(RifterPhase.values()).map(RifterPhase::clip), b))
                                        .executes(RifterCommands::anim))))
                .then(Commands.literal("check").executes(RifterCommands::check))
                .then(Commands.literal("codes").executes(RifterCommands::codes))
                .then(Commands.literal("resolve")
                        .then(Commands.argument("code", StringArgumentType.greedyString()).executes(RifterCommands::resolve)))
                .then(Commands.literal("verify")
                        .executes(c -> verify(c, null))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> verify(c, BlockPosArgument.getLoadedBlockPos(c, "pos")))))
                .then(Commands.literal("resonance")
                        .then(Commands.literal("catalog").executes(RifterCommands::resonanceCatalog))
                        .then(Commands.literal("profiles").executes(RifterCommands::resonanceProfiles))
                        .then(Commands.literal("preview")
                                .then(Commands.argument("seed", StringArgumentType.word())
                                        .executes(c -> resonancePreview(c, ""))
                                        .then(Commands.argument("materials", StringArgumentType.greedyString())
                                                .executes(c -> resonancePreview(c, StringArgumentType.getString(c, "materials"))))))
                        .then(Commands.literal("probe")
                                .then(Commands.argument("seed", StringArgumentType.word())
                                        .executes(c -> resonanceProbe(c, ""))
                                        .then(Commands.argument("materials", StringArgumentType.greedyString())
                                                .executes(c -> resonanceProbe(c, StringArgumentType.getString(c, "materials"))))))
                        .then(Commands.literal("survey")
                                .then(Commands.argument("samples", com.mojang.brigadier.arguments.IntegerArgumentType.integer(8, 512))
                                        .then(Commands.argument("materials", StringArgumentType.greedyString())
                                                .executes(c -> resonanceSurvey(c, StringArgumentType.getString(c, "materials"))))))
                        .then(Commands.literal("census")
                                .then(Commands.argument("radius", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 4))
                                        .then(Commands.argument("code", StringArgumentType.greedyString()).executes(RifterCommands::resonanceCensus))))
                        .then(Commands.literal("visit")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("code", StringArgumentType.greedyString()).executes(RifterCommands::resonanceVisit)))))
                .then(Commands.literal("regions")
                        .executes(RifterCommands::regions)
                        .then(Commands.literal("list").executes(RifterCommands::regionsList)))
                .then(Commands.literal("isolation")
                        .then(Commands.argument("player", EntityArgument.player()).executes(RifterCommands::isolation)))
                .then(Commands.literal("journal")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.literal("show").executes(RifterCommands::journalShow))
                                .then(Commands.literal("clear").executes(RifterCommands::journalClear))
                                .then(Commands.literal("discover")
                                        .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(RifterCommands::suggestIds)
                                                .executes(c -> journalEdit(c, false))))
                                .then(Commands.literal("unlock")
                                        .then(Commands.argument("id", ResourceLocationArgument.id()).suggests(RifterCommands::suggestIds)
                                                .executes(c -> journalEdit(c, true))))));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestIds(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggestResource(DestinationRegistry.listed().stream().map(RifterDestination::id), b);
    }

    /** Preview any of the nine clips on a workstation (loops end by themselves). Refused while someone operates it. */
    private static int anim(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        ServerLevel level = c.getSource().getLevel();
        BlockState at = level.getBlockState(pos);
        BlockPos lower = at.is(DimensionRifter.BLOCK.get()) ? DimensionRifterBlock.lowerPos(at, pos) : pos;
        RifterPhase phase = RifterPhase.byClip(StringArgumentType.getString(c, "phase").toLowerCase(Locale.ROOT));
        if (!(level.getBlockEntity(lower) instanceof DimensionRifterBlockEntity be)) {
            c.getSource().sendFailure(Component.literal("No Dimension Rifter at " + pos.toShortString()));
            return 0;
        }
        if (phase == null) {
            c.getSource().sendFailure(Component.literal("Unknown phase. Use one of: dormant, idle, interact, scanning, access_granted, "
                    + "access_denied, rift_opening, rift_active, rift_closing"));
            return 0;
        }
        if (!be.free()) {
            c.getSource().sendFailure(Component.literal("The Rifter is being operated; preview refused"));
            return 0;
        }
        be.setPhase(phase, -1, true);
        c.getSource().sendSuccess(() -> Component.literal("Rifter at " + lower.toShortString() + " previewing " + phase.clip()
                + " (" + phase.animation() + ")"), true);
        return 1;
    }

    /** Catalog health: loaded/invalid files, unique codes, target levels present on this server. */
    private static int check(CommandContext<CommandSourceStack> c) {
        DestinationRegistry.Catalog cat = DestinationRegistry.catalog();
        var server = c.getSource().getServer();
        int missing = 0, travel = 0;
        List<String> lines = new ArrayList<>();
        for (RifterDestination d : DestinationRegistry.listed()) {
            String state;
            if (d.target() instanceof RifterDestination.DimensionTarget dt) {
                boolean ok = server.getLevel(dt.dimension()) != null;
                state = ok ? "travel" : "MISSING LEVEL " + dt.dimension().location();
                if (ok) travel++; else missing++;
            } else if (d.target() instanceof RifterDestination.WorldForgeTarget wf) {
                boolean ok = server.getLevel(wf.dimension()) != null;
                state = ok ? "worldforge export present" : "worldforge export not installed (" + wf.exportId() + ")";
                if (ok) travel++;
            } else {
                state = d.target().type();
            }
            lines.add("  " + d.id() + " [" + d.kind().name().toLowerCase(Locale.ROOT) + ", " + d.discovery().name().toLowerCase(Locale.ROOT)
                    + (d.devOnly() ? ", dev" : "") + "] " + state);
        }
        for (String l : lines) c.getSource().sendSystemMessage(Component.literal(l));
        for (String e : cat.errors()) c.getSource().sendSystemMessage(Component.literal("  invalid: " + e));
        int total = cat.byId().size(), invalid = cat.errors().size();
        int finalMissing = missing, finalTravel = travel;
        String verdict = invalid == 0 && missing == 0 ? "OK" : "PROBLEMS";
        c.getSource().sendSuccess(() -> Component.literal("Rifter destinations: " + total + " loaded, " + invalid + " invalid, "
                + finalTravel + " travel-capable, " + finalMissing + " missing levels, " + cat.byCode().size() + " codes: " + verdict), false);
        return invalid == 0 && missing == 0 ? 1 : 0;
    }

    private static int codes(CommandContext<CommandSourceStack> c) {
        for (var e : DestinationRegistry.catalog().byCode().entrySet()) {
            c.getSource().sendSystemMessage(Component.literal("  " + DestinationCodes.display(e.getKey()) + " -> " + e.getValue()));
        }
        c.getSource().sendSystemMessage(Component.literal("  PRC-XXXX-XXXX -> procedural signature (checksum " + "verified)"));
        return DestinationRegistry.catalog().byCode().size();
    }

    private static int resolve(CommandContext<CommandSourceStack> c) {
        String raw = StringArgumentType.getString(c, "code");
        DestinationCodes.Normalized n = DestinationCodes.normalize(raw);
        if (!n.ok()) {
            c.getSource().sendFailure(Component.literal("Code refused: " + n.failure().name().toLowerCase(Locale.ROOT)));
            return 0;
        }
        Optional<RifterDestination> d = DestinationRegistry.byCode(n.code());
        if (d.isEmpty()) {
            c.getSource().sendFailure(Component.literal(DestinationCodes.display(n.code()) + ": no destination (unknown)"));
            return 0;
        }
        RifterDestination dest = d.get();
        c.getSource().sendSuccess(() -> Component.literal(DestinationCodes.display(n.code()) + " -> " + dest.id() + " (")
                .append(RifterService.displayName(dest)).append(", " + dest.kind().name().toLowerCase(Locale.ROOT) + ", target "
                        + dest.target().type() + ")"), false);
        return 1;
    }

    /**
     * Placement and break check without a player: places a workstation (default: above the world spawn, in the always
     * loaded spawn area, high in the air), checks both halves and the single block entity, breaks the upper half and
     * counts the drops (must be exactly one item), then does the same breaking the lower half. Cleans up after itself.
     */
    private static int verify(CommandContext<CommandSourceStack> c, BlockPos at) {
        ServerLevel level = c.getSource().getLevel();
        BlockPos base = at != null ? at : level.getSharedSpawnPos().atY(Math.min(level.getMaxBuildHeight() - 4, 300));
        List<String> problems = new ArrayList<>();
        for (boolean breakUpper : new boolean[]{true, false}) {
            BlockPos lower = base, upper = base.above();
            if (!level.isLoaded(lower) || !level.isLoaded(upper)) {
                c.getSource().sendFailure(Component.literal("Rifter verify: position not loaded"));
                return 0;
            }
            level.setBlock(lower, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(upper, Blocks.AIR.defaultBlockState(), 3);
            BlockState state = DimensionRifter.BLOCK.get().defaultBlockState().setValue(DimensionRifterBlock.FACING, Direction.NORTH);
            level.setBlock(lower, state.setValue(DimensionRifterBlock.HALF, DoubleBlockHalf.LOWER), 3);
            level.setBlock(upper, state.setValue(DimensionRifterBlock.HALF, DoubleBlockHalf.UPPER), 3);
            if (!level.getBlockState(lower).is(DimensionRifter.BLOCK.get()) || !level.getBlockState(upper).is(DimensionRifter.BLOCK.get())) {
                problems.add("halves not placed");
            }
            if (!(level.getBlockEntity(lower) instanceof DimensionRifterBlockEntity)) problems.add("lower half has no block entity");
            if (level.getBlockEntity(upper) != null) problems.add("upper half has a block entity");
            AABB box = new AABB(lower).inflate(2, 3, 2);
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) e.discard();
            level.destroyBlock(breakUpper ? upper : lower, true);
            int drops = 0;
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) {
                if (e.getItem().is(DimensionRifter.ITEM.get())) drops += e.getItem().getCount();
                e.discard();
            }
            String which = breakUpper ? "upper" : "lower";
            if (drops != 1) problems.add("breaking the " + which + " half dropped " + drops + " items (expected 1)");
            if (!level.getBlockState(lower).isAir() || !level.getBlockState(upper).isAir()) problems.add("orphan half after breaking the " + which);
            if (level.getBlockEntity(lower) != null) problems.add("block entity left after breaking the " + which);
        }
        // Phase 1.1 regression: player breaks through the real survival flow (tool check, playerWillDestroy, loot).
        net.neoforged.neoforge.common.util.FakePlayer fake = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        fake.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        for (int mode = 0; mode < 4; mode++) {
            boolean breakUpper = mode < 2, pickaxe = (mode & 1) == 1;
            BlockPos lower = base, upper = base.above();
            BlockState state = DimensionRifter.BLOCK.get().defaultBlockState().setValue(DimensionRifterBlock.FACING, Direction.NORTH);
            level.setBlock(lower, state.setValue(DimensionRifterBlock.HALF, DoubleBlockHalf.LOWER), 3);
            level.setBlock(upper, state.setValue(DimensionRifterBlock.HALF, DoubleBlockHalf.UPPER), 3);
            AABB box = new AABB(lower).inflate(2, 3, 2);
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) e.discard();
            fake.setPos(lower.getX() + 0.5, lower.getY() + 2.0, lower.getZ() - 1.5);
            fake.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    pickaxe ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE) : net.minecraft.world.item.ItemStack.EMPTY);
            fake.gameMode.destroyBlock(breakUpper ? upper : lower);
            int drops = 0;
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) {
                if (e.getItem().is(DimensionRifter.ITEM.get())) drops += e.getItem().getCount();
                e.discard();
            }
            String which = (breakUpper ? "upper" : "lower") + (pickaxe ? " with an iron pickaxe" : " by hand");
            int expected = pickaxe ? 1 : 0;
            if (drops != expected) problems.add("player breaking the " + which + " dropped " + drops + " items (expected " + expected + ")");
            if (!level.getBlockState(lower).isAir() || !level.getBlockState(upper).isAir()) problems.add("orphan half after a player broke the " + which);
            level.setBlock(lower, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(upper, Blocks.AIR.defaultBlockState(), 3);
        }
        fake.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        if (!problems.isEmpty()) {
            for (String p : problems) c.getSource().sendFailure(Component.literal("Rifter verify: " + p));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Rifter placement check: OK (both halves, one block entity, one drop each way, player breaks: hand 0 / iron pickaxe 1)"), false);
        return 1;
    }

    private static int journalShow(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        RifterJournal j = RifterService.journal(p);
        c.getSource().sendSystemMessage(Component.literal("Rifter journal of " + p.getGameProfile().getName() + ": " + j.entries().size()
                + " entries, " + j.scans() + " scans, return point " + j.returnPoint().map(r -> r.dimension().location() + " "
                + (int) r.x() + " " + (int) r.y() + " " + (int) r.z()).orElse("none")));
        j.entries().forEach((id, e) -> c.getSource().sendSystemMessage(Component.literal("  " + id + ": "
                + (e.discovered() ? "discovered " : "") + (e.unlocked() ? "unlocked " : "") + (e.visited() ? "visited x" + e.visits() + " " : "")
                + (e.favorite() ? "favorite" : ""))));
        return j.entries().size();
    }

    private static int journalClear(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        RifterService.setJournal(p, RifterJournal.EMPTY);
        c.getSource().sendSuccess(() -> Component.literal("Cleared the Rifter journal of " + p.getGameProfile().getName()), true);
        return 1;
    }

    private static int journalEdit(CommandContext<CommandSourceStack> c, boolean unlock) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        if (DestinationRegistry.byId(id).isEmpty()) {
            c.getSource().sendFailure(Component.literal("Unknown destination " + id));
            return 0;
        }
        long now = System.currentTimeMillis();
        RifterJournal j = RifterService.journal(p).discover(id, now);
        if (unlock) j = j.unlock(id, now);
        RifterService.setJournal(p, j);
        c.getSource().sendSuccess(() -> Component.literal((unlock ? "Unlocked " : "Discovered ") + id + " for " + p.getGameProfile().getName()), true);
        return 1;
    }

    // ---- Material Resonance (Phase 2): catalog health, deterministic previews, stored profiles, dev visits ----------------

    private static int resonanceCatalog(CommandContext<CommandSourceStack> c) {
        com.respectcraft.rifter.resonance.ResonanceCatalog cat = com.respectcraft.rifter.resonance.RifterResonance.catalog();
        long nativeCount = cat.archetypes().values().stream().filter(com.respectcraft.rifter.resonance.ArchetypeDefinition::nativeGeneration).count();
        for (String e : cat.errors()) c.getSource().sendSystemMessage(Component.literal("  invalid: " + e));
        String verdict = cat.errors().isEmpty() && !cat.materials().isEmpty() && nativeCount > 0 ? "OK" : "PROBLEMS";
        c.getSource().sendSuccess(() -> Component.literal("Rifter resonance: " + cat.materials().size() + " materials, " + cat.archetypes().size()
                + " archetypes (" + nativeCount + " native), " + cat.families().size() + " biome families, " + cat.errors().size() + " invalid: " + verdict), false);
        return verdict.equals("OK") ? 1 : 0;
    }

    /** {@code regions}: diagnostics of the experimental rift level (Phase 2.1). Read-only; lists one directory. */
    private static int regions(CommandContext<CommandSourceStack> c) {
        var server = c.getSource().getServer();
        var store = com.respectcraft.rifter.worldgen.RiftProfileStore.get(server);
        var r = store.report(RifterConfig.maxRegions());
        var u = com.respectcraft.rifter.worldgen.RiftRegionFiles.usage(server);
        int view = server.getPlayerList().getViewDistance();
        int safe = com.respectcraft.rifter.worldgen.RiftRegions.SAFE_VIEW_CHUNKS;
        c.getSource().sendSystemMessage(Component.literal("  profiles " + r.profiles() + " (unreadable kept: " + r.unreadableEntries() + "), store format "
                + r.format() + (r.recoveredFile() ? ", RECOVERED from an unreadable file (copy kept in data/)" : "")));
        c.getSource().sendSystemMessage(Component.literal("  regions: " + r.allocated() + " allocated, " + r.touched() + " touched (never allocated), "
                + r.quarantined().size() + " quarantined " + r.quarantined() + ", " + r.free() + " free of limit " + r.limit()));
        c.getSource().sendSystemMessage(Component.literal(String.format(Locale.ROOT, "  disk: %d files, %.2f MiB, %d chunks saved (region/entities/poi of the rift level)",
                u.files(), u.bytes() / 1048576.0, u.chunks())));
        c.getSource().sendSystemMessage(Component.literal("  isolation bound " + com.respectcraft.rifter.worldgen.RiftRegions.BOUND + " blocks from a region centre; view distance "
                + view + (view <= safe ? " (safe: <= " + safe + ")" : " (ABOVE " + safe + ": a player at the bound may generate a neighbour's edge)")));
        boolean ok = r.quarantined().isEmpty() && r.unreadableEntries() == 0 && !r.recoveredFile();
        c.getSource().sendSuccess(() -> Component.literal("Rift regions: " + r.allocated() + "/" + r.limit() + " allocated, " + r.free() + " free, "
                + (ok ? "OK" : "PROBLEMS (see above)")), false);
        return ok ? 1 : 0;
    }

    private static int regionsList(CommandContext<CommandSourceStack> c) {
        var store = com.respectcraft.rifter.worldgen.RiftProfileStore.get(c.getSource().getServer());
        store.table().snapshot().forEach((region, v) -> {
            String owner = store.owner(region);
            var st = owner == null ? null : store.get(owner);
            String what = v instanceof com.respectcraft.rifter.worldgen.RiftTerrain t
                    ? owner + " " + t.profile.archetype() + " algorithm " + (st == null ? "?" : st.algorithm()) + " fingerprint " + Long.toHexString(t.fingerprint())
                    : v + (owner == null ? "" : " (" + owner + ")");
            c.getSource().sendSystemMessage(Component.literal("  region " + region + " @ " + com.respectcraft.rifter.worldgen.RiftRegions.centerX(region)
                    + "," + com.respectcraft.rifter.worldgen.RiftRegions.centerZ(region) + ": " + what));
        });
        return 1;
    }

    /** {@code isolation <player>}: where the isolation check puts the player (Phase 2.1 testing). */
    private static int isolation(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        var store = com.respectcraft.rifter.worldgen.RiftProfileStore.get(c.getSource().getServer());
        boolean inRift = RiftIsolation.inRift(p);
        int x = p.getBlockX(), z = p.getBlockZ();
        int region = com.respectcraft.rifter.worldgen.RiftRegions.indexOf(x, z);
        boolean allowed = !inRift || RiftIsolation.allowed(x, z, r -> RiftIsolation.authorized(p, store, r));
        String owner = region < 0 ? null : store.owner(region);
        c.getSource().sendSuccess(() -> Component.literal("Isolation " + p.getGameProfile().getName() + ": " + (inRift ? "in rift region " + region
                + " (" + (owner == null ? "no destination" : owner) + "), distance " + (region < 0 ? "-" : com.respectcraft.rifter.worldgen.RiftRegions.distance(x, z, region))
                + ", " + (allowed ? "allowed" : "NOT allowed") + (RiftIsolation.exempt(p) ? " (exempt operator)" : "") : "not in the rift level")
                + safeText(RifterService.session(p))), false);
        return allowed ? 1 : 0;
    }

    private static String safeText(RiftSession s) {
        return s.safePos == null ? "; no safe position recorded"
                : "; safe position " + BlockPos.containing(s.safePos).toShortString() + " (region " + s.safeRegion + ")";
    }

    /**
     * {@code resonance survey <samples> <materials>}: statistics of one material selection over {@code samples} fixed seeds
     * (1..n; pure, nothing stored): archetype distribution, focus, mean resolved properties and the measured terrain shape.
     */
    private static int resonanceSurvey(CommandContext<CommandSourceStack> c, String materials) {
        int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "samples");
        com.respectcraft.rifter.resonance.ResonanceCatalog cat = com.respectcraft.rifter.resonance.RifterResonance.catalog();
        List<com.respectcraft.rifter.resonance.GenerationProfile.MaterialAmount> amounts = new ArrayList<>();
        for (String part : materials.trim().split("\\s+")) {
            if (part.isEmpty() || part.equals("none")) continue;
            String[] kv = part.split("\\*");
            int count;
            try { count = kv.length > 1 ? Integer.parseInt(kv[1]) : 1; } catch (NumberFormatException e) {
                c.getSource().sendFailure(Component.literal("Bad amount in " + part));
                return 0;
            }
            ResourceLocation rl = ResourceLocation.tryParse(kv[0]);
            net.minecraft.world.item.Item item = rl == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
            var def = item == null ? null : com.respectcraft.rifter.resonance.RifterResonance.match(new net.minecraft.world.item.ItemStack(item));
            if (def == null) {
                c.getSource().sendFailure(Component.literal(part + " is not a resonant item"));
                return 0;
            }
            amounts.add(new com.respectcraft.rifter.resonance.GenerationProfile.MaterialAmount(def.id(), count));
        }
        var a = com.respectcraft.rifter.resonance.ResonanceResolver.analyze(cat, amounts);
        if (!a.ok()) {
            c.getSource().sendFailure(Component.literal("Resonance refused: " + a.error().name().toLowerCase(Locale.ROOT) + " " + a.errorDetail()));
            return 0;
        }
        var s = com.respectcraft.rifter.resonance.ResonanceSurvey.run(cat, a, n);
        for (String line : s.lines()) c.getSource().sendSystemMessage(Component.literal("  " + line));
        c.getSource().sendSuccess(() -> Component.literal("Resonance survey (" + n + " seeds): " + s.summary()), false);
        return 1;
    }

    private static int resonanceProfiles(CommandContext<CommandSourceStack> c) {
        com.respectcraft.rifter.worldgen.RiftProfileStore store = com.respectcraft.rifter.worldgen.RiftProfileStore.get(c.getSource().getServer());
        store.all().forEach((id, st) -> c.getSource().sendSystemMessage(Component.literal("  " + id + " -> " + st.profile().archetype()
                + " seed " + st.profile().seed() + " v" + st.profile().version() + (st.region() >= 0 ? " region " + st.region() : " (no region)"))));
        c.getSource().sendSuccess(() -> Component.literal("Rift profiles: " + store.size() + " stored, " + store.regions() + " regions allocated"), false);
        return store.size();
    }

    /**
     * {@code preview <PRC seed | random> [item*count ...]}: resolves exactly like a confirmed discovery with that seed
     * (pure: nothing is stored or consumed) and surveys the resulting terrain shape on a temporary region.
     */
    private static int resonancePreview(CommandContext<CommandSourceStack> c, String materials) {
        return resolveForCommand(c, materials) == null ? 0 : 1;
    }

    /** Resolved profile + its code for the preview/probe commands, or null (failure already reported). */
    private static Object[] resolveForCommand(CommandContext<CommandSourceStack> c, String materials) {
        String seedRaw = StringArgumentType.getString(c, "seed");
        long seed;
        if (seedRaw.equalsIgnoreCase("random")) {
            seed = new java.util.Random().nextLong() & DestinationCodes.SEED_MASK;
        } else {
            DestinationCodes.Normalized n = DestinationCodes.normalize(seedRaw);
            seed = n.ok() ? DestinationCodes.proceduralSeed(n.code()) : -1;
            if (seed < 0) {
                try { seed = Long.parseLong(seedRaw) & DestinationCodes.SEED_MASK; } catch (NumberFormatException e) {
                    c.getSource().sendFailure(Component.literal("Seed must be a PRC code, a number or 'random'"));
                    return null;
                }
            }
        }
        com.respectcraft.rifter.resonance.ResonanceCatalog cat = com.respectcraft.rifter.resonance.RifterResonance.catalog();
        List<com.respectcraft.rifter.resonance.GenerationProfile.MaterialAmount> amounts = new ArrayList<>();
        for (String part : materials.trim().split("\\s+")) {
            if (part.isEmpty()) continue;
            String[] kv = part.split("\\*");
            int count = 1;
            try { if (kv.length > 1) count = Integer.parseInt(kv[1]); } catch (NumberFormatException e) {
                c.getSource().sendFailure(Component.literal("Bad amount in " + part));
                return null;
            }
            ResourceLocation rl = ResourceLocation.tryParse(kv[0]);
            net.minecraft.world.item.Item item = rl == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
            com.respectcraft.rifter.resonance.MaterialDefinition def = item == null ? null
                    : com.respectcraft.rifter.resonance.RifterResonance.match(new net.minecraft.world.item.ItemStack(item));
            if (def == null) {
                c.getSource().sendFailure(Component.literal(part + " is not a resonant item"));
                return null;
            }
            amounts.add(new com.respectcraft.rifter.resonance.GenerationProfile.MaterialAmount(def.id(), count));
        }
        com.respectcraft.rifter.resonance.GenerationProfile profile;
        String code;
        if (amounts.isEmpty()) {
            profile = com.respectcraft.rifter.destination.ProceduralSignatures.signatureProfile(seed, cat);
            code = DestinationCodes.proceduralCode(seed);
        } else {
            var a = com.respectcraft.rifter.resonance.ResonanceResolver.analyze(cat, amounts);
            if (!a.ok()) {
                c.getSource().sendFailure(Component.literal("Resonance refused: " + a.error().name().toLowerCase(Locale.ROOT) + " " + a.errorDetail()));
                return null;
            }
            StringBuilder odds = new StringBuilder();
            a.odds().entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(5)
                    .forEach(e -> odds.append(" ").append(e.getKey().replace("respectcraft:", "")).append(String.format(Locale.ROOT, "=%.1f%%", e.getValue() * 100)));
            c.getSource().sendSystemMessage(Component.literal("  odds:" + odds));
            profile = com.respectcraft.rifter.resonance.ResonanceResolver.resolve(cat, a, seed,
                    com.respectcraft.rifter.resonance.GenerationProfile.ORIGIN_SEED, Optional.empty());
            code = com.respectcraft.rifter.destination.ProceduralSignatures.referenceCode(profile, 0);
        }
        com.respectcraft.rifter.worldgen.RiftTerrain terrain = new com.respectcraft.rifter.worldgen.RiftTerrain(profile, 0);
        double[] sv = terrain.survey(16);
        java.util.Set<Integer> biomes = new java.util.HashSet<>();
        int cx = com.respectcraft.rifter.worldgen.RiftRegions.centerX(0), cz = com.respectcraft.rifter.worldgen.RiftRegions.centerZ(0);
        for (int dx = -600; dx <= 600; dx += 24) for (int dz = -600; dz <= 600; dz += 24) biomes.add(terrain.biomeIndex(cx + dx, cz + dz));
        String props = String.format(Locale.ROOT, "elevation %.2f water %.2f mountains %.2f floating %.2f islands %.2f diversity %.2f ores %.2f temperature %.2f",
                profile.get("terrain.elevation"), profile.get("terrain.water"), profile.get("terrain.mountains"), profile.get("terrain.floating"),
                profile.get("terrain.islands"), profile.get("biomes.diversity"), profile.get("resources.ores"), profile.get("environment.temperature"));
        String sum = String.format(Locale.ROOT, "land %.1f%% water %.1f%% floating %.1f%% mean ground %.1f max %.0f, %d of %d biomes present",
                sv[0], sv[1], sv[2], sv[3], sv[4], biomes.size(), profile.biomes().size());
        String finalCode = code;
        c.getSource().sendSystemMessage(Component.literal("  " + props));
        c.getSource().sendSystemMessage(Component.literal("  biomes: " + profile.biomes().stream().map(b -> b.biome().replace("minecraft:", "")).toList()));
        c.getSource().sendSuccess(() -> Component.literal("Resonance preview " + DestinationCodes.display(finalCode) + ": " + profile.archetype()
                + " (" + (profile.provider().isEmpty() ? "profile only" : "native") + "), seed " + profile.seed() + ", hash "
                + Long.toHexString(profile.identityHash()) + " | " + sum), false);
        return new Object[]{profile, finalCode};
    }

    /**
     * {@code probe}: development check of real generation. Saves the profile (like a discovery, nothing consumed), gives it
     * a region and generates a few chunks in the experimental rift level, comparing the generated ground with the pure
     * terrain shape. Synchronous chunk generation: console/operators only, never used by the workstation.
     */
    private static int resonanceProbe(CommandContext<CommandSourceStack> c, String materials) {
        Object[] r = resolveForCommand(c, materials);
        if (r == null) return 0;
        com.respectcraft.rifter.resonance.GenerationProfile profile = (com.respectcraft.rifter.resonance.GenerationProfile) r[0];
        String code = (String) r[1];
        var server = c.getSource().getServer();
        ServerLevel level = server.getLevel(com.respectcraft.rifter.worldgen.RiftWorldgen.LEVEL);
        if (level == null) {
            c.getSource().sendFailure(Component.literal("Rift probe: level respectcraft:rift_experimental missing"));
            return 0;
        }
        com.respectcraft.rifter.worldgen.RiftProfileStore store = com.respectcraft.rifter.worldgen.RiftProfileStore.get(server);
        String id = com.respectcraft.rifter.destination.ProceduralSignatures.idFor(code).toString();
        store.putIfAbsent(id, profile, System.currentTimeMillis());
        int region = store.allocate(id, RifterConfig.maxRegions());
        com.respectcraft.rifter.worldgen.RiftTerrain terrain = region < 0 ? null : store.table().terrain(region);
        if (terrain == null) {
            c.getSource().sendFailure(Component.literal("Rift probe: no region"));
            return 0;
        }
        int cx = com.respectcraft.rifter.worldgen.RiftRegions.centerX(region), cz = com.respectcraft.rifter.worldgen.RiftRegions.centerZ(region);
        int match = 0, n = 0, solid = 0;
        java.util.Set<String> biomes = new java.util.TreeSet<>(), tops = new java.util.TreeSet<>();
        for (int[] o : new int[][]{{0, 0}, {160, 40}, {-200, 120}, {90, -260}, {-300, -300}, {420, 10}}) {
            int x = cx + o[0], z = cz + o[1];
            level.getChunk(x >> 4, z >> 4);
            int actual = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            // Trees and plants decorate the surface after the terrain: look through them to the generated column.
            while (actual > level.getMinBuildHeight()) {
                BlockState st = level.getBlockState(new BlockPos(x, actual, z));
                // Vegetation features (also waterlogged roots) sit on the terrain; any other block or plain fluid is the column.
                if (!decoration(st) && (!st.canBeReplaced() || !st.getFluidState().isEmpty())) break;
                actual--;
            }
            var col = terrain.column(x, z);
            int predicted = col.hasIsland() ? col.islandTop() : col.hasGround() ? Math.max(col.ground(), col.sea()) : Integer.MIN_VALUE;
            n++;
            if (predicted == Integer.MIN_VALUE ? actual < level.getMinBuildHeight() + 1 : Math.abs(actual - predicted) <= 1) match++;
            BlockState top = level.getBlockState(new BlockPos(x, actual, z));
            if (!top.isAir()) solid++;
            tops.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(top.getBlock()).getPath());
            level.getBiome(new BlockPos(x, Math.max(actual, 1), z)).unwrapKey().ifPresent(k -> biomes.add(k.location().getPath()));
        }
        int fm = match, fn = n, fs = solid;
        c.getSource().sendSuccess(() -> Component.literal("Rift probe " + DestinationCodes.display(code) + " region " + region + ": " + fm + "/" + fn
                + " columns match the profile shape, " + fs + " solid tops " + tops + ", biomes " + biomes), false);
        return fm == fn ? 1 : 0;
    }

    /**
     * {@code visit <player> <PRC/RFT code>} (operators, development): freezes the profile, allocates its region and sends the
     * player to the landing column. Unlike the workstation this may generate the arrival chunks synchronously.
     */
    private static int resonanceVisit(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        DestinationCodes.Normalized n = DestinationCodes.normalize(StringArgumentType.getString(c, "code"));
        Optional<RifterDestination> d = n.ok() ? DestinationRegistry.byCode(n.code()) : Optional.empty();
        if (d.isEmpty() || !(d.get().target() instanceof RifterDestination.ProfileTarget)) {
            c.getSource().sendFailure(Component.literal("Not a known procedural code"));
            return 0;
        }
        net.minecraft.world.phys.Vec3 at = RifterService.proceduralLanding(p, d.get());
        ServerLevel level = c.getSource().getServer().getLevel(com.respectcraft.rifter.worldgen.RiftWorldgen.LEVEL);
        if (at == null || level == null) {
            c.getSource().sendFailure(Component.literal("Cannot place the player in this profile (no region, no landing or level missing)"));
            return 0;
        }
        // An administrator sending someone grants the access (Phase 2.1 isolation keeps everybody else out).
        long now = System.currentTimeMillis();
        RifterService.setJournal(p, RifterService.journal(p).discover(d.get().id(), now).unlock(d.get().id(), now));
        p.teleportTo(level, at.x, at.y + 1, at.z, java.util.Set.of(), p.getYRot(), p.getXRot());
        c.getSource().sendSuccess(() -> Component.literal("Sent " + p.getGameProfile().getName() + " to " + d.get().id() + " at "
                + (int) at.x + " " + (int) at.y + " " + (int) at.z), true);
        return 1;
    }

    /**
     * {@code resonance census <radius> <code>}: development measurement of a stored destination. Generates (synchronously,
     * operators/console only) the (2r+1)² chunks around the region centre and counts what is really there: ore blocks,
     * solid/fluid share and living entities by category. Measurements, not parameters.
     */
    private static int resonanceCensus(CommandContext<CommandSourceStack> c) {
        int radius = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "radius");
        DestinationCodes.Normalized n = DestinationCodes.normalize(StringArgumentType.getString(c, "code"));
        var server = c.getSource().getServer();
        var store = com.respectcraft.rifter.worldgen.RiftProfileStore.get(server);
        String id = n.ok() ? com.respectcraft.rifter.destination.ProceduralSignatures.idFor(n.code()).toString() : "";
        var st = store.get(id);
        ServerLevel level = server.getLevel(com.respectcraft.rifter.worldgen.RiftWorldgen.LEVEL);
        if (st == null || level == null) {
            c.getSource().sendFailure(Component.literal("Census: not a stored destination (discover or probe it first)"));
            return 0;
        }
        int region = store.allocate(id, RifterConfig.maxRegions());
        if (region < 0 || !store.usable(id)) {
            c.getSource().sendFailure(Component.literal("Census: no usable region"));
            return 0;
        }
        int ccx = com.respectcraft.rifter.worldgen.RiftRegions.centerX(region) >> 4, ccz = com.respectcraft.rifter.worldgen.RiftRegions.centerZ(region) >> 4;
        java.util.Map<String, Integer> ores = new java.util.TreeMap<>();
        long solid = 0, fluid = 0, total = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                var chunk = level.getChunk(ccx + dx, ccz + dz);
                BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight(); y++) {
                    BlockState b = chunk.getBlockState(m.set(x, y, z));
                    total++;
                    if (!b.getFluidState().isEmpty()) fluid++;
                    else if (!b.isAir()) solid++;
                    String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                    if (path.endsWith("_ore")) ores.merge(path.replace("deepslate_", "").replace("_ore", ""), 1, Integer::sum);
                }
            }
        }
        AABB box = new AABB((ccx - radius) * 16, level.getMinBuildHeight(), (ccz - radius) * 16, (ccx + radius + 1) * 16, level.getMaxBuildHeight(), (ccz + radius + 1) * 16);
        java.util.Map<String, Integer> mobs = new java.util.TreeMap<>();
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, box)) {
            mobs.merge(e.getType().getCategory().getName(), 1, Integer::sum);
        }
        int chunks = (2 * radius + 1) * (2 * radius + 1);
        int oreSum = ores.values().stream().mapToInt(Integer::intValue).sum();
        String line = String.format(Locale.ROOT, "%d chunks of region %d (%s): ores %d (%.1f/chunk) %s, solid %.1f%% fluid %.1f%%, mobs in entity-loaded chunks %s",
                chunks, region, st.profile().archetype().replace("respectcraft:", ""), oreSum, oreSum / (double) chunks, ores,
                100.0 * solid / total, 100.0 * fluid / total, mobs);
        c.getSource().sendSuccess(() -> Component.literal("Rift census " + DestinationCodes.display(n.code()) + ": " + line
                + String.format(Locale.ROOT, " | profile ores %.2f rare %.2f density %.2f hostility %.2f", st.profile().get("resources.ores"),
                st.profile().get("resources.rare"), st.profile().get("creatures.density"), st.profile().get("creatures.hostility"))), false);
        return 1;
    }

    /** Blocks placed by vegetation features after the terrain (trees, roots, huge mushrooms, nests, crops on the surface). */
    static boolean decoration(BlockState st) {
        return st.is(net.minecraft.tags.BlockTags.LOGS) || st.is(net.minecraft.tags.BlockTags.LEAVES)
                || st.is(net.minecraft.world.level.block.Blocks.MANGROVE_ROOTS) || st.is(net.minecraft.world.level.block.Blocks.MUDDY_MANGROVE_ROOTS)
                || st.is(net.minecraft.world.level.block.Blocks.MUSHROOM_STEM) || st.is(net.minecraft.world.level.block.Blocks.RED_MUSHROOM_BLOCK)
                || st.is(net.minecraft.world.level.block.Blocks.BROWN_MUSHROOM_BLOCK) || st.is(net.minecraft.world.level.block.Blocks.BEE_NEST)
                || st.is(net.minecraft.world.level.block.Blocks.PUMPKIN) || st.is(net.minecraft.world.level.block.Blocks.MELON)
                || st.is(net.minecraft.world.level.block.Blocks.MOSS_CARPET) || st.is(net.minecraft.world.level.block.Blocks.BAMBOO);
    }
}
