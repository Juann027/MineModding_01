package com.respectcraft.profile;

/**
 * Espacos elementais (Etapa 4.16). O {@link #PRIMARY} e o Element da roleta ({@code current_element}); o
 * {@link #SECONDARY} fica trancado ate a progressao de fim de jogo (futura) o liberar
 * ({@link ElementLoadout#secondaryUnlocked()}). O mesmo Element nunca ocupa os dois espacos. Puro.
 */
public enum ElementSlot {
    PRIMARY("primary"),
    SECONDARY("secondary");

    private final String id;

    ElementSlot(String id) { this.id = id; }

    public String id() { return id; }

    public String translationKey() { return "gui.respectcraft.element_slot." + id; }

    public static ElementSlot byId(String id) {
        for (ElementSlot slot : values()) if (slot.id.equals(id)) return slot;
        return null;
    }
}
