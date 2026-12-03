package com.respectcraft.skill;

import com.respectcraft.profile.CharacterProfile;

/**
 * Pre-requisito adicional para desbloquear uma habilidade (Etapa 4.16). Permite que o Core e addons imponham
 * condicoes alem dos pais na arvore e dos pontos de habilidade (ex.: nivel minimo, atributo minimo, outra habilidade
 * convencional). Puro: avaliado igual no servidor e na tela.
 */
public interface SkillPrerequisite {
    record Context(CharacterProfile profile, int playerLevel) {}

    /** Verdadeiro se a condicao foi atendida. */
    boolean test(Context ctx);

    /** Chave de bloqueio usada em {@code msg.respectcraft.skill_blocked.<key>} (ex.: {@code "level"}). */
    String blockerKey();

    /** Chave de traducao curta para exibir no tooltip da habilidade. */
    default String descriptionKey() { return "msg.respectcraft.skill_blocked." + blockerKey(); }

    /** Exige nivel minimo de XP vanilla. */
    static SkillPrerequisite minLevel(int level) {
        return new SkillPrerequisite() {
            @Override public boolean test(Context ctx) { return ctx.playerLevel() >= level; }
            @Override public String blockerKey() { return "level"; }
        };
    }
}
