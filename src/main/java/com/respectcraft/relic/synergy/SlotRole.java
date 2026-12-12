package com.respectcraft.relic.synergy;

import java.util.Locale;

/** Categoria do encaixe de um membro do conjunto equipado (espelha {@code RelicSlotCategory}, sem Minecraft). */
public enum SlotRole {
    PRIMARY, SECONDARY;

    public String id() { return name().toLowerCase(Locale.ROOT); }

    /** {@code null} se o texto nao for uma categoria. */
    public static SlotRole byId(String id) {
        for (SlotRole r : values()) if (r.id().equals(id)) return r;
        return null;
    }
}
