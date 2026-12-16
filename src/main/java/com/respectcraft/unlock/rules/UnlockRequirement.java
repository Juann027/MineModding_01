package com.respectcraft.unlock.rules;

import java.util.List;

/**
 * One requirement of an unlockable (Stage 4.19). Pure Java: ids are plain strings ({@code namespace:path}) so the rules
 * can be compiled and tested without Minecraft. The list on an {@link Unlockable} is an implicit {@code all}.
 *
 * <p>Every type reuses progression that already exists in the mod: Skill Tree skills, the Quest Engine, and the
 * boss-defeat path ({@code finisher.BossDefeatEvent}), recorded as marks on the player's ledger.
 */
public sealed interface UnlockRequirement {
    /** Short type name, as written in data. */
    String type();

    /** The player owns this Skill Tree skill (or elemental skill). */
    record Skill(String id) implements UnlockRequirement {
        @Override public String type() { return "skill"; }
    }

    /** The player completed (or completed and claimed) this quest. */
    record Quest(String id) implements UnlockRequirement {
        @Override public String type() { return "quest"; }
    }

    /** The player was credited with a defeat of this boss entity type, by any method. */
    record BossDefeat(String entity) implements UnlockRequirement {
        @Override public String type() { return "boss_defeat"; }
    }

    /** The player executed this boss entity type with its exclusive finisher ({@code BossDefeatEvent.Method.FINISHER}). */
    record BossExecution(String entity) implements UnlockRequirement {
        @Override public String type() { return "boss_execution"; }
    }

    /** The player already holds another unlockable. */
    record Unlock(String id) implements UnlockRequirement {
        @Override public String type() { return "unlock"; }
    }

    /** Every child holds. */
    record All(List<UnlockRequirement> of) implements UnlockRequirement {
        public All { of = List.copyOf(of); }
        @Override public String type() { return "all"; }
    }

    /** At least one child holds. */
    record Any(List<UnlockRequirement> of) implements UnlockRequirement {
        public Any { of = List.copyOf(of); }
        @Override public String type() { return "any"; }
    }

    /** Ledger mark names written by the boss-defeat source. */
    static String bossDefeatMark(String entity) { return "boss_defeat/" + entity; }

    static String bossExecutionMark(String entity) { return "boss_execution/" + entity; }
}
