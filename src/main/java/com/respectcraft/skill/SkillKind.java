package com.respectcraft.skill;

/**
 * Categoria funcional de um no na arvore de habilidades (Etapa 4.16). Usada para diferenciacao visual no menu K
 * ({@code SkillsView}) e regras de equipagem/selecao.
 */
public enum SkillKind {
    /** Passiva: atributos, humor ou modificadores condicionais de mecanica ({@code PassiveEffects}). */
    PASSIVE("passive"),
    /** Habilidade ativa utilizavel pelo jogador (equipavel nos espacos de ativa). */
    ACTIVE("active"),
    /** Libera uma finalizacao (convencional ou exclusiva de um Element). */
    FINISHER("finisher");

    private final String id;

    SkillKind(String id) { this.id = id; }

    public String id() { return id; }

    public String translationKey() { return "skillkind.respectcraft." + id; }
}
