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
}
