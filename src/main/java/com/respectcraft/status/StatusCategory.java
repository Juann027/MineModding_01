package com.respectcraft.status;

/**
 * Categoria de uma linha do painel Body & Status (Etapa 4.16.1). A ordem dos valores e a ordem de exibicao.
 * Categoria nova entra antes de {@link #TEMPORARY} e precisa de uma {@link Section}.
 */
public enum StatusCategory {
    /** Reducao de dano de um tipo (ex.: fogo -50%). */
    RESISTANCE(Section.RESISTANCES),
    /** Dano de um tipo totalmente ignorado. */
    IMMUNITY(Section.DEFENSES),
    /** Dano de um tipo cancelado e convertido em cura. */
    ABSORPTION(Section.DEFENSES),
    /** Outra mecanica defensiva especial (coracoes de absorcao etc.). */
    DEFENSE(Section.DEFENSES),
    /** Passiva desbloqueada e efetiva (elemental, convencional, de addon). */
    PASSIVE(Section.PASSIVES),
    /** Modificador de atributo/combate aplicado pela ficha. */
    MODIFIER(Section.PASSIVES),
    /** Buff/debuff temporario (efeitos vanilla, estagio atrasado de consumivel). */
    TEMPORARY(Section.TEMPORARY);

    /** Blocos do painel, na ordem de exibicao. */
    public enum Section {
        RESISTANCES("resistances"), DEFENSES("defenses"), PASSIVES("passives"), TEMPORARY("temporary");

        private final String id;

        Section(String id) { this.id = id; }

        public String id() { return id; }
        public String translationKey() { return "gui.respectcraft.status.section." + id; }
    }

    private final Section section;

    StatusCategory(Section section) { this.section = section; }

    public Section section() { return section; }

    /** Categorias que disputam o mesmo tipo de dano (precedencia em {@link StatusRules#resolve}). */
    public boolean damageMitigation() { return this == RESISTANCE || this == IMMUNITY || this == ABSORPTION; }
}
