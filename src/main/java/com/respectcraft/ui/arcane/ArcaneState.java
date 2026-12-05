package com.respectcraft.ui.arcane;

/**
 * Interaction states of the Arcane UI components (Stage 4.17.1). One precedence for every widget: disabled > locked >
 * pressed > selected > hover > equipped > empty > normal. Kit textures exist per family of widget (buttons: normal,
 * hover, pressed, selected, disabled; sockets: empty, hover, selected, locked, equipped); {@link #button()} and
 * {@link #socket()} map every state onto the texture that family has, so a widget never asks for a missing file.
 */
public enum ArcaneState {
    NORMAL, HOVER, PRESSED, SELECTED, DISABLED, LOCKED, EQUIPPED, EMPTY;

    public static ArcaneState of(boolean enabled, boolean locked, boolean pressed, boolean selected, boolean hovered,
                                 boolean equipped, boolean empty) {
        if (!enabled) return DISABLED;
        if (locked) return LOCKED;
        if (pressed) return PRESSED;
        if (selected) return SELECTED;
        if (hovered) return HOVER;
        if (equipped) return EQUIPPED;
        if (empty) return EMPTY;
        return NORMAL;
    }

    /** Suffix of the button textures ({@code buttons/<kind>_<suffix>}). */
    public String button() {
        return switch (this) {
            case HOVER -> "hover";
            case PRESSED -> "pressed";
            case SELECTED, EQUIPPED -> "selected";
            case DISABLED, LOCKED -> "disabled";
            default -> "normal";
        };
    }

    /** Suffix of the socket textures ({@code sockets/<tier>_<suffix>}). */
    public String socket() {
        return switch (this) {
            case HOVER -> "hover";
            case PRESSED, SELECTED -> "selected";
            case DISABLED, LOCKED -> "locked";
            case EQUIPPED -> "equipped";
            default -> "empty";
        };
    }

    /** True when the widget accepts clicks. */
    public boolean interactive() { return this != DISABLED && this != LOCKED; }
}
