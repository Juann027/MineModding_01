package com.respectcraft.rifter.requirement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * A destination requirement (Dimension Rifter Phase 1). Data-driven ({@code "type"} + fields in the destination JSON),
 * evaluated only on the server. New types are registered with {@link #register}, from the mod constructor, by the core
 * or by addons (future relic, boss and progression systems plug in here without touching the Rifter).
 *
 * <p>A valid destination code never grants access by itself: travel needs the destination to be discovered, unlocked
 * and every requirement met. Requirements that cannot be checked yet (a system that does not exist) report
 * {@code available=false} instead of pretending: the destination then shows as unavailable, never as satisfied.
 */
public interface RifterRequirement {
    /** When an item requirement takes its items. */
    enum Consume {
        /** Only needs to be held. */
        NEVER,
        /** Taken once, when the destination is authorized (unlock); afterwards the requirement counts as paid. */
        ON_UNLOCK,
        /** Taken on every successful travel, after the destination was prepared. */
        ON_TRAVEL;

        public static final Codec<Consume> CODEC = com.respectcraft.rifter.destination.RifterDestination.lowerEnum(Consume.class);
    }

    /**
     * Evaluation context: {@code unlocked} = ON_UNLOCK costs were already paid for this destination; {@code coded} = the
     * player entered the destination's code at a Rifter (journal, Phase 2).
     */
    record Context(ServerPlayer player, boolean unlocked, boolean coded) {}

    /** One line of the requirement list shown to the player. */
    record Line(Component text, boolean met, boolean available) {}

    /** Items to take when the matching phase commits (see {@link ItemTransaction}). */
    record Cost(Predicate<ItemStack> matcher, int count, Consume when, Component label) {}

    record Check(boolean met, boolean available, List<Line> lines, List<Cost> costs) {
        public static Check of(boolean met, Component text) {
            return new Check(met, true, List.of(new Line(text, met, true)), List.of());
        }

        public static Check unavailable(Component text) {
            return new Check(false, false, List.of(new Line(text, false, false)), List.of());
        }
    }

    String type();

    MapCodec<? extends RifterRequirement> codec();

    Check check(Context context);

    // ---- type registry ----------------------------------------------------------------------------------------------

    Map<String, MapCodec<? extends RifterRequirement>> TYPES = new LinkedHashMap<>();

    static void register(String type, MapCodec<? extends RifterRequirement> codec) {
        synchronized (TYPES) {
            if (TYPES.putIfAbsent(type, codec) != null) throw new IllegalStateException("Duplicate rifter requirement type " + type);
        }
    }

    /** Unknown types are a parse error of that file (never an exception that would abort the datapack reload). */
    Codec<RifterRequirement> CODEC = Codec.lazyInitialized(() -> Codec.STRING.partialDispatch("type",
            r -> com.mojang.serialization.DataResult.success(r.type()), t -> {
                MapCodec<? extends RifterRequirement> codec = TYPES.get(t);
                return codec == null ? com.mojang.serialization.DataResult.error(() -> "Unknown rifter requirement type " + t)
                        : com.mojang.serialization.DataResult.success(codec);
            }));

    /** Evaluates a list as an implicit "all". */
    static Check all(List<RifterRequirement> list, Context context) {
        boolean met = true, available = true;
        List<Line> lines = new ArrayList<>();
        List<Cost> costs = new ArrayList<>();
        for (RifterRequirement r : list) {
            Check c = r.check(context);
            met &= c.met();
            available &= c.available();
            lines.addAll(c.lines());
            costs.addAll(c.costs());
        }
        return new Check(met && available, available, lines, costs);
    }
}
