package com.respectcraft.unlock.rules;

/**
 * What the rules may ask about one player besides the ledger (Stage 4.19). The server adapter answers from the character
 * profile and the quest log; tests answer from plain sets.
 */
public interface UnlockFacts {
    boolean hasSkill(String id);

    /** Quest completed or claimed. */
    boolean questDone(String id);

    UnlockFacts NONE = new UnlockFacts() {
        @Override public boolean hasSkill(String id) { return false; }
        @Override public boolean questDone(String id) { return false; }
    };
}
