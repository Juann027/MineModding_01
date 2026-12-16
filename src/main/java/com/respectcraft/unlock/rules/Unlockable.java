package com.respectcraft.unlock.rules;

import java.util.List;

/**
 * One piece of content that needs unlocking (Stage 4.19). Its presence in the catalog is what makes the {@code target}
 * locked: content without an unlockable stays free for everyone, exactly as before this stage.
 *
 * @param id          unlockable id ({@code namespace:path}, from the data file path)
 * @param category    content category; only {@code finisher} exists in this stage
 * @param target      id of the locked content in that category
 * @param requires    implicit {@code all}; when every requirement holds the server grants the unlock by itself. Empty =
 *                    granted only by explicit sources (quest reward, admin command)
 * @param devOnly     development fixture: loaded only when the server config turns dev fixtures on
 * @param description optional free text for admins (never shown as player-facing content)
 */
public record Unlockable(String id, String category, String target, List<UnlockRequirement> requires, boolean devOnly,
                         String description) {
    public Unlockable {
        requires = List.copyOf(requires);
        description = description == null ? "" : description;
    }

    /** Granted automatically when the requirements hold? */
    public boolean automatic() { return !requires.isEmpty(); }
}
