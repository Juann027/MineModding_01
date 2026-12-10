package com.respectcraft.rifter.requirement;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * All-or-nothing item consumption for destination requirements (Dimension Rifter Phase 1).
 *
 * <p>{@link #plan} simulates every cost of one phase against per-slot remaining counts (two costs never claim the same
 * items) and returns the exact slots to take from, or an incomplete plan. {@link #commit} re-verifies every planned slot
 * (same matcher, enough items) and only then shrinks them; if anything changed it takes nothing. Both run on the server
 * thread inside one tick, so no other action can interleave between verification and removal. Callers commit only
 * after authorization succeeded and, for travel, after the destination was prepared and the teleport landed.
 *
 * <p>Works on any {@link Container} (the player inventory in game, a {@code SimpleContainer} in the self-test).
 */
public final class ItemTransaction {
    private ItemTransaction() {}

    public record Take(int slot, int count, int costIndex) {}

    public record Plan(List<Take> takes, boolean complete, int missingCost) {
        public static final Plan EMPTY = new Plan(List.of(), true, -1);
        public boolean empty() { return takes.isEmpty(); }
    }

    public static List<RifterRequirement.Cost> phase(List<RifterRequirement.Cost> costs, RifterRequirement.Consume when) {
        List<RifterRequirement.Cost> out = new ArrayList<>();
        for (RifterRequirement.Cost c : costs) if (c.when() == when) out.add(c);
        return out;
    }

    public static Plan plan(Container container, List<RifterRequirement.Cost> costs) {
        if (costs.isEmpty()) return Plan.EMPTY;
        int size = container.getContainerSize();
        int[] remaining = new int[size];
        for (int i = 0; i < size; i++) remaining[i] = container.getItem(i).getCount();
        List<Take> takes = new ArrayList<>();
        for (int c = 0; c < costs.size(); c++) {
            RifterRequirement.Cost cost = costs.get(c);
            int need = cost.count();
            for (int i = 0; i < size && need > 0; i++) {
                ItemStack s = container.getItem(i);
                if (remaining[i] <= 0 || s.isEmpty() || !cost.matcher().test(s)) continue;
                int take = Math.min(need, remaining[i]);
                remaining[i] -= take;
                need -= take;
                takes.add(new Take(i, take, c));
            }
            if (need > 0) return new Plan(List.of(), false, c);
        }
        return new Plan(List.copyOf(takes), true, -1);
    }

    /** Re-verifies and applies a complete plan. Returns false (and changes nothing) if the container no longer matches. */
    public static boolean commit(Container container, List<RifterRequirement.Cost> costs, Plan plan) {
        if (!plan.complete()) return false;
        if (plan.empty()) return true;
        int size = container.getContainerSize();
        int[] claimed = new int[size];
        for (Take t : plan.takes()) {
            if (t.slot() < 0 || t.slot() >= size || t.costIndex() < 0 || t.costIndex() >= costs.size()) return false;
            ItemStack s = container.getItem(t.slot());
            claimed[t.slot()] += t.count();
            if (s.isEmpty() || !costs.get(t.costIndex()).matcher().test(s) || s.getCount() < claimed[t.slot()]) return false;
        }
        for (Take t : plan.takes()) container.getItem(t.slot()).shrink(t.count());
        container.setChanged();
        return true;
    }
}
